#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""fill_ibnqy_death.py — يكمّل المؤلف وسنة الوفاة لكتب ابن قيم الجوزية في الكتالوج.

ليه (٢١ ديسمبر ٢٠٢٦، مقيس): من ٣٣٢ كتاب، ٨٠ بيقولوا «المؤلف غير موثّق» على الغلاف وسنتهم مش
موجودة، وكلهم `ibnqy*` (كتب ابن قيم). الكتالوج نفسه بيقول في تصنيف `ibnqy`:
«مؤلفات ابن قيم الجوزية (ت ٧٥١هـ)» — فالرقم مكتوب في الملف، مش مخمّن.

الطريق: نفس اللي ١٨٦ كتاب شغالين بيه — السنة في أول `note` بصيغة `(ت ٥٦٢هـ)`، والاسم في
`author_ar`. القارئ (`BookCover.yearsOf`) بيقرا القوس من أي مكان في النص، و`authorOf` بيقرا
`author_ar` الأول.

idempotent: أي صف عنده `(ت …)` في `note` أو عنده `author_ar` بيتخطّى. تشغيله مرتين مش بيضاعف حاجة.

    python3 tools/fill_ibnqy_death.py [root] [--check]
    --check  ما بيكتبش: بيقول كام صف ناقص ويرجع 1 لو فيه (للبوابة)
"""
import json
import os
import re
import sys

PREFIX = 'ibnqy'
AUTHOR = 'ابن قيم الجوزية'
DEATH = '751'
NOTE_TAG = '(ت ٧٥١هـ)'
HAS_T = re.compile(r'\(ت\s*[0-9٠-٩]')


def main(argv):
    args = [a for a in argv if not a.startswith('--')]
    root = args[0] if args else '.'
    path = os.path.join(root, 'app', 'src', 'main', 'assets', 'oi_books.json')
    doc = json.load(open(path, encoding='utf-8'))
    rows = doc['books']
    need_note = need_author = 0
    touched = 0
    for r in rows:
        if not str(r.get('key', '')).startswith(PREFIX):
            continue
        if r.get('volume_of'):
            continue
        note = r.get('note') or ''
        miss_note = not HAS_T.search(note)
        miss_author = not (r.get('author_ar') or '').strip()
        if miss_note:
            need_note += 1
        if miss_author:
            need_author += 1
        if not (miss_note or miss_author):
            continue
        if miss_note:
            r['note'] = NOTE_TAG + (' ' + note if note else '')
        if miss_author:
            r['author_ar'] = AUTHOR
        touched += 1
    print('IBNQY rows=%d · ناقص السنة=%d · ناقص المؤلف=%d · اتعدّل=%d'
          % (sum(1 for r in rows if str(r.get('key', '')).startswith(PREFIX) and not r.get('volume_of')),
             need_note, need_author, touched))
    if '--check' in argv:
        return 1 if (need_note or need_author) else 0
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
