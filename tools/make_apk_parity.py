#!/usr/bin/env python3
# © زاد المسلم · 2026
"""تكافؤ الـAPK — بيتولّد وقت البناء (2026-12-12).

لكل ملف أساسى (١٩) بيكتب `app/src/main/assets/parity/<name>.p8` بنفس صيغة `Parity.write`
فى `Parity.kt` بالحرف:

    سطر ١: ZADP8 1 <chunk> <size> <chunks>
    سطر ٢: أول ١٦ حرف من sha256 لكل شريحة، مفصولة بفاصلة
    بعده : شريحة XOR لكل مجموعة (٨ شرائح)

`chunk = min(256KB, size)` — قرار المالك 2026-12-12: ملف ٧٣ بايت ما يدفعش شريحة ٢٥٦ كيلو.

السبب: لو الأصل جوّه الـAPK نفسه تالف، مفيش حاجة على الجهاز تعيد بناءه. التكافؤ الجوّه
الـAPK هو المسار التانى فى سلسلة الإصلاح.

الاستخدام:
    python3 tools/make_apk_parity.py                 # يولّد جوه assets
    python3 tools/make_apk_parity.py --out DIR       # مكان تانى
    python3 tools/make_apk_parity.py --verify        # يثبت إن التكافؤ بيصلّح شريحة تالفة
"""
import argparse
import hashlib
import io
import os
import sys

CHUNK = 256 * 1024
GROUP = 8
MAGIC = "ZADP8 1"

ESSENTIAL = [
    "quran.js", "pages.js", "quran_pages.json", "mushaf_pages.pack",
    "had_arbaeen.js", "riyad.js", "HADITH_CODE_MAP.tsv",
    "oi_new6.pack", "fatawa_plain.pack", "oi_books.json",
    "asma.js", "azkar.js", "adhkar_hisn61.json", "dua_jami107.js", "basmala.txt",
    "content1.js", "content2.js", "content3.js", "facts.json",
]


def build(data):
    """يرجّع بايتات ملف التكافؤ. نفس ترتيب `Parity.write` بالحرف."""
    size = len(data)
    chunk = min(CHUNK, size) or 1
    chunks = (size + chunk - 1) // chunk
    groups = (chunks + GROUP - 1) // GROUP
    hashes = []
    parity = [bytearray(chunk) for _ in range(groups)]
    for i in range(chunks):
        piece = data[i * chunk:(i + 1) * chunk]
        hashes.append(hashlib.sha256(piece).hexdigest()[:16])
        p = parity[i // GROUP]
        for b in range(chunk):
            p[b] ^= piece[b] if b < len(piece) else 0
    out = io.BytesIO()
    out.write(("%s %d %d %d\n" % (MAGIC, chunk, size, chunks)).encode())
    out.write(",".join(hashes).encode())
    out.write(b"\n")
    for p in parity:
        out.write(bytes(p))
    return out.getvalue()


def heal(data, p8):
    """نسخة بايثون من `Parity.healStream` — للتثبيت فقط."""
    nl = p8.index(b"\n")
    first = p8[:nl].decode()
    rest = p8[nl + 1:]
    nl2 = rest.index(b"\n")
    hash_line = rest[:nl2].decode()
    body = rest[nl2 + 1:]
    if not first.startswith(MAGIC):
        return None
    _, _, chunk_s, size_s, chunks_s = first.split(" ")
    chunk, size, chunks = int(chunk_s), int(size_s), int(chunks_s)
    hashes = hash_line.split(",")
    if len(hashes) != chunks or len(data) != size:
        return None
    groups = (chunks + GROUP - 1) // GROUP
    parity = [body[g * chunk:(g + 1) * chunk] for g in range(groups)]
    # تكافؤ مقصوص: أى مجموعة أقصر من الشريحة = ملف تالف، مش «شريحة ناقصة» نكمّل بيها.
    if any(len(p) != chunk for p in parity):
        return None
    bad = [i for i in range(chunks)
           if hashlib.sha256(data[i * chunk:(i + 1) * chunk]).hexdigest()[:16] != hashes[i]]
    if len(bad) != 1:
        return None
    bi = bad[0]
    bg = bi // GROUP
    fixed = bytearray(parity[bg])
    for j in range(bg * GROUP, min((bg + 1) * GROUP, chunks)):
        if j == bi:
            continue
        piece = data[j * chunk:(j + 1) * chunk]
        for b in range(chunk):
            fixed[b] ^= piece[b] if b < len(piece) else 0
    return data[:bi * chunk] + bytes(fixed[:len(data[bi * chunk:(bi + 1) * chunk])]) + data[(bi + 1) * chunk:]


def verify(sample=None):
    """يثبت إن التكافؤ بيصلّح شريحة واحدة وبي refuse اتنين."""
    data = sample if sample is not None else bytes((i * 37 + 11) % 251 for i in range(300_000))
    p8 = build(data)
    bad = bytearray(data)
    bad[1000] ^= 0xFF
    got = heal(bytes(bad), p8)
    ok1 = got == data
    bad2 = bytearray(data)
    bad2[10] ^= 0xFF
    bad2[min(CHUNK, len(data) - 1) + 10] ^= 0xFF   # شريحة تانية
    ok2 = heal(bytes(bad2), p8) is None
    print("VERIFY chunk=%d size=%d p8=%d" % (min(CHUNK, len(data)), len(data), len(p8)))
    print("  شريحة واحدة تالفة ⇒ اتصلحت: %s" % ("نعم" if ok1 else "لا"))
    print("  شريحتين تالفين  ⇒ اترفض:   %s" % ("نعم" if ok2 else "لا"))
    return ok1 and ok2


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--assets", default="app/src/main/assets")
    ap.add_argument("--out", default=None)
    ap.add_argument("--verify", action="store_true")
    a = ap.parse_args()
    if a.verify:
        sys.exit(0 if verify() else 1)
    out_dir = a.out or os.path.join(a.assets, "parity")
    os.makedirs(out_dir, exist_ok=True)
    total = 0
    src_total = 0
    missing = []
    for name in ESSENTIAL:
        src = os.path.join(a.assets, name)
        if not os.path.isfile(src):
            missing.append(name)
            continue
        with open(src, "rb") as f:
            data = f.read()
        p8 = build(data)
        dst = os.path.join(out_dir, name.replace("/", "_") + ".p8")
        with open(dst, "wb") as f:
            f.write(p8)
        total += len(p8)
        src_total += len(data)
        print("%-24s %10d → %9d" % (name, len(data), len(p8)))
    print("---")
    print("ملفات: %d · ناقص: %d %s" % (len(ESSENTIAL) - len(missing), len(missing), missing))
    print("الأساسى: %d بايت · التكافؤ: %d بايت (%.2f MB · %.2f%%)"
          % (src_total, total, total / 1048576, 100.0 * total / src_total if src_total else 0))
    return 0 if not missing else 1


if __name__ == "__main__":
    sys.exit(main())
