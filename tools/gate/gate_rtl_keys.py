#!/usr/bin/env python3
"""بوابتان ثابتتان (مش محتاجين APK ولا جهاز):
  RTL        — المانيفست بيعلن supportsRtl=true، ومفيش padding/margin بيسار/يمين ثابت بدل start/end.
  LAZY_KEYS  — كل items() جوّه LazyColumn/LazyRow بياخد key = (وإلا الحالة بتضيع عند التمرير).
usage: gate_rtl_keys.py <tree> [--selftest]
"""
import sys, os, re, glob, tempfile, shutil

def kt(root):
    return [p for p in glob.glob(os.path.join(root, "app/src/main/**/*.kt"), recursive=True)]

def strip(t):
    t = re.sub(r'/\*.*?\*/', '', t, flags=re.S)
    return "\n".join(re.sub(r'//.*$', '', l) for l in t.splitlines())

def manifest(root):
    m = [x for x in glob.glob(os.path.join(root, "app/src/main/AndroidManifest.xml"))]
    return open(m[0], encoding="utf-8").read() if m else ""

def rtl(root):
    man = manifest(root)
    supports = 'android:supportsRtl="true"' in man
    bad = 0
    for p in kt(root):
        t = strip(open(p, encoding="utf-8").read())
        bad += len(re.findall(r'\.padding\([^)]*\b(left|right)\s*=', t))
        bad += len(re.findall(r'\.padding\(\s*(left|right)\s*=', t))
    return supports and bad == 0, "supportsRtl=%s بدائل_يسار_يمين=%d" % (supports, bad)

def arg_text(t, i):
    """نص وسايط النداء اللي بيبدأ عند i، بأقواس متوازنة ووِتار محسوبة.

    قبل كده كان `t[i:i+200].split(')')[0]` — يعني `items(x.foo(1), key = { it })` كان بيتقطع عند أول قوس
    فيتحسب بلا key (فشل كدب)، و`items(a) // key = 1` في نفس السطر كان بيتحسب فيه key (نجاح كدب)."""
    depth, j, instr = 1, i, False
    while j < len(t) and depth:
        c = t[j]
        if instr:
            if c == '\\':
                j += 2
                continue
            if c == '"':
                instr = False
        elif c == '"':
            instr = True
        elif c in '([{':
            depth += 1
        elif c in ')]}':
            depth -= 1
            if not depth:
                break
        j += 1
    return t[i:j]


def has_key(args):
    """key = ... كوسيط مسمّى بس، مش keyChain ولا كلمة key جوّه نص."""
    return re.search(r'(?<![\w.])key\s*=(?!=)', re.sub(r'"[^"\\]*(?:\\.[^"\\]*)*"', '""', args)) is not None


def lazy_keys(root):
    missing, total = [], 0
    for p in kt(root):
        t = strip(open(p, encoding="utf-8").read())
        for m in re.finditer(r'\bitems\s*\(', t):
            total += 1
            if not has_key(arg_text(t, m.end())):
                missing.append(os.path.relpath(p, root))
    return not missing, "items=%d بلا_key=%d %s" % (total, len(missing), sorted(set(missing))[:3])

def main():
    args = sys.argv[1:]
    if "--selftest" in args:
        root = tempfile.mkdtemp()
        try:
            os.makedirs(os.path.join(root, "app/src/main"))
            open(os.path.join(root, "app/src/main/AndroidManifest.xml"), "w").write('<manifest/>')
            bad = os.path.join(root, "app/src/main/Bad.kt")
            open(bad, "w").write(
                "fun x(){ LazyColumn { items(list) { } }; Modifier.padding(left = 4.dp) }\n")
            r_ok, r_msg = rtl(root)
            l_ok, l_msg = lazy_keys(root)
            # العيب المزروع التاني: مفتاح موجود جوّه نداء متداخل — لازم يتقري صح
            open(bad, "w").write("fun y(){ LazyColumn { items(x.foo(1), key = { it }) { } } }\n")
            l_ok2, l_msg2 = lazy_keys(root)
            # والتالت: كلمة key جوّه نص أو اسمها keyChain مش مفتاح
            open(bad, "w").write("fun z(){ LazyColumn { items(list, keyChain = 1) { } } }\n")
            l_ok3, _ = lazy_keys(root)
            open(bad, "w").write("fun w(){ LazyColumn { items(list, tag = \"key = 1\") { } } }\n")
            l_ok4, _ = lazy_keys(root)
            ok = (not r_ok) and (not l_ok) and l_ok2 and (not l_ok3) and (not l_ok4)
            print(("SELFTEST PASS" if ok else "SELFTEST FAIL") + " | rtl(%s) %s | keys(%s) %s | nested-key(%s) %s | keyChain(%s) | key-in-string(%s)"
                  % (r_ok, r_msg, l_ok, l_msg, l_ok2, l_msg2, l_ok3, l_ok4))
            return 0 if ok else 1
        finally:
            shutil.rmtree(root, ignore_errors=True)
    root = args[0] if args else "."
    r_ok, r_msg = rtl(root)
    l_ok, l_msg = lazy_keys(root)
    print("GATE RTL %s — %s" % ('PASS' if r_ok else 'FAIL', r_msg))
    print("GATE LAZY_KEYS %s — %s" % ('PASS' if l_ok else 'FAIL', l_msg))
    return 0 if (r_ok and l_ok) else 1

if __name__ == "__main__":
    sys.exit(main())
