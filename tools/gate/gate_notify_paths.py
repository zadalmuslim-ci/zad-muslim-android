#!/usr/bin/env python3
# © زاد المسلم · 2026
"""بوابة مسارات التنبيه: كل مسار بيبعت إشعار لازم يمرّ من الحارس، ولازم المستخدم يعرف.

الخلفية (2026-12-12): ستة مسارات كانت بتخرج مبكرًا لما إذن الإشعارات مقفول، وواحد
(`PreAdhanNotify.show`) ما كانش فيه حارس أصلًا، وولا واحد فيهم كان بيقول للمستخدم. يعني في تطبيق
صلاة: الأذان والإقامة وتذكير الجمعة بيتشالوا بصمت. البوابة دي بتقيس الحاجة اللي التست الواحد ما
بيقيسهاش: إن **كل** نقطة إرسال إشعار في الشجرة محروسة، وإن الحارس بيوصّل للمستخدم.

Usage:
  gate_notify_paths.py [--tree DIR]
  gate_notify_paths.py --selftest      # بتزرع أعطال في نسخة جوّه الشجرة وبتتأكد إنها بتمسكها

exit: 0 = PASS · 1 = FAIL (أو البوابة نفسها مش ماسكة)
"""
import argparse
import os
import re
import shutil
import sys
import tempfile

MAIN = os.path.join('app', 'src', 'main')
KOTLIN = os.path.join(MAIN, 'java', 'com', 'zadmuslim', 'app2')

# المسارات السبعة: الاسم اللي في NotifyPaths.ALL ← الدالة اللي بتبعت الإشعار.
EXPECTED = [
    ('adhan',          'PrayerAlarms.kt',   'notifyPrayer'),
    ('adhan_fallback', 'PrayerAlarms.kt',   'notifyPrayerFallback'),
    ('iqama',          'IqamaAlarms.kt',    'notifyIqama'),
    ('friday',         'FridayScheduler.kt', 'notifyFriday'),
    ('pre_adhan',      'FridayScheduler.kt', 'show'),
    ('timer',          'ClockAlarms.kt',    'notifyClock'),
    ('alarm',          'ClockAlarms.kt',    'notifyClock'),
]

# استثناء مكتوب: إشعار الخدمة الأمامية مش `notify()`، وأندرويد بيفرض استدعاء startForeground.
# منعه مش جائز (الخدمة بتتقفل والصدفة أذان مالوش صوت)، فبيتسجّل هنا بسبب، وأي نقطة تانية بتفشل.
FGS_EXEMPT = {('AdhanService.kt', 'onStartCommand'): 'startForeground مفروض من أندرويد; منعه بيقتل صوت الأذان'}

SEND = re.compile(r'\.notify\s*\(')
FGS = re.compile(r'\bstartForeground\s*\(')
FUN = re.compile(r'^\s*(?:@\w+\s+)?(?:(?:private|internal|public|protected|override|suspend)\s+)*fun\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(')
GUARD = re.compile(r'NotifyGuard\.allow\s*\(')
RECORD = re.compile(r'NotifySilence\.record\s*\(')


def kotlin_files(root):
    for dirpath, _dirs, files in os.walk(os.path.join(root, MAIN)):
        for f in files:
            if f.endswith('.kt'):
                yield os.path.join(dirpath, f)


def declared_paths(root):
    """الأسماء اللي `NotifyPaths.ALL` بيعلنها — المصدر اللي التست بيلفّ عليه.

    `ALL` مكتوب بالثوابت (`listOf(ADHAN, IQAMA, …)`) مش بنصوص، فبنحل كل ثابت لقيمته. ولو حد كتبه
    بنصوص المرة الجاية، نفس الدالة بتمشي عليه برضه.
    """
    p = os.path.join(root, KOTLIN, 'NotifyPaths.kt')
    if not os.path.isfile(p):
        return None
    text = open(p, encoding='utf-8').read()
    m = re.search(r'val\s+ALL\s*=\s*listOf\s*\((.*?)\)', text, re.S)
    if not m:
        return None
    consts = dict(re.findall(r'const\s+val\s+([A-Za-z_][A-Za-z0-9_]*)\s*(?::\s*String\s*)?=\s*"([^"]*)"', text))
    out = []
    for item in re.findall(r'[A-Za-z_][A-Za-z0-9_]*|"[^"]*"', m.group(1)):
        if item.startswith('"'):
            out.append(item.strip('"'))
        elif item in consts:
            out.append(consts[item])
        else:
            return None
    return out


