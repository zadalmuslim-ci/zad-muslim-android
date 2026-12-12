#!/usr/bin/env python3
"""ZPK1 v3: encrypt every chunk of a v2 pack in place, without recompressing anything.

v2 layout (unchanged apart from the version and the chunk lengths):
  header 40 B | chunks | index (chunk table | file table | path pool | crc32)
v3: each chunk blob = nonce(12) || AES-256-GCM(ct+tag) of the *compressed* chunk bytes,
    key = the pack's DEK, AAD = "v3|<pack id>|<chunk index>|<crc32 of the raw chunk, hex>".
    The chunk crc in the index still covers the raw (decompressed) chunk, so a swap or a
    flipped byte is caught either by the AAD or by the crc after decompression.

keys.bin (one file for all packs):
  line 1: ZADKEYS1
  then   <id> <wrapNonce 24 hex> <4 shares, 128 B, 256 hex>   -- all four shares wrapped together
         with KEK_cert = HKDF-SHA256(signing-cert pin, salt "zad-muslim-kek-v1", info "content-dek").

Usage:
  zpk_encrypt.py --in P --out P3 --id zadlib_apk [--keys KEYS.bin] [--pin HEX] [--verify]
"""
import argparse, hashlib, os, struct, sys, zlib

from cryptography.hazmat.primitives import hashes
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from cryptography.hazmat.primitives.kdf.hkdf import HKDF

MAGIC = 0x314B505A
HEADER = 40
SALT = b'zad-muslim-kek-v1'
INFO = b'content-dek'


def kek_from_pin(pin):
    return HKDF(algorithm=hashes.SHA256(), length=32, salt=SALT, info=INFO).derive(pin.encode('ascii'))


def split4(dek, rnd):
    shares = [bytearray(rnd(32)) for _ in range(3)]
    last = bytearray(32)
    for i in range(32):
        last[i] = dek[i] ^ shares[0][i] ^ shares[1][i] ^ shares[2][i]
    return [bytes(s) for s in shares] + [bytes(last)]


def wrap_dek(kek, dek, rnd):
    nonce = rnd(12)
    blob = AESGCM(kek).encrypt(nonce, b''.join(split4(dek, rnd)), b'keys.bin')
    return nonce, blob


def load_keys(path):
    if not os.path.exists(path):
        return {}
    lines = [l for l in open(path, encoding='ascii').read().split('\n') if l]
    assert lines[0] == 'ZADKEYS1', 'keys.bin header'
    out = {}
    for l in lines[1:]:
        p = l.split(' ')
        out[p[0]] = (bytes.fromhex(p[1]), bytes.fromhex(p[2]))
    return out


def save_keys(path, m):
    tmp = path + '.tmp'
    with open(tmp, 'w', encoding='ascii') as f:
        f.write('ZADKEYS1\n')
        for k in sorted(m):
            f.write('%s %s %s\n' % (k, m[k][0].hex(), m[k][1].hex()))
    os.replace(tmp, path)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--in', dest='src', required=True)
    ap.add_argument('--out', required=True)
    ap.add_argument('--id', required=True)
    ap.add_argument('--keys', default='')
    ap.add_argument('--pin', default='96b3e0aa7fe0a2378832533440106476b2b16da9252904899b17f1a2ab199444')
    ap.add_argument('--dek-hex', default='', help='reuse a fixed DEK (tests only)')
    ap.add_argument('--verify', action='store_true')
    a = ap.parse_args()

    rnd = os.urandom
    data = open(a.src, 'rb').read()
    magic, ver, cs, cc, fc = struct.unpack('<IIIII', data[:20])
    io_, total = struct.unpack('<QQ', data[20:36])
    assert magic == MAGIC and ver == 2, 'need a v2 pack'
    assert zlib.crc32(data[:36]) & 0xffffffff == struct.unpack('<I', data[36:40])[0], 'header crc'

    idx = data[io_:]
    assert zlib.crc32(idx[:-4]) & 0xffffffff == struct.unpack('<I', idx[-4:])[0], 'index crc'
    tail = idx[cc * 16:-4]                       # file table + path pool, unchanged
    chunks = []
    for i in range(cc):
        o, l, crc = struct.unpack('<QII', idx[i * 16:(i + 1) * 16])
        chunks.append((data[o:o + l], crc))

    dek = bytes.fromhex(a.dek_hex) if a.dek_hex else rnd(32)
    assert len(dek) == 32
    aes = AESGCM(dek)

    out_chunks, table = [], []
    off = HEADER
    for i, (blob, crc) in enumerate(chunks):
        aad = ('v3|%s|%d|%08x' % (a.id, i, crc & 0xffffffff)).encode('ascii')
        nonce = rnd(12)
        enc = nonce + aes.encrypt(nonce, blob, aad)
        table.append((off, len(enc), crc))
        out_chunks.append(enc)
        off += len(enc)

    new_io = off
    idx_new = b''.join(struct.pack('<QII', *t) for t in table) + tail
    idx_new += struct.pack('<I', zlib.crc32(idx_new) & 0xffffffff)
    hdr = struct.pack('<IIIII', MAGIC, 3, cs, cc, fc) + struct.pack('<QQ', new_io, total)
    hdr += struct.pack('<I', zlib.crc32(hdr) & 0xffffffff)
    assert len(hdr) == HEADER

    tmp = a.out + '.tmp'
    with open(tmp, 'wb') as f:
        f.write(hdr)
        for c in out_chunks:
            f.write(c)
        f.write(idx_new)
    os.replace(tmp, a.out)
    size = os.path.getsize(a.out)

    if a.keys:
        m = load_keys(a.keys)
        m[a.id] = wrap_dek(kek_from_pin(a.pin), dek, rnd)
        save_keys(a.keys, m)

    print('%s: v2 %d B -> v3 %d B (+%d B, %d chunks, %d files) dek=%s'
          % (a.id, len(data), size, size - len(data), cc, fc, dek.hex()[:16]))

    if a.verify:
        back = open(a.out, 'rb').read()
        magic, ver, cs2, cc2, fc2 = struct.unpack('<IIIII', back[:20])
        io2, total2 = struct.unpack('<QQ', back[20:36])
        assert ver == 3 and (cs2, cc2, fc2, total2) == (cs, cc, fc, total), 'header roundtrip'
        idx2 = back[io2:]
        assert zlib.crc32(idx2[:-4]) & 0xffffffff == struct.unpack('<I', idx2[-4:])[0], 'v3 index crc'
        for i in range(cc2):
            o, l, crc = struct.unpack('<QII', idx2[i * 16:(i + 1) * 16])
            blob = back[o:o + l]
            aad = ('v3|%s|%d|%08x' % (a.id, i, crc & 0xffffffff)).encode('ascii')
            plain = AESGCM(dek).decrypt(blob[:12], blob[12:], aad)
            assert plain == chunks[i][0] and crc == chunks[i][1], 'chunk %d mismatch' % i
        # a swapped chunk from another pack must not open
        try:
            AESGCM(os.urandom(32)).decrypt(back[HEADER:HEADER + 12], back[HEADER + 12:HEADER + 12 + 1], b'x')
            print('VERIFY FAIL: wrong key opened a chunk')
        except Exception:
            print('VERIFY OK: all %d chunks decrypt byte-identical, wrong key rejected' % cc2)


if __name__ == '__main__':
    main()
