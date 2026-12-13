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
        d = re.compile(r'^\s*' + re.escape(name) + r'\s*=\s*[\[\(]', re.M)
        mm = d.search('\n'.join(lines))
        if mm:
            base = '\n'.join(lines).count('\n', 0, mm.start())
            block = lines[base:base + 20]
            lits = []
            for bl in block:
                for a, b in re.findall(r'"([^"]{1,80})"|\'([^\']{1,80})\'', bl):
                    lits.append(a or b)
            lits = [x for x in lits if x and x not in ('|',)]
        else:
            return None
    if not lits:
        return None
    # أنماط regex فيها ميتاكاراكترز: البادئة الحرفية مش دليل — نسيبها للفحص الديناميكي
    if any(re.search(r'[\\^$.*+?\[\](){}]', x) for x in lits):
        return None
    return lits


def check_alternation(root):
    """C: `'|'.join(` بلا ترتيب بالأطول **وفيه بديل بادئة لبديل** = بديل قصير بيقطع طويل."""
    bad = []
    for dp, _dn, fn in os.walk(os.path.join(root, 'tools')):
        for f in fn:
            if not f.endswith('.py'):
                continue
            p = os.path.join(dp, f)
            lines = open(p, encoding='utf-8', errors='replace').read().split('\n')
            for i, ln in enumerate(lines, 1):
                if ln.strip().startswith('#'):
                    continue  # تعليق مش كود — «"|".join(NAME)» في شرح مش بديل regex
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
                lits = _resolve_literals(lines, i, p)
                if lits is not None:
                    pair = [(a, b) for a in lits for b in lits if a != b and b.startswith(a)]
                    if not pair:
                        continue  # مفيش بادئة ⇒ الترتيب مابيغيّرش حاجة (مقيس)
                bad.append('%s:%d  join بلا ترتيب بالأطول (سياق regex)' % (os.path.relpath(p, root), i))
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
