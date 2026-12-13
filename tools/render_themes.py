# -*- coding: utf-8 -*-
"""كل سمة من الكتالوج → صورة 1080×1920 بالتوكنز الحقيقية (HTML+CSS → كروم headless → PNG)،
ثم قياس التباين **من بكسل الصورة** (pngdiff.read_png): الخلفية = اللون الأغلب، الحبر = أغمق لون
متكرر (أفتحه في السمات الغامقة)، واللكنة = البكسل المطابق للتوكن بالحرف."""
import json,os,re,subprocess,sys,collections
ROOT='/tmp/zq'; sys.path.insert(0,ROOT+'/tools')
import pngdiff
FONTS={'Noto Naskh Arabic':'file://%s/app/src/main/assets/fonts/NotoNaskhArabicVar.ttf'%ROOT,
       'Noto Kufi Arabic':'file:///usr/share/fonts/truetype/noto/NotoKufiArabic-Regular.ttf',
       'Noto Sans Arabic':'file:///usr/share/fonts/truetype/noto/NotoSansArabic-Regular.ttf',
       'Readex Pro':'file://%s/app/src/main/assets/fonts/ReadexProVar.ttf'%ROOT}
OUT='/tmp/an/th'; os.makedirs(OUT,exist_ok=True)
spec=json.load(open(ROOT+'/spec/themes_41.json',encoding='utf-8'))


NUMFONT="file:///usr/share/fonts/truetype/noto/NotoSansArabic-Regular.ttf"
def isolate_nums(h):
    """يلفّ كل سلسلة أرقام عربية-هندية في <bdi class="n">: عزل ثنائي الاتجاه + خط واحد لكل السمات،
    فالوقت والأرقام يتقروا بنفس الشكل ونفس الترتيب في أي سمة."""
    out=[]; i=0
    for part in re.split(r'(<[^>]*>)', h):
        if part.startswith('<'):
            out.append(part); continue
        out.append(re.sub(r'[\u0660-\u0669]+(?:[.:\u066B][\u0660-\u0669]+)*',
                          lambda m: '<bdi class="n">%s</bdi>'%m.group(0), part))
    return ''.join(out)

def btn(shape,acc):
    m={'outline':'background:transparent;border:3px solid %s;color:%s;border-radius:999px'%(acc,acc),
       'sharp':'background:%s;color:#fff;border-radius:0'%acc,
       'pill':'background:%s;color:#fff;border-radius:999px'%acc,
       'circle':'background:%s;color:#fff;border-radius:50%%'%acc,
       'cut':'background:%s;color:#fff;border-radius:0;clip-path:polygon(0 0,100%% 0,100%% 72%%,90%% 100%%,0 100%%)'%acc,
       'underline':'background:transparent;color:%s;border-bottom:4px solid %s'%(acc,acc)}
    return m.get(shape,m['sharp'])
def card(c,r,acc):
    m={'rounded':'border-radius:%dpx'%r,'double':'border-radius:%dpx;box-shadow:0 0 0 3px rgba(0,0,0,.08),0 0 0 7px rgba(255,255,255,.75)'%r,
       'paper':'border-radius:%dpx %dpx %dpx 4px'%(r,r,r),'pill':'border-radius:999px',
       'chamfer':'border-radius:0;clip-path:polygon(0 0,100%% 0,100%% 84%%,90%% 100%%,0 100%%)',
       'sharp':'border-radius:0;border-bottom:5px solid %s'%acc}
    return m.get(c,'border-radius:%dpx'%r)

