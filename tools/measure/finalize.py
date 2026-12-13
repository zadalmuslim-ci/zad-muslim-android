import os,hashlib,collections
ROOT='/tmp/zad'; A=os.path.join(ROOT,'app/src/main/assets')
man={}
for ln in open(os.path.join(ROOT,'tools/corpus_pack.manifest'),encoding='utf-8'):
    ln=ln.strip()
    if not ln or ln.startswith('ZPKMANIFEST'): continue
    p=ln.split()
    if len(p)==2: man[p[1]]=p[0]
rows=[]
for path,h in sorted(man.items()):
    ap=os.path.join(A,path)
    if not os.path.isfile(ap): continue
    b=os.path.getsize(ap); hh=hashlib.sha256(open(ap,'rb').read()).hexdigest()
    rows.append(('2b-pack-duplicate' if hh==h else '2c-pack-drift',path,b))
with open('CLEANUP_INVENTORY.tsv','a',encoding='utf-8') as f:
    for cat,path,b in rows:
        note=('byte-identical to pack entry (fallback copy)' if cat=='2b-pack-duplicate'
              else 'same path in pack but different bytes (assets vs pack disagree)')
        f.write('\t'.join([cat,'content','app/src/main/assets/'+path,'0',os.path.basename(path),
                           '0','0','0',str(b),str(round(b/1048576,2)),note])+'\n')
same=[r for r in rows if r[0]=='2b-pack-duplicate']; diff=[r for r in rows if r[0]=='2c-pack-drift']
print('dup_identical=%d bytes=%d (%.2f MB) drift=%d bytes=%d (%.2f MB)'%(
    len(same),sum(r[2] for r in same),sum(r[2] for r in same)/1048576,
    len(diff),sum(r[2] for r in diff),sum(r[2] for r in diff)/1048576))
