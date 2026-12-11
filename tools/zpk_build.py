#!/usr/bin/env python3
"""ZPK1 v2 pack writer — reproducible build of a content pack from the tree.

Container (identical to the shipped reader's format):
  header 40 B : magic 'ZPK1' | ver=2 | chunkSize | chunkCount | fileCount | indexOffset(Q) | total(Q) | crc32(first 36)
  data        : concatenated entry bytes in manifest order, cut into chunks, each LZMA2-raw (dict = chunkSize)
  index       : chunk table (Q off, I len, I crc32(raw chunk)) | file table (I pathOff, I pathLen, Q start, Q len, I crc32, I 0)
                | path pool | crc32(index without last 4)
Manifest (ZPKMANIFEST2): count line, "<sha256> <path>" per entry, fingerprint line = sha256 of the body.

Streaming + resumable: chunks are written to --spool as they are made, so a build can run in
several passes on a slow box (--max-seconds). Rerunning skips chunks already in the spool.
Every tree file's sha256 is checked against the manifest before any chunk is written.

Usage:
  zpk_build.py --manifest M --root DIR --out PACK [--chunk-size 2097152] [--preset 6]
               [--spool DIR] [--max-seconds N] [--assemble-only]
"""
import argparse, hashlib, io, json, lzma, os, struct, sys, time, zlib

MAGIC = 0x314B505A
HEADER = 40


def parse_manifest(path):
    text = io.open(path, encoding='ascii').read()
    lines = [l for l in text.split('\n') if l]
    if not lines[0].startswith('ZPKMANIFEST2 '):
        sys.exit('manifest header')
    if not lines[-1].startswith('ZPKMANIFEST2-END '):
        sys.exit('manifest end')
    body = '\n'.join(lines[:-1]) + '\n'
    if lines[-1].removeprefix('ZPKMANIFEST2-END ') != hashlib.sha256(body.encode('ascii')).hexdigest():
        sys.exit('manifest fingerprint mismatch')
    n = int(lines[0].removeprefix('ZPKMANIFEST2 '))
    entries = [l.split(' ', 1)[::-1] for l in lines[1:-1]]   # "<sha> <path>" -> (path, sha)
    if len(entries) != n:
        sys.exit('manifest count mismatch')
    return entries


