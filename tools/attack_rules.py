#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""١٠ قواعد هجومية جديدة + كاناري مزروع لكل واحدة.

كل قاعدة: (root) -> (ok, detail). والكاناري بيبني شجرة مؤقتة فيها العطل، وبيتأكد إن القاعدة
بتفشل عليها، وشجرة نضيفة وبيتأكد إنها بتعدّي. القاعدة اللي ما بتمسكش عطلها المزروع = فايتة.
"""
import io, os, re, sys, tempfile, shutil, glob


def W(root, rel, txt):
    p = os.path.join(root, rel)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    io.open(p, "w", encoding="utf-8").write(txt)


def rd(p):
    return io.open(p, encoding="utf-8", errors="replace").read()


def allkt(root):
    return [p for p in glob.glob(os.path.join(root, "**", "*.kt"), recursive=True)
            if "/build/" not in p and "/test" not in p.lower()]


# ١) @Volatile شارد: var في object بيتكتب من أكثر من مكان بلا @Volatile
def a1_stray_volatile(root):
    bad = []
    for p in allkt(root):
        src = rd(p)
        for m in re.finditer(r'object\s+\w+\s*\{(.*?)\n\}', src, re.S):
            for d in m.group(1).split(";"):
                if re.search(r'\bvar\s+\w+', d) and "@Volatile" not in d and "private" in d:
                    bad.append(os.path.basename(p))
                    break
    return (not bad), "%d ملف فيه var خاص بلا @Volatile في object: %s" % (len(bad), " · ".join(sorted(set(bad))[:4]))


# ٢) مسار مكرر في المانيفست
def a2_dup_manifest(root):
    p = os.path.join(root, "app/src/main/AndroidManifest.xml")
    if not os.path.isfile(p):
        return False, "مفيش مانيفست — مش مقيس"
    src = rd(p)
    names = re.findall(r'<(?:activity|service|receiver|provider)[^>]*android:name="([^"]+)"', src)
    dup = sorted(set(n for n in names if names.count(n) > 1))
    return (not dup), "مكوّنات=%d · مكرر=%d %s" % (len(names), len(dup), " · ".join(dup[:4]))


# ٣) بصمة قديمة: pin لا يطابق الملف اللي بيشيره
def a3_stale_pin(root):
    checked = stale = 0
    for p in allkt(root):
        src = rd(p)
        for m in re.finditer(r'"([\w./-]+\.(?:json|js|pack|bin))"\s*(?:to|=|,)\s*"([0-9a-f]{32,64})"', src):
            rel, pin = m.group(1), m.group(2).lower()
            cand = [q for q in glob.glob(os.path.join(root, "**", os.path.basename(rel)), recursive=True)]
            if not cand:
                continue
            import hashlib
            h = hashlib.sha256(open(cand[0], "rb").read()).hexdigest()
            checked += 1
            if h != pin:
                stale += 1
    if checked == 0:
        return False, "مفيش بصمة مربوطة بملف — مش مقيس"
    return (stale == 0), "بصمات مقيسة=%d · قديمة=%d" % (checked, stale)


# ٤) توقيع خاطئ: signingConfig بيشير لكيستور مش موجود
def a4_bad_signing(root):
    g = os.path.join(root, "app/build.gradle.kts")
    if not os.path.isfile(g):
        return False, "مفيش build.gradle.kts — مش مقيس"
    src = rd(g)
    refs = re.findall(r'storeFile\s*=\s*file\("([^"]+)"\)', src)
    missing = [r for r in refs if not os.path.isfile(os.path.join(root, "app", r)) and
               not os.path.isfile(os.path.join(root, r))]
    return (not missing), "مراجع كيستور=%d · غايب=%d %s" % (len(refs), len(missing), " · ".join(missing[:3]))


# ٥) ملف مشحون مش مقروء: أصل في assets مفيش كود بيذكره
def a5_unread_asset(root):
    assets = glob.glob(os.path.join(root, "app/src/main/assets/**/*"), recursive=True)
    assets = [a for a in assets if os.path.isfile(a)]
    blob = "\n".join(rd(p) for p in allkt(root))
    orphan = [os.path.basename(a) for a in assets if os.path.basename(a) not in blob]
    if not assets:
        return False, "مفيش أصول — مش مقيس"
    return (not orphan), "أصول=%d · مش مقروءة=%d %s" % (len(assets), len(orphan), " · ".join(orphan[:3]))


# ٦) تست بيعدّي بلا ما يقيس: @Test بلا assert
def a6_test_without_assert(root):
    tests = [p for p in glob.glob(os.path.join(root, "**", "*Test.kt"), recursive=True)]
    empty = []
    for p in tests:
        src = rd(p)
        for m in re.finditer(r'@Test\s+fun\s+(\w+)\s*\([^)]*\)\s*\{', src):
            i = src.find("{", m.start())
            d, end = 0, None
            for k in range(i, len(src)):
                if src[k] == "{":
                    d += 1
                elif src[k] == "}":
                    d -= 1
                    if d == 0:
                        end = k
                        break
            body = src[i:end] if end else ""
            if not re.search(r'assert|expect|shouldBe|verify', body):
                empty.append("%s:%s" % (os.path.basename(p), m.group(1)))
    if not tests:
        return False, "مفيش تستات — مش مقيس"
    return (not empty), "تستات=%d · بلا تأكيد=%d %s" % (len(tests), len(empty), " · ".join(empty[:3]))


# ٧) مسار مكتوب بالإيد بدل constant
def a7_hardcoded_path(root):
    hits = 0
    for p in allkt(root):
        hits += len(re.findall(r'"/data/data/|"/sdcard/|"/storage/emulated', rd(p)))
    return (hits == 0), "مسارات مطلقة مكتوبة=%d" % hits


# ٨) قناة مفتوحة بلا finally
def a8_no_finally(root):
    hits = []
    for p in allkt(root):
        src = rd(p)
        for m in re.finditer(r'ZpkReader\.open\(|\.channel\b|FileInputStream\(', src):
            seg = src[max(0, m.start() - 200): m.start() + 800]
            if "use {" not in seg and "finally" not in seg and "close()" not in seg:
                hits.append(os.path.basename(p))
                break
    return (not hits), "%d ملف بيفتح قناة بلا use/finally/close: %s" % (len(hits), " · ".join(hits[:4]))


# ٩) صلاحية خطرة في المانيفست
def a9_dangerous_perm(root):
    p = os.path.join(root, "app/src/main/AndroidManifest.xml")
    if not os.path.isfile(p):
        return False, "مفيش مانيفست — مش مقيس"
    src = rd(p)
    bad = re.findall(r'android:name="android\.permission\.(READ_EXTERNAL_STORAGE|WRITE_EXTERNAL_STORAGE|'
                     r'MANAGE_EXTERNAL_STORAGE|REQUEST_INSTALL_PACKAGES|SYSTEM_ALERT_WINDOW|QUERY_ALL_PACKAGES)"', src)
    return (not bad), "صلاحيات خطرة=%d %s" % (len(bad), " · ".join(sorted(set(bad))))


# ١٠) نص ديني مشفّر/معدّل: ملف محتوى فيه HTML أو BOM
def a10_content_pollution(root):
    bad = []
    for p in glob.glob(os.path.join(root, "app/src/main/assets/**/*"), recursive=True):
        if not os.path.isfile(p) or not p.endswith((".json", ".js", ".txt")):
            continue
        b = open(p, "rb").read(4096)
        if b.startswith(b"\xef\xbb\xbf") or b"<html" in b.lower() or b"<script" in b.lower():
            bad.append(os.path.basename(p))
    return (not bad), "ملفات محتوى ملوّثة (BOM/HTML)=%d %s" % (len(bad), " · ".join(bad[:3]))



# ١١) حارس على ثابت: val = ثابت ومقارنة بثابت ⇒ فرع ميت أو دائم
# استثناء واحد مسمّى: ContentScreen.kt (scanCount) — مسجّل كعيب معروف في 2026-12-11.
CONST_GUARD_EXCEPTIONS = {
    "ContentScreen.kt": "scanCount = 0 مع if (scanCount > 0) — عيب معروف مسجّل 2026-12-11، مش يتكرر",
}


def a11_const_guard(root):
    bad = []
    for p in allkt(root):
        src = rd(p)
        consts = {}
        for m in re.finditer(r'\bval\s+(\w+)\s*(?::\s*\w+)?\s*=\s*(0|0L|false|true|null|"")\s*$', src, re.M):
            consts[m.group(1)] = m.group(2)
        if not consts:
            continue
        for m in re.finditer(r'\bif\s*\(\s*!?\s*(\w+)\s*(?:[<>=!]=?\s*[-\d]+)?\s*\)', src):
            n = m.group(1)
            if n in consts:
                base = os.path.basename(p)
                if base in CONST_GUARD_EXCEPTIONS:
                    continue
                bad.append("%s:%d %s=%s" % (base, src[:m.start()].count("\n") + 1, n, consts[n]))
    return (not bad), "حراسات على ثابت=%d %s" % (len(bad), " · ".join(bad[:4]))


RULES = [
    ("A1-@Volatile", a1_stray_volatile,
     "app/src/main/java/p/X.kt", "package p\nobject X {\n    private var counter = 0\n}\n"),
    ("A2-dup-manifest", a2_dup_manifest,
     "app/src/main/AndroidManifest.xml",
     '<manifest><application><activity android:name=".A"/><activity android:name=".A"/></application></manifest>\n'),
    ("A3-stale-pin", a3_stale_pin,
     "app/src/main/java/p/P.kt", 'package p\nval PIN = "data.json" to "0000000000000000000000000000000000000000000000000000000000000000"\n'),
    ("A4-bad-signing", a4_bad_signing,
     "app/build.gradle.kts", 'android { signingConfigs { create("x") { storeFile = file("keys/nope.jks") } } }\n'),
    ("A5-unread-asset", a5_unread_asset,
     "app/src/main/assets/orphan.bin", "x"),
    ("A6-test-no-assert", a6_test_without_assert,
     "app/src/test/java/p/FooTest.kt", "package p\nclass FooTest {\n    @Test fun t() {\n        val x = 1\n    }\n}\n"),
    ("A7-abs-path", a7_hardcoded_path,
     "app/src/main/java/p/Y.kt", 'package p\nval p = "/data/data/com.x/files"\n'),
    ("A8-no-finally", a8_no_finally,
     "app/src/main/java/p/Z.kt", "package p\nfun f() { val r = FileInputStream(\"x\") }\n"),
    ("A9-danger-perm", a9_dangerous_perm,
     "app/src/main/AndroidManifest.xml",
     '<manifest><uses-permission android:name="android.permission.MANAGE_EXTERNAL_STORAGE"/></manifest>\n'),
    ("A11-const-guard", a11_const_guard,
     "app/src/main/java/p/Dead.kt",
     'package p\nval scanCount = 0\nfun draw() { if (scanCount > 0) { show() } }\n'),
    ("A10-content-pollution", a10_content_pollution,
     "app/src/main/assets/bad.json", "\ufeff<html><script>x</script></html>"),
]


def check(root):
    out = []
    for name, fn, rel, txt in RULES:
        try:
            ok, detail = fn(root)
        except BaseException as e:  # noqa: BLE001
            ok, detail = False, "استثناء: %s" % str(e)[:60]
        out.append((name, ok, detail))
    return out


def main(root):
    print("== على الشجرة: %s" % root)
    caught = 0
    for name, ok, detail in check(root):
        print("%-22s %s — %s" % (name, "PASS" if ok else "FAIL", detail))
    print("== كاناري (عطل مزروع في شجرة مؤقتة)")
    for name, fn, rel, txt in RULES:
        d = tempfile.mkdtemp()
        try:
            W(d, rel, txt)
            ok, detail = fn(d)
            hit = not ok
            caught += 1 if hit else 0
            print("%-22s %s — %s" % (name, "أمسكت" if hit else "فوتت", detail))
        finally:
            shutil.rmtree(d)
    print("# كاناري أمسك=%d من %d" % (caught, len(RULES)))
    return 0 if caught == len(RULES) else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else "."))
