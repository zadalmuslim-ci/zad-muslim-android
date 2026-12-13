#!/usr/bin/env bash
# tools/verify_apk.sh — one command, every number measured from the APK's own bytes.
#
#   tools/verify_apk.sh <apk> [options]
#
#   --expect-bytes N  --expect-sha256 HEX  --expect-version-name S  --expect-version-code N
#   --expect-cert-sha256 HEX  --expect-books N  --expect-sections N  --expect-letters N
#   --expect-screens N
#   --screens TSV        id<TAB>probe[<TAB>ACTIVE|REMOVED]  (checked against the APK's strings)
#   --misspellings TSV   wrong<TAB>right                    (known wrong forms, counted in UI strings)
#   --source-root DIR --source-map TSV   key<TAB>relative-source-path (word coverage per book)
#   --catalogue TSV      key<TAB>...      (every key must still be a book row in the APK)
#   --prev-apk APK       the versionCode must be greater than this earlier APK's
#   --min-version-code N the versionCode floor
#   --write-missing-books PATH  write the no-text key list this APK implies, in the
#                               exact one-key-per-line format the app reads
#   --out DIR  --json  --explain  --quiet
#
# Rules this command obeys:
#   * every number comes from the bytes of the APK passed here; no tree, no log, no env var;
#   * a missing input is reported as MISSING, never as 0, and MISSING fails;
#   * every metric prints the command or formula that produced it (--explain);
#   * exit 0 = PASS, 1 = FAIL, 2 = usage, 3 = a required input file is absent.
#
# Requires bash and python3. Nothing else: no aapt2, no apksigner, no Android SDK.
set -euo pipefail

usage() { sed -n '2,27p' "$0"; }

case "${1-}" in
  ''|-h|--help) usage; exit 2 ;;
esac

if ! PY=$(command -v python3); then
  echo "FAIL: python3 is not on PATH, so nothing can be measured" >&2
  exit 1
fi

exec "$PY" - "$@" <<'PY_VERIFY_APK_END'
#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""verify_apk — every number measured from the shipped APK's own bytes.

Nothing here reads a build tree, a previous log, an environment variable or a cached
report. A value that cannot be measured is reported as MISSING (never 0) and MISSING fails.
Every metric carries the command or formula that produced it.

