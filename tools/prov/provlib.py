# -*- coding: utf-8 -*-
import json, lzma, re, hashlib, collections

META_END = '#META#Header#End#'
HEAD = re.compile(r'^#+\s*\|')
ALT  = re.compile(r'^#+\s+\S')
PAGE = re.compile(r'^#+\s*\$\s*[\d\s\-–—]*')
PAGE_NUM = re.compile(r'^#+\s*\$+\s*[\d\s\-–—]*(?:ms\d+)?\s*')
TITLE_MARK_ANY = re.compile(r'\s*[|·:#\-]*\s*\b(?:CHECK|EDITOR|AUTO)\b\s*[|·:\-]*\s*')
TITLE_HASH = re.compile(r'^#+\s*')
HAR = re.compile('[\u064B-\u0652\u0670\u0653-\u0655\u06D6-\u06ED]')
MARK = re.compile(r'\bms\d+\b|\s?PageV\d+P\d+')

def strip_markup(s):
    s = re.sub(r'\s?PageV\d+P\d+', '', s)
    s = re.sub(r'</?div[^>]*>', ' ', s)
    s = re.sub(r'</?span[^>]*>', ' ', s)
    s = re.sub(r'\{\{|\}\}', ' ', s)
    return s

def clean_title(s):
    t = strip_markup(s or '')
    t = TITLE_MARK_ANY.sub(' ', t)
    t = TITLE_HASH.sub('', t).strip()
    t = re.sub(r'\s{2,}', ' ', t).strip()
    return t

_PUNCT = re.compile(r'[\[\]\(\)\{\}<>«»"\'\.,:;!?،؛…·\-–—|#~*]')
def norm(s):
    s = strip_markup(s or '')
    s = MARK.sub(' ', s)
    s = HAR.sub('', s)
    s = re.sub(r'[أإآٱ]', 'ا', s)
    s = s.replace('ى', 'ي').replace('ة', 'ه').replace('ؤ', 'و').replace('ئ', 'ي')
    s = _PUNCT.sub(' ', s)
    s = re.sub(r'\s+', ' ', s).strip()
    return s

def source_lines(text):
    lines = text.split('\n')
    start = 0
    for i, l in enumerate(lines):
        if l.startswith(META_END):
            start = i + 1
            break
    return lines, start

def origins(text, mode='head'):
    lines, start = source_lines(text)
    out = []
    if mode == 'head':
        for i in range(start, len(lines)):
            l = lines[i]
            if not l.strip():
                continue
            if PAGE.match(l):
                m = PAGE_NUM.match(l)
                rest = l[m.end():].strip() if m else ''
                if rest:
                    out.append((i + 1, l, clean_title(rest)))
                continue
            if HEAD.match(l):
                htext = re.sub(r'^#+\s*\|*\s*', '', l).strip()
                if htext:
                    out.append((i + 1, l, clean_title(htext)))
    else:
        for i in range(start, len(lines)):
            l = lines[i]
            if not l.strip():
                continue
            if ALT.match(l):
                out.append((i + 1, l, clean_title(re.sub(r'^#+\s*', '', l))))
    return out, lines

def shipped(path):
    raw = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_AUTO).decode('utf-8', 'replace')
    m = re.search(r'DB\.oi\["([^"]+)"\]=', raw)
    if not m:
        return None
    arr = json.loads(raw[m.end():].rstrip().rstrip(';'))
    return [[(it[0] or ''), (it[1] if len(it) > 1 else '')] for it in arr]

def align(titles, origs, start=0):
    bynorm = collections.defaultdict(list)
    for j, (_ln, _raw, t) in enumerate(origs):
        k = norm(t)
        if k:
            bynorm[k].append(j)
    ptr = start
    res = []
    for t in titles:
        nt = norm(t)
        hit = None; cls = None
        if nt:
            lst = bynorm.get(nt)
            if lst:
                k = 0
                while k < len(lst) and lst[k] < ptr:
                    k += 1
                if k < len(lst):
                    hit = lst[k]; cls = 'exact' if origs[hit][2] == t else 'norm'
        if hit is None and nt and ptr + 1 < len(origs):
            a, b = norm(origs[ptr][2]), norm(origs[ptr + 1][2])
            if a and b and (a + ' ' + b) == nt:
                hit = ptr; cls = 'merged'
        if hit is not None:
            res.append((hit, cls)); ptr = hit + 1
        else:
            res.append((None, None))
    return res, ptr

def esrc(origs, lines, j):
    if j + 1 >= len(origs):
        return 0
    k = origs[j][0]
    while k < len(lines) and not lines[k].strip():
        k += 1
    return 1 if k + 1 == origs[j + 1][0] else 0

def sha1(s):
    return hashlib.sha1(s.encode('utf-8')).hexdigest()
