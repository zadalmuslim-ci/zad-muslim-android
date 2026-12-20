#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""ui_consistency_audit — مسح آلي لاتساق الواجهة: مقاسات/ألوان/أنصاف أقطار/ظلال مكتوبة بالإيد، وحالات ناقصة.

usage: ui_consistency_audit.py <tree> [out_dir]
"""
import os
import re
import sys
import collections

PKG = os.path.join("app", "src", "main", "java", "com", "zadmuslim", "app2")
# ملفات مسموح فيها بالأرقام الخام: التوكنز نفسها.
TOKEN_FILES = {"DesignSpec.kt", "ThemeV2.kt", "ThemeTokens.kt", "Themes22.kt", "Themes37.kt"}


def strip_comments(s):
    s = re.sub(r"/\*.*?\*/", "", s, flags=re.S)
    return "\n".join(re.sub(r"//.*$", "", l) for l in s.splitlines())


def scan(root):
    base = os.path.join(root, PKG)
    out = []
    for f in sorted(os.listdir(base)):
        if not f.endswith(".kt"):
            continue
        raw = open(os.path.join(base, f), encoding="utf-8", errors="replace").read()
        s = strip_comments(raw)
        lines = s.splitlines()
        row = dict(file=f, dp=0, sp=0, color=0, radius=0, shadow=0, shadow_dp=0,
                   buttons=0, enabled=0, lists=0, empty=0, loads=0, loading=0,
                   dp_lines=[], color_lines=[], radius_lines=[], shadow_lines=[])
        for i, L in enumerate(lines, 1):
            if f not in TOKEN_FILES:
                for m in re.finditer(r"\b\d+(?:\.\d+)?\.(dp|sp)\b", L):
                    if m.group(1) == "dp":
                        row["dp"] += 1
                        row["dp_lines"].append(i)
                    else:
                        row["sp"] += 1
                for m in re.finditer(r"Color\(0x[0-9A-Fa-f]{6,8}\)|Color\.(White|Black|Red|Green|Blue|Gray|DarkGray|LightGray|Yellow|Magenta|Cyan)\b", L):
                    row["color"] += 1
                    row["color_lines"].append(i)
            for m in re.finditer(r"RoundedCornerShape\(\s*\d+(?:\.\d+)?(?:\.dp)?", L):
                row["radius"] += 1
                row["radius_lines"].append(i)
            for m in re.finditer(r"\.shadow\(|elevation\s*=", L):
                row["shadow"] += 1
                row["shadow_lines"].append(i)
            for m in re.finditer(r"elevation\s*=\s*\d+(?:\.\d+)?\.dp", L):
                row["shadow_dp"] += 1
        # حالات
        row["buttons"] = len(re.findall(r"ZadFilledButton\(|ZadTextButton\(|Button\(|OutlinedButton\(", s))
        row["enabled"] = len(re.findall(r"enabled\s*=", s))
        row["lists"] = len(re.findall(r"LazyColumn\(|items\(|itemsIndexed\(", s))
        row["empty"] = len(re.findall(r"isEmpty\(\)|\.isEmpty\b|isNotEmpty\(\)|فاضي|مفيش|لا يوجد|لسه ما", s))
        row["loads"] = len(re.findall(r"runCatching|try \{|Thread\(|CoroutineScope|launch\(|readText|readBytes|openStream", s))
        row["loading"] = len(re.findall(r"loading|isLoading|progress|Progress|Spinner|جار", s))
        out.append(row)
    return out


def main(root, outdir):
    rows = scan(root)
    os.makedirs(outdir, exist_ok=True)
    tot = {k: sum(r[k] for r in rows) for k in ("dp", "sp", "color", "radius", "shadow", "shadow_dp")}
    # ١. مقاسات مكتوبة بالإيد
    by_size = sorted([r for r in rows if r["dp"] + r["sp"]], key=lambda r: -(r["dp"] + r["sp"]))
    # ٢. ألوان مباشرة
    by_color = sorted([r for r in rows if r["color"]], key=lambda r: -r["color"])
    # ٣. نصف قطر وظل
    by_radius = sorted([r for r in rows if r["radius"]], key=lambda r: -r["radius"])
    by_shadow = sorted([r for r in rows if r["shadow_dp"]], key=lambda r: -r["shadow_dp"])
    # ٤. حالات: زرار بلا enabled، قائمة بلا فراغ، تحميل بلا حالة
    no_disabled = [r for r in rows if r["buttons"] and not r["enabled"]]
    no_empty = [r for r in rows if r["lists"] and not r["empty"]]
    no_loading = [r for r in rows if r["loads"] and not r["loading"]]

    md = []
    md.append("# تدقيق الاتساق البصري — %d ملف واجهة\n" % len(rows))
    md.append("## الإجمالي\n")
    md.append("| الفئة | العدد |\n|---|---|")
    md.append("| مقاس dp مكتوب بالإيد | %d |" % tot["dp"])
    md.append("| مقاس sp مكتوب بالإيد | %d |" % tot["sp"])
    md.append("| لون مباشر خارج الثيمات | %d |" % tot["color"])
    md.append("| نصف قطر مكتوب بالإيد | %d |" % tot["radius"])
    md.append("| ظل بارتفاع مكتوب بالإيد | %d |" % tot["shadow_dp"])
    md.append("| ملفات فيها زرار بلا `enabled` | %d |" % len(no_disabled))
    md.append("| ملفات فيها قائمة بلا حالة فراغ | %d |" % len(no_empty))
    md.append("| ملفات فيها قراءة/تحميل بلا حالة تحميل | %d |" % len(no_loading))

    def table(title, items, key, extra=None):
        md.append("\n## %s\n" % title)
        md.append("| # | ملف | العدد | مواضع |")
        md.append("|---|---|---|---|")
        for i, r in enumerate(items[:40], 1):
            where = ""
            if extra and r.get(extra):
                where = ", ".join(str(x) for x in r[extra][:12])
            md.append("| %d | %s | %d | %s |" % (i, r["file"], r[key], where))

    table("١. مقاسات dp/sp مكتوبة بالإيد (الأكثر تكرارًا)", by_size, "dp", "dp_lines")
    table("٢. ألوان مباشرة خارج نظام الثيمات", by_color, "color", "color_lines")
    table("٣أ. أنصاف أقطار مكتوبة بالإيد", by_radius, "radius", "radius_lines")
    table("٣ب. ظلال بارتفاع مكتوب بالإيد", by_shadow, "shadow_dp", "shadow_lines")

    md.append("\n## ٤أ. زرار بلا حالة معطّلة (%d ملف)\n" % len(no_disabled))
    md.append(", ".join("%s(%d)" % (r["file"], r["buttons"]) for r in sorted(no_disabled, key=lambda r: -r["buttons"])[:40]))
    md.append("\n## ٤ب. قائمة بلا حالة فراغ (%d ملف)\n" % len(no_empty))
    md.append(", ".join("%s(%d)" % (r["file"], r["lists"]) for r in sorted(no_empty, key=lambda r: -r["lists"])[:40]))
    md.append("\n## ٤ج. قراءة/تحميل بلا حالة تحميل (%d ملف)\n" % len(no_loading))
    md.append(", ".join("%s(%d)" % (r["file"], r["loads"]) for r in sorted(no_loading, key=lambda r: -r["loads"])[:40]))
    md.append("")

    p = os.path.join(outdir, "ui_consistency_audit.md")
    open(p, "w", encoding="utf-8").write("\n".join(md))
    # CSV
    keys = ["file", "dp", "sp", "color", "radius", "shadow_dp", "buttons", "enabled", "lists", "empty", "loads", "loading"]
    c = os.path.join(outdir, "ui_consistency_audit.csv")
    with open(c, "w", encoding="utf-8") as fh:
        fh.write(",".join(keys) + "\n")
        for r in sorted(rows, key=lambda r: -(r["dp"] + r["sp"] + r["color"])):
            fh.write(",".join(str(r[k]) for k in keys) + "\n")
    print("\n".join(md[:40]))
    print("\nWROTE", p, c)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else "/tmp/audit"))
