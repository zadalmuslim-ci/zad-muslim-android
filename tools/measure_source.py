#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""قياس نسبة متن كتاب إلى مصدره — بشرط واحد: المصدر لازم يطابق الـsha المسجّل.

القاعدة (بعد ٨ حوادث مقام في يوم واحد): الرقم اللي بيطلع من مقام غلط أسوأ من مفيش رقم.
فالأداة دي **بتوقف** ولا بتطبع نسبة لو المصدر مش مطابق للمسجّل.

  python3 tools/measure_source.py <tree> <book> [<book> ...] [--src-dir DIR]

المصادر المسجّلة (من الشجرة نفسها):
  tools/SOURCE_MAP.tsv      book → معرّف المصدر المعتمد
  tools/SOURCES_URLS.tsv    معرّف المصدر → sha256
  tools/SOURCE_RATIOS.tsv   الرقم المرجعي الأخير (للمقارنة)

الحالات: OK · FAIL · NO_SHA · MISMATCH · NO_SOURCE · DISAGREE
"""
import hashlib
import io
import json
import lzma
import os
import re
import sys

HAR = re.compile('[\u064B-\u0652\u0670\u0653-\u0655\u06D6-\u06ED]')
AR = re.compile(r'[\u0621-\u064A\u0671-\u06D3]')
TOK = re.compile(r'@[A-Z]{2,8}\d+|ms\d+|PageV\d+P\d+')
PAGE = (re.compile(r'\[\s*ص\s*:\s*\d+\s*\]'), re.compile(r'ص\s*:\s*\d+'), re.compile(r'\[\s*\d+\s*\]'))


def letters(s):
    s = HAR.sub('', s)
    return len(AR.findall(s))


BASIS_RULES = [
    # (كلمة في عمود basis, تعبير بيتشال من المصدر)
    ('تعليق', re.compile(r'^\s*#?\s*تعليق\s+\S+.*$', re.M)),
    ('footnote', re.compile(r'^\s*__________.*$', re.M)),
]


def basis_strip(text, basis):
    applied = []
    for word, pat in BASIS_RULES:
        if word in (basis or ''):
            text = pat.sub(' ', text)
            applied.append(word)
    return text, applied


def norm_source(path):
    """حروف المصدر بعد شيل الأجهزة: #META# · ######OpenITI# · PageV · ms · @XX · [ص: N]."""
    keep = []
    for l in io.open(path, encoding='utf-8-sig', errors='replace').read().splitlines():
        t = l.lstrip('\ufeff')
        if t.startswith('#META#') or '######OpenITI#' in t[:16]:
            continue
        keep.append(l)
    s = TOK.sub(' ', '\n'.join(keep))
    for p in PAGE:
        s = re.sub(p, ' ', s)
    return s


def read_tsv(path, key_col=0, val_col=1):
    out = {}
    if not os.path.isfile(path):
        return out
    for l in io.open(path, encoding='utf-8').read().splitlines():
        if not l or l.startswith('#'):
            continue
        q = l.split('\t')
        if len(q) > max(key_col, val_col):
            out[q[key_col].strip()] = q[val_col].strip()
    return out


def read_ratios(path):
    out = {}
    if not os.path.isfile(path):
        return out
    head = None
    for l in io.open(path, encoding='utf-8').read().splitlines():
        if not l:
            continue
        q = l.split('\t')
        if head is None:
            head = q
            continue
        out[q[0]] = dict(zip(head, q))
    return out


def shipped_letters(tree, book):
    d = os.path.join(tree, 'app/src/main/assets/vol/data/oi_lz')
    if not os.path.isdir(d):
        return None, 0
    total = 0
    n = 0
    for f in sorted(os.listdir(d)):
        if not f.startswith(book) or not f.endswith('.lzma') or '_idx' in f:
            continue
        rest = f[len(book):-len('.lzma')]
        if rest and not rest.isdigit():
            continue
        raw = lzma.decompress(open(os.path.join(d, f), 'rb').read(), format=lzma.FORMAT_AUTO).decode('utf-8', 'replace')
        m = re.search(r'DB\.oi\["([^"]+)"\]=', raw)
        if not m:
            continue
        rows = json.loads(raw[m.end():].rstrip().rstrip(';'))
        n += 1
        for it in rows:
            total += letters(it[0] or '') + letters(it[1] or '')
    return total, n


def main():
    args = [a for a in sys.argv[1:]]
    src_dir = '/tmp/src'
    if '--src-dir' in args:
        i = args.index('--src-dir')
        src_dir = args[i + 1]
        del args[i:i + 2]
    if len(args) < 2:
        print(__doc__)
        sys.exit(2)
    tree = args[0]
    books = args[1:]

    smap = read_tsv(os.path.join(tree, 'tools/SOURCE_MAP.tsv'))
    surls = read_tsv(os.path.join(tree, 'tools/SOURCES_URLS.tsv'), 0, 2)
    surls = {k[:-4] if k.endswith('.txt') else k: v for k, v in surls.items()}
    ratios = read_ratios(os.path.join(tree, 'tools/SOURCE_RATIOS.tsv'))

    bad = 0
    for book in books:
        sid = smap.get(book)
        shipped, nfiles = shipped_letters(tree, book)
        if not sid:
            print('%-12s NO_SOURCE      — مفيش صف في SOURCE_MAP · الملفات في الشجرة: %d' % (book, nfiles))
            bad += 1
            continue
        path = os.path.join(src_dir, sid + '.txt')
        if not os.path.isfile(path):
            print('%-12s NO_SOURCE      — المصدر %s مش موجود في %s' % (book, sid, src_dir))
            bad += 1
            continue
        actual = hashlib.sha256(open(path, 'rb').read()).hexdigest()
        expected = surls.get(sid) or (ratios.get(book, {}).get('source_sha256') or '')
        if not expected:
            print('%-12s NO_SHA         — مفيش sha مسجّل لـ%s · مش هطبع نسبة' % (book, sid))
            bad += 1
            continue
        if actual != expected:
            print('%-12s MISMATCH       — المصدر مش مطابق · متوقع %s… · الموجود %s… · مش هطبع نسبة'
                  % (book, expected[:16], actual[:16]))
            bad += 1
            continue
        row = ratios.get(book, {})
        basis = (row.get('basis', '') or '') + ' ' + (row.get('denominator', '') or '')
        src_txt, applied = basis_strip(norm_source(path), basis)
        den = letters(src_txt)
        ratio = (shipped / den) if den else 0.0
        ref = ratios.get(book, {}).get('ratio', '')
        verdict = 'OK' if ratio >= 0.995 else 'FAIL'
        extra = ''
        if ref:
            try:
                if abs(float(ref) - ratio) > 0.01:
                    extra = ' · DISAGREE مع SOURCE_RATIOS (%s)' % ref
            except ValueError:
                pass
        print('%-12s %-12s ملفات=%d · متن=%d · مصدر=%d · نسبة=%.4f · sha=%s…%s%s'
              % (book, verdict, nfiles, shipped, den, ratio, actual[:12],
                 (' · basis: ' + ','.join(applied)) if applied else '', extra))
        if verdict == 'FAIL':
            bad += 1
    sys.exit(1 if bad else 0)


if __name__ == '__main__':
    main()
