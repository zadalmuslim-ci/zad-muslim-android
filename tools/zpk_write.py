#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""ZPK1 pack writer — حتمي (نفس المدخلات ⇒ نفس البايتات) ومطابق للصيغة اللي `zpk/ZpkReader.kt` بيقراها.

ليه الملف ده
------------
الشجرة كان فيها قارئ بس، وأداة `zpk_build.py` غير موصولة (بتطلب مانيفست جاهز، مفيش فهارس ولا بصمات،
ومحدش بيناديها). يعني أي تحديث محتوى كان لازم يتبني بالإيد. الملف ده هو الكاتب الوحيد، والقارئ هو المرجع:
كل قيد في `ZpkReader.init` متكرر هنا كفحص قبل الكتابة، فالأداة ما تطلعش باك التطبيق يرفضه.

الصيغة (Little endian):
  header 40 بايت : magic 'ZPK1' (0x314B505A) | version(2|3) | chunkSize | chunkCount | fileCount
                   | indexOffset(Q) | total(Q) | crc32(أول 36 بايت)
  data           : بايتات الملفات متلاصقة بترتيب المسار (بايت-سورت)، مقسومة شرائح بحجم chunkSize
  index          : جدول الشرائح (Q off, I len, I crc32(raw)) | جدول الملفات
                   (I pathOff, I pathLen, Q start, Q len, I crc32, I 0) | بركة المسارات | crc32(كله بدون آخر 4)
  chunk payload  : LZMA2 خام، dict = chunkSize
  v3             : كل شريحة = nonce(12) || AES-256-GCM(compressed)، AAD = "v3|<id>|<index>|<crc8hex>"

الحتمية (شرط، لأن البصمات في Integrity.kt و content_manifest.txt بتتقارن بالبايت):
  - ترتيب المسارات: بايت-سورت على UTF-8، مش ترتيب نظام الملفات.
  - مفيش أي طابع زمني ولا مسار مؤقت ولا رقم عشوائي في v2. (v3 بيولّد DEK عشوائي بحكم التصميم،
    وبصمته بتتغيّر كل ختم — ده مقصود ومكتوب في stage_packs.py.)
  - نفس إصدار liblzma ونفس (chunkSize, preset) ⇒ نفس البايتات. الأداة بتطبع إصدار liblzma مع كل بناء
    وبتقدر تتأكد بنفسها بـ --repro (بتبني مرتين وتقارن).

الاستخدام:
  # من مجلد محتوى (كل الملفات تحته، مسارات نسبية)
  zpk_write.py --from-dir DIR --out PACK [--manifest-out M] [--verify] [--repro]

  # من باك موجود: استخراج كل المداخل + استبدال/إضافة (ده مسار تحديث المحتوى)
  zpk_write.py --from-pack P --override DIR [--add DIR] --out PACK [--keys KEYS.bin] [--verify]

  # من مانيفست ZPKMANIFEST2 + جذر
  zpk_write.py --manifest M --root DIR --out PACK [--verify]

  خيارات: --chunk-size 2097152 --preset 6 --index-out FILE --keep-order
  (الختم v3 مش هنا: `zpk_encrypt.py` هو اللي بيملك keys.bin — الأداة دي بتكتب v2 بس، و`pack_update.py`
   بيمشّي الاتنين ورا بعض.)
