#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""٨ هجمات على حاوية/توقيع أي APK — سكربت مستقل، Python قياسي فقط، بلا أندرويد SDK.

    python3 tools/apk_sign_attacks.py app.apk [--json]

لكل هجوم: PASSED (لقى عيب) · BLOCKED (اتمنع) · SKIPPED (سبب مكتوب).
كود الخروج: 1 لو فيه أي PASSED (يصلح بوابة CI)، 0 غير كده.

الهجمات:
  1 v1 بس (بلا v2/v3)          5 مسار تعبيري في الزيب
  2 v2 غايب                     6 مدخلات زيب مكررة
  3 v3 غايب                     7 قنبلة زيب (نسبة ضغط > 1000)
  4 أطوال كتلة التوقيع           8 تحقق بصمات v2/v3 على كل بايتات الملف
"""
import hashlib
import json
import struct
import sys
import zipfile

MAGIC = b"APK Sig Block 42"
ID_V2 = 0x7109871A
ID_V3 = 0xF05368C0
ID_V31 = 0x1B93AD61
ALGS = {0x0101: "SHA256-RSA", 0x0102: "SHA512-RSA", 0x0103: "SHA256-ECDSA", 0x0104: "SHA512-ECDSA",
        0x0201: "SHA256-DSA", 0x0202: "SHA512-DSA", 0x0421: "SHA256-verity-RSA", 0x0423: "SHA256-verity-ECDSA"}


def find_eocd(buf):
    for i in range(len(buf) - 22, max(-1, len(buf) - 22 - 65536), -1):
        if buf[i:i + 4] == b"PK\x05\x06":
            return i, struct.unpack_from("<I", buf, i + 12)[0], struct.unpack_from("<I", buf, i + 16)[0]
    return None, None, None


def parse_pairs(buf, cd_off):
    """يرجّع (block_start, {id: value}) أو (None, {}) لو الكتلة غايبة."""
    if cd_off is None or cd_off < 24 or buf[cd_off - 16:cd_off] != MAGIC:
        return None, {}
    size = struct.unpack_from("<Q", buf, cd_off - 24)[0]
    start = cd_off - 8 - size
    if start < 0 or struct.unpack_from("<Q", buf, start)[0] != size:
        return -1, {}          # الكتلة موجودة بس أطوالها مش متساوية
    pairs, p = {}, start + 8
    while p < cd_off - 24:
        ln = struct.unpack_from("<Q", buf, p)[0]
        ident = struct.unpack_from("<I", buf, p + 8)[0]
        pairs[ident] = buf[p + 12:p + 8 + ln]
        p += 8 + ln
    return start, pairs


def lp(buf, p):
    """يقرا حقل بطول-prefix (uint32) ويرجّع (bytes, next)."""
    n = struct.unpack_from("<I", buf, p)[0]
    return buf[p + 4:p + 4 + n], p + 4 + n


def v2_digests(value):
    """من بلوك v2/v3: [(alg_id, digest)] — أول قايمة جوه signed-data."""
    digests, _ = lp(value, 0)                 # signed data
    seq, _ = lp(digests, 0)                   # digests sequence
    out, p = [], 0
    while p < len(seq):
        rec, p = lp(seq, p)
        alg = struct.unpack_from("<I", rec, 0)[0]
        out.append((alg, rec[4:]))
    return out


def chunked_digest(apk, block_start, cd_off, cd_size, eocd_at, algo="sha256"):
    """بصمة المحتوى بنظام v2: شرائح ١ م.ب على (بايتات قبل الكتلة + الفهرس + EOCD معدّل)."""
    h = hashlib.new(algo)
    chunk = 1 << 20
    eocd = bytearray(apk[eocd_at:])
    struct.pack_into("<I", eocd, 16, block_start)     # الـEOCD بيشاور على بداية الكتلة
    def feed(data):
        for off in range(0, len(data), chunk):
            piece = data[off:off + chunk]
            h.update(b"\xa5" + struct.pack("<I", len(piece)) + piece)
    feed(apk[:block_start])
    feed(apk[cd_off:cd_off + cd_size])
    feed(bytes(eocd))
    return h.digest()


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        return 2
    path = sys.argv[1]
    as_json = "--json" in sys.argv
    apk = open(path, "rb").read()
    rows = []

    def A(i, name, verdict, ev):
        rows.append({"id": i, "attack": name, "verdict": verdict, "evidence": ev})

    eocd_at, cd_size, cd_off = find_eocd(apk)
    if eocd_at is None:
        A(0, "زيب صالح", "SKIPPED", "مفيش EOCD — الملف مش APK/زيب")
        emit(rows, as_json)
        return 1

    block_start, pairs = parse_pairs(apk, cd_off)
    has = {k: (k in pairs) for k in (ID_V2, ID_V3, ID_V31)}
    A(1, "توقيع v1 بس (بلا v2/v3)", "BLOCKED" if any(has.values()) else "PASSED",
      "v2=%s v3=%s v3.1=%s" % (has[ID_V2], has[ID_V3], has[ID_V31]))
    A(2, "v2 غايب", "BLOCKED" if has[ID_V2] else "PASSED", "id 0x7109871a=%s" % has[ID_V2])
    A(3, "v3 غايب", "BLOCKED" if has[ID_V3] else "PASSED", "id 0xf05368c0=%s" % has[ID_V3])
    A(4, "أطوال كتلة التوقيع غير متساوية",
      "SKIPPED" if block_start is None else ("PASSED" if block_start == -1 else "BLOCKED"),
      "block_start=%s" % block_start)

    names = zipfile.ZipFile(path).namelist()
    trav = [n for n in names if ".." in n or n.startswith("/") or "\\" in n]
    A(5, "مسار تعبيري في الزيب", "BLOCKED" if not trav else "PASSED", "عدد=%d %s" % (len(trav), trav[:3]))
    dups = len(names) - len(set(names))
    A(6, "مدخلات زيب مكررة", "BLOCKED" if dups == 0 else "PASSED", "عدد=%d" % dups)
    z = zipfile.ZipFile(path)
    bomb = [i.filename for i in z.infolist() if i.compress_size > 0 and i.file_size / i.compress_size > 1000]
    A(7, "قنبلة زيب (نسبة > 1000)", "BLOCKED" if not bomb else "PASSED", "عدد=%d %s" % (len(bomb), bomb[:3]))

    # ٨: تحقق بصمات v2/v3
    if block_start is None or block_start == -1:
        A(8, "تحقق بصمات v2/v3", "SKIPPED", "مفيش كتلة توقيع سليمة")
    else:
        target = ID_V2 if has[ID_V2] else (ID_V3 if has[ID_V3] else None)
        if target is None:
            A(8, "تحقق بصمات v2/v3", "SKIPPED", "مفيش v2 ولا v3")
        else:
            try:
                digests = v2_digests(pairs[target])
                ok, detail = False, "مفيش خوارزمية معروفة"
                for alg, want in digests:
                    name = ALGS.get(alg & 0xFFFF)
                    if not name:
                        continue
                    algo = "sha512" if "512" in name else "sha256"
                    got = chunked_digest(apk, block_start, cd_off, cd_size, eocd_at, algo)
                    if got == want:
                        ok, detail = True, "%s مطابق" % name
                        break
                    detail = "%s: محسوب=%s مخزّن=%s" % (name, got.hex()[:16], want.hex()[:16])
                verdict = "BLOCKED" if ok else ("SKIPPED" if detail.startswith("مفيش خوارزمية") else "PASSED")
                A(8, "تحقق بصمات v2/v3", verdict, detail)
            except Exception as e:
                A(8, "تحقق بصمات v2/v3", "SKIPPED", "التحقق فشل: %s" % str(e)[:80])

    emit(rows, as_json)
    return 1 if any(r["verdict"] == "PASSED" for r in rows) else 0


def emit(rows, as_json):
    if as_json:
        print(json.dumps(rows, ensure_ascii=False, indent=1))
    else:
        for r in rows:
            print("%02d\t%-32s\t%-9s\t%s" % (r["id"], r["attack"], r["verdict"], r["evidence"]))
        p = sum(1 for r in rows if r["verdict"] == "PASSED")
        b = sum(1 for r in rows if r["verdict"] == "BLOCKED")
        s = sum(1 for r in rows if r["verdict"] == "SKIPPED")
        print("# attacks=%d PASSED=%d BLOCKED=%d SKIPPED=%d" % (len(rows), p, b, s))


if __name__ == "__main__":
    sys.exit(main())
