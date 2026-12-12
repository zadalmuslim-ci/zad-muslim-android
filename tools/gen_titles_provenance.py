#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""مولّد أثر العناوين: `tools/TITLES_PROVENANCE.tsv` من **مصدر الحقيقة** لا من ناتج الشجرة.

لماذا: بوابة `G107` بتقرا الأثر وتشهد بيه إن كل عنوان قسم اتولد من علامة عنوان في ملف المصدر.
الأثر كان بلا مولّد، فبقى يقيس على الماضي. المولّد ده بيبني الصفوف من **ملف المصدر المذكور في
الكتالوج** (OpenITI في المرآة) — مش من ملفات `.lzma` المشحونة — فالبوابة مش دايرية.

الصف: `<مسار الجزء>\t<فهرس القسم>\t<رقم سطر العنوان في المصدر>\t<sha1 لسطر العنوان>\t<العنوان>\t<موروث>`
  · موروث = 1 لما العنوان مش موجود كعلامة في المصدر (يُعدّ ولا يُفشّل)، و0 لما الأثر بيشهد به.

  python3 tools/gen_titles_provenance.py --out /tmp/TITLES_PROVENANCE.new.tsv [--limit N] [--report]
"""
import hashlib, json, lzma, os, re, sys

ROOT = os.environ.get("ZAD_ROOT") or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app/src/main/assets")
CACHE = "/downloads/oi_cache"
TREE = "/tmp/oi_tree.txt"
OLD = os.path.join(ROOT, "tools/TITLES_PROVENANCE.tsv")
PREFIX = "--prefix" in sys.argv
SID = re.compile(r"(\d{4}[A-Za-z]+\.[A-Za-z]+\.\w+-ara\d(?:\.completed)?(?:\.mARkdown)?)")
TOK = re.compile(r"\b(AUTO|CHECK|MISS)\b")
MS = re.compile(r"\bms\d+\b")
LEAD = re.compile(r"^\d+\s*[-–]?\s+")
UNI = str.maketrans({"أ": "ا", "إ": "ا", "آ": "ا", "ٱ": "ا", "ى": "ي", "ة": "ه"})


def norm(s):
    s = TOK.sub("", s or "")
    s = MS.sub(" ", s)
    s = re.sub(r"^#+\s*\|*\s*", "", s)
    s = LEAD.sub("", s.strip())
    s = re.sub(r"[\u064B-\u0652\u0670\u0640]", "", s)
    s = re.sub(r"[^\u0621-\u064A ]", " ", s)          # حروف عربية ومسافات فقط: الأرقام والأقواس والتشكيل ما تدخلش المقارنة
    return re.sub(r"\s+", " ", s).strip().translate(UNI)


def source_headings(path):
    """علامات العنوان في ملف المصدر: (رقم السطر, نص السطر, sha1) — من الملف نفسه لا من الشجرة."""
    fn = os.path.basename(path)
    local = os.path.join(CACHE, path.replace("/", "__"))
    txt = None
    if os.path.isfile(local):
        txt = open(local, encoding="utf-8", errors="ignore").read()
    else:
        import subprocess
        r = subprocess.run(["git", "-C", "/downloads/oi", "cat-file", "-p",
                            "refs/remotes/origin/HEAD:" + path], capture_output=True)
        if r.returncode == 0:
            txt = r.stdout.decode("utf-8", "ignore")
    if not txt:
        return {}
    out = {}
    for i, ln in enumerate(txt.split("\n"), 1):
        s = ln.strip()
        if not s.startswith("#") or s.startswith("#META#") or s.startswith("######"):
            continue
        if "|" not in s and not s.startswith("###"):
            continue
        out.setdefault(norm(s), (i, hashlib.sha1(ln.strip().encode("utf-8")).hexdigest()))
    return out


def volume_files():
    d = os.path.join(ASSETS, "vol/data/oi_lz")
    return sorted(f for f in os.listdir(d) if f.endswith(".lzma") and "_idx" not in f)


def sections(path):
    raw = lzma.open(path, "rb").read().decode("utf-8", "ignore")
    m = re.search(r'DB\.oi\["([^"]+)"\]=', raw)
    if not m:
        return []
    try:
        arr = json.loads(raw[m.end():].rstrip().rstrip(";"))
    except Exception:
        return []
    return [(it[0] or "", it[1] or "") for it in arr if isinstance(it, list) and len(it) >= 2]


def main():
    limit = int(sys.argv[sys.argv.index("--limit") + 1]) if "--limit" in sys.argv else 10 ** 9
    out = sys.argv[sys.argv.index("--out") + 1] if "--out" in sys.argv else "/tmp/TITLES_PROVENANCE.new.tsv"
    cat = {b["key"]: b for b in json.load(open(os.path.join(ASSETS, "oi_books.json"), encoding="utf-8"))["books"]}
    files = volume_files()[:limit]
    rows = traced = inherited = 0
    per_book = {}
    with open(out, "w", encoding="utf-8") as fh:
        for f in files:
            key = re.sub(r"\d{2}\.lzma$", "", f)
            lic = (cat.get(key) or {}).get("lic") or ""
            m = SID.search(lic)
            sid = m.group(1) if m else ""
            spath = ("data/%s/%s/%s" % (sid.split(".")[0], ".".join(sid.split(".")[:2]), sid)) if sid else ""
            heads = source_headings(spath) if spath else {}
            src = m.group(1) if m else ""
            rel = "vol/data/oi_lz/" + f
            secs = sections(os.path.join(ASSETS, rel))
            for i, (t, _b) in enumerate(secs):
                k = norm(t)
                hit = heads.get(k)
                if hit is None and k and PREFIX:
                    # مطابقة بادئة فريدة — **مقفولة افتراضيًا بقرار مقيس (١٢ ديسمبر ٢٠٢٦)**:
                    # عيّنة ٦٣ عنوانًا مطابقًا بالبادئة وحدها ⇒ ٩ متنها تحت نفس العنوان · **١٩ متنها في
                    # المصدر تحت عنوان تانٍ (عنوان غلط)** · ٣٥ متنها مش في المصدر خالص. يعني من الـ٢٨ اللي
                    # ينفع الحكم عليهم، **١٩ (٦٧٫٩٪) عنوان في القسم الغلط**. القاعدة: عنوان غلط أسوأ من
                    # عنوان بلا مصدر، فالبادئة ما بتشهدش. `--prefix` للتجارب فقط.
                    cand = [(v, h) for kk, v in heads.items() for h in [kk] if h.startswith(k) and len(k) > 12]
                    hit = cand[0][0] if len(cand) == 1 else None
                if hit:
                    ln, h = hit
                    flag = 0
                    traced += 1
                else:
                    ln, h = 0, hashlib.sha1((t or "").encode("utf-8")).hexdigest()
                    flag = 1
                    inherited += 1
                fh.write("%s\t%d\t%d\t%s\t%s\t%d\n" % (rel, i, ln, h, (t or "").replace("\t", " "), flag))
                rows += 1
            per_book[f] = (len(secs), src)
    print(f"كتب: {len(files)} · صفوف: {rows} · موروث بالأثر: {traced} ({100.0*traced/max(rows,1):.1f}%) · غير موروث: {inherited}")
    print(f"الملف الجديد: {out}")
    if "--report" in sys.argv and os.path.isfile(OLD):
        old = sum(1 for _ in open(OLD, encoding="utf-8"))
        oldfiles = set()
        for ln in open(OLD, encoding="utf-8"):
            q = ln.split("\t")
            if q:
                oldfiles.add(os.path.basename(q[0]))
        print(f"الملف القديم: {old} صفًا · {len(oldfiles)} ملفًا · الجديد: {rows} صفًا · {len(files)} ملفًا")
        print(f"ملفات في القديم مش في الجديد: {len(oldfiles - set(files))} · والعكس: {len(set(files) - oldfiles)}")


if __name__ == "__main__":
    main()
