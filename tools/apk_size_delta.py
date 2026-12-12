#!/usr/bin/env python3
"""فرق الحجم بين APK قبل وAPK بعد، بالبايت، وبالأسماء.

الاستخدام:  python3 tools/apk_size_delta.py <before.apk> <after.apk> [--filter metrics]

بيطبع:
  * حجم الملفين وفرقهم بالبايت والكيلو؛
  * أكتر ٢٠ مدخل اتغيّر حجمه (من داخل الـAPK)؛
  * مجموع مداخل مطابقة لفلتر (افتراضيًا `metrics`) — يعني نصيب المكتبة الجديدة؛
  * `APK_DELTA <بايت> <كيلو>` كسطر واحد للوج.

قواعد: ملف مش موجود = FAIL، مش صفر. APK غير صالح = FAIL. مفيش تقدير.
"""
import sys
import zipfile


def entries(path):
    with zipfile.ZipFile(path) as z:
        return {i.filename: i.file_size for i in z.infolist() if not i.is_dir()}


def main(argv):
    if len(argv) < 3:
        print(__doc__)
        return 2
    before, after = argv[1], argv[2]
    flt = argv[argv.index("--filter") + 1] if "--filter" in argv else "metrics"
    try:
        b = entries(before)
        a = entries(after)
    except (FileNotFoundError, zipfile.BadZipFile) as e:
        print(f"FAIL: {e}")
        return 1
    import os
    sb, sa = os.path.getsize(before), os.path.getsize(after)
    print(f"before={sb} bytes ({sb/1024:.1f} KB)")
    print(f"after ={sa} bytes ({sa/1024:.1f} KB)")
    print(f"delta ={sa-sb} bytes ({(sa-sb)/1024:.1f} KB)")

    diffs = []
    for name in set(a) | set(b):
        d = a.get(name, 0) - b.get(name, 0)
        if d:
            diffs.append((d, name, b.get(name, 0), a.get(name, 0)))
    diffs.sort(reverse=True)
    print(f"entries changed: {len(diffs)}")
    for d, name, x, y in diffs[:20]:
        print(f"  {d:+8d}  {name}  ({x} -> {y})")
    lib = sum(d for d, name, _, _ in diffs if flt in name)
    print(f"filter '{flt}': {lib:+d} bytes ({lib/1024:.1f} KB)")
    print(f"APK_DELTA {sa-sb} {(sa-sb)/1024:.1f}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
