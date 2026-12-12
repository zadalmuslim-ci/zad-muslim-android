#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G173 — بوابة إملاء نصوص الواجهة: كل شكل اتصلّح مايرجعش تاني.

النطاق: النص اللي بيشوفه المستخدم في التطبيق بس —
  · نصوص كوتلن/جافا الحرفية في `app/src/main` و`core/src/main` (التعليقات مستثناة: مش ظاهرة للمستخدم)،
  · عناصر `<string>` في `app/src/main/res`.
مش هنا: نصوص الكتب والمصحف والأحاديث (دي بوابة G84 في `tools/spell_audit.py`)، ولا تستات، ولا `tools/`.

القايمة الممنوعة في `tools/ui_spell_forbidden.tsv` — صف لكل شكل اتصلّح: الشكل الغلط، الصح، القاعدة، السبب.
أي شكل منها لو رجع في نص ظاهر للمستخدم ⇒ FAIL، والرسالة بتقول الملف والسطر.

الاستخدام:
  python3 tools/gate/gate_ui_spell.py .            # بوابة على الشجرة
  python3 tools/gate/gate_ui_spell.py --selftest   # كل قاعدة لوحدها + شجرة نظيفة + تعليق فيه الخطأ
بايثون stdlib فقط، وحتمية: نفس المدخل ⇒ نفس الخرج.
"""
import os
import re
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
RULES_PATH = os.path.join(os.path.dirname(HERE), 'ui_spell_forbidden.tsv')

AR = '\u0621-\u064a'          # حدود الكلمة العربية
BOUND_L = '(?<![' + AR + '])'
BOUND_R = '(?![' + AR + '])'

SCAN_DIRS = ('app/src/main', 'core/src/main')
SKIP_PARTS = ('/build/', '/assets/', '/test/', '/androidTest/')


# ---------------------------------------------------------------- قراءة القايمة
def load_rules(path=RULES_PATH):
    """بيرجّع [(id, regex, replacement, rule, note)] — تعليقات # والسطور الفاضية بتتخطّى."""
    rules = []
    with open(path, encoding='utf-8') as f:
        for raw in f:
            line = raw.rstrip('\n')
            if not line.strip() or line.lstrip().startswith('#'):
                continue
            parts = line.split('\t')
            if len(parts) < 4:
                raise SystemExit('صف مكسور في %s: %r' % (path, line))
            rid, rx, rep, rule = parts[0], parts[1], parts[2], parts[3]
            note = parts[4] if len(parts) > 4 else ''
            rules.append((rid, re.compile(BOUND_L + rx + BOUND_R), rep, rule, note))
    return rules


# ---------------------------------------------------------------- استخراج النص الظاهر
def strip_comments(src):
    """بيمسح التعليقات (// و /* */) ويسيب النصوص والكود، بنفس أطوال الأسطر."""
    out = []
    i, n = 0, len(src)
    while i < n:
        c = src[i]
        if c == '"':
            if src.startswith('"""', i):
                j = src.find('"""', i + 3)
                j = n if j < 0 else j + 3
                out.append(src[i:j])
                i = j
                continue
            j = i + 1
            while j < n:
                if src[j] == '\\':
                    j += 2
                    continue
                if src[j] == '"' or src[j] == '\n':
                    j += 1
                    break
                j += 1
            out.append(src[i:j])
            i = j
            continue
        if c == "'":
            j = i + 1
            while j < n:
                if src[j] == '\\':
                    j += 2
                    continue
                if src[j] == "'" or src[j] == '\n':
                    j += 1
                    break
                j += 1
            out.append(src[i:j])
            i = j
            continue
        if src.startswith('//', i):
            j = src.find('\n', i)
            j = n if j < 0 else j
            out.append(' ' * (j - i))
            i = j
            continue
        if src.startswith('/*', i):
            j = src.find('*/', i + 2)
            j = n if j < 0 else j + 2
            out.append(''.join('\n' if ch == '\n' else ' ' for ch in src[i:j]))
            i = j
            continue
        out.append(c)
        i += 1
    return ''.join(out)


def kt_strings(path):
    """(سطر, نص) لكل نص حرفي فيه حروف عربية، من ملف كوتلن/جافا."""
    src = open(path, encoding='utf-8', errors='replace').read()
    masked = strip_comments(src)
    i, n = 0, len(masked)
    line = 1
    while i < n:
        ch = masked[i]
        if ch == '\n':
            line += 1
            i += 1
            continue
        if ch == '"':
            if masked.startswith('"""', i):
                j = masked.find('"""', i + 3)
                j = n if j < 0 else j
                body = masked[i + 3:j]
                if re.search('[' + AR + ']', body):
                    yield line, body
                line += masked.count('\n', i, j)
                i = j + 3
                continue
            j = i + 1
            buf = []
            while j < n:
                if masked[j] == '\\':
                    buf.append(masked[j:j + 2])
                    j += 2
                    continue
                if masked[j] == '"' or masked[j] == '\n':
                    break
                buf.append(masked[j])
                j += 1
            body = ''.join(buf)
            if re.search('[' + AR + ']', body):
                yield line, body
            i = j + 1
            continue
        i += 1


XML_STR = re.compile(r'<string\b[^>]*>(.*?)</string>', re.S)


def xml_strings(path):
    src = open(path, encoding='utf-8', errors='replace').read()
    for m in XML_STR.finditer(src):
        body = m.group(1)
        if re.search('[' + AR + ']', body):
            yield src.count('\n', 0, m.start()) + 1, body


