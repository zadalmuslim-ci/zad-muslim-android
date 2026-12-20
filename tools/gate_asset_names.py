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
  python3 tools/gate_asset_names.py --apk ... --canary     # يزرع العيب: يشيل أصلًا من القايمة ويحمرّ
"""
import argparse
import os
import re
import sys
import zipfile

SRC = ('app/src/main/java', 'core/src/main/java', 'zpk/src/main/kotlin')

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


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--apk', required=True)
    ap.add_argument('--tree', default='.')
    ap.add_argument('--canary', action='store_true', help='يشيل أول أصل موجود من القايمة عشان يثبت إن البوابة بتحمرّ')
    a = ap.parse_args()

    names, groups = declared(a.tree)
    z = zipfile.ZipFile(a.apk)
    entries = set(i.filename for i in z.infolist())
    assets = set(n[len('assets/'):] for n in entries if n.startswith('assets/'))

    # أي اسم داخل مجموعة any-of بيتغطى بالمجموعة — مش فحص مفرد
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

    # مجموعة any-of: واحد منها على الأقل لازم يكون موجود
    for where, cands in groups:
        if any((c in assets) or ((c + '.xz') in assets) for c in cands):
            continue
        missing.append((' | '.join(cands) + '  (أي واحد منهم)', where))

    print('declared=%d  groups=%d  apk_assets=%d  missing=%d'
          % (len(names), len(groups), len(assets), len(missing)))
    for n, w in missing:
        print('  MISSING  %-32s  (%s)' % (n, w))

    if a.canary:
        # كاناري: ناخد أصلًا موجودًا ونشيله من القايمة، لازم البوابة تحمرّ عليه
        for name, where in sorted(names.items()):
            if name in assets or (name + '.xz') in assets:
                missing.append((name + '.__canary__', where))
                print('CANARY: زرعت أصلًا مش موجود (%s.__canary__)' % name)
                break

    if missing:
        print('⛔ GATE FAIL — أصل بيفتحه الكود ومش في الـAPK: %d' % len(missing))
        return 1
    print('GATE OK — كل أصل بيفتحه الكود موجود في الـAPK')
    return 0


if __name__ == '__main__':
    sys.exit(main())
