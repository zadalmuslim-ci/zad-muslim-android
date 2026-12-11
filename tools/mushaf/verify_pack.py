import sys, struct, lzma, zlib, hashlib, os
b = open(sys.argv[1],"rb").read(); src = sys.argv[2]
magic, ver, cs, ncomp, nfiles, ioff, total, _ = struct.unpack("<IIIIIQQI", b[:40])
assert magic == 0x314B505A and ver == 2, (hex(magic), ver)
assert zlib.crc32(b[:36]) & 0xffffffff == struct.unpack("<I", b[36:40])[0], "header crc"
idx = b[ioff:]; assert zlib.crc32(idx[:-4]) & 0xffffffff == struct.unpack("<I", idx[-4:])[0], "index crc"
q = 0; offs = []
for i in range(ncomp):
    o, cl, crc = struct.unpack("<QII", idx[q:q+16]); q += 16; offs.append((o, cl, crc))
ents = []
for i in range(nfiles):
    po, nl, st, ln, crc, _f = struct.unpack("<IIQQII", idx[q:q+32]); q += 32; ents.append((po, nl, st, ln, crc))
pool = idx[q:len(idx)-4]
blob = b"".join(lzma.decompress(b[o:o+cl], format=lzma.FORMAT_RAW, filters=[{"id": lzma.FILTER_LZMA2, "dict_size": cs}]) for o, cl, crc in offs)
for o, cl, crc in offs:
    d = lzma.decompress(b[o:o+cl], format=lzma.FORMAT_RAW, filters=[{"id": lzma.FILTER_LZMA2, "dict_size": cs}])
    assert zlib.crc32(d) & 0xffffffff == crc, "chunk crc"
assert len(blob) == total, (len(blob), total)
bad = []; names = []
for po, nl, st, ln, crc in ents:
    n = pool[po:po+nl].decode(); names.append(n)
    d = blob[st:st+ln]
    assert zlib.crc32(d) & 0xffffffff == crc, n
    if d != open(os.path.join(src, n.split("/")[1]), "rb").read(): bad.append(n)
print("entries", len(ents), "byte_mismatch", len(bad), bad[:3])
print("first", names[0], "last", names[-1], "unique", len(set(names)))
print("sha256", hashlib.sha256(b).hexdigest(), "bytes", len(b))
