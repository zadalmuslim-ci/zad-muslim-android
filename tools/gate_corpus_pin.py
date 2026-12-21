#!/usr/bin/env python3
# © زاد المسلم · 2026
"""بوابة بصمة الحزمة: الملف اللي البناء هياخده لازم يطابق الـpin اللي الكود بيثق فيه.

**المصدر الوحيد للحقيقة هو `CorpusImport.kt`** (`EXPECTED_SHA` و`BYTES`). السكربت بيقراهم من الكود نفسه،
مش من نسخة تانية — عشان ما يحصلش إن البوابة تقيس ملف مقابل رقم قديم.

الاستخدام:
    python3 tools/gate_corpus_pin.py <pack> <CorpusImport.kt>

بيرجع 1 لو الحجم أو البصمة مختلفين، أو لو الملف مش موجود. بيطبع الاتنين (المتوقع والمقيس) عشان الفرق يبان.
السبب: باك وسيط قديم (٢٩١٬٩٢٤٬٦٣٤) مقابل pin (٣٣٩٬١٣٢٬٥٠٩) عدّى كل التستات وطلع كتاب غلط للمستخدم.
"""
import hashlib
import os
import re
import sys


def expected(kt):
    src = open(kt, encoding='utf-8').read()
    sha = re.search(r'EXPECTED_SHA\s*=\s*"([0-9a-f]{64})"', src)
    by = re.search(r'BYTES\s*=\s*([0-9_]+)L', src)
    en = re.search(r'ENTRIES\s*=\s*([0-9_]+)', src)
    if not sha or not by:
        raise SystemExit("FAIL: EXPECTED_SHA/BYTES مش موجودين في %s" % kt)
    return (sha.group(1), int(by.group(1).replace('_', '')),
            int(en.group(1).replace('_', '')) if en else None)


def count_tree(tree):
    """عدد ملفات .lzma في الشجرة — لازم يساوي ENTRIES، وإلا فيه كتاب مش داخل الحزمة."""
    import glob as _g
    return len(_g.glob(os.path.join(tree, 'vol/data/oi_lz/*.lzma')))


def measure(path):
    h = hashlib.sha256()
    n = 0
    with open(path, 'rb') as f:
        while True:
            b = f.read(1 << 20)
            if not b:
                break
            n += len(b)
            h.update(b)
    return h.hexdigest(), n


def canary() -> int:
    """كاناري في الاتجاهين: حزمة تطابق الـpin تعدّي، وحزمة مختلفة الحجم أو البصمة تحمر."""
    import subprocess, tempfile
    ok = True
    with tempfile.TemporaryDirectory() as d:
        pack = os.path.join(d, "canary.pack")
        data = b"zad-canary-pack\n"
        open(pack, "wb").write(data)
        sha = hashlib.sha256(data).hexdigest()
        kt = os.path.join(d, "CorpusImport.kt")
        cases = (("مطابق", sha, len(data), 0),
                 ("حجم مختلف", sha, len(data) + 1, 1),
                 ("بصمة مختلفة", "0" * 64, len(data), 1))
        for label, want_sha, want_bytes, want_rc in cases:
            open(kt, "w", encoding="utf-8").write(
                'object CorpusImport {\n    const val EXPECTED_SHA = "%s"\n    const val BYTES = %dL\n}\n'
                % (want_sha, want_bytes))
            rc = subprocess.run([sys.executable, __file__, pack, kt],
                                capture_output=True, text=True).returncode
            good = (rc == want_rc)
            ok = ok and good
            print("CANARY gate_corpus_pin %-14s rc=%d متوقع=%d %s"
                  % (label, rc, want_rc, "OK" if good else "FAIL — اتجاه غلط"))
    print("CANARY gate_corpus_pin %s" % ("OK" if ok else "FAIL"))
    return 0 if ok else 1


