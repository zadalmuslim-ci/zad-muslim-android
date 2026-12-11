#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة البند ٣٨: «عربي فقط وسنّي فقط، والنص الديني ما يتعدلش أبدًا».

البوابة بتقيس **مصدر** المحتوى، مش نصه: مفيش كتاب في الكتالوج عنوانه عنوان كتاب من مدرسة تانية.
السبب إن القياس على النص نفسه خطر: النص الديني ما يتعدلش، وأي قاعدة على الكلمات بتغلط على نص صحيح.

حد النجاح:
  DENY   عدد الكتب اللي طابقوا قائمة الاستبعاد = ٠
  NEED   الستة الصحاح موجودين في الكتالوج (بخاري · مسلم · ترمذي · أبو داود · نسائي · ابن ماجه)
  CAT    الكتالوج مقروء وعدد كتبه > ٠ (ملف غايب = غير مقيس = FAIL، مش PASS)

المطابقة **بالمساواة بعد التطبيع** (شيل التشكيل والهمزات و«ال» التعريف والمسافات)، مش بالبحث في النص:
«الكافي» عنوان لكتاب شيعي ولابن القيم وكتاب في فقه الحنابلة، فالبحث الحرّ بيلاقي التلاتة. عشان كده كل
سطر في قائمة الاستبعاد بياخد شرط مؤلف اختياري، والكتاب ما بيتمسحش ولا بيتعدل — البوابة بترفض المصدر.

الاستخدام:
  python3 gate_sunni_sources.py --tree /path/to/tree        # يقيس الشجرة
  python3 gate_sunni_sources.py --selftest                  # ٧ حالات مصنوعة
