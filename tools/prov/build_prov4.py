import sys, os, json, pickle
sys.path.insert(0,'/downloads/work')
import provlib as P
LO=int(sys.argv[1]); HI=int(sys.argv[2])
import os as _o
WORK=_o.environ.get('ZAD_WORK','/downloads/work')
cand=json.load(open(WORK+'/cand2.json'))
fetch=json.load(open(WORK+'/fetch_log.json'))
secs={}
for ln in open(WORK+'/sections.jsonl',encoding='utf-8'):
    r=json.loads(ln); secs[r['file']]=r['titles']
avail={}
for k,i,u,s,n,st in fetch:
    if s==200 and n>1000:
        fn=os.path.join(WORK+'/src',u.split('/')[-1]+'.txt')
        if os.path.exists(fn): avail.setdefault(k,[]).append((i,fn))
keys=sorted(k for k in cand if cand[k]['ids'])
keys=keys[LO:HI]
o=open(WORK+'/parts2_%d_%d.jsonl'%(LO,HI),'w',encoding='utf-8')
for k in keys:
    v=cand[k]
    srcs=avail.get(k,[])
    if not srcs:
        o.write(json.dumps({'key':k,'status':'NOSRC','sections':v['sections'],'files':v['files']},ensure_ascii=False)+'\n'); continue
    best=None
    for i,fn in srcs:
        text=open(fn,encoding='utf-8',errors='replace').read()
        for mode in ('head','para'):
            origs,lines=P.origins(text,mode)
            if not origs: continue
            ptr=0; matched=0; tot=0; rows=[]
            for f in v['files']:
                titles=secs[f]
                al,ptr=P.align(titles,origs,ptr)
                for idx,(j,cl) in enumerate(al):
                    tot+=1
                    if j is not None:
                        matched+=1; rows.append([f,idx,j,cl])
            sc=matched/float(tot) if tot else 0
            if best is None or sc>best[0]:
                best=[sc,i,mode,matched,tot,rows]
        del text
    if best is None:
        o.write(json.dumps({'key':k,'status':'NOORIG','sections':v['sections'],'files':v['files']},ensure_ascii=False)+'\n'); continue
    sc,i,mode,matched,tot,rows=best
    prov=[]
    fn=dict((a,b) for a,b in srcs)[i]
    text=open(fn,encoding='utf-8',errors='replace').read()
    origs,lines=P.origins(text,mode)
    for f,idx,j,cl in rows:
        ln,raw,ct=origs[j]
        prov.append([f,idx,ln,P.sha1(raw),ct,P.esrc(origs,lines,j),cl])
    o.write(json.dumps({'key':k,'status':'OK','src':i,'mode':mode,'score':round(sc,4),'matched':matched,'total':tot,'prov':prov},ensure_ascii=False)+'\n')
    o.flush()
    print('%-10s %-4s %6d/%-6d %.3f'%(k,mode,matched,tot,sc),flush=True)
o.close()
print('done',LO,HI,len(keys))
