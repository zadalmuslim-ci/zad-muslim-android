#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة الفهرس الموضوعي: كل قسم مُشار إليه لازم يكون **مقروء** — عنوانه في فهرس المكتبة
**ومتنه مشحون**. قسم بعنوان ومفيش متن = صف مرفوض، حتى لو العنوان مثالي.
التشغيل:  python3 tools/check_topics_index.py [--canary]
"""
import json, os, re, sys

ROOT = os.environ.get('ZAD_ROOT') or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TSV = os.path.join(ROOT, 'tools/topics_index.tsv')
IDX = os.path.join(ROOT, 'app/src/main/assets/oi_index.js')
ASSETS = os.path.join(ROOT, 'app/src/main/assets')
PACKDIR = os.path.join(ASSETS, 'vol/data/oi_lz')

_IDX = None


def index():
    global _IDX
    if _IDX is None:
        s = open(IDX, encoding='utf-8', errors='replace').read()
        _IDX = json.loads(re.search(r'DB\.oiIdx\s*=\s*(\{.*\})\s*;?\s*$', s, re.S).group(1))
    return _IDX


def bodies():
    """مفاتيح الكتب اللي متنها مشحون = اسم ملف المتن بدون امتداد (oja01 · qurt06 …)"""
    if not os.path.isdir(PACKDIR):
        return set()
    return {f[:-5] for f in os.listdir(PACKDIR) if f.endswith('.lzma') and '_idx' not in f}


def resolve(pref):
    """(أقسام الكتاب, اسم ملف المتن أو None) — اسم الملف = المجموعة + رقم الكتاب بصفرين"""
    d = index()
    for i in range(1, len(pref)):
        col, bid = pref[:i], pref[i:]
        if not bid.isdigit():
            continue
        for b in d.get(col, []):
            if b.get('id') == int(bid):
                bd = bodies()
                for c in ('%s%02d' % (col, int(bid)), '%s%d' % (col, int(bid)),
                          '%s%03d' % (col, int(bid))):
                    if c in bd:
                        return b.get('secs', []), c
                return b.get('secs', []), None
    return None, None


def rows():
    out = []
    with open(TSV, encoding='utf-8') as f:
        head = f.readline().rstrip('\n').split('\t')
        for line in f:
            if line.strip():
                out.append(dict(zip(head, line.rstrip('\n').split('\t'))))
    return out


def index_sha():
    import hashlib
    return hashlib.sha256(open(IDX, 'rb').read()).hexdigest()


def check(rs, say=print):
    bad = []
    bd = bodies()
    want = index_sha()
    stale = sorted({(r.get('index_sha') or '').strip() for r in rs} - {want})
    if stale:
        bad.append(('index-sha-changed', 'المفاتيح اتبنت على فهرس تاني', [x[:12] for x in stale], want[:12]))
    for r in rs:
        topic, status = r['topic'], r['status']
        key = (r.get('section_key') or '').strip()
        if status == 'found':
            if not key or '#' not in key:
                bad.append(('found-without-key', topic)); continue
            pref, sec = key.split('#')
            secs, bodyf = resolve(pref)
            if secs is None:
                bad.append(('key-not-in-index', topic, key)); continue
            if not (1 <= int(sec) <= len(secs)):
                bad.append(('section-out-of-range', topic, key, len(secs))); continue
            if bodyf is None:
                bad.append(('no-shipped-body', topic, key)); continue
            if not (secs[int(sec) - 1] or '').strip():
                bad.append(('empty-title', topic, key)); continue
        elif status == 'not_in_library':
            if key:
                bad.append(('not-in-library-but-has-key', topic, key))
        else:
            bad.append(('unknown-status', topic, status))
    say('rows=%d topics=%d failures=%d' % (len(rs), len({r['topic'] for r in rs}), len(bad)))
    for b in bad[:10]:
        say(' FAIL', b)
    return bad


def canary(rs, say=print):
    """٣ أعطال: قسم بلا متن · قسم مش في الفهرس · «مش في المكتبة» ومعه مفتاح"""
    import copy
    cases = []
    a = copy.deepcopy(rs)
    for r in a:
        if r['status'] == 'found':
            r['section_key'] = 'jarh1#26'          # عنوان ترجمة حقيقي، ومفيش متن مشحون
            break
    cases.append(('no-shipped-body', a))
    b = copy.deepcopy(rs)
    for r in b:
        if r['status'] == 'found':
            r['section_key'] = 'zzz9#1'
            break
    cases.append(('key-not-in-index', b))
    c = copy.deepcopy(rs)
    for r in c:
        if r['status'] == 'not_in_library':
            r['section_key'] = 'oja1#46'
            break
    cases.append(('not-in-library-but-has-key', c))
    e = copy.deepcopy(rs)
    e[0]['index_sha'] = '0' * 64
    cases.append(('index-sha-changed', e))
    ok = True
    for name, case in cases:
        f = check(case, say=lambda *a, **k: None)
        hit = any(name in x[0] for x in f)
        say(' canary %-26s => %s' % (name, 'RED (صحيح)' if hit else 'GREEN (عيب! البوابة ما مسكتش)'))
        ok = ok and hit
    return ok


def main():
    rs = rows()
    bad = check(rs)
    if '--canary' in sys.argv:
        ok = canary(rs)
        sys.exit(0 if (not bad and ok) else 1)
    sys.exit(0 if not bad else 1)


if __name__ == '__main__':
    main()