def scope(root):
    """كل ملف في النطاق: كود app/core + res XML."""
    for base in SCAN_DIRS:
        d = os.path.join(root, base)
        for dp, dn, fn in os.walk(d):
            for f in sorted(fn):
                p = os.path.join(dp, f)
                rel = p.replace(os.sep, '/')
                if any(s in rel for s in SKIP_PARTS):
                    continue
                if f.endswith(('.kt', '.java')):
                    yield p, 'kt'
                elif f.endswith('.xml') and '/res/' in rel:
                    yield p, 'xml'


# ---------------------------------------------------------------- الفحص
def scan(root, rules=None):
    rules = rules if rules is not None else load_rules()
    hits = []
    files = 0
    strings = 0
    for p, kind in scope(root):
        files += 1
        it = kt_strings(p) if kind == 'kt' else xml_strings(p)
        for line, text in it:
            strings += 1
            for rid, rx, rep, rule, note in rules:
                for m in rx.finditer(text):
                    hits.append((rid, os.path.relpath(p, root), line, m.group(0), rep, rule))
    return hits, files, strings


def check(root):
    try:
        rules = load_rules()
    except SystemExit as e:
        return 'FAIL', ['rules=0 · %s' % e]
    hits, files, strings = scan(root, rules)
    head = ['scope=app/src/main+core/src/main · rules=%d · files=%d · strings=%d · hits=%d'
            % (len(rules), files, strings, len(hits))]
    if not hits:
        return 'PASS', head
    for rid, f, line, got, rep, rule in hits[:40]:
        head.append('  FAIL %s %s:%d «%s» ⇒ «%s» · %s' % (rid, f, line, got, rep, rule))
    if len(hits) > 40:
        head.append('  … و%d حالة كمان' % (len(hits) - 40))
    return 'FAIL', head


# ---------------------------------------------------------------- سيلف تيست
def _tree(base, files):
    for rel, body in files.items():
        p = os.path.join(base, rel)
        d = os.path.dirname(p)
        if d:
            os.makedirs(d, exist_ok=True)
        open(p, 'w', encoding='utf-8').write(body)


def selftest():
    """كل قاعدة بتتزرع لوحدها في شجرة مؤقتة ⇒ لازم تتقفل. وشجرة نظيفة ⇒ PASS."""
    rules = load_rules()
    fails = []
    with tempfile.TemporaryDirectory() as tmp:
        # ١) الشجرة النظيفة: الأشكال الصح ⇒ PASS
        clean = os.path.join(tmp, 'clean')
        _tree(clean, {
            'app/src/main/java/canary/Clean.kt':
                'package canary\nfun a(): String = "الملف الأصلي"\n'
                'fun b(): String = "خلي أندرويد ما يقفلش"\n'
                'fun c(): String = "مش قادر أقرأ الملف"\n'
                'fun d(): String = "الملف اتقرأ سليم"\n'
                'fun e(): String = "الملف اتقراش"\n'
                'fun f(): String = "اسم المؤذن القطامي"\n',
            'app/src/main/res/values/strings.xml':
                '<resources>\n<string name="a">الفحص الذاتي</string>\n</resources>\n',
        })
        v, rep = check(clean)
        if v != 'PASS':
            fails.append('شجرة نظيفة رجّعت %s: %s' % (v, rep[:3]))

        # ٢) التعليق فيه الخطأ ⇒ مش نص ظاهر ⇒ PASS
        comm = os.path.join(tmp, 'comment')
        _tree(comm, {'app/src/main/java/canary/C.kt':
                     'package canary\n// الأصلى · مايقفلش · الباقى\n'
                     '/* نقرا · بيقرا */\nfun a(): String = "سليم"\n'})
        v, rep = check(comm)
        if v != 'PASS':
            fails.append('تعليق بس رجّع %s' % v)

        # ٣) كل قاعدة لوحدها ⇒ لازم تتقفل
        for rid, rx, rep, rule, note in rules:
            one = os.path.join(tmp, 'r_' + rid)
            wrong = rx.pattern.replace(BOUND_L, '').replace(BOUND_R, '').replace('(?!ش)', '')
            body = 'package canary\nfun a(): String = "%s"\n' % wrong
            _tree(one, {'app/src/main/java/canary/R.kt': body})
            v, rep2 = check(one)
            if v != 'FAIL':
                fails.append('%s مامسكتش «%s»' % (rid, wrong))

        # ٤) XML كمان
        one = os.path.join(tmp, 'xml')
        _tree(one, {'app/src/main/res/values/strings.xml':
                    '<resources>\n<string name="a">الفحص الذاتى</string>\n</resources>\n'})
        v, rep3 = check(one)
        if v != 'FAIL':
            fails.append('XML مامسكش')

        # ٥) النطاق: تستات مش ظاهرة ⇒ PASS
        tst = os.path.join(tmp, 'tst')
        _tree(tst, {'app/src/test/java/canary/T.kt':
                    'package canary\nfun a(): String = "الأصلى"\n'})
        v, rep4 = check(tst)
        if v != 'PASS':
            fails.append('تست مسك خطأ: %s' % v)

    if fails:
        print('SELFTEST FAIL')
        for f in fails:
            print('  ' + f)
        return 1
    print('SELFTEST PASS · %d قاعدة · نظيفة PASS · تعليق PASS · كل قاعدة لوحدها FAIL · XML FAIL · تست PASS'
          % len(load_rules()))
    return 0


def main(argv):
    if '--selftest' in argv:
        return selftest()
    root = next((a for a in argv[1:] if not a.startswith('-')), '.')
    verdict, rep = check(root)
    print(verdict)
    for line in rep:
        print(line)
    return 0 if verdict == 'PASS' else 1


if __name__ == '__main__':
    sys.exit(main(sys.argv))
