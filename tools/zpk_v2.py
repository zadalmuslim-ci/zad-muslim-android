#!/usr/bin/env python3
"""Independent ZPK v2 reader (mirrors zpk/ZpkReader.kt layout) used to build the bid section reference.

Header (40 bytes LE): magic 0x314B505A, version, chunkSize, chunkCount, fileCount, indexOffset(8), total(8), crc32.
Index at indexOffset: chunkCount*16 (off8, len4, crc4) then fileCount*32 (pathOff4, pathLen4, start8, len8, crc4, pad4)
then the path pool, then crc32 of everything before it.
Chunk payload: LZMA2 raw, dict size = chunkSize.
"""
import json
import lzma
import struct
import sys
import zlib

class Zpk:
    def __init__(self, path):
        self.f = open(path, "rb")
        self.size = self.f.seek(0, 2)
        hb = self._rd(0, 40)
        magic, ver, cs, cc, fc, io, total, hcrc = struct.unpack("<IIIIIQQI", hb)
        assert magic == 0x314B505A, "bad magic"
        assert zlib.crc32(hb[:36]) & 0xFFFFFFFF == hcrc, "header crc"
        self.ver, self.chunkSize, self.total, self.indexOffset = ver, cs, total, io
        ia = self._rd(io, self.size - io)
        assert zlib.crc32(ia[:-4]) & 0xFFFFFFFF == struct.unpack("<I", ia[-4:])[0], "index crc"
        self.cOff, self.cLen, self.cCrc = [], [], []
        p = 0
        for _ in range(cc):
            o, l, c = struct.unpack_from("<QII", ia, p); p += 16
            self.cOff.append(o); self.cLen.append(l); self.cCrc.append(c)
        self.files = {}
        poolStart = cc * 16 + fc * 32
        for _ in range(fc):
            po, pl, st, ln, fcrc, _pad = struct.unpack_from("<IIQQII", ia, p); p += 32
            name = ia[poolStart + po: poolStart + po + pl].decode("utf-8")
            self.files[name] = (st, ln, fcrc)
        self.cache = {}

    def _rd(self, pos, n):
        self.f.seek(pos); b = self.f.read(n)
        assert len(b) == n, "short read"
        return b

    def chunk(self, n):
        if n in self.cache:
            return self.cache[n]
        want = self.total - n * self.chunkSize if n == len(self.cOff) - 1 else self.chunkSize
        comp = self._rd(self.cOff[n], self.cLen[n])
        if self.ver == 3:
            raise SystemExit("v3 pack: this reader only does v2")
        out = lzma.decompress(comp, format=lzma.FORMAT_RAW,
                              filters=[{"id": lzma.FILTER_LZMA2, "dict_size": self.chunkSize}])
        assert len(out) == want, "chunk %d length %d != %d" % (n, len(out), want)
        assert zlib.crc32(out) & 0xFFFFFFFF == self.cCrc[n], "chunk %d crc" % n
        if len(self.cache) > 6:
            self.cache.clear()
        self.cache[n] = out
        return out

    def read(self, name):
        st, ln, _fcrc = self.files[name]
        out = bytearray()
        pos = st
        left = ln
        while left > 0:
            ci = pos // self.chunkSize
            off = pos % self.chunkSize
            c = self.chunk(ci)
            take = min(left, len(c) - off)
            out += c[off:off + take]
            pos += take; left -= take
        return bytes(out)


def main():
    pack = Zpk(sys.argv[1])
    print("version=%d chunkSize=%d chunks=%d files=%d total=%d" % (
        pack.ver, pack.chunkSize, len(pack.cOff), len(pack.files), pack.total))
    bid = sorted(n for n in pack.files if n.startswith("data/bid/"))
    print("bid entries:", len(bid), bid[:3])
    idx_raw = pack.read("data/bid_index.js") if "data/bid_index.js" in pack.files else None
    print("bid_index in pack:", idx_raw is not None)


if __name__ == "__main__":
    main()
