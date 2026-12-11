#!/usr/bin/env python3
"""Add or retire one pack's pins in Integrity.kt, so installing a new pack is a single step.

Pins live in two generated maps:
  Integrity.FILES      files at the root of app/src/main/assets
  Integrity.VOL_FILES  files under app/src/main/assets/vol, keyed relative to vol/
A file under vol/ goes to VOL_FILES; anywhere else under assets goes to FILES. A name given to
--retire is dropped from both maps and from Integrity.EXPECTED_MISSING (it is no longer missing).

Refuses to touch the file if a --add name has no file, or if a --retire name is not pinned.

Usage:
  add_pack_pins.py --tree DIR --add gap252_plain.pack --add gap252_plain.manifest [--retire gap252.pack] [--dry-run]
"""
import hashlib, os, re, sys

ASSETS = 'app/src/main/assets'
INTEGRITY = 'app/src/main/java/com/zadmuslim/app2/Integrity.kt'


def sha(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        for b in iter(lambda: f.read(1 << 20), b''):
            h.update(b)
    return h.hexdigest()


def parse(src, name):
    m = re.search(r'val %s: Map<String, Pair<String, Long>> = mapOf\(\n(.*?)\n    \)\n' % name, src, re.S)
    if not m:
        raise SystemExit('block %s not found in Integrity.kt' % name)
    return {x.group(1): (x.group(2), int(x.group(3)))
            for x in re.finditer(r'"([^"]+)" to Pair\("([0-9a-f]{64})", (\d+)L\)', m.group(1))}


def render(name, mapping):
    out = '    val %s: Map<String, Pair<String, Long>> = mapOf(\n' % name
    for n in sorted(mapping):
        s, size = mapping[n]
        out += '        "%s" to Pair("%s", %dL),\n' % (n, s, size)
    return out + '    )\n'


def replace(src, name, mapping):
    pat = re.compile(r'    val %s: Map<String, Pair<String, Long>> = mapOf\(\n(?:.*?\n)    \)\n' % name, re.S)
    return pat.sub(lambda m: render(name, mapping), src, count=1)


def expected_missing(src):
    m = re.search(r'(    val EXPECTED_MISSING: Set<String> = setOf\(\n)(.*?)(\n    \))', src, re.S)
    return m


def main():
    args = sys.argv[1:]
    root = args[args.index('--tree') + 1] if '--tree' in args else '.'
    dry = '--dry-run' in args
    adds, retires = [], []
    for i, a in enumerate(args):
        if a == '--add':
            adds.append(args[i + 1])
        if a == '--retire':
            retires.append(args[i + 1])
    if not adds and not retires:
        raise SystemExit('nothing to do: give --add and/or --retire')

    ipath = os.path.join(root, INTEGRITY)
    src = open(ipath, encoding='utf-8').read()
    files = parse(src, 'FILES')
    vol = parse(src, 'VOL_FILES')
    assets = os.path.join(root, ASSETS)
    volroot = os.path.join(assets, 'vol')

    added, removed = [], []
    for n in adds:
        full = os.path.join(assets, n)
        if not os.path.isfile(full):
            raise SystemExit('no such asset: ' + full)
        rel = os.path.relpath(full, volroot)
        if not rel.startswith('..'):
            key = rel.replace(os.sep, '/')
            vol[key] = (sha(full), os.path.getsize(full))
            added.append('VOL_FILES ' + key)
        else:
            files[n] = (sha(full), os.path.getsize(full))
            added.append('FILES ' + n)
    for n in retires:
        hit = False
        if n in files:
            del files[n]
            hit = True
        if n in vol:
            del vol[n]
            hit = True
        m = expected_missing(src)
        if m and re.search(r'"%s"' % re.escape(n), m.group(2)):
            body = re.sub(r'\s*"%s",[^\n]*' % re.escape(n), '', m.group(2))
            body = re.sub(r'\n\s*\n', '\n', body).lstrip('\n')   # no blank line left where the entry was
            src = src[:m.start(2)] + body + src[m.end(2):]
            hit = True
        if not hit:
            raise SystemExit('--retire %s: not pinned anywhere' % n)
        removed.append(n)

    out = replace(replace(src, 'FILES', files), 'VOL_FILES', vol)
    print('FILES=%d VOL_FILES=%d' % (len(files), len(vol)))
    for a in added:
        print('  add: ' + a)
    for r in removed:
        print('  retire: ' + r)
    if dry:
        print('DRY RUN: Integrity.kt not written')
        return 0
    open(ipath, 'w', encoding='utf-8').write(out)
    print('written: ' + ipath)
    return 0


if __name__ == '__main__':
    sys.exit(main())
