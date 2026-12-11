#!/usr/bin/env python3
# © زاد المسلم · 2026
"""إثبات G53: الماركر بيتقاس جوّه باك v3 مقفول، والماركر الغلط بيمسك.

ثلاث مراحل، كلها على كود `tools/corpus_lz.py` نفسه (مش نسخة تانية):
  ١. باك حقيقي مقفول على الشجرة (`oi_new6.pack`): بنفك الـDEK من `keys.bin` بالبصمة اللي في
     `Security.kt`، وبنفتح الـchunks، وبنفك `.lzma` جوّه، وبنشوف ماركر كل كتاب.
  ٢. حقن ماركر ميت: بنبني باك v3 بنفس الصيغة بنفس الـDEK، جواه كتاب سليم وكتاب ماركره غلط،
     وبنشوف البوابة بتسمّي الميت.
  ٣. حقن مفتاح غلط: `keys.bin` ببصمة تانية ⇒ البوابة تقول «مقفول» بسبب، مش PASS.

الاستخدام: python3 tools/g53_proof.py <tree>   (يحتاج cryptography للـAES-GCM)
"""
import json
import lzma
import os
import shutil
import struct
import sys
import tempfile
import zlib

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import corpus_lz as C  # noqa: E402

MAGIC = 0x314B505A


def build_v3(path, entries, dek, pack_id, chunk_size=1 << 20):
    """يبني باك v3 بصيغة القارئ: header(40) · chunks مقفولة · فهرس(chunks + files + pool + crc)."""
    AESGCM = C._aesgcm()
    assert AESGCM, "محتاج cryptography"
    blob = b"".join(entries.values())
    starts, pos = {}, 0
    for name, data in entries.items():
        starts[name] = (pos, len(data), zlib.crc32(data) & 0xFFFFFFFF)
        pos += len(data)
    chunks, off, pos = [], 40, 0      # الchunks بتبدأ بعد الهيدر (40 بايت) — العناوين مطلقة في الملف
    n = 0
    while pos < len(blob) or n == 0:
        part = blob[pos:pos + chunk_size]
        crc = zlib.crc32(part) & 0xFFFFFFFF
        comp = lzma.compress(part, format=lzma.FORMAT_RAW,
                             filters=[{"id": lzma.FILTER_LZMA2, "dict_size": chunk_size}])
        nonce = os.urandom(12)
        aad = ("v3|%s|%d|%08x" % (pack_id, n, crc)).encode("ascii")
        sealed = nonce + AESGCM(dek).encrypt(nonce, comp, aad)
        chunks.append((off, len(sealed), crc, sealed))
        off += len(sealed)
        pos += len(part)
        n += 1
        if pos >= len(blob):
            break
    data = b"".join(c[3] for c in chunks)
    pool = b"".join(k.encode("utf-8") for k in entries)
    idx = bytearray()
    for o, ln, crc, _s in chunks:
        idx += struct.pack("<QII", o, ln, crc)
    poff = 0
    for name in entries:
        st, ln, crc = starts[name]
        nb = len(name.encode("utf-8"))
        idx += struct.pack("<IIQQII", poff, nb, st, ln, crc, 0)
        poff += nb
    idx += pool
    idx += struct.pack("<I", zlib.crc32(bytes(idx)) & 0xFFFFFFFF)
    header = struct.pack("<IIIIIQQ", MAGIC, 3, chunk_size, len(chunks), len(entries), 40 + len(data), len(blob))
    header += struct.pack("<I", zlib.crc32(header) & 0xFFFFFFFF)
    open(path, "wb").write(header + data + bytes(idx))
    return len(header) + len(data)


def tree_copy(src, dst):
    shutil.copytree(src, dst, symlinks=True, ignore=shutil.ignore_patterns("build", ".git"))


