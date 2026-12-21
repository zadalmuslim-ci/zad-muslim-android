#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_asset_names.py — بوابة: **كل أصل بيفتحه الكود موجود فعلًا في الـAPK المبني**.
G500 — ASSET-NAMES

العيب اللي اتولدت منه (2026-12-13): الـAPK المسلَّم كان فيه `assets/oi_search.idx` **خام**،
والكود (`ZsiIndex.ASSET`) بيفتح `oi_search.idx.gz` ⇒ فهرس البحث ميت في النسخة المسلَّمة،
و٧ ميجا بايت خام محمولة بلا قارئ. ولا بوابة كانت بتقارن **اسم الأصل اللي الكود بيفتحه**
بالأسماء اللي الـAPK جوّه فعلًا: البوابات كلها كانت بتسأل «الملف موجود؟» على اسم واحد ثابت.

الفحص:
  ١) بيجمع أسماء الأصول من الكود: `const val ASSET/ASSET_NAME = "..."`، و`AssetIo.open(<ctx>, "...")`،
     و`loader("...")` / `assetBytesLoader` بالحرف.
  ٢) بيقرا مدخلات الـAPK.
  ٣) بيفشل لو أصل مش موجود — بالاسم، لا صامت ولا تحذير.

الاستخدام:
  python3 tools/gate_asset_names.py --apk out/zad-ship.apk [--tree .]
  python3 tools/gate_asset_names.py --canary     # APK مصنوع: كل عطل لازم يتمسك

كود الخروج: ٠ = كل أصل موجود (والكاناري مسك) · ١ = أصل ناقص أو كاناري فوّت.

2026-12-21: الكاناري القديم كان بيضيف اسمًا وهميًا في قايمة الناقص بإيده وبيحمرّ — يعني كان
بيثبت إن السكربت بيعرف يطبع FAIL، مش إنه بيمسك أصلًا ناقصًا حقيقيًا في APK.
"""
import argparse
import os
import re
import shutil
import sys
import tempfile
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = ('app/src/main/java', 'core/src/main/java', 'zpk/src/main/kotlin')
GID = 'G500'

RE_CONST = re.compile(r'const\s+val\s+(?:ASSET|ASSET_NAME|ASSET_PATH)\s*=\s*"([^"]+)"')
RE_AIO = re.compile(r'AssetIo\.open\(\s*[A-Za-z_][A-Za-z0-9_.]*\s*,\s*"([^"]+)"')
RE_LOADER = re.compile(r'(?:loader|assetBytesLoader|assetLoader)\(\s*"([^"]+)"')
RE_GROUP = re.compile(r'val\s+\w*CANDIDATES\s*=\s*listOf\(([^)]*)\)')


def kotlin_sources(tree):
    for root in SRC:
        base = os.path.join(tree, root)
        for r, d, fs in os.walk(base):
            for x in fs:
                if x.endswith('.kt'):
                    yield os.path.join(r, x)


def declared(tree):
    """يرجّع (أسماء مفردة, مجموعات any-of)."""
    found = {}
    groups = []
    for p in kotlin_sources(tree):
        s = open(p, encoding='utf-8', errors='ignore').read()
        for rx in (RE_CONST, RE_AIO, RE_LOADER):
            for m in rx.finditer(s):
                name = m.group(1)
                if '/' in name or '.' in name:      # مسار أصل، مش اسم ملف محلي
                    found.setdefault(name, os.path.relpath(p, tree))
        for m in RE_GROUP.finditer(s):
            names = re.findall(r'"([^"]+)"', m.group(1))
            if names:
                groups.append((os.path.relpath(p, tree), names))
    return found, groups


def missing_assets(apk, tree):
    """قايمة (اسم, مصدره) لكل أصل بيفتحه الكود ومش في الـAPK. فاضية = PASS."""
    names, groups = declared(tree)
    z = zipfile.ZipFile(apk)
    entries = set(i.filename for i in z.infolist())
    assets = set(n[len('assets/'):] for n in entries if n.startswith('assets/'))

    grouped = set()
    for _w, cands in groups:
        grouped.update(cands)

    missing = []
    for name, where in sorted(names.items()):
        if name in grouped:
            continue
        if name in assets or (name + '.xz') in assets:
            continue
        missing.append((name, where))

    for where, cands in groups:
        if any((c in assets) or ((c + '.xz') in assets) for c in cands):
            continue
        missing.append((' | '.join(cands) + '  (أي واحد منهم)', where))
    return missing, len(names), len(groups), len(assets)


def canary():
    """APK مصنوع + كود مصنوع: اسم موجود ⇒ PASS، اسم ناقص ⇒ FAIL، مجموعة any-of ⇒ بحسابها."""
    from canary_harness import run
    base = tempfile.mkdtemp(prefix='asset-names-canary-')

    def mk(name, kt, apk_assets):
        d = os.path.join(base, name)
        src = os.path.join(d, 'app/src/main/java/com/zadmuslim/app2')
        os.makedirs(src)
        open(os.path.join(src, 'Zsi.kt'), 'w', encoding='utf-8').write(kt)
        apk = os.path.join(d, 'app.apk')
        with zipfile.ZipFile(apk, 'w') as z:
            for a in apk_assets:
                z.writestr('assets/' + a, b'x')
        return apk, d

    def verdict(pair):
        apk, tree = pair
        missing, n, g, na = missing_assets(apk, tree)
        return (not missing), 'declared=%d groups=%d apk_assets=%d missing=%s' % (
            n, g, na, [m[0] for m in missing])

    kt_plain = 'const val ASSET = "data/index.js"\n'
    kt_group = ('const val ASSET = "data/index.js"\n'
                'val XCANDIDATES = listOf("data/a.js", "data/b.js")\n')
    try:
        return run(GID, [
            ("كل أصل معلن موجود في الـAPK ⇒ PASS", True,
             lambda: verdict(mk('ok', kt_plain, ['data/index.js']))),
            ("اسم بيفتحه الكود ومش في الـAPK ⇒ FAIL", False,
             lambda: verdict(mk('miss', kt_plain, ['data/other.js']))),
            ("أصل مضغوط .xz يغطي الاسم ⇒ PASS", True,
             lambda: verdict(mk('xz', kt_plain, ['data/index.js.xz']))),
            ("مجموعة any-of فيها واحد موجود ⇒ PASS", True,
             lambda: verdict(mk('grp_ok', kt_group, ['data/index.js', 'data/b.js']))),
            ("مجموعة any-of كلها غايبة ⇒ FAIL", False,
             lambda: verdict(mk('grp_bad', kt_group, ['data/index.js', 'data/c.js']))),
        ])
    finally:
        shutil.rmtree(base, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--apk')
    ap.add_argument('--tree', default='.')
    ap.add_argument('--canary', action='store_true')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.canary or a.selftest:
        print('== كاناري %s' % GID)
        return canary()
    if not a.apk:
        print('⛔ GATE FAIL — لازم --apk (أو --canary)')
        return 1
    missing, n, g, na = missing_assets(a.apk, a.tree)
    print('declared=%d  groups=%d  apk_assets=%d  missing=%d' % (n, g, na, len(missing)))
    for nm, w in missing:
        print('  MISSING  %-32s  (%s)' % (nm, w))
    if missing:
        print('⛔ GATE FAIL — أصل بيفتحه الكود ومش في الـAPK: %d' % len(missing))
        return 1
    print('GATE OK — كل أصل بيفتحه الكود موجود في الـAPK')
    return 0


if __name__ == '__main__':
    sys.exit(main())
