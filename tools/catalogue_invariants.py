#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""ثوابت الكتالوج — نفس اللي `ContentCycleSuite` بيقيسه (k035 · k059 · k060 · k061 · k075)، بأداة واحدة.

ليه الأداة دي موجودة: أربع تستات في `ContentCycleSuite` بتفشل على الشجرة، وكل واحد فيهم بيعرف
يقول «فيه فشل» وبس — من غير ما يسمّي الصف الغلط. الأداة دي بتقرا نفس `app/src/main/assets/oi_books.json`
بنفس القواعد، وبتطلّع اسم الصف ورقمه، فالإصلاح بيبقى على العين مش بالتخمين.

القواعد (مطابقة للتستات، مش أكتر):
  k035  اسم الكتاب ما فيهوش حرف لاتيني
  k059  `n` = عدد ملفات المجلدات `<key><NN>.lzma` الموجودة (مش عدد `files`)
  k060  كل ملف .js تحت vol/data و data لازم يكون له صف في الكتالوج
  k061  الملف الواحد ما يتكرّرش في أكتر من صف
  k075  اسم الكتاب ما فيهوش تطويل (U+0640) ولا مسافتين ورا بعض ولا محارف تحكّم

الاستخدام:
    python3 tools/catalogue_invariants.py --tree .            # تقرير + كود خروج 1 لو فيه مخالفة
    python3 tools/catalogue_invariants.py --tree . --selftest # كاناري: كل قاعدة لازم تمسك عطل مزروع
    python3 tools/catalogue_invariants.py --tree . --fix-names # يصلّح التطويل/المسافات/التحكّم ويكتب الملف
