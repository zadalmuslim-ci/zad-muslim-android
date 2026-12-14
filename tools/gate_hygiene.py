#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G_HYGIENE — خمس بوابات على شغل الوكلاء نفسه، مش على التطبيق.

كل واحدة اتولدت من غلطة حقيقية في 2026-12-13:

  A) باتش فيه `tmp/` أو مسار مطلق مؤقت ⇒ الملف بيتسرّب للريبو.
  B) باتش ناقص ملفات: عدد `^diff --git` أقل من عدد الملفات المتغيّرة ⇒ ملف جديد مااتضمّنش (`git add -N` منسي).
  C) regex ببدائل: الأطول لازم يكون الأول، وإلا البديل القصير بيقطع الطويل.
  D) `\\b` حوالين نص عربي: في JVM حدود الكلمة ASCII، فـ`\\b` مابيمسكش عربي ⇒ القاعدة بتعدّي بالسكوت.
  E) أداة قياس على نص فيه `\\u0621`: لازم ترجّعه صح (كاناري على التطبيع نفسه).

الاستخدام:
  gate_hygiene.py [TREE] [--patch FILE]...
كود الخروج: 0 PASS · 1 FAIL
"""
import argparse
import os
import re
import subprocess
import sys

ARABIC = re.compile(r'[\u0600-\u06FF]')


def check_patch_paths(patch):
    """A: مسارات مؤقتة أو مطلقة."""
    bad = []
    for ln in open(patch, encoding='utf-8', errors='replace'):
        if ln.startswith('diff --git') or ln.startswith('+++') or ln.startswith('---'):
            if re.search(r'\b(tmp|temp)/', ln) or re.search(r'\s/[a-z]+/tmp/', ln):
                bad.append(ln.strip()[:120])
    return bad


def check_patch_file_count(patch, tree=None):
    """B: عدد الملفات في الباتش لازم يساوي عدد الملفات المتغيّرة فعليًا (لو الشجرة معروفة)."""
    n_diff = sum(1 for ln in open(patch, encoding='utf-8', errors='replace') if ln.startswith('diff --git'))
    if tree and os.path.exists(os.path.join(tree, '.git')):
        try:
            out = subprocess.run(['git', '-C', tree, 'status', '--porcelain'],
                                 capture_output=True, text=True).stdout
            n_tree = len([l for l in out.splitlines() if l.strip()])
            if n_tree and n_diff != n_tree:
                return ['الباتش فيه %d ملف والشجرة فيها %d متغيّر' % (n_diff, n_tree)]
        except Exception:
            pass
    return []


def _resolve_literals(lines, i, fname):
    """يرجّع قائمة البدائل لو كانت حرفية، أو None لو ديناميكية.

    2026-12-13: الفحص القديم كان شكلي — أي `'|'.join(` في سياق regex كان بيتحسب غلطة.
    مقيس على 80 كتاب (43.6M حرف) و30038 مطابقة: صفر فرق في السلوك. الترتيب بيأثر
    لما بديل قصير يكون بادئة لبديل طويل **وبس**. الفحص بقى بيسأل السؤال ده.
    """
    ln = lines[i - 1]
    lits = re.findall(r'"([^"]{1,80})"|\'([^\']{1,80})\'', ln)
    lits = [a or b for a, b in lits]
    # "|".join(NAME) → اقرأ تعريف NAME من نفس الملف
    m = re.search(r'["\']\|["\']\.join\(\s*([A-Za-z_]\w*)\s*\)', ln)
    if m:
        name = m.group(1)
        # 2026-12-14: النافذة الـ٢٠ سطر كانت بتلمّ حرفيات من تعريفات تانية جنب التعريف،
        # فبتخترع «بادئة» مش موجودة (apple_limits: MIN_TOKENS عنده صفر بادئات مقيسة).
        # بنقرا التعريف نفسه من الـAST: القيمة الحرفية للسلسلة/الصف بس.
        got = _ast_literals('\n'.join(lines), name)
        if got is None:
            return None
        lits = got
    if not lits:
        return None
    # أنماط regex فيها ميتاكاراكترز: البادئة الحرفية مش دليل — نسيبها للفحص الديناميكي
    if any(re.search(r'[\\^$.*+?\[\](){}]', x) for x in lits):
        return None
    return lits




def _ast_literals(src, name):
    """حرفيات NAME من الـAST (تسلسل أو مجموعة)، أو None لو مش حرفية."""
    import ast as _ast
    try:
        tree = _ast.parse(src)
    except SyntaxError:
        return None
    for node in tree.body:
        tgt = None
        if isinstance(node, _ast.Assign) and len(node.targets) == 1:
            tgt = node.targets[0]
        elif isinstance(node, _ast.AnnAssign):
            tgt = node.target
        if not isinstance(tgt, _ast.Name) or tgt.id != name:
            continue
        val = node.value
        if isinstance(val, _ast.Call) and isinstance(val.func, _ast.Name) and val.func.id == 'set':
            val = val.args[0] if val.args else None
        try:
            v = _ast.literal_eval(val)
        except Exception:
            return None
        if isinstance(v, str):
            return [v]
        try:
            return [x for x in v if isinstance(x, str) and x and x != '|']
        except TypeError:
            return None
    return None


def _strip_trailing_comment(ln):
    """التعليق اللي في آخر سطر كود مش كود.

    2026-12-14: البوابة كانت بتمسك نفسها على السطر
    `continue  # … «"|".join(NAME)» …` — التعليق بيشرح النمط، مش بيستخدمه.
    """
    out = []
    q = None
    i = 0
    while i < len(ln):
        c = ln[i]
        if q:
            out.append(c)
            if c == '\\' and i + 1 < len(ln):
                out.append(ln[i + 1]); i += 2; continue
            if c == q:
                q = None
        elif c in '"\'':
            q = c; out.append(c)
        elif c == '#':
            break
        else:
            out.append(c)
        i += 1
    return ''.join(out)


def _can_match_empty(tail):
    """هل الذيل بعد مجموعة البدائل يقدر يطابق نصًا فاضيًا؟

    2026-12-14 (قاعدة main): البديل القصير عيب **فقط** لو الذيل يقدر يطابق فاضي.
    لو الذيل محتاج حرف واحد على الأقل، الـregex بيرجع للبديل الطويل والترتيب مالوش أثر:
    `(?:الناشر|الناشرون)\s*:` على «الناشرون:» بيرجع ويطابق الطويل. مقيس.
    """
    t = tail or ''
    i = 0
    while i < len(t):
        c = t[i]
        if c in '^$':
            i += 1; continue
        if c == '\\':
            if i + 1 >= len(t):
                return False
            e = t[i + 1]
            j = i + 2
            if e in 'bBAZ':
                i = j; continue
            if j < len(t) and t[j] in '*?':
                i = j + 1; continue
            if j < len(t) and t[j] == '{':
                k = t.find('}', j)
                if k > 0 and t[j + 1:j + 2] == '0':
                    i = k + 1; continue
            return False
        if c in '*?':
            i += 1; continue
        if c == '{':
            k = t.find('}', i)
            if k < 0:
                return False
            body = t[i + 1:k]; i = k + 1
            if body.startswith('0'):
                continue
            return False
        if c == '[':
            k = t.find(']', i)
            if k < 0:
                return False
            j = k + 1
            if j < len(t) and t[j] in '*?':
                i = j + 1; continue
            return False
        if c == '(':
            d = 0; j = i
            while j < len(t):
                if t[j] == '(':
                    d += 1
                elif t[j] == ')':
                    d -= 1
                    if d == 0:
                        break
                j += 1
            else:
                return False
            j += 1
            if j < len(t) and t[j] in '*?':
                i = j + 1; continue
            return False
        j = i + 1
        if j < len(t) and t[j] in '*?':
            i = j + 1; continue
        return False
    return True


def _tail_after_group(lines, i, p):
    """الذيل اللي بعد البدائل: بعد `%s`، أو بعد المتغير اللي شايل الـjoin."""
    ln = _strip_trailing_comment(lines[i - 1])
    tail = None
    m = re.search(r'%s', ln)
    if m:
        tail = ln[m.end():]
    else:
        mv = re.search(r'["\']\|["\']\.join\(\s*([A-Za-z_]\w*)', ln)
        ma = re.search(r'^\s*([A-Za-z_]\w*)\s*=\s*["\']\|["\']\.join', ln)
        name = ma.group(1) if ma else (mv.group(1) if mv else None)
        if name:
            for j in range(max(0, i - 1), min(len(lines), i + 6)):
                src = _strip_trailing_comment(lines[j])
                for um in re.finditer(r'\b' + re.escape(name) + r'\b', src):
                    after = src[um.end():]
                    a2 = after.lstrip()
                    if a2.startswith('+'):   # `r'...(' + ALT + r')\s*:'` — الذيل في الحرفي اللي بعد الـ+
                        m2 = re.match(r"[rbuRBU]?['\"](.*)", a2[1:].lstrip())
                        if m2:
                            tail = m2.group(1)
                            break
                        continue
                    if a2.startswith('%') or a2.startswith('='):
                        continue
                    if after and after[0] in ') \t':
                        tail = after
                        break
                if tail:
                    break
    if tail is None:
        return None
    # اقطع عند قافلة الحرفي: اللي بعد علامة التنصيص ده كود مش regex
    cut = []
    esc = False
    for ch in tail:
        if esc:
            cut.append(ch); esc = False; continue
        if ch == '\\':
            cut.append(ch); esc = True; continue
        if ch in '"\'':
            break
        cut.append(ch)
    tail = ''.join(cut).lstrip()
    # اقفل قوس المجموعة نفسه: `(%s)` أو `(?:%s)`
    if tail.startswith(')'):
        tail = tail[1:]
    if tail[:2] == '\\b' or tail[:1] in ('\\',):
        pass
    return tail

def check_alternation(root):
    """C: `'|'.join(` بلا ترتيب بالأطول **وفيه بديل بادئة لبديل** = بديل قصير بيقطع طويل."""
    bad = []
    for dp, _dn, fn in os.walk(os.path.join(root, 'tools')):
        for f in fn:
            if not f.endswith('.py'):
                continue
            p = os.path.join(dp, f)
            src_txt = open(p, encoding='utf-8', errors='replace').read()
            lines = src_txt.split('\n')
            # 2026-12-14: نص الشرح مش كود. سطور الـdocstring كانت بتتحسب بدائل regex
            # (البوابة كانت بتمسك نفسها في شرح `_resolve_literals`). بنعدّي سطور
            # النصوص متعددة الأسطر بالـtokenizer بدل تخمين علامات التنصيص.
            prose = set()
            try:
                import io, tokenize as _tok
                for tk in _tok.generate_tokens(io.StringIO(src_txt).readline):
                    if tk.type == _tok.STRING and tk.end[0] > tk.start[0]:
                        prose.update(range(tk.start[0], tk.end[0] + 1))
            except Exception:
                prose = set()
            for i, ln in enumerate(lines, 1):
                if i in prose:
                    continue
                code = _strip_trailing_comment(ln)
                if not code.strip() or code.strip().startswith('#'):
                    continue  # تعليق مش كود — «"|".join(NAME)» في شرح مش بديل regex
                ln = code
                if not (("'|'.join(" in ln or '"|".join(' in ln)):
                    continue
                # 2026-12-13: الأداة كانت بتمسك **نفسها** — السطر اللي بيدوّر على النمط فيه النمط
                # كنص بين علامتين. ده مش بديل regex، ده إبرة بحث. مقيس: مشكلتين كاذبتين من 6.
                if re.search(r'["\']\|["\']\.join\(["\']', ln):
                    continue
                ctx = '\n'.join(lines[max(0, i - 1):i + 20])
                if not re.search(r'\bre\.(compile|search|findall|sub|match|fullmatch)|_re\.', ctx):
                    continue
                near = '\n'.join(lines[max(0, i - 4):i])
                if 'reverse=True' in ln or 'key=len' in ln or 'key=len' in near or 'reverse=True' in near:
                    continue  # مرتّب فعلًا — الترتيب على السطر اللي فوق مش غلطة
                # 2026-12-14 (قاعدة main): البادئة لوحدها مش عيب. العيب = بادئة **و**ذيل
                # يقدر يطابق فاضي. غير كده الـregex بيرجع للبديل الطويل، والترتيب مالوش أثر.
                tail = _tail_after_group(lines, i, p)
                if tail is None:
                    bad.append('%s:%d  join بلا ترتيب بالأطول (سياق regex، الذيل مش مقروء)'
                               % (os.path.relpath(p, root), i))
                    continue
                if not _can_match_empty(tail):
                    continue  # الذيل محتاج حرف ⇒ البديل القصير مش بيكسب (مقيس)
                lits = _resolve_literals(lines, i, p)
                if lits is not None:
                    pair = [(a, b) for a in lits for b in lits if a != b and b.startswith(a)]
                    if not pair:
                        continue  # مفيش بادئة ⇒ الترتيب مابيغيّرش حاجة (مقيس)
                bad.append('%s:%d  join بلا ترتيب بالأطول والذيل يقدر يطابق فاضي (سياق regex)'
                           % (os.path.relpath(p, root), i))
    return bad


def check_arabic_word_boundary(root):
    """D: `\\b` **ملاصق** لحرف عربي — في JVM مابيمسكش عربي.

    2026-12-13 (عيب مقيس): الفحص القديم كان بيحمرّ على أي سطر فيه `\\b` وفيه عربي في أي
    مكان — فـ`\\b15\\b` حوالين أرقام مع تعليق عربي على نفس السطر كان بيتحسب غلطة،
    والسطر اللي بيطلع في التقرير مكانش فيه العيب. الفحص بقى على **الجوار**: الحرف اللي
    قبل `\\b` أو بعده عربي. والتقرير بيطبع نص السطر نفسه، مش رقم لوحده.
    """
    bad = []
    for dp, _dn, fn in os.walk(os.path.join(root, 'tools')):
        for f in fn:
            if not f.endswith('.py'):
                continue
            p = os.path.join(dp, f)
            lines = open(p, encoding='utf-8', errors='replace').read().split('\n')
            for i, ln in enumerate(lines, 1):
                if r'\b' not in ln:
                    continue
                hit = False
                for m in re.finditer(r'\\b', ln):
                    before = ln[m.start() - 1] if m.start() > 0 else ''
                    after = ln[m.end()] if m.end() < len(ln) else ''
                    if (before and ARABIC.match(before)) or (after and ARABIC.match(after)):
                        hit = True
                        break
                if not hit:
                    continue
                text = ln.strip()
                if not text:
                    bad.append('%s:%d  \\b على عربي  || <سطر فاضي>' % (os.path.relpath(p, root), i))
                    continue
                bad.append('%s:%d  \\b على عربي  || %s' % (os.path.relpath(p, root), i, text[:120]))
    return bad


def check_arabic_roundtrip(root):
    """E: التطبيع لازم يرجّع حرف عربي فيه \\u0621 (ألف مد)."""
    sys.path.insert(0, os.path.join(root, 'tools'))
    try:
        import measure
    except Exception as e:
        return ['measure.py مش بيتحمّل: %s' % e]
    probe = '\u0621\u0644\u0645 \u0645\u062d\u0645\u062f'          # «الم محمد» مع ألف مد
    n = measure.words(probe)
    if n <= 0:
        return ['measure.words رجّع %d على نص فيه \\u0621 — التطبيع بياكل الحرف' % n]
    return []


BASELINE = os.path.join('tools', 'HYGIENE_BASELINE.tsv')


def _baseline(root):
    """(set, declared) — العدد المعلن في الهيدر لازم يساوي عدد الصفوف.

    2026-12-13 (قرار main): خط أساس ثابت للأبد = نفس الإخفاء اللي رفضناه في الكتب. فالعدد
    المعلن `# count=N` لازم يطابق الصفوف، وأي صف بيتصلح لازم يتشال من الملف مع تحديث N.
    """
    p = os.path.join(root, BASELINE)
    if not os.path.isfile(p):
        return set(), None
    rows, declared = set(), None
    for ln in open(p, encoding='utf-8'):
        if ln.startswith('# count='):
            try:
                declared = int(ln.split('=', 1)[1].strip())
            except ValueError:
                declared = None
            continue
        if ln.startswith('#') or not ln.strip():
            continue
        rows.add(ln.split('\t')[0].strip())
    return rows, declared


def check_wholesale_replacement(patch):
    """F: باتش بيحذف ملف قائم ويستبدله — حصل مرتين النهاردة (preflight.sh · measure.py)."""
    bad, cur, dels = [], None, 0
    for ln in open(patch, encoding='utf-8', errors='replace'):
        if ln.startswith('diff --git'):
            if cur and dels > 50:
                bad.append('%s: %d سطر محذوف — استبدال مش تعديل' % (cur, dels))
            cur, dels = ln.split(' b/')[-1].strip(), 0
        elif ln.startswith('-') and not ln.startswith('---'):
            dels += 1
    if cur and dels > 50:
        bad.append('%s: %d سطر محذوف — استبدال مش تعديل' % (cur, dels))
    return bad


def check(root, patches=()):
    problems = []
    for p in patches:
        problems += ['A: ' + x for x in check_patch_paths(p)]
        problems += ['B: ' + x for x in check_patch_file_count(p, root)]
        problems += ['F: ' + x for x in check_wholesale_replacement(p)]
    # C وD: خط أساس للموجود قبل النهاردة؛ الجديد بس هو اللي بيفشل (زي G226).
    base, declared = _baseline(root)
    if declared is not None and declared != len(base):
        problems.append('خط الأساس: المعلن %d والصفوف %d — العدد لازم يتحدّث مع كل صف بيتشال'
                        % (declared, len(base)))
    problems += ['C: ' + x for x in check_alternation(root) if x.split('  ')[0] not in base]
    # 2026-12-13 (main، بمخرج مقيس): قاعدة `\b` جنب عربي **ميتة** — `re.search(r"عن\b", "عن قال")`
    # بيتطابق و«عنقال» مابيتطابقش. `\w` يونيكودي افتراضيًا. اتشالت بدل ما تتظبط، لأن تعليم
    # السليم = عيب جديد. الشرط الوحيد اللي يرجّعها: ملف فيه `re.ASCII` أو نمط bytes.
    problems += ['E: ' + x for x in check_arabic_roundtrip(root)]
    if problems:
        return False, '%d مشكلة: %s' % (len(problems), ' · '.join(problems[:6]))
    return True, 'صفر مشكلة (باتشات=%d)' % len(patches)


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument('tree', nargs='?', default='.')
    ap.add_argument('--patch', action='append', default=[])
    a = ap.parse_args(argv)
    ok, why = check(a.tree, a.patch)
    print(('PASS' if ok else 'FAIL') + ' - G_HYGIENE: ' + why)
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main())
