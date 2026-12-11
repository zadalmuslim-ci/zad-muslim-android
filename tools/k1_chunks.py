import struct, lzma, time, zlib, statistics, sys
p = sys.argv[1]
with open(p,'rb') as f:
    h = f.read(40)
    magic, ver, cs, cc, fc = struct.unpack('<IIIII', h[:20])
    io, total = struct.unpack('<QQ', h[20:36])
    f.seek(io)
    idx = f.read(cc*16)
    offs = [struct.unpack_from('<QiI', idx, i*16) for i in range(cc)]
    res = []
    for i, (o, l, crc) in enumerate(offs):
        f.seek(o)
        comp = f.read(l)
        t = time.perf_counter()
        ok = False
        outlen = -1
        try:
            out = lzma.decompress(comp, format=lzma.FORMAT_RAW,
                                  filters=[{'id': lzma.FILTER_LZMA2, 'dict_size': cs}])
            ok = (zlib.crc32(out) & 0xffffffff) == crc
            outlen = len(out)
        except Exception as e:
            out = b''
        ms = (time.perf_counter() - t) * 1000
        res.append((i, ms, l, ok, outlen))
print(f"pack={p} cs={cs:,} chunks={cc} total_uncompressed={total:,}")
bad = [(i, ok, outlen) for (i, ms, l, ok, outlen) in res if not ok]
print("bad chunks:", bad)
good = [r for r in res if r[3]]
ms = [r[1] for r in good]
print(f"decoded ok={len(good)}/{cc}  ms median={statistics.median(ms):.1f} min={min(ms):.1f} max={max(ms):.1f} sum={sum(ms):.0f}")
print("per-chunk ms:", ' '.join(f"{r[1]:.0f}" for r in res))
