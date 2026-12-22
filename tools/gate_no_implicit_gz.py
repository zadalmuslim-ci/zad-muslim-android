#!/usr/bin/env python3
"""G580 — لا أصل `*.gz` بيقراه الكود بنفس الاسم بـGZIPInputStream.

السبب (مقاس، رن 49088932780): تاسك AGP `mergeShipAssets` بيفكّ ضغط أي أصل في
`assets/` لاحقته `.gz` وبيرميه **بدون** اللاحقة. يعني:

    الشجرة: app/src/main/assets/oi_search.idx.gz
    الـAPK: assets/oi_search.idx              ← خام، بدون .gz

فلو الكود بيفتح `oi_search.idx.gz` بـ`GZIPInputStream`، الأصل مش موجود أصلًا في
الـAPK، والميزة بتموت بصمت — وكل البوابات اللي بتقيس الشجرة بتفضل خضرا.

القاعدة: أي أصل متتبَّع لاحقته `.gz`، والكود بيفتح **نفس الاسم بالحرف**
وذلك الملف بيستخدم `GZIPInputStream` ⇒ **FAIL**، إلا لو الأصل مسجّل في
`tools/GZ_EXCEPTIONS.tsv` بسبب مكتوب.

الحل الصح: الأصل المضغوط يتسمّى `.gz.gz` (AGP هيفك طبقة واحدة، والـAPK هيبقى فيه
`X.gz` ببايتات الـgzip — الاسم اللي الكود بيفتحه). فيه سابقة في الريبو:
`mosques_eg.tsv.gz.bin` (MosqueIndex.kt:25) — نفس العطل، اتحل لملف واحد بس.

الاستخدام:
    python3 tools/gate_no_implicit_gz.py --selftest   # كاناري: ٤ حالات مصنوعة
    python3 tools/gate_no_implicit_gz.py --root .     # الشجرة الحقيقية
"""
import argparse
import os
import re
import sys
import tempfile

EXC_FILE = "tools/GZ_EXCEPTIONS.tsv"
CODE_EXT = (".kt", ".java", ".py", ".sh", ".kts")
SKIP_DIRS = {".git", "build", "node_modules", ".gradle", ".idea"}
# البوابة نفسها بتذكر الاسم والنوع في شرحها — مش حالة قياس
SKIP_FILES = {"tools/gate_no_implicit_gz.py"}

# سطر في الكود:  const val ASSET = "oi_search.idx.gz"   أو   "name.gz"
STR_RE = re.compile(r'"([^"\n]+\.gz)"')


def walk_code(root):
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = [d for d in dirnames if d not in SKIP_DIRS]
        for fn in filenames:
            if fn.endswith(CODE_EXT):
                yield os.path.join(dirpath, fn)


def load_exceptions(root):
    p = os.path.join(root, EXC_FILE)
    out = {}
    if not os.path.isfile(p):
        return out
    with open(p, encoding="utf-8") as f:
        for line in f:
            line = line.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            parts = line.split("\t")
            if len(parts) < 2 or not parts[1].strip():
                continue
            out[parts[0].strip()] = parts[1].strip()
    return out


