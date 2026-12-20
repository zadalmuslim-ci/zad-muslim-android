#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G_NO_EMPTY: مفيش ملف محتوى فاضي أو تالف في الشجرة.

١) أي ملف .lzma حجمه ٠ بايت = FAIL بالاسم.
٢) أي ملف بصمته مختلفة عن TREE_MANIFEST.txt = FAIL بالاسم.
٣) ملف مش في المانيفست = UNLISTED (بيتقال، مش FAIL — المانيفست ممكن يتأخر).
٤) كاناري: --canary بيفضّي ملف في نسخة مؤقتة وبيتأكد إن البوابة بتفشل.
"""
import hashlib, os, re, shutil, sys, tempfile, lzma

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
    for f in sorted(os.listdir(d)):
        if not f.endswith('.lzma'):
            continue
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
    if len(listed) != len([f for f in os.listdir(d) if f.endswith('.lzma')]):
        bad.append(f'المانيفست والمجلد مختلفين: {len(listed)} مدخل مقابل '
                   f'{len([f for f in os.listdir(d) if f.endswith(".lzma")])} ملف')
    if empty:
        bad.append(f'{len(empty)} ملف فاضي/تالف: ' + ', '.join(empty[:5]))
    if mismatch:
        bad.append(f'{len(mismatch)} بصمة مختلفة: ' + ', '.join(mismatch[:5]))
    if unlisted:
        bad.append(f'{len(unlisted)} ملف مش في المانيفست: ' + ', '.join(unlisted[:5]))
    if bad:
        return False, ' · '.join(bad)
    return True, f'{ok} مطابق · {len(unlisted)} مش في المانيفست · صفر فاضي'


def canary(root='.'):
    """يفضّي ملف في نسخة مؤقتة — البوابة لازم تفشل."""
    tmp = tempfile.mkdtemp()
    src = os.path.join(root, REL)
    dst = os.path.join(tmp, REL)
    os.makedirs(dst)
    os.makedirs(os.path.join(tmp, 'tools'))
    files = [f for f in sorted(os.listdir(src)) if f.endswith('.lzma')][:3]
    for f in files:
        shutil.copy2(os.path.join(src, f), os.path.join(dst, f))
    # مانيفست مؤقت لنفس الملفات بس — عشان الكاناري يقيس ما يهمّه
    man = read_manifest(os.path.join(root, MAN))
    with open(os.path.join(tmp, MAN), 'w', encoding='utf-8') as mf:
        for f in files:
            rel = f'{REL}/{f}'
            if rel in man:
                mf.write(f'{man[rel]}  ./{rel}\n')
    ok1, _ = check(tmp)
    open(os.path.join(dst, files[0]), 'wb').close()      # فضّي ملف
    ok2, why2 = check(tmp)
    shutil.rmtree(tmp)
    return (ok1 is True) and (ok2 is False), f'قبل: {ok1} · بعد التفريغ: {ok2} ({why2[:60]})'


def _re_ar():
    import re as _r
    return _r.compile('[\u0621-\u064A]')


def matn_counts(root='.'):
    """العدّاد الصح: أقسام فيها متن مقابل أقسام مش متن (فاصل/حاشية/ترويسة).

    قاعدة ١٢ ديسمبر: «مش متن» ≠ «يتشال». الوسم بيريح العدّاد وبيسيب المحتوى.
    """
    import json as _json, lzma as _lzma
    head = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)
    d = os.path.join(root, REL)
    tot = matn = 0
    for f in sorted(os.listdir(d)):
        if not f.endswith('.lzma') or '_idx' in f:
            continue
        raw = open(os.path.join(d, f), 'rb').read()
        try:
            t = _lzma.decompress(raw, format=_lzma.FORMAT_ALONE).decode('utf-8')
        except Exception:
            continue
        m = head.match(t)
        obj, _ = _json.JSONDecoder().raw_decode(t[m.end():])
        tot += len(obj)
        matn += sum(1 for r in obj if _re_ar().search(r[1] or ''))
    return tot, matn, tot - matn


if __name__ == '__main__':
    root = sys.argv[1] if len(sys.argv) > 1 else '.'
    ok, why = check(root)
    print(('PASS' if ok else 'FAIL' if ok is False else 'N/A'), '-', why)
    tot, matn, non = matn_counts(root)
    print(f'G_NO_EMPTY: {tot} قسم · منها {matn} فيها متن · {non} مش متن')
    if '--canary' in sys.argv:
        c, w = canary(root)
        print(('CANARY PASS' if c else 'CANARY FAIL'), '-', w)
        sys.exit(0 if (ok and c) else 1)
    sys.exit(0 if ok else 1)
