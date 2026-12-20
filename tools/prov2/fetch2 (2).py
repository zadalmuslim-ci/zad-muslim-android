# -*- coding: utf-8 -*-
"""تنزيل نصوص OpenITI المطلوبة فقط، من commit مثبّت، مع تسجيل sha256 لكل مصدر."""
import json, os, hashlib, urllib.request, urllib.error, concurrent.futures as cf

SHA  = os.environ.get('OPENITI_SHA', 'cfc4157a3cf2054c0888f133970a4eaa3e22e58c')
BASE = 'https://raw.githubusercontent.com/OpenITI/RELEASE/%s/data/' % SHA
WORK = os.environ.get('ZAD_WORK', '/downloads/work')
OS   = os.path.join(WORK, 'src')
os.makedirs(OS, exist_ok=True)

cand = json.load(open(os.path.join(WORK, 'cand2.json')))
need = [k for k, v in cand.items() if v['ids']]

def urls(i):
    a = i.split('.')[0]; w = '.'.join(i.split('.')[:2]); b = BASE + '%s/%s/%s' % (a, w, i)
    return [b, b + '.mARkdown']

jobs = [(k, i, u) for k in need for i in cand[k]['ids'] for u in urls(i)]

def get(job):
    k, i, u = job
    fn = os.path.join(OS, u.split('/')[-1] + '.txt')
    if os.path.exists(fn) and os.path.getsize(fn) > 1000:
        b = open(fn, 'rb').read()
        return [k, i, u, 200, len(b), 'cache', hashlib.sha256(b).hexdigest()]
    try:
        req = urllib.request.Request(u, headers={'User-Agent': 'zad-provenance'})
        with urllib.request.urlopen(req, timeout=120) as r:
            data = r.read()
        if len(data) < 1000:
            return [k, i, u, r.status, len(data), 'small', '']
        open(fn, 'wb').write(data)
        return [k, i, u, r.status, len(data), 'ok', hashlib.sha256(data).hexdigest()]
    except urllib.error.HTTPError as e:
        return [k, i, u, e.code, 0, 'http', '']
    except Exception as e:
        return [k, i, u, -1, 0, str(e)[:50], '']

res = []
with cf.ThreadPoolExecutor(max_workers=6) as ex:
    for r in ex.map(get, jobs):
        res.append(r)
logp = os.path.join(WORK, 'fetch_log.json')
old = json.load(open(logp)) if os.path.exists(logp) else []
json.dump(old + res, open(logp, 'w'), ensure_ascii=False)

tab = os.path.join(WORK, 'sources_sha256.tsv')
with open(tab, 'w', encoding='utf-8') as f:
    f.write('key\topeniti_id\tfile\tbytes\tsha256\tstatus\n')
    for k, i, u, s, n, st, h in sorted(res):
        if s == 200 and n > 1000:
            f.write('%s\t%s\t%s\t%d\t%s\t%s\n' % (k, i, u.split('/')[-1], n, h, st))
ok = set(k for k, i, u, s, n, st, h in res if s == 200)
print('openiti_sha=%s  jobs=%d  keys_with_source=%d/%d  bytes=%d  table=%s'
      % (SHA, len(res), len(ok), len(need), sum(r[4] for r in res if r[5] in ('ok', 'cache')), tab))
print('keys without source:', [k for k in need if k not in ok])
