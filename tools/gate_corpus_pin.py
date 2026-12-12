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
import re
import sys


def expected(kt):
    src = open(kt, encoding='utf-8').read()
    sha = re.search(r'EXPECTED_SHA\s*=\s*"([0-9a-f]{64})"', src)
    by = re.search(r'BYTES\s*=\s*([0-9_]+)L', src)
    if not sha or not by:
        raise SystemExit("FAIL: EXPECTED_SHA/BYTES مش موجودين في %s" % kt)
    return sha.group(1), int(by.group(1).replace('_', ''))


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


def main() -> int:
    if len(sys.argv) < 3:
        print(__doc__)
        return 2
    pack, kt = sys.argv[1], sys.argv[2]
    want_sha, want_bytes = expected(kt)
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
    print("PASS    الحزمة اللي البناء هياخدها هي اللي الكود بيتوقعها")
    return 0


if __name__ == '__main__':
    sys.exit(main())
