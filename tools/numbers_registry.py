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
import argparse, glob, hashlib, json, os, re, subprocess, sys, datetime

class Unmeasured(Exception):
    def __init__(self, reason): self.reason = reason

KOTLINC = "/tmp/kt/kotlinc/bin/kotlinc"

def _walk(root, rel): return os.path.join(root, rel)

# ---------------- عدّادات ----------------
def c_tree_files(root):
    """عدد الملفات **المتتبَّعة** في الشجرة (git ls-files)، مش كل اللي على القرص.

    2026-12-12 (قياس على f271656 · job gates-files): العدّاد كان os.walk، فطلع **2507** في الـCI
    و**2506** على نفس الشجرة عندي — فرق ملف واحد بيخلق ملف على الـrunner مش في الشجرة، والرقم
    اللي بيتنشر اتغيّر بسببه. الرقم اللي بيتقال عن الشجرة لازم يبقى نفس الرقم في أي بيئة:
    ملفات git المتتبَّعة هي تعريف الشجرة. أي ملف خارج git مش جزء منها.
    """
    out = subprocess.run(["git", "ls-files", "-z"], cwd=root, capture_output=True, text=True)
    if out.returncode != 0:
        raise Unmeasured("git ls-files فشل — عدد ملفات الشجرة مش مقاس")
    files = [f for f in out.stdout.split("\0") if f.strip()]
    if not files:
        raise Unmeasured("صفر ملف متتبَّع — مش مقاس")
    return len(files), "git ls-files (ملفات متتبَّعة، ما عدا docs/NUMBERS.md نفسه)"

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

def _lines(path):
    return open(path, encoding="utf-8", errors="replace").read().splitlines()

def _first_line(lines, pat):
    rx = re.compile(pat)
    for i, l in enumerate(lines, 1):
        if rx.search(l): return i
    return None

def _enum_count(lines, header):
    """عدد قيم enum: من سطر `enum class X` لحد أول `}` — كل سطر فيه `NAME(` أو `NAME,`."""
    i = _first_line(lines, header)
    if i is None: raise Unmeasured("مفيش " + header)
    n = 0
    for l in lines[i:]:
        t = l.strip()
        if t.startswith("}"): break
        if re.match(r'^[A-Z][A-Za-z0-9_]*\s*[(,;]', t) or re.match(r'^[A-Z][A-Za-z0-9_]*\s*$', t):
            n += 1
    if n == 0: raise Unmeasured("enum فاضي: " + header)
    return n, i

