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
                # 2026-12-21: البداية كانت `txt.find("[", i)` — و`i` بداية الـmarker، فأول `[`
                # هو بتاع `DB.oi[` نفسه، فالـparser كان بيرجع `["key"]` بدل الأقسام (قسم واحد
                # نصّه اسم المفتاح). كل عنوان كان بيطلع MISMATCH، يعني البوابة كانت بتقيس نفسها.
                j = txt.find("[", i + len('DB.oi["%s"]' % key))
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


def canary(tree='.'):
    """فهرس وجزء مصنوعان في temp: إزاحة الـordinal لازم تفشل، والتطابق لازم يعدّي.

    2026-12-21: النسخة القديمة كانت بتدور على جزء حقيقي في الشجرة يصلح للكاناري، فكانت
    تاخد ٢٠ ثانية وتطلع «مفيش جزء صالح للكاناري» على شجرة الشحن — كاناري مش بيقيس حاجة.
    """
    import contextlib
    import io
    import shutil
    import tempfile
    sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    from canary_harness import run as run_cases

    base = tempfile.mkdtemp(prefix='ipa-canary-')
    secs = [['باب الطهارة', 'حدثنا عبد الله بن مسعود قال كذا وكذا في الطهارة'],
            ['باب الصلاة', 'حدثنا أنس بن مالك قال صلينا مع النبي في الصلاة'],
            ['باب الزكاة', 'حدثنا أبو هريرة قال قال رسول الله في الزكاة']]

    def mk(name, ordinal, title):
        d = os.path.join(base, name)
        oi = os.path.join(d, OI_DIR)
        os.makedirs(oi)
        raw = 'DB.oi["k01"]=' + json.dumps(secs, ensure_ascii=False) + ';'
        open(os.path.join(oi, 'k01.lzma'), 'wb').write(
            lzma.compress(raw.encode('utf-8'), format=lzma.FORMAT_ALONE))
        key = 'k01'.encode('utf-8')
        body = (struct.pack('>iiiii', MAGIC, 1, 1, 0, 0) + b'\x00' * 56
                + struct.pack('>q', 0) + struct.pack('>i', 1)
                + struct.pack('>i', len(key)) + key + struct.pack('>i', 0)
                + struct.pack('>i', 1)
                + struct.pack('>iiii', 0, ordinal, len(title), len(title.encode('utf-8')))
                + title.encode('utf-8'))
        idx = os.path.join(d, 'oi_search.idx')
        open(idx, 'wb').write(body)
        return idx, d

    def verdict(pair):
        idx, d = pair
        _cache.clear()          # كاش الأجزاء بين الحالات — بدون مسح، حالة «الجزء مش موجود» بتقرا كاش الحالة اللي قبلها
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            rc = run(idx, d, 50, 3)
        return (rc == 0), 'rc=%d · %s' % (rc, buf.getvalue().strip().splitlines()[-1:][0]
                                           if buf.getvalue().strip() else '')

    try:
        return run_cases('INDEX-PACK-ALIGN', [
            ("عنوان الفهرس = نص قسمه ⇒ PASS", True, lambda: verdict(mk('ok', 0, 'باب الطهارة'))),
            ("ordinal مزحلق بواحد ⇒ FAIL", False, lambda: verdict(mk('shift', 1, 'باب الطهارة'))),
            ("الجزء مش موجود ⇒ FAIL (صفر حالات مقيسة)", False,
             lambda: verdict(mk('nopart', 0, 'باب الطهارة')[:1] + ('/nonexistent',))),
        ])
    finally:
        shutil.rmtree(base, ignore_errors=True)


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
        return canary(a.tree)
    if not a.index:
        print("INDEX_PACK_ALIGN: FAIL — لازم --index")
        return 2
    return run(a.index, a.tree, a.keys, a.per)


if __name__ == "__main__":
    sys.exit(main(sys.argv))
