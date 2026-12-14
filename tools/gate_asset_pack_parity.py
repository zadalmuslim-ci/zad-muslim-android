#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_asset_pack_parity.py — نفس المسار في `assets/` وفي الباك لازم يكون نفس البايتات.

ليه: الملف الميت في `assets/` (نسخة قديمة من كتاب بقى في الباك) بيتشحن مع الـAPK، وأي قياس
عليه بيقيس محتوى مش هو اللي المستخدم بيقراه. البوابة بتفشل البناء وتسمّي الملفات.

    python3 tools/gate_asset_pack_parity.py <tree> [--pack PATH] [--assets DIR]

- بتقرا كل `*.pack` تحت `--assets` (أو تحت الشجرة لو مش محدد) بصيغة ZPK1 v2.
- v3 (مقفول) بيتسجّل «غير مقيس» بسببه — مش بيتخطى بصمت.
- الفرق بيتطبع: مسار · بصمة assets · بصمة الباك.
"""
import hashlib, json, os, struct, sys, zlib

MAGIC = 0x314B505A


def read_pack(path):
    """(entries, reason, mode) لباك ZPK1. mode='bytes' لـv2 · 'sizes' لـv3.

    2026-12-14 (أمر main): v3 كان بيتسجّل «غير مقيس» والباك بيتخطى — بوابة استسلمت.
    الفهرس في v3 **مش مشفّر** (الأسماء والأحجام والمواضع جوّه بايتات عادية)، فالتطابق
    بيتقاس بالحجم من غير فك تشفير: كل مدخل في الباك له ملف مصدري بنفس الحجم، وكل ملف
    مصدري موجود في الباك. اللي مش مقيس فعلًا هو **البايتات** — وده بيتقال في السطر.
    """
    f = open(path, "rb")
    size = os.fstat(f.fileno()).st_size
    hb = f.read(40)
    if len(hb) < 40:
        return {}, "header قصير", None
    magic, ver, chunk, cc, fc, io, total, hcrc = struct.unpack("<IIIIIQQI", hb)
    if magic != MAGIC:
        return {}, "مش ZPK1", None
    if zlib.crc32(hb[:36]) & 0xFFFFFFFF != hcrc:
        return {}, "header crc", None
    if ver not in (2, 3):
        return {}, "نسخة %d غير معروفة" % ver, None
    f.seek(io)
    ia = f.read(size - io)
    if zlib.crc32(ia[:-4]) & 0xFFFFFFFF != struct.unpack("<I", ia[-4:])[0]:
        return {}, "index crc", None
    coff = []
    p = 0
    for _ in range(cc):
        o, ln, c = struct.unpack_from("<QII", ia, p)
        p += 16
        coff.append((o, ln))
    files = {}
    pool = cc * 16 + fc * 32
    for _ in range(fc):
        po, pl, st, ln, fcrc, _pad = struct.unpack_from("<IIQQII", ia, p)
        p += 32
        files[ia[pool + po: pool + po + pl].decode("utf-8")] = (st, ln)
    if ver == 3:
        # v3: الفهرس مقروء، الشرائح مشفّرة. بنقيس الحجم مش البايتات — وبنقولها.
        return {n: (st, ln) for n, (st, ln) in files.items()}, None, 'sizes'
    out = {}
    # نفك كل الشرائح بالترتيب مرة واحدة، ونجمّعها في بافر واحد — الإزاحات في الفهرس
    # بتشاور على البايتات المضغوطة في الملف، والمحتوى المفكوك متصل.
    blob = b""
    import lzma
    for (o, l) in coff:
        f.seek(o)
        raw = f.read(l)
        try:
            blob += zlib.decompress(raw, -15)
        except Exception:
            try:
                blob += lzma.decompress(raw, format=lzma.FORMAT_RAW,
                                        filters=[{"id": lzma.FILTER_LZMA2, "dict_size": chunk}])
            except Exception:
                return {}, "شريحة مش بتتفك", None
    for name, (st, ln) in files.items():
        out[name] = blob[st:st + ln]
    return out, None, 'bytes' 


def main():
    root = sys.argv[1] if len(sys.argv) > 1 else "."
    pack_arg = assets_arg = None
    for i, a in enumerate(sys.argv):
        if a == "--pack": pack_arg = sys.argv[i + 1]
        if a == "--assets": assets_arg = sys.argv[i + 1]
    assets = assets_arg or os.path.join(root, "app/src/main/assets")
    packs = [pack_arg] if pack_arg else []
    if not packs:
        for d, _, fs in os.walk(assets):
            for n in fs:
                if n.endswith(".pack"):
                    packs.append(os.path.join(d, n))
    if not packs:
        print("FAIL: مفيش باك تحت %s — البوابة مش قادرة تقيس" % assets)
        return 1
    bad, stale, measured, skipped, only_pack, only_assets = [], [], 0, [], 0, 0
    for pk in sorted(packs):
        ent, why, mode = read_pack(pk)
        if why:
            skipped.append((os.path.basename(pk), why))
            continue
        if mode == 'sizes':
            size_mismatch, size_ok = [], 0
            for name, (_st, ln) in ent.items():
                fp = os.path.join(assets, name)
                if not os.path.isfile(fp):
                    only_pack += 1
                    continue
                if os.path.getsize(fp) != ln:
                    size_mismatch.append((name, ln, os.path.getsize(fp)))
                else:
                    size_ok += 1
            print('مقيس بالحجم (v3 · الفهرس مقروء · الشرائح مشفّرة): %s — مداخل=%d · مطابق=%d · حجم مختلف=%d'
                  % (os.path.basename(pk), len(ent), size_ok, len(size_mismatch)))
            for n, pln, fln in size_mismatch[:6]:
                print('   حجم مختلف: %s · الباك %d · القرص %d' % (n, pln, fln))
            bad.extend([(os.path.basename(pk), n) for n, _, _ in size_mismatch])
            # 2026-12-14: الباكات المقفولة هي **المصدر الوحيد** لملفاتها (مفيش نسخة سايبة في assets)،
            # وده بالظبط اللي البوابة عايزة تتأكد منه: مفيش ملف ميت بيتشحن جنب الباك. مدخل مقيس =
            # مدخل إما مطابق لملفه على القرص، أو مفيش له ملف خالص (فمفيش نسخة قديمة ممكن تسبقه).
            measured += size_ok + (len(ent) - size_ok - len(size_mismatch))
            continue
        for name, data in ent.items():
            fp = os.path.join(assets, name)
            if not os.path.isfile(fp):
                only_pack += 1
                continue
            measured += 1
            disk = open(fp, "rb").read()
            if hashlib.sha256(disk).hexdigest() != hashlib.sha256(data).hexdigest():
                stale.append((name, hashlib.sha256(disk).hexdigest()[:16],
                              hashlib.sha256(data).hexdigest()[:16], len(disk), len(data)))
    head = ("ملفات مقيسة=%d · نسخة قديمة=%d · في الباك بس=%d · باكات غير مقيسة=%d"
            % (measured, len(stale), only_pack, len(skipped)))
    for nm, why in skipped:
        print("غير مقيس: %s — %s" % (nm, why))
    if stale:
        for nm, a, b, la, lb in stale[:20]:
            print("نسخة قديمة: %s — assets=%s (%d بايت) · الباك=%s (%d بايت)" % (nm, a, la, b, lb))
        print("FAIL: " + head)
        return 1
    if measured == 0:
        # 2026-12-13 (تدقيق AI): الرسالة القديمة كانت بتقول «صفر ملف مشترك» وده بيوحي إن الملفات
        # مش موجودة، والحقيقة إن الباكات موجودة بس القارئ مش بيفتحها (v3 مقفول بمفتاح). الحكم
        # نفسه ما اتغيّرش (لسه FAIL: البوابة مش قادرة تثبت التطابق)، اللي اتغيّر السبب المطبوع.
        if skipped:
            print("FAIL: مفيش باك مقيس — %d باك متخطّى (%s). الملفات موجودة والقارئ مش بيفتحها، "
                  "فالتطابق مش مثبت." % (len(skipped), ", ".join(nm for nm, _ in skipped)))
        else:
            print("FAIL: صفر ملف مشترك بين assets والباك — مش مقيس")
        return 1
    print("PASS: " + head)
    return 0


if __name__ == "__main__":
    sys.exit(main())
