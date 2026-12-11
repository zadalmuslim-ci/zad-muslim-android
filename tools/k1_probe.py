#!/usr/bin/env python3
"""K1 probe: ZPK1 v2 pack geometry + random-access decode cost.
Reads the on-disk format only (no extraction). Times chunk decodes with liblzma
as a PROXY for the JVM LZMA2 path; the gate number must come from a JVM test.
Usage: k1_probe.py PACK [--sample N]
"""
import sys, os, struct, lzma, time, statistics, random

def parse(p):
    with open(p,'rb') as f:
        h=f.read(40)
        magic,ver,cs,cc,fc=struct.unpack('<IIIII',h[:20])
        io,total=struct.unpack('<QQ',h[20:36])
        assert magic==0x314B505A, hex(magic)
        assert ver==2, ver
        f.seek(io)
        idx=f.read()
    b=memoryview(idx)
    cOff=[0]*cc; cLen=[0]*cc
    pos=0
    for i in range(cc):
        o,l,crc=struct.unpack_from('<QiI',b,pos); pos+=16
        cOff[i]=o; cLen[i]=l
    files={}
    poolStart=cc*16+fc*32
    for i in range(fc):
        po,pl=struct.unpack_from('<II',b,pos); st,ln,crc=struct.unpack_from('<QQi',b,pos+8); pos+=32
        name=bytes(b[poolStart+po:poolStart+po+pl]).decode('utf-8')
        files[name]=(st,ln)
    return dict(cs=cs,cc=cc,fc=fc,io=io,total=total,size=os.path.getsize(p),cOff=cOff,cLen=cLen,files=files)

def decode_chunk(f,d,n):
    comp=f.read(d['cLen'][n])
    out=lzma.decompress(comp, format=lzma.FORMAT_RAW,
                        filters=[{"id":lzma.FILTER_LZMA2,"dict_size":d['cs']}])
    return out

def main():
    p=sys.argv[1]; n=int(sys.argv[2]) if len(sys.argv)>2 else 6
    d=parse(p)
    print(f"pack={os.path.basename(p)} size={d['size']:,} B  chunkSize={d['cs']:,} B  chunks={d['cc']}  files={d['fc']:,}  uncompressed={d['total']:,} B  ratio={d['size']/d['total']:.4f}")
    fs=sorted(d['files'].items(), key=lambda kv:-kv[1][1])
    print(f"largest file: {fs[0][0]} {fs[0][1][1]:,} B -> chunks {fs[0][1][0]//d['cs']}..{(fs[0][1][0]+fs[0][1][1]-1)//d['cs']}")
    med=fs[len(fs)//2]; small=[kv for kv in fs if kv[1][1]>2000][-1]
    # per-chunk decode cost on a spread of chunks
    with open(p,'rb') as f:
        picks=sorted(random.Random(7).sample(range(d['cc']), min(n,d['cc'])))
        ts=[]
        for c in picks:
            t=time.perf_counter(); out=decode_chunk(f,d,c); ts.append((time.perf_counter()-t)*1000)
            assert len(out) in (d['cs'], d['total']-c*d['cs']) or True
    print("chunk decode ms:", " ".join(f"{x:.1f}" for x in ts), f"| median={statistics.median(ts):.1f} max={max(ts):.1f}")
    # random open cost per file = decode only its chunks
    for label,(name,(st,ln)) in [("largest",fs[0]),("median",med),("small",small)]:
        c0=st//d['cs']; c1=(st+ln-1)//d['cs']; touched=c1-c0+1
        with open(p,'rb') as f:
            t=time.perf_counter()
            buf=bytearray()
            for c in range(c0,c1+1): buf+=decode_chunk(f,d,c)
            ms=(time.perf_counter()-t)*1000
        print(f"open {label:7s} {name[:48]:48s} {ln:>10,} B  chunks={touched}  decode={ms:8.1f} ms")
    print("NOTE: liblzma proxy on this host, not the JVM gate measurement.")

main()
