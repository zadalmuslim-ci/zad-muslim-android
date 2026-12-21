#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G210 — سقف انتظار الواجهة: مصدر واحد، وصفر رقم مكتوب بالإيد.

العطل اللي بتمنعه: كل تست بيكتب سقف انتظاره بإيده. كان في ١٠١ موضع، بتسعة أرقام مختلفة (٢٠٠٠ · ٣٠٠٠ ·
٥٠٠٠ · ١٠٠٠٠ · ١٥٠٠٠ · ٢٠٠٠٠ · ٣٠٠٠٠ · ٦٠٠٠٠ · ١٨٠٠٠٠ · ٣٠٠٠٠٠) — واللي تحت ٣٠ ثانية بيفشل على رانر
CI محمّل بـ"Condition still not satisfied" وهو بيسأل سؤالًا سليم.

2026-12-13 (قرار main): الأرضية الـ٣٠ ثانية اتشالت. سقف ١٨٠٬٠٠٠ مكتوب بالإيد **نفس العيب برقم أكبر**:
بيخبّي هنج حقيقي بدل ما يفشّل. الرقم واحد: `UiWait.CAP_MS`.

القاعدة: كل انتظار في التستات يمرّر `UiWait.CAP_MS`. صفر رقم مكتوب بالإيد في:
  app/src/test · app/src/androidTest · app/src/testShared

والقاعدة التانية اللي بتقيس «سقف مش بتاعنا» (2026-12-13، main): `captureToImage` في Compose بيحمل سقف
مكتبة (2000 مللي في `WindowCapture.forceRedraw`) مش سقفنا. البديل `captureRoboImage` (roborazzi-compose
موجود أصلًا). الـ٢١ موضع الموجودة مسجّلة كدَين بمالك في `tools/capture_to_image_baseline.tsv`:
العدد ما يزيدش، وأي ملف جديد بيستخدم `captureToImage` بيحمرّ.

الاستخدام:
  python3 tools/gate/gate_ui_wait.py --tree .
  python3 tools/gate/gate_ui_wait.py --tree . --selftest
  python3 tools/gate/gate_ui_wait.py --tree . --write-baseline
