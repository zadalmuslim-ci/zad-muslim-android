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


def check(root):
    """Every problem the release gate can find, as readable lines. Empty means in step."""
    bad = []
    ipath = os.path.join(root, INTEGRITY)
    if not os.path.isfile(ipath):
        return ['no Integrity.kt at ' + ipath]
    src = open(ipath, encoding='utf-8').read()
    files = parse_pins(src, 'FILES')
    vol = parse_pins(src, 'VOL_FILES')
    missing = parse_expected_missing(src)
    if files is None:
        bad.append('Integrity.FILES block not found')
    if vol is None:
        bad.append('Integrity.VOL_FILES block not found')
    if missing is None:
        bad.append('Integrity.EXPECTED_MISSING block not found')
    if bad:
        return bad

    # كل أصول الجذر = كل حاجة تحت assets ما عدا vol، مش المستوى الأول بس.
    # 2026-12-10: الفلتر القديم كان بياخد الأسماء اللي مفيهاش '/' فكان بيسقط ١٦ خط
    # (كل الخطوط والتراخيص) ويقول «pin with no asset» على ملفات موجودة. العدّ بعد الإصلاح:
    # ٣٨ في المستوى الأول + ١٦ في fonts = ٥٤، وهو نفس عدد FILES بالحرف.
    root_assets = {n: p for n, p in tree(root, ASSETS).items() if not n.startswith('vol/')}
    vol_assets = tree(root, os.path.join(ASSETS, 'vol'))

    # 1. root files: pin set == shipped files plus exactly the names declared absent
    if set(files) != set(root_assets) | missing:
        for n in sorted(set(root_assets) - set(files)):
            bad.append('root asset with no pin: ' + n)
        for n in sorted(set(files) - set(root_assets) - missing):
            bad.append('root pin with no asset: ' + n)
    # 2. vol files: both directions, so a file added under vol/ without a pin fails the release
    for n in sorted(set(vol_assets) - set(vol)):
        bad.append('vol asset with no pin: ' + n)
    for n in sorted(set(vol) - set(vol_assets)):
        bad.append('vol pin with no asset: ' + n)
    # 3. a name declared missing must really be missing, and must still be pinned
    for n in sorted(missing & set(root_assets)):
        bad.append('declared missing but present in assets: ' + n)
    for n in sorted(missing - set(files)):
        bad.append('declared missing but not pinned: ' + n)
    # 4. every pin matches the bytes it names
    for label, pins_, files_ in (('root', files, root_assets), ('vol', vol, vol_assets)):
        for n in sorted(set(pins_) & set(files_)):
            s, size = pins_[n]
            p = files_[n]
            if os.path.getsize(p) != size:
                bad.append('%s size mismatch: %s pinned %d, file %d' % (label, n, size, os.path.getsize(p)))
            elif sha(p) != s:
                bad.append('%s sha mismatch: %s' % (label, n))
    return bad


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
    bad = check(root)
    src = open(os.path.join(root, INTEGRITY), encoding='utf-8').read()
    files, vol, missing = parse_pins(src, 'FILES') or {}, parse_pins(src, 'VOL_FILES') or {}, parse_expected_missing(src) or set()
    root_assets, vol_assets = tree(root, ASSETS), tree(root, os.path.join(ASSETS, 'vol'))
    print('PINS files=%d vol_pins=%d vol_files=%d expected_missing=%d root_assets=%d'
          % (len(files), len(vol), len(vol_assets), len(missing),
             len([n for n in root_assets if '/' not in n])))
    if bad:
        for x in bad:
            print('FAIL ' + x)
        print('RESULT FAIL problems=%d' % len(bad))
        return 1
    print('RESULT PASS')
    return 0


if __name__ == '__main__':
    sys.exit(main())