def send_sites(root):
    """(ملف, دالة, سطر الإرسال, محروسة؟) لكل نقطة إرسال إشعار في الشجرة."""
    out = []
    for path in kotlin_files(root):
        lines = open(path, encoding='utf-8').read().split('\n')
        for i, line in enumerate(lines):
            if not (SEND.search(line) or FGS.search(line)):
                continue
            kind = 'notify' if SEND.search(line) else 'fgs'
            fn, start = None, 0
            for j in range(i, -1, -1):
                m = FUN.match(lines[j])
                if m:
                    fn, start = m.group(1), j
                    break
            guarded = any(GUARD.search(l) for l in lines[start:i])
            out.append({
                'file': os.path.basename(path),
                'fn': fn,
                'line': i + 1,
                'kind': kind,
                'guarded': guarded,
            })
    return out


def check(root):
    """(verdict, سطور التقرير). verdict: 'PASS' أو 'FAIL'."""
    rep, bad = [], []

    decl = declared_paths(root)
    if decl is None:
        return 'FAIL', ['NotifyPaths.kt مفقود أو ALL مش مقروء — البوابة مش قادرة تقيس']
    want = [n for n, _f, _fn in EXPECTED]
    if decl != want:
        bad.append('NotifyPaths.ALL=%r ومتوقّع %r' % (decl, want))
    rep.append('DECLARED: %d مسار (%s)' % (len(decl), ' · '.join(decl)))

    sites = send_sites(root)
    notify_sites = [s for s in sites if s['kind'] == 'notify']
    fgs_sites = [s for s in sites if s['kind'] == 'fgs']
    rep.append('SITES: notify=%d · startForeground=%d' % (len(notify_sites), len(fgs_sites)))

    covered = set()
    for s in notify_sites:
        if not s['guarded']:
            bad.append('نقطة إرسال بلا حارس: %s:%d في %s' % (s['file'], s['line'], s['fn']))
            continue
        covered.add((s['file'], s['fn']))
    for s in fgs_sites:
        key = (s['file'], s['fn'])
        if key not in FGS_EXEMPT:
            bad.append('startForeground غير مسجّل في الاستثناءات المكتوبة: %s:%d في %s' % (s['file'], s['line'], s['fn']))

    # كل مسار معلن لازم يكون ليه نقطة إرسال محروسة فعلًا.
    by_file_fn = {}
    for s in notify_sites:
        by_file_fn.setdefault((s['file'], s['fn']), []).append(s)
    for name, f, fn in EXPECTED:
        if (f, fn) not in covered:
            bad.append('المسار %s: %s.%s مش محروس أو مش موجود' % (name, f, fn))
    guarded_paths = [n for n, f, fn in EXPECTED if (f, fn) in covered]
    rep.append('GUARDED: %d من %d مسار (%s)' % (len(guarded_paths), len(EXPECTED), ' · '.join(guarded_paths)))

    # الحارس نفسه لازم يوصّل للمستخدم: NotifySilence.record جوّاه.
    g = os.path.join(root, KOTLIN, 'NotifyPaths.kt')
    gtext = open(g, encoding='utf-8').read() if os.path.isfile(g) else ''
    m = re.search(r'object\s+NotifyGuard\s*\{(.*?)\n\}', gtext, re.S)
    if not m:
        bad.append('NotifyGuard مش موجود — الحارس الموحّد ضاع')
    elif not RECORD.search(m.group(1)):
        bad.append('NotifyGuard مبيبلّغش المستخدم (NotifySilence.record مش جوّاه)')

    # والشاشة الرئيسية لازم تعرض السطر — حارس بيسجّل ومحدش بيقرا = صمت برضه.
    home = os.path.join(root, KOTLIN, 'HomeScreen.kt')
    htext = open(home, encoding='utf-8').read() if os.path.isfile(home) else ''
    if 'NotifyDeniedLine()' not in htext:
        bad.append('HomeScreen مبترسمش NotifyDeniedLine — المستخدم مش هيشوف حاجة')
    else:
        rep.append('HOME: NotifyDeniedLine ×%d' % htext.count('NotifyDeniedLine()'))

    if bad:
        return 'FAIL', rep + ['  FAIL ' + b for b in bad]
    return 'PASS', rep


# ---------------- selftest: البوابة بتتفحص قبل ما تفحص ----------------

