#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""APK-IS-THE-RIGHT-ONE — count the `raw` resources from the APK's own resource table.

This is the measured equivalent of

    aapt2 dump resources <apk> | grep -c "type raw"

without aapt2 and without the SDK: it reads resources.arsc directly, walks the package's
type chunks, and counts the entries whose type name is `raw`. Counting files under res/raw
is not a substitute — AGP shortens resource paths to res/kM.ogg, so a healthy build counts
zero files there.

It then resolves every `raw` entry to the file it points at and checks that the file is
inside the APK, which catches a table whose files were stripped.

Usage:
    python3 tools/gate_apk_raw.py --apk app.apk [--min N] [--expect-name res/x.ogg] [--expect-fail]

Exit: 0 = PASS, 1 = FAIL, 2 = usage.
"""
import argparse
import struct
import sys
import zipfile

RES_STRING_POOL = 0x0001
RES_TABLE = 0x0002
RES_TABLE_PACKAGE = 0x0200
RES_TABLE_TYPE = 0x0201
RES_TABLE_TYPE_SPEC = 0x0202
UTF8_FLAG = 0x100


def pool(data, off):
    typ, hsz, _sz, count, _sc, flags, sstart, _st = struct.unpack_from('<HHIIIIII', data, off)
    if typ != RES_STRING_POOL:
        raise SystemExit('gate_apk_raw: not a string pool at %d' % off)
    utf8 = bool(flags & UTF8_FLAG)
    base = off + sstart
    out = []
    for i in range(count):
        o = struct.unpack_from('<I', data, off + hsz + 4 * i)[0]
        p = base + o
        if utf8:
            n = data[p]
            p += 2 if (n & 0x80) else 1
            ln = data[p]
            if ln & 0x80:
                ln = ((ln & 0x7f) << 8) | data[p + 1]
                p += 2
            else:
                p += 1
            out.append(data[p:p + ln].decode('utf-8', 'replace'))
        else:
            n = struct.unpack_from('<H', data, p)[0]
            p += 2
            if n & 0x8000:
                n = ((n & 0x7fff) << 16) | struct.unpack_from('<H', data, p)[0]
                p += 2
            out.append(data[p:p + 2 * n].decode('utf-16-le', 'replace'))
    return out


def raw_entries(data):
    """(type_name, resource_id, file_path_or_None) for every entry of every package."""
    typ, hsz, _sz = struct.unpack_from('<HHI', data, 0)
    if typ != RES_TABLE:
        raise SystemExit('gate_apk_raw: resources.arsc is not a resource table (0x%04x)' % typ)
    global_pool = None
    out = []
    off = hsz
    while off + 8 <= len(data):
        ctyp, chsz, csize = struct.unpack_from('<HHI', data, off)
        if csize < 8:
            break
        if ctyp == RES_STRING_POOL:
            global_pool = pool(data, off)
        elif ctyp == RES_TABLE_PACKAGE:
            pkg_id = struct.unpack_from('<I', data, off + 8)[0]
            type_strings_off = struct.unpack_from('<I', data, off + 268)[0]
            type_names = pool(data, off + type_strings_off)
            p = off + chsz
            while p < off + csize:
                t2, h2, s2 = struct.unpack_from('<HHI', data, p)
                if s2 < 8:
                    break
                if t2 == RES_TABLE_TYPE:
                    type_id = data[p + 8]
                    _flags = data[p + 9]
                    entry_count = struct.unpack_from('<I', data, p + 12)[0]
                    entries_start = struct.unpack_from('<I', data, p + 16)[0]
                    name = type_names[type_id - 1] if 0 < type_id <= len(type_names) else '?'
                    for i in range(entry_count):
                        eo = struct.unpack_from('<I', data, p + h2 + 4 * i)[0]
                        if eo == 0xFFFFFFFF:
                            continue
                        e = p + entries_start + eo
                        esize, eflags = struct.unpack_from('<HH', data, e)
                        rid = (pkg_id << 24) | (type_id << 16) | i
                        if name != 'raw':
                            continue
                        path = None
                        if not (eflags & 0x0001):     # not a complex/map entry
                            v = e + esize
                            dtype = data[v + 3]
                            vdata = struct.unpack_from('<I', data, v + 4)[0]
                            if dtype == 0x03 and global_pool and vdata < len(global_pool):
                                path = global_pool[vdata]
                        out.append((name, rid, path))
                p += s2
        off += csize
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--apk', required=True)
    ap.add_argument('--min', type=int, default=1, help='minimum number of raw entries')
    ap.add_argument('--expect-count', type=int,
                    help='exact number of raw entries the build must carry')
    ap.add_argument('--expect-name', action='append', default=[],
                    help='a raw resource path that must be present (repeatable)')
    ap.add_argument('--expect-fail', action='store_true',
                    help='negative test: the gate must go red')
    a = ap.parse_args()

    bad = []
    try:
        with zipfile.ZipFile(a.apk) as z:
            names = set(z.namelist())
            if 'resources.arsc' not in names:
                raise SystemExit('gate_apk_raw: APK has no resources.arsc')
            entries = raw_entries(z.read('resources.arsc'))
    except (zipfile.BadZipFile, KeyError) as e:
        print('gate_apk_raw: cannot read the APK: %s' % e)
        print('VERDICT: FAIL')
        return 0 if a.expect_fail else 1

    paths = [p for _n, _r, p in entries]
    print('RAW ENTRIES: %d' % len(entries))
    for p in sorted(set(paths))[:10]:
        print('  %s' % p)
    if a.expect_count is not None and len(entries) != a.expect_count:
        bad.append('raw entries %d != expected %d' % (len(entries), a.expect_count))
    if len(entries) < a.min:
        bad.append('raw entries %d < minimum %d' % (len(entries), a.min))
    missing = sorted(p for p in set(paths) if p and p not in names)
    if missing:
        bad.append('%d raw resources point at files that are not in the APK: %s'
                   % (len(missing), ', '.join(missing[:5])))
    unresolved = [r for _n, r, p in entries if not p]
    if unresolved:
        bad.append('%d raw entries do not resolve to a file path (ids %s)'
                   % (len(unresolved), ', '.join('0x%08x' % r for r in unresolved[:5])))
    for want in a.expect_name:
        if want not in paths:
            bad.append('expected raw resource %s is not in the table' % want)

    for b in bad:
        print('FAIL: ' + b)
    ok = not bad
    print('VERDICT: ' + ('PASS' if ok else 'FAIL'))
    if a.expect_fail:
        print('EXPECT_FAIL: ' + ('PASS — the gate went red as it must' if not ok
                                 else 'FAIL — the gate passed a bad APK'))
        return 0 if not ok else 1
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main())
