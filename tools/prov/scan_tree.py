import json, lzma, os, re, sys
import os as _o
TREE=_o.environ.get('ZAD_TREE','/downloads/repo'); WORK=_o.environ.get('ZAD_WORK','/downloads/work')
OI=TREE+'/app/src/main/assets/vol/data/oi_lz'
out=open(WORK+'/sections.jsonl','w',encoding='utf-8')
tot=titled=empty=files=0
names=sorted(f for f in os.listdir(OI) if f.endswith('.lzma'))
for idx,f in enumerate(names):
    if '_idx' in f:
        continue
    raw=lzma.decompress(open(os.path.join(OI,f),'rb').read(),format=lzma.FORMAT_AUTO).decode('utf-8','replace')
    m=re.search(r'DB\.oi\["([^"]+)"\]=',raw)
    if not m:
        out.write(json.dumps({'file':f,'err':'nokey'},ensure_ascii=False)+'\n'); continue
    try:
        arr=json.loads(raw[m.end():].rstrip().rstrip(';'))
    except Exception as e:
        out.write(json.dumps({'file':f,'err':'json:'+str(e)[:80]},ensure_ascii=False)+'\n'); continue
    rows=[(it[0] or '', it[1] or '', bool(it[2]&1) if len(it)>2 else False) for it in arr if isinstance(it,list) and len(it)>=2]
    n=len(rows); t=sum(1 for a,b,_ in rows if a.strip()); e=sum(1 for a,b,_ in rows if not b.strip())
    tot+=n; titled+=t; empty+=e; files+=1
    out.write(json.dumps({'file':f,'n':n,'titled':t,'empty':e,'titles':[a for a,b,_ in rows]},ensure_ascii=False)+'\n')
    if idx%100==0: print(idx,f,n,flush=True)
out.close()
print('FILES',files,'SECTIONS',tot,'TITLED',titled,'EMPTYBODY',empty)
