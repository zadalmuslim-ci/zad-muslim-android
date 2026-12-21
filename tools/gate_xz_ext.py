#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_xz_ext.py — بوابة: قايمة الامتدادات المضغوطة في الأداة == قايمة القارئ في الكود.
G501 — XZ-EXT-PARITY

العيب اللي اتولدت منه (2026-12-13): `tools/xz_assets.py` بيضغط امتدادات (EXT) و`AssetIo.isText()`
في Kotlin بيحاول `.xz` لامتدادات. لو القايمتين اختلفوا، الملف بيتضغط ومحدش بيقراه — أو الكود
بيدوّر على `.xz` مش موجود. الفرق بين القايمتين مش بيبان في أي كومبايل ولا تست.

الاستخدام:
  python3 tools/gate_xz_ext.py [--tree .]
  python3 tools/gate_xz_ext.py --canary    # يزرع اختلافًا في الاتجاهين ويشترط إن البوابة تحمرّ

كود الخروج: ٠ = القايمتان متطابقتان (والكاناري مسك) · ١ = اختلاف أو كاناري فوّت.
"""
import argparse
import os
import re
import shutil
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
TOOL_REL = 'tools/xz_assets.py'
READER_REL = 'app/src/main/java/com/zadmuslim/app2/AssetIo.kt'


def tool_ext(tree):
    s = open(os.path.join(tree, TOOL_REL), encoding='utf-8').read()
    m = re.search(r'^EXT\s*=\s*\((.*?)\)', s, re.M | re.S)
    if not m:
        raise SystemExit('EXT مش موجود في xz_assets.py')
    return set(re.findall(r"'([^']+)'", m.group(1)))


def reader_ext(tree):
    s = open(os.path.join(tree, READER_REL), encoding='utf-8').read()
    i = s.find('private fun isText')
    if i < 0:
        raise SystemExit('isText مش موجود في AssetIo.kt')
    body = s[i:]
    body = body[:body.find('}')]
    return set(re.findall(r'endsWith\("(\.[^"]+)"\)', body))


def verdict(tree):
    """(ok, msg) — الدالة اللي الكاناري بيقيسها، مش نسخة تانية من المنطق."""
    try:
        t = tool_ext(tree)
        r = reader_ext(tree)
    except SystemExit as e:
        return False, str(e)
    if t != r:
        return False, ('القايمتان مختلفتان: tool-only=%s · reader-only=%s'
                       % (sorted(t - r), sorted(r - t)))
    return True, 'نفس القايمة في الاتجاهين (%d امتدادًا)' % len(t)


def canary():
    from canary_harness import run
    base = tempfile.mkdtemp(prefix='xz-ext-canary-')

    def tree(name, tool_set, reader_set):
        d = os.path.join(base, name)
        os.makedirs(os.path.join(d, 'tools'))
        os.makedirs(os.path.join(d, os.path.dirname(READER_REL)))
        open(os.path.join(d, TOOL_REL), 'w', encoding='utf-8').write(
            "EXT = (%s)\n" % ", ".join("'%s'" % e for e in tool_set))
        open(os.path.join(d, READER_REL), 'w', encoding='utf-8').write(
            "private fun isText(n: String): Boolean {\n    return %s\n}\n"
            % " || ".join('n.endsWith("%s")' % e for e in reader_set))
        return d

    same = tree('same', ['.js', '.json', '.txt'], ['.js', '.json', '.txt'])
    tool_only = tree('tool_only', ['.js', '.json', '.txt', '.tsv'], ['.js', '.json', '.txt'])
    reader_only = tree('reader_only', ['.js', '.json'], ['.js', '.json', '.txt'])
    try:
        return run('G501', [
            ("قايمتان متطابقتان ⇒ PASS", True, lambda: verdict(same)),
            ("امتداد في الأداة بس (ملف بيتضغط ومحدش بيقراه) ⇒ FAIL", False,
             lambda: verdict(tool_only)),
            ("امتداد في القارئ بس (الكود بيدوّر على .xz مش موجود) ⇒ FAIL", False,
             lambda: verdict(reader_only)),
        ])
    finally:
        shutil.rmtree(base, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--canary', action='store_true')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.canary or a.selftest:
        return canary()
    print('tool EXT   = %s' % sorted(tool_ext(a.tree)))
    print('reader EXT = %s' % sorted(reader_ext(a.tree)))
    ok, msg = verdict(a.tree)
    print(('GATE OK — ' if ok else '⛔ GATE FAIL — ') + msg)
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main())