def content(t,ccss):
    L=t['home']
    def tile(n,v): return '<div class="tile" style="%s"><div class="tn">%s</div><div class="tv">%s</div></div>'%(ccss,n,v)
    hero='<div class="hero" style="%s"><div class="hn">الفجر</div><div class="ht"><span dir="ltr">٥:٢٦</span></div><div class="hsub">بعد ٣ ساعات و١٢ دقيقة · القاهرة</div></div>'%ccss
    if L=='hero':
        block=('<div class="strip">'+''.join(tile(n,v) for n,v in [('الظهر','١١:٥٨'),('العصر','٣:١٤'),('المغرب','٥:٤٧'),('العشاء','٧:١٦')])+'</div>')
    elif L=='bento':
        block=('<div class="bento">'+tile('القرآن','٦٠٤')+tile('الأذكار','٢٣')
               +'<div class="tile" style="%s"><div class="tn">الحديث</div><div class="tv">١٢٤٠</div></div>'%ccss
               +'<div class="tile wide" style="%s"><div class="tn">القبلة</div><div class="tv">٢٤٥°</div></div>'%ccss+'</div>')
    elif L=='columns':
        block='<div class="rows">'+''.join('<div class="row" style="%s"><div><div class="tn">%s</div><div class="ts">%s</div></div><div class="cv">›</div></div>'%(ccss,n,s)
                      for n,s in [('القرآن الكريم','٦٠٤ سورة · آخر موضع الفاتحة'),('الأذكار','٢٣ باب · أذكار الصباح'),('الحديث الشريف','١٢٤٠ حديث · باب النية')])+'</div>'
    elif L=='grid23':
        block='<div class="grid23">'+''.join(tile(n,v) for n,v in [('القرآن','٦٠٤'),('الأذكار','٢٣'),('الحديث','١٢٤٠'),('المواقيت','٥'),('القبلة','—'),('الورد','٧')])+'</div>'
    else:
        block='<div class="grid23">'+tile('القرآن','٦٠٤')+tile('الأذكار','٢٣')+'</div>'
    ayah=('<div class="ayah" style="%s"><div class="an">آية اليوم · الفاتحة ٥</div>'
          '<div class="at">إِيَّاكَ نَعْبُدُ وَإِيَّاكَ نَسْتَعِينُ</div></div>')%ccss
    return hero+block+ayah

def nav(nav,acc,txt,surf):
    items=[('الرئيسية','⌂'),('القرآن','▤'),('الأذكار','✦'),('المواقيت','◷')]
    def item(n,ic,on): return '<div class="ni" style="color:%s"><div class="ic">%s</div><div class="lb">%s</div></div>'%(acc if on else txt,ic,n)
    if nav=='barLabels': return '<div class="nav bar" style="background:%s">'%surf+''.join(item(n,ic,i==0) for i,(n,ic) in enumerate(items))+'</div>'
    if nav=='tabs': return '<div class="nav tabs" style="background:%s">'%surf+''.join('<div class="ti" style="%s">%s</div>'%((('color:%s;border-bottom:5px solid %s'%(acc,acc)) if i==0 else 'color:%s'%txt),n) for i,(n,ic) in enumerate(items))+'</div>'
    if nav=='side': return '<div class="nav rail" style="background:%s">'%surf+''.join('<div class="ri" style="color:%s">%s</div>'%(acc if i==0 else txt,ic) for i,(n,ic) in enumerate(items))+'</div>'
    if nav=='pill': return '<div class="nav pillwrap"><div class="pillIn" style="background:%s">'%surf+''.join('<div class="ni" style="color:%s">%s</div>'%(acc if i==0 else txt,ic) for i,(n,ic) in enumerate(items))+'</div></div>'
    return ''

