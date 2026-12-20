#!/usr/bin/env python3
"""G-DIGIT-STATES — كل شاشة بتعرض رقم لازم يكون ليها رندر بيظهر فيه الرقم.

المدخل: `tools/digits_states.tsv` (screen<TAB>regex<TAB>reason) + شجرات `<id>.txt`.
الفشل: شاشة مسجّلة في الجدول اترسمت بس النمط مش موجود في نصها ⇒ الحالة اللي فيها الرقم مش مرندرة.
«مفيش أرقام لاتينية» على شاشة فاضية مش إنجاز — ده غطاء ناقص بيتحسب أخضر.
"""
import re, sys, os

def load(path):
    rows = []
    for line in open(path, encoding='utf-8'):
        line = line.rstrip('\n')
        if not line or line.startswith('#'):
            continue
        f = line.split('\t')
        if len(f) >= 3:
            rows.append((f[0], f[1], f[2]))
    return rows

def load_baseline(path):
    """شاشات مؤجلة: screen<TAB>owner<TAB>date<TAB>reason. مفيش ملف = مفيش تأجيل."""
    out = {}
    if not path or not os.path.isfile(path):
        return out
    for line in open(path, encoding='utf-8'):
        line = line.rstrip('\n')
        if not line or line.startswith('#'):
            continue
        f = line.split('\t')
        if len(f) >= 4:
            out[f[0]] = (f[1], f[2], f[3])
    return out

def check(render_dir, table, quiet=False, baseline=None):
    rows = load(table)
    if not rows:
        return False, "جدول الحالات فاضي — مفيش شرط"
    base = load_baseline(baseline)
    missing_tree, missing_pat, deferred, stale, ok = [], [], [], [], 0
    for sid, pat, why in rows:
        p = os.path.join(render_dir, sid + '.txt')
        if not os.path.isfile(p):
            if sid in base: deferred.append(sid + " (مفيش رندر) " + base[sid][2])
            else: missing_tree.append(sid)
            continue
        txt = open(p, encoding='utf-8', errors='ignore').read()
        if re.search(pat, txt):
            ok += 1
            if sid in base: stale.append(sid)
        elif sid in base:
            deferred.append("%s (%s) — %s" % (sid, why, base[sid][2]))
        else:
            missing_pat.append("%s (%s)" % (sid, why))
    if not quiet:
        print("DIGIT_STATES ok=%d/%d · شاشة مش مرندرة=%d · حالة مش ظاهرة=%d · مؤجل=%d" % (
            ok, len(rows), len(missing_tree), len(missing_pat), len(deferred)))
        for m in missing_pat[:8]:
            print("  STATE_MISSING", m)
        for m in missing_tree[:8]:
            print("  NO_RENDER", m)
        for m in deferred[:8]:
            print("  DEFERRED", m)
        for m in stale[:8]:
            print("  BASELINE_STALE — البند بقى بيعدّي، شيله من digits_states_baseline.txt:", m)
    bad = len(missing_tree) + len(missing_pat)
    return bad == 0, "حالات=%d · ظاهرة=%d · ناقصة=%d · مؤجل=%d" % (len(rows), ok, bad, len(deferred))

def selftest():
    import tempfile
    d = tempfile.mkdtemp(); rd = os.path.join(d, 'render'); os.makedirs(rd)
    tb = os.path.join(d, 't.tsv')
    open(tb, 'w', encoding='utf-8').write("# screen\tpattern\treason\ns1\tم\\.ب\tsize\n")
    open(os.path.join(rd, 's1.txt'), 'w', encoding='utf-8').write("Text = '[الفهرس: 3 م.ب]'\n")
    ok1, m1 = check(rd, tb, quiet=True)
    open(os.path.join(rd, 's1.txt'), 'w', encoding='utf-8').write("Text = '[ابحث]'\n")
    ok2, m2 = check(rd, tb, quiet=True)
    print("selftest state_present=%s (%s)" % (ok1, m1))
    print("selftest state_missing=%s (%s)" % (ok2, m2))
    # كاناري التأجيل: نفس الحالة الناقصة، بس مسجّلة في خط الأساس ⇒ لازم تعدّي.
    bl = os.path.join(d, 'b.txt')
    open(bl, 'w', encoding='utf-8').write("# screen\towner\tdate\treason\ns1\ttester\t2026-12-12\tمؤجل للكاناري\n")
    ok3, m3 = check(rd, tb, quiet=True, baseline=bl)
    print("selftest deferred_passes=%s (%s)" % (ok3, m3))
    # وكاناري العكس: شاشة تانية مش في خط الأساس لازم تفشل حتى مع وجود خط أساس.
    open(os.path.join(rd, 's2.txt'), 'w', encoding='utf-8').write("Text = '[مفيش]'\n")
    open(tb, 'a', encoding='utf-8').write("s2\tم\\.ب\tحالة تانية\n")
    ok4, m4 = check(rd, tb, quiet=True, baseline=bl)
    print("selftest non_deferred_still_fails=%s (%s)" % (ok4, m4))
    v = "PASS" if (ok1 is True and ok2 is False and ok3 is True and ok4 is False) else "FAIL"
    print("verdict=" + v)
    return 0 if v == "PASS" else 1

if __name__ == '__main__':
    a = sys.argv[1:]
    if '--selftest' in a:
        sys.exit(selftest())
    rd = a[0] if a else 'app/build/test-out/screens/render'
    tb = a[1] if len(a) > 1 else 'tools/digits_states.tsv'
    bl = a[2] if len(a) > 2 else 'tools/digits_states_baseline.txt'
    ok, msg = check(rd, tb, baseline=bl)
    print(msg)
    sys.exit(0 if ok else 1)
