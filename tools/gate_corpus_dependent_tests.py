#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة: أي تست بيقرا فهرس البحث المشحون لازم يتشغّل في `search-index.yml`، مش في `app-tests`.

ليه (2026-12-14، قرار main): `oi_search.idx.gz` (50,781,386 بايت · `a83bba46…`) **مش في الشجرة** —
بيتولّد في الـCI في ~٤ دقايق. أي تست بيستنى `CorpusSearchIndex` يبقى `Ready` بيفشل في `app-tests`
بمهلة، والفشل بيبان كأنه عيب كود. وإضافة التوليد لـ`app-tests` بتدفع ٤ دقايق في كل رن.
فالمكان الصح: جوب `corpus-dependent-tests` في `search-index.yml`، والتستات بتتحدد من البوابة دي
(مصدر واحد) عن طريق `--print-filters`، والوركفلو بيفشل لو صفر XML اتكتب.

الاستخدام:
  python3 tools/gate_corpus_dependent_tests.py [tree] [--print-filters] [--canary]

الخروج: 0 لو التستات اللي محتاجة الفهرس محكومة في `search-index.yml` · 1 لو فيه تست شارد · 2 لو مش قايس.
"""
import glob
import os
import re
import sys

MARKERS = re.compile(r"CorpusSearchIndex|oiIndexOrStart")
WF = os.path.join(".github", "workflows", "search-index.yml")
RUNNER_MARK = "gate_corpus_dependent_tests.py"
PKG = "com.zadmuslim.app2"


def _tests(path):
    """(class, [test names]) — الحكم على **جسم الدالة** مش على الملف.

    كان الحكم على الملف كله: `UiTest.kt` فيه ١٥٠ تست، وواحد منهم بس بيقرا الفهرس —
    فالفلتر كان بيجرّ الـ١٥٠ كلهم جوه الجوب. الفصل على `@Test` هو اللي بيخلّي الرقم معنى.
    """
    src = open(path, encoding="utf-8").read()
    if not MARKERS.search(src):
        return None
    cls = None
    out = []
    chunks = re.split(r"(?m)^(?=\s*@Test\b)", src)
    head = chunks[0]
    for m in re.finditer(r"^\s*(?:private |internal )?(?:class|object)\s+([A-Za-z0-9_]+)", head, re.M):
        cls = m.group(1)
    for chunk in chunks[1:]:
        m = re.search(r"@Test\s+(?:@[A-Za-z0-9_.]+(?:\([^)]*\))?\s+)*fun\s+`?([A-Za-z0-9_]+)", chunk)
        if not m:
            continue
        # جسم الدالة = لحد أول @Test تاني (الـsplit ضمنه)، فبنشيل أي تعريف كلاس جديد في الآخر.
        body = chunk
        if MARKERS.search(body) and cls:
            out.append((cls, m.group(1)))
    return out or None


def scan(root):
    files = sorted(glob.glob(os.path.join(root, "app", "src", "test", "**", "*.kt"), recursive=True))
    if not files:
        return None
    found = []
    for f in files:
        t = _tests(f)
        if t:
            found.append((os.path.relpath(f, root), t))
    return files, found


def wf_text(root):
    p = os.path.join(root, WF)
    return open(p, encoding="utf-8").read() if os.path.exists(p) else ""


def measure(root):
    got = scan(root)
    if got is None:
        return None
    files, found = got
    tests = [(c, n) for _, ts in found for c, n in ts]
    wf = wf_text(root)
    covered = RUNNER_MARK in wf and "corpus-dependent-tests" in wf
    return {
        "test_files": len(files),
        "corpus_files": len(found),
        "corpus_tests": len(tests),
        "tests": tests,
        "covered": covered,
        "wf_exists": bool(wf),
    }


def filters(tests):
    out = []
    for c, n in tests:
        out += ["--tests", "%s.%s.%s" % (PKG, c, n)]
    return out


def canary():
    import shutil
    import tempfile

    cases = []

    def build(wf_body):
        root = tempfile.mkdtemp(prefix="gatecorpus-")
        d = os.path.join(root, "app", "src", "test", "java", "com", "zadmuslim", "app2")
        os.makedirs(d)
        open(os.path.join(d, "KbankTest.kt"), "w", encoding="utf-8").write(
            "package com.zadmuslim.app2\nclass KbankTest {\n"
            "    @Test fun kbankIndexShowsRealCounts() {\n"
            "        CorpusSearchIndex.state\n    }\n}\n")
        w = os.path.join(root, ".github", "workflows")
        os.makedirs(w)
        open(os.path.join(w, "search-index.yml"), "w", encoding="utf-8").write(wf_body)
        return root

    good = "jobs:\n  corpus-dependent-tests:\n    steps:\n      - run: python3 tools/gate_corpus_dependent_tests.py --print-filters\n"
    bad = "jobs:\n  index:\n    steps:\n      - run: echo hi\n"

    r = build(good)
    m = measure(r)
    cases.append(("تست بيقرا CorpusSearchIndex + جوب في search-index ⇒ يعدّي",
                  m is not None and m["corpus_tests"] == 1 and m["covered"]))
    shutil.rmtree(r, ignore_errors=True)

    r = build(bad)
    m = measure(r)
    cases.append(("نفس التست بلا جوب corpus-dependent-tests ⇒ لازم تفشل",
                  m is not None and m["corpus_tests"] == 1 and not m["covered"]))
    shutil.rmtree(r, ignore_errors=True)

    r = build(good)
    m = measure(r)
    cases.append(("الفلتر بيطلع اسم التست بالكامل",
                  m is not None and filters(m["tests"]) == ["--tests", PKG + ".KbankTest.kbankIndexShowsRealCounts"]))
    shutil.rmtree(r, ignore_errors=True)

    for name, ok in cases:
        print("  %-62s %s" % (name, "PASS" if ok else "FAIL (الكاناري نفسه غلط)"))
    return all(ok for _, ok in cases)


def main(argv):
    flags = {a for a in argv[1:] if a.startswith("--")}
    args = [a for a in argv[1:] if not a.startswith("--")]
    root = args[0] if args else "."

    if "--canary" in flags:
        print("CANARY:")
        if not canary():
            print("CANARY FAIL")
            return 1
        print("CANARY PASS")
        if "--canary-only" in flags:
            return 0

    m = measure(root)
    if m is None:
        print("SCANNED=test_files=0 — صفر ملف تست تحت %s (FAIL مش PASS)" % root)
        return 2
    if "--print-filters" in flags:
        for a in filters(m["tests"]):
            print(a)
        return 0

    print("SCANNED=test_files=%d corpus_files=%d corpus_tests=%d wf=%s"
          % (m["test_files"], m["corpus_files"], m["corpus_tests"], "yes" if m["wf_exists"] else "no"))
    print("COVERED=%s" % ("yes" if m["covered"] else "no"))
    for c, n in m["tests"]:
        print("TEST\t%s.%s" % (c, n))
    if not m["covered"]:
        print("VERDICT=FAIL — %d تست بيقرا فهرس البحث ومفيش جوب corpus-dependent-tests في search-index.yml"
              % m["corpus_tests"])
        return 1
    print("VERDICT=PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
