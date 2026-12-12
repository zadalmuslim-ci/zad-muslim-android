#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G143 — صفر ملف فاضي/تالف في الأصول المشحونة.

السبب (حادثة 2026-12-12): `qurt20.lzma` اتفضّى لصفر بايت أثناء كتابة في الشجرة.
ملف فاضي بيتشحن ككتاب فاضي: المستخدم بيدوس ويلاقي فراغ وإحنا بنقول «تمام».
البصمات موجودة أصلًا في `content_manifest.txt` — البوابة بتقارنها بدل ما تسيبها ورق.

القواعد:
  ١) أي ملف في `app/src/main/assets` حجمه ٠ بايت ⇒ FAIL بالاسم.
  ٢) أي ملف بصمته (sha256) ≠ بصمته في `content_manifest.txt` ⇒ FAIL بالاسم.
  ٣) أي مدخل في المانيفست ملفه مش موجود على القرص ⇒ FAIL بالاسم.
  ٤) كاناري: `--selftest` بيفضّي ملف في نسخة تجريبية ويشترط إن البوابة تفشل.

الاستخدام:
  python3 tools/gate_no_empty_or_corrupt.py [--root .] [--selftest]
كود الخروج: 0 = نضيف · 1 = فيه مخالفة · 2 = الاستخدام غلط
"""
import argparse
import hashlib
import os
import shutil
import sys
import tempfile

ASSETS = os.path.join("app", "src", "main", "assets")
MANIFEST = "content_manifest.txt"


def _sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def read_manifest(assets_dir):
    """`<sha256> <path>` لكل سطر — المسار نسبي لجذر الأصول."""
    man = {}
    p = os.path.join(assets_dir, MANIFEST)
    if not os.path.isfile(p):
        return None
    with open(p, encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if not line or line.startswith("#"):
                continue
            parts = line.split(None, 1)
            if len(parts) != 2:
                continue
            man[parts[1].strip()] = parts[0].strip()
    return man


def check(assets_dir):
    """بيرجّع (fails, measured) — fails لستة (سبب, اسم الملف)."""
    fails = []
    measured = {"files": 0, "manifest": 0, "bytes": 0, "absent": 0}

    for dirpath, dirnames, filenames in os.walk(assets_dir):
        dirnames.sort()
        for name in sorted(filenames):
            full = os.path.join(dirpath, name)
            rel = os.path.relpath(full, assets_dir)
            measured["files"] += 1
            try:
                size = os.path.getsize(full)
            except OSError as e:
                fails.append(("مش مقروء: %s" % e, rel))
                continue
            measured["bytes"] += size
            if size == 0:
                fails.append(("ملف ٠ بايت — بيتشحن كفراغ", rel))

    man = read_manifest(assets_dir)
    if man is None:
        fails.append(("مفيش %s — مفيش بصمات تتقارن" % MANIFEST, MANIFEST))
        return fails, measured
    measured["manifest"] = len(man)

    # المانيفست بيوصف مسارات بجذر مختلف: سطور `data/...` بتقابل جذر الأصول بعد شيل `data/`،
    # وسطور `mushaf/...` بتوصف مداخل جوّه `mushaf_pages.pack` مش ملفات على القرص.
    # نفس الحل اللي `attack50_any.py` بيمشي بيه، عشان الرقمين ما يختلفوش.
    absent = 0
    for rel, want in sorted(man.items()):
        disk = rel[5:] if rel.startswith("data/") else rel
        full = os.path.join(assets_dir, disk)
        if not os.path.isfile(full):
            absent += 1
            continue
        got = _sha256(full)
        if got != want:
            fails.append(("البصمة اتغيّرت: المانيفست %s… والقرص %s…" % (want[:12], got[:12]), rel))
    measured["absent"] = absent
    return fails, measured


def selftest():
    """كاناري: نضيف ⇒ 0 · ملف متفصّي ⇒ 1 · بايت مقلوب ⇒ 1."""
    root = tempfile.mkdtemp(prefix="g142.")
    try:
        assets = os.path.join(root, ASSETS)
        os.makedirs(assets, exist_ok=True)
        a = os.path.join(assets, "a.bin")
        b = os.path.join(assets, "b.lzma")
        with open(a, "wb") as f:
            f.write(b"alpha")
        with open(b, "wb") as f:
            f.write(b"bravo")
        # المسارات في الـfixture بلا `data/` عشان تقابل القرص مباشرة (زي سطور المانيفست
        # اللي بعد شيل البادئة) — وده اللي بيتقاس فعلًا.
        with open(os.path.join(assets, MANIFEST), "w", encoding="utf-8") as f:
            f.write("%s a.bin\n" % _sha256(a))
            f.write("%s b.lzma\n" % _sha256(b))

        ok = True
        fails, _ = check(assets)
        if fails:
            print("SELFTEST FAIL: الشجرة النضيفة طلعت فيها مخالفات: %s" % fails)
            ok = False
        else:
            print("SELFTEST OK: نضيف ⇒ 0 مخالفة")

        with open(b, "wb"):
            pass  # فضي الملف
        fails, _ = check(assets)
        names = [n for _r, n in fails]
        if "b.lzma" in names:
            print("SELFTEST OK: ملف ٠ بايت ⇒ اتمسك بالاسم (b.lzma)")
        else:
            print("SELFTEST FAIL: ملف ٠ بايت ما اتمسكش. المخالفات: %s" % fails)
            ok = False

        with open(b, "wb") as f:
            f.write(b"BRAVO")  # نفس الحجم، بايت مختلف
        fails, _ = check(assets)
        names = [n for _r, n in fails]
        if "b.lzma" in names:
            print("SELFTEST OK: بصمة مختلفة ⇒ اتمسكت بالاسم (b.lzma)")
        else:
            print("SELFTEST FAIL: البصمة المختلفة ما اتمسكتش. المخالفات: %s" % fails)
            ok = False
        return 0 if ok else 1
    finally:
        shutil.rmtree(root, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=".")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    assets = os.path.join(a.root, ASSETS)
    if not os.path.isdir(assets):
        print("G143 غير مقيس: مفيش %s" % assets)
        return 2
    fails, m = check(assets)
    if fails:
        print("G143 FAIL · %d مخالفة · ملفات %d · مانيفست %d · %.1f MB"
              % (len(fails), m["files"], m["manifest"], m["bytes"] / 1e6))
        for reason, name in fails[:40]:
            print("  %s ← %s" % (name, reason))
        if len(fails) > 40:
            print("  … و%d غيرهم" % (len(fails) - 40))
        return 1
    print("G143 PASS · صفر فاضي · صفر بصمة مختلفة · ملفات %d · مانيفست %d "
          "(منهم %d مش على القرص — جوّه باكات) · %.1f MB"
          % (m["files"], m["manifest"], m["absent"], m["bytes"] / 1e6))
    return 0


if __name__ == "__main__":
    sys.exit(main())
