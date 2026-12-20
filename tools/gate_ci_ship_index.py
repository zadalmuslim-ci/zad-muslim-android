#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة: أي وركفلو بيبني `ship` أو `release` لازم يولّد `oi_search.idx.gz` قبله.

ليه (2026-12-14، مقيس): بناء ship في `fast-apk` وقع بـ
`1 of 1293 Integrity pins do not match`، والناقص `oi_search.idx.gz` (50,781,386 بايت) —
ملف مولَّد مش ملتزم. `deliver.yml` كان عنده نفس العيب، يعني خط التسليم الرسمي **عمره ما
كان قادر ينجح**. القاعدة اللي بتقيسها البوابة دي: الوركفلو اللي بيشحن لازم يبني مدخلاته.

الاستخدام:  python3 tools/gate_ci_ship_index.py [tree] [--canary]
الخروج: 0 لو كل وركفلو شحن بيولّد الفهرس · 1 لو فيه واحد لأ · 2 لو الوركفلوات مش مقروءة.
"""
import glob
import os
import re
import sys

SHIP = re.compile(r"assembleShip|assembleRelease|MODE=ship|\bTASK=\"\:app\:assembleShip")
INDEX = re.compile(r"search_index_build\.py|oi_search\.idx\.gz")


def workflows(root):
    return sorted(glob.glob(os.path.join(root, ".github", "workflows", "*.yml")))


def check(root):
    files = workflows(root)
    if not files:
        return False, "صفر وركفلو — مسار .github/workflows غلط أو فاضي", []
    shipy, ok, bad = 0, 0, []
    for f in files:
        try:
            s = open(f, encoding="utf-8").read()
        except OSError:
            continue
        # التعليقات بتذكر ship كتير؛ بنشيل سطور التعليق قبل الحكم.
        body = "\n".join(l for l in s.split("\n") if not l.lstrip().startswith("#"))
        if not SHIP.search(body):
            continue
        shipy += 1
        if INDEX.search(body):
            ok += 1
        else:
            bad.append(os.path.basename(f))
    if shipy == 0:
        return False, "صفر وركفلو بيبني ship — الفحص مش قايس حاجة (FAIL مش PASS)", []
    msg = "وركفلوات الشحن=%d · بتولّد الفهرس=%d · ناقصة=%s" % (shipy, ok, bad or "لا شيء")
    return (not bad), msg, bad


def canary():
    import tempfile
    import shutil
    root = tempfile.mkdtemp(prefix="gateship-")
    try:
        os.makedirs(os.path.join(root, ".github", "workflows"))
        w = os.path.join(root, ".github", "workflows")
        # (١) شحن بلا توليد ⇒ لازم تفشل
        open(os.path.join(w, "bad.yml"), "w").write("jobs:\n  a:\n    steps:\n      - run: gradle :app:assembleShip\n")
        ok1 = check(root)
        # (٢) شحن مع التوليد ⇒ لازم تعدّي (بنشيل الملف السيئ الأول، وإلا الفحص بيفضل صح)
        os.remove(os.path.join(w, "bad.yml"))
        open(os.path.join(w, "good.yml"), "w").write(
            "jobs:\n  a:\n    steps:\n      - run: python3 tools/search_index_build.py --tree .\n      - run: gradle :app:assembleShip\n")
        ok2 = check(root)
        # (٣) صفر وركفلو شحن ⇒ لازم تفشل
        os.remove(os.path.join(w, "good.yml"))
        open(os.path.join(w, "plain.yml"), "w").write("jobs:\n  a:\n    steps:\n      - run: echo hi\n")
        ok3 = check(root)
        print("  شحن بلا توليد: %s — %s" % ("FAIL (المطلوب)" if not ok1[0] else "PASS (غلط!)", ok1[1]))
        print("  شحن مع توليد: %s — %s" % ("PASS" if ok2[0] else "FAIL (غلط!)", ok2[1]))
        print("  صفر شحن:      %s — %s" % ("FAIL (المطلوب)" if not ok3[0] else "PASS (غلط!)", ok3[1]))
        return ok1[0] is False and ok2[0] is True and ok3[0] is False
    finally:
        shutil.rmtree(root, ignore_errors=True)


def main(argv):
    if "--canary" in argv:
        good = canary()
        print("CANARY %s" % ("PASS" if good else "FAIL"))
        return 0 if good else 1
    root = next((a for a in argv if not a.startswith("-")), ".")
    ok, msg, _ = check(root)
    print("GATE CI-SHIP-INDEX: %s — %s" % ("OK" if ok else "FAIL", msg))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
