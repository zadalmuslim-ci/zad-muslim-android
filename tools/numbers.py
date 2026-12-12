#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""سجل الأرقام — كل رقم بيتحسب من المصدر وقت الطلب. مفيش رقم مكتوب هنا.
الاستخدام:
  python3 tools/numbers.py --root . --sha <sha>            # يطبع/يكتب docs/NUMBERS.md
  python3 tools/numbers.py --root . --sha <sha> --write    # يكتب الملف
  python3 tools/numbers.py --root . --sha <sha> --check    # يفشل لو الملف مش مطابق للحساب الحالي
  python3 tools/numbers.py --root . --sha <sha> --canary   # يزرع رقماً غلطاً ويتأكد إن --check بيمسكه
قاعدة: أي عدّاد بيرجّع صفر أو بيفشل ⇒ UNMEASURED مع السبب. صفر عدّاد ≠ نجاح.
"""
import argparse, glob, json, os, re, subprocess, sys, datetime

class Unmeasured(Exception):
    def __init__(self, reason): self.reason = reason

KOTLINC = "/tmp/kt/kotlinc/bin/kotlinc"

def _walk(root, rel): return os.path.join(root, rel)

# ---------------- عدّادات ----------------
def c_tree_files(root):
    n = 0
    skip = os.path.join(root, "docs/NUMBERS.md")
    for d, dirs, files in os.walk(root):
        # __pycache__ مستبعد: النداء اللي بيعدّ بيكتب .pyc، فكان بيعدّ ناتج نفسه وبيغيّر الرقم كل مرة.
        dirs[:] = [x for x in dirs if x not in (".git", "build", ".gradle", "__pycache__")]
        for f in files:
            if os.path.join(d, f) == skip: continue   # الملف اللي بيتولّد ما بيتعدّش نفسه
            n += 1
    if n == 0: raise Unmeasured("no files under root")
    return n, "os.walk(root) بلا .git/build/.gradle/__pycache__، وبلا docs/NUMBERS.md نفسه"

def c_oi_lz_files(root):
    d = _walk(root, "app/src/main/assets/vol/data/oi_lz")
    files = glob.glob(d + "/*.lzma")
    if not files: raise Unmeasured("no *.lzma under " + d)
    return len(files), "glob(app/src/main/assets/vol/data/oi_lz/*.lzma)"

def c_library_books(root):
    p = _walk(root, "app/src/main/assets/oi_books.json")
    if not os.path.isfile(p): raise Unmeasured("oi_books.json missing")
    d = json.load(open(p, encoding="utf-8"))
    b = d.get("books") if isinstance(d, dict) else None
    if not b: raise Unmeasured("oi_books.json has no books[]")
    return len(b), "json.load(oi_books.json)['books']"

def c_tests(root):
    n = f = 0
    seen = set()
    for p in glob.glob(_walk(root, "**/src/test/**/*.kt"), recursive=True):
        rp = os.path.realpath(p)
        if rp in seen: continue
        seen.add(rp)
        s = open(p, encoding="utf-8", errors="replace").read()
        k = len(re.findall(r"@Test\b", s))
        if k: n += k; f += 1
    if n == 0: raise Unmeasured("no @Test found under */src/test")
    return n, "grep -c '@Test' على %d ملف" % f

def c_tests_ignored(root):
    n = 0
    seen = set()
    for p in glob.glob(_walk(root, "**/src/test/**/*.kt"), recursive=True):
        rp = os.path.realpath(p)
        if rp in seen: continue
        seen.add(rp)
        n += len(re.findall(r"@Ignore\b", open(p, encoding="utf-8", errors="replace").read()))
    return n, "grep -c '@Ignore' (صفر مقبول هنا: مفيش معلَّق)"

def c_gates_registered(root):
    gp = _walk(root, "tools/gates.py")
    if not os.path.isfile(gp): raise Unmeasured("tools/gates.py missing")
    code = ("import importlib.util,sys;"
            "s=importlib.util.spec_from_file_location('g',r'%s');m=importlib.util.module_from_spec(s);"
            "s.loader.exec_module(m);print(len(m.GATES))" % gp)
    r = subprocess.run([sys.executable, "-c", code], capture_output=True, text=True, timeout=120)
    if r.returncode != 0: raise Unmeasured("import gates.py failed: " + (r.stderr or "")[:120])
    n = int(r.stdout.strip())
    if n == 0: raise Unmeasured("GATES is empty")
    return n, "import gates.py → len(GATES)"

_PROBE_CACHE = {}
def kotlin_probe(root):
    """بيترجم Integrity.kt + Themes22.kt (Kotlin نقي بلا imports) ويقرا القيم وقت التشغيل."""
    key = os.path.abspath(root)
    if key in _PROBE_CACHE: return _PROBE_CACHE[key]
    if not os.path.isfile(KOTLINC): raise Unmeasured("kotlinc not available")
    d = _walk(root, "app/src/main/java/com/zadmuslim/app2")
    srcs = [os.path.join(d, f) for f in ("Integrity.kt",)]
    for s in srcs:
        if not os.path.isfile(s): raise Unmeasured("missing source " + os.path.basename(s))
    probe = "/tmp/nums_probe.kt"
    open(probe, "w", encoding="utf-8").write(
        "package com.zadmuslim.app2\n"
        "fun main() {\n"
        "  println(\"integrity_files=\" + Integrity.FILES.size)\n"
        "  println(\"integrity_vol_files=\" + Integrity.VOL_FILES.size)\n"
        "}\n")
    jar = "/tmp/nums_probe.jar"
    r = subprocess.run([KOTLINC] + srcs + [probe, "-include-runtime", "-d", jar],
                       capture_output=True, text=True, timeout=600)
    if r.returncode != 0: raise Unmeasured("kotlinc failed: " + (r.stderr or "")[-160:])
    r2 = subprocess.run(["java", "-jar", jar], capture_output=True, text=True, timeout=120)
    if r2.returncode != 0: raise Unmeasured("probe run failed: " + (r2.stderr or "")[-160:])
    vals = {}
    for line in r2.stdout.splitlines():
        k, _, v = line.partition("=")
        if v.strip().isdigit(): vals[k] = int(v)
    if not vals: raise Unmeasured("probe printed nothing")
    _PROBE_CACHE[key] = vals
    return vals

def c_integrity_files(root):
    v = kotlin_probe(root).get("integrity_files")
    if v is None: raise Unmeasured("probe did not return integrity_files")
    return v, "kotlinc+java: Integrity.FILES.size (Kotlin نقي، مفيش regex)"

def c_integrity_vol(root):
    v = kotlin_probe(root).get("integrity_vol_files")
    if v is None: raise Unmeasured("probe did not return integrity_vol_files")
    return v, "kotlinc+java: Integrity.VOL_FILES.size"

def c_themes(root):
    raise Unmeasured("Themes22.kt مش Kotlin نقي (بيستخدم CryptoStore من Security.kt المحتاج Android) — محتاج runtime")

def c_unmeasured_screens(root):
    raise Unmeasured("Registry.all() محتاج Compose runtime — مفيش gradle/SDK هنا. الأمر: gradle :app:testDebugUnitTest --tests '*NumbersProbe*'")

def c_unmeasured_apk(root):
    raise Unmeasured("حجم الـAPK محتاج بناء. الأمر: gradle :app:assembleDebug")

def c_unmeasured_parity(root):
    raise Unmeasured("تكافؤ الـAPK محتاج بناء + قياس. الأمر: gradle :app:assembleDebug + tools/apk_breakdown.py")

def c_unmeasured_gate_results(root):
    raise Unmeasured("PASS/FAIL/N/A محتاج تشغيل البوابات كلها. الأمر: python3 tools/gates.py .")

METRICS = [
    ("الشاشات",                    "screens",              c_unmeasured_screens),
    ("كتب المكتبة",                "library_books",        c_library_books),
    ("ملفات oi_lz",                "oi_lz_files",          c_oi_lz_files),
    ("إجمالي ملفات الشجرة",        "tree_files",           c_tree_files),
    ("Integrity.FILES",            "integrity_files",      c_integrity_files),
    ("Integrity.VOL_FILES",        "integrity_vol_files",  c_integrity_vol),
    ("السمات",                     "themes",               c_themes),
    ("البوابات المسجّلة",          "gates_registered",     c_gates_registered),
    ("البوابات PASS/FAIL/N/A",     "gates_results",        c_unmeasured_gate_results),
    ("تستات (@Test)",              "tests_total",          c_tests),
    ("تستات معلَّقة (@Ignore)",     "tests_ignored",        c_tests_ignored),
    ("حجم الـAPK (بايت)",          "apk_bytes",            c_unmeasured_apk),
    ("تكافؤ الـAPK (%)",           "apk_parity",           c_unmeasured_parity),
]

def build(root, sha):
    rows = []
    for label, key, fn in METRICS:
        try:
            val, how = fn(root)
            rows.append((label, key, str(val), how, "MEASURED"))
        except Unmeasured as e:
            rows.append((label, key, "UNMEASURED", e.reason, "UNMEASURED"))
        except Exception as e:
            rows.append((label, key, "UNMEASURED", "%s: %s" % (type(e).__name__, str(e)[:120]), "UNMEASURED"))
    return rows

def render(root, sha, rows):
    date = datetime.date.today().isoformat()
    out = ["# NUMBERS — مولَّد بـ`tools/numbers.py`. ممنوع التعديل بالإيد.", "",
           "الشجرة: `%s` · التاريخ: %s · المولّد: `tools/numbers.py`" % (sha, date), "",
           "| الرقم | قيمته | العدّاد اللي حسبه | الحالة |", "|---|---|---|---|"]
    for label, key, val, how, status in rows:
        out.append("| %s | %s | %s | %s |" % (label, val, how.replace("|", "/"), status))
    out += ["", "قاعدة: `UNMEASURED` يعني العدّاد ما اشتغلش — مش صفر ومش نجاح.", ""]
    return "\n".join(out)

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=".")
    ap.add_argument("--sha", required=True)
    ap.add_argument("--write", action="store_true")
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--canary", action="store_true")
    a = ap.parse_args()
    root = os.path.abspath(a.root)
    path = os.path.join(root, "docs/NUMBERS.md")
    rows = build(root, a.sha)
    text = render(root, a.sha, rows)
    if a.canary:
        os.makedirs(os.path.dirname(path), exist_ok=True)
        open(path, "w", encoding="utf-8").write(text)
        bad = re.sub(r"\| (\d+) \|", lambda m: "| %d |" % (int(m.group(1)) + 7), text, count=1)
        if bad == text: print("CANARY FAILED: could not plant a wrong number"); return 2
        open(path, "w", encoding="utf-8").write(bad)
        rc = check(root, a.sha)
        print("CANARY: planted wrong number -> check rc=%d (المطلوب 1)" % rc)
        open(path, "w", encoding="utf-8").write(text)
        return 0 if rc == 1 else 1
    if a.check:
        return check(root, a.sha)
    if a.write:
        os.makedirs(os.path.dirname(path), exist_ok=True)
        open(path, "w", encoding="utf-8").write(text)
        print("wrote", path)
        return 0
    print(text)
    return 0

def check(root, sha):
    path = os.path.join(root, "docs/NUMBERS.md")
    if not os.path.isfile(path):
        print("CHECK FAILED: docs/NUMBERS.md missing"); return 1
    old = open(path, encoding="utf-8").read()
    new = render(root, sha, build(root, sha))
    # 2026-12-12: سطر المصدر في الملف فيه **sha الكوميت اللي الملف اتولّد عليه**، والـCI بيبني على
    # كوميت تاني بالضرورة (الملف جزء من الكوميت). مقارنته حرفيًا يعني بوابة مستحيل تخضر: أي دفع
    # بيحمرها بمجرد إن الـsha اتغير، من غير ما يقول أي رقم غلط. الـsha مرجع مش قياس — بيتطبع
    # للمراجعة، والقياس كله في الأرقام اللي تحتيه (وهي محسوبة من الشجرة فعلاً).
    def _strip_sha(t):
        out = []
        for line in t.splitlines():
            if line.startswith("الشجرة: `"):
                i = line.index("`")
                j = line.index("`", i + 1)
                line = line[:i + 1] + "<sha>" + line[j:]
            out.append(line)
        return out
    if _strip_sha(old) != _strip_sha(new):
        ol, nl = _strip_sha(old), _strip_sha(new)
        for i in range(max(len(ol), len(nl))):
            o = ol[i] if i < len(ol) else "<missing>"
            n = nl[i] if i < len(nl) else "<missing>"
            if o != n:
                print("CHECK FAILED: line %d\n  file: %s\n  calc: %s" % (i + 1, o[:150], n[:150])); break
        return 1
    rec = ""
    for line in old.splitlines():
        if line.startswith("الشجرة: `"):
            rec = line.split("`")[1] if line.count("`") >= 2 else ""
            break
    print("CHECK OK: NUMBERS.md مطابق للحساب على %s (متولّد على %s — مرجع، مش قياس)" % (sha, rec))
    return 0

if __name__ == "__main__":
    sys.exit(main())
