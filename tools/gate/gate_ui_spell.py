#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G173 — بوابة إملاء نصوص الواجهة: كل شكل اتصلّح مايرجعش تاني.

النطاق: النص اللي بيشوفه المستخدم في التطبيق بس —
  · نصوص كوتلن/جافا الحرفية في `app/src/main` و`core/src/main` (التعليقات مستثناة: مش ظاهرة للمستخدم)،
  · عناصر `<string>` في `app/src/main/res`.
مش هنا: نصوص الكتب والمصحف والأحاديث (دي بوابة G84 في `tools/spell_audit.py`)، ولا تستات، ولا `tools/`.

ملفين بتحكم البوابة:
  · `tools/ui_spell_forbidden.tsv` — صف لكل شكل اتصلّح: الشكل الغلط · الصح · القاعدة · السبب.
  · `tools/ui_spell_allow.tsv` — استثناءات بالاسم: (ملف · كلمة) لقوايم التطبيع اللي الهمزة بتتشال منها
    عن قصد (أدوات نفي · كلمات وظيفة). كل استثناء لازم يكون له سبب مكتوب، وإلا البوابة تفشل.

حدود الكلمة بتحسب علامات التشكيل والكشيدة جزء من الكلمة: «نَجّانا» مش «انا»، و«أسَفى» مش «فى».

الاستخدام:
  python3 tools/gate/gate_ui_spell.py .            # بوابة على الشجرة
  python3 tools/gate/gate_ui_spell.py --selftest   # كل قاعدة لوحدها + شجرة نظيفة + تعليق + نص جديد مزروع
