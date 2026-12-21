#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G188 — adhan-java (MIT) داخل الخدمة: التبعية معلنة ومرخّصة، والجار المثبّت هو نفسه اللي على
Maven Central، والمواقيت اللي بيحسبها مطابقة للهيئة المصرية العامة للمساحة (esa.gov.eg) في حدود دقيقتين.

**ليه البوابة دي:** المطلوب «محرك مواقيت أوفلاين بلا سيرفر» بديل/موازي لبورت PrayTimes في `PrayerCalc`.
محرك تاني من غير بوابة بيبقى ملف سايب في الشجرة؛ وبوابات كتير في الريبو بتقيس وجود الملف مش نتيجة الحساب.
البوابة دي بتشغّل **المكتبة نفسها** (مش إعادة تنفيذ للخوارزمية) على جدول الهيئة المنشور، وبتفشل لو:

  · التبعية مش معلنة في `core/build.gradle.kts` برقم مثبّت
  · مفيش سطر رخصة في `tools/LIB_LICENSES.tsv` (MIT + رابط اتأكدت منه)
  · جار `tools/m2repo/…/adhan-1.2.1.jar` مش موجود أو بصمته غير `JAR_SHA`
  · أي مدينة/صلاة فرقها عن الهيئة > ٢ دقيقة وليست في `tools/adhan_esa_exceptions.tsv`
  · سطر استثناء بقى **مش** فوق العتبة (استثناء بايت = بوابة اتعوّدت على التسامح)
  · سطر استثناء بلا إزاحة خط طول مرجعية ≥ ٠٫١° (يعني الفرق مش فرق مرجع مدينة)

المرجع: `tools/adhan_esa_reference.tsv` — ٧٧ مدينة من جدول الهيئة ليوم ٢٠٢٦-١٢-١٣، مربوطة بالاسم
الحرفي بإحداثيات `app/src/main/assets/cities.js` نفسها (٧٨ في الجدول، واحدة اسمها مش في التطبيق فاتسابت).

**حدود مقيسة مش مخفية:** (١) يوم واحد (شتوي) — صفحة الهيئة بتنشر يومها بس والتحكم في التاريخ postback،
فاليوم الصيفي «مش مقيس» هنا. (٢) المكتبة بتقرّب كل وقت للدقيقة الكاملة، والهيئة بتنشر دقايق مقصوصة،
ففي ±١ دقيقة ضجيج تقريب داخل الرقم نفسه. (٣) المقارنة على طريقة الحساب المصرية (19.5/17.5، ظل ١).

    python3 tools/gate/gate_adhan_java.py <tree> [--selftest|--canary]
