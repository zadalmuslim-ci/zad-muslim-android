#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""search_reach — مرآة بايثون لطبقة البحث في `core/.../search/ArabicNorm.kt` + قياس الوصول.

**مش بديل عن الكوتلن**: ده نفس المنطق مكتوب بايثون عشان يتقاس على الكوربس كله (٤٧٩ ملف ·
٥٧٫٤ مليون كلمة) من غير جهاز أندرويد. أي تغيير في ArabicNorm لازم يتعمل هنا كمان، والكاناري
بتتحقق من الاتفاق على الحالات المكتوبة.

السؤال اللي بيجاوب عليه: كلمة مكتوبة في المصدر بشكل غير قياسي («هاذا») — هل المستخدم اللي بيكتب
الشكل القياسي («هذا») بيوصلها بالبحث؟ الطريقة: مفتاح الفهرس للكلمة في المصدر × مفاتيح الاستعلام
للكلمة القياسية. لو في تقاطع = الكلمة متوصَّلة.

الاستخدام:
  python3 tools/search_reach.py --pairs FILE.tsv     # يقيس جدول الأزواج ويرجّع عدد غير المتوصَّل
  python3 tools/search_reach.py --selftest           # كاناري على الحالات المعروفة
  python3 tools/search_reach.py --word هذا هاذا      # زوج واحد

