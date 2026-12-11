#!/usr/bin/env python3
"""بوابة سلامة الأدلة (بند ٣٩ · من واقعة «الشجرة اترجعت من نسخة أقدم من غير clean»).

قبل ما أى XML يتحسب دليل، البوابة بتتحقق آليًا:
  E1  كل .class تاريخه ≥ تاريخ ملف المصدر المقابل  (class من شجرة أقدم = دليل مرفوض)
  E2  كل رقم سطر فى أى stack trace موجود فعلًا فى ملف المصدر (السطر ≤ عدد السطور)
  E3  الشجرة مطابقة للبصمة المسجلة (--manifest)   (شجرة مرجوعة = مرفوضة)
  E4  الـXML أحدث من أحدث مصدر بيستشهد بيه
  E5  مفيش .class بلا مصدر (مصدر اتمسح/اترجع ناقص)
أى تعارض ⇒ exit 1 والأدلة مرفوضة. غياب الـXML = FAIL مش PASS (بند ٣٨).
"""
import sys, os, re, hashlib, argparse, tempfile, shutil, time

FRAME = re.compile(r'at\s+([\w.$]+)\.([\w$<>]+)\(([\w$]+\.(?:kt|java)):(\d+)\)')
CASE  = re.compile(r'<testcase\b[^>]*\bname="([^"]*)"[^>]*>(.*?)</testcase>', re.S)


def walk(root, exts):
    for d, _, fs in os.walk(root):
        for f in fs:
            if f.endswith(exts):
                yield os.path.join(d, f)


def src_index(srcs):
    """اسم الملف ⇒ قائمة مسارات + عدد السطور + mtime."""
    idx = {}
    for s in srcs:
        if not os.path.isdir(s):
            continue
        for p in walk(s, ('.kt', '.java')):
            try:
                n = sum(1 for _ in open(p, 'rb'))
            except OSError:
                continue
            idx.setdefault(os.path.basename(p), []).append(
                {'path': p, 'lines': n, 'mtime': os.path.getmtime(p)})
    return idx


def resolve(idx, cls, fname):
    """يرجّع مسار المصدر المطابق للفريم، أو None."""
    cands = idx.get(fname) or []
    if not cands:
        return None
    pkg = cls.rsplit('.', 1)[0].replace('.', os.sep) if '.' in cls else ''
    if pkg:
        for c in cands:
            if pkg in c['path'].replace('/', os.sep):
                return c
    return cands[0] if len(cands) == 1 else None


def class_files(dirs):
    out = {}
    for d in dirs:
        if not os.path.isdir(d):
            continue
        for p in walk(d, ('.class',)):
            rel = os.path.relpath(p, d)
            name = rel[:-6].replace(os.sep, '.')
            if '$' in os.path.basename(name):
                continue
            out.setdefault(name, []).append(p)
    return out


