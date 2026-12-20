# -*- coding: utf-8 -*-
"""اسم الملف في الشجرة ↔ اسمه جوه الـAPK.

AGP بيفك `*.gz` وقت التعبئة: ملف `assets/oi_search.idx.gz` في الشجرة بيوصل الـAPK باسم
`assets/oi_search.idx` — فالتثبيت (`Integrity.kt`) اللي بيسمّي `oi_search.idx.gz` بيدوّر على
مدخل **مش موجود**، والفهرس ما بيفتحش أبدًا (ده سبب موت البحث).
الحل (main، 2026-12-13): الملف في الشجرة يبقى `X.gz.gz` — AGP يفك طبقة واحدة، والـAPK يستقبل
`X.gz` بنفس البايتات اللي البصمة محسوبة عليها. والدوال دي بتخلّي البوابات تفهم الفرق.
"""
import os


def apk_name(tree_rel):
    """اسم المدخل جوه الـAPK لملف في الشجرة (`X.gz.gz` ⇒ `X.gz`، وأي حاجة تانية زي ما هي)."""
    r = tree_rel.replace(os.sep, "/")
    return r[:-3] if r.endswith(".gz.gz") else r


def tree_name(apk_rel):
    """مسار الشجرة المقابل لاسم في الـAPK (`X.gz` ⇒ `X.gz.gz`)."""
    r = apk_rel.replace(os.sep, "/")
    return r + ".gz" if r.endswith(".gz") else r


def resolve(assets_dir, apk_rel):
    """ملف الـAPK ده فين على القرص: بالاسم المباشر، وإلا بصيغة الشجرة. None لو مش موجود."""
    for cand in (apk_rel, tree_name(apk_rel)):
        p = os.path.join(assets_dir, cand)
        if os.path.isfile(p):
            return p
    return None
