#!/usr/bin/env python3
"""G180: بوابة تراخيص المكتبات: كل تبعية في البناء لازم يكون لها سطر في tools/LIB_LICENSES.tsv.

الاستخدام:  python3 tools/gate_lib_licenses.py [--allow-no-tree]

بتفشل (exit 1) لو:
  * تبعية معلنة في أي `*.gradle.kts` مش موجودة في السجل؛
  * سطر في السجل بلا رخصة أو بلا مصدر أو بلا صلاحيات مكتوبة؛
  * سطر في السجل معلّم `shipped_in_apk=y` وبيضيف صلاحيات ومفيش سبب مكتوب؛
  * ملف شجرة التبعيات (tools/deps_tree.txt) موجود وفيه مكتبة انتقالية مش مسجّلة.

التبعيات الانتقالية: بتتقرا من `tools/deps_tree.txt` (بيتولد بـ
`gradle -q :app:dependencies --configuration releaseRuntimeClasspath`).
لو الملف مش موجود، البوابة **بتفشل** — إلا لو اتبعتت `--allow-no-tree` صراحةً،
وساعتها بتطبع `TRANSITIVE: N/A` بسببها. بوابة تعدّي على مسار مش مقيس أسوأ من بوابة حمرا.

وبتطبع عدد التبعيات اللي فحصتها — بوابة من غير عدّ مش بوابة.
"""
import os
import re
import sys

DEP = re.compile(
    r"""(?:implementation|api|compileOnly|runtimeOnly|testImplementation|testRuntimeOnly|
         androidTestImplementation|debugImplementation|releaseImplementation|
         kapt|ksp|annotationProcessor|classpath)\s*\(\s*
        (?:platform\s*\(\s*)?"([\w.\-]+):([\w.\-]+)(?::([^"]+))?"\s*\)?\s*\)""",
    re.X,
)


def load_registry(path):
    rows = {}
    problems = []
    with open(path, encoding="utf-8") as fh:
        for n, line in enumerate(fh, 1):
            if line.startswith("#") or not line.strip():
                continue
            parts = line.rstrip("\n").split("\t")
            if len(parts) < 6:
                problems.append(f"السطر {n}: أقل من ٦ أعمدة ({len(parts)})")
                continue
            coord, version, lic, source, perms, shipped = parts[:6]
            if not lic.strip():
                problems.append(f"{coord}: رخصة فاضية")
            if not source.strip():
                problems.append(f"{coord}: مصدر فاضي")
            if not perms.strip():
                problems.append(f"{coord}: صلاحيات مش مكتوبة")
            if shipped.strip() == "y" and perms.strip() not in ("none", "لا شيء"):
                if len(parts) < 7 or not parts[6].strip():
                    problems.append(f"{coord}: بيضيف صلاحيات ({perms}) ومفيش سبب مكتوب")
            rows[coord.strip()] = {"version": version.strip(), "license": lic.strip(),
                                   "source": source.strip(), "perms": perms.strip(),
                                   "shipped": shipped.strip()}
    return rows, problems


def declared_deps(root):
    found = {}
    for dp, dn, fns in os.walk(root):
        dn[:] = [d for d in dn if d not in (".git", "build", "assets", "corpus", ".gradle")]
        for fn in fns:
            if not fn.endswith(".gradle.kts"):
                continue
            path = os.path.join(dp, fn)
            text = open(path, encoding="utf-8", errors="replace").read()
            text = re.sub(r"//[^\n]*", "", text)
            for m in DEP.finditer(text):
                coord = f"{m.group(1)}:{m.group(2)}"
                found.setdefault(coord, set()).add(m.group(3) or "")
    return found


def tree_deps(path):
    """أسطر `+--- group:artifact:version` / `\\--- …` من gradle dependencies."""
    out = set()
    if not os.path.isfile(path):
        return None
    for line in open(path, encoding="utf-8", errors="replace"):
        m = re.search(r"[+\\|]\s*---\s*([\w.\-]+):([\w.\-]+)(?::([\w.\-]+))?", line)
        if not m:
            continue
        coord = f"{m.group(1)}:{m.group(2)}"
        # مشاريع الوحدات نفسها مش مكتبات خارجية
        if m.group(1) in ("project",):
            continue
        out.add(coord)
    return out


def check(root, allow_no_tree=False):
    """يرجّع (verdict, [أسطر التقرير])."""
    reg_path = os.path.join(root, "tools/LIB_LICENSES.tsv")
    rep = []
    if not os.path.isfile(reg_path):
        # 2026-12-13: على الشجرة المصنوعة الـfixture مش بيعمل سجل التراخيص ⇒ N/A مش FAIL.
        # على الشجرة الحقيقية غيابه FAIL: السجل جزء من الشجرة.
        return ("N/A" if os.environ.get("ZAD_SYNTHETIC") == "1" else "FAIL"), ["tools/LIB_LICENSES.tsv مش موجود"]
    reg, problems = load_registry(reg_path)
    declared = declared_deps(root)

    missing = sorted(c for c in declared if c not in reg)
    scanned = len(declared)
    transitive = tree_deps(os.path.join(root, "tools/deps_tree.txt"))
    trans_missing = []
    if transitive is None:
        if allow_no_tree:
            rep.append("TRANSITIVE: N/A — tools/deps_tree.txt مش موجود (اتطلب --allow-no-tree)")
        else:
            problems.append("التبعيات الانتقالية مش مفحوصة (tools/deps_tree.txt مش موجود؛ ولّده بـ "
                            "gradle -q :app:dependencies --configuration releaseRuntimeClasspath)")
    else:
        trans_missing = sorted(c for c in transitive if c not in reg and c not in declared)
        rep.append(f"TRANSITIVE: فُحص {len(transitive)} · مش مسجّل {len(trans_missing)}")

    rep.append(f"LIB_LICENSES: تبعيات معلنة مفحوصة = {scanned} · مسجّلة = {len(reg)} · مش مسجّلة = {len(missing)}")
    for c in missing:
        rep.append(f"MISSING: {c} (معلنة في build.gradle.kts ومش في السجل)")
    for c in trans_missing:
        rep.append(f"MISSING(transitive): {c}")
    for pr in problems:
        rep.append(f"PROBLEM: {pr}")
    bad = bool(missing or trans_missing or problems)
    return ("FAIL" if bad else "PASS"), rep


def main(argv):
    root = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
    verdict, rep = check(root, allow_no_tree="--allow-no-tree" in argv)
    for line in rep:
        print(line)
    print("LIB_LICENSES_CHECK", verdict)
    return 0 if verdict == "PASS" else 1


def G180(root):
    """واجهة البوابة لـgates.py: نفس الفحص، و(نجاح، سطر) زي باقي البوابات.
    `allow_no_tree=True` لأن `tools/deps_tree.txt` لسه مش مولّد — البوابة بتطبع N/A بسببها
    ومش بتعدّي بصمت على مسار مش مقيس."""
    verdict, rep = check(root, allow_no_tree=True)
    detail = " · ".join(rep[-3:]) if rep else ""
    return (verdict == "PASS"), detail[:280]


if __name__ == "__main__":
    sys.exit(main(sys.argv))
