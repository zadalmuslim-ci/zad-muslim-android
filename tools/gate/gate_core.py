#!/usr/bin/env python3
"""نواة البوابة: مسح الشجرة + المقارنة. بتستخدمها content_gate و gate_selftest."""
import os, hashlib, collections, json

# مجلدات مش مصدر: ناتج بناء أو vcs أو كاش. من غير الاستبعاد ده، البوابة بتقيس app/build/
# بعد كل بناء فتشوف ٩ تغييرات على نفس الـbaseline اللي عدّت قبله.
SKIP_DIRS = {'.git', '.gradle', '.kotlin', '.idea', '__pycache__', 'build', 'node_modules', '.cxx'}
# البازلاين ملف جوّه الشجرة، وبيتكتب بعد المسح — فمسحه في نفسه بيخلّي md5 بيتغيّر كل مرة
# ويطلع FAIL كدب. البازلاين ميقيسش نفسه.
SKIP_FILES = {'run_baseline.json'}

CONTENT_EXT = ('.js', '.json', '.txt', '.pack', '.lzma', '.gz', '.db')
CODE_EXT = ('.kt', '.java', '.gradle', '.pro')
DYNAMIC = ('getIdentifier', 'assets.open(', 'openFd(', 'AssetManager')

def md5f(p):
    h = hashlib.md5()
    with open(p, 'rb') as f:
        for chunk in iter(lambda: f.read(1 << 20), b''):
            h.update(chunk)
    return h.hexdigest()

def words(p):
    try:
        return len(open(p, encoding='utf-8', errors='ignore').read().split())
    except OSError:
        return 0

def _walk(root):
    """os.walk بعد استبعاد مجلدات المخرجات والـvcs — البوابة بتقيس المصدر مش ناتج البناء."""
    for dp, dirs, fs in os.walk(root):
        dirs[:] = sorted(d for d in dirs if d not in SKIP_DIRS)
        yield dp, dirs, fs

def code_blob(root):
    out = []
    for dp, _, fs in _walk(root):
        fs = [f for f in fs if f not in SKIP_FILES]
        for f in fs:
            if f.endswith(CODE_EXT):
                try:
                    out.append(open(os.path.join(dp, f), encoding='utf-8', errors='ignore').read())
                except OSError:
                    pass
    return '\n'.join(out)

def index_blob(root):
    """كل الملفات اللى بتشتغل كفهرس (manifest/json/txt) — القارئ الديناميكى بيقرا منها."""
    out = []
    for dp, _, fs in _walk(root):
        fs = [f for f in fs if f not in SKIP_FILES]
        for f in fs:
            if f.endswith(('.manifest', '.json', '.idx', '.csv')) or 'manifest' in f:
                try:
                    out.append(open(os.path.join(dp, f), encoding='utf-8', errors='ignore').read())
                except OSError:
                    pass
    return '\n'.join(out)

def scan(root, code_text=None):
    """بيرجع قاموس: books · files · size · dups · orphans · screen"""
    books, files, size, orphans = {}, {}, 0, []
    code = code_blob(root) if code_text is None else code_text
    refs = code + '\n' + index_blob(root)
    for dp, _, fs in _walk(root):
        fs = [f for f in fs if f not in SKIP_FILES]
        for f in sorted(fs):
            p = os.path.join(dp, f)
            rel = os.path.relpath(p, root)
            if not f.endswith(CONTENT_EXT):
                continue
            h = md5f(p); s = os.path.getsize(p)
            files[rel] = h; size += s
            if f.endswith('.txt'):
                books[rel] = words(p)
            if f not in refs:
                orphans.append(rel)
    by = collections.defaultdict(list)
    for p, h in files.items():
        by[h].append(p)
    dups = {h: ps for h, ps in by.items() if len(ps) > 1}
    return {'books': books, 'files': files, 'size': size,
            'dups': dups, 'orphans': orphans, 'screen': len(books)}

def compare(base, cur, deletions=None, size_tol=1.0):
    """بيرجع ليستة (نوع, تفصيل). فاضية = نجاح."""
    dels = deletions or {}
    out = []
    for k, w in base['books'].items():
        if k not in cur['books']:
            out.append(('book_missing', k))
        elif cur['books'][k] < w:
            d = w - cur['books'][k]
            if dels.get(k, 0) >= d:
                continue
            out.append(('words_dropped', f'{k}:-{d}'))
    for p, h in base['files'].items():
        if p not in cur['files']:
            if p not in dels:
                out.append(('file_missing', p))
        elif cur['files'][p] != h:
            if p not in dels:
                out.append(('md5_changed', p))
    if cur['screen'] < base['screen']:
        out.append(('screen_dropped', f"{base['screen']}->{cur['screen']}"))
    for h, ps in cur['dups'].items():
        if h not in base['dups']:
            out.append(('dup_added', ','.join(ps[:2])))
    for o in cur['orphans']:
        if o not in base['orphans']:
            out.append(('orphan_added', o))
    if base['size']:
        g = (cur['size'] - base['size']) / base['size'] * 100
        if g > size_tol:
            out.append(('size_growth', f'{g:.2f}%'))
    return out
