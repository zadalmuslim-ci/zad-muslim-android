# -*- coding: utf-8 -*-
"""حراس العيوب اللي كانت مقفولة بلا حماية (main، 2026-12-13).

«عيوب بتتقفل بلا حماية» = العيب بيرجع. كل دالة هنا بتحرس عيبًا واحدًا مقفولًا:
  · G204 `GATES-PATHS-APP` — بوابات الـCI لازم تسمع `app/**` كمان، مش `tools/**` بس.
  · G205 `D_FRAME_D09` — الأصل اللي اتشال (`mushaf/frame_d09_1332x2808.webp`) وكوده
    ما يرجعوش: أي إشارة في كود أو أصول = أحمر.
"""
import os
import re


def _walk(root, exts):
    for dirpath, dns, fns in os.walk(root):
        dns[:] = [d for d in dns if d not in (".git", "build", ".gradle", "__pycache__", "node_modules")]
        for fn in fns:
            if fn.endswith(exts):
                yield os.path.join(dirpath, fn)


# ------------------------------------------------ G204: مسارات بوابات الـCI
REQUIRED_PATHS = ("app/**", "core/**", "zpk/**", "app/src/main/assets/**")


def gates_paths_app(root):
    """`.github/workflows/gates.yml` لازم يسمع مجلدات التطبيق — كانت `tools/**` بس."""
    p = os.path.join(root, ".github", "workflows", "gates.yml")
    if not os.path.isfile(p):
        return None, "مفيش .github/workflows/gates.yml في الشجرة — غير مقيس"
    txt = open(p, encoding="utf-8").read()
    m = re.search(r"paths:\s*\n((?:\s*[-#].*\n|\s*\n)+)", txt)
    if not m:
        return False, "gates.yml بلا فلتر `paths:` — البوابات مش هتتنفّذ على أي تغيير"
    block = m.group(1)
    entries = re.findall(r"-\s*['\"]?([^'\"\s]+)['\"]?", block)
    missing = [r for r in REQUIRED_PATHS if r not in entries]
    if missing:
        return False, ("مسارات بوابات الـCI ناقصة %d: %s — الموجود: %s"
                       % (len(missing), ", ".join(missing), ", ".join(entries[:8])))
    return True, "مسارات=%d · كل المطلوب موجود (%s) · مدخلات مقيسة=%d" % (
        len(entries), ", ".join(REQUIRED_PATHS), len(entries))


# ------------------------------------------------ G205: الأصل المشال ما يرجعش
D09_ASSET = "frame_d09_1332x2808"
# البوابات وسجل العيب بيسموا النص ده بشكل مشروع (البوابة لازم تسمّي اللي بتحرسه).
# الحارس بيقيس **كود التطبيق والأصول** — مش ملفات الحرس نفسها.
D09_ALLOW = ("tools/",)


def frame_d09_absent(root):
    """الأصل والكود اللي بيستدعيه اتشالوا — أي رجوع = أحمر."""
    hits = []
    scanned = 0
    for f in _walk(root, (".kt", ".kts", ".xml", ".py", ".tsv", ".yml", ".json", ".js", ".webp", ".png")):
        rel = os.path.relpath(f, root).replace(os.sep, "/")
        if any(rel.startswith(a) or rel == a for a in D09_ALLOW):
            continue
        scanned += 1
        if D09_ASSET in rel:
            hits.append(rel + " (الأصل نفسه)")
            continue
        if not rel.endswith((".webp", ".png")):
            try:
                if D09_ASSET in open(f, encoding="utf-8", errors="ignore").read():
                    hits.append(rel)
            except Exception:
                pass
    if hits:
        return False, "%d إشارة للأصل المشال: %s" % (len(hits), ", ".join(hits[:6]))
    # 2026-12-13 (طلب main، R20): صفر ملف مفحوص = القياس مش حاصل. البوابة كانت بتقول PASS
    # على شجرة فاضية، و«بوابة بتعدّي على صفر مدخلات» مش بوابة.
    if scanned == 0:
        return False, "صفر ملف مفحوص — القياس مش حاصل (شجرة فاضية أو مسار غلط)"
    return True, "ملفات مفحوصة=%d · إشارات=%d · الأصل غايب" % (scanned, len(hits))
