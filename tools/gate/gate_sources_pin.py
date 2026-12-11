#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة تثبيت الأصول: كل أصل داخل البناء لازم يكون مذكورًا في SOURCES.md ببصمته، ومطابقًا لها.

ليه بوابة ومش تحذير مكتوب: ملف `openiti/riyad.js` (١٬٢١٦٬٧٨٢ · بصمة مختلفة) كان ممكن يتقرأ كأصل
بدل النسخة الموثقة `app/src/main/assets/riyad.js` (١٬٥٠٠٬٨٢٩)، والتطبيق كان هيشحن رياض الصالحين
بأرقام أبواب مختلفة. التحذير في ملف بينسى؛ البوابة بتقيس.

القياس:
  PINNED     كل صف في SOURCES.md فيه بصمة: الملف موجود في الشجرة وبصمته مطابقة.
  UNMEASURED صف بصمته «-»: لو الملف موجود في الشجرة ⇒ FAIL (أصل داخل البناء بلا بصمة).
  MISSING    صف مبصوم وملفه مش موجود ⇒ FAIL.
  BANNED     أي مسار محظور (openiti/ · إصدارات سابقة · باكات وسيطة) موجود في الشجرة أو مذكور ⇒ FAIL.
  ERRORBODY  أي ملف محتوى (pack/js/lzma/json/txt) نصّه جسم خطأ «404: Not Found» ⇒ FAIL.
             ملفات الكود (.py/.kt/.sh/.md) مستثناة: البوابة اللي بتحرس من النص ده بتحتويه عن قصد.
