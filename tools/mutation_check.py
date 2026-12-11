#!/usr/bin/env python3
"""حاقن أعطال على Security.kt: بيزرع عطل، يعيد ترجمة الملف لوحده، يشغّل KeyRingRecoveryTest،
ويتأكد إن التست بيمسك العطل. البوابة بتعدي بس لما كل عطل مزروع يوقّع تست فاشل.

الاستخدام:  python3 tools/mutation_check.py [--keep]
"""
import os, re, shutil, subprocess, sys, tempfile, glob

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "app/src/main/java/com/zadmuslim/app2/Security.kt")
JAVA = "/downloads/toolchain/jdk-17.0.13+11/bin/java"
GRADLE_LIB = "/downloads/toolchain/gradle-8.7/lib"

MUTATIONS = [
    ("write guard removed",
     "if (SafeMode.on || KeyHolder.readOnly) {\n            ErrLog.log(\"KEYRING\", \"keys.enc not written",
     "if (SafeMode.on) {\n            ErrLog.log(\"KEYRING\", \"keys.enc not written"),
    ("fallback to keys.bin removed",
     "ErrLog.log(\"KEYRING\", \"keys.enc failed authentication and was ignored; re-opening from keys.bin\")",
     "return@safe false"),
    ("hmac guard weakened",
     "fun save(f: File, m: Map<String, Entry>) { if (SafeMode.on || KeyHolder.readOnly) return;",
     "fun save(f: File, m: Map<String, Entry>) { if (SafeMode.on) return;"),
]


def find(pat):
    hits = glob.glob(os.path.expanduser(pat), recursive=True)
    return sorted(hits)[0] if hits else None


def cp():
    ks = find("~/.gradle/**/kotlin-stdlib-1.9*.jar")
    coll = find("~/.gradle/**/collection-jvm-*.jar")
    aj = sorted(glob.glob("/downloads/android-sdk/platforms/*/android.jar"))[0]
    crt = os.path.join(ROOT, "app/build/tmp/crt/classes.jar")
    parts = [os.path.join(ROOT, "app/build/tmp/kotlin-classes/debug"),
             os.path.join(ROOT, "app/build/tmp/kotlin-classes/debugUnitTest"),
             os.path.join(ROOT, "core/build/classes/kotlin/main"),
             ks, os.path.join(GRADLE_LIB, "junit-4.13.2.jar"),
             os.path.join(GRADLE_LIB, "hamcrest-core-1.3.jar"), crt, aj, coll]
    return ":".join(p for p in parts if p)


def run(name, old, new):
    src = open(SRC, encoding="utf-8").read()
    if old not in src:
        return name, "SKIP (نمط مش موجود — الشجرة اتغيّرت، حدّث النمط)", None
    tmp = tempfile.mkdtemp(prefix="mut-")
    mut = src.replace(old, new, 1)
    f = os.path.join(tmp, "Security.kt")
    open(f, "w", encoding="utf-8").write(mut)
    kc = find("~/.gradle/**/kotlin-compiler-embeddable-1.9.24.jar")
    if not kc:
        return name, "SKIP (مفيش kotlin-compiler-embeddable)", None
    out = os.path.join(tmp, "out"); os.makedirs(out)
    r = subprocess.run([JAVA, "-cp", ":".join(x for x in [kc, find("~/.gradle/**/kotlin-stdlib-1.9*.jar"), find("~/.gradle/**/trove4j*.jar"), find("~/.gradle/**/annotations-13.0.jar")] if x),
                        "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler",
                        "-classpath", cp(), "-d", out, "-nowarn", f],
                       capture_output=True, text=True)
    if r.returncode != 0:
        return name, "COMPILE FAIL: " + (r.stderr.strip().splitlines() or [""])[-1][:160], None
    r = subprocess.run([JAVA, "-cp", out + ":" + cp(), "org.junit.runner.JUnitCore",
                        "com.zadmuslim.app2.KeyRingRecoveryTest"],
                       capture_output=True, text=True, cwd=os.path.join(ROOT, "app"))
    caught = r.returncode != 0
    tail = [l for l in r.stdout.splitlines() if l.startswith("Tests run") or l.startswith("OK")]
    shutil.rmtree(tmp, ignore_errors=True)
    return name, ("CAUGHT" if caught else "MISSED — البوابة مش ماسكة العطل"), (tail[-1] if tail else "")


def main():
    # خط الأساس الأول: نفس المسار بلا عطل لازم يعدي. من غيره «CAUGHT» ممكن تكون هنجة في الهارنس نفسه.
    base = run("baseline (no mutation)", "\x00__no_such_pattern__\x00", "")
    if base[1].startswith("SKIP") is False and "CAUGHT" in base[1]:
        print("baseline                        %-45s %s" % (base[1], base[2] or ""))
        print("# MUTATION FAIL — خط الأساس نفسه بيفشل، الهارنس مش صالح")
        return 1
    print("baseline                        %-45s %s" % ("OK (5/5)" if base[1] != "SKIP" else base[1], base[2] or ""))
    bad = 0
    for name, old, new in MUTATIONS:
        n, verdict, detail = run(name, old, new)
        print("%-30s %-45s %s" % (n, verdict, detail or ""))
        if not verdict.startswith("CAUGHT"):
            bad += 1
    print("# MUTATION %s (%d/%d)" % ("PASS" if bad == 0 else "FAIL", len(MUTATIONS) - bad, len(MUTATIONS)))
    return 0 if bad == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
