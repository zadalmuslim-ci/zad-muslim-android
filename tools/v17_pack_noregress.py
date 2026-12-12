#!/usr/bin/env python3
"""V17 — a rebuild may never take content away.

Reads two ZPK packs (v2 or v3) with the real format, counts the Arabic words of every entry, and fails when an entry
disappears or its word count drops. Writes a JUnit XML so the gate result is evidence, not a console line.

v3 chunks are AES-256-GCM sealed with the pack DEK; the DEK is unwrapped from keys.bin with
KEK = HKDF-SHA256(signing-cert pin). The default pin is the release certificate the app embeds.

Usage:
  v17_pack_noregress.py --baseline P --candidate Q --xml out.xml [--baseline-tsv out.tsv]
"""
import argparse, struct, zlib, lzma, re, sys, os

from cryptography.hazmat.primitives import hashes
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from cryptography.hazmat.primitives.kdf.hkdf import HKDF

MAGIC = 0x314B505A
HEADER = 40
SALT = b'zad-muslim-kek-v1'
INFO = b'content-dek'
PIN = '96b3e0aa7fe0a2378832533440106476b2b16da9252904899b17f1a2ab199444'
LZ = None  # built per pack: LZMA2 with dict = chunk size
TASH = re.compile('[\u064B-\u0652\u0670\u0640]')
ARAB = re.compile('[\u0621-\u064A]')


def load_keys(path):
    if not os.path.exists(path):
        return {}
    lines = [l for l in open(path, encoding='ascii').read().split('\n') if l]
    out = {}
    for l in lines[1:]:
        p = l.split(' ')
        out[p[0]] = (bytes.fromhex(p[1]), bytes.fromhex(p[2]))
    return out


def dek_for(keys, pack_id, pin):
    if pack_id not in keys:
        raise SystemExit('no key for pack %r in keys.bin' % pack_id)
    nonce, blob = keys[pack_id]
    kek = HKDF(algorithm=hashes.SHA256(), length=32, salt=SALT, info=INFO).derive(pin.encode('ascii'))
    shares = AESGCM(kek).decrypt(nonce, blob, b'keys.bin')
    assert len(shares) == 128, len(shares)
    dek = bytearray(32)
    for i in range(32):
        dek[i] = shares[i] ^ shares[32 + i] ^ shares[64 + i] ^ shares[96 + i]
    return bytes(dek)


class Pack:
    def __init__(self, path, keys, pin):
        self.data = open(path, 'rb').read()
        magic, ver, cs, cc, fc = struct.unpack('<IIIII', self.data[:20])
        if magic != MAGIC:
            raise SystemExit('%s: not a ZPK pack' % path)
        self.ver, self.cs = ver, cs
        io_, self.total = struct.unpack('<QQ', self.data[20:36])
        if zlib.crc32(self.data[:36]) & 0xffffffff != struct.unpack('<I', self.data[36:40])[0]:
            raise SystemExit('%s: header crc' % path)
        idx = self.data[io_:]
        self.chunks = [struct.unpack('<QII', idx[i * 16:(i + 1) * 16]) for i in range(cc)]
        off = cc * 16
        self.files = {}
        for _ in range(fc):
            po, pl, st, ln, c, _z = struct.unpack('<IIQQII', idx[off:off + 32]); off += 32
            self.files_meta = getattr(self, 'files_meta', []) + [(po, pl, st, ln)]
        pool = idx[off:]
        self.entries = {}
        for po, pl, st, ln in self.files_meta:
            self.entries[pool[po:po + pl].decode('utf-8')] = (st, ln)
        self.aes = None
        if ver == 3:
            self.aes = AESGCM(dek_for(keys, os.path.basename(path).replace('.pack', ''), pin))
        self._cache = {}

    def chunk(self, i):
        if i in self._cache:
            return self._cache[i]
        o, l, crc = self.chunks[i]
        blob = self.data[o:o + l]
        if self.aes is not None:
            aad = ('v3|%s|%d|%08x' % (os.path.basename(self.path_id), i, crc & 0xffffffff)).encode('ascii')
            blob = self.aes.decrypt(blob[:12], blob[12:], aad)
        filt = LZ or [{'id': lzma.FILTER_LZMA2, 'dict_size': self.cs}]
        out = lzma.decompress(blob, format=lzma.FORMAT_RAW, filters=filt)
        if zlib.crc32(out) & 0xffffffff != crc & 0xffffffff:
            raise SystemExit('chunk %d crc mismatch' % i)
        if len(self._cache) > 6:
            self._cache.clear()
        self._cache[i] = out
        return out

    def read(self, path):
        st, ln = self.entries[path]
        parts = []
        pos, end = st, st + ln
        while pos < end:
            i = pos // self.cs
            base = i * self.cs
            out = self.chunk(i)
            take = min(end, base + len(out)) - pos
            parts.append(out[pos - base: pos - base + take])
            pos += take
        return b''.join(parts)


CONTENT_KEYS = ('m', 'matn', 'meaning', 'text', 'body', 'content', 'tafsir', 'tarjama', 'translation')
PAIR = re.compile(r'"([A-Za-z_]{1,12})"\s*:\s*"((?:[^"\\]|\\.)*)"')


def words(text):
    n = 0
    for tok in TASH.sub('', text).split():
        if ARAB.search(tok):
            n += 1
    return n


COMMENT = re.compile(r'/\*.*?\*/', re.S)
STRING = re.compile(r'"((?:[^"\\]|\\.)*)"')


