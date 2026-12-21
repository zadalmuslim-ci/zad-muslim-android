#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يحدّث `tools/HIDDEN.tsv`: كل صف `hidden` في `oi_books.json` بسطر، بسببِه المكتوب ودليل محتواه.

**السبب:** كوميت `1e3b072` خفى ٢٢٦ صف بقاعدة بتشوف دليل محتوى واحد (`vol/data/oi_lz`) وتسيب
التاني (`vol/data/*.js`). من ساعتها و«عدد المخفيين» رقم مجهول. السجل ده بيسمّي كل صف.

**السبب المكتوب مش بيتولّد:** المفردات (`alias` · `second-copy` · `screen` · `corpus-only` ·
`archive-only`) قرار مقيس، والملف هو مصدره الوحيد. السكربت بيحافظ على السبب الموجود
ويرفض يكتب فوقه:

  · صف مخفي موجود في السجل  → السبب والملاحظة بتفضلوا زي ما هما (بيتحدّث الاسم والمحتوى بس).
  · صف مخفي جديد مش في السجل → بيتكتب `no-reason` (والبوابة G135 بتحمرّ عليه فورًا).
  · صف `shown` (كان مخفي واتعرّض) → بيتنقل زي ما هو؛ السجل هو مصدره الوحيد.
  · سطر في السجل لصف مش مخفي → بيتشال (السجل بايت).

`--check` بيقارن الملف باللي السكربت كان هيكتبه ويفشل لو مختلف — بيتنادى من البوابات.

    python3 tools/gen_hidden.py [tree] [--check]
