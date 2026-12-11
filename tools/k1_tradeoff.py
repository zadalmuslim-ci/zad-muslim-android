#!/usr/bin/env python3
"""K1 chunk-size tradeoff on a fixed sample: size in bytes vs random-open cost.
Compresses SAMPLE into LZMA2 chunks of a given size and measures decode time per chunk.
Open cost for a file of L bytes = ceil((off%cs + L)/cs) chunks x measured median chunk decode.
Usage: k1_tradeoff.py SAMPLE CHUNK_BYTES [PRESET]"""
import sys, os, lzma, time, json, statistics, struct

sample = sys.argv[1]; cs = int(sys.argv[2]); preset = int(sys.argv[3]) if len(sys.argv) > 3 else 6
data = open(sample, 'rb').read()
t0 = time.time()
comp = []
dec_ms = []
for i in range(0, len(data), cs):
    blk = data[i:i+cs]
    t = time.perf_counter()
    c = lzma.compress(blk, format=lzma.FORMAT_RAW,
                      filters=[{"id": lzma.FILTER_LZMA2, "preset": preset, "dict_size": cs}])
    comp.append(c)
enc_ms = (time.time() - t0) * 1000
# decode each chunk once, timed
for c in comp[:64]:
    t = time.perf_counter()
    lzma.decompress(c, format=lzma.FORMAT_RAW, filters=[{"id": lzma.FILTER_LZMA2, "dict_size": cs}])
    dec_ms.append((time.perf_counter() - t) * 1000)
total_c = sum(len(c) for c in comp)
med = statistics.median(dec_ms)
rows = []
for label, L in [("150KB", 150_000), ("650KB", 655_876), ("1MB", 1_000_000), ("7.4MB", 7_436_687)]:
    chunks = -(-(L + cs - 1) // cs)
    rows.append((label, chunks, round(chunks * med, 1)))
print(f"chunkSize={cs:,} preset={preset} sample={len(data):,} B -> packed={total_c:,} B ratio={total_c/len(data):.4f} "
      f"enc_ms={enc_ms:.0f} decode_per_chunk_median={med:.2f} max={max(dec_ms):.2f} ms")
print("open cost (JVM-proxy ms): " + "  ".join(f"{l}={m}ms({c}ch)" for l, c, m in rows))
rec = dict(chunk_bytes=cs, preset=preset, sample_bytes=len(data), packed_bytes=total_c,
           ratio=round(total_c/len(data), 4), decode_median_ms=round(med, 2), decode_max_ms=round(max(dec_ms), 2),
           open_cost=rows, host="liblzma proxy")
with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "docs", "k1_tradeoff.jsonl"), "a") as f:
    f.write(json.dumps(rec, ensure_ascii=False) + "\n")
