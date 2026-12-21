#!/usr/bin/env python3
# © زاد المسلم · 2026
"""تدقيق إملائي حتمي لنصوص التطبيق (الواجهة والرسائل) — مش للكتب.

قرار الوكيل (١١ ديسمبر ٢٠٢٦): نص الكتب لا يُعدَّل نهائيًا. التصحيح بيتطبق على نصوص
التطبيق نفسه بس: كل نص عربي مكتوب في الكود (Compose strings، رسائل الأخطاء، أسماء
الشاشات، أزرار الإعدادات).

الأوامر:
  audit   يستخرج كل نص عربي من الكود -> ui_ledger.jsonl + ui_summary.json + ui_report.md
  gate    بوابة G85: قايمة الأزواج المؤكدة ما ترجعش في الكود
  pin     يثبت خط الأساس (tools/ui_pins.json) للبوابة
"""
import argparse
import hashlib
import json
import os
import re
import sys
from collections import Counter

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import spell_audit as SA
import spell_apply as AP  # noqa: E402

SCHEMA = 'ui-audit/1'
ARABIC = re.compile(r'[\u0600-\u06FF]')
SRC_DIRS = [os.path.join('app', 'src', 'main'), os.path.join('core', 'src', 'main')]
TEST_DIRS = [os.path.join('app', 'src', 'test'), os.path.join('core', 'src', 'test')]


def kotlin_strings(text):
    """(سطر, النص) لكل نص حرفي في كود كوتلن، بلا تعليقات."""
    out = []
    i, n, line = 0, len(text), 1
    state = None          # None | 'line' | 'block' | 'str' | 'raw'
    buf = []
    start_line = 1
    while i < n:
        ch = text[i]
        nx = text[i + 1] if i + 1 < n else ''
        if state is None:
            if ch == '/' and nx == '/':
                state = 'line'; i += 2; continue
            if ch == '/' and nx == '*':
                state = 'block'; i += 2; continue
            if ch == '"':
                if text[i:i + 3] == '"""':
                    state = 'raw'; i += 3; start_line = line; buf = []; continue
                state = 'str'; i += 1; start_line = line; buf = []; continue
            if ch == '\n':
                line += 1
            i += 1
            continue
        if state == 'line':
            if ch == '\n':
                state = None; line += 1
            i += 1
            continue
        if state == 'block':
            if ch == '*' and nx == '/':
                state = None; i += 2; continue
            if ch == '\n':
                line += 1
            i += 1
            continue
        if state in ('str', 'raw'):
            if state == 'raw' and text[i:i + 3] == '"""':
                out.append((start_line, ''.join(buf))); state = None; i += 3; continue
            if state == 'str':
                if ch == '\\' and nx:
                    esc = {'n': '\n', 't': '\t', 'r': '\r', '0': '', '"': '"', "'": "'",
                           '\\': '\\', '$': '$'}.get(nx, nx)
                    buf.append(esc); i += 2; continue
                if ch == '"':
                    out.append((start_line, ''.join(buf))); state = None; i += 1; continue
                if ch == '\n':
                    state = None; line += 1; i += 1; continue
            if ch == '\n':
                line += 1
            buf.append(ch)
            i += 1
            continue
    return out


LATIN_WORD = re.compile(r'[A-Za-z][A-Za-z0-9_]+')
KASHIDA_OK = re.compile(r'(?:^|[^\u0621-\u064A])(?:هـ|لـ|بـ|كـ|وـ)(?=$|[\s\dA-Za-z.,؛:!؟()«»\-])')
LATIN_PUNCT = re.compile(r'[\u0600-\u06FF][ ]?[,;?!]')
LATIN_DIGIT = re.compile(r'[\u0600-\u06FF][ ]?[0-9]')


def _kashida_ok(part, item):
    """كشيدة مش خطأ لما تكون «هـ» (سنة هجرية) أو «لـ/بـ/كـ» قبل رقم أو لاتيني."""
    if item[0] != 'R016':
        return True
    legit = set()
    for m in KASHIDA_OK.finditer(part):
        k = m.group(0).find('\u0640')
        if k >= 0:
            legit.add(m.start() + k)
    tatweel = {i for i, ch in enumerate(part) if ch == '\u0640'}
    # «الـAPK» و«بـKotlin»: تطويل وصلة قبل لاتيني أو رقم — مش خطأ
    for i in tatweel:
        nxt = part[i + 1] if i + 1 < len(part) else ''
        if nxt and (nxt.isdigit() or ('a' <= nxt.lower() <= 'z')):
            legit.add(i)
    return bool(tatweel - legit)