"""
import hashlib
import os
import re
import shutil
import subprocess
import sys
import tempfile

GID = "G188"
NAME = "adhan-java (MIT): التبعية + الرخصة + بصمة الجار + مطابقة الهيئة المصرية ≤ ٢ دقيقة"

VERSION = "1.2.1"
GROUP_ARTIFACT = "com.batoulapps.adhan:adhan"
JAR_REL = "tools/m2repo/com/batoulapps/adhan/adhan/1.2.1/adhan-1.2.1.jar"
# بصمة الجار اللي نزّلته من Maven Central (repo1.maven.org) — لا تُحدَّث إلا بتنزيل جديد وقياس جديد.
JAR_SHA = "eba99a3d6a3ab47cd6a622bdece60fff75aaf02f801b54bdb9d3b6edd867bdd8"
REF_REL = "tools/adhan_esa_reference.tsv"
EXC_REL = "tools/adhan_esa_exceptions.tsv"
HARNESS_REL = "tools/adhan_esa_harness.java"
BUILD_REL = "core/build.gradle.kts"
LIC_REL = "tools/LIB_LICENSES.tsv"
TOL_MIN = 2.0
TOL_EPS = 0.05          # الضجيج التقريبي: المكتبة بتقرّب للدقيقة، والهيئة بتقصّ
MIN_IMPLIED_DLNG = 0.1  # تحت كده الفرق مش فرق مرجع مدينة، وبيبقى عيب حقيقي


def _sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def _read_ref(root):
    p = os.path.join(root, REF_REL)
    if not os.path.isfile(p):
        return None, "المرجع مش موجود: " + REF_REL
    rows = []
    for line in open(p, encoding="utf-8"):
        c = line.rstrip("\n").split("\t")
        if len(c) < 10 or c[0].startswith("#") or c[0] == "city":
            continue
        for t in c[4:10]:
            if not re.fullmatch(r"\d{1,2}:\d{2}", t):
                return None, "وقت مش بصيغة HH:MM في المرجع: %r" % (line[:60],)
        rows.append(c)
    if not rows:
        return None, "المرجع فاضي — صفر صف = صفر قياس"
    return rows, ""


def _read_exc(root):
    p = os.path.join(root, EXC_REL)
    if not os.path.isfile(p):
        return [], "ملف الاستثناءات مش موجود (%s) — بيتقرا كصفر استثناء" % EXC_REL
    out = []
    for line in open(p, encoding="utf-8"):
        c = line.rstrip("\n").split("\t")
        if len(c) < 5 or c[0].startswith("#") or c[0] == "engine":
            continue
        try:
            out.append((c[0], c[1], c[2], float(c[3]), float(c[4])))
        except ValueError:
            continue
    return out, ""


def _run_harness(root, tz=7200):
    jar = os.path.join(root, JAR_REL)
    harness = os.path.join(root, HARNESS_REL)
    ref = os.path.join(root, REF_REL)
    for p in (jar, harness, ref):
        if not os.path.isfile(p):
            return None, "ملف ناقص للقياس: " + p
    java = shutil.which("java")
    if not java:
        return None, "N/A — مفيش java على المسار، والقياس بيشغّل المكتبة نفسها (مش بديل)"
    try:
        r = subprocess.run([java, "-cp", jar, harness, ref, str(tz)],
                           capture_output=True, timeout=180)
    except subprocess.TimeoutExpired:
        return None, "الهانرس ما خلصش في ١٨٠ ثانية"
    if r.returncode != 0:
        return None, "الهانرس فشل (%d): %s" % (r.returncode, r.stderr.decode("utf-8", "replace")[:300])
    rows = []
    for line in r.stdout.decode("utf-8", "replace").splitlines():
        c = line.split("\t")
        if len(c) != 5 or c[0] == "city":
            continue
        rows.append((c[0], c[1], float(c[4])))
    if not rows:
        return None, "الهانرس طلع صفر صف — مفيش قياس"
    return rows, ""


def run(root):
    # (١) التبعية معلنة برقم مثبّت
    bp = os.path.join(root, BUILD_REL)
    if not os.path.isfile(bp):
        return None, "N/A — %s مش في الشجرة (الشجرة المصنوعة بلا موديول core)، فمفيش حاجة تتقاس" % BUILD_REL
    build = open(bp, encoding="utf-8").read()
    if not re.search(r'"%s:%s"' % (re.escape(GROUP_ARTIFACT), re.escape(VERSION)), build):
        return False, "التبعية %s:%s مش معلنة في %s" % (GROUP_ARTIFACT, VERSION, BUILD_REL)

    # (٢) سطر الرخصة
    lp = os.path.join(root, LIC_REL)
    lic_ok = False
    if os.path.isfile(lp):
        for line in open(lp, encoding="utf-8"):
            c = line.rstrip("\n").split("\t")
            if len(c) >= 7 and c[0] == GROUP_ARTIFACT and "MIT" in c[2] and any(x.startswith("http") for x in c[6:]):
                lic_ok = True
                break
    if not lic_ok:
        return False, "مفيش سطر رخصة MIT برابط تحقق لـ%s في %s" % (GROUP_ARTIFACT, LIC_REL)

    # (٣) بصمة الجار
    jp = os.path.join(root, JAR_REL)
    if not os.path.isfile(jp):
        return False, "الجار مش موجود: " + JAR_REL
    got = _sha256(jp)
    if got != JAR_SHA:
        return False, "بصمة الجار غير المثبتة: %s ≠ %s" % (got[:12], JAR_SHA[:12])

    # (٤) المرجع والاستثناءات
    ref, why = _read_ref(root)
    if ref is None:
        return False, why
    exc, exc_note = _read_exc(root)

    # (٥) القياس الفعلي
    got_rows, why = _run_harness(root)
    if got_rows is None:
        return None, why
    per = {(c, p): d for c, p, d in got_rows}
    missing = [(c[0], k) for c in ref for k in ("fajr", "shurouq", "dhuhr", "asr", "maghrib", "isha")
               if (c[0], k) not in per]
    if missing:
        return False, "الهانرس ما حسبش %d صف (مثال %s)" % (len(missing), missing[0])

    declared = {(e[1], e[2]) for e in exc if e[0] == "adhanjava"}
    over = [(c, p, d) for (c, p), d in per.items() if abs(d) > TOL_MIN + TOL_EPS]
    bad = sorted([x for x in over if (x[0], x[1]) not in declared], key=lambda x: -abs(x[2]))
    if bad:
        return False, "فرق > %.1f دقيقة في %d صف مش مستثنى: %s" % (
            TOL_MIN, len(bad), " · ".join("%s/%s %+.1f" % (c, p, d) for c, p, d in bad[:6]))

    stale = [e for e in exc if e[0] == "adhanjava" and abs(per.get((e[1], e[2]), 99)) <= TOL_MIN + TOL_EPS]
    if stale:
        return False, "استثناء بايت (الفرق بقى داخل العتبة): %s" % (
            " · ".join("%s/%s" % (e[1], e[2]) for e in stale))
    thin = [e for e in exc if e[0] == "adhanjava" and e[4] < MIN_IMPLIED_DLNG]
    if thin:
        return False, "استثناء بإزاحة مرجعية < %.1f° (يبقى عيب حقيقي مش فرق مرجع): %s" % (
            MIN_IMPLIED_DLNG, " · ".join("%s/%s" % (e[1], e[2]) for e in thin))

    mx = max(per.items(), key=lambda kv: abs(kv[1]))
    declared_pt = sum(1 for e in exc if e[0] == "praytimes")
    return True, ("مدن=%d · صلوات=%.0f · صفوف=%d · أقصى فرق=%.2f دقيقة (%s/%s) · فوق العتبة=%d "
                  "· استثناءات adhanjava=%d (متحقَّق منها) · استثناءات praytimes=%d (موثّقة، بتتقاس في AdhanJavaParityTest)"
                  % (len(ref), len(ref) * 6.0 / len(ref) * 0 + 6, len(per), abs(mx[1]), mx[0][0], mx[0][1],
                     len(over), len(declared), declared_pt))


def gate(root):
    return run(root)


def _selftest():
    """كاناري: (١) شجرة سليمة ⇒ PASS (٢) صف مرجع مزحلق ٥ دقايق ⇒ FAIL بالاسم (٣) تبعية مشالة ⇒ FAIL."""
    here = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    base = tempfile.mkdtemp()
    tree = os.path.join(base, "t")
    os.makedirs(tree)
    for rel in (JAR_REL, REF_REL, EXC_REL, HARNESS_REL, BUILD_REL, LIC_REL):
        dst = os.path.join(tree, rel)
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        shutil.copy2(os.path.join(here, rel), dst)
    verdicts = []

    ok, msg = run(tree)
    verdicts.append(("شجرة سليمة", ok, msg))
    print("== حالة ١ (سليمة): %s — %s" % ("PASS" if ok else "FAIL", msg))

    # (٢) زحلقة صف واحد ٥ دقايق في المرجع
    ref = os.path.join(tree, REF_REL)
    orig = open(ref, encoding="utf-8").read()
    lines = orig.splitlines()
    for i, line in enumerate(lines):
        c = line.split("\t")
        if len(c) >= 10 and not c[0].startswith("#") and c[0] != "city":
            hh, mm = c[6].split(":")
            c[6] = "%d:%02d" % ((int(hh) * 60 + int(mm) + 5) // 60, (int(hh) * 60 + int(mm) + 5) % 60)
            lines[i] = "\t".join(c)
            break
    open(ref, "w", encoding="utf-8").write("\n".join(lines) + "\n")
    ok2, msg2 = run(tree)
    print("== حالة ٢ (صف مزحلق +٥ دقايق): %s — %s" % ("PASS" if ok2 else "FAIL", msg2))
    open(ref, "w", encoding="utf-8").write(orig)

    # (٣) التبعية مشالة من ملف البناء
    bp = os.path.join(tree, BUILD_REL)
    b = open(bp, encoding="utf-8").read()
    open(bp, "w", encoding="utf-8").write(re.sub(r'.*batoulapps.*\n', '', b))
    ok3, msg3 = run(tree)
    print("== حالة ٣ (تبعية مشالة): %s — %s" % ("PASS" if ok3 else "FAIL", msg3))

    good = (ok is True) and (ok2 is False) and (ok3 is False)
    print("verdict=%s" % ("PASS" if good else "FAIL"))
    shutil.rmtree(base, ignore_errors=True)
    return 0 if good else 1


if __name__ == "__main__":
    if "--selftest" in sys.argv or "--canary" in sys.argv:
        sys.exit(_selftest())
    root = sys.argv[1] if len(sys.argv) > 1 else "."
    res, msg = run(root)
    print("%s %s — %s" % (GID, {True: "PASS", False: "FAIL", None: "N/A"}[res], msg))
    sys.exit(0 if res is True else 2)
