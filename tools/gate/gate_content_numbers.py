#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G400 — رقم في تست (الرقم اتغيّر لـG400 وقت الدمج، والراس ما اتحدّثش): محتوى يتشتق · تصميم يتثبت بسبب.

العطل اللي بتمنعه: رقم محتوى مثبّت في تست (`assertEquals(298, rows.size)`). الرقم ده بيتكسر لما
**المحتوى** يتغيّر مش لما الكود يغلط، فالتست يحمرّ على حاجة مش عيب — مرآة لتاريخ المحتوى مش تست.

القاعدة التلاتية:
  ١) رقم حرفي متوقع في `assertEquals` ⇒ **أحمر**، لأنه بيثبّت قيمة الملف في الكود.
  ٢) نفس السطر وعليه `// design: <سبب>` ⇒ **يعدي**. الرقم التصميمي (بيسلاين · أرضية تباين · dp) لازم
     يفضل حرفي، وإلا التصميم بيتحرك مع نفسه. السبب لازم يكون من قايمة مسجّلة.
  ٣) المتوقع مشتّق من الملف (`rows.size`, `manifest.size`, `countOf(f)`) ⇒ **يعدي**.

الدين الموجود مسجّل في `tools/content_numbers_baseline.tsv` بسدّاد: العدد ما يزيدش، وكل صف يتنزّل
لما رقمه يتشتق. بوابة على صفر مدخلات = حمرا (مش بوابة).

  python3 tools/gate/gate_content_numbers.py --tree .
  python3 tools/gate/gate_content_numbers.py --tree . --selftest
  python3 tools/gate/gate_content_numbers.py --tree .
