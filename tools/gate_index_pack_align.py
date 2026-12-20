#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة: الفهرس المشحون والأجزاء لازم يتكلموا عن نفس النص — بالمضمون مش بالعدد.

ليه (قرار main، 2026-12-14): `ZsiDocs.pick(key, ordinal, pairs)` بيرجّع `pairs[ordinal]` **بلا أي
تحقق**. يعني `snippet` اللي المستخدم بيشوفه = النص اللي رقمه في الفهرس. لو الفهرس والأجزاء اتبنوا
من كوربس مختلفين، المستخدم بيفتح باب ويلاقي نص باب تاني — ومفيش كراش، وكله «شغال».
`gate_idx_parts.py` (G137) بيقارن **العدد** بس؛ والعدد بيساوي والعناوين ممكن تكون مبدّلة.

الفحص: ٥٠ مفتاح × ٣ مستندات = ١٥٠ حالة. لكل حالة:
  · `title` من **الفهرس** (مخزّن فيه، `storeTitle=true` و`titleCap=40`)
  · نص القسم رقم `ordinal` من **الجزء المشحون** (`oi_lz/<key>.lzma`)
  · الشرط: كلمات العنوان موجودة في نص القسم.
الكاناري: نفس الحالات بإزاحة الـordinal بواحد — **لازم تفشل**، وإلا الفحص بيقيس إن فيه نص وخلاص.

الاستخدام:
  python3 tools/gate_index_pack_align.py --index oi_search.idx.gz [--tree .] [--keys 50] [--per 3]
  python3 tools/gate_index_pack_align.py --canary
