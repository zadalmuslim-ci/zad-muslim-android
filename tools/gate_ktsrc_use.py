#!/usr/bin/env python3
# © زاد المسلم · 2026
"""بوابة: كل عدّاد بيقرا كود Kotlin لازم يقراه بلا تعليقات (عبر `tools/ktsrc.py`).

السبب المقيس: `ScreenDef("azkar")` جوّه تعليق في `Screens.kt:215` خلّى عدّاد ساذج يقرا ١٠٦ شاشة بدل ١٠٥.
نفس الفخ في `NavTargetsTest`. فالقاعدة: ملف `.kt` ما يتقراش بـ`open(...).read()` عشان العدّ؛ يتقرا بـ`ktsrc.read`.

    python3 tools/gate_ktsrc_use.py [tree]
"""
import glob
import os
import re
import sys

# عدّادات بتقرا .kt وبتطلّع أرقام بتتقال في التقارير
COUNTERS = ["gate_screens_snap.py", "gen_screens_baseline.py", "gate_snap_keys.py",
            "zad_store_audit.py", "gate_names_cover.py", "gate_corpus_pin.py"]
RAW_KT = re.compile(r'open\([^)]*\.kt[^)]*\)\s*\.read\(\)|open\([^)]*"\.kt"[^)]*\)\.read\(\)')


def main() -> int:
    root = sys.argv[1] if len(sys.argv) > 1 else '.'
    bad = []
    for name in COUNTERS:
        p = os.path.join(root, 'tools', name)
        if not os.path.isfile(p):
            continue
        s = open(p, encoding='utf-8', errors='replace').read()
        if '.kt' not in s:
            continue
        if RAW_KT.search(s):
            bad.append("%s: بيقرا .kt بـopen().read() — لازم ktsrc.read" % name)
        elif 'ktsrc' not in s and re.search(r'glob\.glob\([^)]*\.kt', s):
            bad.append("%s: بيعدّ في .kt بلا ktsrc" % name)
    # كاناري الدالة نفسها
    r = os.system('python3 "%s" > /dev/null 2>&1' % os.path.join(root, 'tools/ktsrc.py'))
    if r != 0:
        bad.append("tools/ktsrc.py --selftest فشل (الماركر جوّه تعليق بيتعدّ)")
    if bad:
        print("FAIL: عدّادات بتقرا كود خام:")
        for b in bad:
            print("  " + b)
        return 1
    print("OK: عدّادات .kt بتقرا بلا تعليقات · كاناري ktsrc PASS · فُحص %d أداة" % len(COUNTERS))
    return 0


if __name__ == '__main__':
    sys.exit(main())