الخرج: 0 كل الأزواج متوصَّلة · 1 فيه زوج مش متوصَّل · 3 استخدام غلط · 4 الكاناري مسكش.
"""
import argparse
import os
import re
import sys
import unicodedata

# ===== نفس جداول ArabicNorm.kt =====
UNIFY = {}
for c in "أإآٱٲٳٵٴ":
    UNIFY[c] = "ا"
for c in "ةہۃۂۿ":
    UNIFY[c] = "ه"
for c in "ىئۍېٸ":
    UNIFY[c] = "ي"
for c in "ؤۅ":
    UNIFY[c] = "و"
for c in "کڪڬڭڮگ":
    UNIFY[c] = "ك"
for a, b in (("پ", "ب"), ("چ", "ج"), ("ٹ", "ت"), ("ڈ", "د"), ("ڑ", "ر"), ("ں", "ن")):
    UNIFY[a] = b
for c in "ڤڥڦ":
    UNIFY[c] = "ف"
for c in "ڧڨ":
    UNIFY[c] = "ق"
for c in "ﻻﻼﻷﻸﻹﻺﻵﻶ":
    UNIFY[c] = "لا"
for i, c in enumerate("٠١٢٣٤٥٦٧٨٩"):
    UNIFY[c] = str(i)
for i, c in enumerate("۰۱۲۳۴۵۶۷۸۹"):
    UNIFY[c] = str(i)

MARK_RANGES = ((0x0610, 0x061A), (0x064B, 0x065F), (0x06D6, 0x06ED), (0x08D3, 0x08FF))

WORD_ALTS = {
    "هذا": ("هاذا",),
    "هذه": ("هاذه",),
    "هذين": ("هاذين",),
    "ذلك": ("ذالك",),
    "لكن": ("لاكن",),
    "شيء": ("شي", "شيي"),
    "شي": ("شيء", "شيي"),
    "شيي": ("شيء", "شي"),
    "مسوول": ("مسيول",),
    "مسيول": ("مسوول",),
    "مساله": ("مسيله", "مسايله"),
    "مسيله": ("مساله", "مسايله"),
    "مسايله": ("مساله", "مسيله"),
    "بطء": ("بطي",),
    "بطي": ("بطء",),
}

SUBST = (
    ("هاذا", "هذا"),
    ("هاذه", "هذه"),
    ("هاذين", "هذين"),
    ("ذالك", "ذلك"),
    ("لاكن", "لكن"),
    ("مسيول", "مسوول"),
    ("مسايله", "مساله"),
    ("مسيله", "مساله"),
)


def is_invisible(c):
    t = ord(c)
    return (t in (0x200B, 0x200C, 0x200D, 0x200E, 0x200F, 0x061C, 0x034F, 0x180E, 0x00AD, 0xFEFF, 0x0000)
            or 0x2060 <= t <= 0x2064 or 0x202A <= t <= 0x202E or 0x2066 <= t <= 0x2069
            or 0xFE00 <= t <= 0xFE0F or 0x0001 <= t <= 0x0008 or t in (0x000B, 0x000C)
            or 0x000E <= t <= 0x001F or 0x007F <= t <= 0x009F)


def is_mark(c):
    t = ord(c)
    if t == 0x0670 or t == 0x0640:
        return True
    return any(a <= t <= b for a, b in MARK_RANGES)


def is_letter(c):
    t = ord(c)
    return (0x0621 <= t <= 0x063A) or (0x0641 <= t <= 0x064A) or (0x066E <= t <= 0x06D3) \
        or (0x06FA <= t <= 0x06FC) or (0x0750 <= t <= 0x077F) or (0x08A0 <= t <= 0x08C9)


def normalize(s):
    """مرآة ArabicNorm.normalize بالحرف."""
    if not s:
        return ""
    s = unicodedata.normalize("NFKC", s)
    buf = []
    for c in s:
        if is_invisible(c) or is_mark(c):
            continue
        buf.append(UNIFY.get(c, c))
    out = []
    space = False
    for c in "".join(buf):
        if is_letter(c) or "0" <= c <= "9":
            k = c
        elif "a" <= c <= "z":
            k = c
        elif "A" <= c <= "Z":
            k = c.lower()
        else:
            k = " "
        if k == " ":
            space = bool(out)
            continue
        if space:
            out.append(" ")
            space = False
        out.append(k)
    return "".join(out)


def prefix_skip(tok):
    """مرآة ArabicNorm.prefixSkip: عدد حروف السابق اللي بتتشال من أول الكلمة."""
    n = len(tok)
    if n < 5:
        return 0
    i = 0
    if n > 4 and tok[0] in "وف":
        i = 1
    rest = n - i

    def at(k, ch):
        return i + k < n and tok[i + k] == ch

    if rest > 5 and at(0, "ب") and at(1, "ا") and at(2, "ل"):
        j = i + 3
    elif rest > 5 and at(0, "ك") and at(1, "ا") and at(2, "ل"):
        j = i + 3
    elif rest > 5 and at(0, "ف") and at(1, "ا") and at(2, "ل"):
        j = i + 3
    elif rest > 4 and at(0, "ا") and at(1, "ل"):
        j = i + 2
    elif rest > 4 and at(0, "ل") and at(1, "ل"):
        j = i + 2
    else:
        j = i
    if j > 0 and n - j >= 3:
        return j
    return 0


def spellings(tok):
    """مرآة ArabicNorm.spellings: أشكال الكلمة البديلة (بدون تغيير النص ولا الفهرس)."""
    out = []
    for v in WORD_ALTS.get(tok, ()):
        if v not in out:
            out.append(v)
    for w, alts in WORD_ALTS.items():
        if len(tok) > len(w):
            if tok.endswith(w):
                head = tok[:len(tok) - len(w)]
                for v in alts:
                    if head + v not in out:
                        out.append(head + v)
            elif tok.startswith(w):
                tail = tok[len(w):]
                for v in alts:
                    if v + tail not in out:
                        out.append(v + tail)
    for a, b in SUBST:
        if a in tok:
            alt = tok.replace(a, b)
            if alt != tok and alt not in out:
                out.append(alt)
        if b in tok:
            alt = tok.replace(b, a)
            if alt != tok and alt not in out:
                out.append(alt)
    return out


def query_keys(term):
    """مرآة ArabicNorm.keys على كلمة استعلام مطبَّعة."""
    if not term:
        return []
    skip = prefix_skip(term)
    core = term[skip:]
    if not core:
        return [term]
    out = []

    def add_raw(k):
        if k and k not in out:
            out.append(k)

    def add_key(c):
        add_raw(c)
        if c:
            add_raw("#" + c)

    add_key(core)
    for sp in spellings(term):
        add_raw(sp)
        s = prefix_skip(sp)
        if s > 0:
            add_raw("#" + sp[s:])
            add_key(sp[s:])
        else:
            add_key(sp)
    return out


def index_key(text):
    """مفاتيح الفهرس لكلمة في المصدر: مطبَّعة، ولو فيها سابق المفتاح بيبدأ بـ#."""
    n = normalize(text)
    if not n:
        return set()
    if " " in n:
        out = set()
        for t in n.split(" "):
            if t:
                out |= index_key(t)
        return out
    skip = prefix_skip(n)
    return {"#" + n[skip:] if skip else n}