def _copy_tree(root, dest):
    for rel in ('NotifyPaths.kt', 'PrayerAlarms.kt', 'IqamaAlarms.kt', 'FridayScheduler.kt',
                'ClockAlarms.kt', 'AdhanService.kt', 'HomeScreen.kt'):
        src = os.path.join(root, KOTLIN, rel)
        if not os.path.isfile(src):
            raise SystemExit('selftest: مش لاقي %s' % src)
        os.makedirs(os.path.join(dest, KOTLIN), exist_ok=True)
        shutil.copy2(src, os.path.join(dest, KOTLIN, rel))


def _remove_all(root, rel, needle):
    """يشيل كل سطر فيه [needle] — العطل «السطر مش بيتعرض في أي تخطيط»، مش في واحد منهم بس."""
    p = os.path.join(root, KOTLIN, rel)
    lines = open(p, encoding='utf-8').read().split('\n')
    kept = [l for l in lines if needle not in l]
    if len(kept) == len(lines):
        raise SystemExit('selftest: العطل المزروع مش موجود في %s (%r)' % (rel, needle))
    open(p, 'w', encoding='utf-8').write('\n'.join(kept))


def _plant(root, rel, old, new, count=1):
    p = os.path.join(root, KOTLIN, rel)
    text = open(p, encoding='utf-8').read()
    if text.count(old) != count:
        raise SystemExit('selftest: العطل المزروع مش موجود مرة واحدة في %s (%r)' % (rel, old[:50]))
    open(p, 'w', encoding='utf-8').write(text.replace(old, new))


def selftest(tree):
    base = tempfile.mkdtemp(prefix='.notify_selftest_', dir=os.path.join(tree, 'tools', 'gate'))
    cases = []

    def run_case(name, expect, plant):
        d = os.path.join(base, name)
        os.makedirs(d, exist_ok=True)
        _copy_tree(tree, d)
        plant(d)
        verdict, rep = check(d)
        ok = verdict == expect
        cases.append((name, expect, verdict, ok))
        print(('  OK   ' if ok else '  FAIL ') + name + ': verdict=' + verdict + ' متوقّع=' + expect)
        if not ok:
            for l in rep:
                print('        ' + l)
        return ok

    print('SELFTEST: البوابة بتزرع عطل وتشوفه بيمسك ولا لأ')
    ok = True
    ok &= run_case('clean', 'PASS', lambda d: None)
    ok &= run_case('guard_removed_from_seventh_path', 'FAIL',
                   lambda d: _plant(d, 'FridayScheduler.kt',
                                    '        if (!NotifyGuard.allow(context, NotifyPaths.PRE_ADHAN)) return\n', ''))
    ok &= run_case('guard_moved_after_send', 'FAIL',
                   lambda d: _plant(d, 'PrayerAlarms.kt',
                                    '        if (!NotifyGuard.allow(context, NotifyPaths.ADHAN)) return\n', '')
                   or _plant(d, 'PrayerAlarms.kt',
                             'Guard.safe("adhan-notify", Unit) { nm.notify(reqOf(p), n) }',
                             'Guard.safe("adhan-notify", Unit) { nm.notify(reqOf(p), n) }\n'
                             '        if (!NotifyGuard.allow(context, NotifyPaths.ADHAN)) return'))
    ok &= run_case('new_unguarded_send', 'FAIL',
                   lambda d: _plant(d, 'ClockAlarms.kt',
                                    '        if (!NotifyGuard.allow(context, if (kind == KIND_TIMER) NotifyPaths.TIMER else NotifyPaths.ALARM)) return\n',
                                    '        nm.notify(999, n)\n'))
    ok &= run_case('guard_no_longer_tells_the_user', 'FAIL',
                   lambda d: _plant(d, 'NotifyPaths.kt',
                                    '        NotifySilence.record(path)\n', ''))
    ok &= run_case('home_no_longer_shows_the_line', 'FAIL',
                   lambda d: _remove_all(d, 'HomeScreen.kt', 'NotifyDeniedLine()'))

    shutil.rmtree(base, ignore_errors=True)
    print('SELFTEST VERDICT: ' + ('PASS' if ok else 'FAIL'))
    return 0 if ok else 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default=os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    tree = os.path.abspath(a.tree)
    if a.selftest:
        return selftest(tree)
    verdict, rep = check(tree)
    for l in rep:
        print(l)
    print('VERDICT: ' + verdict)
    return 0 if verdict == 'PASS' else 1


if __name__ == '__main__':
    sys.exit(main())
