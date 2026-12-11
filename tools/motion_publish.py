#!/usr/bin/env python3
"""ينشر قياس الانتقالات في RESULTS/motion.json اللي بوابة G99 بتقراه.

الاستخدام:  tools/motion_publish.py <motion.tsv> [--device]
  motion.tsv من rig/MotionPerfTest: أعمدة id · frames · p95_ms · max_ms · dropped
  --device  الملف جاي من جهاز/محاكي حقيقي (device_measured=true)، وبدونه البوابة بتفشل
            لأن قياس JVM مش دليل على سلاسة جهاز.

قاعدة المشروع: صفر أو غياب = غير مقيس، والبوابة بترفضه — مش بتعديه.
"""
import json, sys, datetime

def main(argv):
    if len(argv) < 2:
        print(__doc__); return 2
    src = argv[1]; device = "--device" in argv
    trans = {}
    for line in open(src, encoding="utf-8"):
        if line.startswith("#") or not line.strip():
            continue
        p = line.rstrip("\n").split("\t")
        if len(p) < 5:
            continue
        try:
            frames = int(p[1]); p95 = float(p[2]); mx = float(p[3]); dropped = int(p[4])
        except ValueError:
            continue
        trans[p[0]] = {"frames": frames, "p95_ms": p95, "max_ms": mx, "dropped": dropped}
    if not trans:
        print("FAIL: مفيش صفوف مقاسة في " + src); return 1
    d = {
        "measured_at": datetime.datetime.now().strftime("%Y-%m-%dT%H:%M:%S"),
        "source": src,
        "device_measured": device,
        "method_note": ("زمن كل إطار أثناء الانتقال، من FrameMetrics على جهاز." if device else
                        "قياس JVM (رندر برمجي) — للترتيب والمقارنة بس، مش دليل سلاسة على جهاز."),
        "transitions": trans,
    }
    open("RESULTS/motion.json", "w", encoding="utf-8").write(json.dumps(d, ensure_ascii=False, indent=2) + "\n")
    print("WROTE RESULTS/motion.json · انتقالات=%d · جهاز=%s" % (len(trans), device))
    return 0

if __name__ == "__main__":
    sys.exit(main(sys.argv))
