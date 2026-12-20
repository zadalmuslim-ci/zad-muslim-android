#!/usr/bin/env python3
# زاد المسلم — © 2026
# جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع
"""تحصين نقاط الفشل: بيلفّ جسم الدالة اللي فيها I/O فى try/catch بيسجّل ويرمى تانى.
مفيش تغيير منطق: الاستثناء بيفضل ماشى للى فوقه، بس بقى متسجل عندنا.
اللي مش قادر يلفّه بأمان بيطبعه «محتاج يد بشر» ومش بيلمسه.

الاستخدام:
  python3 tools/harden.py --tree . --dry-run      # يقول هيعمل إيه
  python3 tools/harden.py --tree . --apply        # ينفّذ
"""
import argparse, glob, os, re, sys

RISK_API = ("File(", "FileInputStream", "FileOutputStream", "RandomAccessFile", "writeText",
            "readText", "readBytes", "writeBytes", "openFileOutput", "openFileInput",
            "filesDir", "cacheDir", "assets.open", "openRawResource", "getSharedPreferences",
            "KeyStore", "Cipher", "MessageDigest", "JSONObject", "JSONArray",
            "HttpURLConnection", "ZipInputStream", "ZipOutputStream", "Deflater", "Inflater")
PROTECT = ("Guard.safe", "runCatching", "try {")
# بدون علامات تنصيص جوه الـ${}: Kotlin مبيحبش الهروب جوه الاقتباس
LOG = 'catch (e: Throwable) { ErrLog.log("ERR", "%s " + e.javaClass.simpleName); throw e }'

def blank_comments(t):
    """يبدّل التعليقات بمسافات بنفس الطول: المواضع تفضل مطابقة للنص الأصلى."""
    out = list(t)
    for m in re.finditer(r"/\*.*?\*/", t, flags=re.S):
        for i in range(m.start(), m.end()):
            if out[i] != "\n":
                out[i] = " "
    lines = "".join(out).splitlines(keepends=True)
    res, pos = [], 0
    for ln in lines:
        if ln.strip().startswith("//"):
            res.append(" " * (len(ln) - 1) + ("\n" if ln.endswith("\n") else ""))
        else:
            res.append(ln)
        pos += len(ln)
    return "".join(res)

def match_brace(t, i):
    """i عند '{' → موضع الـ'}' المطابق."""
    depth = 0
    for j in range(i, len(t)):
        if t[j] == "{":
            depth += 1
        elif t[j] == "}":
            depth -= 1
            if depth == 0:
                return j
    return -1

def expr_fun(t, off):
    """دالة بتعبير مباشر: fun f(x): T = expr  — ملهاش جسم بالأقواس، فبنلف التعبير نفسه."""
    line_start = t.rfind("\n", 0, off) + 1
    line_end = t.find("\n", off)
    if line_end < 0:
        line_end = len(t)
    line = t[line_start:line_end]
    m = re.search(r"\bfun\s+(\w+)[^=\n]*=\s*", line)
    if not m:
        return None
    expr_start = line_start + m.end()
    return (m.group(1), expr_start, line_end)

def wrap_expr(t, a, b, name):
    expr = t[a:b].rstrip()
    tail = t[a:b][len(expr):]
    return t[:a] + "try { " + expr + " } " + (LOG % name) + tail + t[b:]

def enclosing_fun(t, off):
    """أقرب دالة جسمها فيه الموضع."""
    best = None
    for m in re.finditer(r"\n[ \t]*(?:@\w+[^\n]*\n[ \t]*)*(?:private |internal |public |protected |override |suspend |inline )*fun\s+(\w+)", t):
        b = t.find("{", m.end())
        if b < 0:
            continue
        # لو ظهرت "fun" تانية قبل القوس، يبقى القوس ده بتاع دالة تانية
        # (دالة بتعبير مباشر زى `fun pin(x) = ...` ملهاش جسم، وكانت بتسرق جسم اللي بعدها)
        if "fun " in t[m.end():b]:
            continue
        e = match_brace(t, b)
        if e < 0:
            continue
        if b < off < e:
            if best is None or b > best[1]:
                best = (m.group(1), b, e)
    return best

def wrap(t, b, e, name):
    raw = t[b + 1:e]
    body = raw.rstrip()
    close_indent = raw[len(body):]          # المسافة اللي قبل القوس الأخير
    lines = body.splitlines()
    base = "    "
    for l in lines:
        if l.strip():
            base = l[:len(l) - len(l.lstrip())]
            break
    inner = "\n".join((("    " + l) if l.strip() else "") for l in lines)
    new = ("\n" + base + "try {" + inner +
           "\n" + base + "} " + (LOG % name) + "\n" + close_indent)
    return t[:b + 1] + new + t[e:]

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--dry-run", action="store_true")
    ap.add_argument("--apply", action="store_true")
    a = ap.parse_args()
    if not (a.dry_run or a.apply):
        ap.error("حدد --dry-run أو --apply")

    files = [f for f in glob.glob(os.path.join(a.tree, "**", "com", "zadmuslim", "app2", "*.kt"), recursive=True)
             if "/build/" not in f and "/src/main/" in f.replace(os.sep, "/")]
    done, human = [], []
    for f in sorted(files):
        t = open(f, encoding="utf-8").read()
        code = blank_comments(t)
        if not any(x in code for x in RISK_API) or any(p in code for p in PROTECT):
            continue
        offs = []
        for x in RISK_API:
            offs += [m.start() for m in re.finditer(re.escape(x), code)]
        targets = []
        exprs = []
        for off in offs:
            fn = enclosing_fun(code, off)
            if fn:
                if fn not in targets:
                    targets.append(fn)
                continue
            ef = expr_fun(code, off)
            if ef and ef not in exprs:
                exprs.append(ef)
        if not targets and not exprs:
            human.append((os.path.basename(f), "مفيش دالة حاوية واضحة"))
            continue
        # من الآخر للأول عشان المواضع متتحركش
        for name, s0, s1 in sorted(exprs, key=lambda x: -x[1]):   # مش a: a اسم الـargs
            t = wrap_expr(t, s0, s1, name)
        for name, b, e in sorted(targets, key=lambda x: -x[1]):
            t = wrap(t, b, e, name)
        done.append((os.path.basename(f), [x[0] for x in targets] + [x[0] + "()" for x in exprs]))
        if a.apply:
            open(f, "w", encoding="utf-8").write(t)

    for n, fns in done:
        print("وُلِّف: %-24s دوال=%s" % (n, ",".join(fns)))
    for n, why in human:
        print("محتاج يد بشر: %-24s %s" % (n, why))
    print("== ملفات اتلفّت=%d · محتاجة بشر=%d · %s" % (len(done), len(human), "تطبيق" if a.apply else "معاينة"))
    return 0

if __name__ == "__main__":
    sys.exit(main())