def run(args):
    idx = src_index(args.src)
    rows, fails = [], []

    def add(chk, status, detail):
        rows.append((chk, status, detail))
        if status == 'FAIL':
            fails.append((chk, detail))

    # E3 الشجرة ضد البصمة المسجلة
    if args.manifest:
        bad = 0
        if not os.path.isfile(args.manifest):
            add('E3', 'FAIL', 'المانيفست غايب: %s' % args.manifest)
        else:
            for ln in open(args.manifest, encoding='utf-8'):
                ln = ln.strip()
                if not ln or ln.startswith('#'):
                    continue
                parts = ln.split(None, 1)
                if len(parts) != 2:
                    continue
                want, rel = parts[0], parts[1].strip()
                p = rel if os.path.isabs(rel) else os.path.join(args.root, rel)
                if not os.path.isfile(p):
                    bad += 1
                    continue
                got = hashlib.sha256(open(p, 'rb').read()).hexdigest()
                if got != want:
                    bad += 1
            add('E3', 'PASS' if bad == 0 else 'FAIL',
                '%d انحراف عن البصمة' % bad)

    # E1/E5 الـclass ضد المصدر
    classes = class_files(args.classes)
    stale = orphan = checked = 0
    for name, paths in classes.items():
        simple = name.rsplit('.', 1)[-1]
        src = None
        for c in idx.get(simple + '.kt', []) + idx.get(simple + '.java', []):
            pkg = name.rsplit('.', 1)[0].replace('.', os.sep)
            if pkg in c['path'].replace('/', os.sep):
                src = c
                break
        if src is None:
            orphan += 1
            continue
        checked += 1
        if max(os.path.getmtime(p) for p in paths) < src['mtime']:
            stale += 1
    if not classes:
        add('E1', 'FAIL', 'مفيش .class تحت المسارات — مفيش دليل بناء أصلًا')
    else:
        add('E1', 'PASS' if stale == 0 else 'FAIL',
            '%d class مقارن · %d مصدره أحدث من الـclass' % (checked, stale))
        add('E5', 'PASS' if orphan == 0 else 'FAIL', '%d class بلا مصدر' % orphan)

    # E2/E4 الـXML
    xmls = []
    for d in args.xml:
        if os.path.isdir(d):
            xmls += list(walk(d, ('.xml',)))
        elif os.path.isfile(d):
            xmls.append(d)
    if not xmls:
        add('E2', 'FAIL', 'مفيش XML — الأدلة غايبة (الغياب مش PASS)')
    else:
        frames = badline = unres = 0
        oldest = None
        for x in xmls:
            try:
                t = open(x, encoding='utf-8', errors='replace').read()
            except OSError:
                continue
            for _, body in CASE.findall(t):
                if '<failure' not in body and '<error' not in body:
                    continue
                for cls, meth, fname, line in FRAME.findall(body):
                    if not cls.startswith(args.prefix):
                        continue          # فريمات JDK/مكتبات = خارج نطاق فحصنا
                    frames += 1
                    c = resolve(idx, cls, fname)
                    if c is None:
                        unres += 1
                        continue
                    ln = int(line)
                    if ln < 1 or ln > c['lines']:
                        badline += 1
                    if oldest is None or c['mtime'] > oldest:
                        oldest = c['mtime']
        add('E2', 'PASS' if (badline == 0 and unres == 0) else 'FAIL',
            '%d فريم · %d سطر بره الملف · %d فريم بلا مصدر' % (frames, badline, unres))
        if oldest:
            older = [x for x in xmls if os.path.getmtime(x) < oldest]
            add('E4', 'PASS' if not older else 'FAIL',
                '%d XML أقدم من المصدر اللى بيستشهد بيه' % len(older))

    w = max(len(r[0]) for r in rows)
    print('بوابة سلامة الأدلة — %s' % args.root)
    for chk, st, det in rows:
        print('  %-*s  %-4s  %s' % (w, chk, st, det))
    print('EVIDENCE GATE: %s · %d فحص · %d فشل' %
          ('PASS' if not fails else 'FAIL', len(rows), len(fails)))
    return 0 if not fails else 1


# ---------------------------------------------------------------- selftest
GOOD_KT = '\n'.join('// سطر %d' % i for i in range(1, 201)) + '\n'


def _mk(root, name, body, mt):
    p = os.path.join(root, name)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    open(p, 'w', encoding='utf-8').write(body)
    os.utime(p, (mt, mt))
    return p


def _xml(root, lines, mt):
    body = ('<testsuite><testcase name="t"><failure>boom\n' +
            ''.join('at com.zadmuslim.app2.Foo.run(Foo.kt:%d)\n' % n for n in lines) +
            '</failure></testcase></testsuite>')
    return _mk(root, 'app/build/test-results/testDebugUnitTest/TEST-Foo.xml', body, mt)