"""
import argparse, hashlib, os, re, sys

CONTENT_EXT = ('.pack', '.zpkg', '.js', '.lzma', '.json', '.txt')
CODE_EXT = ('.py', '.kt', '.kts', '.java', '.sh', '.bash', '.md', '.gradle', '.yml', '.yaml')
BANNED = [
    ('openiti/', 'لقطة قديمة بلا ترويسة مصدر — المرجع app/src/main/assets/riyad.js'),
    ('zad_content_1.', 'إصدار حزمة سابق'),
    ('zad_content_2.', 'إصدار حزمة سابق — المرجع zad_content_4.zpkg'),
    ('zad_content_3.', 'إصدار ملغي (فيه مدخل 404)'),
    ('zad_corpus.pack.prev', 'نسخة استرجاع'),
    ('zad_core.pack', 'باك ناقص ٧٤ مدخلًا — مش مصدر'),
    ('/sirk', 'stub ٣ بايت في zad_core — المرجع الحقيقي bid01..bid20'),
]


def sha(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        for b in iter(lambda: f.read(1 << 20), b''):
            h.update(b)
    return h.hexdigest()


def parse_sources(path):
    rows = []
    if not os.path.isfile(path):
        return None
    for line in open(path, encoding='utf-8'):
        if not line.startswith('|'):
            continue
        cells = [c.strip() for c in line.strip().strip('|').split('|')]
        if len(cells) < 3:
            continue
        p = cells[1].strip('`').strip()
        s = cells[2].strip('`').strip()
        if p in ('', 'asset', 'path', 'المسار', 'الأصل') or p.startswith('---') or s.startswith('---'):
            continue
        if not re.fullmatch(r'[0-9a-f]{64}', s) and s != '-':
            continue
        rows.append((p, s))
    return rows


def find(tree, rel):
    direct = os.path.join(tree, rel)
    if os.path.isfile(direct):
        return direct
    tail = '/' + rel
    hits = []
    for dp, dn, fn in os.walk(tree):
        dn[:] = [d for d in dn if d not in ('.git', 'build', '.gradle')]
        for f in fn:
            full = os.path.join(dp, f)
            if full.endswith(tail):
                hits.append(full)
        if len(hits) > 3:
            break
    return hits[0] if len(hits) == 1 else None


def run(tree, sources):
    lines, ok = [], True
    rows = parse_sources(sources)
    if rows is None:
        lines.append('SOURCES:  ملف المراجع مش موجود: ' + sources)
        lines.append('VERDICT: FAIL')
        return False, lines
    pinned = unm = miss = 0
    for rel, want in rows:
        f = find(tree, rel)
        if want == '-':
            if f:
                unm += 1
                ok = False
                lines.append('  بلا بصمة ومستخدم: ' + rel)
            continue
        if not f:
            miss += 1
            ok = False
            lines.append('  مبصوم ومش موجود: ' + rel)
            continue
        got = sha(f)
        if got != want:
            ok = False
            lines.append('  بصمة مختلفة: %s · متوقع %s… · موجود %s…' % (rel, want[:12], got[:12]))
        else:
            pinned += 1
    lines.append('PINNED:   %d مطابق · UNMEASURED %d · MISSING %d' % (pinned, unm, miss))
    banned = 0
    for dp, dn, fn in os.walk(tree):
        dn[:] = [d for d in dn if d not in ('.git', 'build', '.gradle')]
        for f in fn:
            full = os.path.join(dp, f)
            for pat, why in BANNED:
                if pat in full:
                    banned += 1
                    ok = False
                    lines.append('  محظور: %s — %s' % (full.replace(tree, '.'), why))
                    break
    lines.append('BANNED:   %d' % banned)
    bad = 0
    for dp, dn, fn in os.walk(tree):
        dn[:] = [d for d in dn if d not in ('.git', 'build', '.gradle')]
        for f in fn:
            if not f.endswith(CONTENT_EXT) or f.endswith(CODE_EXT):
                continue
            full = os.path.join(dp, f)
            try:
                if os.path.getsize(full) > 8_000_000:
                    continue
                head = open(full, 'rb').read(4_000_000)
            except Exception:
                continue
            if b'404: Not Found' in head:
                bad += 1
                ok = False
                lines.append('  جسم خطأ: ' + full.replace(tree, '.'))
    lines.append('ERRORBODY: %d' % bad)
    lines.append('VERDICT: %s' % ('PASS' if ok else 'FAIL'))
    return ok, lines


def selftest():
    import tempfile, shutil
    root = tempfile.mkdtemp(prefix='spin_')
    good = 'console.log(1)\n'
    os.makedirs(os.path.join(root, 'app/src/main/assets'))
    open(os.path.join(root, 'app/src/main/assets/riyad.js'), 'w').write(good)
    open(os.path.join(root, 'app/src/main/assets/old.js'), 'w').write('404: Not Found')
    g = hashlib.sha256(good.encode()).hexdigest()
    src = os.path.join(root, 'SOURCES.md')
    open(src, 'w', encoding='utf-8').write('| الأصل | المسار | sha256 |\n|---|---|---|\n| رياض | `app/src/main/assets/riyad.js` | `%s` |\n' % g)
    cases = []
    ok, _ = run(root, src)
    cases.append(('مرجع مطابق + جسم خطأ موجود', ok, False))
    open(os.path.join(root, 'app/src/main/assets/riyad.js'), 'w').write('tampered\n')
    ok2, _ = run(root, src)
    cases.append(('بصمة مختلفة', ok2, False))
    open(os.path.join(root, 'app/src/main/assets/riyad.js'), 'w').write(good)
    os.makedirs(os.path.join(root, 'openiti'))
    open(os.path.join(root, 'openiti/riyad.js'), 'w').write(good)
    ok3, _ = run(root, src)
    cases.append(('openiti موجود', ok3, False))
    shutil.rmtree(os.path.join(root, 'openiti'))
    os.remove(os.path.join(root, 'app/src/main/assets/old.js'))
    ok4, _ = run(root, src)
    cases.append(('نظيف', ok4, True))
    ok5, _ = run(root, os.path.join(root, 'nope.md'))
    cases.append(('مفيش SOURCES', ok5, False))
    caught = 0
    for name, got, expect in cases:
        good_case = got == expect
        caught += good_case
        print('  %-34s expect=%-4s got=%-4s %s' % (name, 'PASS' if expect else 'FAIL', 'PASS' if got else 'FAIL', 'ok' if good_case else 'WRONG'))
    shutil.rmtree(root, ignore_errors=True)
    print('SELFTEST: cases=%d · correct=%d · verdict=%s' % (len(cases), caught, 'PASS' if caught == len(cases) else 'FAIL'))
    return caught == len(cases)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--sources', default='SOURCES.md')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        sys.exit(0 if selftest() else 1)
    ok, lines = run(a.tree, a.sources)
    print('\n'.join(lines))
    sys.exit(0 if ok else 1)


if __name__ == '__main__':
    main()
