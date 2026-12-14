import json, numpy as np, sys
from PIL import Image, ImageDraw, ImageFont, ImageFilter, ImageEnhance
import onnxruntime as ort
sys.path.insert(0,'/downloads/ocrfix')
from pageid_lib import QuranIndex, identify, bare

FONT='/usr/share/fonts/truetype/noto/NotoNaskhArabic-Regular.ttf'
keys=[l.rstrip('\n') for l in open('/downloads/ocrfix/rec_keys.txt',encoding='utf-8')]
sess=ort.InferenceSession('/downloads/ocrfix/rec_inference.onnx',providers=['CPUExecutionProvider'])

def page_text(idx,p):
    return ' '.join(a['text'].strip()+' '+str(a['numberInSurah']).translate(str.maketrans('0123456789','٠١٢٣٤٥٦٧٨٩')) for a in idx.pages[p])

def render(text, W=1000, H=1500, size=40, spacing=64, m=60):
    img=Image.new('RGB',(W,H),(252,250,244)); dr=ImageDraw.Draw(img)
    f=ImageFont.truetype(FONT,size); maxw=W-2*m
    words=text.split(); lines=[]; cur=''
    for w in words:
        t=(cur+' '+w).strip()
        if f.getlength(t)<=maxw or not cur: cur=t
        else: lines.append(cur); cur=w
    if cur: lines.append(cur)
    y=70
    for ln in lines:
        if y>H-40: break
        dr.text((W-m,y),ln,font=f,fill=(20,18,16),anchor='ra',direction='rtl',language='ar'); y+=spacing
    return img, lines

LEVELS={
 'medium': dict(warp=(1.0,0.06,-30,0.03,1.0,-20,0.00005,0.00002), shade=(0.72,0.35), noise=7, blur=0.8, contrast=0.85, rot=0),
 'heavy':  dict(warp=(1.0,0.09,-45,0.05,1.0,-30,0.00010,0.00004), shade=(0.55,0.45), noise=14, blur=1.4, contrast=0.72, rot=1.5),
 'extreme':dict(warp=(1.0,0.13,-60,0.07,1.0,-40,0.00016,0.00006), shade=(0.42,0.55), noise=22, blur=2.0, contrast=0.60, rot=3.0),
}
def degrade(im, level):
    P=LEVELS[level]; w,h=im.size
    if P['rot']: im=im.rotate(P['rot'],resample=Image.BICUBIC,fillcolor=(250,250,245),expand=False)
    im=im.transform((w,h),Image.PERSPECTIVE,P['warp'],Image.BICUBIC,fillcolor=(250,250,245))
    a=np.asarray(im).astype(np.float32)
    yy=np.linspace(0,1,h)[:,None]; a=a*(P['shade'][0]+P['shade'][1]*yy)[...,None]
    rng=np.random.default_rng(7); a=a+rng.normal(0,P['noise'],a.shape)
    a=np.clip(a,0,255).astype(np.uint8)
    im=Image.fromarray(a).filter(ImageFilter.GaussianBlur(P['blur']))
    return ImageEnhance.Contrast(im).enhance(P['contrast'])

def prep(img):
    w,h=img.size; nw=min(max(16,int(round(w*48/h))),1600)
    a=np.asarray(img.convert('RGB').resize((nw,48),Image.BILINEAR)).astype(np.float32)/255.0
    a=(a-0.5)/0.5; return a.transpose(2,0,1)[None]
def decode(l):
    idx=l.argmax(-1)[0]; out=[]; prev=-1
    for k in idx:
        if k!=0 and k!=prev: out.append(k)
        prev=k
    return ''.join(keys[k-1] if 0<k<=len(keys) else '' for k in out)
def ocr_lines(img):
    g=np.asarray(img.convert('L')); dark=(g<128).sum(1); rows=dark>3
    segs=[];s=None
    for i,v in enumerate(rows):
        if v and s is None: s=i
        elif not v and s is not None:
            if i-s>=8: segs.append((s,i))
            s=None
    if s is not None: segs.append((s,len(rows)))
    out=[]
    for a0,b0 in segs:
        crop=img.crop((0,max(0,a0-2),img.size[0],min(img.size[1],b0+2)))
        out.append(decode(sess.run(None,{'x':prep(crop)})[0])[::-1])
    return out
def ocr_text(img):
    return ' '.join(ocr_lines(img))