"""
import argparse, json, os, re, sys, tempfile

CATALOG = 'app/src/main/assets/oi_books.json'

# (عنوان مستبعد بعد التطبيع, شرط مؤلف اختياري بعد التطبيع, السبب)
DENY = [
    ('بحار الانوار', None, 'موسوعة حديثية شيعية (المجلسي)'),
    ('نهج البلاغة', None, 'مجموعة منسوبة للإمام علي بجمع الشريف الرضي — أدب شيعي'),
    ('من لا يحضره الفقيه', None, 'من كتب الحديث الشيعية الأربعة (الصدوق)'),
    ('تهذيب الاحكام', None, 'من كتب الحديث الشيعية الأربعة (الطوسي)'),
    ('الاستبصار', None, 'من كتب الحديث الشيعية الأربعة (الطوسي)'),
    ('عيون اخبار الرضا', None, 'من كتب الحديث الشيعية (الصدوق)'),
    ('الكافي', 'الكليني', 'أصول الكافي للكليني — أصل الحديث الشيعي'),
    ('اصول الكافي', None, 'أصول الكافي للكليني'),
    ('روضة الكافي', None, 'روضة الكافي للكليني'),
    ('الارشاد', 'المفيد', 'الإرشاد للمفيد — عقائد شيعية'),
    ('شرح نهج البلاغة', None, 'شرح ابن أبي الحديد المعتزلي الشيعي'),
]

# الكتب الستة: لازم يكونوا موجودين، وإلا البوابة بتقرا كتالوج غلط وبتقول PASS على الفاضي.
NEED = ['صحيح البخاري', 'صحيح مسلم', 'سنن الترمذي', 'سنن ابي داود', 'سنن النسائي', 'سنن ابن ماجه']

AR_DIACRITICS = re.compile('[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640]')


def norm(s):
    """تطبيع عربي للمقارنة: بلا تشكيل، بلا همزات، بلا «ال» التعريف، بلا مسافات ولا ترقيم."""
    s = AR_DIACRITICS.sub('', str(s or ''))
    s = re.sub('[إأآا]', 'ا', s)
    s = s.replace('ى', 'ي').replace('ة', 'ه').replace('ؤ', 'و').replace('ئ', 'ي')
    s = re.sub('[^\w\u0600-\u06ff]+', ' ', s)
    words = [w for w in s.split() if w and w != 'ال']
    return ' '.join(words)


def load_books(path):
    d = json.load(open(path, encoding='utf-8'))
    books = d.get('books') if isinstance(d, dict) else d
    return books or []


def scan(books):
    """(المطابقات المستبعدة, الغائب من الستة, عدد الكتب)."""
    hit = []
    for b in books:
        name = b.get('name') or b.get('title') or ''
        author = b.get('author') or b.get('aka') or ''
        if not isinstance(author, str):
            author = ' '.join(map(str, author)) if isinstance(author, (list, tuple)) else str(author)
        nn, na = norm(name), norm(author)
        for title, need_author, why in DENY:
            if nn == title or nn.startswith(title + ' '):
                if need_author and need_author not in na:
                    continue  # عنوان مشترك: «الكافي في فقه الإمام أحمد» مش كتاب الكليني
                hit.append((b.get('key', '?'), name, why))
    present = {norm(b.get('name') or b.get('title') or '') for b in books}
    missing = [t for t in NEED if norm(t) not in present]
    return hit, missing, len(books)


def verdict(hit, missing, count):
    if count <= 0:
        return False, 'CAT: غير مقيس — الكتالوج فاضي أو مش مقروء'
    ok = not hit and not missing
    return ok, ('DENY: hits=%d · NEED: missing=%d · CAT: books=%d · %s'
                % (len(hit), len(missing), count, 'PASS' if ok else 'FAIL'))


def run(tree):
    path = os.path.join(tree, CATALOG)
    if not os.path.isfile(path):
        return False, ['CAT: غير مقيس — مش لاقي ' + CATALOG, 'VERDICT: FAIL']
    hit, missing, count = scan(load_books(path))
    ok, line = verdict(hit, missing, count)
    lines = [line]
    for k, n, why in hit[:20]:
        lines.append('  مستبعد: %s · %s · %s' % (k, n, why))
    for t in missing:
        lines.append('  ناقص من الستة: ' + t)
    lines.append('VERDICT: %s' % ('PASS' if ok else 'FAIL'))
    return ok, lines


def selftest():
    root = tempfile.mkdtemp(prefix='g38_')
    os.makedirs(os.path.join(root, 'app/src/main/assets'))
    cat = os.path.join(root, 'app/src/main/assets/oi_books.json')
    six = [{'key': 'k%d' % i, 'name': n} for i, n in enumerate(NEED)]

    def write(books):
        json.dump({'books': books}, open(cat, 'w', encoding='utf-8'), ensure_ascii=False)

    cases = [
        ('كتالوج نظيف + الستة', six + [{'key': 'x1', 'name': 'رياض الصالحين'}], True),
        ('كتاب شيعي بالعنوان', six + [{'key': 'bad1', 'name': 'بحار الأنوار'}], False),
        ('الكافي للكليني', six + [{'key': 'bad2', 'name': 'الكافي', 'author': 'محمد بن يعقوب الكليني'}], False),
        ('الكافي الحنبلي — مش مستبعد', six + [{'key': 'ok1', 'name': 'الكافي في فقه الإمام المبجل أحمد بن حنبل'}], True),
        ('الجواب الكافي لابن القيم — مش مستبعد', six + [{'key': 'ok2', 'name': 'الجواب الكافي (الداء والدواء) لابن القيم'}], True),
        ('كتالوج ناقص الستة', [{'key': 'x', 'name': 'رياض الصالحين'}], False),
        ('الكتالوج مش موجود', None, False),
    ]

    caught = 0
    for name, books, expect in cases:
        if books is None:
            if os.path.isfile(cat):
                os.remove(cat)
        else:
            write(books)
        ok, _lines = run(root)
        got = (ok == expect)
        caught += got
        print('  %-46s expect=%-4s got=%-4s %s' % (name, 'PASS' if expect else 'FAIL',
                                                   'PASS' if ok else 'FAIL', 'ok' if got else 'WRONG'))
    import shutil
    shutil.rmtree(root, ignore_errors=True)
    print('SELFTEST: cases=%d · correct=%d · verdict=%s' % (len(cases), caught, 'PASS' if caught == len(cases) else 'FAIL'))
    return caught == len(cases)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        sys.exit(0 if selftest() else 1)
    ok, lines = run(a.tree)
    print('\n'.join(lines))
    sys.exit(0 if ok else 1)


if __name__ == '__main__':
    main()