def matn_words(text):
    """The one legal count: Arabic tokens inside the content (matn) fields only, keys and titles excluded.

    Two data shapes exist in the tree. Object-form files carry named fields (`"m": "..."`), so only the content keys
    count. Array-form files carry bare pairs (`["title","body"],...`) with no keys at all: there every string literal
    is content, so all of them count. Without the array branch an array-form file scored 0 on both sides of the
    comparison and a real 7,211-character cut passed the gate.
    """
    n = 0
    hits = [(k, v) for k, v in PAIR.findall(text) if k in CONTENT_KEYS]
    if hits:
        for _k, v in hits:
            n += words(v.replace('\\n', ' ').replace('\\"', '"'))
        return n
    body = COMMENT.sub(' ', text)
    for v in STRING.findall(body):
        n += words(v.replace('\\n', ' ').replace('\\"', '"'))
    return n


def measure(path, keys, pin, pack_id):
    p = Pack(path, keys, pin)
    p.path_id = pack_id
    p.entries = p.entries  # keep
    out = {}
    for name in p.entries:
        try:
            raw = p.read(name)
        except Exception as e:
            out[name] = -1
            continue
        try:
            txt = raw.decode('utf-8')
        except UnicodeDecodeError:
            txt = raw.decode('utf-8', 'ignore')
        m = matn_words(txt)
        a = words(txt)
        out[name] = (m, a, 'matn' if m else 'all')
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--baseline', required=True)
    ap.add_argument('--candidate', required=True)
    ap.add_argument('--xml', required=True)
    ap.add_argument('--baseline-tsv', default='')
    ap.add_argument('--keys', default='app/src/main/assets/keys.bin')
    ap.add_argument('--pin', default=PIN)
    ap.add_argument('--id', default='')
    ap.add_argument('--accepted', default='', help='file of "<path>\\t<reason>" entries whose all-drop was ruled on')
    a = ap.parse_args()
    keys = load_keys(a.keys)
    pid = a.id or os.path.basename(a.candidate).replace('.pack', '')
    base = measure(a.baseline, keys, a.pin, a.id or os.path.basename(a.baseline).replace('.pack', ''))
    cand = measure(a.candidate, keys, a.pin, pid)
    if a.baseline_tsv:
        lines = ['# entry\twords_matn\twords_all\trule   (legal count = words_matn: Arabic tokens inside content fields only)']
        lines += ['%s\t%d\t%d\t%s' % (k, base[k][0], base[k][1], base[k][2]) for k in sorted(base)]
        open(a.baseline_tsv, 'w', encoding='utf-8').write('\n'.join(lines) + '\n')
    gone = [k for k in base if k not in cand]
    dropped = [(k, base[k][0], cand[k][0]) for k in base
               if k in cand and cand[k][0] >= 0 and cand[k][0] < base[k][0]]
    dropped_all = [(k, base[k][1], cand[k][1]) for k in base
                   if k in cand and cand[k][1] >= 0 and cand[k][1] < base[k][1]]
    accepted = []
    if a.accepted and os.path.exists(a.accepted):
        acc = {}
        for line in open(a.accepted, encoding='utf-8'):
            line = line.rstrip('\n')
            if not line.strip() or line.startswith('#'):
                continue
            parts = line.split('\t')
            acc[parts[0]] = parts[1] if len(parts) > 1 else ''
        accepted = [(k, b, c) for k, b, c in dropped_all if k in acc]
        dropped_all = [(k, b, c) for k, b, c in dropped_all if k not in acc]
    bad = [k for k, v in cand.items() if v[0] < 0]
    added = [k for k in cand if k not in base]
    ok = not gone and not dropped and not dropped_all and not bad
    msg = ('entries baseline %d candidate %d | gone %d | dropped(matn) %d | dropped(all) %d | accepted(all) %d | unreadable %d | new %d'
           % (len(base), len(cand), len(gone), len(dropped), len(dropped_all), len(accepted), len(bad), len(added)))
    print(msg)
    for k in gone[:20]: print('  GONE', k)
    for k, b, c in dropped[:20]: print('  DROPPED(matn) %s: %d -> %d' % (k, b, c))
    for k, b, c in dropped_all[:20]: print('  DROPPED(all) %s: %d -> %d' % (k, b, c))
    for k, b, c in accepted: print('  ACCEPTED(all) %s: %d -> %d' % (k, b, c))
    for k in bad[:20]: print('  UNREADABLE', k)
    print('V17', 'PASS' if ok else 'FAIL')
    with open(a.xml, 'w', encoding='utf-8') as f:
        f.write('<?xml version="1.0" encoding="UTF-8"?>\n')
        f.write('<testsuite name="v17_pack_noregress" tests="1" failures="%d" errors="0">\n' % (0 if ok else 1))
        f.write('  <testcase name="everyEntryKeepsItsWordCount" classname="v17">\n')
        f.write('    <system-out>%s</system-out>\n' % msg)
        if not ok:
            detail = 'gone=%s dropped_matn=%s dropped_all=%s unreadable=%s' % (gone[:20], dropped[:20], dropped_all[:20], bad[:20])
            f.write('    <failure message="%s">%s</failure>\n' % (msg.replace('"', "'"), detail.replace('<', '&lt;')))
        f.write('  </testcase>\n</testsuite>\n')
    sys.exit(0 if ok else 1)


if __name__ == '__main__':
    main()
