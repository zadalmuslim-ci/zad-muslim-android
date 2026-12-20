import json,glob,os
import os as _o
R=_o.environ.get('ZAD_TREE','/downloads/repo'); WORK=_o.environ.get('ZAD_WORK','/downloads/work'); MIN=0.30
secs={}
for ln in open(WORK+'/sections.jsonl',encoding='utf-8'):
    r=json.loads(ln); secs[r['file']]=r['titles']
recs=[]
for f in sorted(glob.glob(WORK+'/parts2_*.jsonl')):
    for l in open(f,encoding='utf-8'): recs.append(json.loads(l))
newrows={}; skipped=[]
for r in recs:
    if r['status']!='OK' or r['score']<MIN:
        skipped.append({'key':r['key'],'status':r['status'],'score':r.get('score'),'sections':r.get('sections')}); continue
    for f,idx,ln,sh,ct,es,cl in r['prov']:
        t=secs[f][idx]
        if not t.strip(): continue
        newrows.setdefault(f,{})[idx]=(ln,sh,t,es)
old={}; stale=0
import sys
for ln in open(R+'/tools/TITLES_PROVENANCE.tsv',encoding='utf-8'):
    q=ln.rstrip('\n').split('\t'); b=os.path.basename(q[0])
    if b not in secs or b in newrows: continue
    i=int(q[1]); t=secs[b][i]
    if q[4]!=t: stale+=1; continue          # صف قديم مايطابقش المشحون ⇒ يتشال (أثر بايت)
    old.setdefault(b,{})[i]=(int(q[2]),q[3],q[4],int(q[5]) if len(q)>5 else 0)
print('new files',len(newrows),'rows',sum(len(v) for v in newrows.values()))
print('old files kept',len(old),'rows',sum(len(v) for v in old.values()),'stale dropped',stale)
out=open(WORK+'/TITLES_PROVENANCE.tsv','w',encoding='utf-8',newline=''); n=0
for b in sorted(set(list(newrows)+list(old))):
    rows=newrows.get(b) or old.get(b)
    for idx in sorted(rows):
        ln,sh,t,es=rows[idx]
        out.write('vol/data/oi_lz/%s\t%d\t%d\t%s\t%s\t%d\n'%(b,idx,ln,sh,t,es)); n+=1
out.close(); print('WROTE',n)
json.dump(skipped,open(WORK+'/skipped_keys.json','w'),ensure_ascii=False,indent=0)
