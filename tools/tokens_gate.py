#!/usr/bin/env python3
"""tokens_gate — يفشل لو أي ملف واجهة رجع بصفر توكنز أو رجع رقم بإيدي.
البوابة بتقيس نفسها بحقن عطل مزروع (كاناري) قبل ما تقول PASS."""
import re,os,sys,json
ROOT='app/src/main/java/com/zadmuslim/app2'
TOK=re.compile(r'\b(Pad|Type|ZadKit|ZadIdentity|ZadButton|ZadMotion|Glass|GlassSurface|GlassPage|Themes22|Theme22Material|ZadChrome|ZadHaptic|UiUnits|ZadDesign|Themes37|ZadGlassPage|ZadStyle|ZadRow|ZadType|V2|GlassV2|IconV2)\b')
RAW=re.compile(r'\b(?:dp|sp)x?\(\s*\d+(?:\.\d+)?[fF]?\s*\)|\.(?:dp|sp)\b')
BASE={'ui':51,'on':51,'bare':0,'raw':0}

def scan(root):
    out={}
    for f in sorted(os.listdir(root)):
        if not f.endswith('.kt'): continue
        s=open(os.path.join(root,f),encoding='utf-8',errors='replace').read()
        s=re.sub(r'//.*','',re.sub(r'/\*.*?\*/','',s,flags=re.S))
        s='\n'.join(l for l in s.splitlines() if not l.strip().startswith('import '))
        comp=s.count('@Composable')
        if comp==0: continue
        t=len(TOK.findall(s)); r=len(RAW.findall(s))
        out[f]=dict(comp=comp,tok=t,raw=r,cls='BARE' if t==0 else ('ON' if r==0 else 'MIXED'))
    return out

def verdict(d):
    ui=len(d); on=sum(1 for v in d.values() if v['cls']=='ON')
    bare=[k for k,v in d.items() if v['cls']=='BARE']
    raw=sum(v['raw'] for v in d.values())
    return ui,on,bare,raw

def main():
    root=sys.argv[1] if len(sys.argv)>1 else ROOT
    d=scan(root); ui,on,bare,raw=verdict(d)
    print(f"# ملفات_واجهة={ui} · على_النظام={on} · بصفر_توكنز={len(bare)} · أرقام_بإيدي={raw}")
    if bare: print("# BARE: "+" · ".join(bare))
    fails=[]
    if len(bare)>BASE['bare']: fails.append(f"BARE زاد {BASE['bare']}→{len(bare)}")
    if raw>BASE['raw']: fails.append(f"أرقام بإيدي زادت {BASE['raw']}→{raw}")
    if ui<BASE['ui']: fails.append(f"ملفات واجهة قلت {BASE['ui']}→{ui}")
    if on<BASE['on']: fails.append(f"ملفات على النظام قلت {BASE['on']}→{on}")
    # canary: ملف مزروع بصفر توكنز + رقم بإيدي لازم يمسك
    import tempfile,shutil
    t=tempfile.mkdtemp(); f=os.path.join(t,'Canary.kt')
    open(f,'w',encoding='utf-8').write('@Composable fun C(){ Box(Modifier.size(12.dp)) }\n')
    cd=scan(t); shutil.rmtree(t)
    if not (cd and list(cd.values())[0]['cls']=='BARE' and list(cd.values())[0]['raw']>=1):
        print("# FAIL الكاناري مامسكش العطل المزروع"); sys.exit(2)
    print("# الكاناري: ممسوك")
    if fails:
        for x in fails: print("# FAIL "+x)
        sys.exit(1)
    print(f"# PASS (خط الأساس: {BASE})")
main()
