#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""fill_cover_authors.py — أسماء المؤلفين المؤكدة من صفحة عنوان الكتاب نفسه.

المصدر: أول أقسام كل كتاب في `assets/vol/data/oi_lz/<key>01.lzma`. مش تراجم، ومش تخمين من
العنوان — النص اللي الكتاب نفسه بيبدأ بيه:

    ojc  سير أعلام النبلاء      «المؤلف: شمس الدين أبو عبد الله محمد بن أحمد بن عثمان بن ق…»  ← الذهبي
    omi  المجموع               «# المجموع للنووي = كتاب الطهارة»                              ← النووي
    omm  حلية الأولياء          «…بن مهران الأصبهاني رحمه الله»                               ← أبو نعيم الأصبهاني
    olf  صحيح ابن حبان          «الفصل الأول: ترجمة ابن حبان رحمه الله»                        ← ابن حبان
    ole  مصنف ابن أبي شيبة      «حدثنا أبو بكر عبد الله بن محمد بن أبي شيبة»                    ← ابن أبي شيبة
    omd  المغني                خطبة المؤلف على مختصر الخرقي                                   ← ابن قدامة
    omh  المحلى                «خطبة المؤلف وموضوع الكتاب»                                   ← ابن حزم

**اللي مش هنا مقصود:** `ikmal` (صفحته بتسمّي مسلم، ومسلم صاحب الأصل مش مؤلف الإكمال) و
`taht` (المزي صاحب التهذيب، وابن حجر اللي هذّبه) — الاتنين يتسيبوا «غير موثّق» لحد مصدر يحدد.

idempotent: بيكتب بس على صف `author_ar` بتاعه فاضي.

    python3 tools/fill_cover_authors.py [root] [--check]
"""
import json
import os
import sys

NAMES = {
    'ojc': 'الذهبي',
    'omi': 'النووي',
    'omm': 'أبو نعيم الأصبهاني',
    'olf': 'ابن حبان',
    'ole': 'ابن أبي شيبة',
    'omd': 'ابن قدامة',
    'omh': 'ابن حزم',
}


def main(argv):
    args = [a for a in argv if not a.startswith('--')]
    root = args[0] if args else '.'
    path = os.path.join(root, 'app', 'src', 'main', 'assets', 'oi_books.json')
    doc = json.load(open(path, encoding='utf-8'))
    touched = 0
    seen = 0
    for r in doc['books']:
        k = r.get('key')
        if k not in NAMES or r.get('volume_of'):
            continue
        seen += 1
        if (r.get('author_ar') or '').strip():
            continue
        r['author_ar'] = NAMES[k]
        touched += 1
    print('AUTHORS صفوف=%d · اتعدّل=%d' % (seen, touched))
    if '--check' in argv:
        return 1 if touched else 0
    if not touched:
        print('مفيش تغيير — الملف زي ما هو')
        return 0
    out = json.dumps(doc, ensure_ascii=False, separators=(',', ':'))
    with open(path, 'w', encoding='utf-8') as f:
        f.write(out)
    print('اتكتب: %d بايت' % len(out))
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