def _latin_noise(part, item):
    """R017: نتجاهله لما اللاتيني كلمة كاملة (Kotlin/APK/Noto) — الضوضاء مش خطأ."""
    rule, col, orig, prop, why = item
    if rule != 'R017':
        return False
    return bool(LATIN_WORD.search(orig or ''))


def _ui_reviews(part):
    out = []
    for m in LATIN_PUNCT.finditer(part):
        out.append(('R030', m.start(), m.group(0), '', 'علامة ترقيم لاتينية داخل نص عربي'))
    for m in LATIN_DIGIT.finditer(part):
        out.append(('R031', m.start(), m.group(0), '', 'رقم لاتيني داخل نص عربي'))
    return out


def xml_strings(root, dirs):
    """(الملف, السطر, النص) لكل <string> عربي في res/values*."""
    out = []
    for d in dirs:
        for base, _, fns in os.walk(os.path.join(root, d)):
            if os.path.basename(base).startswith('values') and 'strings.xml' in fns:
                p = os.path.join(base, 'strings.xml')
                with open(p, encoding='utf-8', errors='replace') as f:
                    txt = f.read()
                for m in re.finditer(r'<string[^>]*>(.*?)</string>', txt, re.S):
                    body = m.group(1)
                    if ARABIC.search(body):
                        ln = txt.count('\n', 0, m.start()) + 1
                        out.append((p, ln, body))
    return out


def kt_files(root, dirs):
    out = []
    for d in dirs:
        base = os.path.join(root, d)
        if not os.path.isdir(base):
            continue
        for dirpath, _, fns in os.walk(base):
            for fn in sorted(fns):
                if fn.endswith('.kt'):
                    out.append(os.path.join(dirpath, fn))
    return sorted(out)



# 2026-12-12 (قرار الوكيل): قوايم الكلمات المطبَّعة (STOP · تطبيع · حركات) **بيانات مش نثر**.
# بوابة الإملاء كانت بتعدّها أخطاء («الي»→«إلى» في قائمة STOP) وده بلاغ كاذب: تعديلها يبطل
# مطابقة سؤال المستخدم. الكتل دي بتتقنَّع قبل استخراج النصوص، وبنحافظ على عدد الأسطر
# (كل حرف بيتحوّل لمسافة، والسطر الجديد بيفضل) عشان أرقام السطور تفضل أرقام الملف الأصلي.
_NORM_NAME = re.compile(r'(?i)(stop|stopword|norm|normal|diac|tashkeel|haraka|marks?|skip)')
_NORM_OPEN = re.compile(r'\b(?:val|var)\s+(\w+)\s*(?::[^=\n]+)?=\s*(?:setOf|mapOf|listOf|mutableSetOf|mutableMapOf|hashSetOf|linkedSetOf)\s*\(')


def mask_normalized_blocks(text):
    """يقنّع محتوى قوايم الكلمات المطبَّعة ويسيب أرقام السطور زي ما هي."""
    out = list(text)
    for m in _NORM_OPEN.finditer(text):
        if not _NORM_NAME.search(m.group(1)):
            continue
        depth, i = 0, m.end() - 1
        while i < len(text):
            ch = text[i]
            if ch == '(':
                depth += 1
            elif ch == ')':
                depth -= 1
                if depth == 0:
                    break
            if i > m.end() - 1 and ch != '\n':
                out[i] = ' '
            i += 1
    return ''.join(out)


def _scan(rel, line, s, freq, opts, recs, stat):
    if not ARABIC.search(s):
        return
    stat['strings'] += 1
    stat['chars'] += len(s)
    if '${' in s or '%' in s:
        stat['dynamic'] += 1
    for ln, part in enumerate(s.split('\n'), 0):
        fixes, reviews, _ex = SA.scan_line(part, freq or {}, opts)
        fixes = [f for f in fixes if _kashida_ok(part, f)]
        # قرار الوكيل 2026-12-11: أي زوج مش في جدول مراجَع مرفوض — مفيش قاعدة غير مراجَعة بتتطبق
        kept = []
        for f in fixes:
            ok, why = AP.allowed(f[2], f[3])
            if ok:
                kept.append(f)
            else:
                reviews.append((f[0] + 'r', f[1], f[2], f[3], why))
        fixes = kept
        reviews = [r for r in reviews if not _latin_noise(part, r)]
        reviews += _ui_reviews(part)
        for sev, items in (('fix', fixes), ('review', reviews)):
            for rule, col, orig, prop, why in items:
                recs.append({'file': rel, 'line': line + ln, 'col': col, 'rule': rule,
                             'severity': sev, 'original': orig, 'proposed': prop,
                             'reason': why, 'string': s[:300]})
                stat[sev] += 1