بايثون stdlib فقط، وحتمية: نفس المدخل ⇒ نفس الخرج.
"""
import os
import re
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
TOOLS = os.path.dirname(HERE)
RULES_PATH = os.path.join(TOOLS, 'ui_spell_forbidden.tsv')
ALLOW_PATH = os.path.join(TOOLS, 'ui_spell_allow.tsv')

# حدود الكلمة: حروف + علامات تشكيل + كشيدة. العلامة جزء من الكلمة، مش حدّ.
ARW = '\u0621-\u064a\u064b-\u065f\u0670\u0640\u0671-\u06d3'
AR = '\u0621-\u064a'
BOUND_L = '(?<![' + ARW + '])'
BOUND_R = '(?![' + ARW + '])'

SCAN_DIRS = ('app/src/main', 'core/src/main')

# الاستثناءات محصورة في قوايم التطبيع بس (قرار الأب ٢٠٢٦-١٢-١٢): الملفات دي بتطبّع الهمزة والتاء
# المربوطة عن قصد عشان تطابق النص المشكول. أي استثناء في أي ملف تاني ⇒ FAIL، مش تحذير.
ALLOW_FILES = {
    'core/src/main/kotlin/zadcore/QAsk.kt',
    'core/src/main/kotlin/zadcore/Isnad.kt',
    'core/src/main/kotlin/zadcore/SearchEngine.kt',
}
SKIP_PARTS = ('/build/', '/assets/', '/test/', '/androidTest/')


# ---------------------------------------------------------------- قراءة الملفين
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


def load_allow(path=ALLOW_PATH):
    """{(ملف نسبي, كلمة): سبب} — الاستثناء لازم يكون له سبب مكتوب."""
    allow = {}
    if not os.path.isfile(path):
        return allow
    with open(path, encoding='utf-8') as f:
        for raw in f:
            line = raw.rstrip('\n')
            if not line.strip() or line.lstrip().startswith('#'):
                continue
            parts = line.split('\t')
            if len(parts) < 3 or not parts[2].strip():
                raise SystemExit('استثناء بلا سبب في %s: %r' % (path, line))
            if parts[0] not in ALLOW_FILES:
                raise SystemExit('استثناء برّه قوايم التطبيع في %s: %r' % (path, line))
            allow[(parts[0], parts[1])] = parts[2]
    return allow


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


# ٢٠٢٦-١٢-٢١ (قرار main): قوايم المطابقة بيانات مش نص واجهة — تصحيح تعريف، مش استثناء.
# المقيس: LexicalSearch.kt:37,39 و AnswerEngine.kt:67 فيهم setOf بكلمات وقف («انا» · «اللى» · «ايضا»).
# البوابة كانت بتعدّهم نص واجهة لأنها بتقرا كل سترينج لترالي. القاعدة الضيقة: نص بيتخطّى بس لو
# جوّه setOf/listOf/mapOf والاسم فيه stop|ask|syn|alias|norm|dict|word|token|filler.
DICT_OPEN = re.compile(
    r'\b(?:val|var)\s+([A-Za-z_]\w*)\s*(?::[^=\n]+)?=\s*'
    r'(?:setOf|listOf|mapOf|hashSetOf|linkedSetOf|sortedSetOf)\s*\(')
DICT_HINT = re.compile(r'(?i)(stop|ask|syn|alias|norm|dict|word|token|filler)')


def data_literal_spans(path):
    """[(أول سطر, آخر سطر)] لكل قاموس مطابقة في الملف — النصوص جوّاه مش نص واجهة."""
    src = strip_comments(open(path, encoding='utf-8', errors='replace').read())
    spans = []
    for m in DICT_OPEN.finditer(src):
        if not DICT_HINT.search(m.group(1)):
            continue
        i = m.end() - 1
        depth = 0
        n = len(src)
        while i < n:
            c = src[i]
            if c == '"':
                i += 1
                while i < n and src[i] != '"':
                    i += 2 if src[i] == '\\' else 1
            elif c == '(':
                depth += 1
            elif c == ')':
                depth -= 1
                if depth == 0:
                    break
            i += 1
        spans.append((src.count('\n', 0, m.end()) + 1, src.count('\n', 0, i) + 1))
    return spans


# ٢٠٢٦-١٢-٢١ (قرار main): فئة «نص منقول» — استثناء بشروط بتتفحص، مش قايمة استثناءات.
# العيب المقيس: `mawarith/Sources.kt` فيه متن مواد القانون 77/1943 منقول حرفيًا من مصدره
# («الى» · «الذى» · «أولا»). ده نص بيترسم للمستخدم، **بس تصحيحه تزوير للنقل** — نفس قاعدة
# القرآن بالبايت (١٤ ديسمبر). البوابة مفيهاش فئة تالتة، فكانت بتطلب تزوير النص.
#
# الشروط الأربعة (أي واحد يسقط ⇒ الملف يطلع من الفئة ويرجع يتقاس عادي، ويتطبع السبب):
#   ١) علامة `// @quote-file <السبب>` في الملف، والسبب مكتوب مش فاضي.
#   ٢) صفر رمز رسم: مفيش Text( · stringResource( · ZadType( · ZadLargeTitle( · testTag(.
#   ٣) كل مدخل له رابط مصدره: عدد https:// >= عدد add(.
#   ٤) الشكل معروف للبوابة: add( موجود (ملف بشكل تاني بيفشل مقفول، مش مفتوح).
QUOTE_MARK = re.compile(r'//\s*@quote-file\s+(.+?)\s*$', re.M)
RENDER_TOKENS = ('Text(', 'stringResource(', 'ZadType(', 'ZadLargeTitle(', 'testTag(', 'contentDescription')


def pinned_assets(root):
    """أسماء الأصول المثبّتة في `Integrity.kt` — البصمة هي دليل إن الملف في الشجرة ومتحكوم."""
    p = os.path.join(root, 'app/src/main/java/com/zadmuslim/app2/Integrity.kt')
    if not os.path.isfile(p):
        return set()
    src = open(p, encoding='utf-8', errors='replace').read()
    return set(re.findall(r'"([A-Za-z0-9_./-]+)"\s+to\s+Pair\(', src))


BLOCK_START = re.compile(r'_BLOCK_START\b')
BLOCK_END = re.compile(r'_BLOCK_END\b')
SRC_PATH = re.compile(r'([A-Za-z0-9_./-]+\.(?:js|json|tsv|txt|pack))')


def block_source_name(raw_lines, idx):
    """اسم المصدر المعلَن في `// ==== X_BLOCK_START — مولّد من <مسار>` فوق المدخل، لو موجود."""
    for j in range(idx, -1, -1):
        ln = raw_lines[j]
        if BLOCK_END.search(ln):
            return None
        if BLOCK_START.search(ln):
            m = SRC_PATH.search(ln)
            return m.group(1).split('/')[-1] if m else None
    return None


def quote_file_status(path, pinned):
    """(سبب مقبول, لا) لو الملف نص منقول بشروطه؛ (None, سبب الرفض) لو لا."""
    raw = open(path, encoding='utf-8', errors='replace').read()
    m = QUOTE_MARK.search(raw)
    if not m:
        return None, None                      # مش بيدّعي إنه ملف منقول
    reason = m.group(1).strip()
    if len(reason) < 10:
        return None, 'السبب فاضي/قصير'
    code = strip_comments(raw)
    for tok in RENDER_TOKENS:
        if tok in code:
            return None, 'فيه رمز رسم: ' + tok
    starts = [mm.start() for mm in re.finditer(r'\badd\(', code)
                        if not re.search(r'fun\s+$', code[:mm.start()])]
    if not starts:
        return None, 'مفيش add( — الشكل مش معروف للبوابة'
    raw_lines = raw.split('\n')
    for i, a in enumerate(starts):
        b = starts[i + 1] if i + 1 < len(starts) else len(code)
        block = code[a:b]
        if 'https://' in block:
            continue
        # مصدر مسمّى جوّه الشجرة، ومثبّت ببصمة — مش كلمة زي «PRIMARY»
        line = code.count('\n', 0, a)
        name = block_source_name(raw_lines, line)
        if name and name in pinned:
            continue
        return None, 'مدخل بلا مصدر منشور ولا مصدر مسمّى مثبّت (سطر %d)' % (line + 1)
    return reason, None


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
def scan(root, rules=None, allow=None):
    rules = rules if rules is not None else load_rules()
    allow = allow if allow is not None else load_allow()
    hits = []
    files = 0
    strings = 0
    dropped = []
    pinned = pinned_assets(root)
    for p, kind in scope(root):
        files += 1
        rel = os.path.relpath(p, root).replace(os.sep, '/')
        it = kt_strings(p) if kind == 'kt' else xml_strings(p)
        spans = data_literal_spans(p) if kind == 'kt' else []
        if kind == 'kt':
            reason, why = quote_file_status(p, pinned)
            if reason:
                spans = [(1, 10 ** 9)]        # الملف كله نص منقول بشروطه
            elif why:
                dropped.append((rel, why))     # ادّعى إنه منقول وسقط شرط ⇒ بيتقاس عادي
        for line, text in it:
            strings += 1
            if any(a <= line <= b for a, b in spans):
                continue
            for rid, rx, rep, rule, note in rules:
                for m in rx.finditer(text):
                    if (rel, m.group(0)) in allow:
                        continue
                    hits.append((rid, rel, line, m.group(0), rep, rule))
    return hits, files, strings, dropped


def check(root):
    try:
        rules = load_rules()
        allow = load_allow()
    except SystemExit as e:
        return 'FAIL', ['rules=0 · %s' % e]
    hits, files, strings, dropped = scan(root, rules, allow)
    head = ['scope=app/src/main+core/src/main · rules=%d · allow=%d · files=%d · strings=%d · hits=%d · quote_dropped=%d'
            % (len(rules), len(allow), files, strings, len(hits), len(dropped))]
    for rel, why in dropped:
        head.append('  QUOTE-DROPPED %s: %s ⇒ بيتقاس كنص عادي' % (rel, why))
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


def planted_count():
    """عدد الحالات المزروعة = عدد نداءات `_tree(` في السيلف تيست (بيزيد لوحده مع كل حالة)."""
    src = open(os.path.abspath(__file__), encoding='utf-8').read()
    return src.count('_tree(') - 1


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
                'fun f(): String = "اسم المؤذن القطامي"\n'
                'fun g(): String = "أذكار النوم غير متاحة الآن."\n',
            'app/src/main/res/values/strings.xml':
                '<resources>\n<string name="a">الفحص الذاتي</string>\n</resources>\n',
        })
        v, rep = check(clean)
        if v != 'PASS':
            fails.append('شجرة نظيفة رجّعت %s: %s' % (v, rep[:3]))

        # ٢) التعليق فيه الخطأ ⇒ مش نص ظاهر ⇒ PASS
        comm = os.path.join(tmp, 'comment')
        _tree(comm, {'app/src/main/java/canary/C.kt':
                     'package canary\n// الأصلى · مايقفلش · الباقى · متاحه\n'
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

        # ٦) نص جديد من الموجة التانية بعيب مزروع (تاء مربوطة) ⇒ لازم يتقفل،
        #    وبنفس الملف بالنص الصح ⇒ PASS. ده إثبات إن التغطية شاملة النصوص الجديدة.
        w2bad = os.path.join(tmp, 'w2bad')
        _tree(w2bad, {'app/src/main/java/com/zadmuslim/app2/BedtimeShortcut.kt':
                      'package com.zadmuslim.app2\n\n'
                      'internal fun missingDhikr(): String = "أذكار النوم غير متاحه الآن."\n'
                      'internal fun missingMulk(): String = "نص السوره غير متاح الآن."\n'})
        v, rep5 = check(w2bad)
        if v != 'FAIL' or not any('متاحه' in l or 'السوره' in l for l in rep5):
            fails.append('نص جديد بعيب مامسكش: %s' % v)
        w2ok = os.path.join(tmp, 'w2ok')
        _tree(w2ok, {'app/src/main/java/com/zadmuslim/app2/BedtimeShortcut.kt':
                     'package com.zadmuslim.app2\n\n'
                     'internal fun missingDhikr(): String = "أذكار النوم غير متاحة الآن."\n'
                     'internal fun missingMulk(): String = "نص السورة غير متاح الآن."\n'})
        v, rep6 = check(w2ok)
        if v != 'PASS':
            fails.append('نص جديد سليم اتقفل: %s' % rep6[:2])

        # ٧) الاستثناء لازم يكون له سبب: ملف استثناء بلا سبب ⇒ FAIL صريح
        bad_allow = os.path.join(tmp, 'allow.tsv')
        open(bad_allow, 'w', encoding='utf-8').write('app/src/main/java/x.kt\tاين\n')
        try:
            load_allow(bad_allow)
            fails.append('استثناء بلا سبب عدّى')
        except SystemExit:
            pass

        # ٨) استثناء برّه قوايم التطبيع ⇒ FAIL حتى لو السبب مكتوب
        wrong_file_allow = os.path.join(tmp, 'allow2.tsv')
        open(wrong_file_allow, 'w', encoding='utf-8').write(
            'app/src/main/java/com/zadmuslim/app2/SettingsV2.kt\tاين\tسبب مكتوب\n')
        try:
            load_allow(wrong_file_allow)
            fails.append('استثناء برّه قوايم التطبيع عدّى')
        except SystemExit:
            pass

        # ٩) ٢٠٢٦-١٢-٢١ (قرار main): قايمة المطابقة بيانات مش نص واجهة — الاتجاهين بيتزرعوا.
        #    (أ) قاموس اسمه STOP فيه الشكل غير المشكول ⇒ PASS، لأن ده شغله بالظبط.
        #    (ب) نفس الكلمة في نص بيترسم ⇒ FAIL. لو (ب) عدّت، التضييق ضعّف البوابة والباتش يترفض.
        norm = os.path.join(tmp, 'norm')
        _tree(norm, {'app/src/main/java/com/zadmuslim/app2/ZzCanaryNorm.kt':
                     'package com.zadmuslim.app2\n\n'
                     'private val STOP = setOf("اذا", "اكثر", "سوره")\n'})
        v, rep7 = check(norm)
        if v != 'PASS':
            fails.append('قاموس مطابقة اتقفل وهو بيانات: %s' % v)
        norm_ui = os.path.join(tmp, 'normui')
        _tree(norm_ui, {'app/src/main/java/com/zadmuslim/app2/ZzCanaryUi.kt':
                        'package com.zadmuslim.app2\n\n'
                        'private val STOP = setOf("اذا")\n'
                        'internal fun t(): String = "اذا كان"\n'})
        v, rep8 = check(norm_ui)
        if v != 'FAIL' or not any('اذا' in l for l in rep8):
            fails.append('نص بيترسم برّه القاموس مامسكش: %s' % v)

        # ١٠) فئة «نص منقول» — الشروط بتتفحص، والاتجاهين بيتزرعوا.
        #     (أ) ملف منقول بشروطه فيه «الى» ⇒ PASS
        quote = os.path.join(tmp, 'quote')
        _tree(quote, {'app/src/main/java/com/zadmuslim/app2/ZzQuote.kt':
                      'package com.zadmuslim.app2\n\n'
                      '// @quote-file متن مادة قانونية منقول حرفيًا من مصدره\n'
                      'object Q {\n'
                      '    fun a() { add("مادة 4", "من الموت الى الدفن", "https://a.example/4") }\n'
                      '    fun b() { add("مادة 5", "أدت شهادته الى الحكم", "https://b.example/5") }\n'
                      '}\n'})
        v, rep9 = check(quote)
        if v != 'PASS':
            fails.append('ملف منقول بشروطه اتقفل: %s' % rep9[:2])
        #     (د) مصدر مسمّى ومثبّت في الشجرة ⇒ PASS (دليل، مش كلمة «PRIMARY»)
        qnamed = os.path.join(tmp, 'qnamed')
        _tree(qnamed, {
            'app/src/main/java/com/zadmuslim/app2/Integrity.kt':
                'object Integrity {\n    val FILES = mapOf(\n'
                '        "quran.js" to Pair("aa", 10L),\n    )\n}\n',
            'app/src/main/java/com/zadmuslim/app2/ZzNamed.kt':
                'package com.zadmuslim.app2\n\n'
                '// @quote-file متن آية منقولة من المصحف المشحون\n'
                'object Q {\n'
                '    init {\n'
                '        // ==== AYAT_BLOCK_START — مولّد من app/src/main/assets/quran.js\n'
                '        add("Q4_11", "يوصيكم الله", "نص المصحف المشحون")\n'
                '        // ==== AYAT_BLOCK_END\n'
                '    }\n'
                '}\n'})
        v, rep12 = check(qnamed)
        if v != 'PASS':
            fails.append('مصدر مسمّى ومثبّت مامسكش: %s' % rep12[:2])
        #     (ه) «PRIMARY» بلا مصدر مسمّى ⇒ الملف يسقط من الفئة ⇒ FAIL
        qprim = os.path.join(tmp, 'qprim')
        _tree(qprim, {'app/src/main/java/com/zadmuslim/app2/ZzPrim.kt':
                      'package com.zadmuslim.app2\n\n'
                      '// @quote-file ادعاء مصدر بلا اسم\n'
                      'object Q {\n'
                      '    init { add("Q4_11", "من الموت الى الدفن", Verified.PRIMARY) }\n'
                      '}\n'})
        v, rep13 = check(qprim)
        if v != 'FAIL' or not any('QUOTE-DROPPED' in l for l in rep13):
            fails.append('PRIMARY بلا مصدر مسمّى عدّى: %s' % v)
        #     (ب) نفس الكلمة في ملف عادي ⇒ FAIL
        plainq = os.path.join(tmp, 'plainq')
        _tree(plainq, {'app/src/main/java/com/zadmuslim/app2/ZzPlain.kt':
                       'package com.zadmuslim.app2\n\n'
                       'internal fun t(): String = "من الموت الى الدفن"\n'})
        v, rep10 = check(plainq)
        if v != 'FAIL':
            fails.append('كلمة في ملف عادي مامسكتش: %s' % v)
        #     (ج) ملف بيدّعي إنه منقول وفيه نص بيترسم ⇒ الشرط يسقط ⇒ يتقاس ويطلع FAIL
        back = os.path.join(tmp, 'quotebackdoor')
        _tree(back, {'app/src/main/java/com/zadmuslim/app2/ZzBack.kt':
                     'package com.zadmuslim.app2\n\n'
                     '// @quote-file محاولة تمرير نص واجهة\n'
                     'object Q {\n'
                     '    fun a() { add("مادة 4", "من الموت الى الدفن", "https://a.example/4") }\n'
                     '    fun b() { Text("من الموت الى الدفن") }\n'
                     '}\n'})
        v, rep11 = check(back)
        if v != 'FAIL' or not any('QUOTE-DROPPED' in l for l in rep11):
            fails.append('باب خلفي: ملف منقول فيه Text عدّى: %s' % v)

    if fails:
        print('SELFTEST FAIL')
        for f in fails:
            print('  ' + f)
        return 1
    print('SELFTEST PASS · %d قاعدة · %d فحص مزروع · نظيفة PASS · تعليق PASS · كل قاعدة لوحدها FAIL · XML FAIL · تست PASS · نص جديد مزروع FAIL · نص جديد سليم PASS · استثناء بلا سبب مرفوض · استثناء برّه التطبيع مرفوض · قاموس بيانات PASS · نص برّه القاموس FAIL · ملف منقول PASS · كلمة في ملف عادي FAIL · ملف منقول فيه نص واجهة FAIL · مصدر مسمّى مثبّت PASS · PRIMARY بلا اسم FAIL'
          % (len(load_rules()), planted_count()))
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
