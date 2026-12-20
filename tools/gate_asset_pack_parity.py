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
    # 2026-12-14 (أمر main): مدخل الباك المقفول مالوش ملف سايب في assets، فمقارنته بنفسه
    # بتطلع «مطابق=0 · مختلف=0» = صفر مقارنة. المقارنة الحقيقية: نفس المسار في باك تاني
    # (zad_corpus.pack بيشيل data/bz/bz_001.js بنفس الحجم) أو ملف سايب على القرص.
    indexes = {}
    for pk0 in sorted(packs):
        e0, w0, m0 = read_pack(pk0)
        if not w0:
            indexes[os.path.basename(pk0)] = (m0, e0)
    for pk in sorted(packs):
        ent, why, mode = read_pack(pk)
        if why:
            skipped.append((os.path.basename(pk), why))
            continue
        if mode == 'sizes':
            me = os.path.basename(pk)
            matched = size_ok = 0; size_mismatch = []; unmatched = []
            for name, (_st, ln) in ent.items():
                # مسارات الباك بتبدأ data/ والملفات على القرص تحت assets/vol/data/ — كان
                # بيدوّر في assets/data فميلقاش حاجة ويقول «مالوش مصدر» على كل مدخل.
                fp = os.path.join(assets, name)
                if not os.path.isfile(fp):
                    fp2 = os.path.join(assets, 'vol', name)
                    if os.path.isfile(fp2): fp = fp2
                if os.path.isfile(fp):
                    matched += 1
                    if os.path.getsize(fp) == ln: size_ok += 1
                    else: size_mismatch.append((name + ' (قرص)', ln, os.path.getsize(fp)))
                    continue
                other = [(k, e[name][1]) for k, (m, e) in indexes.items() if k != me and name in e]
                if other:
                    matched += 1
                    k0, ln0 = other[0]
                    if ln0 == ln: size_ok += 1
                    else: size_mismatch.append((name + ' (في ' + k0 + ')', ln, ln0))
                    continue
                unmatched.append(name)
            print('%s — مداخل=%d · اتطابق=%d · نفس الحجم=%d · حجم مختلف=%d · مالوش مصدر=%d'
                  % (me, len(ent), matched, size_ok, len(size_mismatch), len(unmatched)))
            for n, pln, fln in size_mismatch[:6]:
                print('   حجم مختلف: %s · الباك %d · المقابل %d' % (n, pln, fln))
            if unmatched:
                print('   مالوش مصدر خالص (أول ٣): ' + ', '.join(unmatched[:3]))
            bad.extend([(me, n) for n, _, _ in size_mismatch])
            measured += size_ok
            only_pack += len(unmatched)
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
    # 2026-12-14 (قرار main): المصدر الحقيقي للمداخل المقفولة هو `zad_corpus.pack` (مربوط ببصمة
    # في CorpusImport). لو موجود، التطابق بيتقاس عليه مدخل بمدخل (اسم + حجم غير مضغوط).
    # لو مش موجود: **مش فشل ومش PASS صامت** — عدّاد مسمّى في نفس السطر بيقول إنه مش مقيس.
    corpus = os.environ.get("ZAD_CORPUS")
    if not corpus:
        up = root
        for _ in range(4):
            cand = os.path.join(up, "zad_corpus.pack")
            if os.path.isfile(cand):
                corpus = cand
                break
            up = os.path.dirname(os.path.abspath(up))
    corpus_unmeasured = ''
    if corpus and os.path.isfile(corpus):
        cent, cwhy, cmode = read_pack(corpus)
        if cwhy:
            corpus_unmeasured = 'باك الكوربس مش مقروء (%s)' % cwhy
        else:
            csizes = {n: (len(d) if cmode == 'bytes' else d[1]) for n, d in cent.items()}
            cok = cbad = cmiss = 0
            for pk2, (m2, e2) in indexes.items():
                if m2 != 'sizes':
                    continue
                for name, (_st, ln) in e2.items():
                    if name in csizes:
                        if csizes[name] == ln: cok += 1
                        else: cbad += 1; bad.append((pk2, name))
                    else:
                        cmiss += 1
            print('مقارنة بباك الكوربس (zad_corpus.pack · %d مدخل): نفس الحجم=%d · حجم مختلف=%d · مش في الكوربس=%d'
                  % (len(csizes), cok, cbad, cmiss))
            measured += cok
    else:
        corpus_unmeasured = 'باك الكوربس (zad_corpus.pack) مش موجود على القرص'
        print('غير مقيس: تطابق الباكات المقفولة مع zad_corpus.pack — %s' % corpus_unmeasured)
    head = ("ملفات مقيسة=%d · نسخة قديمة=%d · في الباك بس=%d · باكات غير مقيسة=%d%s"
            % (measured, len(stale), only_pack, len(skipped),
               (' · مقابل الكوربس: ' + corpus_unmeasured) if corpus_unmeasured else ''))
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
            return 1
        if corpus_unmeasured:
            # 2026-12-14 (قرار main): مفيش مصدر مرئي ومفيش باك كوربس ⇒ **مش فشل ومش PASS صامت**.
            # عدّاد مسمّى في نفس السطر، والخروج صفر، والسطر بيمنع قراءته كتطابق متحقّق.
            print("NOT-MEASURED: التطابق ما اتقاسش — %s · %d مدخل مقفول بلا مصدر مرئي"
                  % (corpus_unmeasured, only_pack))
            return 0
        print("FAIL: صفر ملف مشترك بين assets والباك — مش مقيس")
        return 1
    print("PASS: " + head)
    return 0


if __name__ == "__main__":
    sys.exit(main())
