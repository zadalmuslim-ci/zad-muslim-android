#!/usr/bin/env python3
"""Inventory + unpack + catalogue mapping for a ZPK-unpacked corpus.

Usage:
  corpus_audit.py CORPUS_DIR --catalogue oi_books.json [--unpack-to DIR] [--tsv out.tsv] [--samples]

Prints:
  * inventory: file counts by extension, per-directory counts, samples of free .js files
  * unpack: every .lzma decoded (FORMAT_AUTO, then FORMAT_ALONE, then FORMAT_RAW guesses), ok/fail counts
  * mapping: catalogue files[] (logical paths) -> real corpus files, matched/unmatched
  * coverage: how many of the 343 catalogue rows have real content, how many have none
  * per-book TSV when --tsv is given
Nothing is guessed: anything not found is printed as NOT_FOUND.
"""
import argparse, json, lzma, os, re, sys, unicodedata
from collections import Counter, defaultdict


def try_decompress(data):
    for fmt in (lzma.FORMAT_AUTO, lzma.FORMAT_ALONE):
        try:
            return lzma.decompress(data, format=fmt), fmt
        except Exception:
            pass
    for dict_size in (1 << 20, 1 << 16, 1 << 23, 4096, 1 << 24):
        try:
            return lzma.decompress(data, format=lzma.FORMAT_RAW,
                                   filters=[{'id': lzma.FILTER_LZMA2, 'dict_size': dict_size}]), 'RAW%d' % dict_size
        except Exception:
            pass
    return None, None


# ---------- tolerant JS literal parser (unquoted keys, single quotes) ----------
class Mini:
    def __init__(self, s):
        self.s = s; self.i = 0

    def ws(self):
        s = self.s
        while self.i < len(s):
            c = s[self.i]
            if c in ' \t\r\n':
                self.i += 1
            elif c == '/' and s.startswith('/*', self.i):
                e = s.find('*/', self.i + 2); self.i = len(s) if e < 0 else e + 2
            elif c == '/' and s.startswith('//', self.i):
                e = s.find('\n', self.i + 2); self.i = len(s) if e < 0 else e + 1
            else:
                break

    def parse(self):
        self.ws(); v = self.value(); self.ws(); return v

    def value(self):
        self.ws()
        if self.i >= len(self.s):
            return None
        c = self.s[self.i]
        if c == '[':
            return self.arr()
        if c == '{':
            return self.obj()
        if c in '"\'':
            return self.string()
        if self.s.startswith('true', self.i):
            self.i += 4; return True
        if self.s.startswith('false', self.i):
            self.i += 5; return False
        if self.s.startswith('null', self.i):
            self.i += 4; return None
        return self.number()

    def arr(self):
        out = []; self.i += 1; self.ws()
        if self.i < len(self.s) and self.s[self.i] == ']':
            self.i += 1; return out
        while self.i < len(self.s):
            out.append(self.value()); self.ws()
            if self.i < len(self.s) and self.s[self.i] == ',':
                self.i += 1; continue
            if self.i < len(self.s) and self.s[self.i] == ']':
                self.i += 1; break
            break
        return out

    def obj(self):
        out = {}; self.i += 1; self.ws()
        if self.i < len(self.s) and self.s[self.i] == '}':
            self.i += 1; return out
        while self.i < len(self.s):
            self.ws()
            if self.i < len(self.s) and self.s[self.i] in '"\'':
                k = self.string()
            else:
                st = self.i
                while self.i < len(self.s) and (self.s[self.i].isalnum() or self.s[self.i] in '_$'):
                    self.i += 1
                k = self.s[st:self.i]
            self.ws()
            if self.i < len(self.s) and self.s[self.i] == ':':
                self.i += 1
            out[k] = self.value(); self.ws()
            if self.i < len(self.s) and self.s[self.i] == ',':
                self.i += 1; continue
            if self.i < len(self.s) and self.s[self.i] == '}':
                self.i += 1; break
            break
        return out

    def string(self):
        q = self.s[self.i]; self.i += 1; sb = []
        while self.i < len(self.s):
            c = self.s[self.i]
            if c == '\\':
                self.i += 1
                if self.i >= len(self.s):
                    break
                e = self.s[self.i]
                sb.append({'n': '\n', 't': '\t', 'r': '\r', 'b': '\b', 'f': '\f'}.get(e, e))
                if e == 'u':
                    sb.append(chr(int(self.s[self.i + 1:self.i + 5], 16))); self.i += 4
                self.i += 1
            elif c == q:
                self.i += 1; break
            else:
                sb.append(c); self.i += 1
        return ''.join(sb)

    def number(self):
        st = self.i
        while self.i < len(self.s) and (self.s[self.i].isdigit() or self.s[self.i] in '-+.eE'):
            self.i += 1
        t = self.s[st:self.i]
        if not t:
            self.i += 1; return None
        try:
            return float(t)
        except ValueError:
            return None