def selftest():
    base = tempfile.mkdtemp(prefix='evgate-')
    now = time.time()
    cases = []

    def build(name, src_mt, cls_mt, xml_lines, xml_mt, manifest=False,
              with_src=True, with_cls=True, with_xml=True, src_body=GOOD_KT,
              bad_manifest=False):
        r = os.path.join(base, name)
        if with_src:
            _mk(r, 'app/src/main/java/com/zadmuslim/app2/Foo.kt', src_body, src_mt)
        if with_cls:
            _mk(r, 'app/build/tmp/kotlin-classes/debug/com/zadmuslim/app2/Foo.class',
                'x', cls_mt)
        if with_xml:
            _xml(r, xml_lines, xml_mt)
        if manifest:
            h = '0' * 64 if bad_manifest else hashlib.sha256(src_body.encode()).hexdigest()
            _mk(r, 'BASELINE.sha256',
                h + '  app/src/main/java/com/zadmuslim/app2/Foo.kt\n', now)
        return r

    def call(r, use_manifest=False):
        a = argparse.Namespace(
            root=r, src=[os.path.join(r, 'app/src')],
            classes=[os.path.join(r, 'app/build/tmp/kotlin-classes/debug')],
            xml=[os.path.join(r, 'app/build/test-results/testDebugUnitTest')],
            manifest=(os.path.join(r, 'BASELINE.sha256') if use_manifest else None),
            prefix='com.zadmuslim')
        import io, contextlib
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            rc = run(a)
        return rc, buf.getvalue()

    def expect(name, want_rc, **kw):
        r = build(name, **kw)
        rc, out = call(r, use_manifest=bool(kw.get('manifest')))
        cases.append((name, rc == want_rc, want_rc, rc, out.strip().splitlines()[-1]))

    short = '\n'.join('// سطر %d' % i for i in range(1, 140)) + '\n'
    expect('سليمة (كل الفحوص)', 0, src_mt=now - 900, cls_mt=now - 600,
           xml_lines=[150], xml_mt=now - 60, manifest=True)
    expect('class أقدم من المصدر', 1, src_mt=now - 100, cls_mt=now - 900,
           xml_lines=[150], xml_mt=now - 60)
    expect('سطر ١٥٠ فى ملف ٢٠٠ سطر', 0, src_mt=now - 900, cls_mt=now - 600,
           xml_lines=[150], xml_mt=now - 60)
    expect('سطر ١٥٩ فى ملف ١٣٩ سطر (واقعة اليوم)', 1, src_mt=now - 900,
           cls_mt=now - 600, xml_lines=[159], xml_mt=now - 60, src_body=short)
    expect('فريم بلا ملف مصدر', 1, src_mt=now - 900, cls_mt=now - 600,
           xml_lines=[150], xml_mt=now - 60, with_src=False, with_cls=False)
    expect('XML أقدم من المصدر', 1, src_mt=now - 60, cls_mt=now - 30,
           xml_lines=[150], xml_mt=now - 900)
    expect('مفيش XML خالص', 1, src_mt=now - 900, cls_mt=now - 600,
           xml_lines=[150], xml_mt=now - 60, with_xml=False)
    expect('شجرة اترجعت (بصمة مختلفة)', 1, src_mt=now - 900, cls_mt=now - 600,
           xml_lines=[150], xml_mt=now - 60, manifest=True, bad_manifest=True)
    expect('class بلا مصدر', 1, src_mt=now - 900, cls_mt=now - 600,
           xml_lines=[150], xml_mt=now - 60, with_src=False)

    ok = sum(1 for c in cases if c[1])
    for name, good, want, got, last in cases:
        print('  %-36s %s  متوقع rc=%d · طلع %d  %s' %
              (name, 'PASS' if good else 'FAIL', want, got, last))
    print('SELFTEST: %s · %d/%d' % ('PASS' if ok == len(cases) else 'FAIL', ok, len(cases)))
    shutil.rmtree(base, ignore_errors=True)
    return 0 if ok == len(cases) else 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--root', default='.')
    ap.add_argument('--src', nargs='*', default=None)
    ap.add_argument('--classes', nargs='*', default=None)
    ap.add_argument('--xml', nargs='*', default=None)
    ap.add_argument('--manifest', default=None)
    ap.add_argument('--prefix', default='com.zadmuslim')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    R = os.path.abspath(a.root)
    a.root = R
    a.src = a.src or [os.path.join(R, x) for x in
                      ('app/src', 'core', 'zpk', 'tools', 'cryptolab')]
    a.classes = a.classes or [os.path.join(R, x) for x in
                              ('app/build/tmp/kotlin-classes',
                               'app/build/intermediates/javac',
                               'app/build/classes')]
    a.xml = a.xml or [os.path.join(R, 'app/build/test-results/testDebugUnitTest')]
    return run(a)


if __name__ == '__main__':
    sys.exit(main())
