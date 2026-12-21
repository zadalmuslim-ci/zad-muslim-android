#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يكتب tools/TREE_MANIFEST.txt من الشجرة كما هي فعلًا.

TREE_MANIFEST.txt is the audit list of every file in the tree with its sha256, one line each:
    <sha256>  ./<path relative to the tree root>
It had no writer, so it drifted: the committed copy still listed files that were deleted months
of work ago (seven old adhan .opus names, gap252.pack, zadlib_*.pack, keys.bin, archive/fat/*).
A stale manifest is worse than no manifest, because it looks like evidence.

Scope: every file under --tree, minus build outputs and caches (--exclude to add, --keep-cache
to put them back). Sorted by path with a plain byte sort, so the output is stable across runs
and machines and a real change shows up as one changed line.

Usage:
    python3 tools/gen_tree_manifest.py                     # rewrite tools/TREE_MANIFEST.txt
    python3 tools/gen_tree_manifest.py --check             # exit 1 if the file is stale, write nothing
    python3 tools/gen_tree_manifest.py --tree DIR --out FILE
"""
import argparse, hashlib, os, sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
OUT = os.path.join(HERE, 'TREE_MANIFEST.txt')
# Build outputs and caches: they are regenerated, they change on every build, and they are not
# part of what a reviewer audits. The old copy listed .kotlin/errors/*.log, which is exactly the
# churn this list does not need.
# 2026-12-13 (قرار main): مخرجات الرن بتتستثنى من المانيفست، مش بس من الشجرة.
# `screens/` = صور + `buttons_jvm.csv` بيولّدهم هارنس الزراير في **كل** بناء. المانيفست غرضه
# يثبت إن **المصدر** ما اتغيرش؛ مخرج رن جوّه = سطر بيتغير كل بناء، وضجيج دائم يخلي المانيفست
# يتجاهل. الاستثناء هنا هو نفس المنطق اللي استثنى `build/` من الأول.
RUN_OUTPUT_DIRS = ('screens',)
DEFAULT_EXCLUDE = ('.git', '.gradle', '.kotlin', '.idea', 'build', '__pycache__') + RUN_OUTPUT_DIRS


def sha(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        for b in iter(lambda: f.read(1 << 20), b''):
            h.update(b)
    return h.hexdigest()


def walk(root, exclude):
    out = []
    for dp, dirs, files in os.walk(root):
        dirs[:] = sorted(d for d in dirs if d not in exclude)
        for f in files:
            # ‏`.git` في worktree ملف مش مجلد (مؤشر لـgitdir)، فبيدخل المانيفست ببصمة
            # بتختلف من نسخة لنسخة ⇒ G58 بتحمرّ في أي worktree وبتخضر في clone. الاستثناء بالاسم.
            if f == '.git':
                continue
            full = os.path.join(dp, f)
            if os.path.islink(full):
                continue
            rel = os.path.relpath(full, root).replace(os.sep, '/')
            out.append((rel, full))
    return out


def list_files(root, exclude):
    """ملفات الشجرة اللي **هتتشحن** — من git مش من القرص.

    العطل اللي ولّد الدالة (2026-12-12، مقاس في رن 48966366768): المانيفست كان بيتولد من `os.walk`،
    فملف رفض متروك (`*.rej`) **متجاهَل في git** دخل المانيفست ببصمته. الشجرة اللي الـCI بيشيك آوت
    مش فيها الملف ده ⇒ G58 حمرت بـ«2594 -> 2593 سطر»، والأسوأ: المانيفست كان بيوثّق ملفًا مش هيتشحن.
    `git status` النضيف مش دليل على شجرة نضيفة. المصدر بقى `git ls-files`: اللي متتبَّع بس،
    وده بالظبط اللي بيتشحن. لو المجلد مش مستودع git (شجرة الاختبار المصنوعة) بنرجع لـos.walk.
    """
    import subprocess
    try:
        top = subprocess.run(["git", "-C", root, "rev-parse", "--show-toplevel"],
                             capture_output=True, text=True, check=True).stdout.strip()
    except Exception:
        top = ""
    if not top:
        return walk(root, exclude)
    try:
        # 2026-12-13 (رجوع بعد قياس): جرّبت أضيف --others --exclude-standard عشان المانيفست
        # يشوف الملفات غير المتتبَّعة، فبقى الناتج نفسه قبل git add وبعده. بس ده كسر G58 في الـCI:
        # الخطوات اللي قبل الفحص في نفس الـjob بتولّد ملفات غير متتبَّعة (feature_registry.tsv
        # وأخواتها)، فدخلت المانيفست ⇒ STALE على الـrunner والمانيفست مطابق محليًا.
        # رجعنا لـgit ls-files (المتتبَّع بس): تعريف الشجرة = اللي بيتشحن، مش اللي على القرص.
        # والقاعدة بقت صريحة: ولّد المانيفست بعد git add.
        raw = subprocess.run(["git", "-C", top, "ls-files", "-z"],
                             capture_output=True, check=True).stdout.decode("utf-8", "replace")
    except Exception:
        return walk(root, exclude)
    pref = os.path.relpath(os.path.abspath(root), top).replace(os.sep, "/")
    if pref == ".":
        pref = ""
    out = []
    for rel in raw.split("\0"):
        if not rel:
            continue
        if pref:
            if not rel.startswith(pref + "/"):
                continue
            rel = rel[len(pref) + 1:]
        parts = rel.split("/")
        if any(p in exclude for p in parts[:-1]):
            continue
        full = os.path.join(root, rel)
        if os.path.islink(full) or not os.path.isfile(full):
            continue
        out.append((rel, full))
    out.sort()
    return out


def untracked(root, exclude, self_path=None):
    """ملفات على القرص ومش متتبَّعة في git — كانت بتتشال بصمت من المانيفست.

    `list_files` بيقرا `git ls-files` (المتتبَّع بس)، فملف untracked جوّه مجلد متتبَّع كان
    بيغيب من المانيفست و`--check` بيقول IN STEP على شجرة فيها أصل مشحون مش محسوب.
    (نفس صنف التغطية الكاذبة: أداة بتتحقق من اللي تعرفه بس.)

    بترجع مسارات نسبية للشجرة، من غير مجلدات `exclude` ومن غير المانيفست نفسه.
    """
    import subprocess
    try:
        top = subprocess.run(["git", "-C", root, "rev-parse", "--show-toplevel"],
                             capture_output=True, text=True, check=True).stdout.strip()
        raw = subprocess.run(["git", "-C", top, "ls-files", "--others", "--exclude-standard", "-z"],
                             capture_output=True, check=True).stdout.decode("utf-8", "replace")
    except Exception:
        return []
    root_abs = os.path.abspath(root)
    self_abs = os.path.abspath(self_path) if self_path else None
    out = []
    for rel in raw.split("\x00"):
        if not rel:
            continue
        full = os.path.abspath(os.path.join(top, rel))
        if not full.startswith(root_abs + os.sep):
            continue
        if self_abs and full == self_abs:
            continue
        trel = os.path.relpath(full, root_abs).replace(os.sep, "/")
        parts = trel.split("/")
        if any(p in exclude for p in parts[:-1]):
            continue
        out.append(trel)
    out.sort()
    return out


def render_cached(root, exclude, self_path=None, cache_path=None):
    """زي `render` بالحرف، بس البصمة بتتحسب **مرة واحدة لكل ملف** وتتخزن.

    2026-12-22 (عيب مقيس: G58 قعدت >115 ثانية لوحدها، والرن كله 36 دقيقة): `render` كان
    بيقرا كل ملف متتبَّع ويحسب sha256 من أول وجديد في كل رن. الشجرة فيها حزم وكوربس
    بمئات الميجابايت، فالقراءة كلها هي التكلفة، مش المنطق.

    المفتاح = المسار، والقيمة = [الحجم, mtime_ns, sha256]. لو الحجم وmtime زي ما هما،
    البصمة المخزّنة بتستخدم من غير قراءة الملف. أي تغيير في الحجم أو الوقت ⇒ البصمة
    بتتحسب من جديد ⇒ المقارنة بتفشل بالاسم زي الأول. **مفيش استثناء لأي ملف من الكشف.**

    الكاش بيتخزن **بره الشجرة** (جوّه `.git`) عشان ما يدخلش المانيفست نفسه.
    """
    import json
    self_abs = os.path.abspath(self_path) if self_path else None
    cache = {}
    if cache_path and os.path.isfile(cache_path):
        try:
            with open(cache_path, encoding='utf-8') as fh:
                cache = json.load(fh)
        except Exception:
            cache = {}
    new, rows, hashed = {}, [], 0
    for rel, full in list_files(root, exclude):
        if os.path.abspath(full) == self_abs:
            continue
        try:
            st = os.stat(full)
        except OSError:
            continue
        ent = cache.get(rel)
        if ent and ent[0] == st.st_size and ent[1] == st.st_mtime_ns:
            h = ent[2]
        else:
            h = sha(full)
            hashed += 1
        new[rel] = [st.st_size, st.st_mtime_ns, h]
        rows.append((rel, h))
    if cache_path:
        try:
            with open(cache_path, 'w', encoding='utf-8') as fh:
                json.dump(new, fh)
        except Exception:
            pass
    rows.sort()
    return ''.join('%s  ./%s\n' % (h, rel) for rel, h in rows)


def render(root, exclude, self_path=None):
    # The manifest is not a row in itself: its own hash would be the hash of the previous version,
    # so --check could never come back in step. Excluded, and said out loud here.
    self_abs = os.path.abspath(self_path) if self_path else None
    rows = [('%s' % rel, sha(full)) for rel, full in list_files(root, exclude)
            if os.path.abspath(full) != self_abs]
    rows.sort()
    return ''.join('%s  ./%s\n' % (h, rel) for rel, h in rows)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default=ROOT)
    ap.add_argument('--out', default=OUT)
    ap.add_argument('--check', action='store_true', help='compare only; write nothing')
    ap.add_argument('--exclude', action='append', default=[],
                    help='extra directory name to skip (repeatable)')
    ap.add_argument('--keep-cache', action='store_true', help='also list .gradle/.kotlin/.idea')
    a = ap.parse_args()
    exclude = set(DEFAULT_EXCLUDE) | set(a.exclude)
    if a.keep_cache:
        exclude -= {'.gradle', '.kotlin', '.idea'}
    body = render(os.path.abspath(a.tree), exclude, a.out)
    if a.check:
        try:
            cur = open(a.out, encoding='utf-8').read()
        except OSError:
            print('STALE: %s is missing' % a.out)
            return 1
        loose = untracked(os.path.abspath(a.tree), exclude, a.out)
        if cur == body and not loose:
            print('IN STEP: %s (%d lines) · untracked=0' % (a.out, body.count('\n')))
            return 0
        if loose:
            for rel in loose[:10]:
                print('  ? untracked ' + rel)
            print('FAIL: %d ملف على القرص ومش متتبَّع في git — مش في المانيفست ومش محسوب '
                  '(الملف اللي مش متتبَّع لازم يبان، مش يتشال)' % len(loose))
            return 1
        old = set(cur.split('\n'))
        new = set(body.split('\n'))
        for line in sorted(new - old)[:10]:
            print('  + ' + line)
        for line in sorted(old - new)[:10]:
            print('  - ' + line)
        print('STALE: %s (%d -> %d lines)' % (a.out, cur.count('\n'), body.count('\n')))
        return 1
    with open(a.out, 'w', encoding='utf-8') as f:
        f.write(body)
    print('WROTE %s (%d lines)' % (a.out, body.count('\n')))
    return 0


if __name__ == '__main__':
    sys.exit(main())
