#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة «الصفر الكدّاب»

⚠️ البوابة بتلقط الباترن، والباترن مش عيب لحد ما تقرا الحارس اللي حواليه.
٤ من ٥١ موضع في أول تشغيل كانوا مش عيوب (حارس hasCoords · صفر حقيقي · كود ميّت) — التصنيف على الدالة مش على السطر.
(أ) بتدّعي قيمة · (ب) بتدّعي فاضي. التصنيف المصحَّح في tools/FAKE_ZERO_TRIAGE.tsv.: مسار عرض بيرجّع قيمة افتراضية بدل ما يفشل.

أخطر الأنواع مش الصفر — الإحداثي: `MosquesScreen.kt:64-65` بيرجّع `0.0/0.0` (خليج غينيا) بدل ما يفشل.
التصنيف بالعين في `tools/FAKE_ZERO_TRIAGE.tsv` (أ=٨ معلومة غلط · ب=٢٠ شاشة فاضية · ج=٢٣ مش عيب).

العيب الأصلي (2026-12-14، `KBank.kt:218`): `man?.order?.size ?: 0` بيحوّل «الفهرس مش مقروء» لـ«صفر مجموعة»،
فالشاشة بتعدّي وهي فاضية والمستخدم يفتكر إن مفيش حاجة. الصفر هنا مش قيمة، ده **ادّعاء**.

⚠️ مش كل `?: 0` عيب. عدّاد بيبدأ من صفر صح. الفرق: **القيمة بتتعرض للمستخدم** (مسار عرض/تشخيص)
⇒ عيب · **القيمة بتتجمّع في عدّاد/إحصائية** ⇒ مقبول.

التصنيف (مقيس، مش تقدير):
  · display  = السطر فيه نداء عرض (`Text(` · `ZadType(` · `ZadRow(` · `sub =` · `label` · `tag =`)
               أو الدالة اللي فيها السطر معلّمة `@Composable`.
  · counter  = السطر فيه اسم عدّاد (`count` · `size` · `sum` · `total` · `ms` · `freq` · `n=`) وبلا نداء عرض.
  · other    = الباقي — **مش بيتحسب عيب**، بيتطبع لوحده.

الاستخدام:
    python3 tools/gate_fake_zero.py [ROOT]                 # يقيس ويطبع + يفشل لو display زاد عن الأساس
    python3 tools/gate_fake_zero.py [ROOT] --write-baseline
    python3 tools/gate_fake_zero.py [ROOT] --selftest       # كاناري: عرض ⇒ FAIL · عدّاد ⇒ PASS
