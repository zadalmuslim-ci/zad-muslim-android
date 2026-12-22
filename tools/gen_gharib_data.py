"""gen_gharib_data.py — يبني `data/gharib6.js` و`data/gharib_excluded.tsv` من مصدر quranpedia `tafsir-book-2013`.

    python3 tools/gen_gharib_data.py --src tafsir-book-2013.json.gz --tree .

**صفر تعديل في النص:** كل مدخل = تقسيم سطر المصدر عند أول «:» بس، والتحقق `head+":"+body == السطر` بالبايت.
**الاستبعاد آلى:** أي مفتاح شكله بعد التطبيع = شكل كلمة قرآنية تانية بتتكرر ٥٠+ مرة، بيتشال من
مطابقة الكلمة الواحدة (`Gharib.meaning`) ويفضل في بحث المعجم (`Gharib.search`). الجدول بيتولّد،
مش بيتكتب بالإيد — فأي مفتاح جديد بيعدي على نفس الحساب تلقائيًا.
"""
import gzip,json,re,collections,sys
import argparse
_ap=argparse.ArgumentParser()
_ap.add_argument('--src',default='tafsir-book-2013.json.gz')
_ap.add_argument('--tree',default='.')
_a=_ap.parse_args()
SRC=_a.src
TREE=_a.tree
def sk(s,ta=True):
    out=[]
    for ch in s:
        x=ord(ch)
        if 0x064B<=x<=0x0652 or x in (0x0670,0x0640) or 0x06D6<=x<=0x06ED: continue
        if x in (0x0623,0x0625,0x0622,0x0671): out.append('ا')
        elif x==0x0649: out.append('ي')
        elif x==0x0624: out.append('و')
        elif x==0x0626: out.append('ي')
        elif x==0x0629 and ta: out.append('ه')
        else: out.append(ch)
    return ''.join(out).strip()
def skel(s): return sk(s,ta=False)
ADD=["ال","و","ب","ف","ك","ل","وال","بال"]
def sp(w):
    for p in ("وال","بال","كال","فال","لل","ال","و","ف","ب","ك","ل"):
        if w.startswith(p) and len(w)-len(p)>=2: return w[len(p):]
    return None
def keysFor(word):
    out=[];base=sk(word)
    if not base: return out
    out.append(base);w=base
    for _ in range(2):
        c=sp(w)
        if not c: break
        w=c
        if len(w)>=2: out.append(w)
    for b in list(out):
        if b.startswith("ال"): continue
        for p in ADD: out.append(p+b)
    return out
AR=re.compile(r'[\u0621-\u064A]')
d=json.loads(gzip.open(SRC,'rb').read().decode())
entries=[];seen=set();lines=changed=rej=dup=0
for a in d['ayahs']:
    for c in a.get('content') or []:
        for line in re.split(r'<br\s*/?>',c.get('text') or ''):
            line=line.strip('\r\n')
            if not line.strip(): continue
            lines+=1; i=line.find(':')
            if i<=0: rej+=1; continue
            head=line[:i]; body=line[i+1:]
            if head+':'+body!=line: changed+=1
            h=sk(head)
            if len(h)<2 or len(h)>40 or not AR.search(h) or ' ' in h: rej+=1; continue
            if len(body)<3 or len(body)>4000 or not AR.search(body) or sk(body)==h: rej+=1; continue
            if h in seen: dup+=1; continue
            seen.add(h); entries.append([head,body])
q=json.loads(re.search(r'(\[.*\])',open(TREE+'/app/src/main/assets/quran.js',encoding='utf-8').read(),re.S).group(1))
freq=collections.Counter(); surf=collections.defaultdict(set)
for s in q:
    for v in s['v']:
        for w in re.split(r'\s+',v):
            w=w.strip('ۖۗۘۙۚۛۜ۞۩()[]{}«»،؛:.!?')
            if not w: continue
            k=sk(w); freq[k]+=1; surf[k].add(w)
dk={}
for h,b in entries:
    k=sk(h)
    if k not in dk: dk[k]=(h,b)
excl=[]
for k,(h,b) in dk.items():
    for tkey,tf in freq.items():
        if tf<50: continue
        hit=next((w for w in surf[tkey] if k in keysFor(w)),None)
        if hit and skel(h)!=skel(hit):
            excl.append([h,hit,tf,b.strip()]); break
excl.sort(key=lambda r:-r[2])
js=('window.DB=window.DB||{};DB.gharib='+json.dumps({h:b for h,b in entries},ensure_ascii=False,separators=(',',':'))
    +';\nwindow.DB.gharibExcluded='+json.dumps([h for h,_,_,_ in excl],ensure_ascii=False,separators=(',',':'))+';\n')
open(TREE+'/app/src/main/assets/data/gharib6.js','w',encoding='utf-8').write(js)
with open(TREE+'/app/src/main/assets/data/gharib_excluded.tsv','w',encoding='utf-8') as fh:
    fh.write("# مفتاح القاموس\tالكلمة القرآنية\tترددها\tالمعنى\tالسبب\n")
    fh.write("# مولَّد بـtools/gen_gharib_data.py — ممنوع التعديل بالإيد. المفاتيح دى بتتشال من مطابقة الكلمة الواحدة (Gharib.meaning) وبتفضل فى بحث المعجم (Gharib.search).\n")
    for h,w,tf,b in excl:
        fh.write("%s\t%s\t%d\t%s\t%s\n"%(h,w,tf,b.replace('\t',' '),"بعد التطبيع = شكل كلمة قرآنية تانية بتتكرر ٥٠+"))
print("entries",len(entries),"excluded",len(excl),"lines",lines,"text_changed",changed,"rej",rej,"dups",dup,"js_bytes",len(js.encode()))
