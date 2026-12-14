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
    # 2026-12-14 (main، عطل مقيس): الكتابة كانت بتكمّل مهما كان، فملف untracked بيتشال من
    # المانيفست بصمت. السبب الحقيقي: `render` بيقرا `git ls-files` (المتتبّع بس)، فأي ملف
    # لسه ما اتعملهش `git add` ما بيدخلش. القاعدة كانت مكتوبة في كومنت فوق («ولّد المانيفست
    # بعد git add») — والقاعدة المكتوبة في كومنت مش بوابة. دي بقت بوابة.
    tree = os.path.abspath(a.tree)
    loose = untracked(tree, exclude, a.out)
    if loose:
        for rel in loose[:20]:
            print('  ? UNTRACKED ' + rel)
        print('UNTracked: %d ملف على القرص ومش متتبّع في git — اعمل git add الأول، '
              'وإلا المانيفست هيسيبهم بره. متكتبتش حاجة.' % len(loose))
        return 1
    with open(a.out, 'w', encoding='utf-8') as f:
        f.write(body)
    # واقرا اللي كتبته، متثقش إنك كتبت صح.
    # 2026-12-14: الغلطة اللي ولّدت الحارس ده — كتب المانيفست قبل `git add` وقال 3694 سطر،
    # والملف اللي اتضاف في نفس الكوميت ما دخلش، وG58 بقت حمرا على integ10.
    src = sorted(rel for rel, full in list_files(tree, exclude)
                 if os.path.abspath(full) != os.path.abspath(a.out))
    got = []
    with open(a.out, encoding='utf-8') as f:
        for line in f:
            if '  ./' in line:
                got.append(line.split('  ./', 1)[1].rstrip('\n'))
    got.sort()
    if got != src:
        missing = sorted(set(src) - set(got))[:20]
        extra = sorted(set(got) - set(src))[:20]
        for rel in missing:
            print('  - ناقص من المانيفست ' + rel)
        for rel in extra:
            print('  + زايد في المانيفست ' + rel)
        print('MANIFEST_VERIFY FAIL: المصدر %d مسار · المكتوب %d سطر · ناقص %d · زايد %d'
              % (len(src), len(got), len(set(src) - set(got)), len(set(got) - set(src))))
        return 1
    print('WROTE %s (%d lines) · MANIFEST_VERIFY OK المصدر=%d المكتوب=%d'
          % (a.out, body.count('\n'), len(src), len(got)))
    return 0


if __name__ == '__main__':
    sys.exit(main())