def c_settings_elements(root):
    """عناصر التفاعل في شاشة الإعدادات — من **مصدر الرسم** نفسه، مش بعدّ clickable.

    كل عامل بيتقاس من تعريفه (enum/قايمة ثابتة) وبيتأكد إن **الحلقة اللي بتلف عليه موجودة**؛
    لو حلقة اتشالت أو اتغيّر مصدرها، العدّاد يرجّع UNMEASURED بدل رقم غلط.
    """
    d = _walk(root, "app/src/main/java/com/zadmuslim/app2")
    def src(name):
        p = os.path.join(d, name)
        if not os.path.isfile(p): raise Unmeasured("مفيش " + name)
        return _lines(p)

    # ١) صفوف الإعدادات: كل ZadSetting( = صف بيترسم مرة واحدة في forEachIndexed على ZAD_SETTINGS
    sv = src("SettingsV2.kt")
    row_lines = [i for i, l in enumerate(sv, 1) if re.match(r'\s*ZadSetting\("', l)]
    if not row_lines: raise Unmeasured("مفيش ZadSetting في SettingsV2.kt")
    if _first_line(sv, r'ZAD_SETTINGS\.filter') is None and _first_line(sv, r'ZAD_SETTINGS\.forEach') is None:
        raise Unmeasured("الصفوف مش بتترسم بحلقة على ZAD_SETTINGS")
    # ٢) «كبير وواضح»: مفتاح واحد
    big = _first_line(sv, r'zadClickable\s*\{\s*BigClearPrefs\.set')
    if big is None: raise Unmeasured("مفتاح «كبير وواضح» مش موجود")
    # ٣) صفّي التنفيذ (إصلاح + التعزيز) — بيترسموا في التركيب
    def _call_line(lines, fn):
        # نداء التركيب: السطر فيه الاسم متبوع بقوس، ومش سطر تعريف `fun`.
        for i, l in enumerate(lines, 1):
            if fn + "(" in l and ("fun " + fn) not in l: return i
        return None
    act = [x for x in (_call_line(sv, "ZadRepairRow"), _call_line(sv, "ZadBoostRow")) if x]
    if len(act) != 2: raise Unmeasured("صفوف التنفيذ مش ٢: " + str(act))
    # ٤) مبدّل الاتجاه: الخيارات من قايمة الرسم نفسها (list = listOf(...)) × حلقة عليها
    zi = src("ZadIdentity.kt")
    dirs = [i for i, l in enumerate(zi, 1) if re.match(r'\s*val [A-Z]: Direction = Direction\(', l)]
    if not dirs: raise Unmeasured("مفيش قيم Direction")
    if _first_line(zi, r'val ALL: List<Direction> = listOf') is None: raise Unmeasured("ALL مش معرّفة")
    sw = _first_line(sv, r'fun ZadDirectionSwitch\(')
    if sw is None: raise Unmeasured("ZadDirectionSwitch مش موجود")
    body = sv[sw - 1: sw + 30]
    offer = [i for i, l in enumerate(body, sw) if re.search(r'ZadIdentity\.[A-Z] to "', l)]
    if not offer: raise Unmeasured("قايمة خيارات الاتجاه مش موجودة")
    if not any('list.forEachIndexed' in l for l in body): raise Unmeasured("خيارات الاتجاه مش بتترسم بحلقة")
    if len(offer) != len(dirs):
        raise Unmeasured("عدد الاتجاهات المعروضة (%d) ≠ المعرّفة (%d)" % (len(offer), len(dirs)))

    # ٥) قسم القراءة: أنواع النص × حلقة، مقاسات × حلقة، أوضاع × حلقة
    rp = src("ReadingPrefs.kt")
    kinds, kinds_at = _enum_count(rp, r'enum class TextKind')
    sc = _first_line(rp, r'val SCALE = intArrayOf\(')
    if sc is None: raise Unmeasured("SCALE مش موجودة")
    sizes = len(re.findall(r'-?\d+', re.sub(r'.*intArrayOf\(', '', rp[sc - 1]).split(')')[0]))
    if sizes == 0: raise Unmeasured("SCALE فاضية")
    dm = src("DisplayModes.kt")
    modes, modes_at = _enum_count(dm, r'enum class Mode')
    rs = src("ReadingSection.kt")
    k_loop = _first_line(rs, r'ReadingPrefs\.TextKind\.values\(\)\.forEachIndexed')
    s_loop = _first_line(rs, r'ReadingPrefs\.steps\(\)\.forEachIndexed')
    m_loop = _first_line(rs, r'modes\.forEachIndexed')
    if None in (k_loop, s_loop, m_loop): raise Unmeasured("حلقات قسم القراءة ناقصة: " + str((k_loop, s_loop, m_loop)))
    if _first_line(sv, r'modes = DisplayModes\.ALL') is None: raise Unmeasured("قسم القراءة مش بياخد DisplayModes.ALL")
    reading = kinds + sizes + modes

    # ٦) إشعارات الصلاة: صلوات × (صامت + مدد + أصوات) + زرار اختبار واحد
    pt = src("PrayerTracker.kt")
    prayers, prayers_at = _enum_count(pt, r'enum class Prayer')
    ap = src("AdhanPrefs.kt")
    ld = _first_line(ap, r'val LEADS = intArrayOf\(')
    if ld is None: raise Unmeasured("LEADS مش موجودة")
    leads = len(re.findall(r'-?\d+', ap[ld - 1].split('intArrayOf(')[1].split(')')[0]))
    mz = src("MuezzinScreen.kt")
    az = _first_line(mz, r'private val AZAN_KEYS = listOf\(')
    if az is None: raise Unmeasured("AZAN_KEYS مش موجودة")
    voices = 0
    for l in mz[az - 1:]:
        voices += len(re.findall(r'"[^"]+"', l))
        if l.rstrip().endswith(')'): break
    if voices == 0: raise Unmeasured("AZAN_KEYS فاضية")
    au = src("AdhanSettingsUi.kt")
    p_loop = _first_line(au, r'PrayerTracker\.Prayer\.values\(\)\.forEachIndexed')
    l_loop = _first_line(au, r'AdhanPrefs\.LEADS\.forEach')
    v_loop = _first_line(au, r'AdhanPrefs\.VOICES\.forEach')
    # آخر سطر فيه النص هو الزرار الفعلي؛ الأول ممكن يكون تعليق وصفي.
    _hits = [i for i, l in enumerate(au, 1) if "اختبر الإشعار دلوقتي" in l and not l.strip().startswith("*")]
    test_btn = _hits[-1] if _hits else None
    if None in (p_loop, l_loop, v_loop, test_btn):
        raise Unmeasured("حلقات الإشعارات ناقصة: " + str((p_loop, l_loop, v_loop, test_btn)))
    adhan = prayers + prayers * leads + prayers * voices + 1

    total = len(row_lines) + 1 + len(act) + len(offer) + reading + adhan
    how = ("SettingsV2.kt:%d-%d (%d ZadSetting) · :%d كبير وواضح · :%s تنفيذ · "
           "ZadIdentity.kt:%d-%d (%d اتجاه) · ReadingSection.kt:%d/%d/%d × (ReadingPrefs.kt:%d %d أنواع · "
           "SCALE %d مقاسات · DisplayModes.kt:%d %d أوضاع) · AdhanSettingsUi.kt:%d/%d/%d/%d × "
           "(PrayerTracker.kt:%d %d صلوات · %d مدد · %d أصوات · ١ اختبار)"
           % (row_lines[0], row_lines[-1], len(row_lines), big, "/".join(map(str, act)),
              offer[0], offer[-1], len(offer), k_loop, s_loop, m_loop, kinds_at, kinds,
              sizes, modes_at, modes, p_loop, l_loop, v_loop, test_btn, prayers_at, prayers,
              leads, voices))
    return total, how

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
    ("عناصر تفاعل شاشة الإعدادات", "settings_elements",    c_settings_elements),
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

