#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابات التحقق من ادعاءات جرد التعارضات — بلوك G640-G649.

كل بوابة ليها كاناري: بتزرع الغلطة الأصلية وبتشترط إن البوابة تحمرّ.
usage:
  python3 verify_claims.py --all            # كل البوابات + كل الكاناري على الشجرة الحقيقية
  python3 verify_claims.py --gate G640      # بوابة واحدة
  python3 verify_claims.py --claims         # فحص ملف الحجز gate_id_claims.tsv
"""
import argparse, glob, hashlib, os, re, subprocess, sys, tempfile

REPO = os.environ.get("REPO", "/tmp/zadmain")
BLOCK = list(range(640, 650))
CLAIMS = os.environ.get("CLAIMS", "/downloads/gates/gate_id_claims.tsv")

results = []


def git(*args):
    return subprocess.run(["git", "-C", REPO] + list(args),
                          capture_output=True, text=True)


# ---------------------------------------------------------------- G640
def check_absence(basename, claimed_path=None):
    """ملف يُعلَن غائبًا فقط لو اسمه المجرّد مش في أي كوميت ولا في أي فرع."""
    log = git("log", "--all", "--name-only", "--format=").stdout
    hits = sorted({p for p in log.splitlines() if p and os.path.basename(p) == basename})
    tree = git("ls-files").stdout
    hits = sorted(set(hits) | {p for p in tree.splitlines() if os.path.basename(p) == basename})
    if hits:
        if claimed_path and claimed_path not in hits:
            return "WRONG-PATH", "claimed=%s actual=%s" % (claimed_path, hits[:3])
        return "PRESENT", ",".join(hits[:3])
    return "ABSENT", "no commit, no branch"


# ---------------------------------------------------------------- G641
def check_mechanism(pattern, wfdir=None):
    """جملة «البناء بيعمل X» لازم ليها سطر في workflow بينفّذها."""
    d = wfdir or os.path.join(REPO, ".github", "workflows")
    for f in sorted(glob.glob(os.path.join(d, "*.yml"))):
        for i, line in enumerate(open(f, encoding="utf-8", errors="replace"), 1):
            if pattern in line:
                return "EXECUTED-IN-CI", "%s:%d" % (os.path.basename(f), i)
    return "CLAIM UNSUPPORTED", "no workflow line runs %r" % pattern


# ---------------------------------------------------------------- G642
def _pin_from(src_text):
    sha = re.search(r'EXPECTED_SHA\s*=\s*"([0-9a-f]{64})"', src_text)
    by = re.search(r"BYTES\s*=\s*([0-9_]+)L", src_text)
    return (sha.group(1) if sha else None), (int(by.group(1).replace("_", "")) if by else None)


def check_live_value():
    """الرقم الحيّ هو اللي البوابة اللي بتحكم بتقراه — والقيم التانية قديمة وموسومة."""
    pin_src = git("show", "origin/ci/integration-20261213:app/src/main/java/com/zadmuslim/app2/CorpusImport.kt").stdout
    main_src = git("show", "origin/main:app/src/main/java/com/zadmuslim/app2/CorpusImport.kt").stdout
    table = git("show", "origin/ci/integration-20261213:tools/PACK_SHA256.txt").stdout
    live = _pin_from(pin_src)
    stale_main = _pin_from(main_src)
    m = re.search(r"^zad_corpus\.pack\t(\d+)\t([0-9a-f]{64})", table, re.M)
    table_val = (m.group(2), int(m.group(1))) if m else (None, None)
    ok = live[1] and stale_main[1] and table_val[1]
    detail = "live=%s stale_main=%s pack_table=%s" % (live[1], stale_main[1], table_val[1])
    if not ok:
        return "MISSING", "pin أو جدول الحزم مش مقروء"
    return "LIVE-IDENTIFIED", detail


# ---------------------------------------------------------------- G643
def check_provenance(path, need=("tool", "sha", "denominator")):
    """أي رقم في تقرير لازم معاه أداة + sha الشجرة + المقام."""
    if not os.path.isfile(path):
        return "MISSING", "الملف مش موجود: " + path
    lines = [l.rstrip("\n") for l in open(path, encoding="utf-8") if l.strip()]
    if len(lines) < 2:
        return "MISSING", "مفيش صفوف"
    head = lines[0].split("\t")
    idx = {n: head.index(n) for n in need if n in head}
    missing_cols = [n for n in need if n not in idx]
    if missing_cols:
        return "FAIL", "أعمدة ناقصة: %s" % missing_cols
    bad = []
    for i, l in enumerate(lines[1:], 2):
        cells = l.split("\t")
        for n in need:
            v = cells[idx[n]].strip() if idx[n] < len(cells) else ""
            if not v or v in ("-", "?"):
                bad.append((i, n))
    if bad:
        return "FAIL", "صفوف بلا مصدر: %s" % bad[:5]
    return "PASS", "%d صف كلهم بمصدر" % (len(lines) - 1)


# ---------------------------------------------------------------- G644
def count_inputs(paths):
    """صفر مدخلات = MISSING، مش نجاح."""
    files = []
    for p in paths:
        files += [f for f in glob.glob(p, recursive=True) if os.path.isfile(f)]
    if not files:
        return "MISSING", 0
    return "MEASURED", len(files)


# ---------------------------------------------------------------- G645
def check_claims(path):
    """كل رقم جوّه البلوك، صفر تكرار."""
    if not os.path.isfile(path):
        return "MISSING", "مفيش ملف حجز"
    ids = []
    for l in open(path, encoding="utf-8"):
        if l.startswith("#") or not l.strip():
            continue
        cells = l.rstrip("\n").split("\t")
        ids.append(cells[0].strip())
    if not ids:
        return "MISSING", "صفر بوابة مسجّلة"
    dup = sorted({i for i in ids if ids.count(i) > 1})
    outside = [i for i in ids if not (i.startswith("G") and i[1:].isdigit() and int(i[1:]) in BLOCK)]
    if dup or outside:
        return "FAIL", "dup=%s outside=%s" % (dup, outside)
    return "PASS", "%d بوابة · صفر تكرار · كلها في G640-G649" % len(ids)


# ---------------------------------------------------------------- canaries
def canary_G640():
    """يزرع الغلطة الأصلية: فحص بالمسار بالحرف بس ⇒ بيقول ABSENT وهو غلط."""
    naive = "ABSENT" if not os.path.exists(os.path.join(REPO, "tools/MEASUREMENTS.tsv")) else "PRESENT"
    verdict, detail = check_absence("MEASUREMENTS.tsv", "tools/MEASUREMENTS.tsv")
    red = verdict == "WRONG-PATH"
    return ("G640", "path-only check ⇒ %s (الغلطة عدّت)" % naive, "gate ⇒ %s (%s)" % (verdict, detail), red)


def canary_G641():
    """يشيل خطوة تنزيل الحزمة من نسخة من الـworkflows ⇒ لازم CLAIM UNSUPPORTED."""
    tmp = tempfile.mkdtemp()
    src = os.path.join(REPO, ".github", "workflows")
    for f in glob.glob(os.path.join(src, "*.yml")):
        txt = open(f, encoding="utf-8", errors="replace").read()
        txt = "\n".join(l for l in txt.splitlines() if "gh release download" not in l and "gate_corpus_pin" not in l)
        open(os.path.join(tmp, os.path.basename(f)), "w", encoding="utf-8").write(txt)
    planted, _ = check_mechanism("gate_corpus_pin", tmp)
    real, where = check_mechanism("gate_corpus_pin")
    red = planted == "CLAIM UNSUPPORTED" and real == "EXECUTED-IN-CI"
    return ("G641", "workflows بلا خطوة التنزيل ⇒ %s" % planted, "الشجرة الحقيقية ⇒ %s (%s)" % (real, where), red)


def canary_G642():
    """بصمة غلط ⇒ البوابة الحقيقية بتحمرّ؛ بصمة صح ⇒ بتعدّي (البوابة مش عمياء)."""
    gate = os.path.join(REPO, "tools", "gate_corpus_pin.py")
    if not os.path.isfile(gate):
        return ("G642", "gate_corpus_pin.py مش موجود", "-", False)
    tmp = tempfile.mkdtemp()
    pack = os.path.join(tmp, "zad_corpus.pack")
    open(pack, "wb").write(b"pack-bytes-1")
    good = hashlib.sha256(b"pack-bytes-1").hexdigest()
    kt = os.path.join(tmp, "CorpusImport.kt")
    open(kt, "w").write('const val EXPECTED_SHA = "%s"\nconst val BYTES = 12L\n' % good)
    ok = subprocess.run([sys.executable, gate, pack, kt], capture_output=True).returncode
    open(kt, "w").write('const val EXPECTED_SHA = "%s"\nconst val BYTES = 99L\n' % ("0" * 64))
    bad = subprocess.run([sys.executable, gate, pack, kt], capture_output=True).returncode
    live, detail = check_live_value()
    red = ok == 0 and bad != 0
    return ("G642", "بصمة غلط ⇒ exit=%d" % bad, "بصمة صح ⇒ exit=%d · %s (%s)" % (ok, live, detail), red)


def canary_G643():
    """صف بلا مقام ⇒ FAIL مع رقم الصف."""
    tmp = tempfile.mkdtemp()
    p = os.path.join(tmp, "t.tsv")
    open(p, "w", encoding="utf-8").write(
        "metric\tvalue\ttool\tsha\tdenominator\n"
        "branches_ahead\t85\tgit rev-list\t4f699de\t102\n"
        "wasted_minutes\t390\t-\t\t1\n")
    v, d = check_provenance(p)
    ok = check_provenance(os.path.join("/downloads", "PROVENANCE.tsv"))
    red = v == "FAIL" and ok[0] == "PASS"
    return ("G643", "صف ناقص المصدر ⇒ %s (%s)" % (v, d), "جدول المصادر ⇒ %s (%s)" % ok, red)


def canary_G644():
    """مجلد فاضي ⇒ MISSING؛ مجلد فيه ملف ⇒ 1."""
    tmp = tempfile.mkdtemp()
    empty, _ = count_inputs([os.path.join(tmp, "*")])
    open(os.path.join(tmp, "x.lzma"), "wb").write(b"x")
    full, n = count_inputs([os.path.join(tmp, "*")])
    red = empty == "MISSING" and full == "MEASURED" and n == 1
    return ("G644", "مجلد فاضي ⇒ %s" % empty, "مجلد فيه ملف ⇒ %s (%d)" % (full, n), red)


def canary_G645():
    """رقم مكرر أو بره البلوك ⇒ FAIL."""
    tmp = tempfile.mkdtemp()
    p = os.path.join(tmp, "claims.tsv")
    open(p, "w", encoding="utf-8").write("G640\ta\nG640\tb\nG700\tc\n")
    v, d = check_claims(p)
    ok = check_claims(CLAIMS)
    red = v == "FAIL" and ok[0] == "PASS"
    return ("G645", "حجز مكرر/بره البلوك ⇒ %s (%s)" % (v, d), "ملف الحجز الحقيقي ⇒ %s (%s)" % ok, red)


GATES = [
    ("G640", "الغياب يتقاس بالاسم على كل الفروع", canary_G640),
    ("G641", "أي آلية بناء ليها سطر workflow", canary_G641),
    ("G642", "الرقم الحيّ هو اللي البوابة بتقراه", canary_G642),
    ("G643", "كل رقم بأداة وشجرة ومقام", canary_G643),
    ("G644", "صفر مدخلات = MISSING", canary_G644),
    ("G645", "حجز أرقام البوابات", canary_G645),
]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--all", action="store_true")
    ap.add_argument("--gate")
    ap.add_argument("--claims", action="store_true")
    ap.add_argument("--absence")
    a = ap.parse_args()
    if a.absence:
        print(check_absence(os.path.basename(a.absence), a.absence))
        return 0
    if a.claims:
        v, d = check_claims(CLAIMS)
        print("%s\t%s" % (v, d))
        return 0 if v == "PASS" else 1
    todo = GATES if (a.all or not a.gate) else [g for g in GATES if g[0] == a.gate]
    fails = 0
    for gid, subject, fn in todo:
        gid2, planted, live, red = fn()
        status = "RED-ON-PLANTED" if red else "BLIND"
        if not red:
            fails += 1
        print("%s\t%s\t%s\t%s\t%s" % (gid2, subject, planted, live, status))
    return 1 if fails else 0


if __name__ == "__main__":
    sys.exit(main())