def reachable(source_word, standard_word, legacy=False):
    """هل اللي بيكتب [standard_word] بيوصل [source_word] اللي مكتوبة في المصدر؟

    [legacy] بيقيس الطبقة القديمة (مفاتيح المجرّد/المعرَّف بس) — للفارق قبل/بعد.
    """
    na, nb = normalize(source_word), normalize(standard_word)
    if not na or not nb:
        return False
    if na == nb:
        return True
    wa, wb = na.split(" "), nb.split(" ")
    if len(wa) != len(wb):
        return False
    for src, std in zip(wa, wb):
        if legacy:
            skip = prefix_skip(std)
            core = std[skip:]
            keys = {core, "#" + core} if core else {std}
        else:
            keys = set(query_keys(std))
        if not (keys & index_key(src)):
            return False
    return True


CANARY = [
    ("هاذا", "هذا"), ("ذالك", "ذلك"), ("شئ", "شيء"), ("شيئ", "شيء"),
    ("المسئول", "المسؤول"), ("مسئول", "مسؤول"), ("المسئلة", "المسألة"),
    ("ولاكن", "ولكن"), ("بهاذا", "بهذا"), ("بذالك", "بذلك"),
    ("كذالك", "كذلك"), ("هاذه", "هذه"), ("بهاذه", "بهذه"),
    ("الشئ", "الشيء"), ("للشئ", "للشيء"), ("بالشئ", "بالشيء"),
    ("مسائلة", "مسألة"), ("هاذين", "هذين"), ("بطئ", "بطء"),
    ("الذى", "الذي"), ("فى", "في"), ("التى", "التي"), ("اذا", "إذا"),
    ("انا", "أنا"), ("الإسم", "الاسم"), ("اولئك", "أولئك"),
]
APART = [
    ("هذا", "هذه"), ("الذي", "التي"), ("شيء", "شيخ"), ("بطء", "بطيخ"),
    ("علم", "عمل"), ("بيت", "بنت"), ("ذلك", "تلك"), ("لكن", "لكنه"),
]


def selftest():
    bad = []
    for src, std in CANARY:
        if not reachable(src, std):
            bad.append("مش متوصَّلة: %s ← %s" % (src, std))
    for a, b in APART:
        if set(query_keys(normalize(a))) & index_key(b):
            bad.append("كلمتين مختلفتين اتلخبطوا: %s / %s" % (a, b))
    if bad:
        return False, " · ".join(bad[:4])
    return True, "الكاناري: %d زوج متوصَّل · %d زوج فضلوا منفصلين" % (len(CANARY), len(APART))


def load_pairs(path):
    rows = []
    with open(path, encoding="utf-8") as f:
        for i, line in enumerate(f):
            line = line.rstrip("\n")
            if not line or line.startswith("#"):
                continue
            parts = line.split("\t")
            if i == 0 and not parts[0].isdigit():
                continue
            # rule · before · after · count · files · kind · reason
            try:
                cnt = int(parts[3])
            except (IndexError, ValueError):
                continue
            rows.append((parts[0], parts[1], parts[2], cnt))
    return rows


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("--pairs")
    ap.add_argument("--word", nargs=2)
    ap.add_argument("--selftest", action="store_true")
    ap.add_argument("--legacy", action="store_true")
    a = ap.parse_args(argv)
    if a.selftest:
        ok, why = selftest()
        print(why)
        return 0 if ok else 4
    if a.word:
        print("%s ← %s: %s" % (a.word[0], a.word[1], "متوصَّلة" if reachable(a.word[0], a.word[1]) else "مش متوصَّلة"))
        return 0 if reachable(a.word[0], a.word[1]) else 1
    if not a.pairs:
        print("usage: search_reach.py --pairs FILE.tsv | --word A B | --selftest", file=sys.stderr)
        return 3
    rows = load_pairs(a.pairs)
    miss, miss_rows, hit, hit_rows = 0, 0, 0, 0
    for rule, before, after, cnt in rows:
        if reachable(before, after, a.legacy):
            hit += 1
            hit_rows += cnt
        else:
            miss += 1
            miss_rows += cnt
    print("أزواج=%d · متوصَّلة=%d (%d موضع) · مش_متوصَّلة=%d (%d موضع)" % (
        len(rows), hit, hit_rows, miss, miss_rows))
    if miss:
        print("أول الغير متوصَّل: " + " · ".join("%s→%s" % (r[1][:40], r[2][:40]) for r in rows if not reachable(r[1], r[2], a.legacy))[:400])
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
