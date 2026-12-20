import sys,os,json
sys.path.insert(0,'/downloads/work'); import provlib as P
import os as _o
WORK=_o.environ.get('ZAD_WORK','/downloads/work')
cand=json.load(open(WORK+'/cand2.json')); secs={}
for ln in open(WORK+'/sections.jsonl',encoding='utf-8'):
    r=json.loads(ln); secs[r['file']]=r['titles']
keys=['bk110','ibnhs','jarh','miraat','okd','oumd','tm140','tqrb','umdat','ojg']
SRC=WORK+'/src'
o=open(WORK+'/parts2_10keys.jsonl','w',encoding='utf-8')
for k in keys:
    v=cand[k]
    srcs=[f for f in sorted(os.listdir(SRC)) if f.startswith(v['ids'][0].split('.')[0]+'.'+v['ids'][0].split('.')[1]) and f.endswith('.txt')]
    best=None
    for fn in srcs:
        text=open(os.path.join(SRC,fn),encoding='utf-8',errors='replace').read()
        for mode in ('head','para'):
            origs,lines=P.origins(text,mode)
            if not origs: continue
            ptr=0;matched=0;tot=0;rows=[]
            for f in v['files']:
                al,ptr=P.align(secs[f],origs,ptr)
                for idx,(j,cl) in enumerate(al):
                    tot+=1
                    if j is not None: matched+=1; rows.append([f,idx,j,cl])
            sc=matched/float(tot) if tot else 0
            if best is None or sc>best[0]: best=[sc,fn,mode,matched,tot,rows]
        del text
    if not best: print(k,'no src'); continue
    sc,fn,mode,matched,tot,rows=best
    text=open(os.path.join(SRC,fn),encoding='utf-8',errors='replace').read()
    origs,lines=P.origins(text,mode); prov=[]
    for f,idx,j,cl in rows:
        ln,raw,ct=origs[j]; prov.append([f,idx,ln,P.sha1(raw),ct,P.esrc(origs,lines,j),cl])
    o.write(json.dumps({'key':k,'status':'OK','src':fn,'mode':mode,'score':round(sc,4),'matched':matched,'total':tot,'prov':prov},ensure_ascii=False)+'\n'); o.flush()
    print('%-8s %-40s %-4s %6d/%-6d %.3f'%(k,fn[:40],mode,matched,tot,sc),flush=True)
o.close()
