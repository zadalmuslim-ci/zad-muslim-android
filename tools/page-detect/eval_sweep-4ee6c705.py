import sys, json
sys.path.insert(0,'/downloads/ocrfix')
from harness import *
idx=QuranIndex()
out=[]
print('FULL-PAGE SWEEP')
print('page level    rank  contain1 contain2 ratio  grams  decision')
for p in [3,50,100,200,300,400,500,600]:
    txt=page_text(idx,p); img,_=render(txt)
    for lvl in ('medium','heavy','extreme'):
        ocr=ocr_text(degrade(img,lvl))
        r=identify(ocr,idx)
        rank=next((i+1 for i,c in enumerate(r['candidates']) if c['page']==p),'>5')
        print(f"{p:>4} {lvl:<8} {str(rank):>5}  {r['top1']['contain']:.3f}    {r['top2']['contain']:.3f}    {(r['ratio'] or 99):>5}  {r['ocr_grams']:>5}  {r['decision']}  top1={r['top1']['page']}")
        out.append(dict(test='full',page=p,level=lvl,rank=rank,c1=r['top1']['contain'],c2=r['top2']['contain'],ratio=r['ratio'],grams=r['ocr_grams'],decision=r['decision'],top1=r['top1']['page']))
print()
print('LINE-COUNT ABLATION (page 100, medium degradation, top N of 14 lines)')
txt=page_text(idx,100); img,lines=render(txt)
dimg=degrade(img,'medium')
for n in (1,2,3,5,8,12):
    crop=dimg.crop((0,0,dimg.size[0], int(dimg.size[1]*n/14)))
    ocr=ocr_text(crop)
    r=identify(ocr,idx)
    rank=next((i+1 for i,c in enumerate(r['candidates']) if c['page']==100),'>5')
    print(f"lines {n:>2}  rank {str(rank):>4}  contain1 {r['top1']['contain']:.3f}  contain2 {r['top2']['contain']:.3f}  ratio {(r['ratio'] or 99):>5}  grams {r['ocr_grams']:>4}  {r['decision']}  top1={r['top1']['page']}")
    out.append(dict(test=f'lines{n}',page=100,level='medium',rank=rank,c1=r['top1']['contain'],c2=r['top2']['contain'],ratio=r['ratio'],grams=r['ocr_grams'],decision=r['decision'],top1=r['top1']['page']))
json.dump(out,open('/tmp/sweep.json','w'),ensure_ascii=False,indent=1)