"""
import argparse
import pathlib
import re
import shutil
import sys
import tempfile

SOURCES = ("app/src/test", "app/src/androidTest", "app/src/testShared")
WAIT = re.compile(r"waitUntil\(\s*(?:timeoutMillis\s*=\s*)?([0-9][0-9_]*)\s*L?\s*\)")
CAPTURE = re.compile(r"\bcaptureToImage\s*\(")
EXEMPT = "UiWait: short by design"
BASELINE = "tools/capture_to_image_baseline.tsv"


def read_baseline(tree: pathlib.Path):
    f = tree / BASELINE
    out = {}
    if not f.is_file():
        return out
    for line in f.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        parts = line.split("\t")
        if len(parts) >= 2 and parts[1].strip().isdigit():
            out[parts[0]] = int(parts[1])
    return out


def scan(tree: pathlib.Path):
    """يرجّع (literals, captures, scanned): كل نداء waitUntil برقم مكتوب، وكل captureToImage."""
    literals, captures, scanned = {}, {}, 0
    for src in SOURCES:
        root = tree / src
        if not root.is_dir():
            continue
        for p in sorted(root.rglob("*.kt")):
            scanned += 1
            rel = str(p.relative_to(tree))
            n = c = 0
            for line in p.read_text(encoding="utf-8", errors="replace").splitlines():
                if line.lstrip().startswith(("//", "*", "/*")):
                    continue
                if EXEMPT not in line:
                    n += len(WAIT.findall(line))
                c += len(CAPTURE.findall(line))
            if n:
                literals[rel] = n
            if c:
                captures[rel] = c
    return literals, captures, scanned


def verdict(tree: pathlib.Path):
    literals, captures, scanned = scan(tree)
    base = read_baseline(tree)
    problems = []
    for f, n in sorted(literals.items()):
        problems.append(("رقم سقف مكتوب بالإيد: %s × %d — استخدم UiWait.CAP_MS" % (f, n), f, n, 0))
    for f, n in sorted(captures.items()):
        b = base.get(f, 0)
        if n > b:
            problems.append(("captureToImage سقف مكتبة: %s × %d (المسجّل %d) — استخدم captureRoboImage" % (f, n, b), f, n, b))
    if scanned == 0:
        problems.append(("صفر ملف مفحوص — المسار غلط أو الشجرة ناقصة", "<scanned=0>", 0, 0))
    elif not literals and not captures:
        # 2026-12-13 (قرار الوكيل/main): صفر موضع مقيس ≠ نجاح. ملفات موجودة ومفيش ولا نداء
        # انتظار ولا capture ⇒ البوابة مش بتقيس حاجة ⇒ MISSING ⇒ FAIL (كانت بتعدّي).
        problems.append(("MISSING: صفر موضع انتظار/التقاط في %d ملف — مفيش حاجة تتقاس" % scanned,
                         "<no-sites>", 0, 0))
    return literals, captures, problems, base, scanned


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--selftest", action="store_true")
    ap.add_argument("--write-baseline", action="store_true")
    a = ap.parse_args()
    tree = pathlib.Path(a.tree).resolve()

    if a.write_baseline:
        _, captures, _ = scan(tree)
        lines = ["# captureToImage — سقف مكتبة Compose (2000 مللي) مش سقفنا. الدَين المسجّل بمالك.",
                 "# file\tcount\towner\treason",
                 "# العدد ما يزيدش. أي ملف جديد بيستخدم captureToImage ⇒ G210 تحمرّ."]
        owners = {
            "app/src/test/java/com/zadmuslim/app2/DirectionShotsTest.kt": "ci (أول المتحوّلين — هو اللي بيفشل فعلًا)",
        }
        for f, n in sorted(captures.items()):
            lines.append("%s\t%d\t%s\t%s" % (f, n, owners.get(f, "ci (تحويل تدريجي لـRoborazzi)"),
                                             "يتحوّل لـcaptureRoboImage"))
        (tree / BASELINE).write_text("\n".join(lines) + "\n", encoding="utf-8")
        print("baseline written: capture_files=%d capture_sites=%d" % (len(captures), sum(captures.values())))
        return 0

    if a.selftest:
        tmp = pathlib.Path(tempfile.mkdtemp(prefix="gate-g210-"))
        try:
            (tmp / BASELINE).parent.mkdir(parents=True, exist_ok=True)
            (tmp / BASELINE).write_text("app/src/test/A.kt\t1\towner\tknown debt\n", encoding="utf-8")
            t = tmp / "app/src/test"
            t.mkdir(parents=True)
            # ١) الدَين المعروف ما بيفشلش
            (t / "A.kt").write_text('class A { fun f() { n.captureToImage() } }\n', encoding="utf-8")
            _, _, p1, _, s1 = verdict(tmp)
            known_ok = not p1 and s1 == 1
            # ٢) رقم سقف مكتوب بالإيد ⇒ تحمرّ
            (t / "B.kt").write_text('class B { fun f() { rule.waitUntil(2000) { true } } }\n', encoding="utf-8")
            _, _, p2, _, _ = verdict(tmp)
            literal_caught = any("UiWait.CAP_MS" in p[0] for p in p2)
            # ٣) سطر معفي بكلمة مسبَّبة ⇒ يعدّي
            (t / "B.kt").write_text('class B { fun f() { rule.waitUntil(5000) { !x } } } // %s\n' % EXEMPT, encoding="utf-8")
            _, _, p3, _, _ = verdict(tmp)
            exempt_ok = not any("UiWait.CAP_MS" in p[0] for p in p3)
            # ٤) UiWait.CAP_MS ⇒ يعدّي
            (t / "B.kt").write_text('class B { fun f() { rule.waitUntil(UiWait.CAP_MS) { true } } }\n', encoding="utf-8")
            _, _, p4, _, _ = verdict(tmp)
            cap_ok = not any("UiWait.CAP_MS" in p[0] for p in p4)
            # ٥) captureToImage جديد فوق الدَين ⇒ تحمرّ · captureRoboImage ⇒ يعدّي
            (t / "C.kt").write_text('class C { fun f() { n.captureToImage() } }\n', encoding="utf-8")
            _, _, p5, _, _ = verdict(tmp)
            capture_caught = any("captureRoboImage" in p[0] for p in p5)
            (t / "C.kt").write_text('class C { fun f() { n.captureRoboImage("x.png") } }\n', encoding="utf-8")
            _, _, p6, _, _ = verdict(tmp)
            robo_ok = not any("captureRoboImage" in p[0] for p in p6)
            ok = known_ok and literal_caught and exempt_ok and cap_ok and capture_caught and robo_ok
            print("selftest: debt=%s literal=%s exempt=%s cap=%s capture=%s robo=%s"
                  % (known_ok, literal_caught, exempt_ok, cap_ok, capture_caught, robo_ok))
            print("verdict=" + ("PASS" if ok else "FAIL"))
            return 0 if ok else 1
        finally:
            shutil.rmtree(tmp, ignore_errors=True)

    literals, captures, problems, base, scanned = verdict(tree)
    for msg, f, n, b in problems:
        print("FAIL " + msg)
    print("scanned=%d files=%d literal_sites=%d capture_files=%d capture_sites=%d capture_debt=%d"
          % (scanned, len(literals), sum(literals.values()), len(captures), sum(captures.values()), sum(base.values())))
    print("verdict=" + ("PASS" if not problems else "FAIL"))
    return 0 if not problems else 1


if __name__ == "__main__":
    sys.exit(main())
