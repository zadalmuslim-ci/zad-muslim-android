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


AR = "٠١٢٣٤٥٦٧٨٩"


def ar_num(n):
    return "".join(AR[int(d)] for d in str(n))


def plan(books):
    """(index, old, new, key) لكل صف ظاهر اسمه مكرر. الأول بيفضل زي ما هو.

    ٢٢ ديسمبر ٢٠٢٦ (قرار الأب): اللاحقة **«— نسخة ٢»** — عربية، صادقة، ومتسقة مع ملاحظة
    `ry12014` («نسخة تانية من نفس الكتاب»). قبل كده كانت «— اسم المؤلف»، ووقعت لأن
    الصفوف المكررة كلها لنفس المؤلف (الطب النبوي لابن القيم في الصفين) فماكانتش بتفرّق.
    """
    seen = {}
    out = []
    for i, r in enumerate(books):
        if r.get('hidden') or r.get('volume_of') or r.get('alias') is not None:
            # ٢٢ ديسمبر ٢٠٢٦: صف المجلد مش كتاب في المكتبة — `Oi.load` بيشيله (OiLib.kt:47).
            # وصف المرادف كمان مش كتاب: `kalila` مرادف لـ`omr`، فكان السكربت هيعيد تسمية
            # `omr` (كتاب ماله نسخة تانية) لأن المرادف بيشاركه الاسم.
            continue
        name = (r.get('name') or '').strip()
        if not name:
            continue
        if name in seen:
            seen[name] += 1
            out.append((i, name, '%s — نسخة %s' % (name, ar_num(seen[name])), r.get('key')))
        else:
            seen[name] = 1
    return out


def main():
    check = '--check' in sys.argv
    raw = open(PATH, encoding='utf-8').read()
    data = json.loads(raw)
    changes = plan(data['books'])
    for i, old, new, key in changes:
        print('%s: «%s» -> «%s»' % (key, old, new))
    if not changes:
        print('صفر اسم مكرر بين الصفوف الظاهرة')
        return 0
    if check:
        return 1
    # تعديل نصي: الكتالوج ملف مضغوط (`"key":"x"` بلا مسافات)، فـjson.dump بيعيد تنسيق
    # الـ٩٣٩ صف كلهم ويدفن التغيير الحقيقي في ٩٠٠ سطر فرق. بنلمس قيمة `name` في صفها بس.
    out = raw
    for i, old, new, key in changes:
        at = out.find('"key":"%s"' % key)
        if at < 0:
            raise SystemExit('مفتاح مش موجود في النص: %s' % key)
        nxt = out.find('"key":"', at + 1)
        end = nxt if nxt > 0 else len(out)
        span = out[at:end]
        old_field = '"name":"%s"' % old
        if old_field not in span:
            raise SystemExit('اسم مش مطابق في صف %s: %s' % (key, old))
        out = out[:at] + span.replace(old_field, '"name":"%s"' % new, 1) + out[end:]
    check_data = json.loads(out)
    with open(PATH, 'w', encoding='utf-8') as f:
        f.write(out)
    print('كتبت %d اسم' % len(changes))
    return 0


if __name__ == '__main__':
    sys.exit(main())
