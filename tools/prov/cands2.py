import json,os,re,csv
import os as _o
R=_o.environ.get('ZAD_TREE','/downloads/repo'); WORK=_o.environ.get('ZAD_WORK','/downloads/work')
books={b['key']:b for b in json.load(open(R+'/app/src/main/assets/oi_books.json'))['books']}
secs={}
for ln in open(WORK+'/sections.jsonl',encoding='utf-8'):
    r=json.loads(ln); secs[r['file']]=r
keys=set(books)
def rows(p):
    lines=[l for l in open(p,encoding='utf-8') if not l.startswith('#')]
    return list(csv.DictReader(lines,delimiter='\t'))
for p in ['/tools/content_pipeline/manifest.tsv','/tools/content_pipeline/manifest_extra.tsv']:
    for r in rows(R+p): keys.add(r.get('key'))
keys.discard(None)
files=sorted(f for f in os.listdir(R+'/app/src/main/assets/vol/data/oi_lz') if f.endswith('.lzma') and '_idx' not in f)
k2f={}
for f in files:
    c=[k for k in keys if f.startswith(k) and re.match(r'^\d{2}\.lzma$',f[len(k):])]
    k2f.setdefault(max(c,key=len),[]).append(f)
ID=re.compile(r'([0-9]{4}[A-Za-z][^\s؛;،()]*?-ara[12](?:\.completed)?)')
cand={}
def add(k,i):
    if not k or not i: return
    cand.setdefault(k,[])
    if i not in cand[k]: cand[k].append(i)
for k,b in books.items():
    m=ID.search(b.get('lic') or '')
    if m: add(k,m.group(1))
for r in rows(R+'/tools/SOURCE_MAP.tsv'): add(r.get('book'),r.get('معرّف المصدر المعتمد — أولوية على lic'))
for r in rows(R+'/tools/SOURCE_RATIOS.tsv'): add(r.get('book'),r.get('source'))
for r in rows(R+'/tools/SOURCE_404.tsv'): add(r.get('book'),r.get('source_id'))
for r in rows(R+'/tools/content_pipeline/manifest.tsv')+rows(R+'/tools/content_pipeline/manifest_extra.tsv'): add(r.get('key'),r.get('oid'))
for i,ln in enumerate(open(R+'/tools/REBUILD_MANIFEST.tsv',encoding='utf-8')):
    q=ln.rstrip('\n').split('\t')
    if i==0: continue
    f=os.path.basename(q[0])
    c=[k for k in keys if f.startswith(k) and re.match(r'^\d{2}\.lzma$',f[len(k):])]
    if c:
        m=re.search(r'/data/[^/]+/[^/]+/(.+)$',q[1])
        if m: add(max(c,key=len),m.group(1))
out={}
for k,fl in k2f.items():
    out[k]={'files':sorted(fl),'sections':sum(secs[f]['n'] for f in fl),'ids':cand.get(k,[])}
json.dump(out,open(WORK+'/cand2.json','w'),ensure_ascii=False,indent=0)
print('keys',len(out),'with ids',sum(1 for v in out.values() if v['ids']),
      'sections',sum(v['sections'] for v in out.values()),
      'sections w/ids',sum(v['sections'] for v in out.values() if v['ids']))
