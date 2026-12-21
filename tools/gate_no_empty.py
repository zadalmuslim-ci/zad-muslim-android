#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G_NO_EMPTY: مفيش ملف محتوى فاضي أو تالف في الشجرة.

١) أي ملف .lzma حجمه ٠ بايت = FAIL بالاسم.
٢) أي ملف بصمته مختلفة عن TREE_MANIFEST.txt = FAIL بالاسم.
٣) ملف مش في المانيفست = UNLISTED (بيتقال، مش FAIL — المانيفست ممكن يتأخر).
٤) ملف بصيغة مش مقروءة (مش LZMA) = FAIL.

الاستخدام:
    python3 tools/gate_no_empty.py [root]
    python3 tools/gate_no_empty.py [root] --canary   # كاناري على شجرة مصنوعة: كل عطل لازم يتمسك
    python3 tools/gate_no_empty.py [root] --counts   # طباعة عدّاد المتن/غير المتن (بطيء: بيفك ضغط كل الأجزاء)

كود الخروج: ٠ = الشجرة نضيفة (والكاناري مسك) · ١ = فيه عطل أو الكاناري فوّت.
2026-12-21: `--canary` كان بيتقرا كمسار شجرة (`root = sys.argv[1]`)، وكان بيحمرّ على الشجرة
نفسها لو أي ملف مش في المانيفست. بقى كاناري على شجرة مصنوعة جوّاه، مش على محتوى الشجرة الحقيقية.
"""
import hashlib
import lzma
import os
import shutil
import sys
import tempfile

REL = 'app/src/main/assets/vol/data/oi_lz'
MAN = 'tools/TREE_MANIFEST.txt'


def read_manifest(path):
    m = {}
    if not os.path.exists(path):
        return m
    with open(path, encoding='utf-8') as f:
        for line in f:
            line = line.rstrip('\n')
            if not line or line.startswith('#'):
                continue
            parts = line.split(None, 1)
            if len(parts) != 2:
                continue
            sha, p = parts
            m[p.lstrip('./')] = sha
    return m


def check(root='.'):
    d = os.path.join(root, REL)
    if not os.path.isdir(d):
        return None, f'مجلد المحتوى مش موجود: {REL}'
    man = read_manifest(os.path.join(root, MAN))
    empty, mismatch, unlisted, ok = [], [], [], 0
    files = [f for f in sorted(os.listdir(d)) if f.endswith('.lzma')]
    for f in files:
        p = os.path.join(d, f)
        size = os.path.getsize(p)
        if size == 0:
            empty.append(f)
            continue
        try:
            lzma.decompress(open(p, 'rb').read(), format=lzma.FORMAT_ALONE)
        except Exception:
            empty.append(f + ' (تالف)')
            continue
        rel = f'{REL}/{f}'
        sha = hashlib.sha256(open(p, 'rb').read()).hexdigest()
        if rel in man:
            if man[rel] != sha:
                mismatch.append(f)
            else:
                ok += 1
        else:
            unlisted.append(f)
    listed = [k for k in man if k.startswith(REL + '/') and k.endswith('.lzma')]
    bad = []
    if len(listed) != len(files):
        bad.append(f'المانيفست والمجلد مختلفين: {len(listed)} مدخل مقابل {len(files)} ملف')
    if empty:
        bad.append(f'{len(empty)} ملف فاضي/تالف: ' + ', '.join(empty[:5]))
    if mismatch:
        bad.append(f'{len(mismatch)} بصمة مختلفة: ' + ', '.join(mismatch[:5]))
    if unlisted:
        bad.append(f'{len(unlisted)} ملف مش في المانيفست: ' + ', '.join(unlisted[:5]))
    if bad:
        return False, ' · '.join(bad)
    return True, f'{ok} مطابق · {len(unlisted)} مش في المانيفست · صفر فاضي'


def _make_tree(base, n=3, empty_first=False, corrupt=False, badhash=False, no_dir=False):
    """شجرة مصنوعة: `n` ملف lzma سليم + مانيفست ببصماتهم، وبعدين عطل واحد لو مطلوب."""
    d = os.path.join(base, REL)
    if no_dir:
        return base
    os.makedirs(d)
    os.makedirs(os.path.join(base, 'tools'), exist_ok=True)
    lines = []
    payloads = {}
    for i in range(n):
        raw = ('DB.oi["k%02d"]=[["عنوان %d","متن %d"]];' % (i, i, i)).encode('utf-8')
        payloads['k%02d.lzma' % i] = lzma.compress(raw, format=lzma.FORMAT_ALONE)
    if empty_first:
        payloads['k00.lzma'] = b''
    if corrupt:
        payloads['k01.lzma'] = b'not an lzma stream at all'
    if badhash:
        payloads['k02.lzma'] = lzma.compress(b'DB.oi["k02"]=[["x","y"]];', format=lzma.FORMAT_ALONE)
    for name, data in payloads.items():
        open(os.path.join(d, name), 'wb').write(data)
    for name in sorted(payloads):
        rel = '%s/%s' % (REL, name)
        # البصمة المعلنة = بصمة النسخة السليمة، مش النسخة المعطوبة
        good = payloads[name]
        if badhash and name == 'k02.lzma':
            good = lzma.compress(b'DB.oi["k02"]=[["x","y"]];', format=lzma.FORMAT_ALONE) + b'x'
        lines.append('%s  ./%s' % (hashlib.sha256(good).hexdigest(), rel))
    open(os.path.join(base, MAN), 'w', encoding='utf-8').write('\n'.join(lines) + '\n')
    return base


def canary():
    from canary_harness import run
    base = tempfile.mkdtemp(prefix='no-empty-canary-')

    def strict(**kw):
        d = _make_tree(os.path.join(base, 't%d' % len(os.listdir(base))), **kw)
        ok, msg = check(d)
        return (ok is True), msg

    try:
        return run('G_NO_EMPTY', [
            ("شجرة نضيفة ⇒ PASS", True, lambda: strict()),
            ("ملف ٠ بايت ⇒ FAIL", False, lambda: strict(empty_first=True)),
            ("ملف مش LZMA ⇒ FAIL", False, lambda: strict(corrupt=True)),
            ("بصمة مختلفة عن المانيفست ⇒ FAIL", False, lambda: strict(badhash=True)),
            ("مجلد المحتوى مش موجود ⇒ FAIL (N/A مش PASS)", False, lambda: strict(no_dir=True)),
        ])
    finally:
        shutil.rmtree(base, ignore_errors=True)


def matn_counts(root='.'):
    """العدّاد الصح: أقسام فيها متن مقابل أقسام مش متن (فاصل/حاشية/ترويسة).

    قاعدة ١٢ ديسمبر: «مش متن» ≠ «يتشال». الوسم بيريح العدّاد وبيسيب المحتوى.
    """
    import json as _json
    import re as _re
    head = _re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', _re.S)
    ar = _re.compile('[\u0621-\u064A]')
    d = os.path.join(root, REL)
    tot = matn = 0
    if not os.path.isdir(d):
        return 0, 0, 0
    for f in sorted(os.listdir(d)):
        if not f.endswith('.lzma') or '_idx' in f:
            continue
        raw = open(os.path.join(d, f), 'rb').read()
        try:
            t = lzma.decompress(raw, format=lzma.FORMAT_ALONE).decode('utf-8')
        except Exception:
            continue
        m = head.match(t)
        if not m:
            continue
        obj, _ = _json.JSONDecoder().raw_decode(t[m.end():])
        tot += len(obj)
        matn += sum(1 for r in obj if ar.search(r[1] or ''))
    return tot, matn, tot - matn


if __name__ == '__main__':
    flags = [a for a in sys.argv[1:] if a.startswith('--')]
    pos = [a for a in sys.argv[1:] if not a.startswith('--')]
    root = pos[0] if pos else '.'
    if '--canary' in flags or '--selftest' in flags:
        print('== كاناري G_NO_EMPTY')
        sys.exit(canary())
    ok, why = check(root)
    print(('PASS' if ok else 'FAIL' if ok is False else 'N/A'), '-', why)
    if '--counts' in flags:
        tot, matn, non = matn_counts(root)
        print(f'G_NO_EMPTY: {tot} قسم · منها {matn} فيها متن · {non} مش متن')
    sys.exit(0 if ok else 1)
