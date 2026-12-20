import json,os,urllib.request,urllib.error,concurrent.futures as cf
BASE='https://raw.githubusercontent.com/OpenITI/RELEASE/master/data/'
import os as _o
WORK=_o.environ.get('ZAD_WORK','/downloads/work')
cand=json.load(open(WORK+'/cand2.json'))
need=[k for k,v in cand.items() if v['ids']]
OS=WORK+'/src'
def urls(i):
    a=i.split('.')[0]; w='.'.join(i.split('.')[:2]); b=BASE+'%s/%s/%s'%(a,w,i)
    return [b,b+'.mARkdown']
jobs=[(k,i,u) for k in need for i in cand[k]['ids'] for u in urls(i)]
def get(job):
    k,i,u=job
    fn=os.path.join(OS,u.split('/')[-1]+'.txt')
    if os.path.exists(fn) and os.path.getsize(fn)>1000: return (k,i,u,200,os.path.getsize(fn),'cache')
    try:
        req=urllib.request.Request(u,headers={'User-Agent':'provenance-build'})
        with urllib.request.urlopen(req,timeout=100) as r: data=r.read()
        if len(data)<1000: return (k,i,u,r.status,len(data),'small')
        open(fn,'wb').write(data); return (k,i,u,r.status,len(data),'ok')
    except urllib.error.HTTPError as e: return (k,i,u,e.code,0,'http')
    except Exception as e: return (k,i,u,-1,0,str(e)[:50])
res=[]
with cf.ThreadPoolExecutor(max_workers=6) as ex:
    for r in ex.map(get,jobs): res.append(r)
import os.path as _p
old=json.load(open(WORK+'/fetch_log.json')) if _p.exists(WORK+'/fetch_log.json') else []
json.dump(old+res,open(WORK+'/fetch_log.json','w'),ensure_ascii=False)
ok=set(k for k,i,u,s,n,st in res if s==200)
print('jobs',len(res),'ok keys',len(ok),'of',len(need),'bytes',sum(r[4] for r in res if r[5] in ('ok','cache')))
print('missing keys',[k for k in need if k not in ok])