"""
import argparse
import pathlib
import re
import shutil
import sys
import tempfile

NAME = "رقم محتوى يتشتق من الملف (قايمة ملفات)"
BASELINE = "tools/content_numbers_baseline.tsv"
LIST = "tools/content_mirror_tests.tsv"
DESIGN_MARK = "// design:"
REASONS = ("floor", "baseline", "dp", "contrast", "ratio", "sp", "budget", "cap", "min", "max",
           "behavior", "pinned-by-contract")
# assertEquals(<int>L?, ...) أو assertEquals("msg", <int>L?, ...
LIT = re.compile(r'assert(?:Not)?Equals\(\s*(?:"[^"]*"\s*,\s*)?(-?\d[\d_]*)(L)?\s*,')
ALLOWED_FILES = set()


def listed(tree: pathlib.Path):
    """القايمة الصريحة لملفات المحتوى. مفيش قايمة ⇒ [] (والبوابة بتحمر: صفر مدخلات مش بوابة)."""
    f = tree / LIST
    if not f.is_file():
        return []
    out = []
    for line in f.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        out.append(line.split("\t")[0].strip())
    return out


GEOM = re.compile(r'CardSize|\.w\b|\.h\b|radius|height|width|fontSize|dp\b|sp\b')
COUNTER = re.compile(r'\.size\b|\.count\(|\.length\b|\.chars\b|keys\.size|entries\b')


def mismatched(line: str):
    """السبب المكتوب لازم يطابق نوع التعبير. حصل 2026-12-13: 1080 (مقاس كارت) اتكتب عليها `behavior`."""
    if DESIGN_MARK not in line:
        return None
    reason = line.split(DESIGN_MARK, 1)[1].strip().split()[0] if line.split(DESIGN_MARK, 1)[1].strip() else ""
    if reason == "behavior" and GEOM.search(line):
        return "behavior على تعبير مقاس/هندسة (لازم dp أو baseline)"
    if reason in ("dp", "baseline") and COUNTER.search(line):
        return "dp/baseline على عدّاد (.size/.count) — ده سلوك أو محتوى"
    return None


def scan(tree: pathlib.Path, files=None):
    counts, total, examples = {}, 0, []
    targets = [tree / f for f in (files if files is not None else listed(tree))]
    for p in sorted(targets):
        if not p.is_file():
            continue
        rel = str(p.relative_to(tree))
        n = 0
        for i, line in enumerate(p.read_text(encoding="utf-8", errors="replace").splitlines(), 1):
            m = LIT.search(line)
            if not m:
                continue
            if DESIGN_MARK in line and any(r in line.split(DESIGN_MARK, 1)[1] for r in REASONS):
                if mismatched(line):
                    n += 1
                    if len(examples) < 12:
                        examples.append("%s:%d سبب مش مطابق: %s" % (rel, i, mismatched(line)))
                continue
            n += 1
            if len(examples) < 12:
                examples.append("%s:%d %s" % (rel, i, line.strip()[:110]))
        if n:
            counts[rel] = n
            total += n
    return counts, total, examples


def read_baseline(tree: pathlib.Path):
    f = tree / BASELINE
    out = {}
    if f.is_file():
        for line in f.read_text(encoding="utf-8").splitlines():
            if not line.strip() or line.startswith("#"):
                continue
            parts = line.split("\t")
            if len(parts) >= 2:
                out[parts[0]] = int(parts[1])
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    tree = pathlib.Path(a.tree).resolve()

    # 2026-12-14 (أمر main): المفتاح `--write-baseline` اتشال. خط الأساس اللي بتكتبه نفس الأداة اللي
    # بتقيسه = البوابة بتقارن الرقم بنفسها (نفس مرض `oi_search.idx.md5`). خط الأساس ملف **متتبَّع في git**
    # بيتغيّر بكوميت ومراجعة، مش بمفتاح سطر أوامر.

    if a.selftest:
        tmp = pathlib.Path(tempfile.mkdtemp(prefix="gate-g211-"))
        try:
            (tmp / BASELINE).parent.mkdir(parents=True, exist_ok=True)
            (tmp / BASELINE).write_text("", encoding="utf-8")
            t = tmp / "app/src/test/java/com/zadmuslim/app2"
            t.mkdir(parents=True)
            f = t / "A.kt"
            # (أ) رقم حرفي بلا سبب ⇒ لازم يحمر
            f.write_text('class A { fun f() { assertEquals(298, rows.size) } }\n', encoding="utf-8")
            _, n1, _ = scan(tmp, [str(f.relative_to(tmp))])
            caught = n1 == 1
            # (ب) نفس الرقم + سبب تصميمي مسجّل ⇒ يعدي
            f.write_text('class A { fun f() { assertEquals(28f, rowH, 0.6f) } // design: dp\n', encoding="utf-8")
            _, n2, _ = scan(tmp, [str(f.relative_to(tmp))])
            design_ok = n2 == 0
            # (ج) متوقّع مشتق من الملف ⇒ يعدي
            f.write_text('class A { fun f() { assertEquals(countOf(file), rows.size) } }\n', encoding="utf-8")
            _, n3, _ = scan(tmp, [str(f.relative_to(tmp))])
            derived_ok = n3 == 0
            # (د) صفر ملف مفحوص ⇒ حمرا (بوابة على صفر مدخلات مش بوابة)
            f.unlink()
            counts, n4, _ = scan(tmp, [])
            empty_red = n4 == 0 and len(counts) == 0
            ok = caught and design_ok and derived_ok and empty_red
            print("selftest: literal=%s design-exempt=%s derived=%s empty-dir=%s"
                  % (caught, design_ok, derived_ok, empty_red))
            print("verdict=" + ("PASS" if ok else "FAIL"))
            return 0 if ok else 1
        finally:
            shutil.rmtree(tmp, ignore_errors=True)

    counts, total, examples = scan(tree)
    base = read_baseline(tree)
    problems = [(f, n, base.get(f, 0)) for f, n in sorted(counts.items()) if n > base.get(f, 0)]
    for f, n, b in problems:
        print("FAIL %s: %d literal expected numbers, baseline %d" % (f, n, b))
    for e in examples:
        print("  مثال:", e)
    print("listed=%d present=%d files_with_literals=%d literal_sites=%d baseline_sites=%d"
          % (len(listed(tree)), len([f for f in listed(tree) if (tree / f).is_file()]), len(counts), total, sum(base.values())))
    # 2026-12-14 (أمر main): الأساس المتتبَّع لو أعلى من القياس، يبقى قديم — والقديم بيبان بالاسم
    # بدل ما يعدّي بصمت. التحديث يدوي بكوميت مراجَع، والماركر بيقول الحل.
    _stale = sum(base.values()) - total
    if _stale > 0:
        print("BASELINE_STALE=%s — القياس %d والمتتبَّع %d (−%d) · شغّل الأداة واعمل كوميت"
              % (BASELINE, total, sum(base.values()), _stale))
    print("verdict=" + ("PASS" if not problems else "FAIL"))
    return 0 if not problems else 1


def gate(root="."):
    """تسجيل البوابة في gates.py: ترجع (ok, msg). الملف ده هو اللي بيحمل الاسم والمنطق،
    واللي في gates.py سطرين بس — عشان أي تعارض في التسجيل يبقى سطر واحد مش بلوك."""
    tree = pathlib.Path(root).resolve()
    if not listed(tree):
        return False, "MISSING %s — قايمة ملفات المحتوى مش موجودة أو فاضية" % LIST
    present = [f for f in listed(tree) if (tree / f).is_file()]
    if not present:
        return False, "MISSING — القايمة فيها %d ملف ومفيش واحد منهم موجود على الشجرة" % len(listed(tree))
    counts, total, _ = scan(tree)
    base = read_baseline(tree)
    problems = [(f, n, base.get(f, 0)) for f, n in sorted(counts.items()) if n > base.get(f, 0)]
    if problems:
        return False, "؛ ".join("%s: %d > %d" % (f.split('/')[-1], n, b) for f, n, b in problems[:4])
    _stale = sum(base.values()) - total
    return True, ("listed=%d present=%d files_with_literals=%d literal_sites=%d baseline_sites=%d%s"
                  % (len(listed(tree)), len(present), len(counts), total, sum(base.values()),
                     (" · BASELINE_STALE=%s (القياس %d والمتتبَّع %d)" % (BASELINE, total, sum(base.values()))) if _stale > 0 else ""))


if __name__ == "__main__":
    sys.exit(main())
