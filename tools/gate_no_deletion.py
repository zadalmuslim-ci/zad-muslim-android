#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G187 — ممنوع حذف ملف محتوى من غير سطر مقابل في سجل الحذف.

ليه: «ممنوع الحذف» كانت قاعدة في الكلام. البوابة دي بتخليها مفروضة.
المقاس 2026-12-13: `28e43636` شال `data/oi_lz/risala.lzma` من الحزمة — الحذف كان بأمر محمد،
بس مفيش حاجة كانت هتمنع حذف تاني بلا أمر لو حد عمل `git rm`.

القاعدة: كل ملف بيمسحه الكوميت (حالة `D` في `git diff`) ومساره محتوى — `.pack` · `assets/` ·
`oi_*.json` · `data/**` · `LICENSES.txt` · `content_manifest.txt` — لازم يكون مذكور في
`tools/REMOVED.tsv` أو `tools/REMOVED_PATHS.tsv`. غير كده FAIL بأسماء الملفات.

محتاج تاريخ: `HEAD^` لازم يكون موجود (`fetch-depth: 2` على الأقل). لو مش موجود ⇒ N/A «مش مقيس»، مش PASS.

    python3 tools/gate_no_deletion.py <tree>
"""
import os
import re
import subprocess
import sys

CONTENT = re.compile(r"(\.pack$|^app/src/main/assets/|^app/src/main/assets/data/|^tools/MANIFEST_ALL\.tsv$"
                     r"|oi_[a-z_]*\.json$|oi_index\.js$|LICENSES\.txt$|content_manifest\.txt$)")
LOGS = ["tools/REMOVED.tsv", "tools/REMOVED_PATHS.tsv"]


def _git(root, *args):
    return subprocess.run(["git", "-C", root] + list(args), capture_output=True, text=True)


def G187(root):
    if _git(root, "rev-parse", "--verify", "HEAD^").returncode != 0:
        return None, "مفيش HEAD^ (clone سطحي) — مش مقيس (N/A مش PASS)"
    d = _git(root, "diff", "--name-status", "HEAD^", "HEAD")
    if d.returncode != 0:
        return None, "git diff فشل: " + d.stderr.strip()[:120]
    # 2026-12-13 (main): الپاس الصح = **diff مقروء وفيه صفر حذف**. أما diff غايب/فاضي فمفيش
    # كوميت يتقاس ⇒ None. الپاس على «صفر مدخل» هو نفس صنف «بوابة بتحمي من غير ما تقيس».
    if not d.stdout.strip():
        return None, "الـdiff فاضي (صفر تغيير) — مفيش كوميت يتقاس"
    deleted = []
    for line in d.stdout.splitlines():
        parts = line.split("\t")
        if len(parts) >= 2 and parts[0].startswith("D"):
            p = parts[-1].strip()
            if CONTENT.search(p):
                deleted.append(p)
    if not deleted:
        return True, "صفر حذف لملف محتوى في هذا الكوميت"
    logged = ""
    for rel in LOGS:
        f = os.path.join(root, rel)
        if os.path.isfile(f):
            logged += open(f, encoding="utf-8", errors="replace").read()
    unlogged = [p for p in deleted if os.path.basename(p) not in logged and p not in logged]
    if unlogged:
        return False, "حذف محتوى بلا سطر في REMOVED.tsv: " + " · ".join(unlogged[:5])
    return True, "حذف %d ملف محتوى، كلهم مسجّلين في سجل الحذف" % len(deleted)


if __name__ == "__main__":
    print(G187(sys.argv[1] if len(sys.argv) > 1 else "."))