def audit(root, dirs, freq=None, opts=None):
    opts = opts or {'min_freq': 25, 'vocalized': False}
    recs, stat = [], Counter()
    for p in kt_files(root, dirs):
        rel = os.path.relpath(p, root)
        with open(p, encoding='utf-8', errors='replace') as f:
            text = f.read()
        for line, s in kotlin_strings(mask_normalized_blocks(text)):
            _scan(rel, line, s, freq, opts, recs, stat)
    for p, line, s in xml_strings(root, dirs):
        _scan(os.path.relpath(p, root), line, s, freq, opts, recs, stat)
    return recs, stat


# ---------------------------------------------------------------- بوابة G85

GATE_BLOCK = r'''# ================= G85: نصوص التطبيق — أي خطأ إملائي اتصلح ما يرجعش =================
# نصوص الكتب خارج البوابة بقرار الوكيل: النص الديني لا يُعدَّل، فمفيش تصحيح يتطبق عليها.
# البوابة بتقرا نصوص التطبيق بس (كوتلن + res/values*) وبتفشل لو رجع أي زوج من قايمة
# الأخطاء المؤكدة (spell_audit.EXACT ناقص الصيغ اللي ليها وجه ديني/قديم في REVIEW_MAP).
def G85(root):
    try:
        import ui_audit as _ua
    except BaseException as e:
        return False, "أداة تدقيق نصوص التطبيق مش موجودة: " + str(e)[:60]
    return _ua.G85(root)


GATES.append(("G85", "نصوص التطبيق: أي خطأ إملائي اتصلح ما يرجعش", G85))
# كاناري G85: ملف كوتلن مزروع فيه «فى» و«هذة» ⇒ البوابة لازم تفشل
CANARY["G85"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/UiCanary.kt",
     'package com.zadmuslim.app2\n\nval uiCanary = "قال المؤلف فى هذا الباب: هذة المسئلة"\n'),
])
'''

REQ_LINE = '"G85": "نصوص التطبيق: محتاج app/src/main — الشجرة المصنوعة مالهاش"'


def G85(root):
    """بوابة نصوص التطبيق: صفر زوج من قايمة الأخطاء المؤكدة في الكود."""
    try:
        pf = os.path.join(root, 'tools', 'spell_pairs.json')
        if os.path.isfile(pf):
            with open(pf, encoding='utf-8') as f:
                bad = json.load(f)['fix']
        else:
            bad = {w: r for w, r in SA.EXACT.items() if w != r and w not in SA.REVIEW_MAP}
        recs, stat = audit(root, SRC_DIRS)
    except BaseException as e:
        return False, 'التدقيق وقع: ' + str(e)[:80]
    if not stat['strings']:
        return None, 'مفيش نصوص عربية في الشجرة — N/A مش PASS'
    hits = [r for r in recs if r['severity'] == 'fix' and r['rule'] in ('R001', 'R002')]
    exc_p = os.path.join(root, 'tools', 'G85_EXCEPTIONS.tsv')
    if os.path.isfile(exc_p):
        exc = set()
        with open(exc_p, encoding='utf-8') as f:
            rows = f.read().splitlines()[1:]
        for ln in rows:
            c = ln.split('	')
            if len(c) >= 3 and c[0].strip():
                exc.add((c[0].strip(), c[1].strip(), c[2].strip()))
        kept = []
        for h in hits:
            rel = h['file'].replace(chr(92), '/')
            if rel.startswith('./'):
                rel = rel[2:]
            if (rel, str(h['line']), h['original']) in exc:
                continue
            kept.append(h)
        hits = kept
    if hits:
        h = hits[0]
        return False, (f"{len(hits)} خطأ إملائي في نصوص التطبيق: "
                       f"{h['file']}:{h['line']} «{h['original']}»→«{h['proposed']}»")
    return True, f"{stat['strings']} نص عربي · صفر خطأ من {len(bad)} صيغة محظورة"


