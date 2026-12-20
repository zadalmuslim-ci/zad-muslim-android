"""G182: موديول القياس (Macrobenchmark) متماسك ومربوط — مجلد بره أي بوابة = مجلد بيبلى.

العيب اللي البوابة اتولدت عشانه (2026-12-13، R27): `benchmark/` موديول مصدر كامل (build script +
ZadBenchmarks.kt) ومفيش بوابة واحدة بتقراه. `R27` بيدوّر في `gates.py` على أي بوابة بتذكر المسار،
فالموديول كان بيظهر «بره نطاق أي بوابة» — يعني بيفضل يتغيّر من غير ما حد يقيسه.

البوابة بتقيس التماسك، مش وجود الملف بس:
  ١. `settings.gradle.kts` بيعمل `include(":benchmark")`.
  ٢. `benchmark/build.gradle.kts` موجود وفيه `com.android.test` (موديول قياس، مش تطبيق تاني).
  ٣. فيه `@Test` واحد على الأقل في `benchmark/src` — موديول بلا قياس مش موديول قياس.
  ٤. `app/build.gradle.kts` فيه نوع بناء `benchmark` (اللي الـCI بيبنيه).
مفيش `benchmark/` خالص ⇒ N/A صريحة، مش PASS.
"""
import glob
import os
import re

REL = "benchmark"


def gate(root):
    bdir = os.path.join(root, REL)
    if not os.path.isdir(bdir):
        return None, "غير مقيسة: مفيش موديول %s/ في الشجرة" % REL
    problems = []

    def rd(p):
        try:
            return open(p, encoding="utf-8", errors="replace").read()
        except OSError:
            return ""

    settings = rd(os.path.join(root, "settings.gradle.kts"))
    if not re.search(r'include\(\s*":%s"' % REL, settings):
        problems.append('settings.gradle.kts مابيعملش include(":%s")' % REL)

    build = os.path.join(bdir, "build.gradle.kts")
    if not os.path.isfile(build):
        problems.append("%s/build.gradle.kts مش موجود" % REL)
    elif "com.android.test" not in rd(build):
        problems.append("%s/build.gradle.kts مش معلن com.android.test" % REL)

    tests = 0
    for p in glob.glob(os.path.join(bdir, "src", "**", "*.kt"), recursive=True):
        tests += len(re.findall(r"@Test\b", rd(p)))
    if tests == 0:
        problems.append("صفر @Test في %s/src — موديول بلا قياس" % REL)

    app = rd(os.path.join(root, "app", "build.gradle.kts"))
    if not re.search(r'create\(\s*"%s"\s*\)' % REL, app):
        problems.append('app/build.gradle.kts مافيهوش نوع بناء "%s"' % REL)

    if problems:
        return False, "موديول %s متماسكش: %s" % (REL, " · ".join(problems))
    return True, "موديول %s: include + com.android.test + %d @Test + نوع بناء في app" % (REL, tests)
