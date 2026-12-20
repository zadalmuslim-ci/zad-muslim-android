import json, os, sys
import os as _o
prov_path = sys.argv[1] if len(sys.argv)>1 else _o.environ.get('ZAD_TREE','/downloads/repo')+'/tools/TITLES_PROVENANCE.tsv'
prov={}
bad=0
with open(prov_path,encoding='utf-8') as fh:
    for no,ln in enumerate(fh,1):
        if ln.lstrip().startswith('#'): continue
        q=ln.rstrip('\n').split('\t')
        if len(q)<5: bad+=1; continue
        try: i=int(q[1])
        except ValueError: bad+=1; continue
        prov.setdefault(os.path.basename(q[0]),{})[i]=(q[4], int(q[2]), int(q[5]) if len(q)>5 else 0)
total=titled=0
missing=mismatch=0; extra=0
noprov_files=[]; noprov_secs=0
seen=set(); mis_ex=[]; miss_ex=[]
for ln in open(_o.environ.get('ZAD_WORK','/downloads/work')+'/sections.jsonl',encoding='utf-8'):
    r=json.loads(ln); f=r['file']; seen.add(f)
    rows=prov.get(f,{})
    if not rows: noprov_files.append(f)
    for i,t in enumerate(r['titles']):
        total+=1
        ts=t.strip()
        if not ts: continue
        titled+=1
        if i not in rows:
            if not rows: noprov_secs+=1
            else:
                missing+=1
                if len(miss_ex)<5: miss_ex.append('%s#%d «%s»'%(f,i,ts[:26]))
        elif rows[i][0]!=ts:
            mismatch+=1
            if len(mis_ex)<5: mis_ex.append('%s#%d «%s»≠«%s»'%(f,i,ts[:26],rows[i][0][:26]))
extra_files=[k for k in prov if k not in seen]
extra=sum(len(prov[k]) for k in extra_files)
print('prov rows',sum(len(v) for v in prov.values()),'bad',bad)
print('sections',total,'titled',titled)
print('missing (file HAS prov rows, section lacks row):',missing)
print('sections in files with NO prov rows:',noprov_secs,'in',len(noprov_files),'files')
print('mismatch',mismatch)
print('extra rows',extra,'in',len(extra_files),'files')
print('miss_ex',miss_ex); print('mis_ex',mis_ex)