def tree_hash(root):
    """بصمة محتوى الشجرة: sha256 على (مسار + blob sha) لكل ملف متتبَّع، مرتّب.

    2026-12-12 (قرار main): السطر كان بيحمل **sha الكوميت** اللي الملف اتولّد عليه، والملف جزء من
    الكوميت ⇒ مستحيل يساوي sha الكوميت بتاعه ⇒ **صفر معلومة** (لا مرجع ولا قياس). بصمة المحتوى
    بتتغيّر لما الشجرة تتغيّر، ومش بتتغيّر لما الكوميت يتعمل ⇒ سطر بيتقاس حرف بحرف.
    مستثنى: NUMBERS.md (البصمة جوّاه) و TREE_MANIFEST.txt (فيه بصمة NUMBERS.md) — بيلفّوا على نفسهم.
    """
    # 2026-12-12 (قياس على bb3725f): كنت باخد **blob sha من الـindex**. و`git ls-files -s` بيرجّع
    # بصمة الـindex، والـindex بيحمل النسخة **القديمة** لأي ملف متعدّل ولسه ما اتعملهوش add.
    # فالبصمة اللي بتتحسب قبل `git add` بتوصف شجرة تانية غير اللي بتتكوميت ⇒ الـCI بيحسب غيرها.
    # الحل: البصمة من **محتوى الملفات على القرص** (sha256 للبايتات)، وقائمة الملفات من git ls-files.
    out = subprocess.run(["git", "ls-files", "-z"], cwd=root, capture_output=True, text=True)
    if out.returncode != 0:
        raise Unmeasured("git ls-files فشل — بصمة الشجرة مش مقاسة")
    entries = []
    for path in out.stdout.split("\0"):
        if not path.strip():
            continue
        if path in ("docs/NUMBERS.md", "tools/TREE_MANIFEST.txt"):
            continue
        full = os.path.join(root, path)
        h = hashlib.sha256()
        if os.path.islink(full):
            # git بيخزّن اللينك كنص هدفه. و`src/app -> ../app` لينك لمجلد، فـisfile() بيرجّع False
            # عليه (بيتبع الهدف ويلاقيه مجلد) — فكان بيرمي «ملف مش موجود» على شجرة سليمة.
            h.update(os.readlink(full).encode("utf-8"))
        elif os.path.isfile(full):
            with open(full, "rb") as fh:
                for b in iter(lambda: fh.read(1 << 20), b""):
                    h.update(b)
        else:
            raise Unmeasured("مسار متتبَّع مش موجود على القرص: %s" % path)
        entries.append((path, h.hexdigest()))
    if not entries:
        raise Unmeasured("صفر ملف متتبَّع — بصمة الشجرة مش مقاسة")
    entries.sort()
    h = hashlib.sha256()
    for path, blob in entries:
        h.update(path.encode("utf-8")); h.update(b"\0")
        h.update(blob.encode("utf-8")); h.update(b"\n")
    return h.hexdigest(), len(entries)

def render(root, sha, rows):
    date = datetime.date.today().isoformat()
    th, nfiles = tree_hash(root)
    out = ["# NUMBERS — مولَّد بـ`tools/numbers.py`. ممنوع التعديل بالإيد.", "",
           "الشجرة: tree-sha256 `%s` · ملفات متتبَّعة: %d · التاريخ: %s · المولّد: `tools/numbers.py`"
           % (th, nfiles, date), "",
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
    if old != new:
        ol, nl = old.splitlines(), new.splitlines()
        for i in range(max(len(ol), len(nl))):
            o = ol[i] if i < len(ol) else "<missing>"
            n = nl[i] if i < len(nl) else "<missing>"
            if o != n:
                print("CHECK FAILED: line %d\n  file: %s\n  calc: %s" % (i + 1, o[:150], n[:150])); break
        return 1
    print("CHECK OK: NUMBERS.md مطابق للحساب — بصمة الشجرة %s" % tree_hash(root)[0][:16])
    return 0

if __name__ == "__main__":
    sys.exit(main())
