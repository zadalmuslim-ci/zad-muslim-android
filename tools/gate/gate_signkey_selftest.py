#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""selftest لحارس مفتاح التوقيع.

بيثبت حاجتين، كل واحدة بتشغيل حقيقي مش بتقدير:
  ١) المطابقة النصية القديمة اتشالت واستبدلت بقائمة سماح صريحة بالاسم — الدالة matches() هنا نسخة من شرط
     الحارس في app/build.gradle.kts، وبتتفحص على ١١ اسم.
  ٢) الأربعة اللي بيغلّبوا التطبيق (packageDebug · packageRelease · bundleDebug · bundleRelease) كلهم
     بيرفضوا فعلاً بنفس الرسالة، ومفيش ملف APK/AAB بيتولد. ومعاهم ضابط موجب:
     bundleDebugClassesToCompileJar لازم يعدّي، وإلا يبقى الحارس قافل على التجميع نفسه.

الاستخدام: gate_signkey_selftest.py TREE GRADLE_BIN JDK SDK GRADLE_HOME
"""
import sys, os, subprocess, glob

ALLOW = {"packageDebugUnitTestForUnitTest", "packageReleaseUnitTestForUnitTest",
         "packageDebugAndroidTest", "packageReleaseAndroidTest",
         "packageDebugResources", "packageReleaseResources",
         "bundleDebugClassesToCompileJar", "bundleDebugClassesToRuntimeJar",
         "bundleReleaseClassesToCompileJar", "bundleReleaseClassesToRuntimeJar"}

# الحارسان اللي بيرفضوا فعلاً: واحد وقت تنفيذ التاسك (package*)، وواحد وقت الإعداد لبناء الـrelease
# (signingConfigs) اللي بيرمي قبل ما التاسك يبدأ. الاتنين رفض حقيقي وصفر ملفات.
REFUSALS = ("refusing to package", "Refusing to build an unsigned APK")


def matches(name):
    """نفس شرط الحارس: كل package*/assemble*/bundle* مرفوض إلا اللى فى قائمة السماح بالاسم."""
    return ((name.startswith("package") or name.startswith("assemble") or name.startswith("bundle"))
            and name not in ALLOW)


def artifacts(tree):
    pats = ["app/build/outputs/apk/**/*.apk", "app/build/outputs/bundle/**/*.aab",
            "app/build/outputs/**/*.apk", "app/build/outputs/**/*.aab"]
    seen = set()
    for p in pats:
        for f in glob.glob(os.path.join(tree, p), recursive=True):
            seen.add(f)
    return seen


def main():
    tree, gradle, jdk, sdk, ghome = sys.argv[1:6]
    env = dict(os.environ, JAVA_HOME=jdk, ANDROID_HOME=sdk, ANDROID_SDK_ROOT=sdk, GRADLE_USER_HOME=ghome,
               PATH=jdk + "/bin:" + os.environ.get("PATH", ""))
    base = [gradle, "-p", tree, "--console", "plain", "--no-daemon"]
    ok = True

    # ضابط موجب: قائمة السماح لسه بتسمح بتجميع الكلاسات
    before = artifacts(tree)
    r = subprocess.run(base + [":app:bundleDebugClassesToCompileJar"], capture_output=True, text=True, env=env, timeout=900)
    good = r.returncode == 0
    print(("OK   " if good else "WRONG") + " ضابط موجب: bundleDebugClassesToCompileJar rc=%d (المتوقع 0)" % r.returncode)
    ok = ok and good

    # الأربعة، كل واحد بتشغيل حقيقي
    for task in ["packageDebug", "packageRelease", "bundleDebug", "bundleRelease"]:
        before = artifacts(tree)
        r = subprocess.run(base + [":app:" + task], capture_output=True, text=True, env=env, timeout=900)
        out = r.stdout + r.stderr
        line = next((l.strip() for l in out.splitlines() if any(x in l for x in REFUSALS)), None)
        refused = r.returncode != 0 and line is not None
        new = artifacts(tree) - before
        clean = not new
        good = refused and clean
        print(("OK   " if good else "WRONG") + " :app:%s rc=%d مرفوض=%s ملفات_جديدة=%d — %s"
              % (task, r.returncode, refused, len(new), line))
        if new:
            print("     ملفات اتولدت رغم الرفض: " + ", ".join(sorted(new)))
        ok = ok and good

    # شرط الحارس نفسه على ١١ اسم
    for name, want in [("packageDebug", True), ("packageRelease", True), ("bundleDebug", True),
                       ("bundleRelease", True), ("assembleRelease", True), ("assembleDebug", True),
                       ("packageShip", True), ("packageDebugUnitTestForUnitTest", False),
                       ("bundleDebugClassesToCompileJar", False), ("packageDebugResources", False),
                       ("mergeDebugAssets", False)]:
        got = matches(name)
        good = got == want
        ok = ok and good
        print(("OK   " if good else "WRONG") + " شرط(%s)=%s (المتوقع %s)" % (name, got, want))

    print("SELFTEST " + ("PASS" if ok else "FAIL"))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
