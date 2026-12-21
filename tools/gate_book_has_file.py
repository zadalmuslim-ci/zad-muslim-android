#!/usr/bin/env python3
# © زاد المسلم · 2026
"""بوابة: كتاب معروض في الكتالوج بلا ملف مشحون = FAIL بالاسم.

المصدر الوحيد للحقيقة هو **الملفات**: مجلد أصول الـAPK + فهرس الباك المنشور. مش عمود `files` في
الكتالوج (فاضي لـ٢٧٦ صف، ومعظمهم ملفاتهم موجودة بالمسار المشتق من المفتاح)، ومش `MANIFEST_ALL.tsv`
(إعلان مانيفست لباك اتبنى بره الشجرة، مش تحقق بايتات).

    python3 tools/gate_book_has_file.py --tree . --pack /path/zad_corpus.pack
"""
import argparse, json, os, re, sys


def pack_paths(pack):
    if not pack or not os.path.exists(pack):
        return set()
    raw = open(pack, 'rb').read()
    return {m.decode() for m in re.findall(rb'data/oi_lz/[a-z0-9_]+\.lzma', raw)}


def _present(tree, assets, pk, path):
    """ملف مشحون = موجود تحت أصول الـAPK (بأي امتداد)، أو داخل فهرس الباك المنشور."""
    if path.endswith('.lzma'):
        return os.path.basename(path) in assets or path in pk
    for cand in (os.path.join(tree, 'app/src/main/assets', path),
                 os.path.join(tree, 'app/src/main/assets/vol', path),
                 os.path.join(tree, 'app/src/main/assets/vol', 'data', os.path.basename(path))):
        if os.path.exists(cand):
            return True
    return False


def wanted(book):
    """المسارات اللي التطبيق بيدوّر عليها فعلًا، بنفس منطق OiPaths."""
    key = book['key']
    parts = book.get('parts') or []
    n = int(book.get('n') or 1)
    if (book.get('src') or 'oi') == 'direct':
        return [p for p in (book.get('files') or [])]
    out = []
    if parts:
        for v in range(1, max(n, len(parts)) + 1):
            pk = (parts[v - 1].split('|')[0].strip() if v - 1 < len(parts) else key) or key
            out.append("data/oi_lz/%s01.lzma" % pk)
    else:
        out = ["data/oi_lz/%s%02d.lzma" % (key, v) for v in range(1, n + 1)]
    return out


def canary():
    """كتاب في الكتالوج بلا ملف = FAIL، ولما الملف يتحط = PASS. الاتجاهين لازم يتحققوا."""
    import shutil, tempfile
    tmp = tempfile.mkdtemp(prefix='bhf_canary_')
    fails = []

    def check(label, want, got):
        ok = want == got
        print('%s %s (متوقع %s · طلع %s)' % ('PASS' if ok else 'FAIL', label, want, got))
        if not ok:
            fails.append(label)

    def run(tree):
        old = sys.argv
        sys.argv = ['gate_book_has_file.py', '--tree', tree]
        try:
            return main()
        finally:
            sys.argv = old

    try:
        a = os.path.join(tmp, 'app/src/main/assets')
        lz = os.path.join(a, 'vol/data/oi_lz')
        os.makedirs(lz)
        json.dump({'books': [{'key': 'aaa', 'cat': 'x', 'name': 'كتاب', 'n': 1}]},
                  open(os.path.join(a, 'oi_books.json'), 'w', encoding='utf-8'))
        check('١) كتاب بلا ملف', 1, run(tmp))
        open(os.path.join(lz, 'aaa01.lzma'), 'wb').write(b'x' * 10)
        check('٢) الملف موجود', 0, run(tmp))
        json.dump({'books': [{'key': 'aaa', 'cat': 'x', 'name': 'كتاب', 'n': 1},
                             {'key': 'bbb', 'cat': 'x', 'name': 'تاني', 'n': 1}]},
                  open(os.path.join(a, 'oi_books.json'), 'w', encoding='utf-8'))
        check('٣) كتاب تاني بلا ملف', 1, run(tmp))
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    if fails:
        print('CANARY FAIL: %d حالة مش متمسكة' % len(fails))
        return 1
    print('CANARY OK — كل الحالات متمسكة')
    return 0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--pack', default='')
    ap.add_argument('--canary', action='store_true')
    a = ap.parse_args()
    if a.canary:
        return canary()
    cat = json.load(open(os.path.join(a.tree, 'app/src/main/assets/oi_books.json'), encoding='utf-8'))
    adir = os.path.join(a.tree, 'app/src/main/assets/vol/data/oi_lz')
    assets = set(os.listdir(adir)) if os.path.isdir(adir) else set()
    pk = pack_paths(a.pack)

    shown, ok, bad, dropped = 0, 0, [], 0
    for b in cat['books']:
        if b.get('alias'):
            continue
        if b.get('hidden'):
            dropped += 1
            continue
        shown += 1
        paths = wanted(b)
        if not paths:
            bad.append((b['key'], b.get('name', ''), 'no path derivable'))
            continue
        have = any(_present(a.tree, assets, pk, p) for p in paths)
        if have:
            ok += 1
        else:
            bad.append((b['key'], b.get('name', ''), paths[0]))

    print('CATALOGUE: shown=%d hidden_dropped=%d with_file=%d without_file=%d'
          % (shown, dropped, ok, len(bad)))
    for k, n, p in bad:
        print('FAIL: %s | %s | %s' % (k, n, p))
    print('VERDICT: ' + ('PASS' if not bad else 'FAIL'))
    return 0 if not bad else 1


if __name__ == '__main__':
    sys.exit(main())
