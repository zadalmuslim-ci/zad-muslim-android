import json, lzma, os, re
D='app/src/main/assets/vol/data/oi_lz'
OUT='/tmp/body_scan.tsv'
# 2026-12-21: العدّاد القديم كان بيعتبر الصف «فاضي» لو المتن فاضي، ومش بيبص على العنوان.
# فدواوين الشعر (البيت كله في العنوان) اتعدّت «٨٣٪ فاضي» وهي مليانة نص.
LINE_MARKERS=[re.compile(r'^_+$'),re.compile(r'^_+\s+\S{1,12}$'),re.compile(r'^PageV\d+P\d+$'),
              re.compile(r'^\(\d+\)\s*سورة'),re.compile(r'^\d+$'),re.compile(r'^={3,}$'),
              re.compile(r'^\*+$'),re.compile(r'^ms\d+$'),re.compile(r'^\$BIO_MAN\$')]
INLINE=re.compile(r'PageV\d+P\d+|ms\d{2,}|\$BIO_MAN\$')
def strip_para(s):
    s=(s or '').strip()
    while s.startswith('~~'): s=s[2:].lstrip()
    return s
def is_marker(s):
    s=strip_para(s)
    return (not s) or any(m.match(s) for m in LINE_MARKERS)
def clean(s):
    return re.sub(r'\s{2,}',' ',INLINE.sub(' ',strip_para(s))).strip()
done=set()
if os.path.exists(OUT):
    for l in open(OUT,encoding='utf-8'):
        if l.startswith('#'): continue
        done.add(l.split('\t')[0])
files=sorted(f for f in os.listdir(D) if f.endswith('.lzma') and not f.endswith('_idx.lzma'))
todo=[f for f in files if f not in done]
print('todo',len(todo),'done',len(done),flush=True)
n=0
new = not os.path.exists(OUT) or os.path.getsize(OUT)==0
with open(OUT,'a',encoding='utf-8') as w:
    if new:
        w.write('#file\ttotal\tempty_true\tcontent_in_title\tmarker_only\n')
    for f in todo:
        d=lzma.open(os.path.join(D,f)).read().decode('utf-8','replace')
        m=re.search(r'DB\.oi\["([^"]+)"\]\s*=',d)
        if not m: continue
        i=d.index('[',m.end()); j=d.rindex(']')
        rows=json.loads(d[i:j+1])
        tot=len(rows); empty=0; in_title=0; marker=0
        for r in rows:
            raw_t = r[0] if len(r)>0 else ''
            t=clean(raw_t)
            b=r[1] if len(r)>1 else ''
            if isinstance(b,list): b='\n'.join(b)
            b=clean(b or '')
            if t and not b: in_title+=1
            elif not t and not b:
                if is_marker(raw_t): marker+=1
                else: empty+=1
        w.write('%s\t%d\t%d\t%d\t%d\n'%(f,tot,empty,in_title,marker)); w.flush()
        n+=1
        if n%50==0: print('...',n,flush=True)
print('finished batch',n,flush=True)