"""
import io
import os
import re
import sys

BASELINE = "tools/FAKE_ZERO_BASELINE.tsv"
# 2026-12-21 (أمر main): مفيش أساس بالعدد. أي ملف جديد فيه display default بيفشل،
# إلا لو مسجّل بالمسار والسبب والتاريخ هنا. الهوية، مش العدد.
ALLOWLIST = "tools/fake_zero_allowlist.tsv"
SRC = "app/src/main/java/com/zadmuslim/app2"

DEFAULT_RE = re.compile(r"\?\:\s*(0\b|-1\b|\"\"|emptyList\(\)|emptyMap\(\))")
UI_RE = re.compile(r"(Text\(|ZadType\(|ZadRow\(|Row\(|ZadLargeTitle\(|sub\s*=|label\s*=|tag\s*=|Modifier\.testTag)")
COUNT_RE = re.compile(r"(count|size|sum|total|ms\b|freq|\bn\s*=)")
FUN_RE = re.compile(r"^\s*(?:@Composable\s*)?(?:internal |private |public )?fun\s+([A-Za-z0-9_]+)")


def classify(lines, i):
    """display / counter / other — الحكم من السطر نفسه ومن أقرب توقيع دالة فوقه."""
    line = lines[i]
    if UI_RE.search(line):
        return "display"
    # أقرب توقيع دالة فوق السطر (٤٠ سطر لفوق كحد أقصى)
    j = i
    while j >= 0 and i - j <= 40:
        if FUN_RE.search(lines[j]):
            window = "\n".join(lines[max(0, j - 3):j + 1])
            if "@Composable" in window:
                return "display"
            break
        j -= 1
    if COUNT_RE.search(line):
        return "counter"
    return "other"


def scan(root):
    d = os.path.join(root, SRC)
    rows = []
    for name in sorted(os.listdir(d)):
        if not name.endswith(".kt"):
            continue
        path = os.path.join(d, name)
        lines = io.open(path, encoding="utf-8").read().splitlines()
        for i, line in enumerate(lines):
            if DEFAULT_RE.search(line):
                rows.append((name, i + 1, classify(lines, i), line.strip()[:120]))
    return rows


def report(rows, root, out=sys.stdout):
    disp = [r for r in rows if r[2] == "display"]
    cnt = [r for r in rows if r[2] == "counter"]
    oth = [r for r in rows if r[2] == "other"]
    out.write("FAKE-ZERO: %d default-return sites · display=%d · counter=%d · other=%d\n"
              % (len(rows), len(disp), len(cnt), len(oth)))
    for n, ln, k, txt in disp:
        out.write("DISPLAY\t%s:%d\t%s\n" % (n, ln, txt))
    base = os.path.join(root, BASELINE)
    if not os.path.isfile(base):
        out.write("FAKE-ZERO: NO BASELINE (%s) — display count printed, not gated\n" % BASELINE)
        return 0
    want = {}
    for raw in io.open(base, encoding="utf-8"):
        if not raw.strip() or raw.startswith("#"):
            continue
        p = raw.rstrip("\n").split("\t")
        if len(p) >= 2:
            want[p[0]] = int(p[1])
    bad = []
    for k, v in want.items():
        got = len([r for r in disp if r[0] == k])
        if got > v:
            bad.append((k, v, got))
    for k, v, got in bad:
        out.write("REGRESSED\t%s\tdisplay defaults %d -> %d\n" % (k, v, got))
    new_files = sorted(set(r[0] for r in disp) - set(want))
    allowed = {}
    ap = os.path.join(root, ALLOWLIST)
    if os.path.isfile(ap):
        for raw in io.open(ap, encoding="utf-8"):
            if not raw.strip() or raw.startswith("#"):
                continue
            q = raw.rstrip("\n").split("\t")
            if len(q) >= 2 and q[1].strip():
                allowed[q[0]] = q[1].strip()
    unallowed = []
    for k in new_files:
        if k in allowed:
            out.write("NEW-ALLOWED\t%s\t%s\n" % (k, allowed[k][:90]))
        else:
            out.write("NEW\t%s\t%d display defaults (nothing to compare against)\n" % (k, len([r for r in disp if r[0] == k])))
            unallowed.append(k)
    ok = not bad and not unallowed
    if unallowed:
        out.write("NEW_UNALLOWED=%d %s\n" % (len(unallowed), ",".join(unallowed)))
    out.write("FAKE-ZERO: %s\n" % ("PASS" if ok else "FAIL"))
    return 0 if ok else 1


def write_baseline(rows, root):
    disp = [r for r in rows if r[2] == "display"]
    per = {}
    for n, ln, k, txt in disp:
        per[n] = per.get(n, 0) + 1
    p = os.path.join(root, BASELINE)
    with io.open(p, "w", encoding="utf-8") as f:
        f.write("# file\tdisplay_defaults — measured by tools/gate_fake_zero.py on the tree it ran on\n")
        for k in sorted(per):
            f.write("%s\t%d\n" % (k, per[k]))
    print("WROTE " + p + " (" + str(len(per)) + " files · " + str(len(disp)) + " sites)")


def selftest():
    d = "/tmp/fake-zero-selftest"
    os.makedirs(d + "/" + SRC, exist_ok=True)
    io.open(d + "/" + SRC + "/Screen.kt", "w", encoding="utf-8").write(
        "package x\n\n@Composable\nfun AScreen() {\n    val n = data?.size ?: 0\n    Text(\"n=\" + n)\n}\n")
    io.open(d + "/" + SRC + "/Counter.kt", "w", encoding="utf-8").write(
        "package x\n\nfun countThings(): Int {\n    return store?.count ?: 0\n}\n")
    rows = scan(d)
    disp = [r for r in rows if r[2] == "display"]
    cnt = [r for r in rows if r[2] == "counter"]
    bad = 0
    if len(disp) == 1 and disp[0][0] == "Screen.kt":
        print("CAUGHT\ta default on a display path is counted as display")
    else:
        print("MISSED\tdisplay path default was not classified as display: " + str(rows)); bad += 1
    if len(cnt) == 1 and cnt[0][0] == "Counter.kt":
        print("CAUGHT\ta default on a counter is not a defect")
    else:
        print("MISSED\tcounter default was not classified as counter: " + str(rows)); bad += 1
    print("SELFTEST: 2 cases · %d missed · %s" % (bad, "PASS" if bad == 0 else "FAIL"))
    return 0 if bad == 0 else 1


def main(argv):
    root = "."
    for a in argv[1:]:
        if not a.startswith("-"):
            root = a
    if "--selftest" in argv:
        return selftest()
    rows = scan(root)
    if "--write-baseline" in argv:
        write_baseline(rows, root)
        return 0
    return report(rows, root)


if __name__ == "__main__":
    sys.exit(main(sys.argv))