def install_gate(root, write=False):
    gp = os.path.join(root, 'tools', 'gates.py')
    if not os.path.isfile(gp):
        return 1, 'مفيش tools/gates.py تحت ' + root
    src = open(gp, encoding='utf-8').read()
    if '("G85"' in src:
        return 0, 'G85 مركّبة بالفعل — مفيش تغيير'
    lines = src.split('\n')
    ri = next((i for i, ln in enumerate(lines) if ln.strip().startswith('REQUIRES_REAL_DATA')), None)
    if ri is None:
        return 1, 'مفيش REQUIRES_REAL_DATA في gates.py'
    ind = lines[ri][:len(lines[ri]) - len(lines[ri].lstrip())]
    close = next((j for j in range(ri + 1, len(lines))
                  if lines[j].strip() == '}' and lines[j][:len(lines[j]) - len(lines[j].lstrip())] == ind), None)
    if close is None:
        return 1, 'مقدرتش ألاقي آخر قاموس REQUIRES_REAL_DATA'
    eind = ind + '    '
    if close - ri > 1 and lines[ri + 1].strip():
        e0 = lines[ri + 1]
        e0ind = e0[:len(e0) - len(e0.lstrip())]
        if len(e0ind) > len(ind):
            eind = e0ind
    lines.insert(close, eind + REQ_LINE)
    mi = next((i for i, ln in enumerate(lines) if ln.startswith('if __name__')), None)
    if mi is None:
        return 1, 'مفيش if __name__ في gates.py'
    lines[mi:mi] = GATE_BLOCK.rstrip('\n').split('\n') + ['', '']
    new = '\n'.join(lines)
    try:
        compile(new, gp, 'exec')
    except SyntaxError as e:
        return 1, 'النتيجة مش هتترجم فمفيش كتابة: ' + str(e)[:120]
    gp_abs = os.path.abspath(gp)
    if not gp_abs.startswith(os.path.abspath(root) + os.sep):
        return 1, 'المسار بره الشجرة، مفيش كتابة: ' + gp_abs
    if not write:
        return 0, ('dry-run: هيكتب %d بايت في %s — استعمل --write'
                   % (len(new.encode('utf-8')), gp_abs))
    import shutil
    shutil.copy2(gp, gp + '.bak')
    with open(gp, 'w', encoding='utf-8') as f:
        f.write(new)
    print('wrote: ' + gp_abs)
    return 0, 'G85 اتركبت في ' + gp_abs + ' (احتياطي: ' + gp_abs + '.bak)'


