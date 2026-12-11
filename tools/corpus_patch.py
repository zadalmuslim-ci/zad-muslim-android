#!/usr/bin/env python3
"""Corpus marker removal (order of 2026-12-05). Reads the staged tree, writes patched copies at a NEW path.
Originals are never touched. .lzma output uses the original settings (LZMA-alone, lc=2 lp=0 pb=0, dict 2 MiB; reproduces an unchanged file byte-for-byte).
Rules: CHECK | ms#### / PageV##P### | ######OpenITI# | ### $BIO_MAN$ | literal <\\n> (backslash-n, empty tag).
Never touched: & !<..>! < < > > ؟؟؟ [[ ]] ODbL texts.
"""
import csv, hashlib, json, lzma, os, re, sys
ROOT = '/tmp/stage/assets/app/data'
OUT = '/downloads/corpus_patch_20261205'
T = r'(?:PageV\d+P\d+|ms\d{3,})'
RULES = [
 ('CHECK_title', re.compile(r'"CHECK '), '"'),
 ('CHECK_text',  re.compile(r'(?<!")CHECK '), ''),
 ('ms_pageV',    re.compile(r' %s(?: %s)*(?= |\\|")' % (T, T)), ''),
 ('pageV_start', re.compile(r'(?<=")PageV\d+P\d+ '), ''),
 ('openiti',     re.compile(r'\ufeff?######OpenITI#(?:\\n)?'), ''),
 ('bio_man',     re.compile(r'### \$BIO_MAN\$ ?'), ''),
 ('empty_tag',   re.compile(r' ?<\\n>'), ''),
]
AR = re.compile('[\u0621-\u064A]')
LZ = [{'id': lzma.FILTER_LZMA1, 'dict_size': 2 << 20, 'lc': 2, 'lp': 0, 'pb': 0}]

def rd(p):
    b = open(p, 'rb').read()
    return lzma.decompress(b) if p.endswith('.lzma') else b

def main():
    rows = list(csv.DictReader(open('/tmp/markers.csv', encoding='utf-8')))
    want = {'CHECK', 'shamela_ms', 'pageV', 'md_hash', 'html_lt'}
    files = sorted({r['file'] for r in rows if r['marker'] in want})
    os.makedirs(OUT, exist_ok=True)
    rep = []; glue = []; total = {}
    for f in files:
        src = os.path.join(ROOT, f)
        raw = rd(src); t = raw.decode('utf-8')
        cnt = {}; new = t
        for name, rx, rep_ in RULES:
            def sub(m, name=name, rep_=rep_):
                s, e = m.start(), m.end()
                l = new_text[s - 1] if s else ''; r = new_text[e] if e < len(new_text) else ''
                if AR.match(l or ' ') and AR.match(r or ' ') and rep_ == '':
                    glue.append((f, name, new_text[max(0, s - 20):e + 20]))
                cnt[name] = cnt.get(name, 0) + 1
                return rep_
            new_text = new
            new = rx.sub(sub, new)
        if new == t:
            continue
        b = new.encode('utf-8')
        dst = os.path.join(OUT, f)
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        data = lzma.compress(b, format=lzma.FORMAT_ALONE, filters=LZ) if f.endswith('.lzma') else b
        assert lzma.decompress(data) == b if f.endswith('.lzma') else True
        open(dst, 'wb').write(data)
        for k, v in cnt.items(): total[k] = total.get(k, 0) + v
        rep.append({'file': f, 'rules': cnt, 'chars_before': len(t), 'chars_after': len(new),
                    'bytes_before': len(raw), 'bytes_after': len(b),
                    'sha_before': hashlib.sha256(raw).hexdigest(), 'sha_after': hashlib.sha256(b).hexdigest(),
                    'out_size': len(data), 'in_size': os.path.getsize(src)})
    json.dump({'files': rep, 'totals': total, 'glued': glue}, open(os.path.join(OUT, '_report.json'), 'w'), ensure_ascii=False, indent=1)
    print('files patched', len(rep), 'totals', total, 'glued', len(glue))

main()