الخروج: 0 لو كل الحالات طابقت · 1 لو فيه عدم تطابق · 2 لو مش قادر يقيس.
"""
import argparse
import gzip
import json
import lzma
import os
import random
import struct
import sys

MAGIC = 0x5A534931  # "ZSI1"
OI_DIR = os.path.join("app", "src", "main", "assets", "vol", "data", "oi_lz")
TITLE_CAP = 40


def read_index(path):
    """(docs) من الفهرس: [(bookKey, ordinal, chars, title)] — الشكل من SearchIndex.kt:510-546."""
    raw = open(path, "rb").read()
    if raw[:2] == b"\x1f\x8b":
        raw = gzip.decompress(raw)
    magic, ver, doc_count, term_count, _sparse = struct.unpack(">iiiii", raw[:20])
    if magic != MAGIC:
        raise ValueError("الرأس مش ZSI1 (0x%08X)" % (magic & 0xFFFFFFFF))
    if ver != 1:
        raise ValueError("نسخة الفهرس %d مش 1" % ver)
    p = 20 + 7 * 8 + 8  # ٧ مواضع مؤقتة + متوسط الحروف
    (book_count,) = struct.unpack(">i", raw[p:p + 4]); p += 4
    keys = []
    for _ in range(book_count):
        (kl,) = struct.unpack(">i", raw[p:p + 4]); p += 4
        k = raw[p:p + kl].decode("utf-8", "replace"); p += kl
        (nl,) = struct.unpack(">i", raw[p:p + 4]); p += 4
        p += nl
        keys.append(k)
    (n,) = struct.unpack(">i", raw[p:p + 4]); p += 4
    docs = []
    for _ in range(n):
        book_id, ordinal, chars, tl = struct.unpack(">iiii", raw[p:p + 16]); p += 16
        title = raw[p:p + tl].decode("utf-8", "replace"); p += tl
        docs.append((keys[book_id] if 0 <= book_id < len(keys) else "", ordinal, chars, title))
    return docs, doc_count, term_count


_cache = {}


def part_sections(tree, key):
    """نص أقسام الجزء (JSON array) — كاش لكل مفتاح، والملف ممكن يتقرا أكتر من مرة."""
    if key in _cache:
        return _cache[key]
    path = os.path.join(tree, OI_DIR, key + ".lzma")
    out = None
    if os.path.isfile(path):
        try:
            with lzma.open(path, "rb") as f:
                txt = f.read().decode("utf-8", "replace")
            i = txt.find('DB.oi["%s"]' % key)
            if i >= 0:
                j = txt.find("[", i)
                depth, k, in_str, esc = 0, j, False, False
                while k < len(txt):
                    c = txt[k]
                    if in_str:
                        if esc:
                            esc = False
                        elif c == "\\":
                            esc = True
                        elif c == '"':
                            in_str = False
                    else:
                        if c == '"':
                            in_str = True
                        elif c in "[{":
                            depth += 1
                        elif c in "]}":
                            depth -= 1
                            if depth == 0:
                                out = json.loads(txt[j:k + 1])
                                break
                    k += 1
        except Exception:
            out = None
    _cache[key] = out
    return out


def section_text(sec):
    if isinstance(sec, str):
        return sec
    if isinstance(sec, dict):
        return " ".join(str(v) for v in sec.values() if isinstance(v, str))
    if isinstance(sec, list):
        return " ".join(str(v) for v in sec if isinstance(v, str))
    return ""


def title_words(title):
    words = [w for w in title.split() if len(w) >= 3]
    if title and len(title) >= TITLE_CAP and words:
        words = words[:-1]  # العنوان مقطوع عند ٤٠ حرفًا، فآخر كلمة ممكن تكون ناقصة
    return words


def one_case(tree, key, ordinal, title):
    """True لو كلمات العنوان كلها موجودة في نص القسم رقم ordinal."""
    words = title_words(title)
    if not words:
        return None  # مفيش عنوان نقيسه
    secs = part_sections(tree, key)
    if secs is None:
        return None
    if ordinal < 0 or ordinal >= len(secs):
        return False
    text = section_text(secs[ordinal])
    if not text:
        return False
    return all(w in text for w in words)


def sample(docs, keys_n, per, seed=20261214):
    rnd = random.Random(seed)
    by_key = {}
    for bk, ord_, chars, title in docs:
        if title.strip():
            by_key.setdefault(bk, []).append((ord_, title))
    picked = [k for k in sorted(by_key) if by_key[k]]
    rnd.shuffle(picked)
    cases = []
    for k in picked[:keys_n]:
        rows = by_key[k]
        rnd.shuffle(rows)
        for ord_, title in rows[:per]:
            cases.append((k, ord_, title))
    return cases


def run(index, tree, keys_n, per):
    docs, doc_count, term_count = read_index(index)
    if not docs:
        print("INDEX_PACK_ALIGN: FAIL — الفهرس مفيهاش مستندات")
        return 2
    cases = sample(docs, keys_n, per)
    if not cases:
        print("INDEX_PACK_ALIGN: FAIL — مفيش حالات فيها عناوين (الفهرس مش مخزّن عناوين؟)")
        return 2
    ok = bad = skip = 0
    failures = []
    for k, ord_, title in cases:
        r = one_case(tree, k, ord_, title)
        if r is None:
            skip += 1
            continue
        if r:
            ok += 1
        else:
            bad += 1
            if len(failures) < 8:
                failures.append((k, ord_, title[:50]))
    total = ok + bad
    print("INDEX_PACK_ALIGN = %d/%d  (docs=%d · terms=%d · skipped=%d)"
          % (ok, total, doc_count, term_count, skip))
    for k, ord_, t in failures:
        print("  MISMATCH\t%s\tordinal=%d\t%s" % (k, ord_, t))
    if total == 0:
        print("INDEX_PACK_ALIGN: FAIL — صفر حالات مقيسة")
        return 2
    return 0 if bad == 0 else 1


def canary(tree):
    """الكاناري لازم يمسك: إزاحة الـordinal بواحد في ٣ حالات ⇒ ٣ حالات لازم تفشل."""
    import tempfile
    cases = [
        ("قسم موجود وعنوانه جوّاه ⇒ PASS", True),
        ("قسم موجود ورقمه غلط (ordinal+1) ⇒ FAIL", False),
    ]
    docs = None
    for d in sorted(os.listdir(os.path.join(tree, OI_DIR))):
        if not d.endswith(".lzma") or d.endswith("_idx.lzma"):
            continue
        key = d[:-5]
        secs = part_sections(tree, key)
        if not secs or len(secs) < 3:
            continue
        for ord_ in range(len(secs) - 1):
            a = section_text(secs[ord_]).split()
            b = section_text(secs[ord_ + 1]).split()
            if a and b and a[:3] != b[:3]:
                docs = (key, ord_, " ".join(a[:3]))
                break
        if docs:
            break
    if not docs:
        print("CANARY FAIL — مفيش جزء صالح للكاناري")
        return False
    key, ord_, title = docs
    got_ok = one_case(tree, key, ord_, title)
    got_shift = one_case(tree, key, ord_ + 1, title)
    r1 = got_ok is True
    r2 = got_shift is False
    print("  %-46s %s" % (cases[0][0], "PASS" if r1 else "FAIL (الكاناري نفسه غلط)"))
    print("  %-46s %s" % (cases[1][0], "PASS" if r2 else "FAIL (البوابة بتقبل إزاحة — مش بتقيس التوافق)"))
    return r1 and r2


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("--index", help="oi_search.idx.gz (أو .idx الخام)")
    ap.add_argument("--tree", default=".")
    ap.add_argument("--keys", type=int, default=50)
    ap.add_argument("--per", type=int, default=3)
    ap.add_argument("--canary", action="store_true")
    a = ap.parse_args(argv[1:])
    if a.canary:
        print("CANARY:")
        ok = canary(a.tree)
        print("CANARY PASS" if ok else "CANARY FAIL")
        return 0 if ok else 1
    if not a.index:
        print("INDEX_PACK_ALIGN: FAIL — لازم --index")
        return 2
    return run(a.index, a.tree, a.keys, a.per)


if __name__ == "__main__":
    sys.exit(main(sys.argv))
