#!/usr/bin/env python3
# © زاد المسلم · 2026
"""يجمع مخرجات شاردات السيلفتست في أربع خانات واحدة.

2026-12-21 (أمر main): السيلفتست الكامل مش بيخلص في نافذة الرن، فبقى ينقسم (ZAD_SELFTEST_SHARD=N/M).
كل شارد بيطبع سطر `SELFTEST_BUCKETS SHARD=n/m MISSED=.. BROKEN=.. فوتت_مسموح=.. أحمر_دائم=..`
وقوايم `MISSED_LIST=` و`BROKEN_LIST=`. الأداة دي بتقرا اللوجات وتجمع، **وماتخبّيش شارد ناقص**:
لو عدد الشاردات المقروءة أقل من المعلن، ده فشل صريح.

    python3 tools/selftest_merge.py --shards 4 shard1.log shard2.log shard3.log shard4.log
"""
import re
import sys

LINE = re.compile(r"SELFTEST_BUCKETS SHARD=(\S+) MISSED=(\d+) BROKEN=(\d+) فوتت_مسموح=(\d+) أحمر_دائم=(\S+)")


def main(argv):
    shards = None
    files = []
    i = 0
    while i < len(argv):
        a = argv[i]
        if a == "--shards" and i + 1 < len(argv):
            shards = int(argv[i + 1]); i += 2; continue
        files.append(a); i += 1
    missed = broken = allowed = clean = 0
    seen = []
    clean_skipped = 0
    for f in files:
        try:
            txt = open(f, encoding="utf-8", errors="replace").read()
        except Exception as e:
            print("::error::شارد مش مقروء: %s (%s)" % (f, e))
            continue
        m = LINE.search(txt)
        if not m:
            print("::error::%s مفيهوش سطر SELFTEST_BUCKETS — شارد بلا رقم" % f)
            continue
        seen.append(m.group(1))
        missed += int(m.group(2)); broken += int(m.group(3)); allowed += int(m.group(4))
        if m.group(5) == "SKIPPED":
            clean_skipped += 1
        else:
            clean += int(m.group(5))
    print("SELFTEST_SHARDS_SEEN=%d/%s %s" % (len(seen), shards if shards is not None else "?", ",".join(seen)))
    print("SELFTEST_BUCKETS TOTAL MISSED=%d BROKEN=%d فوتت_مسموح=%d أحمر_دائم=%d (شاردات بلا قياس نضيف=%d)"
          % (missed, broken, allowed, clean, clean_skipped))
    bad = []
    if shards is not None and len(seen) < shards:
        bad.append("شاردات ناقصة: %d من %d" % (len(seen), shards))
    if missed:
        bad.append("MISSED=%d" % missed)
    if broken:
        bad.append("BROKEN=%d" % broken)
    if clean:
        bad.append("أحمر_دائم=%d" % clean)
    if bad:
        for b in bad:
            print("::error::" + b)
        return 2
    print("SELFTEST_MERGED=PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
