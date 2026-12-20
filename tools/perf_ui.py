#!/usr/bin/env python3
"""يقرا uiautomator dump ويرجّع مركز عنصر بالنص أو بالـresource-id.

الاستخدام:
  tools/perf_ui.py tap <ui.xml> "نص"      → يطبع "x y" أو لا شيء
  tools/perf_ui.py first_row <ui.xml>     → أول عنصر قابل للنقر تحت الهيدر
  tools/perf_ui.py has <ui.xml> "نص"      → يطبع 1/0

ليه مش `uiautomator` وحده: العربية في الـdump بتيجي في `text`، والبحث بالنص أضمن من
الإحداثيات. ولو النص مش موجود، الأداة بتقول لا شيء — ما بتخمّنش مكان.
"""
import re
import sys
import xml.etree.ElementTree as ET


def load(path):
    try:
        return ET.parse(path).getroot()
    except Exception as e:
        print(f"UI_PARSE_FAIL: {e}", file=sys.stderr)
        return None


def center(node):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
    if not m:
        return None
    x1, y1, x2, y2 = map(int, m.groups())
    return ((x1 + x2) // 2, (y1 + y2) // 2)


def find_by_text(root, want):
    for node in root.iter("node"):
        t = (node.get("text") or "") + " " + (node.get("content-desc") or "")
        if want in t:
            c = center(node)
            if c:
                return c
    return None


def main(argv):
    if len(argv) < 3:
        print(__doc__)
        return 2
    cmd, path = argv[1], argv[2]
    root = load(path)
    if root is None:
        return 1
    if cmd == "tap":
        want = argv[3] if len(argv) > 3 else ""
        c = find_by_text(root, want)
        if c:
            print(f"{c[0]} {c[1]}")
            return 0
        return 1
    if cmd == "has":
        want = argv[3] if len(argv) > 3 else ""
        print(1 if find_by_text(root, want) else 0)
        return 0
    if cmd == "first_row":
        # أول عنصر قابل للنقر وله نص، بعد أول ٣٠٠ بكسل (تحت الهيدر)
        for node in root.iter("node"):
            if node.get("clickable") != "true":
                continue
            c = center(node)
            if not c or c[1] < 300:
                continue
            if len((node.get("text") or "").strip()) < 3:
                continue
            print(f"{c[0]} {c[1]}")
            return 0
        return 1
    print(__doc__)
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv))