"""
import argparse
import glob
import json
import os
import re
import sys
import unicodedata

CATALOGUE = os.path.join('app', 'src', 'main', 'assets', 'oi_books.json')
ASSET_DIRS = (('vol', 'data'), ('data',))
LATIN = re.compile(r'[A-Za-z]')
HIJRI = 'هـ'  # هاء + تطويل: علامة السنة الهجرية المتعارف عليها، مسموحة
CONTROL = re.compile(r'[\u0000-\u001f\u007f\u00b6]')


def load(root):
    p = os.path.join(root, CATALOGUE)
    with open(p, encoding='utf-8') as f:
        return json.load(f), p


def js_files(root):
    """كل ملفات .js اللي التست بيلاقيها: listAssets("vol/data") + listAssets("data")."""
    assets = os.path.join(root, 'app', 'src', 'main', 'assets')
    out = []
    for parts in ASSET_DIRS:
        base = os.path.join(assets, *parts)
        if not os.path.isdir(base):
            continue
        for dp, _dn, fns in os.walk(base):
            for f in fns:
                if f.endswith('.js'):
                    rel = os.path.relpath(os.path.join(dp, f), assets).replace(os.sep, '/')
                    out.append(rel.removeprefix('vol/'))
    return sorted(out)


def rows(doc):
    return [r for r in (doc.get('books') or []) if isinstance(r, dict)]


def _source(root, rel):
    p = os.path.join(root, 'app', 'src', 'main', 'java', 'com', 'zadmuslim', 'app2', rel)
    return open(p, encoding='utf-8', errors='replace').read() if os.path.isfile(p) else ''


def pinned_paths(root):
    """مسارات .js المبصومة في Integrity.FILES — من المصدر، مش قائمة مكتوبة بالإيد."""
    return set(re.findall(r'"([^"]+\.js)"', _source(root, 'Integrity.kt')))


def reader_paths(root):
    """مسارات .js المسجّلة بالاسم في قارئ الحديث."""
    return set(re.findall(r'"(data/[^"]+\.js)"', _source(root, 'TakhrijIndex.kt')))


def base_part(f):
    return re.sub(r'__p[0-9]+(\.[a-z]+)$', r'\1', f)



def volume_files(root):
    """أسماء ملفات المجلدات الموجودة على القرص: `<key><NN>.lzma` تحت `vol/data/oi_lz`."""
    return set(os.path.basename(p) for p in
               glob.glob(os.path.join(root, 'app', 'src', 'main', 'assets', 'vol', 'data', 'oi_lz', '*.lzma')))


def volume_count(key, have):
    pat = re.compile('^' + re.escape(key) + r'[0-9]{2}\.lzma$')
    return sum(1 for f in have if pat.match(f))


def check(doc, root):
    """يرجّع dict: {rule: [offender...]} — فاضي = القاعدة سليمة."""
    out = {'k035': [], 'k059': [], 'k060': [], 'k061': [], 'k075': []}
    have = volume_files(root)
    refs = {}
    visible_refs = {}
    for r in rows(doc):
        key = r.get('key', '?')
        name = r.get('name') or ''
        if LATIN.search(name):
            out['k035'].append((key, name))
        if '\u0640' in name.replace(HIJRI, '') or '  ' in name or CONTROL.search(name):
            out['k075'].append((key, name))
        files = [str(f).strip() for f in (r.get('files') or []) if str(f).strip()]
        # k059 (٢٠٢٦-١٢-٢١، قرار main): `n` = عدد **ملفات المجلدات** `<key><NN>.lzma` الموجودة على القرص،
        # مش عدد `files`. السبب المقيس: `files` فيها خلط بين ملفات مجلدات وملفات بيانات مساعدة —
        # `tqrb` عنده ٣ ملفات رجال ومجلد واحد `tqrb01.lzma`، و`taht` ٦ ملفات تهذيب ومجلد واحد.
        # لو `n` اتحسب من `files`، التطبيق يوعد المستخدم بست مجلدات ويفتح واحد.
        # والخلط نفسه عيب تصميم مسجّل، مش متصلَّح هنا.
        if not (r.get('volume_of') or r.get('alias') or r.get('hidden') in (True, 'true')):
            vols = volume_count(key, have)
            if vols:
                n = r.get('n')
                if n != vols:
                    out['k059'].append((key, n, vols))
        hidden = r.get('hidden') in (True, 'true') or bool(r.get('alias'))
        for f in files:
            refs.setdefault(f, []).append(key)
            if not hidden:
                visible_refs.setdefault(f, []).append(key)
    for f, keys in sorted(visible_refs.items()):
        if len(keys) > 1:
            out['k061'].append((f, keys))
    catalogued = set(refs)
    pinned = pinned_paths(root)
    readers = reader_paths(root)
    for f in js_files(root):
        if f in catalogued:
            continue
        # 2026-12-21: الملف المبصوم اللي له قارئ مسمّى مش كتاب مكتبة — مجموعة الحديث طريقها
        # `Integrity.FILES` (البصمة) + `TakhrijIndex` (القارئ)، ومش صف كتالوج. القاعدة أضيق مش أوسع.
        if f in pinned and (f in readers or base_part(f) in readers):
            continue
        out['k060'].append(f)
    return out


def clean_name(name):
    s = name.replace(HIJRI, '\u0001').replace('\u0640', '').replace('\u0001', HIJRI)
    s = CONTROL.sub(' ', s)
    s = re.sub(r'\s{2,}', ' ', s).strip()
    return s


def fix_names(doc):
    """يصلّح الميكانيكي بس: تطويل · مسافتين · محارف تحكّم. الأسماء اللاتينية قرار مش تنظيف."""
    changed = []
    for r in rows(doc):
        old = r.get('name') or ''
        new = clean_name(old)
        if new != old:
            r['name'] = new
            changed.append((r.get('key', '?'), old, new))
    return changed


def fix_n(doc):
    changed = []
    for r in rows(doc):
        files = [str(f).strip() for f in (r.get('files') or []) if str(f).strip()]
        if files and r.get('n') != len(files):
            changed.append((r.get('key', '?'), r.get('n'), len(files)))
            r['n'] = len(files)
    return changed


def report(title, items, fmt=str):
    print('%s: %d' % (title, len(items)))
    for it in items[:20]:
        print('   ', fmt(it))
    if len(items) > 20:
        print('    … و%d كمان' % (len(items) - 20))


def selftest():
    """كل قاعدة لازم تمسك العطل المزروع، وما تمسكش الشجرة السليمة."""
    import tempfile
    ok = True
    good = {'books': [{'key': 'a', 'name': 'كتاب سليم', 'n': 1, 'files': ['data/x.js']}]}
    with tempfile.TemporaryDirectory() as d:
        os.makedirs(os.path.join(d, 'app', 'src', 'main', 'assets', 'data'))
        open(os.path.join(d, 'app', 'src', 'main', 'assets', 'data', 'x.js'), 'w').close()
        # k059 بقت تقيس عدد **ملفات المجلدات** على القرص، فالعطل المزروع لازم يكون ملف مجلد واحد
        # و`n=2` — مش `n` مقابل `files` زي القاعدة القديمة.
        os.makedirs(os.path.join(d, 'app', 'src', 'main', 'assets', 'vol', 'data', 'oi_lz'))
        open(os.path.join(d, 'app', 'src', 'main', 'assets', 'vol', 'data', 'oi_lz', 'c01.lzma'), 'w').close()
        res = check(good, d)
        if any(res.values()):
            print('CANARY FAIL: الشجرة السليمة اتمسكت:', res)
            ok = False

        cases = [
            ('k035', {'books': [{'key': 'b', 'name': 'صحيح البخاري — OpenITI', 'n': 1, 'files': ['data/x.js']}]}),
            ('k059', {'books': [{'key': 'c', 'name': 'كتاب', 'n': 2, 'files': ['data/x.js']}]}),
            ('k061', {'books': [{'key': 'd', 'name': 'كتاب', 'n': 1, 'files': ['data/x.js']},
                                {'key': 'e', 'name': 'كتاب تاني', 'n': 1, 'files': ['data/x.js']}]}),
            ('k075', {'books': [{'key': 'f', 'name': 'كتاب  مكرر', 'n': 1, 'files': ['data/x.js']}]}),
        ]
        for rule, doc in cases:
            res = check(doc, d)
            if not res[rule]:
                print('CANARY FAIL: %s ما مسكش العطل المزروع' % rule)
                ok = False
        # k060: ملف على القرص بلا صف
        open(os.path.join(d, 'app', 'src', 'main', 'assets', 'data', 'orphan.js'), 'w').close()
        res = check(good, d)
        if 'data/orphan.js' not in res['k060']:
            print('CANARY FAIL: k060 ما مسكش ملف يتيم')
            ok = False
    print('SELFTEST=' + ('OK' if ok else 'FAIL'))
    return ok


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--selftest', action='store_true')
    ap.add_argument('--fix-names', action='store_true')
    ap.add_argument('--fix-n', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        return 0 if selftest() else 1

    doc, path = load(a.tree)
    if a.fix_names or a.fix_n:
        changed = fix_names(doc) if a.fix_names else []
        for c in changed:
            print('NAME %s: %r → %r' % c)
        if a.fix_n:
            for c in fix_n(doc):
                print('N %s: %s → %s' % c)
        with open(path, 'w', encoding='utf-8') as f:
            json.dump(doc, f, ensure_ascii=False, separators=(',', ':'))
        print('WROTE', path)

    res = check(doc, a.tree)
    report('k035 اسم فيه لاتيني', res['k035'], lambda x: '%s  %s' % x)
    report('k059 n ≠ عدد ملفات المجلدات', res['k059'], lambda x: '%s  n=%s files=%s' % x)
    report('k060 ملف .js على القرص بلا صف', res['k060'])
    report('k061 ملف في أكتر من صف', res['k061'], lambda x: '%s  ← %s' % x)
    report('k075 اسم فيه تطويل/مسافتين/تحكّم', res['k075'], lambda x: '%s  %r' % x)
    bad = sum(len(v) for v in res.values())
    print('CATALOGUE_INVARIANTS=%s violations=%d rows=%d' % ('PASS' if bad == 0 else 'FAIL', bad, len(rows(doc))))
    return 0 if bad == 0 else 1


if __name__ == '__main__':
    sys.exit(main())