def page(t):
    fam=t['font'].split(' Regular')[0].split(' Medium')[0].split(' SemiBold')[0]
    src=FONTS.get(fam,FONTS['Noto Naskh Arabic'])
    b=btn(t['button'],t['accent']); cc=card(t['card'],t['radius'],t['accent'])
    ccss='background:%s;color:%s;%s'%(t['surface'],t['text'],cc)
    navh=nav(t['nav'],t['accent'],t['text'],t['surface'])
    top=('<div class="top"><div class="brand">زاد المسلم</div><div class="chip" style="%s">الفاتحة · آية ٥</div></div>'%b)
    acts=('<div class="acts">'+''.join('<div class="act" style="%s">%s</div>'%(b,n) for n in ['متابعة الورد','القبلة','أذكار المساء','بحث']) +'</div>')
    tabs = navh if t['nav']=='tabs' else ''
    body_nav = '' if t['nav']=='tabs' else navh
    if t['nav']=='tabs': pad='padding:34px 44px 60px'
    elif t['nav']=='side': pad='padding:40px 176px 60px 44px'
    elif t['nav']=='pill': pad='padding:40px 44px 330px'
    else: pad='padding:40px 44px 340px'
    return '''<!doctype html><html dir="rtl" lang="ar"><head><meta charset="utf-8"><style>
@font-face{font-family:'TF';src:url('%s');}
@font-face{font-family:'NUM';src:url('%s');}
.n{font-family:'NUM',sans-serif;unicode-bidi:isolate;direction:ltr}
*{box-sizing:border-box;margin:0;padding:0}
html,body{width:1080px;height:1920px;overflow:hidden}
body{background:linear-gradient(180deg,%s 0%%,%s 100%%);color:%s;font-family:'TF',sans-serif}
.frame{position:absolute;inset:0;display:flex;flex-direction:column;gap:24px;%s}
.top{display:flex;justify-content:space-between;align-items:center;flex:0 0 auto}
.brand{font-size:62px;font-weight:700}.chip{font-size:30px;padding:16px 34px}
.hero{border:1px solid rgba(0,0,0,.05);padding:40px 40px 36px;flex:0 0 auto}
.hn{font-size:36px;opacity:.85}.ht{font-size:110px;font-weight:700;line-height:1.05}.hsub{font-size:28px;opacity:.75;margin-top:10px}
.strip{display:grid;grid-template-columns:repeat(4,1fr);gap:18px;flex:0 0 auto}
.tile{border:1px solid rgba(0,0,0,.05);padding:32px 28px;display:flex;flex-direction:column;justify-content:center}
.strip .tile{min-height:190px;padding:22px 14px}
.strip .tv{font-size:72px;margin-top:10px}
.strip .tn{font-size:30px}
.bento{display:grid;grid-template-columns:repeat(3,1fr);grid-auto-rows:1fr;gap:20px;flex:1 1 0;min-height:0}
.bento .tile.wide{grid-column:span 2}
.bento .tile:first-child{grid-column:span 2;min-height:0}
.rows{display:flex;flex-direction:column;gap:20px;flex:1 1 0;min-height:0}
.row{display:flex;justify-content:space-between;align-items:center;padding:36px 34px;flex:1 1 0;border:1px solid rgba(0,0,0,.05)}
.cv{font-size:52px;opacity:.45}.ts{font-size:26px;opacity:.7;margin-top:8px}
.grid23{display:grid;grid-template-columns:repeat(2,1fr);grid-auto-rows:1fr;gap:22px;flex:1 1 0;min-height:0}
.grid23 .tile{min-height:0}
.tn{font-size:34px;font-weight:600}.tv{font-size:60px;font-weight:700;margin-top:16px}
.ayah{border:1px solid rgba(0,0,0,.05);flex:1 1 auto;overflow:hidden;padding:30px 34px;display:flex;flex-direction:column;justify-content:center;border-right:8px solid %s;flex:0 0 auto}
.an{font-size:28px;opacity:.7}.at{font-size:44px;font-weight:600;line-height:1.6;margin-top:10px}
.acts{display:grid;grid-template-columns:repeat(4,1fr);gap:16px;flex:0 0 auto}
.act{font-size:27px;text-align:center;padding:20px 6px}
.nav{position:absolute;left:0;right:0;bottom:0}
.nav.bar{display:grid;grid-template-columns:repeat(4,1fr);padding:22px 0 34px;text-align:center;box-shadow:0 -2px 18px rgba(0,0,0,.06)}
.nav .ic{font-size:40px}.nav .lb{font-size:24px;margin-top:6px}
.nav.tabs{position:static;flex:0 0 auto;display:grid;grid-template-columns:repeat(4,1fr);padding:26px 0 16px;text-align:center;font-size:29px}
.nav.rail{left:auto;right:0;top:0;bottom:0;width:120px;display:flex;flex-direction:column;justify-content:center;gap:64px;align-items:center;font-size:40px}
.nav.pillwrap{background:transparent;padding:0 0 46px}
.pillIn{display:grid;grid-template-columns:repeat(4,1fr);width:880px;margin:0 auto;border-radius:999px;padding:28px 0;text-align:center;font-size:36px;box-shadow:0 10px 34px rgba(0,0,0,.18)}
</style></head><body><div class="frame">%s%s%s%s</div>%s</body></html>'''%(
        src,NUMFONT,t['bgTop'],t['bgBottom'],t['text'],pad,t['accent'],tabs,top,isolate_nums(content(t,ccss)),isolate_nums(acts),body_nav)

