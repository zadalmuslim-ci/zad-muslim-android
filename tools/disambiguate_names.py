#!/usr/bin/env python3
# © زاد المسلم · 2026
"""اسم معروض فريد لكل كتاب ظاهر — قاعدة في البناء، مش تعديل بالإيد.

٢٠٢٦-١٢-١٢ (الأب): تلات كتب ظاهرة اسمها «الطب النبوي» (ابن القيم · الذهبي · الأصبهاني)، وبوابة
`LicencesTest.noTwoVisibleBooksShareAName` وقعت. القرار: الأول في ترتيب الكتالوج يحتفظ بالاسم،
وكل كتاب تالي بنفس الاسم بياخد « — اسم المؤلف» (شرطة، مش أقواس). والقاعدة بتتنفّذ هنا عشان كتاب
رابع بنفس الاسم بكرة يتظبّط لوحده، مش بتعديل يدوي في `oi_books.json`.

المؤلف بيتقرا من أول `note`: النص قبل أول « (» أو « — ». لو مش موجود، السكربت **بيفشل** — مفيش
لاحقة فاضية ولا اسم مخترع.

    python3 tools/disambiguate_names.py [--check]

`--check` بيطبع اللي هيتغيّر وبيرجع ١ لو فيه تغيير مستني.
"""
import json, os, re, sys

PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'main', 'assets', 'oi_books.json')


def author_of(row):
    """أول مقطع من `note` قبل « (» أو « — » — المصدر الوحيد للمؤلف في الصف."""
    note = (row.get('note') or '').strip()
    for sep in (' (', ' — ', ' - '):
        i = note.find(sep)
        if i > 0:
            return note[:i].strip()
    return note[:40].strip()


def plan(books):
    """(index, old, new) لكل صف ظاهر اسمه مكرر. الأول بيفضل زي ما هو."""
    seen = {}
    out = []
    for i, r in enumerate(books):
        if r.get('hidden') or r.get('volume_of'):
            # ٢٢ ديسمبر ٢٠٢٦: صف المجلد مش كتاب في المكتبة — `Oi.load` بيشيله (OiLib.kt:47).
            # كان السكربت بيعتبر ٦٤٥ صف مجلد «أسماء مكررة» فكان هيعيد تسميتهم كلهم.
            continue
        name = (r.get('name') or '').strip()
        if not name:
            continue
        if name in seen:
            a = author_of(r)
            if not a:
                raise SystemExit('صف %s: اسم مكرر «%s» ومفيش مؤلف يتقرا من note' % (r.get('key'), name))
            seen[name] += 1
            out.append((i, name, '%s — %s' % (name, a), r.get('key')))
        else:
            seen[name] = 1
    return out


def main():
    check = '--check' in sys.argv
    data = json.load(open(PATH, encoding='utf-8'))
    changes = plan(data['books'])
    for i, old, new, key in changes:
        print('%s: «%s» -> «%s»' % (key, old, new))
    if not changes:
        print('صفر اسم مكرر بين الصفوف الظاهرة')
        return 0
    if check:
        return 1
    for i, old, new, key in changes:
        data['books'][i]['name'] = new
    with open(PATH, 'w', encoding='utf-8') as f:
        json.dump(data, f, ensure_ascii=False, indent=1)
        f.write('\n')
    print('كتبت %d اسم' % len(changes))
    return 0


if __name__ == '__main__':
    sys.exit(main())
