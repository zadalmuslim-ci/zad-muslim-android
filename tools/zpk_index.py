#!/usr/bin/env python3
"""Read a ZPK1 v2 pack index (path -> offset/len/crc) without unpacking the whole file."""
import struct, zlib, sys, lzma, os

MAGIC = 0x314B505A


class Pack:
    def __init__(self, path):
        self.f = open(path, 'rb')
        hdr = self.f.read(40)
        magic, ver, cs, nchunks, nfiles = struct.unpack('<IIIII', hdr[:20])
        if magic != MAGIC:
            sys.exit('not a ZPK1 pack')
        idx_off, total = struct.unpack('<QQ', hdr[20:36])
        crc = struct.unpack('<I', hdr[36:40])[0]
        if zlib.crc32(hdr[:36]) & 0xFFFFFFFF != crc:
            sys.exit('header crc mismatch')
        self.ver, self.chunk, self.nchunks, self.nfiles, self.total = ver, cs, nchunks, nfiles, total
        self.f.seek(idx_off)
        index = self.f.read(os.path.getsize(path) - idx_off)
        off = 0
        self.chunks = []
        for _ in range(nchunks):
            o, l, c = struct.unpack('<QII', index[off:off + 16]); off += 16
            self.chunks.append((o, l, c))
        self.files = {}
        self._cc = {}
        for _ in range(nfiles):
            po, pl, start, ln, c, _z = struct.unpack('<IIQQII', index[off:off + 32]); off += 32
            self.files_meta = None
            self.files[(po, pl)] = (start, ln, c)
        pool = index[off:]
        self.entries = {}
        for (po, pl), (start, ln, c) in self.files.items():
            self.entries[pool[po:po + pl].decode('utf-8')] = (start, ln, c)

    def _chunk(self, i):
        if i in self._cc:
            return self._cc[i]
        off, ln, _crc = self.chunks[i]
        self.f.seek(off)
        raw = self.f.read(ln)
        data = lzma.decompress(raw, format=lzma.FORMAT_RAW,
                               filters=[{'id': lzma.FILTER_LZMA2, 'dict_size': self.chunk}])
        if len(self._cc) > 6:
            self._cc.clear()
        self._cc[i] = data
        return data

    def read(self, path):
        """Bytes of one entry: offsets in the index are into the concatenated UNCOMPRESSED stream."""
        start, ln, _c = self.entries[path]
        cs = self.chunk
        out = []
        pos = start
        end = start + ln
        while pos < end:
            i = pos // cs
            data = self._chunk(i)
            base = i * cs
            a = pos - base
            b = min(len(data), end - base)
            out.append(data[a:b])
            pos = base + b
            if b <= a:
                break
        return b''.join(out)


if __name__ == '__main__':
    p = Pack(sys.argv[1])
    print(f'ver={p.ver} chunk={p.chunk} chunks={p.nchunks} files={p.nfiles} total={p.total}')
    for k in list(p.entries)[:5]:
        print(k, p.entries[k])