def find_offenders(root):
    """يرجّع ([(asset_name, code_file, line_no)], assets_dir_exists, gz_asset_count).

    صفر مدخلات مش نجاح: لو مجلد الأصول مش موجود، القياس كله = MISSING مش PASS.
    """
    assets = set()
    adir = os.path.join(root, "app", "src", "main", "assets")
    adir_exists = os.path.isdir(adir)
    for dirpath, dirnames, filenames in os.walk(adir):
        for fn in filenames:
            if fn.endswith(".gz"):
                assets.add(fn)

    # كل ملف كود بيستخدم GZIPInputStream، وأي أسماء .gz بيفتحها
    gzip_files = []
    for path in walk_code(root):
        if os.path.relpath(path, root).replace(os.sep, "/") in SKIP_FILES:
            continue
        try:
            txt = open(path, encoding="utf-8", errors="replace").read()
        except OSError:
            continue
        if "GZIPInputStream" not in txt:
            continue
        names = set(STR_RE.findall(txt))
        if names:
            gzip_files.append((path, names, txt))

    offenders = []
    reads = 0
    for asset in sorted(assets):
        # AGP بيفك طبقة واحدة: الأصل X.gz.gz بيوصل الـAPK اسمه X.gz. فالكود السليم بيفتح الاسم
        # الداخلي ده. لو الكود بيجرّب الاتنين (قايمة مرشحين)، ده سليم كمان — مش مخالفة.
        inner = asset[:-3] if asset.endswith(".gz") else asset
        for path, names, txt in gzip_files:
            if asset in names:
                reads += 1
                if inner in names:
                    continue
                ln = 1
                for i, line in enumerate(txt.split("\n"), 1):
                    if '"' + asset + '"' in line:
                        ln = i
                        break
                offenders.append((asset, os.path.relpath(path, root), ln))
    return sorted(set(offenders)), adir_exists, len(assets), reads


def report(root, exc, quiet=False):
    offenders, adir_exists, gz_count, reads = find_offenders(root)
    bad = [o for o in offenders if o[0] not in exc]
    if not adir_exists:
        if not quiet:
            print("G580 MISSING: مجلد app/src/main/assets مش موجود تحت %s — صفر مدخلات ≠ نجاح" % root)
        return False, 0, 0
    if gz_count == 0:
        if not quiet:
            print("G580 MISSING: صفر أصل *.gz متتبَّع تحت app/src/main/assets — مش مقيس، مش ناجح")
        return False, 0, 0
    if not quiet:
        print("G580 مقيس: أصول .gz = %d · مقروءة بـGZIPInputStream = %d · مستثناة = %d · مخالفة = %d"
              % (gz_count, reads, len(offenders) - len(bad), len(bad)))
        for asset, path, ln in bad:
            print("FAIL  %s  ←  %s:%d  (GZIPInputStream على نفس الاسم)" % (asset, path, ln))
            print("      الحل: سمّي الأصل في الشجرة %s.gz (AGP بيفك طبقة واحدة) أو سجّله في %s بسبب"
                  % (asset, EXC_FILE))
        for asset, path, ln in offenders:
            if asset in exc:
                print("OK(مستثنى) %s — السبب: %s" % (asset, exc[asset]))
    return len(bad) == 0, len(offenders), len(bad)


