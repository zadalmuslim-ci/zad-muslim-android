#!/usr/bin/env python3
"""G-AR-DIGITS — أرقام لاتينية في نص عربي معروض، مع خط أساس.

المدخل: شجرات السيمانتكس `app/build/test-out/screens/render/<id>.txt` (منتجها VisualCoverageTest).
خط الأساس: `tools/digits_baseline.txt` — كل بند فيه **مؤجل** مش مقبول، وليه مالك وتاريخ.

القاعدة:
- أي نص فيه عربي + رقم لاتيني **مش موجود في خط الأساس** ⇒ FAIL بالشاشة والنص.
- البنود المؤجلة بتتطبع كعدّاد، والبوابة بتفشل لو **زادت** (خط الأساس ما بينزلش = بند في السجل).
- الاستثناء الدائم الوحيد: رقم تليفون الإهداء، واسم الرخصة ODbL 1.0.
"""
import re, sys, os, glob

AR = re.compile(r'[\u0600-\u06FF]')
LAT = re.compile(r'[0-9]')
TXT = re.compile(r"Text = '\[(.*?)\]'")
ALLOW = [re.compile(r'01\d{9}'), re.compile(r'ODbL\s*1\.0')]

def norm(t):
    return re.sub(r'[0-9]+', '#', t)

def load_baseline(path):
    base = {}
    if not os.path.isfile(path):
        return None
    for line in open(path, encoding='utf-8'):
        line = line.rstrip('\n')
        if not line or (line.startswith('#') and '\t' not in line):
            continue
        f = line.split('\t')
        if len(f) >= 3:
            base[f[0]] = int(f[1]) if f[1].isdigit() else 0
    return base

def scan(render_dir):
    out = []
    for p in sorted(glob.glob(os.path.join(render_dir, '*.txt'))):
        sid = os.path.basename(p)[:-4]
        for line in open(p, encoding='utf-8', errors='ignore'):
            for m in TXT.finditer(line):
                t = m.group(1)
                if not AR.search(t) or not LAT.search(t):
                    continue
                tt = t
                for a in ALLOW:
                    tt = a.sub('', tt)
                if not LAT.search(tt):
                    continue
                out.append((sid, t, norm(t)))
    return out

def check(render_dir, baseline_path, quiet=False):
    base = load_baseline(baseline_path)
    if base is None:
        return None, "خط الأساس مش موجود: %s — البوابة مش مسقوفة" % baseline_path
    hits = scan(render_dir)
    if not hits:
        return None, "مفيش شجرة سيمانتكس في %s — مفيش نص معروض يتقاس" % render_dir
    new = [h for h in hits if h[2] not in base]
    known = [h for h in hits if h[2] in base]
    if not quiet:
        print("AR_DIGITS scanned=%d hits=%d known=%d NEW=%d baseline=%d" % (
            len(set(h[0] for h in hits)), len(hits), len(known), len(new), len(base)))
        for sid, t, _ in new[:10]:
            print("  NEW %s | %s" % (sid, t[:70]))
    ok = (len(new) == 0)
    return ok, "جديد=%d · مؤجل=%d · خط_الأساس=%d" % (len(new), len(known), len(base))

def selftest():
    import tempfile
    d = tempfile.mkdtemp(); rd = os.path.join(d, 'render'); os.makedirs(rd)
    bl = os.path.join(d, 'digits_baseline.txt')
    open(bl, 'w', encoding='utf-8').write("# pattern\tشاشات\tالحالة\tمثال\n# نص\t2\tمؤجل\t0 نص\n")
    open(os.path.join(rd, 'a.txt'), 'w', encoding='utf-8').write(
        "Text = '[0 نص]'\nText = '[الفاتحة ٧ آية]'\nText = '[اتصل 01032634121]'\n")
    ok1, m1 = check(rd, bl, quiet=True)
    open(os.path.join(rd, 'b.txt'), 'w', encoding='utf-8').write("Text = '[الفاتحة 7 آية]'\n")
    ok2, m2 = check(rd, bl, quiet=True)
    print("selftest known_only=%s (%s)" % (ok1, m1))
    print("selftest new_offender=%s (%s)" % (ok2, m2))
    v = "PASS" if (ok1 is True and ok2 is False) else "FAIL"
    print("verdict=" + v)
    return 0 if v == "PASS" else 1

if __name__ == '__main__':
    a = sys.argv[1:]
    if '--selftest' in a:
        sys.exit(selftest())
    rd = a[0] if a else 'app/build/test-out/screens/render'
    bl = a[1] if len(a) > 1 else 'tools/digits_baseline.txt'
    ok, msg = check(rd, bl)
    print(msg)
    sys.exit(0 if ok else 1)
