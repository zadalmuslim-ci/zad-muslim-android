import os, glob, lzma, struct, zlib, hashlib, sys
src = sorted(glob.glob(sys.argv[1] + "/*.webp"))
names = ['mushaf/' + os.path.basename(f).lstrip('p') for f in src]
data = [open(f,'rb').read() for f in src]
blob = b''.join(data)
CS = 8 << 20
chunks = [blob[i:i+CS] for i in range(0, len(blob), CS)]
comp = [lzma.compress(c, format=lzma.FORMAT_RAW, filters=[{'id': lzma.FILTER_LZMA2, 'dict_size': CS}]) for c in chunks]
p = 40; offs = []
for c in comp:
    offs.append(p); p += len(c)
index_offset = p
starts = []; q = 0
for d in data:
    starts.append(q); q += len(d)
pool = b''.join(n.encode('utf-8') for n in names)
poffs = []; r = 0
for n in names:
    poffs.append(r); r += len(n.encode('utf-8'))
idx = b''
for i, c in enumerate(comp):
    idx += struct.pack('<QII', offs[i], len(c), zlib.crc32(chunks[i]) & 0xFFFFFFFF)
for i, d in enumerate(data):
    idx += struct.pack('<IIQQII', poffs[i], len(names[i].encode()), starts[i], len(d), zlib.crc32(d) & 0xFFFFFFFF, 0)
idx += pool
idx += struct.pack('<I', zlib.crc32(idx) & 0xFFFFFFFF)
hdr = struct.pack('<IIIIIQQI', 0x314B505A, 2, CS, len(comp), len(data), index_offset, len(blob), 0)
hdr = hdr[:36] + struct.pack('<I', zlib.crc32(hdr[:36]) & 0xFFFFFFFF)
out = sys.argv[2]
with open(out,'wb') as f:
    f.write(hdr)
    for c in comp: f.write(c)
    f.write(idx)
b = open(out,'rb').read()
print('pack bytes', len(b), 'MB', round(len(b)/1e6,2))
print('sha256', hashlib.sha256(b).hexdigest())
print('chunks', len(comp), 'files', len(data))
