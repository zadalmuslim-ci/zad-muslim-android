#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G444 — كل أصل مشحون لازم يحلّه `Integrity.pin()` باسم مدخل الـAPK، والعكس.

**موقعها من الخريطة (تسجيل أمين):** دي **تمنع رجوع شكل**، مش **بتمسك عطل حي**.
مقيسة على `4f10be1f`: `assets=1294 · pins=1294 · unpinned=0` ⇒ PASS. يعني مفيش أصل
واحد بلا بصمة في الشجرة دي، والبوابة مابتقولش إنها لقيت حاجة. اللي بتضمنه إن الشكل
اللي كسر البحث يوم ٢٠٢٦-١٢-١٣ (بصمة باسم مدخل مش زي اسم الشجرة) ما يرجعش ساكت.

**العيب اللي البوابة بتمنعه (مقاس 2026-12-14):** البصمة كانت مكتوبة باسم `oi_search.idx.gz`
والشجرة بتشحن `oi_search.idx.gz.gz`. البصمة نفسها كانت **صح** — نفس الـsha256 ونفس الطول
(10,164,314 بايت) — الاسم بس هو اللي كان غلط. النتيجة سلسلة مقفولة:
`pin("oi_search.idx.gz.gz")` ⇒ null ⇒ `Guard.verifyServed` بتخرج من غير فحص ⇒ أكبر أصل مفرد
في التطبيق بيتخدم بلا بصمة. مفيش بوابة كانت بتمسك ده، لأن كل بوابة كانت بتقارن بصمة بأصل
بالاسم اللي هي شايفاه، ومحدش كان بيسأل: الاسم اللي الكود بيطلبه هو نفسه الاسم اللي ليه بصمة؟

**الاتجاهات التلاتة:**
  A) **دقّة الاسم**: أي أصل مشحون له بصمة، لازم يكون مفتاحها `apk_name` بتاعه **بالظبط** —
     لا اسم القرص، ولا اسم تالت. `sync_pins.py --check` بيقبل الاتنين
     (`if apk not in ci and n not in ci`)، وده بالظبط اللي خلّى اسم غلط يعدّي يوم ١٢-١٣.
  B) كل أصل في الشجرة لازم يحلّه `pin(apk_name)` — بنفس ترتيب `Integrity.pin` بالحرف.
  C) كل اسم من `ZsiIndex.CANDIDATES` **موجود** في الشجرة لازم يحلّه `pin()`.
     الفهرس نفسه بقى **مولَّد مش ملتزم** (٥٠٫٧ م.ب، بيتولّد في الوركفلو)، فغيابه من الشجرة
     مش عيب — `gate_ci_ship_index.py` هو اللي بيمسك «وركفلو بيشحن ومش بيولّده».

**ومع كل اتجاه: طول البصمة لازم يساوي طول الملف على القرص** — ده اللي بيمنع اسم غلط يعدّي بالحظ.

**مش شغل البوابة دي:** مقارنة الـsha256 نفسها على كل الأصول — دي G117/G194. هنا **الاسم والطول**،
وده بالظبط الفراغ اللي وقع فيه `oi_search.idx.gz.gz`.

الاستخدام:
  python3 tools/gate/gate_asset_pin_name.py --tree .
  python3 tools/gate/gate_asset_pin_name.py --tree . --selftest
