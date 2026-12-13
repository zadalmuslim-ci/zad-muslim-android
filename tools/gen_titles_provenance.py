#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يكتب `tools/TITLES_PROVENANCE.tsv` — أثر كل عنوان قسم إلى سطر عنوانه في المصدر.

ليه: G107 بترفض أي قسم عنوانه مش موثّق بسطر في المصدر (عنوان مخترع). الأثر القديم كان بايت:
٧٧ من ١١٥ صف كانوا بيشاوروا على ملفات مش في الشجرة.

القاعدة:
  * المصدر = ملف OpenITI الخام اللي معرّفه في `oi_books.json` حقل `lic`.
  * العنوان لازم يطابق حرفيًا بعد strip، وبيتدوّر بالترتيب (مؤشر متقدّم) لأن العناوين
    ممكن تتكرر في الكتاب.
  * رقم السطر ١-based، وبصمة السطر = sha1 لنص السطر كما هو في المصدر.
  * العمود ٦ = ١ لو العنوان بلا متن في المصدر (السطر اللي بعده عنوان تاني) — ده اللي
    G107 بيقراه للأقسام اللي متنها فاضي.
  * مفيش مصدر ⇒ مفيش صف. السبب بيتكتب في `tools/TITLES_NO_SOURCE.tsv`، والبوابة بتعلن
    الملف «غير مقيس» بالاسم — مش صف مخترع ومش سكوت.

الاستعمال: python3 tools/gen_titles_provenance.py --root . --src /tmp/sources
"""
import argparse
import glob
import hashlib
import json
import lzma
import os
import re
import sys

SRC_PAT = re.compile(r'\b\d{4}[A-Za-z][A-Za-z0-9]*(?:\.[A-Za-z0-9]+)+-ara\d(?:\.completed)?')
TITLE_MARK = re.compile(r'^\s*#+\s*')


def source_ids(root):
    path = os.path.join(root, 'app/src/main/assets/oi_books.json')
    books = json.load(open(path, encoding='utf-8')).get('books') or []
    out = {}
    for b in books:
        lic = b.get('lic') or ''
        sid = ''
        for marker in ('الملف:', 'معرّف OpenITI:'):
            i = lic.find(marker)
            if i >= 0:
                m = SRC_PAT.search(lic, i)
                if m:
                    sid = m.group(0)
                    break
        if not sid:
            m = SRC_PAT.search(lic)
            sid = m.group(0) if m else ''
        out[b['key']] = sid
    return out


def load_volume(path):
    raw = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_AUTO).decode('utf-8', 'replace')
    m = re.search(r'DB\.oi\["([^"]+)"\]=', raw)
    if not m:
        return None
    return json.loads(raw[m.end():].rstrip().rstrip(';'))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--root', default='.')
    ap.add_argument('--src', default='/tmp/sources')
    ap.add_argument('--out', default=None)
    a = ap.parse_args()
    root, srcdir = a.root, a.src
    out_path = a.out or os.path.join(root, 'tools/TITLES_PROVENANCE.tsv')
    nosrc_path = os.path.join(root, 'tools/TITLES_NO_SOURCE.tsv')

    ids = source_ids(root)
    vols = [v for v in sorted(glob.glob(os.path.join(root, 'app/src/main/assets/vol/data/oi_lz/*.lzma')))
            if '_idx' not in os.path.basename(v)]

    cache = {}
    idx_cache = {}
    import bisect

    def index_for(sid, lines):
        if sid not in idx_cache:
            d = {}
            for n, ln in enumerate(lines):
                for k in (ln.strip(), TITLE_MARK.sub('', ln).strip()):
                    if k:
                        d.setdefault(k, []).append(n)
            idx_cache[sid] = d
        return idx_cache[sid]

    def lines_for(sid):
        if sid not in cache:
            p = os.path.join(srcdir, sid + '.txt')
            cache[sid] = open(p, encoding='utf-8', errors='replace').read().split('\n') if os.path.isfile(p) else None
        return cache[sid]

    rows, nosrc = [], []
    files_done = files_nosrc = sections = traced = 0
    for v in vols:
        name = os.path.basename(v)
        key = re.sub(r'\d+$', '', name[:-5])
        sid = ids.get(key, '')
        if not sid:
            nosrc.append((name, 'لا معرّف مصدر في oi_books.json (lic)'))
            files_nosrc += 1
            continue
        src = lines_for(sid)
        if src is None:
            nosrc.append((name, 'المصدر %s مش منزَّل في %s' % (sid, srcdir)))
            files_nosrc += 1
            continue
        arr = load_volume(v)
        if arr is None:
            nosrc.append((name, 'الفوليوم مش مقروء'))
            files_nosrc += 1
            continue
        titles = set((x[0] or '').strip() for x in arr if isinstance(x, list) and x)
        files_done += 1
        cur = 0
        for i, it in enumerate(arr):
            if not isinstance(it, list) or len(it) < 2:
                continue
            t = (it[0] or '').strip()
            if not t:
                continue
            sections += 1
            idx = index_for(sid, src)
            cand = idx.get(t) or []
            hit = -1
            if cand:
                j = bisect.bisect_left(cand, cur)
                hit = cand[j] if j < len(cand) else cand[0]
            if hit < 0:
                continue
            cur = hit
            nxt = hit + 1
            while nxt < len(src) and not src[nxt].strip():
                nxt += 1
            esrc = 1 if nxt < len(src) and src[nxt].strip() in titles else 0
            rows.append((name, i, hit + 1, hashlib.sha1(src[hit].encode('utf-8')).hexdigest(), t, esrc))
            traced += 1

    rows.sort(key=lambda r: (r[0], r[1]))
    with open(out_path, 'w', encoding='utf-8') as f:
        for r in rows:
            f.write('\t'.join(str(x) for x in r) + '\n')
    with open(nosrc_path, 'w', encoding='utf-8') as f:
        f.write('# file\treason\n')
        for n, why in sorted(nosrc):
            f.write('%s\t%s\n' % (n, why))
    print('files traced=%d files no-source=%d sections=%d traced=%d' % (files_done, files_nosrc, sections, traced))
    if traced == 0:
        print('MISSING — no section traced; that is not a pass')
        return 2
    return 0


if __name__ == '__main__':
    sys.exit(main())
