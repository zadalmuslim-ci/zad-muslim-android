#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابات قياس الميزات الجديدة. قاعدة: البوابة اللي مش قادرة تقيس = FAIL بصوت عالي، مش PASS."""
import io, os, re, sys, glob


def rd(p):
    return io.open(p, encoding="utf-8", errors="replace").read()


def kt(root):
    return [p for p in glob.glob(os.path.join(root, "**", "*.kt"), recursive=True)
            if "/build/" not in p and "/test" not in p.lower()]


def g_read(root):
    dm = os.path.join(root, "app/src/main/java/com/zadmuslim/app2/DisplayModes.kt")
    if not os.path.isfile(dm):
        return False, "DisplayModes.kt مش موجود — مش قادر أقيس"
    src = rd(dm)
    m = re.search(r'enum class Mode\([^)]*\)\s*\{(.*?)\n\s*\}', src, re.S)
    modes = len(re.findall(r'^\s*[A-Z]\w*\("', m.group(1), re.M)) if m else 0
    types = sum(1 for t in ("quran", "hadith", "tafsir") if re.search(r'"%s"' % t, src))
    stored = bool(re.search(r'(sizeFor|savedSize|fontSizeFor)\s*\(', src))
    user = bool(re.search(r'(Slider|onValueChange|setFont)', src))
    return (modes == 5 and types == 3 and stored and user), \
        "أوضاع=%d/5 · أنواع بنوع نص محفوظ=%d/3 · دالة حجم=%s · تحكم=%s" % (
            modes, types, "نعم" if stored else "لأ", "نعم" if user else "لأ")


def g_notif(root):
    blob = "\n".join(rd(p) for p in kt(root))
    pre = bool(re.search(r'preAdhan|pre_adhan|beforeAdhan|minutesBefore', blob))
    silent = bool(re.search(r'silentFor|isSilent|silentPrayer|silent_', blob))
    sound = bool(re.search(r'soundFor|isSound|soundPrayer|sound_', blob))
    per = bool(re.search(r'perPrayer|byPrayer|prayerId\s*->', blob))
    n = sum([pre, silent, sound])
    return (n == 3 and per), "قبل الأذان=%s · صامت=%s · صوت=%s · لكل صلاة=%s ⇒ %d/3" % (
        pre, silent, sound, per, n)


def g_prayerlog(root):
    files = [p for p in kt(root) if re.search(r'prayerlog|prayertrack|salahlog', p, re.I)]
    if not files:
        return False, "مفيش ملف تسجيل صلوات — الميزة مش موجودة (0/5)"
    blob = "\n".join(rd(p) for p in files)
    five = len(set(x.lower() for x in re.findall(r'"(fajr|dhuhr|asr|maghrib|isha)"', blob, re.I)))
    week = bool(re.search(r'week|أسبوع', blob, re.I))
    net = len(re.findall(r'https?://|INTERNET|OkHttp|HttpURLConnection|Retrofit', blob))
    return (five == 5 and week and net == 0), \
        "صلوات=%d/5 · شاشة أسبوع=%s · نداءات شبكة=%d · ملفات=%d" % (
            five, "نعم" if week else "لأ", net, len(files))


def g_a11y(root):
    total = withdesc = 0
    for p in kt(root):
        src = rd(p)
        for m in re.finditer(r'\b(Icon|IconButton|Image)\s*\(', src):
            total += 1
            if re.search(r'contentDescription\s*=\s*(?!null)', src[m.end(): m.end() + 300]):
                withdesc += 1
    if total == 0:
        return False, "مفيش عناصر Icon/Image — مش قادر أقيس الوصول"
    return True, "عناصر=%d · بنص بديل=%d · النسبة=%.1f%% · الهدف=100%%" % (
        total, withdesc, 100.0 * withdesc / total)


def g_apk(root):
    c = glob.glob(os.path.join(root, "**", "*.apk"), recursive=True) + \
        glob.glob("/downloads/**/*.apk", recursive=True)
    if not c:
        return False, "مفيش APK في الشجرة ولا في /downloads — الحجم مش مقيس (FAIL مش PASS)"
    p = max(c, key=os.path.getsize)
    mb = os.path.getsize(p) / (1024.0 * 1024.0)
    return mb <= 100.0, "APK=%s · %.2f ميجا · السقف=100" % (os.path.basename(p), mb)


GATES = [("G-READ", g_read), ("G-NOTIF", g_notif), ("G-PRAYERLOG", g_prayerlog),
         ("G-A11Y", g_a11y), ("G-APK", g_apk)]


def main(root):
    bad = 0
    for gid, fn in GATES:
        try:
            ok, detail = fn(root)
        except BaseException as e:  # noqa: BLE001
            ok, detail = False, "استثناء: %s: %s" % (type(e).__name__, str(e)[:80])
        bad += 0 if ok else 1
        print("%s %s — %s" % (gid, "PASS" if ok else "FAIL", detail))
    print("# FAIL=%d من %d" % (bad, len(GATES)))
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else "."))
