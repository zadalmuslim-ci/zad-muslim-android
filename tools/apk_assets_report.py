#!/usr/bin/env python3
# © زاد المسلم · 2026
"""توزيع حجم الأصول جوّه الـAPK نفسه — من الملف الناتج، مش من الشجرة.

الاستخدام:  python3 tools/apk_assets_report.py app/build/outputs/apk/debug/app-debug.apk
"""
import os
import sys
import zipfile

GROUPS = [
    ("assets/vol/", "assets/vol/ (mushaf pages)"),
    ("assets/data/", "assets/data/ (books + indexes)"),
    ("assets/fonts/", "assets/fonts/"),
    ("assets/oi_index.js", "assets/oi_index.js"),
    ("assets/fatawa_plain.pack", "assets/fatawa_plain.pack"),
    ("assets/keys.bin", "assets/keys.bin"),
    ("res/", "res/ (compiled)"),
    ("classes", "classes*.dex"),
    ("META-INF/", "META-INF (signature)"),
]


def group_of(name: str) -> str:
    for prefix, label in GROUPS:
        if name.startswith(prefix):
            return label
    if name.startswith("assets/"):
        return "assets/ (rest)"
    return "APK (rest)"


def main(argv) -> int:
    if len(argv) < 2:
        print(__doc__)
        return 2
    apk = argv[1]
    if not os.path.isfile(apk):
        print("FAIL: no such file: " + apk)
        return 1
    total_apk = os.path.getsize(apk)
    stored, raw, count = {}, {}, {}
    with zipfile.ZipFile(apk) as z:
        for i in z.infolist():
            g = group_of(i.filename)
            stored[g] = stored.get(g, 0) + i.compress_size
            raw[g] = raw.get(g, 0) + i.file_size
            count[g] = count.get(g, 0) + 1
    print("APK: %s" % apk)
    print("APK_BYTES=%d (%.2f MiB)" % (total_apk, total_apk / 1048576))
    print("%-32s %14s %14s %7s" % ("group", "in APK", "uncompressed", "files"))
    for g in sorted(stored, key=lambda k: -stored[k]):
        print("%-32s %14d %14d %7d" % (g, stored[g], raw[g], count[g]))
    assets = sum(v for k, v in stored.items() if k.startswith("assets/") or k.startswith("res/"))
    print("---")
    print("ASSETS_PLUS_RES=%d (%.2f MiB) = %.1f%% of the APK"
          % (assets, assets / 1048576, 100.0 * assets / total_apk if total_apk else 0))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