def main():
    ap = argparse.ArgumentParser(description='تدقيق إملائي لنصوص التطبيق')
    ap.add_argument('cmd', choices=['audit', 'gate', 'pin', 'install'])
    ap.add_argument('root', nargs='?', default='.')
    ap.add_argument('--out', default='/tmp/ui_out')
    ap.add_argument('--include-tests', action='store_true')
    ap.add_argument('--write', action='store_true',
                    help='ينفّذ الكتابة فعلاً في pin/install (افتراضيًا dry-run)')
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    if a.cmd == 'install':
        rc, msg = install_gate(a.root, write=a.write)
        print(('OK ' if rc == 0 else 'FAIL ') + msg)
        return rc
    dirs = SRC_DIRS + (TEST_DIRS if a.include_tests else [])
    recs, stat = audit(a.root, dirs)
    if a.cmd == 'audit':
        with open(os.path.join(a.out, 'ui_ledger.jsonl'), 'w', encoding='utf-8') as f:
            for r in recs:
                f.write(json.dumps(r, ensure_ascii=False, sort_keys=True) + '\n')
        by_rule = Counter(r['rule'] for r in recs)
        by_file = Counter(r['file'] for r in recs if r['severity'] == 'fix')
        summary = {'schema': SCHEMA, 'strings': stat['strings'], 'chars': stat['chars'],
                   'dynamic_strings': stat['dynamic'],
                   'fix_total': stat['fix'], 'review_total': stat['review'],
                   'by_rule': dict(sorted(by_rule.items())),
                   'by_file': dict(sorted(by_file.items()))}
        with open(os.path.join(a.out, 'ui_summary.json'), 'w', encoding='utf-8') as f:
            json.dump(summary, f, ensure_ascii=False, indent=1, sort_keys=True)
        print(json.dumps({k: summary[k] for k in
                          ('strings', 'fix_total', 'review_total', 'by_rule')}, ensure_ascii=False))
        return 0
    if a.cmd == 'pin':
        pins = {'files': {}, 'schema': 'ui-pins/1'}
        for p in kt_files(a.root, dirs):
            rel = os.path.relpath(p, a.root)
            with open(p, 'rb') as f:
                pins['files'][rel] = hashlib.sha256(f.read()).hexdigest()
        pp = os.path.abspath(os.path.join(a.root, 'tools', 'ui_pins.json'))
        if not pp.startswith(os.path.abspath(a.root) + os.sep):
            print(json.dumps({'error': 'المسار بره الشجرة: ' + pp}, ensure_ascii=False))
            return 1
        if not a.write:
            print(json.dumps({'dry_run': True, 'would_write': pp,
                              'pinned_files': len(pins['files'])}, ensure_ascii=False))
            return 0
        os.makedirs(os.path.dirname(pp), exist_ok=True)
        if os.path.isfile(pp):
            import shutil
            shutil.copy2(pp, pp + '.bak')
        with open(pp, 'w', encoding='utf-8') as f:
            json.dump(pins, f, ensure_ascii=False, indent=1, sort_keys=True)
        print('wrote: ' + pp)
        print(json.dumps({'pinned_files': len(pins['files']), 'path': pp}, ensure_ascii=False))
        return 0
    # ---------- البوابة: بتقرا التثبيت فعلاً ----------
    if stat['strings'] == 0:
        print(json.dumps({'fix_total': 0, 'strings': 0,
                          'error': 'مفيش نصوص اتفحصت — مفيش قياس'}, ensure_ascii=False))
        return 1
    pins_path = os.path.join(a.root, 'tools', 'ui_pins.json')
    if not os.path.isfile(pins_path):
        print(json.dumps({'fix_total': stat['fix'], 'strings': stat['strings'],
                          'error': 'شجرة بلا تثبيت واجهة (%s) — شغّل pin --write'
                                   % os.path.abspath(pins_path)}, ensure_ascii=False))
        return 1
    with open(pins_path, encoding='utf-8') as f:
        pins = json.load(f)
    cur = {}
    for _p in kt_files(a.root, dirs):
        with open(_p, 'rb') as f:
            cur[os.path.relpath(_p, a.root)] = hashlib.sha256(f.read()).hexdigest()
    unpinned = sorted(r for r in cur if r not in pins.get('files', {}))
    changed = sorted(r for r in cur if r in pins.get('files', {})
                     and pins['files'][r] != cur[r])
    if unpinned:
        # 2026-12-13: كان بيطبع ١٠ أسماء بس والعدّاد بيقول ١٤ — أسماء مخفية عن اللي بيصلّح.
        # القايمة كلها بتطلع، والعدّاد len() نفسه مش رقم مكتوب لوحده.
        # 2026-12-13 (قرار main): الرسالة تقول الأمر اللي يتنفّذ — إرشاد مش تنفيذ.
        # التثبيت يفضل يدوي: لو اتولّد تلقائيًا البوابة بتقارن الشجرة بنفسها وتفضل خضرا على أي تغيير.
        print(json.dumps({'unpinned': unpinned, 'count': len(unpinned),
                          'error': 'ملفات واجهة بلا تثبيت — FAIL',
                          'fix': 'python3 tools/ui_audit.py pin . --write ثم دفع tools/ui_pins.json'},
                         ensure_ascii=False))
        return 1
    if not changed:
        print(json.dumps({'fix_total': 0, 'changed': 0, 'strings': stat['strings'],
                          'note': 'كل ملفات الواجهة مطابقة للتثبيت — صفر فحص مطلوب'},
                         ensure_ascii=False))
        return 0
    _cs = set(changed)
    fixes = [r for r in recs if r['severity'] == 'fix' and r['file'] in _cs]
    print(json.dumps({'fix_total': len(fixes), 'changed': len(changed),
                      'changed_files': changed,
                      'note': 'G85 بتتنفذ من tools/gates.py'}, ensure_ascii=False))
    return 1 if fixes else 0


if __name__ == '__main__':
    sys.exit(main())
