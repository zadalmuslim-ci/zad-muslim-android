import lzma,json,sys
FILTERS=[{'id':lzma.FILTER_LZMA1,'preset':6,'dict_size':1<<23}]
def read_part(p):
    raw=lzma.decompress(open(p,'rb').read(),format=lzma.FORMAT_ALONE).decode('utf-8')
    return json.loads(raw[raw.index('=[')+1:raw.rindex(']')+1])
def build(key,parts):
    vols=[]
    for n,p in enumerate(parts,1):
        arr=read_part(p)
        if not arr: raise SystemExit('FAIL: empty part '+p)
        vols.append({'id':n,'secs':[x[0] for x in arr]})
    head='window.DB=window.DB||{};DB.oiIdx=DB.oiIdx||{};DB.oiIdx["%s"]='%key
    return lzma.compress((head+json.dumps(vols,ensure_ascii=False)+';').encode('utf-8'),format=lzma.FORMAT_ALONE,filters=FILTERS)

def selftest():
    import os,tempfile
    ok=True; d=tempfile.mkdtemp()
    arr=[['','بسم الله'],['باب الطهارة','نص'],['باب الصلاة','نص']]
    p1=os.path.join(d,'t01.lzma')
    open(p1,'wb').write(lzma.compress(('DB.oi=window.DB.oi||{};DB.oi["t1"]='+json.dumps(arr,ensure_ascii=False)+';').encode('utf-8'),format=lzma.FORMAT_ALONE,filters=FILTERS))
    out=build('t',[p1]); raw=lzma.decompress(out,format=lzma.FORMAT_ALONE).decode()
    i=raw.rindex('=');secs=json.loads(raw[i+1:raw.rindex(';')])[0]['secs']
    if secs!=['','باب الطهارة','باب الصلاة']: print('CANARY-1 FAIL',secs); ok=False
    else: print('CANARY-1 PASS secs=%d'%len(secs))
    p2=os.path.join(d,'e01.lzma')
    open(p2,'wb').write(lzma.compress(('DB.oi=window.DB.oi||{};DB.oi["e1"]=[];').encode('utf-8'),format=lzma.FORMAT_ALONE,filters=FILTERS))
    try:
        build('e',[p2]); print('CANARY-2 FAIL: الفاضي عدّى'); ok=False
    except SystemExit as ex: print('CANARY-2 PASS',ex)
    return 0 if ok else 1

def main():
    import argparse,hashlib
    ap=argparse.ArgumentParser()
    ap.add_argument('--key'); ap.add_argument('--parts',nargs='+'); ap.add_argument('--out')
    ap.add_argument('--selftest',action='store_true')
    a=ap.parse_args()
    if a.selftest: return selftest()
    if not (a.key and a.parts and a.out): ap.error('--key --parts --out required')
    data=build(a.key,a.parts); open(a.out,'wb').write(data)
    print('key=%s · أجزاء=%d · lzma=%d · sha256=%s'%(a.key,len(a.parts),len(data),hashlib.sha256(data).hexdigest()))
    return 0

if __name__=='__main__':
    import sys; sys.exit(main())
