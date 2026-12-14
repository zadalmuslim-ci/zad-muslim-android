#!/usr/bin/env python3
"""Release gate: every shipped asset has a pin, and every pin has a shipped asset.

Two maps are checked, because the tree ships two kinds of content:
  Integrity.FILES      files at the root of app/src/main/assets
  Integrity.VOL_FILES  files under app/src/main/assets/vol, keyed relative to vol/

Plus Integrity.EXPECTED_MISSING: names this tree pins but does not ship. A name there that is
present in assets is stale (it is no longer missing), so it fails here.

Exit 0 when in step, 1 otherwise. --selftest plants each defect in a throwaway tree and checks
the gate catches it.

Usage: gate_pins_complete.py [--tree DIR] [--selftest]
"""
import hashlib, os, re, shutil, sys, tempfile

ASSETS = 'app/src/main/assets'
INTEGRITY = 'app/src/main/java/com/zadmuslim/app2/Integrity.kt'


def sha(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        for b in iter(lambda: f.read(1 << 20), b''):
            h.update(b)
    return h.hexdigest()


def parse_pins(src, name):
    """{name: (sha, size)} from a generated map block, or None when the block is absent."""
    m = re.search(r'val %s: Map<String, Pair<String, Long>> = mapOf\(\n(.*?)\n    \)\n' % name, src, re.S)
    if not m:
        return None
    return {p.group(1): (p.group(2), int(p.group(3)))
            for p in re.finditer(r'"([^"]+)" to Pair\("([0-9a-f]{64})", (\d+)L\)', m.group(1))}


def parse_expected_missing(src):
    """The declared-absent set, or None when the declaration itself is gone.

    Two forms are legal Kotlin for the same thing and both must be read: `emptySet()` (what this
    tree uses) and a `setOf(...)` block. Reading only the block form made this gate report
    "block not found" on a healthy tree, which is a failure of the parser, not of the tree - the
    worst kind of gate, because it teaches the reader to ignore a red line.
    """
    m = re.search(r'val EXPECTED_MISSING: Set<String> = (\w+)(?:<[^>]*>)?\(', src)
    if not m:
        return None
    kind = m.group(1)
    if kind == 'emptySet':
        return set()
    if kind != 'setOf':
        return None
    body = re.search(r'val EXPECTED_MISSING: Set<String> = setOf\((.*?)\n    \)', src, re.S)
    if not body:
        return set() if re.match(r'val EXPECTED_MISSING: Set<String> = setOf\(\s*\)', src) else None
    return set(re.findall(r'"([^"]+)"', body.group(1)))


def tree(root, sub):
    """{relative path: abs path} for every file under root/sub, recursive; {} when the dir is absent."""
    base = os.path.join(root, sub)
    out = {}
    for dirpath, _dirs, files in os.walk(base):
        for fn in files:
            full = os.path.join(dirpath, fn)
            out[os.path.relpath(full, base).replace(os.sep, '/')] = full
    return out


# أصول بيتولّدوا في البناء ومش في الشجرة عن قصد: غيابهم مش «بصمة ضايعة».
# `oi_search.idx.gz` بيتولّد بـtools/search_index_build.py، و`zsi_keys.tsv` بـtools/zsi_openable.py.
BUILD_GENERATED = ('oi_search.idx.gz', 'zsi_keys.tsv')
GENERATED_WHY = 'مولَّد في البناء ومش في الشجرة عن قصد'


def _vol_norm(n):
    """مفتاح VOL_FILES: التطبيق بيقرا `"vol/" + path` والمولّد بيكتب المفتاح بالبادئة،
    والقرص نسبةً لـassets/vol من غيرها. المقارنة بتشيل البادئة من الطرفين."""
    return n[4:] if n.startswith('vol/') else n


def check_full(root):
    """التلات حالات بالاسم: موجود ومطابق · مولَّد وغايب (UNMEASURED بالسبب) · غايب وضايع (FAIL).

    قبل 2026-12-14 كانت البوابة بتخلط التلاتة في عدّاد واحد (2161 على 2125462)، والرقم ده
    مكانش فيه ولا بصمة ضايعة واحدة: 2128 منهم اختلاف شكل مفتاح vol (البوابة كانت بتقارن
    `vol/data/x` بـ`data/x`)، و32 بصمة حديث في HADITH_FILES البوابة مكانتش بتقراها أصلًا،
    و1 هو `oi_search.idx.gz` المولَّد. القياس على 2125462: FILES 196/197 مطابق وواحد مولَّد،
    VOL_FILES 1064/1064، HADITH_FILES 32/32.
    """
    bad, unmeasured = [], []
    counts = {'match': 0, 'generated': 0, 'lost': 0, 'unpinned': 0}
    ipath = os.path.join(root, INTEGRITY)
    if not os.path.isfile(ipath):
        return {'problems': ['no Integrity.kt at ' + ipath], 'unmeasured': [], 'counts': counts}
    src = open(ipath, encoding='utf-8').read()
    files = parse_pins(src, 'FILES')
    vol = parse_pins(src, 'VOL_FILES')
    had = parse_pins(src, 'HADITH_FILES') or {}
    missing = parse_expected_missing(src)
    if files is None:
        bad.append('Integrity.FILES block not found')
    if vol is None:
        bad.append('Integrity.VOL_FILES block not found')
    if missing is None:
        bad.append('Integrity.EXPECTED_MISSING block not found')
    if bad:
        return {'problems': bad, 'unmeasured': unmeasured, 'counts': counts}

    root_assets = {n: p for n, p in tree(root, ASSETS).items() if not n.startswith('vol/')}
    vol_assets = tree(root, os.path.join(ASSETS, 'vol'))
    # بصمة الحديث في HADITH_FILES مش FILES: البوابة كانت بتقرا FILES بس فعدّت 32 بصمة
    # سليمة على إنها «أصل بلا بصمة».
    pins_root = dict(files)
    pins_root.update(had)

    # ١) أصل موجود ومفيش له بصمة في أي خريطة (ولا هو معلَن غايب)
    for n in sorted(set(root_assets) - set(pins_root) - (missing or set())):
        bad.append('root asset with no pin: ' + n)
        counts['unpinned'] += 1

    # ٢) كل بصمة أصل: موجود ومطابق · معلَن غايب · مولَّد وغايب · غايب وضايع
    for n in sorted(pins_root):
        p = root_assets.get(n)
        if p is not None:
            s, size = pins_root[n]
            if os.path.getsize(p) != size:
                bad.append('root size mismatch: %s pinned %d, file %d' % (n, size, os.path.getsize(p)))
            elif sha(p) != s:
                bad.append('root sha mismatch: ' + n)
            else:
                counts['match'] += 1
            continue
        if missing and n in missing:
            continue
        if n in BUILD_GENERATED:
            unmeasured.append('%s — %s' % (n, GENERATED_WHY))
            counts['generated'] += 1
            continue
        bad.append('root pin with no asset: %s — ضايع (مش مولَّد ومش معلَن)' % n)
        counts['lost'] += 1

    # ٣) vol: نفس الحالات بمفتاح من غير بادئة
    vpins = {_vol_norm(k): v for k, v in (vol or {}).items()}
    for n in sorted(set(vol_assets) - set(vpins)):
        bad.append('vol asset with no pin: ' + n)
        counts['unpinned'] += 1
    for n in sorted(vpins):
        p = vol_assets.get(n)
        if p is None:
            bad.append('vol pin with no asset: %s — ضايع' % n)
            counts['lost'] += 1
            continue
        s, size = vpins[n]
        if os.path.getsize(p) != size:
            bad.append('vol size mismatch: %s pinned %d, file %d' % (n, size, os.path.getsize(p)))
        elif sha(p) != s:
            bad.append('vol sha mismatch: ' + n)
        else:
            counts['match'] += 1

    # ٤) معلَن غايب: لازم يكون غايب فعلًا، وله بصمة
    for n in sorted((missing or set()) & set(root_assets)):
        bad.append('declared missing but present in assets: ' + n)
    for n in sorted((missing or set()) - set(pins_root)):
        bad.append('declared missing but not pinned: ' + n)
    return {'problems': bad, 'unmeasured': unmeasured, 'counts': counts}


def check(root):
    return check_full(root)['problems']


def selftest():
    """Plant each defect the gate exists to catch, in a throwaway tree, and check it is caught."""
    results = []

    def case(name, mutate, expect):
        d = tempfile.mkdtemp()
        try:
            os.makedirs(os.path.join(d, ASSETS, 'vol', 'data'))
            os.makedirs(os.path.join(d, os.path.dirname(INTEGRITY)))
            open(os.path.join(d, ASSETS, 'a.js'), 'wb').write(b'A')
            open(os.path.join(d, ASSETS, 'vol', 'data', 'b.js'), 'wb').write(b'B')
            sha_a, sha_b = sha(os.path.join(d, ASSETS, 'a.js')), sha(os.path.join(d, ASSETS, 'vol', 'data', 'b.js'))
            src = ('package x\n\nobject Integrity {\n'
                   '    val FILES: Map<String, Pair<String, Long>> = mapOf(\n'
                   '        "a.js" to Pair("%s", 1L),\n'
                   '        "sealed.pack" to Pair("%s", 9L),\n'
                   '    )\n'
                   '    val VOL_FILES: Map<String, Pair<String, Long>> = mapOf(\n'
                   '        "data/b.js" to Pair("%s", 1L),\n'
                   '    )\n'
                   '    val EXPECTED_MISSING: Set<String> = setOf(\n'
                   '        "sealed.pack",\n'
                   '    )\n'
                   '}\n') % (sha_a, '0' * 64, sha_b)
            open(os.path.join(d, INTEGRITY), 'w', encoding='utf-8').write(src)
            clean = check(d)
            if clean:
                results.append(('control', False, 'clean tree reported ' + str(clean)))
                return
            mutate(d, src)
            got = check(d)
            ok = any(expect in x for x in got)
            results.append((name, ok, '' if ok else 'not caught; got ' + str(got)))
        finally:
            shutil.rmtree(d)

    def add_vol(d, src):
        open(os.path.join(d, ASSETS, 'vol', 'data', 'new.js'), 'wb').write(b'NEW')

    def stale_vol(d, src):
        open(os.path.join(d, ASSETS, 'vol', 'data', 'b.js'), 'wb').write(b'C')   # same size, different bytes

    def drop_vol_pin(d, src):
        open(os.path.join(d, INTEGRITY), 'w', encoding='utf-8').write(
            re.sub(r'        "data/b\.js" to Pair\("[0-9a-f]{64}", 1L\),\n', '', src))

    def drop_vol_file(d, src):
        os.remove(os.path.join(d, ASSETS, 'vol', 'data', 'b.js'))

    def sealed_present(d, src):
        open(os.path.join(d, ASSETS, 'sealed.pack'), 'wb').write(b'123456789')

    def missing_unpinned(d, src):
        open(os.path.join(d, INTEGRITY), 'w', encoding='utf-8').write(
            re.sub(r'        "sealed\.pack" to Pair\("[0-9a-f]{64}", 9L\),\n', '', src))

    def unpinned_root(d, src):
        open(os.path.join(d, ASSETS, 'c.js'), 'wb').write(b'C')

    case('unpinned vol file', add_vol, 'vol asset with no pin: data/new.js')
    case('stale vol sha', stale_vol, 'vol sha mismatch: data/b.js')
    case('vol pin with no file', drop_vol_file, 'vol pin with no asset: data/b.js')
    case('vol file with pin removed', drop_vol_pin, 'vol asset with no pin: data/b.js')
    case('declared missing but present', sealed_present, 'declared missing but present in assets: sealed.pack')
    case('declared missing but unpinned', missing_unpinned, 'declared missing but not pinned: sealed.pack')
    def empty_set_form(d, src):
        # The legal Kotlin form the parser used to be unable to read. sealed.pack stays pinned and
        # is not shipped, so the real state is one problem: a root pin with no asset. A parser that
        # cannot read emptySet() reports "block not found" instead, and this case goes red.
        open(os.path.join(d, INTEGRITY), 'w', encoding='utf-8').write(
            re.sub(r'    val EXPECTED_MISSING: Set<String> = setOf\(\n        "sealed\.pack",\n    \)\n',
                   '    val EXPECTED_MISSING: Set<String> = emptySet()\n', src))

    case('emptySet() form is read', empty_set_form, 'root pin with no asset: sealed.pack')
    case('unpinned root file', unpinned_root, 'root asset with no pin: c.js')

    def stale_root_sha(d, src):
        # 2026-12-14: مفيش حالة كانت بتقيس «بصمة أصل في الجذر بقيمة غلط بنفس الحجم» — اللي هي
        # بالظبط عطل screens_snap.json (93636 مقابل 87054 كان بيطلع size mismatch، لكن نفس الحجم
        # ببايتات مختلفة كان بيعدّي من غير حالة).
        bad_sha = '0' * 64
        open(os.path.join(d, INTEGRITY), 'w', encoding='utf-8').write(
            re.sub(r'("a\.js" to Pair\(")[0-9a-f]{64}', r'\g<1>' + bad_sha, src))

    case('stale root sha', stale_root_sha, 'root sha mismatch: a.js')
    ok = all(r[1] for r in results)
    for n, o, m in results:
        print('SELFTEST %-32s %s %s' % (n, 'PASS' if o else 'FAIL', m))
    print('SELFTEST checks=%d pass=%d fail=%d' % (len(results), sum(1 for r in results if r[1]), sum(1 for r in results if not r[1])))
    return 0 if ok else 1


def main():
    args = sys.argv[1:]
    if '--selftest' in args:
        return selftest()
    root = '.'
    if '--tree' in args:
        root = args[args.index('--tree') + 1]
    full = check_full(root)
    bad, unm, c = full['problems'], full['unmeasured'], full['counts']
    src = open(os.path.join(root, INTEGRITY), encoding='utf-8').read()
    files, vol, missing = parse_pins(src, 'FILES') or {}, parse_pins(src, 'VOL_FILES') or {}, \
        parse_expected_missing(src) or set()
    vol_assets = tree(root, os.path.join(ASSETS, 'vol'))
    print('PINS files=%d vol_pins=%d vol_files=%d expected_missing=%d build_generated=%d'
          % (len(files), len(vol), len(vol_assets), len(missing), len(BUILD_GENERATED)))
    for x in unm:
        print('UNMEASURED ' + x)
    for x in bad:
        print('FAIL ' + x)
    print('RESULT %s · موجود_ومطابق=%d · مولَّد_وغايب=%d · ضايع=%d · بلا_بصمة=%d · مشاكل=%d'
          % ('FAIL' if bad else 'PASS', c['match'], c['generated'], c['lost'], c['unpinned'], len(bad)))
    return 1 if bad else 0


if __name__ == '__main__':
    sys.exit(main())
