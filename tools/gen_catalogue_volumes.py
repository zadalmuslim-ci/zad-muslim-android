#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""مولّد عدد الأجزاء في كتالوج الكتب — الرقم من الشجرة، مش مكتوب بالإيد.

    python3 tools/gen_catalogue_volumes.py <tree> --check    # ١ = الكتالوج متأخر عن الشجرة
    python3 tools/gen_catalogue_volumes.py <tree> --write    # يكتب الموجود فعلًا

**ليه مولّد مش تصحيح يدوي:** الكتالوج كان بيعلن `n` (عدد الأجزاء) و`assets/vol/data/oi_lz`
بيشيل الأجزاء. أول ما الاتنين يختلفوا، القارئ بيدوّر على جزء مش موجود و«الكتاب مش بيفتح».
الرقم اللي بيتكتب بالإيد بيتأخر عن الملفات، فالحل إن الرقم يتولّد من الملفات نفسها في كل مرة.

القاعدة:
  • المجلدات الموجودة = الملفات `%s%02d.lzma` (والـ`_idx.lzma` مش جزء).
  • موجود < معلن  ⇒ `n` = الموجود، و`partial=true`، و`partial_reason` بالسبب.
  • موجود = ٠ و`n` > ٠ ⇒ **MISSING**، وما بيتغيّرش `n` (الكتاب مش موجود أصلًا، مش ناقص).
  • موجود = معلن ⇒ سليم.

`--check` بيطبع كل كتاب متأخر بالاسم ويرجّع ١. `--write` بيكتب الملف بنفس تسلسله
وتنسيقه (تعديل سطر `"n"` جوّه جسم الكتاب بس)، و`--check` بعده لازم يعدّي.
"""
import json
import os
import re
import sys

REL = os.path.join("app", "src", "main", "assets", "oi_books.json")
VOL = os.path.join("app", "src", "main", "assets", "vol", "data", "oi_lz")


def books_raw(text):
    """(key, start, end) لكل كتاب في نص الكتالوج — الحد بين كتاب وكتاب هو `"key"` اللي بعده."""
    keys = [(m.group(1), m.start()) for m in re.finditer(r'"key"\s*:\s*"([^"]*)"', text)]
    out = []
    for i, (k, p) in enumerate(keys):
        end = keys[i + 1][1] if i + 1 < len(keys) else len(text)
        out.append((k, p, end))
    return out


def counted(tree, key):
    """عدد الأجزاء الموجودة فعلًا لهذا المفتاح."""
    d = os.path.join(tree, VOL)
    if not os.path.isdir(d):
        return None
    have = set(os.listdir(d))
    n = 0
    for v in range(1, 1000):
        if "%s%02d.lzma" % (key, v) in have:
            n = v
        elif n and v > n + 1:
            break
    return n


def scan(tree):
    p = os.path.join(tree, REL)
    text = open(p, encoding="utf-8").read()
    rows = []
    for key, start, end in books_raw(text):
        if not key or ":" in key or not re.match(r"^[A-Za-z][A-Za-z0-9_]*$", key):
            # كتب `direct` مفتاحها عنوان، وأجزاؤها في `files` مش في `oi_lz` — مش شغل المولّد ده.
            continue
        seg = text[start:end]
        m = re.search(r'"n"\s*:\s*(\d+)', seg)
        if not m:
            continue
        declared = int(m.group(1))
        have = counted(tree, key)
        if have is None:
            rows.append(dict(key=key, declared=declared, have=-1, state="NO_VOL_DIR",
                             start=start, end=end, nspan=(start + m.start(1), start + m.end(1))))
            continue
        if have == declared:
            state = "OK"
        elif have == 0:
            state = "MISSING"
        else:
            state = "STALE"
        rows.append(dict(key=key, declared=declared, have=have, state=state,
                         start=start, end=end, nspan=(start + m.start(1), start + m.end(1))))
    return text, rows


def reason(declared, have):
    unit = "ملف واحد" if have == 1 else ("%d ملفات" % have)
    return ("الكتالوج كان بيعلن %d جزء والموجود على الشجرة %s — التصحيح: n = الموجود فعلًا"
            % (declared, unit))


def main():
    if len(sys.argv) < 3 or sys.argv[2] not in ("--check", "--write"):
        print(__doc__)
        return 2
    tree, mode = sys.argv[1], sys.argv[2]
    text, rows = scan(tree)
    stale = [r for r in rows if r["state"] == "STALE"]
    missing = [r for r in rows if r["state"] == "MISSING"]
    ok = [r for r in rows if r["state"] == "OK"]
    print("كتب مفحوصة: %d · مطابق: %d · متأخر: %d · غايب كله: %d"
          % (len(rows), len(ok), len(stale), len(missing)))
    for r in stale:
        print("  متأخر %-10s معلن=%-4d موجود=%-4d" % (r["key"], r["declared"], r["have"]))
    for r in missing[:10]:
        print("  MISSING %-10s معلن=%-4d موجود=0 (الكتاب مش في الشجرة)" % (r["key"], r["declared"]))
    if mode == "--check":
        return 1 if stale else 0
    if not stale:
        print("مفيش حاجة تتكتب")
        return 0
    # الكتابة من آخر الكتاب لأوله عشان المواضع ما تتزحلقش.
    for r in sorted(stale, key=lambda r: -r["nspan"][0]):
        a, b = r["nspan"]
        text = text[:a] + str(r["have"]) + text[b:]
        # بعد الرقم: ,"partial": true, "partial_reason": "…"  — نفس شكل الإصلاح اليدوي.
        line_end = text.index("\n", a)
        rest = text[a:line_end]
        # لو فيه فاصلة في آخر السطر نحطها بعد السبب
        if rest.rstrip().endswith(","):
            body = rest.rstrip()[:-1]
            text = text[:a] + body + ', "partial": true, "partial_reason": "%s",' % reason(r["declared"], r["have"]) + text[line_end:]
        else:
            text = text[:a] + rest + ', "partial": true, "partial_reason": "%s"' % reason(r["declared"], r["have"]) + text[line_end:]
    open(os.path.join(tree, REL), "w", encoding="utf-8").write(text)
    json.load(open(os.path.join(tree, REL), encoding="utf-8"))   # لازم يفضل JSON صالح
    print("اتكتب: %d كتاب" % len(stale))
    return 0


if __name__ == "__main__":
    sys.exit(main())