def render(rows,tag=''):
    out=[]
    for t in rows:
        nm=t['name'].replace(' ','_'); hp='%s/%s%s.html'%(OUT,nm,tag); pp='%s/%s%s.png'%(OUT,nm,tag)
        open(hp,'w',encoding='utf-8').write(page(t))
        subprocess.run(['google-chrome','--headless=new','--force-device-scale-factor=1','--disable-gpu',
            '--no-sandbox','--hide-scrollbars','--allow-file-access-from-files','--window-size=1080,1920',
            '--screenshot='+pp,'file://'+hp],capture_output=True,text=True,timeout=120)
        out.append((t,pp)); print('rendered',t['name'],os.path.getsize(pp) if os.path.exists(pp) else 'FAIL')
    return out

def lum(c):
    def ch(v):
        v/=255.0
        return v/12.92 if v<=0.03928 else ((v+0.055)/1.055)**2.4
    return 0.2126*ch(c[0])+0.7152*ch(c[1])+0.0722*ch(c[2])
def ratio(a,b):
    la,lb=lum(a),lum(b);hi,lo=max(la,lb),min(la,lb);return (hi+0.05)/(lo+0.05)
def measure(t,pp):
    w,h,ch,px=pngdiff.read_png(pp)
    cnt=collections.Counter()
    for y in range(0,h,3):
        row=y*w*ch
        for x in range(0,w,3):
            i=row+x*ch; cnt[(px[i],px[i+1],px[i+2])]+=1
    ground=cnt.most_common(1)[0][0]
    dark=t['mode']=='dark'
    freq=[c for c,n in cnt.items() if n>=150]
    ink=max(freq,key=lum) if dark else min(freq,key=lum)
    acc=tuple(int(t['accent'].lstrip('#')[i:i+2],16) for i in (0,2,4))
    surf=tuple(int(t['surface'].lstrip('#')[i:i+2],16) for i in (0,2,4))
    return dict(ground='#%02X%02X%02X'%ground, ink='#%02X%02X%02X'%ink,
        r_ink_ground=round(ratio(ink,ground),2), r_acc_ground=round(ratio(acc,ground),2),
        r_ink_surface=round(ratio(ink,surf),2), acc_px=cnt.get(acc,0))

if __name__=='__main__':
    which=sys.argv[1] if len(sys.argv)>1 else 'new4'
    rows=spec[-4:] if which=='new4' else spec
    res=render(rows)
    print('%-14s %-9s %-9s %-9s %6s %6s %6s'%('theme','ground','ink','','ink/bg','acc/bg','ink/srf'))
    for t,pp in res:
        m=measure(t,pp)
        print('%-14s %-9s %-9s %14.2f %6.2f %6.2f  accpx=%d'%(t['name'],m['ground'],m['ink'],m['r_ink_ground'],m['r_acc_ground'],m['r_ink_surface'],m['acc_px']))
