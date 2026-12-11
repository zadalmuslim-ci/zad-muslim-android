#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""visual_heal — المصلح البصري: يشوف فرق الشاشة، يحاول يفسّره، ويقول سبب عربي واضح لو فشل.

G82 بتقارن المرجع بالرسم. لما تلاقي فرق، البوابة بتنادي هنا بدل ما ترمي «FAIL» جاف:
 ١. مرجع ناقص          → «الشاشة X ليها رسم ومفيش مرجع»
 ٢. رسم ناقص           → «المرجع موجود والتست مرسمش الشاشة»
 ٣. فرق جوه منطقة متحركة معرّفة في tools/GOLDEN_MASKS.tsv → يعدّي بملاحظة (الساعة/العدّاد مش ثابتة)
 ٤. فرق بره المناطق    → يفشل، ويكتب صورة الفرق + سبب بالمقاس والمربع

مفيش «تسامح تلقائي» هنا: المنطقة المتحركة لازم تكون مكتوبة بالاسم في الملف، مش مستنتجة.
"""
import os
import pngdiff


def _masks(root, screen):
    """(x0,y0,x1,y1) للمناطق المتحركة المعلنة للشاشة دي."""
    p = os.path.join(root, "tools", "GOLDEN_MASKS.tsv")
    if not os.path.isfile(p):
        return []
    out = []
    for line in open(p, encoding="utf-8"):
        line = line.strip()
        if not line or line.startswith("#") or line.startswith("screen\t"):
            continue
        f = line.split("\t")
        if f[0] != screen or len(f) < 2:
            continue
        try:
            x0, y0, x1, y1 = [int(v) for v in f[1].split(",")]
        except Exception:
            continue
        out.append((x0, y0, x1, y1))
    return out


def _inside(box, masks):
    x0, y0, x1, y1 = box
    for mx0, my0, mx1, my1 in masks:
        if x0 >= mx0 and y0 >= my0 and x1 <= mx1 and y1 <= my1:
            return True
    return False


def diagnose(root, screen, ref, ren, tol=2):
    """قاموس: ok · reason · diff · فرق · نسبة · مربع"""
    d = {"ok": False, "reason": "", "diff": None, "فرق": 0, "نسبة": 0.0, "مربع": None}
    if not os.path.isfile(ref):
        d["reason"] = "الشاشة %s ليها رسم ومفيش مرجع محفوظ — «%s» مش موجود" % (screen, os.path.basename(ref))
        return d
    if not os.path.isfile(ren):
        d["reason"] = ("المرجع «%s» موجود والتست مرسمش الشاشة — المرجع بيقيس نفسه. "
                       "شغّل :app:testDebugUnitTest --tests '*Golden*'" % os.path.basename(ref))
        return d
    r = pngdiff.compare(ref, ren, tol)
    d["فرق"] = r["مختلف"]
    d["نسبة"] = r["نسبة"]
    d["مربع"] = r["مربع"]
    if r.get("السبب"):
        d["reason"] = "الشاشة %s: %s" % (screen, r["السبب"])
        return d
    if r["مختلف"] == 0:
        d["ok"] = True
        d["reason"] = "مطابق"
        return d
    masks = _masks(root, screen)
    if masks and _inside(r["مربع"], masks):
        d["ok"] = True
        d["reason"] = ("الفرق كله (%d بكسل · مربع %s) جوه منطقة متحركة معلنة للشاشة %s — مش عيب تخطيط"
                       % (r["مختلف"], r["مربع"], screen))
        return d
    outdir = os.path.join(root, "app", "build", "visual")
    os.makedirs(outdir, exist_ok=True)
    d["diff"] = pngdiff.diff_image(ref, ren, os.path.join(outdir, "diff_%s.png" % screen), tol)
    d["reason"] = ("الشاشة %s اتغيرت بصريًا: %d بكسل مختلف (%.2f%% من الشاشة) · أقصى فرق قناة %d/255"
                   " · المربع المتأثر %s · صورة الفرق: app/build/visual/diff_%s.png"
                   % (screen, r["مختلف"], r["نسبة"] * 100, r["أقصى_فرق"], r["مربع"], screen))
    return d


def heal(root, screen, ref, ren, tol=2):
    """نفس diagnose، بس بتحاول تصلح اللي يتصلح لوحده: تعيد الرسم لو الرسم أقدم من الكود."""
    d = diagnose(root, screen, ref, ren, tol)
    if d["ok"]:
        return d
    if os.path.isfile(ren):
        newest = 0
        for base, _dirs, files in os.walk(os.path.join(root, "app", "src", "main")):
            for f in files:
                if f.endswith(".kt"):
                    newest = max(newest, os.path.getmtime(os.path.join(base, f)))
        if newest > os.path.getmtime(ren):
            d["reason"] += " · الرسم أقدم من آخر تعديل في الكود — التست محتاج يعيد الرسم"
    return d


if __name__ == "__main__":
    import sys
    if len(sys.argv) < 5:
        print("الاستعمال: visual_heal.py <root> <screen> <ref> <render> [tol]")
        sys.exit(2)
    r = heal(sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4],
             int(sys.argv[5]) if len(sys.argv) > 5 else 2)
    print(("OK " if r["ok"] else "FAIL ") + r["reason"])
    sys.exit(0 if r["ok"] else 1)
