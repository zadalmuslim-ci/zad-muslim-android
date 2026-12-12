import json, re, os, sys

d = json.load(open('app/src/main/assets/oi_books.json'))
books = d['books']


def ishid(b):
    return b.get('hidden') is True or str(b.get('hidden')) == 'true'


def norm(s):
    s = str(s or '')
    s = re.sub('[\u064B-\u0652\u0670\u0640]', '', s)
    s = re.sub('[أإآ]', 'ا', s)
    s = s.replace('ى', 'ي').replace('ة', 'ه')
    s = re.sub('[^\\w\\u0600-\\u06FF ]', ' ', s)
    s = re.sub('\\s+', ' ', s).strip()
    return s


hid = [b for b in books if ishid(b)]
vis = [b for b in books if not ishid(b)]

rows = json.load(open('/tmp/hidrows.json'))
bymap = {r['key']: r for r in rows}

out = []
for b in hid:
    r = bymap[b['key']]
    names = [norm(b['name'])] + [norm(x) for x in (b.get('aka') or [])]
    cands = []
    for v in vis:
        vn = norm(v['name'])
        vaka = [norm(x) for x in (v.get('aka') or [])]
        hit = False
        for x in names:
            if not x:
                continue
            if x == vn or x in vaka:
                hit = True
            elif len(x) > 14 and (x in vn or vn in x):
                hit = True
            elif len(vn) > 14 and vn in x:
                hit = True
        if hit:
            cands.append(v['key'])
    out.append(dict(key=b['key'], name=b['name'], cat=b['cat'],
                    alias=b.get('alias'), second=r['second'],
                    files=r['files'], inassets=r['inassets'], inman=r['inman'],
                    inarch=r['inarch'], dup=cands))

json.dump(out, open('/tmp/hidclass.json', 'w'), ensure_ascii=False, indent=0)
for o in out:
    if o['inassets'] or (not o['inman'] and not o['inarch'] and not o['alias']):
        print(o['key'], '|', o['name'][:45], '| second=', o['second'], '| assets=', len(o['inassets']),
              '| pack=', len(o['inman']), '| arch=', o['inarch'], '| dup=', o['dup'])