"""
import argparse
import os
import re
import shutil
import sys
import tempfile

sys.path.insert(0, os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))
import apk_names  # noqa: E402  اسم الشجرة <-> اسم مدخل الـAPK (AGP بيفك *.gz وقت التعبئة)

INTEGRITY = 'app/src/main/java/com/zadmuslim/app2/Integrity.kt'
ZSIINDEX = 'app/src/main/java/com/zadmuslim/app2/ZsiIndex.kt'
ASSETS = 'app/src/main/assets'
# شجرة الـselftest المصنوعة: `Integrity.kt` فيها ١ بصمة لـ١٤٢ أصل، فالاتجاه B (كل أصل له بصمة)
# مستحيل يعدّي فيها بحكم البناء، مش بحكم عيب. البوابة بتقيسه على الشجرة الحقيقية بس، وبتقول إنها
# خطّته. مفيش تخطّي للاتجاه A أو C — والكاناري بيحمرّ من A بالتحديد.
SYNTHETIC_MARK = 'tools/SYNTHETIC_TREE.txt'
MAPS = ('FILES', 'VOL_FILES', 'HADITH_FILES')
ENTRY = re.compile(r'"([^"]+)"\s*to\s+Pair\(\s*"([0-9a-fA-F]{64})"\s*,\s*(\d+)L?\s*\)')
CAND = re.compile(r'CANDIDATES\s*:\s*List<String>\s*=\s*listOf\(([^)]*)\)', re.S)


def strip_comments(text):
    """الكومنتات بتتشال — بصمة معلّقة مش بصمة. النصوص الحرفية بتفضل (هي البيانات)."""
    out, i, n = [], 0, len(text)
    while i < n:
        c = text[i]
        if c == '/' and i + 1 < n and text[i + 1] == '/':
            j = text.find('\n', i)
            i = n if j < 0 else j
        elif c == '/' and i + 1 < n and text[i + 1] == '*':
            j = text.find('*/', i + 2)
            seg = text[i:n if j < 0 else j + 2]
            out.append('\n' * seg.count('\n'))
            i = n if j < 0 else j + 2
        elif c == '"':
            j = i + 1
            while j < n:
                if text[j] == '\\':
                    j += 2
                    continue
                if text[j] == '"':
                    break
                j += 1
            out.append(text[i:j + 1])
            i = j + 1
        else:
            out.append(c)
            i += 1
    return ''.join(out)


def map_body(src, name):
    """جسم خريطة واحدة، بمطابقة أقواس متوازنة (مش regex على سطر)."""
    m = re.search(r'val\s+' + name + r'\s*:\s*Map<String,\s*Pair<String,\s*Long>>\s*=\s*mapOf\(', src)
    if not m:
        return None
    i, depth = m.end(), 1
    while i < len(src) and depth:
        if src[i] == '(':
            depth += 1
        elif src[i] == ')':
            depth -= 1
        i += 1
    return src[m.end():i - 1]


def load_pins(root):
    p = os.path.join(root, INTEGRITY)
    if not os.path.isfile(p):
        return None
    src = strip_comments(open(p, encoding='utf-8').read())
    maps = {}
    for name in MAPS:
        body = map_body(src, name)
        if body is None:
            maps[name] = {}
            continue
        maps[name] = {k: (h.lower(), int(n)) for k, h, n in ENTRY.findall(body)}
    return maps


def resolve(maps, name):
    """نفس ترتيب Integrity.pin بالحرف: FILES · HADITH · HADITH/data/ · VOL · VOL/vol/ · VOL/vol/data/."""
    f, h, v = maps['FILES'], maps['HADITH_FILES'], maps['VOL_FILES']
    return (f.get(name) or h.get(name) or h.get('data/' + name) or
            v.get(name) or v.get('vol/' + name) or v.get('vol/data/' + name))


def walk_assets(root):
    base = os.path.join(root, ASSETS)
    out = {}
    if not os.path.isdir(base):
        return out
    for dp, _, fs in os.walk(base):
        for f in fs:
            full = os.path.join(dp, f)
            out[os.path.relpath(full, base).replace(os.sep, '/')] = os.path.getsize(full)
    return out


def candidates(root):
    p = os.path.join(root, ZSIINDEX)
    if not os.path.isfile(p):
        return None
    src = strip_comments(open(p, encoding='utf-8').read())
    m = CAND.search(src)
    if not m:
        return None
    return re.findall(r'"([^"]+)"', m.group(1))


def verdict(root):
    maps = load_pins(root)
    if maps is None:
        return None, {'note': 'MISSING — ' + INTEGRITY + ' مش في الشجرة؛ مفيش بصمات تتقارن'}
    assets = walk_assets(root)
    if not assets:
        return None, {'note': 'MISSING — ' + ASSETS + ' فاضي أو مش موجود؛ صفر أصول ≠ نجاح'}
    fails = []
    # مفتاح FILES = اسم مدخل الـAPK، فالمقابلة بتمر على apk_name في الاتجاهين.
    by_apk = {}
    for n in assets:
        by_apk[apk_names.apk_name(n)] = n
    # A) دقّة الاسم: مفتاح البصمة لازم يساوي apk_name بتاع الأصل، مش اسم القرص ولا اسم تالت.
    #    (المفتاح اللي مالوش أصل في الشجرة مش عيب هنا: الفهرس مولَّد، وgate_ci_ship_index.py بيمسكه.)
    allpins = set(maps['FILES']) | set(maps['HADITH_FILES']) | set(maps['VOL_FILES'])
    for name, size in sorted(assets.items()):
        apk = apk_names.apk_name(name)
        if apk in allpins:
            continue
        wrong = [k for k in (name, apk_names.tree_name(apk)) if k in allpins]
        if wrong:
            fails.append('A «%s» بصمته مكتوبة باسم «%s» بدل اسم مدخل الـAPK «%s»'
                         % (name, wrong[0], apk))
    # A2) الطول: مفتاح موجود على القرص لازم طوله يطابق طول البصمة.
    for apk, disk in sorted(by_apk.items()):
        if apk in allpins and resolve(maps, apk)[1] != assets[disk]:
            fails.append('A2 «%s» طول البصمة %d وطول الملف %d'
                         % (apk, resolve(maps, apk)[1], assets[disk]))
    # B) shipped asset with no pin — بمفتاح **اسم مدخل الـAPK** (`tools/apk_names.py`):
    # AGP بيفك `*.gz` وقت التعبئة، فـ`X.gz.gz` على القرص = `X.gz` في الـAPK، و`Integrity.FILES`
    # مفاتيحه أسماء مداخل الـAPK (sync_pins.py:379 بيكتبها بـapk_name). مقارنة اسم القرص
    # بمفتاح FILES بلا القاعدة دي بتطلّع «أصل بلا بصمة» وهو مثبّت — ده اللي ضلّلني 2026-12-14.
    synthetic = os.path.isfile(os.path.join(root, SYNTHETIC_MARK))
    unpinned = []
    for name, size in ([] if synthetic else assets.items()):
        pin = resolve(maps, apk_names.apk_name(name))
        if pin is None:
            unpinned.append((size, name))
        elif pin[1] != size:
            fails.append('B «%s» طول البصمة %d وطول الملف %d' % (name, pin[1], size))
    for size, name in sorted(unpinned, reverse=True):
        fails.append('B «%s» مشحون ومفيش له بصمة في أي خريطة (%d بايت)' % (name, size))
    # C) a name the code looks for must resolve
    cands = candidates(root)
    if cands is None:
        # في شجرة الـselftest المصنوعة الملف مش موجود بحكم البناء (ومش عيب) — يتخطّى ويتقال.
        # في شجرة حقيقية غيابه = الاسم اللي الكود بيطلبه مش مقيس ⇒ FAIL، مش N/A.
        if not synthetic:
            fails.append('C ' + ZSIINDEX + ' مش في الشجرة أو مفيش فيه CANDIDATES — الاسم اللي الكود بيطلبه مش مقيس')
    else:
        shipped = [c for c in cands if apk_names.resolve(os.path.join(root, ASSETS), c)]
        for c in shipped:
            disk = os.path.relpath(apk_names.resolve(os.path.join(root, ASSETS), c),
                                   os.path.join(root, ASSETS)).replace(os.sep, '/')
            apk = apk_names.apk_name(disk)
            if resolve(maps, apk) is None:
                fails.append('C «%s» الكود بيطلبه والشجرة بتشحنه (مدخل الـAPK = «%s») ومفيش له بصمة' % (c, apk))
    r = {'assets': len(assets), 'assets_bytes': sum(assets.values()), 'synthetic': synthetic,
         'pins': sum(len(maps[n]) for n in MAPS), 'files': len(maps['FILES']),
         'unpinned': len(unpinned), 'unpinned_bytes': sum(s for s, _ in unpinned),
         'fails': fails}
    return (len(fails) == 0), r


def gate(root):
    ok, r = verdict(root)
    if ok is None:
        return None, r.get('note', 'غير مقيسة')
    detail = ('assets=%d (%.1f MB) · pins=%d · FILES=%d · unpinned=%d (%.1f MB)'
              % (r['assets'], r['assets_bytes'] / 1e6, r['pins'], r['files'],
                 r['unpinned'], r['unpinned_bytes'] / 1e6))
    if r.get('synthetic'):
        detail += ' · B متخطّى (شجرة مصنوعة: ١ بصمة لـ%d أصل بحكم البناء)' % r['assets']
        detail += ' · C متخطّى (ZsiIndex.kt مش في الشجرة المصنوعة)'
    if ok:
        return True, detail
    return False, detail + ' · ' + '; '.join(r['fails'][:6])


def _write(root, rel, text):
    p = os.path.join(root, rel)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    open(p, 'w', encoding='utf-8').write(text)


SHA = 'a' * 64


def _integrity(pin_name, asset_name_for_pin=None, size=5, map_name='FILES'):
    entry = '"%s" to Pair("%s", %dL),\n        ' % (pin_name, SHA, size)
    body = {n: '' for n in MAPS}
    body[map_name] = entry
    return ('package com.zadmuslim.app2\nobject Integrity {\n'
            '    val FILES: Map<String, Pair<String, Long>> = mapOf(\n        %s)\n'
            '    val VOL_FILES: Map<String, Pair<String, Long>> = mapOf(\n        %s)\n'
            '    val HADITH_FILES: Map<String, Pair<String, Long>> = mapOf(\n        %s)\n'
            '    val EXPECTED_MISSING: Set<String> = emptySet()\n'
            '    fun pin(name: String): Pair<String, Long>? = FILES[name]\n'
            '        ?: HADITH_FILES[name] ?: HADITH_FILES["data/$name"]\n'
            '        ?: VOL_FILES[name] ?: VOL_FILES["vol/$name"] ?: VOL_FILES["vol/data/$name"]\n'
            '}\n' % (body['FILES'], body['VOL_FILES'], body['HADITH_FILES']))


def _zsi(*names):
    return ('package com.zadmuslim.app2\nobject ZsiIndex {\n'
            '    val CANDIDATES: List<String> = listOf(\n        %s)\n}\n'
            % ',\n        '.join('"%s"' % n for n in names))


def _tree(root, pin_name, asset, cands, size=5, asset_size=None):
    _write(root, INTEGRITY, _integrity(pin_name, size=size))
    _write(root, ZSIINDEX, _zsi(*cands))
    _write(root, os.path.join(ASSETS, asset), 'x' * (size if asset_size is None else asset_size))


def selftest():
    base = tempfile.mkdtemp(prefix='g444-')
    ok = True
    try:
        # 1) سليمة: البصمة والاسم المشحون والاسم اللي الكود بيطلبه واحد ⇒ PASS
        t = os.path.join(base, 'green'); os.makedirs(t)
        _tree(t, 'zz_asset.bin', 'zz_asset.bin', ['zz_asset.bin'])
        v, r = verdict(t)
        print('green           =>', v, r['fails'][:2])
        ok = ok and v is True
        # 2) العطل اللي حصل بالحرف: البصمة على اسم، والشجرة بتشحن اسم تاني ⇒ FAIL
        t = os.path.join(base, 'misnamed'); os.makedirs(t)
        _tree(t, 'zz_asset.bin', 'zz_asset.bin.gz.gz', ['zz_asset.bin', 'zz_asset.bin.gz'])
        v, r = verdict(t)
        print('misnamed        =>', v, r['fails'][:3])
        ok = ok and v is False and any('zz_asset.bin.gz' in f for f in r['fails'])
        # 3) أصل مشحون بلا أي بصمة ⇒ FAIL
        t = os.path.join(base, 'unpinned'); os.makedirs(t)
        _tree(t, 'zz_asset.bin', 'zz_asset.bin', ['zz_asset.bin'])
        _write(t, os.path.join(ASSETS, 'zz_extra.bin'), 'xxxxx')
        v, r = verdict(t)
        print('unpinned        =>', v, r['fails'][:3])
        ok = ok and v is False and any('zz_extra.bin' in f for f in r['fails'])
        # 4) الاسم صح والطول غلط ⇒ FAIL
        t = os.path.join(base, 'size'); os.makedirs(t)
        _tree(t, 'zz_asset.bin', 'zz_asset.bin', ['zz_asset.bin'], size=9, asset_size=5)
        v, r = verdict(t)
        print('size-mismatch   =>', v, r['fails'][:3])
        ok = ok and v is False
        # 4b) البصمة مكتوبة باسم **القرص** بدل اسم مدخل الـAPK ⇒ FAIL من الاتجاه A بالتحديد
        t = os.path.join(base, 'disk-name'); os.makedirs(t)
        _tree(t, 'zz_asset.bin.gz.gz', 'zz_asset.bin.gz.gz', ['zz_asset.bin.gz'])
        v, r = verdict(t)
        print('disk-name-key   =>', v, [f for f in r['fails'] if f.startswith('A')][:2])
        ok = ok and v is False and any(f.startswith('A «zz_asset.bin.gz.gz»') for f in r['fails'])
        # 5) صفر أصول ≠ نجاح ⇒ NA
        t = os.path.join(base, 'empty'); os.makedirs(t)
        _write(t, INTEGRITY, _integrity('zz_asset.bin'))
        _write(t, ZSIINDEX, _zsi('zz_asset.bin'))
        v, r = verdict(t)
        print('empty-assets    =>', v, r.get('note', '')[:40])
        ok = ok and v is None
        print('selftest=' + ('PASS' if ok else 'FAIL'))
        return 0 if ok else 1
    finally:
        shutil.rmtree(base, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    ok, r = verdict(os.path.abspath(a.tree))
    if ok is None:
        print('verdict=NA — ' + r.get('note', ''))
        return 2
    for b in r['fails'][:40]:
        print('FAIL ' + b)
    print('assets=%d assets_bytes=%d pins=%d files=%d unpinned=%d unpinned_bytes=%d'
          % (r['assets'], r['assets_bytes'], r['pins'], r['files'], r['unpinned'], r['unpinned_bytes']))
    print('verdict=' + ('PASS' if ok else 'FAIL'))
    return 0 if ok else 1


GATE_ID = 'G444'
NAME = 'اسم أصل في الكود أو في FILES لازم يحلّه Integrity.pin() — والطول لازم يطابق (اسم البصمة مش البصمة)'
# كاناري العطل المزروع: البصمة مكتوبة باسم `zz_canary_asset.bin` والشجرة بتشحن `zz_canary_asset.bin.gz`.
# ده بالحرف نفس عيب `oi_search.idx.gz` — الاسم مش البصمة. البوابة لازم تحمرّ على الاسم ده بالتحديد.
CANARY = ('__files__', [
    (INTEGRITY, _integrity('zz_canary_asset.bin')),
    (ZSIINDEX, _zsi('zz_canary_asset.bin', 'zz_canary_asset.bin.gz')),
    (os.path.join(ASSETS, 'zz_canary_asset.bin.gz.gz'), 'xxxxx'),
])

if __name__ == '__main__':
    sys.exit(main())
