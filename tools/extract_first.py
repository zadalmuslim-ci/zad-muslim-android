import json, os, sys
sys.path.insert(0, '/tmp/kt/zad2/tools')
from zpk_index import Pack
PACKS=['/downloads/zadlib_apk_new.pack','/downloads/gap252_new.pack','/downloads/zadlib_vol2.pack','/downloads/oi_new6.pack']
IDX={}
for p in PACKS:
    if not os.path.exists(p): continue
    k=Pack(p)
    for e in k.entries: IDX.setdefault(e,k)
bk=json.load(open('/tmp/direct_books3.json'))
books=bk['books']+[dict(key='fat',name='fat',files=['data/fat_v01.js']),dict(key='data/riyad',name='riyad',files=['data/riyad.js'])]
os.makedirs('/tmp/probe',exist_ok=True)
man=[]
for b in books:
    f=b['files'][0]
    k=IDX.get(f)
    if k is None: print('MISSING',f); continue
    out='/tmp/probe/%s.js'%f.replace('/','__').replace(':','_')
    open(out,'wb').write(k.read(f))
    man.append(dict(key=b['key'],file=f,out=out,bytes=os.path.getsize(out),nfiles=len(b['files'])))
json.dump(man,open('/tmp/probe/manifest.json','w'),ensure_ascii=False,indent=0)
print('extracted',len(man))