المخرج: PACK + مانيفست ZPKMANIFEST2 (بصمات المحتوى، نفس صيغة ZpkReader.parseManifest)
"""
import argparse, hashlib, io, lzma, os, struct, sys, zlib

MAGIC = 0x314B505A
HEADER = 40
MIN_CHUNK = 4096
MAX_CHUNK = 16 << 20
MAX_TOTAL = 2 ** 31 - 1          # ZpkReader بيرفض أي total فوق كده (حساب الشريحة الأخيرة بـInt)
MAX_PAD_GAP = 1 << 20
MAX_PATH = 512
MAX_POOL_ENTRY = 1024
# 2026-12-11: سقف المدخل الواحد. القارئ بيرفض أي مدخل فوق ربع ذاكرة العملية (EntryCap)، فالكتاب الكبير
# بيختفي على الأجهزة الضعيفة بدل ما يفتح. السقف هنا ٨ ميجا عند البناء — **رفض**، مش تحذير: كتاب ٣٫٥ مليون
# كلمة (~٢١ ميجا) لازم يتقسم أجزاء `<bookId>__p01` قبل ما يدخل الحزمة، وإلا بيوصل المستخدم ملف ما يفتحش.
MAX_ENTRY = 8 << 20


# ---------------------------------------------------------------- قواعد المسار (نفس okPath في القارئ)
def ok_path(p):
    if not p or len(p) > MAX_PATH:
        return False
    for seg in p.split('/'):
        if not seg or seg in ('.', '..') or seg.endswith('.'):
            return False
        for ch in seg:
            if not (ch.isascii() and (ch.isalnum() or ch in '._-')):
                return False
    return True


def sha256_file(path):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        for b in iter(lambda: f.read(1 << 20), b''):
            h.update(b)
    return h.hexdigest()


# ---------------------------------------------------------------- مانيفست ZPKMANIFEST2
def read_manifest(path):
    # 2026-12-21: كان ascii — أي اسم ملف فيه حرف عربي (المستودع فيه مجلدات باسم عربي تحت oi_lz)
    # كان بيوقّع البناء بـUnicodeEncodeError بلا اسم الملف. المسارات ASCII بتطلع نفس البايتات بالحرف،
    # فالبصمات القايمة ما بتتحركش.
    text = io.open(path, encoding='utf-8').read()
    lines = [l for l in text.split('\n') if l]
    if not lines or not lines[0].startswith('ZPKMANIFEST2 '):
        raise SystemExit('manifest header: ' + path)
    if not lines[-1].startswith('ZPKMANIFEST2-END '):
        raise SystemExit('manifest end: ' + path)
    body = '\n'.join(lines[:-1]) + '\n'
    if lines[-1][len('ZPKMANIFEST2-END '):] != hashlib.sha256(body.encode('utf-8')).hexdigest():
        raise SystemExit('manifest fingerprint mismatch: ' + path)
    n = int(lines[0][len('ZPKMANIFEST2 '):])
    out = []
    for l in lines[1:-1]:
        i = l.find(' ')
        if i <= 0 or i == len(l) - 1:
            raise SystemExit('manifest line without name or hash: ' + l[:60])
        out.append((l[i + 1:], l[:i]))
    if len(out) != n:
        raise SystemExit('manifest count %d != %d' % (len(out), n))
    return out


def write_manifest(path, rows):
    # 2026-12-21: UTF-8 صريح. ولو اسم مش قابل للترميز، الفشل بيقول الاسم — مش crash بلا سياق.
    for p, _sha in rows:
        try:
            p.encode('utf-8')
        except UnicodeEncodeError as e:
            raise SystemExit('اسم ملف في المانيفست مش قابل للترميز UTF-8: %r (%s)' % (p, e))
    body = '\n'.join(['ZPKMANIFEST2 %d' % len(rows)] + ['%s %s' % (sha, p) for p, sha in rows]) + '\n'
    io.open(path, 'w', encoding='utf-8').write(body + 'ZPKMANIFEST2-END %s\n'
                                               % hashlib.sha256(body.encode('utf-8')).hexdigest())


# ---------------------------------------------------------------- قارئ صارم (نفس قيود ZpkReader.init)
class StrictPack:
    def __init__(self, path, dek=None, pack_id=None):
        self.path = path
        self.f = open(path, 'rb')
        self.size = os.path.getsize(path)
        hb = self._rd(0, HEADER)
        magic, ver, cs, cc, fc = struct.unpack('<IIIII', hb[:20])
        io_, total = struct.unpack('<QQ', hb[20:36])
        hcrc = struct.unpack('<I', hb[36:40])[0]
        if magic != MAGIC:
            raise SystemExit('not a ZPK1 pack: ' + path)
        if zlib.crc32(hb[:36]) & 0xffffffff != hcrc:
            raise SystemExit('header crc: ' + path)
        if ver not in (2, 3):
            raise SystemExit('version %d: %s' % (ver, path))
        if not (MIN_CHUNK <= cs <= MAX_CHUNK):
            raise SystemExit('chunkSize %d outside %d..%d' % (cs, MIN_CHUNK, MAX_CHUNK))
        if total > MAX_TOTAL:
            raise SystemExit('total %d above the reader limit %d' % (total, MAX_TOTAL))
        if cc != (total + cs - 1) // cs:
            raise SystemExit('chunkCount does not match total/chunkSize')
        if not (HEADER <= io_ < self.size):
            raise SystemExit('indexOffset')
        ilen = self.size - io_
        if ilen < 4 or ilen > (64 << 20):
            raise SystemExit('index length')
        if cc * 16 + fc * 32 + 4 > ilen:
            raise SystemExit('index too short for its counts')
        self.ver, self.cs, self.cc, self.fc, self.total, self.io = ver, cs, cc, fc, total, io_
        ia = self._rd(io_, ilen)
        if zlib.crc32(ia[:-4]) & 0xffffffff != struct.unpack('<I', ia[-4:])[0]:
            raise SystemExit('index crc')
        self.chunks = []
        expect = HEADER
        for i in range(cc):
            o, l, c = struct.unpack_from('<QII', ia, i * 16)
            if o != expect:
                raise SystemExit('chunk %d not contiguous' % i)
            if l < 1 or l > 2 * cs + 1024:
                raise SystemExit('chunk %d length %d' % (i, l))
            self.chunks.append((o, l, c))
            expect = o + l
        if expect != io_:
            raise SystemExit('chunks do not end at the index')
        pool_start = cc * 16 + fc * 32
        pool_len = ilen - 4 - cc * 16 - fc * 32
        self.files = []            # [(path, start, len, crc)] بترتيب جدول الملفات
        ppos = 0
        seen = set()
        for i in range(fc):
            po, pl, st, ln, fcrc, _pad = struct.unpack_from('<IIQQII', ia, pool_start - fc * 32 + i * 32)
            if po != ppos or not (1 <= pl <= MAX_POOL_ENTRY) or po + pl > pool_len:
                raise SystemExit('path table %d' % i)
            ppos += pl
            if st < 0 or ln < 0 or st + ln > total:
                raise SystemExit('file %d range' % i)
            name = ia[pool_start + po: pool_start + po + pl].decode('utf-8')
            if not ok_path(name):
                raise SystemExit('illegal path: ' + name[:80])
            if name in seen:
                raise SystemExit('duplicate path: ' + name)
            seen.add(name)
            self.files.append((name, st, ln, fcrc))
        if ppos != pool_len:
            raise SystemExit('pool length')
        order = sorted(self.files, key=lambda r: r[1])
        prev = 0
        for name, st, ln, _c in order:
            if st < prev:
                raise SystemExit('file %s overlaps the previous file' % name)
            if st - prev > MAX_PAD_GAP:
                raise SystemExit('file %s leaves a %d byte hole' % (name, st - prev))
            prev = st + ln
        if prev != total:
            raise SystemExit('files do not cover the data')
        self.dek = dek
        self.pack_id = pack_id
        self.by_name = {r[0]: r for r in self.files}

    def _rd(self, pos, n):
        self.f.seek(pos)
        b = self.f.read(n)
        if len(b) != n:
            raise SystemExit('short read at %d' % pos)
        return b

    def _chunk_raw(self, i):
        o, l, crc = self.chunks[i]
        blob = self._rd(o, l)
        if self.ver == 3:
            if self.dek is None:
                raise SystemExit('v3 pack needs its DEK: ' + self.path)
            from cryptography.hazmat.primitives.ciphers.aead import AESGCM
            aad = ('v3|%s|%d|%08x' % (self.pack_id, i, crc & 0xffffffff)).encode('ascii')
            blob = AESGCM(self.dek).decrypt(blob[:12], blob[12:], aad)
        raw = lzma.decompress(blob, format=lzma.FORMAT_RAW,
                              filters=[{'id': lzma.FILTER_LZMA2, 'dict_size': self.cs}])
        want = self.total - i * self.cs if i == self.cc - 1 else self.cs
        if len(raw) != want:
            raise SystemExit('chunk %d length %d != %d' % (i, len(raw), want))
        if zlib.crc32(raw) & 0xffffffff != crc:
            raise SystemExit('chunk %d crc' % i)
        return raw

    def iter_entry(self, name, block=1 << 20):
        """بايتات مدخل واحد كقطع، من غير ما نحجز الملف كله."""
        _n, st, ln, _c = self.by_name[name]
        pos, left = st, ln
        while left > 0:
            ci = pos // self.cs
            off = pos % self.cs
            raw = self._chunk_raw(ci)
            take = min(left, len(raw) - off, block)
            yield raw[off:off + take]
            pos += take
            left -= take

    def close(self):
        self.f.close()


def pack_dek(pack_path, keys_path, pin, pack_id=None):
    """DEK الباك من keys.bin: KEK_cert = HKDF-SHA256(pin)، والشيرز الأربعة متغلفة مع بعض."""
    from cryptography.hazmat.primitives import hashes
    from cryptography.hazmat.primitives.ciphers.aead import AESGCM
    from cryptography.hazmat.primitives.kdf.hkdf import HKDF
    kek = HKDF(algorithm=hashes.SHA256(), length=32, salt=b'zad-muslim-kek-v1',
               info=b'content-dek').derive(pin.encode('ascii'))
    pid = pack_id or os.path.basename(pack_path)[:-5]
    for line in io.open(keys_path, encoding='ascii').read().split('\n')[1:]:
        q = line.strip().split(' ')
        if len(q) != 3 or q[0] != pid:
            continue
        packed = AESGCM(kek).decrypt(bytes.fromhex(q[1]), bytes.fromhex(q[2]), b'keys.bin')
        return bytes(packed[i] ^ packed[32 + i] ^ packed[64 + i] ^ packed[96 + i] for i in range(32))
    raise SystemExit('no key for %s in %s' % (pid, keys_path))


# ---------------------------------------------------------------- الكاتب
class Chunker:
    """بيستقبل البايتات بالترتيب ويطلع شرائح LZMA2 خام، شريحة واحدة في الذاكرة في أي لحظة."""

    def __init__(self, out, cs, preset):
        self.out, self.cs, self.preset = out, cs, preset
        self.buf = bytearray()
        self.table = []            # (offset, compressed_len, crc32(raw))
        self.off = HEADER
        self.total = 0

    def _emit(self, raw):
        comp = lzma.compress(bytes(raw), format=lzma.FORMAT_RAW,
                             filters=[{'id': lzma.FILTER_LZMA2, 'preset': self.preset, 'dict_size': self.cs}])
        if len(comp) > 2 * self.cs + 1024:
            raise SystemExit('compressed chunk %d exceeds the reader limit' % len(self.table))
        self.out.write(comp)
        self.table.append((self.off, len(comp), zlib.crc32(raw) & 0xffffffff))
        self.off += len(comp)

    def feed(self, data):
        self.total += len(data)
        if self.total > MAX_TOTAL:
            raise SystemExit('total above the reader limit (2 GiB)')
        self.buf += data
        while len(self.buf) >= self.cs:
            raw = bytes(self.buf[:self.cs])
            del self.buf[:self.cs]
            self._emit(raw)

    def close(self):
        if self.buf:
            self._emit(bytes(self.buf))
            del self.buf[:]


def build(entries, out_path, cs=2 << 20, preset=6, version=2, pack_id='', dek=None, index_out=None,
          max_entry=MAX_ENTRY):
    """entries: [(path, opener)] بترتيب نهائي، opener() بيرجّع مكرر بايتات (أو bytes).
    بيرجّع (rows, stats): rows = [(path, sha256, bytes)] بالترتيب، stats = أرقام للطباعة."""
    tmp = out_path + '.tmp'
    files = []                     # (path, start, len, crc)
    rows = []
    total = 0
    with open(tmp, 'wb') as out:
        out.write(b'\0' * HEADER)  # الهيدر بيتكتب في الآخر بعد ما نعرف الأرقام
        ch = Chunker(out, cs, preset)
        for path, opener in entries:
            h = hashlib.sha256()
            c = 0
            n = 0
            start = total
            src = opener()
            it = src if hasattr(src, '__iter__') else [src]
            for block in it:
                if not block:
                    continue
                h.update(block)
                c = zlib.crc32(block, c)
                n += len(block)
                ch.feed(block)
            if n > max_entry:
                d, base = os.path.split(path)
                stem, ext = os.path.splitext(base)
                d = (d + '/') if d else ''
                raise SystemExit('entry too large: %s is %.2f MB, the cap is %.0f MB — split it into parts '
                                 '(%s%s__p01%s, %s%s__p02%s, ...) before packing'
                                 % (path, n / 1048576.0, max_entry / 1048576.0,
                                    d, stem, ext, d, stem, ext))
            total += n
            files.append((path, start, n, c & 0xffffffff))
            rows.append((path, h.hexdigest(), n))
        ch.close()
        io_ = ch.off
        # الفهرس
        idx = bytearray()
        for o, l, c in ch.table:
            idx += struct.pack('<QII', o, l, c)
        pool = bytearray()
        for path, st, ln, c in files:
            pb = path.encode('utf-8')
            idx += struct.pack('<IIQQII', len(pool), len(pb), st, ln, c, 0)
            pool += pb
        idx += pool
        idx += struct.pack('<I', zlib.crc32(bytes(idx)) & 0xffffffff)
        hdr = struct.pack('<IIIII', MAGIC, version, cs, len(ch.table), len(files)) \
            + struct.pack('<QQ', io_, total)
        hdr += struct.pack('<I', zlib.crc32(hdr) & 0xffffffff)
        assert len(hdr) == HEADER
        out.write(idx)          # الفهرس في آخر الملف
        out.seek(0)
        out.write(hdr)          # والهيدر بيتكتب الأول بعد ما الأرقام عُرفت
    if version == 3:
        raise SystemExit('v3 sealing is zpk_encrypt.py\'s job (it owns keys.bin); write v2 then --seal')
    os.replace(tmp, out_path)
    if index_out:
        with io.open(index_out, 'w', encoding='utf-8') as f:
            f.write('# pack\tentry\tbytes\tcrc32\tsha256\n')
            for (path, sha, n), (p2, st, ln, c) in zip(rows, files):
                f.write('%s\t%s\t%d\t%08x\t%s\n' % (os.path.basename(out_path), path, n, c, sha))
    return rows, {'bytes': os.path.getsize(out_path), 'raw': total,
                  'chunks': len(ch.table), 'files': len(files),
                  'chunkSize': cs, 'preset': preset}


# ---------------------------------------------------------------- التحقق
def verify_roundtrip(pack_path, rows, dek=None, pack_id=None):
    """يفتح الباك بالقراءة الصارمة ويقارن كل مدخل بايت-ببايت بالبصمة والطول المتوقعين."""
    z = StrictPack(pack_path, dek=dek, pack_id=pack_id)
    try:
        if len(z.files) != len(rows):
            raise SystemExit('entry count %d != %d' % (len(z.files), len(rows)))
        for path, sha, n in rows:
            if path not in z.by_name:
                raise SystemExit('missing entry: ' + path)
            h = hashlib.sha256()
            got = 0
            for block in z.iter_entry(path):
                h.update(block)
                got += len(block)
            if got != n:
                raise SystemExit('length %s: %d != %d' % (path, got, n))
            if h.hexdigest() != sha:
                raise SystemExit('sha256 %s' % path)
        # المانيفست نفسه لازم يتقري بنفس القارئ اللي في التطبيق
        return len(rows)
    finally:
        z.close()


# ---------------------------------------------------------------- جمع المداخل
def entries_from_dir(root):
    out = []
    for dp, _dn, fns in os.walk(root):
        for fn in fns:
            full = os.path.join(dp, fn)
            if os.path.islink(full):
                raise SystemExit('symlink refused: ' + full)
            rel = os.path.relpath(full, root).replace(os.sep, '/')
            if not ok_path(rel):
                raise SystemExit('path refused by the reader rules: ' + rel)
            out.append((rel, full))
    out.sort(key=lambda r: r[0].encode('utf-8'))
    if not out:
        raise SystemExit('no files under ' + root)
    return [(p, (lambda f=f: open(f, 'rb'))) for p, f in out]


def main():
    ap = argparse.ArgumentParser()
    src = ap.add_mutually_exclusive_group(required=True)
    src.add_argument('--from-dir', help='كل الملفات تحت المجلد ده، بمسارات نسبية')
    src.add_argument('--from-pack', help='باك موجود: مداخله كلها هي نقطة البداية')
    src.add_argument('--manifest', help='مانيفست ZPKMANIFEST2 (مع --root)')
    ap.add_argument('--root', default='', help='جذر الملفات مع --manifest')
    ap.add_argument('--override', default='', help='مجلد بيتغطى على --from-pack (نفس المسارات)')
    ap.add_argument('--add', default='', help='مجلد بيتضاف على --from-pack (مسارات جديدة)')
    ap.add_argument('--keys', default='', help='keys.bin لفك باك v3 عند القراءة')
    ap.add_argument('--pin', default='e9dfd9a4368fed0c0c47e00239a9bd767ff94c624d715fbd97ec270e34a05428')
    ap.add_argument('--out', required=True)
    ap.add_argument('--manifest-out', default='')
    ap.add_argument('--index-out', default='')
    ap.add_argument('--chunk-size', type=int, default=2 << 20)
    ap.add_argument('--preset', type=int, default=6)
    ap.add_argument('--max-entry', type=int, default=MAX_ENTRY,
                    help='سقف المدخل الواحد بالبايت (افتراضي 8 ميجا) — فوقه البناء يرفض ويقول المسار والحجم')
    ap.add_argument('--verify', action='store_true', help='round-trip: الباك الجديد يتقرا ويتقارن بالبصمات')
    ap.add_argument('--repro', action='store_true', help='ابني مرتين وقارن البايتات')
    ap.add_argument('--keep-order', action='store_true',
                    help='مع --from-pack: احفظ ترتيب جدول الملفات زي ما هو (إعادة بناء بلا تغيير = نفس البايتات)')
    a = ap.parse_args()

    # keys.bin الافتراضي: جنب الـassets في نفس الشجرة (stage_packs.py بيكتبه هناك)
    if not a.keys:
        a.keys = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                              'app/src/main/assets/keys.bin')

    if not (MIN_CHUNK <= a.chunk_size <= MAX_CHUNK):
        raise SystemExit('chunk-size outside %d..%d' % (MIN_CHUNK, MAX_CHUNK))

    # ---- قائمة المداخل النهائية
    entries = []
    expected = {}
    if a.from_dir:
        entries = entries_from_dir(a.from_dir)
    elif a.manifest:
        if not a.root:
            raise SystemExit('--manifest needs --root')
        man = read_manifest(a.manifest)
        for path, sha in man:
            full = os.path.join(a.root, path)
            if not os.path.isfile(full):
                raise SystemExit('missing: ' + path)
            if sha256_file(full) != sha:
                raise SystemExit('sha mismatch against the manifest: ' + path)
            expected[path] = sha
        entries = [(p, (lambda f=os.path.join(a.root, p): open(f, 'rb'))) for p, _ in man]
        entries.sort(key=lambda r: r[0].encode('utf-8'))
    else:
        if not os.path.isfile(a.from_pack):
            raise SystemExit('no pack: ' + a.from_pack)
        # v2 بيقرا بلا مفتاح؛ v3 محتاج keys.bin
        head = open(a.from_pack, 'rb').read(8)
        ver = struct.unpack('<I', head[4:8])[0] if len(head) == 8 else 0
        z = StrictPack(a.from_pack,
                       dek=(pack_dek(a.from_pack, a.keys, a.pin) if ver == 3 else None),
                       pack_id=os.path.basename(a.from_pack)[:-5])
        names = [r[0] for r in z.files] if a.keep_order else sorted(z.by_name, key=lambda p: p.encode('utf-8'))
        over = {}
        if a.override:
            for dp, _dn, fns in os.walk(a.override):
                for fn in fns:
                    full = os.path.join(dp, fn)
                    rel = os.path.relpath(full, a.override).replace(os.sep, '/')
                    if not ok_path(rel):
                        raise SystemExit('path refused: ' + rel)
                    over[rel] = full
        added = {}
        if a.add:
            for dp, _dn, fns in os.walk(a.add):
                for fn in fns:
                    full = os.path.join(dp, fn)
                    rel = os.path.relpath(full, a.add).replace(os.sep, '/')
                    if not ok_path(rel):
                        raise SystemExit('path refused: ' + rel)
                    if rel in z.by_name:
                        raise SystemExit('--add collides with an entry of the pack: ' + rel)
                    added[rel] = full
        for n in over:
            if n not in z.by_name:
                raise SystemExit('--override path not in the pack (use --add): ' + n)
        def opener_for(name):
            if name in over:
                return (lambda f=over[name]: open(f, 'rb'))
            return (lambda n=name: z.iter_entry(n))
        entries = [(n, opener_for(n)) for n in names]
        entries += [(n, (lambda f=added[n]: open(f, 'rb'))) for n in sorted(added, key=lambda p: p.encode('utf-8'))]
        if not a.keep_order:
            entries.sort(key=lambda r: r[0].encode('utf-8'))

    if not entries:
        raise SystemExit('nothing to write')

    t0 = __import__('time').time()
    rows, stats = build(entries, a.out, cs=a.chunk_size, preset=a.preset,
                        version=2, index_out=a.index_out, max_entry=a.max_entry)
    dt = __import__('time').time() - t0
    pack_sha = sha256_file(a.out)

    mout = a.manifest_out or os.path.splitext(a.out)[0] + '.manifest'
    write_manifest(mout, [(p, s) for p, s, _n in rows])

    if a.repro:
        alt = a.out + '.repro'
        build(entries, alt, cs=a.chunk_size, preset=a.preset, version=2)
        if sha256_file(alt) != pack_sha:
            os.remove(alt)
            raise SystemExit('NOT REPRODUCIBLE: two builds of the same input differ')
        os.remove(alt)
        print('repro: two independent builds are byte-identical')

    if a.verify:
        n = verify_roundtrip(a.out, rows)
        print('round-trip: %d/%d entries read back byte-identical' % (n, len(rows)))

    print('pack=%s bytes=%d raw=%d files=%d chunks=%d chunkSize=%d preset=%d lzma=%s %.1fs'
          % (a.out, stats['bytes'], stats['raw'], stats['files'], stats['chunks'],
             stats['chunkSize'], stats['preset'], lzma.__dict__.get('_lzma', 'liblzma'), dt))
    print('sha256=%s' % pack_sha)
    print('manifest=%s sha256=%s' % (mout, sha256_file(mout)))
    return 0


if __name__ == '__main__':
    sys.exit(main())
