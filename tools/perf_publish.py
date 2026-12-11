#!/usr/bin/env python3
"""ينشر قياس الشاشات في RESULTS/perf.json اللي بوابة G76 بتقراه.

الاستخدام:  tools/perf_publish.py <screenperf.tsv> [--device]
  screenperf.tsv من rig/ScreenPerfTest (id · kind · ms_first · ms_second · nodes، أو النسخة القديمة بلا ms_second).
  --device  الملف جاي من جهاز حقيقي (بيتحط في perf.json كـ device_measured=true وبتتغيّر حدود البوابة).
اللي مش مقيس بيتحط صفر مع سبب مكتوب — صفر = غير مقيس، والبوابة بترفضه، مش بتعديه.
"""
import json, sys, datetime, statistics

def main(argv):
    if len(argv) < 2:
        print(__doc__); return 2
    src = argv[1]; device = "--device" in argv
    rows = []
    for line in open(src, encoding="utf-8"):
        if line.startswith("#") or line.startswith("id\t") or not line.strip():
            continue
        p = line.rstrip("\n").split("\t")
        if len(p) < 3: continue
        try: ms = int(p[2])
        except ValueError: continue
        rows.append((p[0], ms))
    if not rows:
        print("FAIL: مفيش صفوف مقاسة في " + src); return 1
    ms = [m for _, m in rows]
    d = {
        "measured_at": datetime.datetime.now().strftime("%Y-%m-%dT%H:%M:%S"),
        "source": src,
        "method_note": "زمن أول رسم لكل شاشة في نفس العملية (pass واحد). أول رسم فيه تحميل كود/أيقونات الشاشة أول مرة، فالأرقام دي للترتيب والمقارنة قبل/بعد؛ الرقم المستقر لشاشة = الرسم التاني (rig/ScreenPerfTest بيسجّله في ms_second).",
        "device_measured": device,
        "startup_ms": None,
        "startup_note": "غير مقيس في هذا الملف — من tools/perf_device.sh (am start -W)",
        "mushaf_first_open_ms": None,
        "mushaf_note": "غير مقيس في هذا الملف",
        "screens_measured": len(rows),
        "screen_ms_median": int(statistics.median(ms)),
        "screen_ms_p95": sorted(ms)[(len(ms) - 1) * 95 // 100],
        "heap_peak_mb": None,
        "heap_note": "غير مقيس في هذا الملف",
        "needs_device": ([] if device else ["startup_ms", "mushaf_first_open_ms", "heap_peak_mb"]),
        "needs_device_note": "بيتقاس على جهاز حقيقي: tools/perf_device.sh (am start -W · logcat Displayed · dumpsys meminfo)",
        "top5": [{"id": i, "ms": m} for i, m in sorted(rows, key=lambda x: -x[1])[:5]],
    }
    out = "RESULTS/perf.json"
    open(out, "w", encoding="utf-8").write(json.dumps(d, ensure_ascii=False, indent=2) + "\n")
    print("WROTE %s n=%d median=%d p95=%d top=%s" % (out, d["screens_measured"], d["screen_ms_median"], d["screen_ms_p95"], d["top5"][0]))
    return 0

if __name__ == "__main__":
    sys.exit(main(sys.argv))
