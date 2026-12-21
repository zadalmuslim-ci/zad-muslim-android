#!/usr/bin/env python3
"""قياس التقويمات الأربعة على كود الشجرة نفسه، وتسجيل النتيجة في tools/calendar_ref.json.

usage: calendar_ref.py <tree>
       (بيحتاج kotlinc + java؛ لو مش موجودين بيقول «غير مقيس» وبيخرج بـ٢ من غير ما يكتب ملف)

بوابة G58 في tools/gates.py بتحرس الملف الناتج: بصمات الملفات لازم تطابق، وكل عدّاد لازم يكون كامل.
يعني أي تعديل في كود التقويم بيفشّل البوابة لحد ما القياس يتعاد.
"""
import sys, os, re, json, glob, shutil, hashlib, tempfile, subprocess, datetime

WATCH = ["Coptic.kt", "Egyptian.kt", "Hieroglyphs.kt", "Data.kt", "hijri.js"]

def find_file(root, name):
    """ملف واحد بالظبط حتى لو الشجرة فيها سيملينكات (`src/app` -> `app`): التكرار بالـrealpath."""
    hits = []
    for p in glob.glob(os.path.join(root, "**", name), recursive=True):
        q = p.replace("\\", "/")
        if "/build/" in q or "/test" in q.lower():
            continue
        hits.append(p)
    uniq = {}
    for p in hits:   # المسار الحقيقي بيكسب: مش بنسجّل مسار جوّه سيملينك لو الأصلي موجود
        rp = os.path.realpath(p)
        best = uniq.get(rp)
        if best is None or (os.path.realpath(best) != best, len(best)) > (rp != p, len(p)):
            uniq[rp] = p
    return sorted(uniq.values())[0] if uniq else None

def sha(p):
    return hashlib.sha256(open(p, "rb").read()).hexdigest()

def tool(name, extra=()):
    for cand in list(extra) + [shutil.which(name)]:
        if cand and os.path.exists(cand):
            return cand
    return None

def main():
    root = os.path.abspath(sys.argv[1] if len(sys.argv) > 1 else ".")
    kotlinc = tool("kotlinc", [os.environ.get("ZAD_KOTLINC", "")])
    java = tool("java", [os.path.join(os.environ.get("JAVA_HOME", ""), "bin", "java")])
    if not kotlinc or not java:
        print("غير مقيس: محتاج kotlinc و java (عيّن ZAD_KOTLINC و JAVA_HOME)")
        return 2
    core = os.path.join(root, "core", "src", "main", "kotlin")
    hiero = find_file(root, "Hieroglyphs.kt")
    harness = os.path.join(os.path.dirname(os.path.abspath(__file__)), "calendar_ref", "CalendarRef.kt")
    canary = "--canary" in sys.argv[1:]
    if canary:
        # 2026-12-21 (أمر main): اختبار سالب. الهارنس لازم يمسك العيب الحقيقى بعد التصليح.
        # بناخد نسخة من الهارنس ونرجّع قاعدة الكبيسة القديمة (٤ == 0 بدل ٣)، ونشترط إنها تحمر.
        src = open(harness, encoding="utf-8").read()
        # 2026-12-21 (قياس): القاعدة الصح بقت `% 4 == 0`؛ الكانارى بيرجّع الغلط `% 4 == 3`.
        flipped = src.replace("% 4 == 0", "% 4 == 3")
        if flipped == src:
            print("CALENDAR_CANARY BROKEN — مفيش سطر بيستخدم قاعدة الكبيسة")
            return 1
        cdir = tempfile.mkdtemp()
        harness = os.path.join(cdir, "CalendarRef.kt")
        open(harness, "w", encoding="utf-8").write(flipped)
    for p in (core, hiero, harness):
        if not p or not os.path.exists(p):
            print("غير مقيس: مش لاقي " + str(p))
            return 2
    out = tempfile.mkdtemp()
    try:
        # 2026-12-21: core بقى بيعتمد على adhan-java (com.batoulapps.adhan) من tools/m2repo —
        # من غير الجار ده kotlinc بيفشل على AdhanJavaTimes.kt (Coordinates/DateComponents).
        jars = []
        for d, _, fs in os.walk(os.path.join(root, "tools", "m2repo")):
            jars += [os.path.join(d, f) for f in fs if f.endswith(".jar")]
        cmd = [kotlinc, "-nowarn", "-d", out]
        if jars:
            cmd += ["-classpath", os.pathsep.join(sorted(jars))]
        cmd += [core, hiero, harness]
        cp = subprocess.run(cmd, capture_output=True, text=True)
        if cp.returncode != 0:
            print("فشل الكومبايل:\n" + (cp.stderr or cp.stdout)[-3000:])
            return 1
        stdlib = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(kotlinc))), "lib", "kotlin-stdlib.jar")
        run = subprocess.run([java, "-cp", out + os.pathsep + stdlib, "CalendarRefKt", root],
                             capture_output=True, text=True)
        if run.returncode != 0:
            print("فشل التشغيل:\n" + (run.stderr or run.stdout)[-3000:])
            return 1
    finally:
        shutil.rmtree(out, ignore_errors=True)

    counts = {}
    for m in re.finditer(r"^(\w+) ok=(\d+) bad=(\d+)$", run.stdout, re.M):
        counts[m.group(1)] = {"ok": int(m.group(2)), "bad": int(m.group(3))}
    need = ["HIJRI", "COPTIC_THOUT", "COPTIC_XMAS", "COPTIC_RT", "EGYPT_YEARLEN", "EGYPT_RT", "HIERO"]
    missing = [n for n in need if n not in counts]
    if missing:
        print("غير مقيس: العدادات دي ما طلعتش: " + ", ".join(missing) + "\n" + run.stdout[-1500:])
        return 1

    files = {}
    for name in WATCH:
        p = find_file(root, name)
        if p:
            files[name] = {"path": os.path.relpath(p, root).replace("\\", "/"), "sha256": sha(p)}
    doc = {"measured_at": datetime.date.today().isoformat(),
           "counts": counts,
           "files": files,
           "harness": "tools/calendar_ref/CalendarRef.kt"}
    dest = os.path.join(root, "tools", "calendar_ref.json")
    open(dest, "w", encoding="utf-8").write(json.dumps(doc, ensure_ascii=False, indent=1) + "\n")
    bad = {k: v for k, v in counts.items() if v["bad"]}
    for k in need:
        print("%-14s %d/%d" % (k, counts[k]["ok"], counts[k]["ok"] + counts[k]["bad"]))
    if canary:
        # الاختبار السالب: الهارنس بالعيب المفروض يرجع bad > 0. غير كده يبقى أعمى.
        if bad:
            print("CALENDAR_CANARY ok — الهارنس بالعيب القديم رجّع bad: " + str(sorted(bad)))
            return 0
        print("CALENDAR_CANARY BROKEN — الهارنس مامسكش العيب، يبقى مش بيقيس حاجة")
        return 1
    print("# " + ("مقيس وكله سليم" if not bad else "فيه عدّاد فيه فشل: " + str(bad)))
    return 0 if not bad else 1

if __name__ == "__main__":
    sys.exit(main())
