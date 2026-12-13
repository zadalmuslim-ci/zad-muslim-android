"""G187: أي نداء لـAPI تجريبي في Compose لازم يكون جوّه `@OptIn` — قبل الكومبايل، بلا SDK.

العيب اللي البوابة اتولدت عشانه (2026-12-13): `invisibleToUser()` بقت `@ExperimentalComposeUiApi`،
والـ`ciTest` variant بياخد تحذير الـopt-in **كخطأ**، فـ`:app:compileCiTestKotlin` كسر والكومبايل
العادي عدّى. اللي مش بيتقاس على الـvariant الصح بيسقط في الـCI.

القاعدة: نداء لـAPI معلّم `@Experimental*` لازم يكون داخل `@OptIn(<الماركر>::class)` — على الدالة
أو الكلاس اللي حاويه، أو `@file:OptIn(...)` في أول الملف. البوابة بتمسك الدالة بالمعرّف والقوس
المقابل، مش بالسطر اللي فوق النداء (سطر واحد فوق مش دليل تغطية).

النطاق: `app/src/main` بس. بايثون قياسي، صفر Gradle وصفر Android SDK.
الاستخدام: python3 tools/gate_optin_experimental.py <tree> | --selftest
الخروج: 0 PASS · 1 FAIL · 2 N/A
"""
import glob
import os
import re
import sys
import tempfile

# خريطة: نداء/استخدام → الماركر اللي لازم يغطّيه. القايمة مقصورة على APIs مقيسة الاستخدام في الشجرة
# (زيادة صف مش مقيس بتخلق إحمرار كاذب، فكل صف هنا له سبب).
EXPERIMENTAL = {
    "invisibleToUser": "ExperimentalComposeUiApi",
    "isTraversalGroup": "ExperimentalComposeUiApi",
    "FlowRow": "ExperimentalLayoutApi",
    "FlowColumn": "ExperimentalLayoutApi",
    "combinedClickable": "ExperimentalFoundationApi",
}


def strip_noise(src):
    """بيشيل التعليقات والنصوص ويسيب نفس عدد السطور (عشان أرقام السطور تفضل صح)."""
    out = []
    i, n = 0, len(src)
    while i < n:
        c = src[i]
        if src.startswith("//", i):
            j = src.find("\n", i)
            j = n if j < 0 else j
            out.append(" " * (j - i)); i = j; continue
        if src.startswith("/*", i):
            j = src.find("*/", i + 2)
            j = n if j < 0 else j + 2
            out.append("".join(ch if ch == "\n" else " " for ch in src[i:j])); i = j; continue
        if src.startswith('"""', i):
            j = src.find('"""', i + 3)
            j = n if j < 0 else j + 3
            out.append("".join(ch if ch == "\n" else " " for ch in src[i:j])); i = j; continue
        if c == '"' or c == "'":
            q = c; j = i + 1
            while j < n:
                if src[j] == "\\": j += 2; continue
                if src[j] == q or src[j] == "\n": break
                j += 1
            out.append("".join(ch if ch == "\n" else " " for ch in src[i:j + 1])); i = j + 1; continue
        out.append(c); i += 1
    return "".join(out)


def brace_end(text, start):
    """فهرس القوس المقابل لأول '{' بعد start."""
    i = text.find("{", start)
    if i < 0:
        return -1
    d = 0
    for k in range(i, len(text)):
        if text[k] == "{": d += 1
        elif text[k] == "}":
            d -= 1
            if d == 0: return k
    return len(text)


def optin_ranges(code):
    """[(من, إلى, الماركر)] لكل `@OptIn(...)` والكتلة اللي بيغطيها."""
    out = []
    for m in re.finditer(r"@OptIn\(([^)]*)\)", code):
        body = m.group(1)
        mk = re.findall(r"(\w+?)::class", body)
        if not mk:
            continue
        end = brace_end(code, m.end())
        out.append((m.start(), end, set(mk)))
    return out


def file_optins(code):
    mk = set()
    for m in re.finditer(r"@file:\s*OptIn\(([^)]*)\)", code):
        mk |= set(re.findall(r"(\w+?)::class", m.group(1)))
    return mk


def scan_tree(root):
    scope = os.path.join(root, "app", "src", "main")
    files = sorted(glob.glob(os.path.join(scope, "**", "*.kt"), recursive=True))
    hits = []
    for p in files:
        raw = open(p, encoding="utf-8", errors="replace").read()
        code = strip_noise(raw)
        fr = file_optins(code)
        ranges = optin_ranges(code)
        rel = os.path.relpath(p, root).replace(os.sep, "/")
        for api, marker in EXPERIMENTAL.items():
            for m in re.finditer(r"(?<![\w.])" + re.escape(api) + r"\s*[({]", code):
                pos = m.start()
                if marker in fr:
                    continue
                if any(a <= pos <= b and marker in mk for a, b, mk in ranges):
                    continue
                line = code.count("\n", 0, pos) + 1
                hits.append((rel, line, api, marker))
    return files, hits


def gate(root):
    files, hits = scan_tree(root)
    if not files:
        return None, "غير مقيسة: مفيش ملفات كوتلن في app/src/main"
    if hits:
        first = " · ".join("%s:%d %s (%s)" % (f, l, a, mk) for f, l, a, mk in hits[:8])
        return False, "G187 نداء تجريبي بلا @OptIn: %d — أولها: %s" % (len(hits), first)
    return True, "G187 صفر نداء تجريبي بلا @OptIn (ملفات مقيسة=%d · APIs مراقبة=%d)" % (len(files), len(EXPERIMENTAL))


def selftest():
    ok = True
    with tempfile.TemporaryDirectory() as d:
        scope = os.path.join(d, "app", "src", "main", "java", "p")
        os.makedirs(scope)
        # ١) جوّه @OptIn — لازم تعدّي
        open(os.path.join(scope, "Inside.kt"), "w", encoding="utf-8").write(
            "package p\nimport androidx.compose.ui.semantics.invisibleToUser\n"
            "@OptIn(ExperimentalComposeUiApi::class)\nfun A() {\n  Box(Modifier.semantics { invisibleToUser() })\n}\n")
        # ٢) بره @OptIn — لازم تتحمر
        open(os.path.join(scope, "Outside.kt"), "w", encoding="utf-8").write(
            "package p\nfun B() {\n  Box(Modifier.semantics { invisibleToUser() })\n}\n")
        # ٣) جوّه تعليق ونص — مش نداء
        open(os.path.join(scope, "Comment.kt"), "w", encoding="utf-8").write(
            "package p\n// invisibleToUser() في تعليق\nval s = \"invisibleToUser()\"\n")
        good, msg = gate(d)
        if good:
            print("!! الكاناري ما اتمسكش: %s" % msg); ok = False
        else:
            print("CAUGHT %s" % msg)
        # شيل الملف الغلط ⇒ لازم تعدّي
        os.remove(os.path.join(scope, "Outside.kt"))
        good2, msg2 = gate(d)
        if not good2:
            print("!! نظيفة وفشلت: %s" % msg2); ok = False
        else:
            print("PASS %s" % msg2)
    return 0 if ok else 1


if __name__ == "__main__":
    a = sys.argv[1:]
    if a and a[0] == "--selftest":
        sys.exit(selftest())
    if not a:
        print(__doc__); sys.exit(2)
    v, msg = gate(a[0])
    print(msg)
    sys.exit(2 if v is None else (0 if v else 1))
