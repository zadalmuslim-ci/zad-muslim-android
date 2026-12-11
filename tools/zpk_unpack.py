#!/usr/bin/env python3
"""ZPK1 v2 unpacker: verify header/index/chunk/file CRCs and extract every entry to a directory.

Usage: python3 zpk_unpack.py PACK OUTDIR [--list]

Prints: version, chunkSize, chunks, files, raw total, per-file count extracted,
and a sha256 of the sorted "path<TAB>sha256" listing (content fingerprint, order-independent).
"""
import hashlib, lzma, os, struct, sys, zlib


class Zpk:
    def __init__(self, path):
        self.f = open(path, 'rb')
        self.size = self.f.seek(0, 2)
        hb = self._rd(0, 40)
        magic, ver, cs, cc, fc, io, total, hcrc = struct.unpack('<IIIIIQQI', hb)
        assert magic == 0x314B505A, 'bad magic'
        assert zlib.crc32(hb[:36]) & 0xFFFFFFFF == hcrc, 'header crc'
        self.ver, self.chunkSize, self.total, self.indexOffset = ver, cs, total, io
        self.chunkCount, self.fileCount = cc, fc
        ia = self._rd(io, self.size - io)
        assert zlib.crc32(ia[:-4]) & 0xFFFFFFFF == struct.unpack('<I', ia[-4:])[0], 'index crc'
        self.cOff, self.cLen, self.cCrc = [], [], []
        p = 0
        for _ in range(cc):
            o, l, c = struct.unpack_from('<QII', ia, p); p += 16
            self.cOff.append(o); self.cLen.append(l); self.cCrc.append(c)
        self.files = {}
        poolStart = cc * 16 + fc * 32
        for _ in range(fc):
            po, pl, st, ln, fcrc, _pad = struct.unpack_from('<IIQQII', ia, p); p += 32
            name = ia[poolStart + po: poolStart + po + pl].decode('utf-8')
            self.files[name] = (st, ln, fcrc)
        self.cache = {}

    def _rd(self, pos, n):
        self.f.seek(pos); b = self.f.read(n)
        assert len(b) == n, 'short read'
        return b

    def chunk(self, n):
        if n in self.cache:
            return self.cache[n]
        want = self.total - n * self.chunkSize if n == len(self.cOff) - 1 else self.chunkSize
        comp = self._rd(self.cOff[n], self.cLen[n])
        out = lzma.decompress(comp, format=lzma.FORMAT_RAW,
                              filters=[{'id': lzma.FILTER_LZMA2, 'dict_size': self.chunkSize}])
        assert len(out) == want, 'chunk %d length %d != %d' % (n, len(out), want)
        assert zlib.crc32(out) & 0xFFFFFFFF == self.cCrc[n], 'chunk %d crc' % n
        if len(self.cache) > 6:
            self.cache.clear()
        self.cache[n] = out
        return out

    def read(self, name):
        st, ln, _ = self.files[name]
        out = bytearray(); pos = st; left = ln
        while left > 0:
            ci = pos // self.chunkSize
            off = pos % self.chunkSize
            c = self.chunk(ci)
            take = min(left, len(c) - off)
            out += c[off:off + take]
            pos += take; left -= take
        return bytes(out)


def main():
    pack_path, outdir = sys.argv[1], sys.argv[2]
    listing = '--list' in sys.argv
    z = Zpk(pack_path)
    print('version=%d chunkSize=%d chunks=%d files=%d raw_total=%d' %
          (z.ver, z.chunkSize, z.chunkCount, z.fileCount, z.total))
    bad = 0
    lines = []
    for name in sorted(z.files):
        data = z.read(name)
        st, ln, fcrc = z.files[name]
        if len(data) != ln or (zlib.crc32(data) & 0xFFFFFFFF) != fcrc:
            bad += 1
            print('FILE_CRC_FAIL %s len=%d/%d' % (name, len(data), ln))
        lines.append('%s\t%s' % (name, hashlib.sha256(data).hexdigest()))
        if listing:
            print('ENTRY %s len=%d' % (name, ln))
        else:
            dst = os.path.join(outdir, name)
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            with open(dst, 'wb') as f:
                f.write(data)
    print('extracted=%d crc_fail=%d' % (len(z.files), bad))
    print('content_fingerprint=%s' % hashlib.sha256('\n'.join(lines).encode('utf-8')).hexdigest())
    print('pack_sha256=%s' % hashlib.sha256(open(pack_path, 'rb').read()).hexdigest())

if __name__ == "__main__":
    main()