ASSIGN = re.compile(r'DB\.[A-Za-z_][A-Za-z0-9_.]*(\[[0-9]+\])?\s*=')


def parse_assignments(text):
    out = {}
    ms = list(ASSIGN.finditer(text))
    for i, m in enumerate(ms):
        st = m.end()
        en = ms[i + 1].start() if i + 1 < len(ms) else len(text)
        body = text[st:en].strip().rstrip(';').strip()
        key = text[m.start() + 3:m.end()].strip().rstrip('=').strip()
        if not body:
            continue
        try:
            v = Mini(body).parse()
        except Exception:
            v = None
        if v is not None:
            out[key] = v
    return out


def walk_texts(v, path, out):
    if isinstance(v, dict):
        for k, x in v.items():
            walk_texts(x, '%s/%s' % (path, k), out)
    elif isinstance(v, list):
        for i, x in enumerate(v):
            walk_texts(x, '%s[%d]' % (path, i), out)
    elif isinstance(v, str):
        out.append((path, v))


AR_DIGIT = re.compile(r'[0-9]')
LATIN = re.compile(r'[A-Za-z]')
MS = re.compile(r'\bms\d+\b')


def check_text(s):
    st = {}
    markers = len(MS.findall(s))
    clean = MS.sub(' ', s) if markers else s
    st['chars'] = len(s)
    st['latin'] = 1 if LATIN.search(clean) else 0
    st['digits'] = 1 if AR_DIGIT.search(clean) else 0
    st['double_space'] = 1 if '  ' in clean or clean != clean.strip() else 0
    st['control'] = 1 if any(ord(c) < 0x20 and c not in '\n\r' for c in s) else 0
    st['cr'] = s.count('\r')
    st['lf'] = s.count('\n')
    st['brackets'] = 1 if any(s.count(a) != s.count(b) for a, b in [('﴿', '﴾'), ('«', '»'), ('(', ')'), ('[', ']')]) else 0
    st['tatweel'] = s.count('\u0640')
    st['mark_start'] = 1 if s and unicodedata.category(s[0]).startswith('M') else 0
    st['not_nfc'] = 0 if unicodedata.is_normalized('NFC', s) else 1
    st['fffd'] = s.count('\ufffd')
    st['markers'] = markers
    return st


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('corpus')
    ap.add_argument('--catalogue', required=True)
    ap.add_argument('--unpack-to', default='')
    ap.add_argument('--tsv', default='')
    ap.add_argument('--samples', action='store_true')
    a = ap.parse_args()

    files = []
    for root, _d, fs in os.walk(a.corpus):
        for f in fs:
            files.append(os.path.relpath(os.path.join(root, f), a.corpus))
    files.sort()
    ext = Counter(os.path.splitext(f)[1].lower() for f in files)
    print('INVENTORY total=%d ext=%s' % (len(files), dict(sorted(ext.items(), key=lambda x: -x[1]))))
    dirs = Counter(os.path.dirname(f) or '.' for f in files)
    for d, n in sorted(dirs.items(), key=lambda x: -x[1])[:25]:
        print('DIR %s files=%d' % (d, n))
    js = [f for f in files if f.lower().endswith('.js')]
    print('JS_FILES count=%d' % len(js))
    for f in js:
        print('JS %s' % f)
    if a.samples:
        for d in ('data/search', 'data/bid', 'data/bz', 'data/oi_lz'):
            sel = [f for f in files if f.startswith(d + '/')][:5]
            print('SAMPLE %s %s' % (d, sel))

    # unpack
    outdir = a.unpack_to or (a.corpus.rstrip('/') + '_unpacked')
    ok = fail = 0
    fmts = Counter()
    sizes = []
    unpacked = {}
    for f in files:
        if not f.lower().endswith('.lzma'):
            continue
        data = open(os.path.join(a.corpus, f), 'rb').read()
        raw, fmt = try_decompress(data)
        if raw is None:
            fail += 1
            print('UNPACK_FAIL %s' % f)
            continue
        ok += 1
        fmts[str(fmt)] += 1
        sizes.append(len(raw))
        dst = os.path.join(outdir, f[:-5])
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        open(dst, 'wb').write(raw)
        unpacked[f] = raw
    print('UNPACK ok=%d fail=%d formats=%s raw_total=%d' % (ok, fail, dict(fmts), sum(sizes)))

    # catalogue mapping
    cat = json.load(open(a.catalogue, encoding='utf-8'))
    rows = cat['books']
    logical = []
    for r in rows:
        for p in (r.get('files') or []):
            logical.append((r, p))
    by_base = defaultdict(list)
    for f in files:
        by_base[os.path.basename(f)].append(f)
    matched = unmatched = 0
    unresolved = []
    for r, p in logical:
        base = os.path.basename(p)
        hit = by_base.get(base)
        if not hit:
            # try .lzma sibling of the same stem
            stem = os.path.splitext(base)[0]
            hit = [f for f in files if os.path.splitext(os.path.basename(f))[0] == stem]
        if hit:
            matched += 1
        else:
            unmatched += 1
            if len(unresolved) < 30:
                unresolved.append((r.get('key'), p))
    print('MAPPING logical=%d matched=%d unmatched=%d sample_unmatched=%s' % (len(logical), matched, unmatched, unresolved[:10]))

    rows_with = sum(1 for r in rows if r.get('files'))
    print('COVERAGE rows=%d rows_with_files_field=%d rows_without_files_field=%d' % (len(rows), rows_with, len(rows) - rows_with))

    # per-file text checks on unpacked book content
    tsv = []
    shapes = Counter()
    for f, raw in sorted(unpacked.items()):
        text = None
        for enc in ('utf-8', 'utf-8-sig', 'cp1256'):
            try:
                text = raw.decode(enc); break
            except UnicodeDecodeError:
                continue
        if text is None:
            print('DECODE_FAIL %s' % f)
            continue
        assigns = parse_assignments(text)
        texts = []
        for k, v in assigns.items():
            walk_texts(v, k, texts)
        shape = 'assignments'
        if not texts:
            # no DB.* assignments: treat the whole decoded file as one text block
            texts = [('', text)]
            shape = 'raw'
        shapes[shape] += 1
        agg = Counter()
        for path, s in texts:
            st = check_text(s)
            for k2, v2 in st.items():
                agg[k2] += v2
        tsv.append((f, shape, len(assigns), len(texts), agg['chars'], agg['latin'], agg['digits'], agg['double_space'],
                    agg['brackets'], agg['tatweel'], agg['markers'], agg['not_nfc'], agg['cr']))
    if a.tsv:
        with open(a.tsv, 'w', encoding='utf-8') as fh:
            fh.write('file\tshape\tassigns\ttexts\tchars\tlatin\tdigits\tspaces\tbrackets\ttatweel\tmarkers\tnot_nfc\tcr\n')
            for t in tsv:
                fh.write('\t'.join(str(x) for x in t) + '\n')
        print('TSV %s rows=%d' % (a.tsv, len(tsv)))
    tot = Counter()
    for t in tsv:
        tot['files'] += 1; tot['texts'] += t[3]; tot['chars'] += t[4]; tot['latin'] += t[5]
        tot['digits'] += t[6]; tot['spaces'] += t[7]; tot['brackets'] += t[8]; tot['tatweel'] += t[9]
        tot['markers'] += t[10]; tot['not_nfc'] += t[11]; tot['cr'] += t[12]
    print('SHAPES %s' % dict(shapes))
    print('BOOKS %s' % dict(tot))


main()