"""
import glob
import json
import os
import sys

A = os.path.join("app", "src", "main", "assets")
OUT = os.path.join("tools", "HIDDEN.tsv")
COLS = ["key", "name", "reason", "reason_source", "content", "content_files", "note"]
HEADER = [
    "# سجل الصفوف المخفية في oi_books.json — كل صف مخفي بسببِه المكتوب ودليله.",
    "# البوابة tools/gate_hidden.py بتقراه: صف مخفي بلا سبب مكتوب = FAIL.",
    "# reason: alias · second-copy · screen · corpus-only · archive-only · unverified-source · shown (حالة: مش مخفي)",
    "\t".join(COLS),
]


def shipped_volumes(root):
    d = os.path.join(root, A, "vol", "data", "oi_lz")
    return {os.path.basename(p) for p in glob.glob(os.path.join(d, "*.lzma"))
            if not p.endswith("_idx.lzma")}


def declared_content(root, book, shipped):
    """الملفات المعلنة في الصف والموجودة فعلًا. بيشوف الدليلين: `oi_lz` و`vol/data`."""
    assets = os.path.join(root, A)
    got = []
    for f in (book.get("files") or []):
        f = str(f)
        cands = [f, os.path.join("vol", "data", f)]
        if f.startswith("data/"):
            cands.append(os.path.join("vol", "data", f[5:]))
        for c in cands:
            if os.path.isfile(os.path.join(assets, c)):
                got.append(c)
                break
    n = int(book.get("n") or 0)
    parts = book.get("parts") or []
    if parts:
        for p in parts:
            k = p.split("|")[0].strip()
            if "%s01.lzma" % k in shipped:
                got.append(k + "01.lzma")
    else:
        for i in range(1, max(n, 1) + 1):
            k = "%s%02d.lzma" % (book.get("key"), i)
            if k in shipped:
                got.append(k)
    return got


def read_ledger(path):
    """السجل الحالي: key -> {reason, reason_source, note}. السطور الناقصة الأعمدة بتتقرا كـ no-reason."""
    out = {}
    if not os.path.isfile(path):
        return out
    for line in open(path, encoding="utf-8"):
        if not line.strip() or line.startswith("#"):
            continue
        c = line.rstrip("\n").split("\t")
        if c[0] == "key":
            continue
        row = dict(zip(COLS, c + [""] * (len(COLS) - len(c))))
        out[row["key"]] = row
    return out


# أسباب مخفية بقرار مكتوب، مش بقاعدة آلية. المفتاح = key الصف، والقيمة = (reason, reason_source).
# 2026-12-21: الكتابين دول نصّهم موجود في الشجرة، بس مش ملك عام — إخفاؤهم قرار حقوق،
# ولو السبب اتساب للقاعدة الآلية هيتقري بعد سنة كأنه عيب تقني.
MANUAL = {
    "oir_hilal": ("copyright", "شوقي عبد الحكيم (ت ١٤٢٣هـ) — مؤسسة هنداوي؛ عمل حديث مش ملك عام"),
    "oir_tabacina": ("copyright", "شوقي عبد الحكيم (ت ١٤٢٣هـ) — مؤسسة هنداوي؛ عمل حديث مش ملك عام"),
}

def build(root, old):
    d = json.load(open(os.path.join(root, A, "oi_books.json"), encoding="utf-8"))
    shipped = shipped_volumes(root)
    rows, dropped, fresh = [], [], []
    for b in d["books"]:
        hidden = b.get("hidden") is True or str(b.get("hidden")) == "true"
        if not hidden:
            continue
        key = str(b.get("key", ""))
        got = [] if b.get("alias") else declared_content(root, b, shipped)
        man = MANUAL.get(key)
        prev = old.get(key)
        if man is not None:
            reason, src, note = man[0], man[1], "قرار حقوق مكتوب — مش قاعدة آلية."
        elif prev is None:
            fresh.append(key)
            reason, src, note = "no-reason", "", "صف مخفي جديد بلا سبب مكتوب — محتاج سبب من المفردات."
        else:
            reason, src, note = prev["reason"], prev["reason_source"], prev["note"]
        rows.append([key, str(b.get("name", ""))[:70], reason, src,
                     "yes" if got else "no", ";".join(got[:4]), note])
    # 2026-12-12: صفوف `shown` (كتاب كان مخفي واتعرّض) مش صفوف مخفية، والسجل هو مصدرها الوحيد —
    # إعادة التوليد بتحافظ عليها زي ما هي بدل ما تمسحها بصمت.
    kept = {r[0] for r in rows}
    for k, prev in old.items():
        if k not in kept and prev.get("reason") == "shown":
            rows.append([prev.get(c, "") for c in COLS])
            kept.add(k)
    for k in old:
        if k not in kept:
            dropped.append(k)
    return rows, fresh, dropped


def render(rows):
    return "\n".join(HEADER + ["\t".join(r).rstrip("\t") for r in rows]) + "\n"


def main(root=".", check=False):
    old = read_ledger(os.path.join(root, OUT))
    rows, fresh, dropped = build(root, old)
    text = render(rows)
    if check:
        cur = open(os.path.join(root, OUT), encoding="utf-8").read() if os.path.isfile(os.path.join(root, OUT)) else ""
        if cur != text:
            print("HIDDEN.tsv مش مطابق للكتالوج: صفوف=%d · جديد=%d %s · بايت=%d"
                  % (len(rows), len(fresh), fresh[:4], len(dropped)))
            return 1
        print("HIDDEN.tsv مطابق: صفوف=%d" % len(rows))
        return 0
    with open(os.path.join(root, OUT), "w", encoding="utf-8") as fh:
        fh.write(text)
    c = {}
    for r in rows:
        c[r[2]] = c.get(r[2], 0) + 1
    print("HIDDEN.tsv · صفوف=%d · %s · جديد بلا سبب=%d · سطور مشالة=%d"
          % (len(rows), " · ".join("%s=%d" % (k, c[k]) for k in sorted(c)), len(fresh), len(dropped)))
    if fresh:
        print("  محتاج سبب: " + " · ".join(fresh[:8]))
    return 0


if __name__ == "__main__":
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    sys.exit(main(args[0] if args else ".", "--check" in sys.argv))