def main() -> int:
    if '--canary' in sys.argv:
        return canary()
    if len(sys.argv) < 3:
        print(__doc__)
        return 2
    args = sys.argv[1:]
    tree = None
    if '--tree' in args:
        i = args.index('--tree')
        tree = args[i + 1]
        del args[i:i + 2]
    pack, kt = args[0], args[1]
    want_sha, want_bytes, want_entries = expected(kt)
    print("PIN     sha256=%s bytes=%d  (from %s)" % (want_sha, want_bytes, kt))
    try:
        got_sha, got_bytes = measure(pack)
    except OSError as e:
        print("FAIL    الملف مش موجود: %s (%s)" % (pack, e))
        return 1
    print("MEASURED sha256=%s bytes=%d  (%s)" % (got_sha, got_bytes, pack))
    if got_sha != want_sha or got_bytes != want_bytes:
        print("FAIL    الحزمة اللي البناء هياخدها مش اللي الكود بيتوقعها")
        if got_bytes != want_bytes:
            print("        فرق الحجم: %d بايت" % (got_bytes - want_bytes))
        return 1
    bad = False
    # 2026-12-12 (قرار main): العدّ مش قياس محتوى. البوابة كانت بتقارن الحزمة بالـpin (صح) وبعدين
    # تعدّ ملفات .lzma في الشجرة (٣٩١ = ٣٩١) — فتبديل ١٣ كتاب في الشجرة كان بيعدي PASS والحزمة
    # المشحونة فيها البايتات القديمة. مقيس: بعد تبديل ١٣ ملف، البوابة قالت PASS والمانيفست بيقول
    # ٣٧٨ مطابق · ١٣ مختلف · ١ مفقود. دلوقتي كل ملف في الشجرة بيتقارن ببصمته في مانيفست الحزمة.
    # المانيفست المرجعي: جانب الحزمة لو موجود، وإلا النسخة المتتبَّعة في الشجرة (عشان البوابة
    # تشتغل في CI حيث الحزمة بتتنزّل لوحدها كـrelease asset).
    man = pack + ".manifest"
    if not os.path.isfile(man):
        man = os.path.join(os.path.dirname(os.path.abspath(__file__)), "corpus_pack.manifest")
    if tree:
        if not os.path.isfile(man):
            print("FAIL    مانيفست الحزمة مش موجود: %s — مفيش قياس محتوى" % man)
            return 1
        diff, miss = [], []
        for line in open(man, encoding='utf-8').read().splitlines()[1:]:
            parts = line.split(None, 1)
            if len(parts) != 2:
                continue
            want, rel = parts[0], parts[1].strip()
            if not rel.startswith("vol/"):
                continue   # سطر توقيع/ملخص، مش مدخل ملف
            fp = os.path.join(tree, rel)
            if not os.path.isfile(fp):
                miss.append(rel)
            elif measure(fp)[0] != want:
                diff.append(rel)
        total = len(diff) + len(miss)
        print("CONTENT مختلف=%d · مفقود=%d" % (len(diff), len(miss)))
        if diff or miss:
            for r in (diff + miss)[:20]:
                print("        مختلف/مفقود: %s" % r)
            print("FAIL    محتوى الشجرة مش هو محتوى الحزمة — أعد بناء الحزمة من الشجرة ثم ارفعها")
            bad = True
        # 2026-12-12 (قرار main): الاتجاه التاني. العدّ (٣٩١ = ٣٩١) مش قياس — ١٩ كتاب في الشجرة
        # مش داخل الحزمة والعدّ بيقول PASS. السؤال الصح: كل .lzma في الشجرة **جوه** الحزمة؟
        in_pack = set()
        for line in open(man, encoding='utf-8').read().splitlines()[1:]:
            parts = line.split(None, 1)
            if len(parts) == 2 and parts[1].strip().endswith('.lzma'):
                in_pack.add(parts[1].strip())
        import glob as _g2
        tree_lz = sorted(os.path.relpath(p2, tree)
                         for p2 in _g2.glob(os.path.join(tree, 'vol/data/oi_lz/*.lzma')))
        outside = [r for r in tree_lz if r not in in_pack]
        print("COVER   في الشجرة=%d · في الحزمة=%d · بره الحزمة=%d"
              % (len(tree_lz), len(in_pack), len(outside)))
        if outside:
            for r in outside[:20]:
                print("        بره الحزمة: %s" % r)
            print("FAIL    %d كتاب في الشجرة مش داخل الحزمة — ضيف مفاتيحهم لـKEYS_corpus.txt"
                  % len(outside))
            bad = True
    if tree and want_entries is not None:
        n = count_tree(tree)
        print("TREE    %d ملف .lzma · ENTRIES في CorpusImport = %d" % (n, want_entries))
        if n != want_entries:
            print("FAIL    عدد ملفات الشجرة ≠ عدد مداخل الحزمة — %d كتاب مش داخل الحزمة" % (n - want_entries))
            bad = True
    if bad:
        return 1
    print("PASS    الحزمة اللي البناء هياخدها هي اللي الكود بيتوقعها")
    return 0


if __name__ == '__main__':
    sys.exit(main())