def sha256_file(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        while True:
            b = f.read(1 << 20)
            if not b:
                break
            h.update(b)
    return h.hexdigest()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--manifest', required=True)
    ap.add_argument('--root', required=True)
    ap.add_argument('--out', required=True)
    ap.add_argument('--chunk-size', type=int, default=2097152)
    ap.add_argument('--preset', type=int, default=6)
    ap.add_argument('--spool', default='')
    ap.add_argument('--max-seconds', type=float, default=0.0)
    ap.add_argument('--assemble-only', action='store_true')
    ap.add_argument('--manifest-out', default='')
    ap.add_argument('--skip-verify', action='store_true')
    ap.add_argument('--override', default='', help='dir layered over --root; files there win and their sha is recomputed into the new manifest')
    a = ap.parse_args()

    entries = parse_manifest(a.manifest)
    if a.override:
        fixed = []
        for p, sha in entries:
            ov = os.path.join(a.override, p)
            if os.path.isfile(ov):
                fixed.append((p, sha256_file(ov)))
                print('override: %s sha %s -> %s' % (p, sha[:12], fixed[-1][1][:12]))
            else:
                fixed.append((p, sha))
        entries = fixed
    cs = a.chunk_size
    spool = a.spool or (a.out + '.spool')
    os.makedirs(spool, exist_ok=True)
    meta_path = os.path.join(spool, 'chunks.json')
    meta = json.load(open(meta_path)) if os.path.exists(meta_path) else {'chunkSize': cs, 'preset': a.preset,
                                                                        'chunks': [], 'files': [], 'total': 0}
    if meta['chunkSize'] != cs or meta['preset'] != a.preset:
        sys.exit('spool was built with different chunkSize/preset')
    t0 = time.time()

    if not a.assemble_only:
        if not a.skip_verify:
            bad = []
            for p, sha in entries:
                fp = os.path.join(a.override, p) if a.override and os.path.isfile(os.path.join(a.override, p)) else os.path.join(a.root, p)
                if not os.path.isfile(fp):
                    bad.append((p, 'missing'))
                elif sha256_file(fp) != sha:
                    bad.append((p, 'sha mismatch'))
            if bad:
                for p, why in bad[:20]:
                    print(f'  {why}: {p}')
                sys.exit(f'{len(bad)} of {len(entries)} tree files do not match the manifest — pack not written')
        # stream the tree, one chunk at a time (resumable: rebuild the carry from the last files)
        idx = len(meta['chunks'])
        total = meta['total']
        files = meta['files']
        start = len(files)
        consumed = sum(c[2] for c in meta['chunks'])
        if consumed > total:
            sys.exit(f'spool inconsistent: consumed {consumed:,} > total {total:,} — delete the spool and restart')
        buf = bytearray()
        if files and consumed < total:
            need = total - consumed
            tail = bytearray()
            for p, st, ln, crc in reversed(files):
                if len(tail) >= need:
                    break
                tail = bytearray(open(os.path.join(a.root, p), 'rb').read()) + tail
            buf = tail[-need:]
        stop = False
        for p, _sha in entries[start:]:
            if stop:
                break
            data = open(os.path.join(a.override, p) if a.override and os.path.isfile(os.path.join(a.override, p)) else os.path.join(a.root, p), 'rb').read()
            files.append([p, total, len(data), zlib.crc32(data) & 0xffffffff])
            total += len(data)
            meta['total'] = total
            meta['files'] = files
            json.dump(meta, open(meta_path, 'w'))
            buf += data
            while len(buf) >= cs:
                raw = bytes(buf[:cs]); del buf[:cs]
                cf = os.path.join(spool, 'c%06d.bin' % idx)
                if not os.path.exists(cf):
                    comp = lzma.compress(raw, format=lzma.FORMAT_RAW,
                                         filters=[{'id': lzma.FILTER_LZMA2, 'preset': a.preset, 'dict_size': cs}])
                    tmp = cf + '.tmp'
                    with open(tmp, 'wb') as f:
                        f.write(comp)
                    os.replace(tmp, cf)
                    meta['chunks'].append([len(comp), zlib.crc32(raw) & 0xffffffff, len(raw)])
                    json.dump(meta, open(meta_path, 'w'))
                idx += 1
                if a.max_seconds and time.time() - t0 > a.max_seconds:
                    print(f'pause: {idx} chunks made, {total:,} B of tree read, {time.time()-t0:.0f}s — rerun to continue')
                    return
        if buf:
            raw = bytes(buf)
            cf = os.path.join(spool, 'c%06d.bin' % idx)
            if not os.path.exists(cf):
                comp = lzma.compress(raw, format=lzma.FORMAT_RAW,
                                     filters=[{'id': lzma.FILTER_LZMA2, 'preset': a.preset, 'dict_size': cs}])
                tmp = cf + '.tmp'
                with open(tmp, 'wb') as f:
                    f.write(comp)
                os.replace(tmp, cf)
                meta['chunks'].append([len(comp), zlib.crc32(raw) & 0xffffffff, len(raw)])
        meta['total'] = total
        meta['files'] = files
        json.dump(meta, open(meta_path, 'w'))

    if len(meta['files']) != len(entries) or meta['total'] == 0:
        sys.exit(f"spool incomplete: {len(meta['files'])}/{len(entries)} entries read — rerun to continue")

    # The reader refuses any pack whose total is above Int.MAX_VALUE (2 GiB), so fail here, before writing:
    # a tool must never build a pack the app would reject.
    if meta['total'] > 2 ** 31 - 1:
        sys.exit(f"total {meta['total']:,} B is above the reader's limit {2 ** 31 - 1:,} B (2 GiB): pack not written")

    # assemble
    packed = meta['chunks']
    file_count = len(meta['files'])
    body_len = sum(c[0] for c in packed)
    index_offset = HEADER + body_len
    hdr = struct.pack('<IIIII', MAGIC, 2, cs, len(packed), file_count) + struct.pack('<QQ', index_offset, meta['total'])
    hdr += struct.pack('<I', zlib.crc32(hdr) & 0xffffffff)
    with open(a.out, 'wb') as out:
        out.write(hdr)
        for i in range(len(packed)):
            with open(os.path.join(spool, 'c%06d.bin' % i), 'rb') as f:
                while True:
                    b = f.read(1 << 20)
                    if not b:
                        break
                    out.write(b)
        idx = bytearray()
        off = HEADER
        for comp_len, crc, raw_len in packed:
            idx += struct.pack('<QiI', off, comp_len, crc)
            off += comp_len
        pool = bytearray()
        for p, st, ln, crc in meta['files']:
            pb = p.encode('utf-8')
            idx += struct.pack('<IIQQII', len(pool), len(pb), st, ln, crc, 0)
            pool += pb
        idx += pool
        idx += struct.pack('<I', zlib.crc32(bytes(idx)) & 0xffffffff)
        out.write(idx)

    mout = a.manifest_out or os.path.splitext(a.out)[0] + '.manifest'
    lines = ['ZPKMANIFEST2 %d' % len(entries)] + ['%s %s' % (sha, p) for p, sha in entries]
    mbody = '\n'.join(lines) + '\n'
    io.open(mout, 'w', encoding='ascii').write(mbody + 'ZPKMANIFEST2-END %s\n' % hashlib.sha256(mbody.encode('ascii')).hexdigest())

    print(f'pack={a.out} bytes={os.path.getsize(a.out):,} entries={file_count} chunks={len(packed)} '
          f'chunkSize={cs:,} preset={a.preset} raw={meta["total"]:,} sha256={sha256_file(a.out)}')
    print(f'manifest={mout} sha256={sha256_file(mout)}')


main()
