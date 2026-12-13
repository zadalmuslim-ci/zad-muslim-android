#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يصنّف العناوين اللي مالها أثر في المصدر — كل صنف برقمه، مفيش صنف مسكوت عنه.

بعد ما الأثر اتولّد (exact + builder-clean) فضل جزء مالوش صف. السكربت ده بياخد كل قسم من دول
ويحدد سببه، بالترتيب، وبيقيس البحث **جوه** المصدر (substring على بLOB مطبّع)، مش تطابق سطر كامل:

  marker  — العنوان لسه فيه علامة عنوان زايدة (#) بعد تنظيف الباني، والشكل من غير العلامة موجود.
  norm    — موجود في المصدر بعد تطبيع أوسع (مسافات + تطويل/تشكيل + ترقيم الأطراف).
  derived — العنوان مأخوذ من متن القسم نفسه (أثر تقسيم فقرة، مش عنوان مخترع).
  absent  — مش موجود في المصدر بأي صورة ⇒ **مرشّح عنوان مخترع**، بيتطبع بالأسماء.

الاستعمال: python3 tools/classify_untraced_titles.py --root . --src /tmp/sources
"""
import argparse
import glob
import json
import lzma
import os
import re
import sys

SRC_PAT = re.compile(r'\b\d{4}[A-Za-z][A-Za-z0-9]*(?:\.[A-Za-z0-9]+)+-ara\d(?:\.completed)?')
HEAD_LINE = re.compile(r'^#+\s*\|')
BUILDER_STRIP = re.compile(r'^#+\s*\|*\s*')
BUILDER_MARK = re.compile(r'^\s*(AUTO|EDITOR|CHECK)\s*[|\]:\-]?\s*')
LEAD_HASH = re.compile(r'^#+\s*')
TATWEEL = re.compile('[\u0640\u064b-\u0652\u0670\u06d6-\u06ed]')
PUNCT = re.compile(r'[^\w\u0621-\u064A\s]+')


def norm(s):
    s = TATWEEL.sub('', s or '')
    s = PUNCT.sub(' ', s)
    return re.sub(r'\s+', ' ', s).strip()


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


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--root', default='.')
    ap.add_argument('--src', default='/tmp/sources')
    ap.add_argument('--examples', type=int, default=6)
    a = ap.parse_args()
    root = a.root

    ids = source_ids(root)
    traced = {}
    for ln in open(os.path.join(root, 'tools/TITLES_PROVENANCE.tsv'), encoding='utf-8'):
        q = ln.rstrip('\n').split('\t')
        if len(q) >= 6:
            traced.setdefault(os.path.basename(q[0]), set()).add(int(q[1]))

    vols = [v for v in sorted(glob.glob(os.path.join(root, 'app/src/main/assets/vol/data/oi_lz/*.lzma')))
            if '_idx' not in os.path.basename(v)]
    cache = {'sid': None, 'blob': None}

    def blob(sid):
        if cache['sid'] == sid:
            return cache['blob']
        p = os.path.join(a.src, sid + '.txt')
        b = None
        if os.path.isfile(p):
            b = ' '.join(norm(ln) for ln in open(p, encoding='utf-8', errors='replace'))
        cache.update(sid=sid, blob=b)
        return b

    DUMP = open('/tmp/absent_titles.tsv', 'w', encoding='utf-8')
    counts = {'marker': 0, 'norm': 0, 'derived': 0, 'absent': 0, 'files_unmeasured': 0}
    absent_ex, norm_ex, marker_ex = [], [], []
    for v in vols:
        name = os.path.basename(v)
        if name not in traced:
            counts['files_unmeasured'] += 1
            continue
        key = re.sub(r'\d+$', '', name[:-5])
        sid = ids.get(key, '')
        if not sid:
            continue
        bl = blob(sid)
        raw = lzma.decompress(open(v, 'rb').read(), format=lzma.FORMAT_AUTO).decode('utf-8', 'replace')
        m = re.search(r'DB\.oi\["([^"]+)"\]=', raw)
        arr = json.loads(raw[m.end():].rstrip().rstrip(';'))
        have = traced[name]
        for i, it in enumerate(arr):
            if not isinstance(it, list) or len(it) < 2:
                continue
            t = (it[0] or '').strip()
            if not t or i in have:
                continue
            nt, nb = norm(t), norm(it[1] or '')
            if LEAD_HASH.match(t):
                stripped = norm(LEAD_HASH.sub('', t))
                if stripped and bl and stripped in bl:
                    counts['marker'] += 1
                    if len(marker_ex) < a.examples:
                        marker_ex.append('%s#%d «%s»' % (name, i, t[:34]))
                    continue
            if nt and bl and nt in bl:
                counts['norm'] += 1
                if len(norm_ex) < a.examples:
                    norm_ex.append('%s#%d «%s»' % (name, i, t[:34]))
                continue
            if nt and nb and (nb.startswith(nt) or nt in nb or nt[:max(8, len(nt) - 3)] in nb):
                counts['derived'] += 1
                continue
            counts['absent'] += 1
            DUMP.write('%s\t%d\t%s\n' % (name, i, t))
            if len(absent_ex) < a.examples:
                absent_ex.append('%s#%d «%s»' % (name, i, t[:44]))
    DUMP.close()
    print(json.dumps(counts, ensure_ascii=False))
    print('marker :', marker_ex)
    print('norm   :', norm_ex)
    print('absent :', absent_ex)
    return 0


if __name__ == '__main__':
    sys.exit(main())