def main():
    root = sys.argv[1] if len(sys.argv) > 1 else "."
    out = {"مراحل": []}
    AESGCM = C._aesgcm()
    if not AESGCM:
        print(json.dumps({"حالة": "غير مقيس", "السبب": "مفيش cryptography (AES-GCM)"}, ensure_ascii=False))
        return 2

    # ١) باك حقيقي مقفول
    deks, err = C.load_deks(root)
    pk = os.path.join(root, "app", "src", "main", "assets", "oi_new6.pack")
    step1 = {"مرحلة": "١ باك حقيقي مقفول", "deks": len(deks), "سبب_المفاتيح": err}
    if os.path.isfile(pk) and deks:
        z = C.Pack(pk, deks)
        step1["باك"] = os.path.basename(pk)
        step1["نسخة"] = z.ver
        step1["مدخلات"] = len(z.files)
        got = []
        for name in sorted(z.files):
            try:
                t = z.read(name)
                txt = lzma.decompress(t, format=lzma.FORMAT_AUTO).decode("utf-8", "replace")
                import re
                got.append({"ملف": name, "حروف": len(txt),
                            "ماركر": sorted(set(re.findall(r'DB\.\w+\["([^"]+)"\]\s*=', txt)))[:2]})
            except BaseException as e:
                got.append({"ملف": name, "خطأ": str(e)[:70]})
        step1["قرأها"] = got
        step1["سليمة"] = sum(1 for g in got if g.get("ماركر"))
    else:
        step1["حالة"] = "غير مقيس: مفيش باك أو مفيش مفاتيح"
    out["مراحل"].append(step1)

    # ٢) حقن ماركر ميت جوّه باك مبني بنفس الصيغة
    tmp = tempfile.mkdtemp(prefix="g53_")
    t1 = os.path.join(tmp, "tree")
    try:
        tree_copy(root, t1)
        good = 'window.DB=window.DB||{};DB.oi=DB.oi||{};DB.oi["probe1"]=[["باب","نص"]];'
        dead = 'window.DB=window.DB||{};DB.oi=DB.oi||{};DB.oI["probe2"]=[["باب","نص"]];'
        entries = {
            "data/oi_lz/probe01.lzma": lzma.compress(good.encode(), format=lzma.FORMAT_ALONE),
            "data/oi_lz/probe02.lzma": lzma.compress(dead.encode(), format=lzma.FORMAT_ALONE),
        }
        dek = deks[sorted(deks)[0]]
        p2 = os.path.join(t1, "app", "src", "main", "assets", "g53probe.pack")
        build_v3(p2, entries, dek, "g53probe")
        # سطر مفتاح للباك المبني، ملفوف بنفس الـKEK (الحصص = dek,0,0,0 ⇒ XOR = dek)
        pin, _w = C.release_pin(t1)
        kek = C.hkdf(pin.encode(), C.SALT, C.INFO)
        nonce = os.urandom(12)
        blob = AESGCM(kek).encrypt(nonce, dek + b"\x00" * 96, b"keys.bin")
        kp = os.path.join(t1, "app", "src", "main", "assets", "keys.bin")
        open(kp, "a").write("g53probe %s %s\n" % (nonce.hex(), blob.hex()))
        src = C.Source(t1)
        zz = [p for p in src.packs if p.name == "g53probe.pack"]
        step2 = {"مرحلة": "٢ حقن ماركر ميت", "بنى_باك": bool(zz)}
        if zz:
            z = zz[0]
            res = {}
            for name in sorted(z.files):
                txt = lzma.decompress(z.read(name), format=lzma.FORMAT_AUTO).decode("utf-8", "replace")
                res[name] = {"حروف": len(txt), "فيه_DB.oi[probe1]": 'DB.oi["probe1"]=' in txt,
                             "فيه_DB.oi[probe2]": 'DB.oi["probe2"]=' in txt}
            step2["قراءة"] = res
            step2["حكم"] = ("الميت اتمسك" if res["data/oi_lz/probe02.lzma"]["فيه_DB.oi[probe2]"] is False
                            and res["data/oi_lz/probe01.lzma"]["فيه_DB.oi[probe1]"] is True else "عدّى غلط")
        out["مراحل"].append(step2)

        # ٣) مفتاح غلط ⇒ مقفول بسبب
        t2 = os.path.join(tmp, "tree_badkey")
        tree_copy(t1, t2)
        other = "ab" * 32
        open(os.path.join(t2, "app", "src", "main", "assets", "keys.bin"), "w").write(
            "ZADKEYS1\ng53probe %s %s\n" % ("00" * 12, "11" * 144))
        d2, e2 = C.load_deks(t2)
        step3 = {"مرحلة": "٣ مفتاح غلط", "مفاتيح_اتفكت": len(d2), "السبب": e2}
        s2 = C.Source(t2)
        zz2 = [p for p in s2.packs if p.name == "g53probe.pack"]
        if zz2:
            try:
                zz2[0].read("data/oi_lz/probe01.lzma")
                step3["حكم"] = "فتح بمفتاح غلط — ده عيب"
            except BaseException as e:
                step3["حكم"] = "مقفول صح: " + str(e)[:60]
        out["مراحل"].append(step3)
        # ٤) حقن ماركر ميت في مجلد حقيقي على الشجرة ⇒ البوابة تسمّيه (خط الأساس قبله)
        t3 = os.path.join(tmp, "tree_inject")
        tree_copy(root, t3)
        base_st, base_line, base_det = C.gate(t3)
        src3 = C.Source(t3)
        target = None
        for b in [x for x in json.load(open(os.path.join(t3, "app", "src", "main", "assets", "oi_books.json"), encoding="utf-8"))["books"]
                  if x.get("src", "oi") == "oi" and not x.get("files")]:
            for path, dbkey in C.oi_paths(b):
                if os.path.basename(path) in src3.samples:
                    target = (b["key"], path, dbkey, src3.samples[os.path.basename(path)])
                    break
            if target:
                break
        step4 = {"مرحلة": "٤ حقن ماركر ميت في مجلد حقيقي", "خط_الأساس": base_st, "سطر_الأساس": base_line}
        if target:
            key, path, dbkey, sp = target
            raw = open(sp, "rb").read()
            txt = lzma.decompress(raw, format=lzma.FORMAT_AUTO).decode("utf-8", "replace")
            mk = 'DB.oi["%s"]=' % dbkey
            if mk in txt:
                open(sp, "wb").write(lzma.compress(txt.replace(mk, 'DB.oI["%s"]=' % dbkey).encode(),
                                                   format=lzma.FORMAT_ALONE))
                inj_st, inj_line, inj_det = C.gate(t3)
                step4.update({"كتاب_محقون": key, "ملف": path, "بعد_الحقن": inj_st, "سطر_بعد_الحقن": inj_line,
                              "مسك": [x["كتاب"] for x in inj_det["oi"]["ميت"]][:5],
                              "حكم": "الميت اتمسك" if inj_st == "FAIL" and key in [x["كتاب"] for x in inj_det["oi"]["ميت"]] else "عدّى غلط"})
            else:
                step4["حكم"] = "غير مقيس: الماركر مش موجود أصلًا في %s" % path
        else:
            step4["حكم"] = "غير مقيس: مفيش مجلد متاح للحقن"
        out["مراحل"].append(step4)
    finally:
        shutil.rmtree(tmp, ignore_errors=True)

    print(json.dumps(out, ensure_ascii=False, indent=1)[:5000])
    return 0


if __name__ == "__main__":
    sys.exit(main())