def selftest():
    """كاناري: ٤ حالات مصنوعة، كل حالة لازم تطلع بقرارها المتوقع."""
    cases = []

    def build(root, asset_name, code):
        os.makedirs(os.path.join(root, "app", "src", "main", "assets"), exist_ok=True)
        os.makedirs(os.path.join(root, "app", "src", "main", "java"), exist_ok=True)
        os.makedirs(os.path.join(root, "tools"), exist_ok=True)
        if asset_name:
            open(os.path.join(root, "app", "src", "main", "assets", asset_name), "wb").write(b"x")
        open(os.path.join(root, "app", "src", "main", "java", "A.kt"), "w", encoding="utf-8").write(code)

    # ١) أصل .gz + الكود بيفتح نفس الاسم بـGZIPInputStream ⇒ FAIL
    with tempfile.TemporaryDirectory() as r:
        build(r, "bad.gz", 'import java.util.zip.GZIPInputStream\nconst val ASSET = "bad.gz"\nfun f() { GZIPInputStream(null) }\n')
        ok, total, bad = report(r, {}, quiet=True)
        cases.append(("gz + GZIPInputStream على نفس الاسم ⇒ FAIL", ok is False and bad == 1))

    # ٢) نفس الحالة + سطر استثناء بسبب ⇒ PASS
    with tempfile.TemporaryDirectory() as r:
        build(r, "bad.gz", 'import java.util.zip.GZIPInputStream\nconst val ASSET = "bad.gz"\nfun f() { GZIPInputStream(null) }\n')
        open(os.path.join(r, EXC_FILE), "w", encoding="utf-8").write("bad.gz\tسبب مكتوب\n")
        ok, total, bad = report(r, load_exceptions(r), quiet=True)
        cases.append(("نفس الحالة + استثناء بسبب ⇒ PASS", ok is True and bad == 0))

    # ٣) الأصل متسمّى .gz.gz والكود بيفتح الاسم الداخلي ⇒ PASS (ده الحل الصح)
    with tempfile.TemporaryDirectory() as r:
        build(r, "good.gz.gz", 'import java.util.zip.GZIPInputStream\nconst val ASSET = "good.gz"\nfun f() { GZIPInputStream(null) }\n')
        ok, total, bad = report(r, {}, quiet=True)
        cases.append((".gz.gz + الكود بيفتح الاسم الداخلي ⇒ PASS", ok is True and total == 0))

    # ٤) أصل .gz والكود بيقراه خام (مفيش GZIPInputStream) ⇒ PASS
    with tempfile.TemporaryDirectory() as r:
        build(r, "raw.gz", 'const val ASSET = "raw.gz"\nfun f() { java.io.File(ASSET).readBytes() }\n')
        ok, total, bad = report(r, {}, quiet=True)
        cases.append(("أصل *.gz مقروء خام (مفيش GZIPInputStream) ⇒ PASS", ok is True and total == 0))

    # ٥) شجرة بلا مجلد أصول ⇒ MISSING مش PASS (صفر مدخلات ≠ نجاح)
    with tempfile.TemporaryDirectory() as r:
        os.makedirs(os.path.join(r, "tools"), exist_ok=True)
        ok, total, bad = report(r, {}, quiet=True)
        cases.append(("مجلد أصول مش موجود ⇒ MISSING (FAIL) مش PASS", ok is False))

    # ٦) مجلد أصول موجود بس صفر *.gz ⇒ MISSING مش PASS
    with tempfile.TemporaryDirectory() as r:
        os.makedirs(os.path.join(r, "app", "src", "main", "assets"), exist_ok=True)
        open(os.path.join(r, "app", "src", "main", "assets", "plain.txt"), "w").write("x")
        ok, total, bad = report(r, {}, quiet=True)
        cases.append(("صفر أصل *.gz ⇒ MISSING (FAIL) مش PASS", ok is False))

    # ٧) .gz.gz والكود بيجرّب الاتنين (قايمة مرشحين) ⇒ PASS، مش مخالفة
    with tempfile.TemporaryDirectory() as r:
        build(r, "probe.gz.gz", 'import java.util.zip.GZIPInputStream\nval C = listOf("probe.gz", "probe.gz.gz")\nfun f() { GZIPInputStream(null) }\n')
        ok, total, bad = report(r, {}, quiet=True)
        cases.append((".gz.gz + الكود بيجرّب الاتنين ⇒ PASS", ok is True and bad == 0))

    failed = 0
    for name, passed in cases:
        print(("PASS  " if passed else "FAIL  ") + name)
        if not passed:
            failed += 1
    print("G580-SELFTEST: %s (%d/%d)" % ("PASS" if failed == 0 else "FAIL", len(cases) - failed, len(cases)))
    return failed == 0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", help="جذر الشجرة")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    if a.selftest:
        sys.exit(0 if selftest() else 1)
    if not a.root:
        print("لازم --root أو --selftest")
        sys.exit(2)
    exc = load_exceptions(a.root)
    ok, total, bad = report(a.root, exc)
    # 2026-12-22 (G580): صفر أصل *.gz = **مفيش حاجة تتقاس**، مش فشل. البوابة كانت بتطبع
    # «G580: FAIL» بلا سبب، فاللى بيقراها ما بيعرفش إن الشجرة أصلًا مالهاش أصول مضغوطة.
    # rc=2 = «مش مقيس» باتفاق `tools/gate/` (gates.py بيحوّله N/A).
    if total == 0 and not ok:
        print("G580: N/A — مش مقيس: صفر أصل *.gz تحت app/src/main/assets (مفيش حاجة تتقاس)")
        sys.exit(2)
    print("G580: %s" % ("PASS" if ok else "FAIL"))
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
