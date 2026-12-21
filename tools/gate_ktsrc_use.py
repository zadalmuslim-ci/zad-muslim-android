#!/usr/bin/env python3
# © زاد المسلم · 2026
"""بوابة: كل عدّاد بيقرا كود Kotlin لازم يقراه بلا تعليقات (عبر `tools/ktsrc.py`).

السبب المقيس: `ScreenDef("azkar")` جوّه تعليق في `Screens.kt:215` خلّى عدّاد ساذج يقرا ١٠٦ شاشة بدل ١٠٥.
نفس الفخ في `NavTargetsTest`. فالقاعدة: ملف `.kt` ما يتقراش بـ`open(...).read()` عشان العدّ؛ يتقرا بـ`ktsrc.read`.

    python3 tools/gate_ktsrc_use.py [tree]
    python3 tools/gate_ktsrc_use.py [tree] --canary   # يزرع عدّاد بيقرا خام، ويشترط الفشل

كود الخروج: ٠ = مفيش عدّاد بيقرا خام والكاناري مسك · ١ = فيه عدّاد خام أو الكاناري فوّت.
"""
import os
import re
import shutil
import subprocess
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))

# عدّادات بتقرا .kt وبتطلّع أرقام بتتقال في التقارير
COUNTERS = ["gate_screens_snap.py", "gen_screens_baseline.py", "gate_snap_keys.py",
            "zad_store_audit.py", "gate_names_cover.py", "gate_corpus_pin.py"]
RAW_KT = re.compile(r'open\([^)]*\.kt[^)]*\)\s*\.read\(\)|open\([^)]*"\.kt"[^)]*\)\.read\(\)')


def scan(root):
    """قايمة المشاكل. فاضية = PASS. (اتفصلت عن main عشان الكاناري يقيس نفس الدالة.)"""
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
    # كاناري الدالة اللي البوابة بتعتمد عليها: ktsrc.py نفسه لازم يمسك ماركر جوّه تعليق
    kp = os.path.join(root, 'tools', 'ktsrc.py')
    if not os.path.isfile(kp):
        bad.append("tools/ktsrc.py مش موجود — العدّادات بتقرا خام ومفيش أداة تقراها صح")
    else:
        r = subprocess.run([sys.executable, kp, '--selftest'], capture_output=True, text=True)
        if r.returncode != 0:
            bad.append("tools/ktsrc.py --selftest فشل (الماركر جوّه تعليق بيتعدّ): %s"
                       % (r.stdout or r.stderr).strip()[:120])
    return bad


def canary():
    """شجرة مصنوعة: عدّاد بيقرا `.kt` بـ`open().read()` ⇒ لازم يتمسك؛ وعدّاد بـ`ktsrc.read` ⇒ يعدّي."""
    from canary_harness import run
    base = tempfile.mkdtemp(prefix='ktsrc-canary-')
    try:
        def tree(name, counter_src):
            d = os.path.join(base, name)
            os.makedirs(os.path.join(d, 'tools'))
            shutil.copy(os.path.join(HERE, 'ktsrc.py'), os.path.join(d, 'tools', 'ktsrc.py'))
            open(os.path.join(d, 'tools', 'gate_screens_snap.py'), 'w', encoding='utf-8').write(counter_src)
            return d

        raw = tree('raw', "import glob\nfor p in glob.glob('app/**/*.kt', recursive=True):\n"
                          "    open(p, encoding='utf-8').read()\n")
        good = tree('good', "import glob, ktsrc\nfor p in glob.glob('app/**/*.kt', recursive=True):\n"
                            "    ktsrc.read(p)\n")
        noktsrc = os.path.join(base, 'noktsrc')
        os.makedirs(os.path.join(noktsrc, 'tools'))
        open(os.path.join(noktsrc, 'tools', 'gate_screens_snap.py'), 'w', encoding='utf-8').write(
            "import ktsrc\n")
        return run('KTSRC-USE', [
            ("عدّاد بيقرا .kt خام ⇒ FAIL", False, lambda: (not scan(raw), scan(raw))),
            ("عدّاد بيقرا بـktsrc ⇒ PASS", True, lambda: (not scan(good), scan(good))),
            ("مفيش tools/ktsrc.py ⇒ FAIL", False, lambda: (not scan(noktsrc), scan(noktsrc))),
        ])
    finally:
        shutil.rmtree(base, ignore_errors=True)


def main():
    flags = [a for a in sys.argv[1:] if a.startswith('--')]
    pos = [a for a in sys.argv[1:] if not a.startswith('--')]
    root = pos[0] if pos else '.'
    if '--canary' in flags or '--selftest' in flags:
        return canary()
    bad = scan(root)
    if bad:
        print("FAIL: عدّادات بتقرا كود خام:")
        for b in bad:
            print("  " + b)
        return 1
    print("OK: عدّادات .kt بتقرا بلا تعليقات · كاناري ktsrc PASS · فُحص %d أداة" % len(COUNTERS))
    return 0


if __name__ == '__main__':
    sys.exit(main())