Exit codes: 0 = PASS, 1 = FAIL, 2 = usage error, 3 = a required input file is absent.
"""

import argparse
import csv
import hashlib
import io
import json
import lzma
import os
import re
import struct
import sys
import zipfile
import zlib

CHUNK = 1 << 20


# --------------------------------------------------------------------------- report


class ReadError(Exception):
    """A content entry exists but its bytes cannot be read."""


class HardError(Exception):
    def __init__(self, mid, message):
        super().__init__(message)
        self.mid = mid
        self.message = message


def need(cond, mid, message):
    if not cond:
        raise HardError(mid, message)


GATES = {
    'apk.bytes': 'G630', 'apk.sha256': 'G630',
    'sig.verified': 'G631',
    'perms.camera': 'G632', 'perms.microphone': 'G632',
    'books.state_missing': 'G633', 'books.state_missing_volume': 'G633',
    'books.state_unreachable': 'G633', 'books.state_read_error': 'G633',
    'books.state_bad_parse': 'G633',
    'books.state_section_mismatch': 'G634',
    'books.orphan_content_files': 'G635',
    'books.missing_list_stale': 'G636', 'books.missing_list_undeclared': 'G636',
    'version.code_floor': 'G637', 'version.code_increase': 'G637',
    'keys.pin_in_dex': 'G638',
}


class Report:
    def __init__(self, apk):
        self.rows = []
        self.apk = apk

    def add(self, mid, value, method, status='INFO', expected=None, note=''):
        self.rows.append({'id': mid, 'gate': GATES.get(mid, ''), 'value': value, 'method': method,
                          'status': status, 'expected': expected, 'note': note})

    def failures(self):
        return [r for r in self.rows if r['status'] == 'FAIL']

    def missing(self):
        return [r for r in self.rows if r['status'] == 'MISSING']


def cmp_status(value, expected):
    if expected is None:
        return 'INFO'
    return 'PASS' if value == expected else 'FAIL'


# --------------------------------------------------------------------------- hashing


def sha256_file(path):
    h = hashlib.sha256()
    n = 0
    with open(path, 'rb') as f:
        while True:
            b = f.read(CHUNK)
            if not b:
                break
            n += len(b)
            h.update(b)
    return n, h.hexdigest()


# --------------------------------------------------------------------------- zip / signing


def find_eocd(data):
    n = len(data)
    for i in range(n - 22, max(0, n - 65557 - 22) - 1, -1):
        if data[i:i + 4] == b'PK\x05\x06':
            clen = struct.unpack_from('<H', data, i + 20)[0]
            if i + 22 + clen == n:
                return i
    return None


def apk_signing_block(data, cd_off):
    if cd_off < 32 or data[cd_off - 16:cd_off] != b'APK Sig Block 42':
        return None
    size = struct.unpack_from('<Q', data, cd_off - 24)[0]
    start = cd_off - (size + 8)
    if start < 0 or struct.unpack_from('<Q', data, start)[0] != size:
        return None
    pairs = {}
    p = start + 8
    while p < cd_off - 24:
        ln = struct.unpack_from('<Q', data, p)[0]
        pid = struct.unpack_from('<I', data, p + 8)[0]
        pairs[pid] = data[p + 12:p + 8 + ln]
        p += 8 + ln
    return start, pairs


def lp(buf, p):
    n = struct.unpack_from('<I', buf, p)[0]
    return buf[p + 4:p + 4 + n], p + 4 + n


def lp_seq(buf):
    out = []
    p = 0
    while p < len(buf):
        v, p = lp(buf, p)
        out.append(v)
    return out


def der(b, i=0):
    tag = b[i]
    i += 1
    ln = b[i]
    i += 1
    if ln & 0x80:
        k = ln & 0x7f
        ln = int.from_bytes(b[i:i + k], 'big')
        i += k
    return tag, i, ln


def cert_spki_tlv(cert):
    t, i, _l = der(cert, 0)
    need(t == 0x30, 'sig.cert', 'certificate is not an ASN.1 SEQUENCE')
    t, j, l2 = der(cert, i)
    need(t == 0x30, 'sig.cert', 'tbsCertificate is not a SEQUENCE')
    p = j
    t3, k, l3 = der(cert, p)
    if t3 == 0xA0:
        p = k + l3
        t3, k, l3 = der(cert, p)
    p = k + l3
    for _ in range(4):
        t4, k4, l4 = der(cert, p)
        p = k4 + l4
    t5, k5, l5 = der(cert, p)
    need(t5 == 0x30, 'sig.cert', 'subjectPublicKeyInfo is not a SEQUENCE')
    return cert[p:k5 + l5]


def rsa_pub_from_spki(spki):
    t, i, _l = der(spki, 0)
    t2, j, l2 = der(spki, i)
    t3, k, l3 = der(spki, j + l2)
    need(t3 == 0x03, 'sig.pubkey', 'public key is not a BIT STRING')
    body = spki[k + 1:k + l3]
    t4, n, _l4 = der(body, 0)
    need(t4 == 0x30, 'sig.pubkey', 'RSAPublicKey is not a SEQUENCE')
    t5, n1, l1 = der(body, n)
    mod = int.from_bytes(body[n1:n1 + l1], 'big')
    t6, n2, l2b = der(body, n1 + l1)
    exp = int.from_bytes(body[n2:n2 + l2b], 'big')
    return mod, exp


DIGESTINFO = {'sha256': bytes.fromhex('3031300d060960864801650304020105000420'),
              'sha512': bytes.fromhex('3051300d060960864801650304020305000440')}


def rsa_pkcs1_verify(mod, exp, sig, digest, hname):
    k = (mod.bit_length() + 7) // 8
    if len(sig) != k:
        return False, 'signature is %d bytes, modulus is %d' % (len(sig), k)
    s = int.from_bytes(sig, 'big')
    if s >= mod:
        return False, 'signature value >= modulus'
    em = pow(s, exp, mod).to_bytes(k, 'big')
    t = DIGESTINFO[hname] + digest
    pad = k - len(t) - 3
    if pad < 8:
        return False, 'modulus too short'
    want = b'\x00\x01' + b'\xff' * pad + b'\x00' + t
    return (em == want), ('' if em == want else 'EMSA-PKCS1-v1_5 mismatch')


ALGS = {0x0101: ('rsa-pss', 'sha256'), 0x0102: ('rsa-pss', 'sha512'),
        0x0103: ('rsa-pkcs1', 'sha256'), 0x0104: ('rsa-pkcs1', 'sha512'),
        0x0201: ('ecdsa', 'sha256'), 0x0202: ('ecdsa', 'sha512'),
        0x0301: ('dsa', 'sha256')}


def chunk_digests(sec, hname):
    out = []
    for off in range(0, len(sec), CHUNK):
        c = sec[off:off + CHUNK]
        h = hashlib.new(hname)
        h.update(b'\xa5')
        h.update(struct.pack('<I', len(c)))
        h.update(c)
        out.append(h.digest())
    return out


def apk_content_digest(sections, hname):
    chs = []
    for sec in sections:
        chs.extend(chunk_digests(sec, hname))
    h = hashlib.new(hname)
    h.update(b'\x5a')
    h.update(struct.pack('<I', len(chs)))
    for c in chs:
        h.update(c)
    return h.digest()


def parse_scheme_block(value, v3):
    total = struct.unpack_from('<I', value, 0)[0]
    need(total == len(value) - 4, 'sig.block',
         'signer sequence declares %d bytes, block holds %d' % (total, len(value) - 4))
    signers = []
    p = 4
    while p < len(value):
        s, p = lp(value, p)
        sd, q = lp(s, 0)
        rec = {'signed_data': sd}
        if v3:
            rec['min_sdk'] = struct.unpack_from('<I', s, q)[0]
            q += 4
            rec['max_sdk'] = struct.unpack_from('<I', s, q)[0]
            q += 4
        sigs, q = lp(s, q)
        pk, q = lp(s, q)
        need(q == len(s), 'sig.block', 'signer has %d trailing bytes' % (len(s) - q))
        digests, r = lp(sd, 0)
        certs, r = lp(sd, r)
        rec['digests'] = []
        for d in lp_seq(digests):
            alg = struct.unpack_from('<I', d, 0)[0]
            dg, _ = lp(d, 4)
            rec['digests'].append((alg, dg))
        rec['certs'] = lp_seq(certs)
        rec['signatures'] = []
        for sg in lp_seq(sigs):
            alg = struct.unpack_from('<I', sg, 0)[0]
            sv, _ = lp(sg, 4)
            rec['signatures'].append((alg, sv))
        rec['public_key'] = pk
        signers.append(rec)
    return signers


# --------------------------------------------------------------------------- AXML


RES_STRING_POOL_TYPE = 0x0001
RES_XML_TYPE = 0x0003
RES_XML_START_ELEMENT_TYPE = 0x0102
RES_XML_END_ELEMENT_TYPE = 0x0103
UTF8_FLAG = 0x100


def string_pool(data, off):
    typ, hsz, _size, count, _sc, flags, sstart, _st = struct.unpack_from('<HHIIIIII', data, off)
    need(typ == RES_STRING_POOL_TYPE, 'axml.pool', 'no string pool at offset %d' % off)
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


def parse_axml(data):
    typ, hsz, _size = struct.unpack_from('<HHI', data, 0)
    need(typ == RES_XML_TYPE, 'manifest', 'AndroidManifest.xml is not binary XML (0x%04x)' % typ)
    off = hsz
    pool = None
    elements = []
    depth = 0
    while off + 8 <= len(data):
        ctyp, chsz, csize = struct.unpack_from('<HHI', data, off)
        if csize < 8:
            break
        if ctyp == RES_STRING_POOL_TYPE:
            pool = string_pool(data, off)
        elif ctyp == RES_XML_START_ELEMENT_TYPE:
            ext = off + chsz
            _ns, name, astart, asize, acount = struct.unpack_from('<iiHHH', data, ext)
            attrs = []
            for i in range(acount):
                a = ext + astart + i * asize
                ans, aname, araw, _tsz, _r0, dtype, adata = struct.unpack_from('<iiIHBBI', data, a)
                attrs.append({'name': pool[aname] if aname < len(pool) else None,
                              'raw': pool[araw] if araw != 0xFFFFFFFF and araw < len(pool) else None,
                              'type': dtype, 'data': adata})
            elements.append({'depth': depth,
                             'name': pool[name] if name < len(pool) else None, 'attrs': attrs})
            depth += 1
        elif ctyp == RES_XML_END_ELEMENT_TYPE:
            depth -= 1
        off += csize
    return elements


def attr(el, name):
    for a in el['attrs']:
        if a['name'] == name:
            return a['raw'] if a['raw'] is not None else a['data']
    return None


def arsc_strings(data):
    typ, hsz, _size = struct.unpack_from('<HHI', data, 0)
    need(typ == 0x0002, 'arsc', 'resources.arsc is not a resource table (0x%04x)' % typ)
    off = hsz
    while off + 8 <= len(data):
        ctyp, _chsz, csize = struct.unpack_from('<HHI', data, off)
        if csize < 8:
            break
        if ctyp == RES_STRING_POOL_TYPE:
            return string_pool(data, off)
        off += csize
    raise HardError('arsc', 'resources.arsc has no global string pool')


def uleb(d, p):
    r = 0
    s = 0
    while True:
        b = d[p]
        p += 1
        r |= (b & 0x7f) << s
        if not b & 0x80:
            return r, p
        s += 7


def dex_strings(data):
    need(data[:4] == b'dex\n', 'dex', 'classes.dex has no dex magic')
    count, off = struct.unpack_from('<II', data, 56)
    need(off + 4 * count <= len(data), 'dex', 'string_ids out of range')
    out = []
    for i in range(count):
        so = struct.unpack_from('<I', data, off + 4 * i)[0]
        need(so < len(data), 'dex', 'string_data_off out of range')
        _n, p = uleb(data, so)
        end = data.index(b'\x00', p)
        out.append(data[p:end].decode('utf-8', 'replace'))
    return out


# --------------------------------------------------------------------------- ZPK pack


class Zpk:
    def __init__(self, blob, name):
        self.name = name
        self.b = blob
        need(len(blob) >= 40, 'pack', '%s: shorter than a ZPK header' % name)
        magic, _ver, cs, cc, fc, io, total, hcrc = struct.unpack_from('<IIIIIQQI', blob, 0)
        need(magic == 0x314B505A, 'pack', '%s: bad ZPK magic' % name)
        need(zlib.crc32(blob[:36]) & 0xFFFFFFFF == hcrc, 'pack', '%s: header CRC mismatch' % name)
        self.chunk = cs
        self.total = total
        ia = blob[io:]
        need(len(ia) >= 4, 'pack', '%s: index truncated' % name)
        need(zlib.crc32(ia[:-4]) & 0xFFFFFFFF == struct.unpack('<I', ia[-4:])[0],
             'pack', '%s: index CRC mismatch' % name)
        self.cOff, self.cLen, self.cCrc = [], [], []
        p = 0
        for _ in range(cc):
            o, l, c = struct.unpack_from('<QII', ia, p)
            p += 16
            self.cOff.append(o)
            self.cLen.append(l)
            self.cCrc.append(c)
        self.files = {}
        pool = cc * 16 + fc * 32
        for _ in range(fc):
            po, pl, st, ln, fcrc, _pad = struct.unpack_from('<IIQQII', ia, p)
            p += 32
            self.files[ia[pool + po:pool + po + pl].decode('utf-8')] = (st, ln, fcrc)
        self._cache = {}

    def chunk_at(self, n):
        if n in self._cache:
            return self._cache[n]
        want = self.total - n * self.chunk if n == len(self.cOff) - 1 else self.chunk
        comp = self.b[self.cOff[n]:self.cOff[n] + self.cLen[n]]
        out = lzma.decompress(comp, format=lzma.FORMAT_RAW,
                              filters=[{'id': lzma.FILTER_LZMA2, 'dict_size': self.chunk}])
        need(len(out) == want, 'pack', '%s chunk %d: %d bytes, expected %d'
             % (self.name, n, len(out), want))
        need(zlib.crc32(out) & 0xFFFFFFFF == self.cCrc[n], 'pack', '%s chunk %d CRC' % (self.name, n))
        if len(self._cache) > 8:
            self._cache.clear()
        self._cache[n] = out
        return out

    def read(self, name):
        st, ln, fcrc = self.files[name]
        out = bytearray()
        pos, left = st, ln
        while left > 0:
            ci, o = pos // self.chunk, pos % self.chunk
            c = self.chunk_at(ci)
            take = min(left, len(c) - o)
            out += c[o:o + take]
            pos += take
            left -= take
        data = bytes(out)
        need(zlib.crc32(data) & 0xFFFFFFFF == fcrc, 'pack', '%s entry %s CRC' % (self.name, name))
        return data


# --------------------------------------------------------------------------- book data


ARABIC = re.compile(r'[\u0600-\u06FF]')
WORD = re.compile(r'[\u0600-\u06FF]+')
DEC = json.JSONDecoder()
MARK_BRACKET = re.compile(r'(?:DB|window)\.[\w.]+\["[^"]*"\]\s*=')
MARK_PLAIN = re.compile(r'(?:DB|window)\.[\w.]+\s*=')
LZ = 'assets/vol/data/oi_lz/'


def js_value(text, marker=None):
    m = (marker or MARK_BRACKET).search(text) or MARK_PLAIN.search(text)
    if not m:
        return None, 'no data assignment found'
    try:
        val, _end = DEC.raw_decode(text, m.end())
    except ValueError as e:
        return None, 'JSON decode failed: %s' % e
    return val, ''


def count_sections(shape, val):
    if isinstance(val, list):
        if shape == 'blocks':
            return sum(len(it['blocks']) for it in val)
        if shape == 'mutun':
            return sum(len(it['items']) for it in val)
        if shape == 'nested':
            return sum(len(inner) for inner in val)
        return len(val)
    if isinstance(val, dict):
        if isinstance(val.get('secs'), list):
            return len(val['secs'])
        if shape == 'had' and isinstance(val.get('h'), list):
            return len(val['h'])
        if shape == 'azkar' and isinstance(val.get('chapters'), list):
            return sum(len(c.get('items') or []) for c in val['chapters'] if isinstance(c, dict))
        if shape == 'ayah':
            return len(val)
        raise ValueError('object without "secs"')
    raise ValueError('neither a list nor an object')


def count_letters(val):
    total = 0
    stack = [val]
    while stack:
        x = stack.pop()
        if isinstance(x, str):
            total += len(x)
        elif isinstance(x, list):
            stack.extend(x)
        elif isinstance(x, dict):
            stack.extend(x.values())
    return total


# --------------------------------------------------------------------------- steps


def manifest_version_code(path):
    with zipfile.ZipFile(path) as z:
        if 'AndroidManifest.xml' not in z.namelist():
            return None
        els = parse_axml(z.read('AndroidManifest.xml'))
    return attr(els[0], 'versionCode') if els else None


def step_zip(rep, args, ctx):
    try:
        zf = zipfile.ZipFile(args.apk)
    except zipfile.BadZipFile as e:
        raise HardError('apk.zip', 'not a readable ZIP archive: %s' % e)
    ctx['zf'] = zf
    ctx['names'] = zf.namelist()


def step_size(rep, args, ctx):
    size, digest = sha256_file(args.apk)
    ctx['size'] = size
    rep.add('apk.bytes', size, 'stat -c %%s %s' % args.apk,
            cmp_status(size, args.expect_bytes), args.expect_bytes)
    rep.add('apk.sha256', digest, 'sha256sum %s' % args.apk,
            cmp_status(digest, args.expect_sha256), args.expect_sha256)


def step_signature(rep, args, ctx):
    with open(args.apk, 'rb') as f:
        data = f.read()
    ctx['data'] = data
    eocd = find_eocd(data)
    need(eocd is not None, 'apk.zip', 'no ZIP End of Central Directory record in the file')
    comment = struct.unpack_from('<H', data, eocd + 20)[0]
    need(eocd + 22 + comment == len(data), 'apk.zip',
         'EOCD is followed by %d bytes of data' % (len(data) - eocd - 22 - comment))
    total, _ = struct.unpack_from('<HH', data, eocd + 8)
    cd_size, cd_off = struct.unpack_from('<II', data, eocd + 12)
    need(cd_off + cd_size == eocd, 'apk.zip', 'central directory does not end at the EOCD')
    rep.add('apk.zip_entries', total,
            'total-entries field of the EOCD record at offset %d of %s' % (eocd + 10, args.apk), 'INFO')

    sb = apk_signing_block(data, cd_off)
    need(sb is not None, 'sig.block', 'no APK signing block immediately before the central directory')
    sb_start, pairs = sb
    eocd_sec = bytearray(data[eocd:])
    struct.pack_into('<I', eocd_sec, 16, sb_start)   # v2 spec: CD offset field = signing block offset
    sections = [data[0:sb_start], data[cd_off:cd_off + cd_size], bytes(eocd_sec)]

    schemes = {}
    for pid, label in ((0x7109871a, 'v2'), (0xf05368c0, 'v3')):
        if pid in pairs:
            schemes[label] = parse_scheme_block(pairs[pid], label == 'v3')
    need(bool(schemes), 'sig.scheme',
         'no APK Signature Scheme v2/v3 block (signing block ids: %s)'
         % ', '.join('0x%08x' % k for k in pairs))
    rep.add('sig.schemes', '+'.join(sorted(schemes)),
            'ID-value pairs in the APK signing block: %s' % ', '.join('0x%08x' % k for k in pairs), 'INFO')

    prints = []
    notes = []
    ok_all = True
    for label in sorted(schemes):
        for i, signer in enumerate(schemes[label], 1):
            tag = '%s signer %d' % (label, i)
            need(signer['certs'], 'sig.cert', '%s has no certificate' % tag)
            cert = signer['certs'][0]
            prints.append((tag, hashlib.sha256(cert).hexdigest()))
            spki = cert_spki_tlv(cert)
            need(spki == signer['public_key'], 'sig.pubkey',
                 '%s: certificate public key differs from the signer public key' % tag)
            ok = False
            for alg, sig in signer['signatures']:
                need(alg in ALGS, 'sig.alg', '%s: unknown signature algorithm 0x%08x' % (tag, alg))
                kind, hname = ALGS[alg]
                if kind != 'rsa-pkcs1':
                    notes.append('%s: algorithm 0x%08x (%s) not implemented here' % (tag, alg, kind))
                    continue
                mod, exp = rsa_pub_from_spki(spki)
                good, why = rsa_pkcs1_verify(mod, exp, sig,
                                             hashlib.new(hname, signer['signed_data']).digest(), hname)
                if not good:
                    notes.append('%s: signature over signed data FAILED (%s)' % (tag, why))
                    continue
                got = apk_content_digest(sections, hname)
                want = [d for a, d in signer['digests'] if a == alg]
                need(want, 'sig.digest', '%s: no content digest for algorithm 0x%08x' % (tag, alg))
                if got != want[0]:
                    notes.append('%s: content digest mismatch (file %s, signed data %s)'
                                 % (tag, got.hex(), want[0].hex()))
                    continue
                notes.append('%s: signature over signed data OK, APK content digest %s OK'
                             % (tag, hname))
                ok = True
                break
            ok_all = ok_all and ok
    rep.add('sig.verified', 'YES' if ok_all else 'NO', ' | '.join(notes),
            'PASS' if ok_all else 'FAIL')
    if prints:
        fp = prints[0][1]
        rep.add('sig.cert_sha256', fp,
                'sha256 over the DER bytes of the first X.509 certificate in the %s signed data'
                % prints[0][0].split()[0], cmp_status(fp, args.expect_cert_sha256),
                args.expect_cert_sha256)
        rep.add('sig.cert_sha256_all', ','.join(p for _t, p in prints),
                'one sha256 per signer, in signing block order', 'INFO')

    ctx['data'] = data


def step_manifest(rep, args, ctx):
    zf, names = ctx['zf'], ctx['names']
    need('AndroidManifest.xml' in names, 'manifest', 'APK has no AndroidManifest.xml')
    els = parse_axml(zf.read('AndroidManifest.xml'))
    need(els and els[0]['name'] == 'manifest', 'manifest',
         'first element of the manifest is %r' % (els[0]['name'] if els else None))
    root = els[0]
    rep.add('manifest.package', attr(root, 'package'), 'manifest <manifest package="...">', 'INFO')
    vcode = attr(root, 'versionCode')
    vname = attr(root, 'versionName')
    rep.add('version.code', vcode, 'manifest <manifest android:versionCode>',
            cmp_status(vcode, args.expect_version_code), args.expect_version_code)
    rep.add('version.name', vname, 'manifest <manifest android:versionName>',
            cmp_status(vname, args.expect_version_name), args.expect_version_name)
    if args.min_version_code is not None:
        ok = isinstance(vcode, int) and vcode >= args.min_version_code
        rep.add('version.code_floor', vcode if isinstance(vcode, int) else 'MISSING',
                'manifest versionCode must be >= %d' % args.min_version_code,
                'PASS' if ok else 'FAIL', args.min_version_code)
    if args.prev_apk:
        prev = manifest_version_code(args.prev_apk)
        ok = isinstance(vcode, int) and isinstance(prev, int) and vcode > prev
        rep.add('version.code_increase', vcode if isinstance(vcode, int) else 'MISSING',
                'this APK\'s versionCode (%s) must be greater than the previous APK\'s (%s), '
                'both read from their own manifests' % (vcode, prev),
                'PASS' if ok else 'FAIL', None if prev is None else prev + 1)
    sdks = [e for e in els if e['name'] == 'uses-sdk']
    rep.add('version.min_sdk', attr(sdks[0], 'minSdkVersion') if sdks else 'MISSING',
            'manifest <uses-sdk android:minSdkVersion>', 'INFO')

    perms = sorted(set(attr(e, 'name') for e in els
                       if e['name'] in ('uses-permission', 'uses-permission-sdk-23')
                       and attr(e, 'name')))
    rep.add('perms.count', len(perms), 'distinct <uses-permission> names in AndroidManifest.xml', 'INFO')
    rep.add('perms.list', ' '.join(perms) if perms else '(none)', 'every permission name, sorted', 'INFO')
    cam = [p for p in perms if p == 'android.permission.CAMERA']
    mic = [p for p in perms if p in ('android.permission.RECORD_AUDIO',
                                     'android.permission.CAPTURE_AUDIO_OUTPUT')]
    rep.add('perms.camera', ','.join(cam) or 'NONE',
            'exact match on android.permission.CAMERA', 'FAIL' if cam else 'PASS')
    rep.add('perms.microphone', ','.join(mic) or 'NONE',
            'exact match on RECORD_AUDIO or CAPTURE_AUDIO_OUTPUT', 'FAIL' if mic else 'PASS')

    acts = [attr(e, 'name') for e in els if e['name'] == 'activity' and attr(e, 'name')]
    alias = [attr(e, 'name') for e in els if e['name'] == 'activity-alias' and attr(e, 'name')]
    rep.add('screens.activities', len(acts), '<activity android:name>: %s' % ', '.join(acts), 'INFO')
    rep.add('screens.aliases', len(alias), '<activity-alias>: %s' % ', '.join(alias), 'INFO')


def step_strings(rep, args, ctx):
    zf, names = ctx['zf'], ctx['names']
    need('resources.arsc' in names, 'arsc', 'APK has no resources.arsc')
    res = arsc_strings(zf.read('resources.arsc'))
    res_ar = set(s for s in res if ARABIC.search(s))
    dex_files = sorted(n for n in names if re.match(r'classes\d*\.dex$', n))
    need(dex_files, 'dex', 'APK has no classes*.dex')
    dex_all = []
    for n in dex_files:
        dex_all.extend(dex_strings(zf.read(n)))
    dex_ar = set(s for s in dex_all if ARABIC.search(s))
    union = res_ar | dex_ar
    ctx['all_strings'] = set(dex_all) | set(res)
    ctx['dex_all'] = dex_all
    ctx['arabic_union'] = union
    rep.add('strings.arsc_total', len(set(res)),
            'distinct strings in the resources.arsc global string pool', 'INFO')
    rep.add('strings.arsc_arabic', len(res_ar),
            'distinct resources.arsc strings containing U+0600-U+06FF', 'INFO')
    rep.add('strings.dex_total', len(set(dex_all)),
            'distinct strings in the string_ids table of %s' % ', '.join(dex_files), 'INFO')
    rep.add('strings.dex_arabic', len(dex_ar),
            'distinct dex strings containing U+0600-U+06FF', 'INFO')
    rep.add('strings.arabic_unique', len(union),
            'size of the union of the two Arabic sets above', 'INFO')


def step_keys(rep, args, ctx):
    """G638: the shipped keys.bin against the pin that sits inside the same APK."""
    zf, names = ctx['zf'], ctx['names']
    kb = [n for n in names if n.endswith('keys.bin')]
    if not kb:
        rep.add('keys.present', 'MISSING', 'APK has no assets/keys.bin', 'MISSING')
        return
    blob = zf.read(kb[0])
    kb_sha = hashlib.sha256(blob).hexdigest()
    hex64 = set(x for x in ctx['dex_all'] if re.match(r'^[0-9a-f]{64}$', x))
    in_dex = kb_sha in hex64
    rep.add('keys.bytes', len(blob), 'size of %s inside the APK' % kb[0], 'INFO')
    rep.add('keys.sha256', kb_sha, 'sha256sum of %s inside the APK' % kb[0], 'INFO')
    rep.add('keys.pin_in_dex', 'YES' if in_dex else 'NO',
            'is that sha256 one of the %d 64-hex constants in the APK dex' % len(hex64),
            'PASS' if in_dex else 'FAIL',
            note='' if in_dex else 'the dex pins a different hash than the shipped keys.bin')


def step_screens(rep, args, ctx):
    if not args.screens:
        rep.add('screens.in_apk', 'MISSING',
                'no --screens list given; nothing to check screens against', 'MISSING')
        return
    rows = read_tsv(args.screens)
    want = [(r[0], r[1] if len(r) > 1 else '') for r in rows
            if len(r) >= 2 and not (len(r) >= 3 and r[2].strip().upper() == 'REMOVED')]
    need(want, 'screens.file', '%s has no id/probe rows' % args.screens)
    all_str = ctx['all_strings']
    present = [s for s, _p in want if s in all_str]
    absent = [s for s, _p in want if s not in all_str]
    probe_absent = [s for s, p in want if s in all_str and p and p not in all_str]
    rep.add('screens.declared', len(want),
            'rows in %s whose status is not REMOVED' % args.screens, 'INFO')
    rep.add('screens.in_apk', len(present),
            'declared screen ids that appear as an exact string in the APK dex or resources.arsc',
            cmp_status(len(present), args.expect_screens), args.expect_screens)
    rep.add('screens.not_in_apk', len(absent),
            'declared screen ids with no exact string in the APK', 'INFO',
            note=', '.join(absent[:40]))
    rep.add('screens.probe_not_in_apk', len(probe_absent),
            'screens whose id is in the APK but whose probe text is not an exact string', 'INFO',
            note=', '.join(probe_absent[:40]))


def step_spelling(rep, args, ctx):
    if not args.misspellings:
        rep.add('spell.known_wrong_strings', 'MISSING',
                'no --misspellings list given; no spelling count can be made', 'MISSING')
        return
    wrong = [r[0].strip() for r in read_tsv(args.misspellings) if r and r[0].strip()]
    need(wrong, 'spell.file', '%s has no wrong-form rows' % args.misspellings)
    ui = sorted(ctx['arabic_union'])
    hits = []
    for s in ui:
        for w in wrong:
            if w in s:
                hits.append((w, s))
                break
    rep.add('spell.known_wrong_strings', len(hits),
            '%d wrong forms from %s matched against the %d unique Arabic UI strings'
            % (len(wrong), args.misspellings, len(ui)), 'INFO')
    with open(os.path.join(args.out, 'spelling_hits.tsv'), 'w', encoding='utf-8') as f:
        for w, s in hits:
            f.write('%s\t%s\n' % (w, s.replace('\n', ' ')))


def step_books(rep, args, ctx):
    zf, names = ctx['zf'], ctx['names']
    need('assets/oi_books.json' in names, 'books.catalogue', 'APK has no assets/oi_books.json')
    books = json.loads(zf.read('assets/oi_books.json').decode('utf-8')).get('books')
    need(isinstance(books, list), 'books.catalogue', 'oi_books.json carries no books list')
    missing_txt = set()
    if 'assets/MISSING_BOOKS.txt' in names:
        missing_txt = set(x.strip() for x in
                          zf.read('assets/MISSING_BOOKS.txt').decode('utf-8').split('\n') if x.strip())
    else:
        rep.add('books.missing_books_file', 'MISSING', 'APK has no assets/MISSING_BOOKS.txt', 'FAIL')

    packs = []
    for n in sorted(names):
        if n.startswith('assets/') and n.endswith('.pack'):
            packs.append((n, Zpk(zf.read(n), n)))
    rep.add('books.packs', ', '.join('%s(%d entries)' % (n, len(p.files)) for n, p in packs) or 'NONE',
            'ZPK1 packs found in assets/, header and index CRC verified', 'INFO')

    src_map = {}
    if args.source_map:
        for r in read_tsv(args.source_map):
            if len(r) >= 2:
                src_map[r[0]] = r[1]

    rows = []
    counts = dict(OK=0, DECLARED_NO_TEXT=0, HIDDEN_NO_TEXT=0, MISSING=0, UNREACHABLE=0,
                  MISSING_VOLUME=0, BAD_PARSE=0, READ_ERROR=0, SECTION_MISMATCH=0)
    tot = dict(vols=0, secs=0, secs_declared=0, letters=0, bytes=0)
    used = set()
    bad = {}
    for b in books:
        key = b['key']
        ents = book_entries(zf, names, packs, b)
        present = [e for e in ents if e['bytes'] is not None]
        for e in present:
            if e['resolved']:
                used.add(e['resolved'])
        for e in ents:
            if e['app_state'] == 'READ_ERROR':
                used.add(e['path'])
        shape = b.get('shape')
        sections = letters = vols = 0
        declared_sections = 0
        mismatch = []
        hasher = hashlib.sha256()
        err = ''
        for e in present:
            try:
                raw = lzma.decompress(e['bytes']) if e['path'].endswith('.lzma') else e['bytes']
            except Exception as ex:
                err = '%s: decompress failed (%s)' % (e['path'], ex)
                break
            val, why = js_value(raw.decode('utf-8', 'replace'))
            if val is None:
                err = '%s: %s' % (e['path'], why)
                break
            try:
                got = count_sections(shape, val)
            except (ValueError, KeyError) as ex:
                err = '%s: %s' % (e['path'], ex)
                break
            sections += got
            want = e.get('declared_sections')
            if want is not None:
                declared_sections += want
                if got != want:
                    mismatch.append('%s: %d sections, index declares %d' % (e['path'], got, want))
            letters += count_letters(val)
            vols += 1
            hasher.update(b'FILE\0' + e['path'].encode() + b'\0')
            hasher.update(struct.pack('<Q', len(raw)))
            hasher.update(raw)

        read_err = [e for e in ents if e['app_state'] == 'READ_ERROR']
        state = 'OK'
        if read_err:
            state = 'READ_ERROR'
            err = '; '.join(e.get('error', '') for e in read_err)
        elif err:
            state = 'BAD_PARSE'
        elif not present and any(e.get('declares') for e in ents):
            state = 'MISSING_VOLUME'
        elif not present:
            if key in missing_txt or b.get('pending') or b.get('unavailable'):
                state = 'DECLARED_NO_TEXT'
            elif b.get('hidden'):
                state = 'HIDDEN_NO_TEXT'
            else:
                state = 'MISSING'
        elif any(e['app_state'] == 'UNREACHABLE' for e in ents):
            state = 'UNREACHABLE'
        elif mismatch:
            state = 'SECTION_MISMATCH'
            err = '; '.join(mismatch[:4])
        elif any(e['app_state'] == 'MISSING' for e in ents):
            state = 'MISSING_VOLUME'
        counts[state] += 1
        if state in ('MISSING', 'UNREACHABLE', 'MISSING_VOLUME', 'BAD_PARSE', 'READ_ERROR',
                     'SECTION_MISMATCH'):
            note = err
            if not note:
                ask = ['vol %d: %s' % (e['vid'], e['app_path']) for e in ents
                       if e['app_state'] in ('MISSING', 'UNREACHABLE')]
                have = ['vol %d: %s' % (e['vid'], e['path']) for e in ents
                        if e['app_state'] == 'UNREACHABLE']
                note = 'app reads ' + ' | '.join(ask[:6])
                if have:
                    note += ' ; bytes sit at ' + ' | '.join(have[:6])
            bad.setdefault(state, []).append('%s (%s)' % (key, note))

        complete = 'NO_SOURCE'
        if key in src_map:
            sp = os.path.join(args.source_root, src_map[key])
            if not os.path.isfile(sp):
                complete = 'SOURCE_MISSING'
                bad.setdefault('SOURCE_MISSING', []).append('%s (%s)' % (key, sp))
            else:
                with open(sp, encoding='utf-8', errors='replace') as f:
                    src_words = set(WORD.findall(f.read()))
                got = set()
                for e in present:
                    try:
                        raw = lzma.decompress(e['bytes']) if e['path'].endswith('.lzma') else e['bytes']
                        got |= set(WORD.findall(raw.decode('utf-8', 'replace')))
                    except Exception:
                        continue
                complete = ('%.4f%%' % (100.0 * len(src_words & got) / len(src_words))
                            if src_words else 'EMPTY_SOURCE')

        rows.append(dict(key=key, state=state, volumes_declared=len(ents), volumes_present=vols,
                         sections_declared=declared_sections,
                         sections=sections, letters=letters,
                         sha256=hasher.hexdigest() if present else '', complete=complete,
                         name=b.get('name') or '', app_path=ents[0]['app_path'] if ents else ''))
        if present:
            tot['vols'] += vols
            tot['secs'] += sections
            tot['secs_declared'] += declared_sections
            tot['letters'] += letters
            tot['bytes'] += sum(len(e['bytes']) for e in present)

    cols = ['key', 'state', 'volumes_declared', 'volumes_present', 'sections', 'sections_declared',
            'letters', 'sha256', 'complete', 'name', 'app_path']
    with open(os.path.join(args.out, 'books.tsv'), 'w', encoding='utf-8') as f:
        f.write('\t'.join(cols) + '\n')
        for r in rows:
            f.write('\t'.join(str(r[c]) for c in cols) + '\n')

    rep.add('books.rows', len(rows), 'one output row per entry of assets/oi_books.json books[]',
            cmp_status(len(rows), args.expect_books), args.expect_books)
    rep.add('books.with_text', counts['OK'],
            'rows whose every declared volume resolves, decompresses and parses', 'INFO')
    rep.add('books.with_content', sum(1 for r in rows if r['sha256']),
            'rows that carry content bytes at all, reachable or not', 'INFO')
    rep.add('books.declared_no_text', counts['DECLARED_NO_TEXT'],
            'no content, and listed in assets/MISSING_BOOKS.txt or flagged pending/unavailable', 'INFO')
    rep.add('books.hidden_no_text', counts['HIDDEN_NO_TEXT'],
            'no content, not declared, but hidden from the library', 'INFO')
    rep.add('books.volumes', tot['vols'], 'content entries resolved and parsed, all books', 'INFO')
    rep.add('books.sections', tot['secs'],
            'sum of per-book section counts over %d books / %d volumes (rule per shape: list length, '
            'secs length, block or item count)' % (sum(1 for r in rows if r['sha256']), tot['vols']),
            cmp_status(tot['secs'], args.expect_sections), args.expect_sections)
    rep.add('books.sections_declared', tot['secs_declared'],
            'sum of the section counts the books\' own _idx tables declare for the volumes that shipped', 'INFO')
    rep.add('books.letters', tot['letters'],
            'sum over the same %d books / %d volumes of the characters in every string value parsed '
            '(titles and bodies)' % (sum(1 for r in rows if r['sha256']), tot['vols']),
            cmp_status(tot['letters'], args.expect_letters), args.expect_letters)
    rep.add('books.content_bytes', tot['bytes'],
            'sum of the bytes of every resolved content entry inside the APK', 'INFO')
    for state in ('MISSING', 'UNREACHABLE', 'MISSING_VOLUME', 'BAD_PARSE', 'READ_ERROR',
                  'SECTION_MISMATCH', 'SOURCE_MISSING'):
        n = len(bad.get(state, []))
        rep.add('books.state_%s' % state.lower(), n, 'books whose row state is %s' % state,
                'FAIL' if n else 'PASS', note='; '.join(bad.get(state, []))[:800])

    if args.catalogue:
        keys = [r[0] for r in read_tsv(args.catalogue) if r and r[0]]
        have = set(r['key'] for r in rows)
        gone = [k for k in keys if k not in have]
        rep.add('books.catalogue_missing', len(gone),
                '%d keys from %s checked against the oi_books.json keys' % (len(keys), args.catalogue),
                'FAIL' if gone else 'PASS', note=', '.join(gone[:40]))

    no_text = sorted(r['key'] for r in rows
                     if r['state'] in ('DECLARED_NO_TEXT', 'HIDDEN_NO_TEXT', 'MISSING'))
    if args.write_missing_books:
        # Same shape the app reads (MissingBooks.list: one key per line, trimmed, no header),
        # so the generated file replaces assets/MISSING_BOOKS.txt without a code change.
        with open(args.write_missing_books, 'w', encoding='utf-8') as f:
            for k in no_text:
                f.write(k + '\n')
        rep.add('books.missing_list_written', len(no_text),
                'one key per line, the format MissingBooks.list() reads in OiLib.kt:597, '
                'written to %s' % args.write_missing_books, 'INFO')
    if 'assets/MISSING_BOOKS.txt' in names:
        listed = set(x.strip() for x in
                     zf.read('assets/MISSING_BOOKS.txt').decode('utf-8').split('\n') if x.strip())
        rows_keys = set(r['key'] for r in rows)
        listed_rows = listed & rows_keys
        stale = sorted(listed_rows - set(no_text))
        undeclared = sorted(set(no_text) - listed_rows)
        rep.add('books.missing_list_stale', len(stale),
                'entries of assets/MISSING_BOOKS.txt that name a book this APK does carry text for',
                'FAIL' if stale else 'PASS', note=', '.join(stale[:30]))
        rep.add('books.missing_list_undeclared', len(undeclared),
                'books with no content that assets/MISSING_BOOKS.txt does not list',
                'FAIL' if undeclared else 'PASS', note=', '.join(undeclared[:30]))
        rep.add('books.missing_list_foreign_keys', len(listed - rows_keys),
                'entries of assets/MISSING_BOOKS.txt that are not a book row at all', 'INFO',
                note=', '.join(sorted(listed - rows_keys)[:30]))

    claimed = set(used)
    for b in books:
        for v in (b.get('supersededVolumes') or []):
            claimed.add(LZ + v + '.lzma')
    orphans = [n for n in names
               if n.startswith(LZ) and n.endswith('.lzma') and not n.endswith('_idx.lzma')
               and n not in claimed]
    rep.add('books.orphan_content_files', len(orphans),
            'assets/vol/data/oi_lz/*.lzma files that no book row resolves to and that are not '
            'declared superseded', 'FAIL' if orphans else 'PASS', note=', '.join(orphans[:40]))


# --------------------------------------------------------------------------- book resolution


def volume_path(key, parts, vid):
    if parts:
        pk = parts[vid - 1].split('|')[0].strip() if vid - 1 < len(parts) else key
        return LZ + pk + '01.lzma'
    return LZ + key + ('0%d' % vid if vid < 10 else '%d' % vid) + '.lzma'


def fetch(zf, names, packs, path):
    """Bytes of one content entry, or None when the path is not in the APK.

    A path that is present but cannot be read (corrupt entry, CRC mismatch) raises
    ReadError so the caller can name the book instead of silently treating it as absent.
    """
    for _pname, pk in packs:
        if path in pk.files:
            try:
                return pk.read(path)
            except HardError:
                raise
            except Exception as ex:
                raise ReadError('%s: pack entry unreadable (%s)' % (path, ex))
    if path in names:
        try:
            return zf.read(path)
        except Exception as ex:
            raise ReadError('%s: zip entry unreadable (%s)' % (path, ex))
    return None


def resolve_declared(zf, names, packs, p):
    cands = ['assets/' + p, 'assets/vol/' + p]
    base = os.path.basename(p)
    cands += ['assets/vol/' + base, 'assets/' + base]
    for c in cands:
        b = fetch(zf, names, packs, c)
        if b is not None:
            return c, b
    return None, None


def load_idx(zf, names, packs, key, parts):
    keys = [p.split('|')[0].strip() for p in parts] if parts else [key]
    out = []
    for k in keys:
        try:
            raw = fetch(zf, names, packs, LZ + k + '_idx.lzma')
        except ReadError:
            raw = None
        if raw is None:
            continue
        try:
            text = lzma.decompress(raw).decode('utf-8')
        except Exception:
            text = raw.decode('utf-8', 'replace')
        val, _why = js_value(text, re.compile(r'DB\.oiIdx\["[^"]*"\]\s*='))
        if not isinstance(val, list):
            continue
        for v in val:
            if isinstance(v, dict) and 'id' in v:
                out.append((int(v['id']), len(v.get('secs') or [])))
    return out


def book_entries(zf, names, packs, book):
    """One entry per volume the book declares, with the path the app itself asks for.

    App rule (OiPaths.volumePath + dbKeys): data/oi_lz/<key><id>.lzma, zero padded to two
    digits below ten, or data/oi_lz/<partkey>01.lzma for a part book. A book that declares
    its own file list is read from that list.
    """
    key = book['key']
    parts = book.get('parts') or []
    direct = book.get('files') or []
    out = []
    if direct:
        for i, p in enumerate(direct, 1):
            try:
                path, b = resolve_declared(zf, names, packs, p)
            except ReadError as ex:
                out.append({'vid': i, 'path': p, 'resolved': None, 'bytes': None,
                            'app_path': p, 'app_state': 'READ_ERROR', 'error': str(ex)})
                continue
            out.append({'vid': i, 'path': path or p, 'resolved': path, 'bytes': b,
                        'app_path': p, 'app_state': 'FOUND' if b is not None else 'MISSING'})
        return out
    idx = load_idx(zf, names, packs, key, parts)
    declares = bool(idx)
    declared = {vid: n for vid, n in idx}
    if not idx:
        ids = list(range(1, max(int(book.get('n') or 1), 1) + 1))
    else:
        ids = [vid for vid, _n in idx]
    for i, vid in enumerate(ids, 1):
        p = volume_path(key, parts, vid)
        try:
            b = fetch(zf, names, packs, p)
        except ReadError as ex:
            out.append({'vid': vid, 'path': p, 'resolved': None, 'bytes': None,
                        'app_path': p, 'app_state': 'READ_ERROR', 'error': str(ex),
                        'declares': declares})
            continue
        if b is not None:
            out.append({'vid': vid, 'path': p, 'resolved': p, 'bytes': b,
                        'app_path': p, 'app_state': 'FOUND', 'declares': declares,
                        'declared_sections': declared.get(vid)})
            continue
        alt = None
        for cand in (LZ + '%s%02d.lzma' % (key, i), LZ + '%s%d.lzma' % (key, i)):
            if fetch(zf, names, packs, cand) is not None:
                alt = cand
                break
        out.append({'vid': vid, 'path': alt or p, 'resolved': alt,
                    'bytes': fetch(zf, names, packs, alt) if alt else None,
                    'app_path': p, 'app_state': 'UNREACHABLE' if alt else 'MISSING',
                    'declares': declares, 'declared_sections': declared.get(vid)})
    return out


# --------------------------------------------------------------------------- io helpers


def read_tsv(path):
    rows = []
    with open(path, encoding='utf-8') as f:
        for line in f:
            line = line.rstrip('\n').rstrip('\r')
            if not line or line.startswith('#'):
                continue
            rows.append(line.split('\t'))
    return rows


STEPS = [('zip', step_zip), ('size', step_size), ('signature', step_signature), ('manifest', step_manifest),
         ('strings', step_strings), ('keys', step_keys), ('screens', step_screens), ('spelling', step_spelling),
         ('books', step_books)]


def main(argv):
    ap = argparse.ArgumentParser(prog='verify_apk.sh')
    ap.add_argument('apk')
    ap.add_argument('--expect-bytes', type=int)
    ap.add_argument('--expect-sha256')
    ap.add_argument('--expect-version-name')
    ap.add_argument('--expect-version-code', type=int)
    ap.add_argument('--prev-apk')
    ap.add_argument('--min-version-code', type=int)
    ap.add_argument('--write-missing-books')
    ap.add_argument('--expect-cert-sha256')
    ap.add_argument('--expect-books', type=int)
    ap.add_argument('--expect-sections', type=int)
    ap.add_argument('--expect-letters', type=int)
    ap.add_argument('--expect-screens', type=int)
    ap.add_argument('--screens')
    ap.add_argument('--misspellings')
    ap.add_argument('--source-root')
    ap.add_argument('--source-map')
    ap.add_argument('--catalogue')
    ap.add_argument('--out')
    ap.add_argument('--json', action='store_true')
    ap.add_argument('--explain', action='store_true')
    ap.add_argument('--quiet', action='store_true')
    args = ap.parse_args(argv[1:])

    for flag, path in (('--screens', args.screens), ('--misspellings', args.misspellings),
                       ('--source-map', args.source_map), ('--catalogue', args.catalogue),
                       ('--prev-apk', args.prev_apk)):
        if path is not None and not os.path.isfile(path):
            sys.stderr.write('MISSING INPUT: %s %s\n' % (flag, path))
            return 3
    if args.source_map and not args.source_root:
        sys.stderr.write('MISSING INPUT: --source-map needs --source-root\n')
        return 3
    if not os.path.isfile(args.apk):
        sys.stderr.write('MISSING INPUT: APK %s\n' % args.apk)
        return 3

    if not args.out:
        args.out = os.path.join(os.path.dirname(os.path.abspath(args.apk)), 'verify_apk_out')
    os.makedirs(args.out, exist_ok=True)

    rep = Report(args.apk)
    ctx = {}
    for name, fn in STEPS:
        try:
            fn(rep, args, ctx)
        except HardError as e:
            rep.add(e.mid, 'MISSING', '%s step aborted: %s' % (name, e.message), 'FAIL')
        except (zipfile.BadZipFile, OSError, ValueError, KeyError, IndexError) as e:
            rep.add('%s.error' % name, 'MISSING', '%s step aborted: %s: %s'
                    % (name, type(e).__name__, e), 'FAIL')

    rep.add('apk.out_dir', args.out, 'directory holding books.tsv, report.json, spelling_hits.tsv',
            'INFO')

    fails = [r for r in rep.rows if r['status'] in ('FAIL', 'MISSING')]
    verdict = 'PASS' if not fails else 'FAIL'
    payload = {'apk': os.path.abspath(args.apk), 'verdict': verdict,
               'metrics': rep.rows, 'failures': len(fails), 'missing': len(rep.missing())}
    with open(os.path.join(args.out, 'report.json'), 'w', encoding='utf-8') as f:
        json.dump(payload, f, ensure_ascii=False, indent=1)

    if args.json:
        json.dump(payload, sys.stdout, ensure_ascii=False, indent=1)
        sys.stdout.write('\n')
    else:
        w = max(len(r['id']) for r in rep.rows) + 2
        for r in rep.rows:
            if args.quiet and r['status'] not in ('FAIL', 'MISSING'):
                continue
            line = '%-*s %-14s %s' % (w, r['id'], str(r['value'])[:90], r['status'])
            if r['gate']:
                line = r['gate'] + ' ' + line
            if r['expected'] is not None:
                line += '  expected=%s' % r['expected']
            print(line)
            if args.explain:
                print(' ' * w + 'method: ' + r['method'])
                if r['note']:
                    print(' ' * w + 'note:   ' + str(r['note'])[:600])
        print('')
        print('verdict: %s   failures=%d   missing=%d' % (verdict, len(fails), len(rep.missing())))
        if fails:
            print('failed: ' + ', '.join(r['id'] for r in fails))
        print('artifacts: ' + args.out)
    return 0 if verdict == 'PASS' else 1


if __name__ == '__main__':
    sys.exit(main(sys.argv))

PY_VERIFY_APK_END
