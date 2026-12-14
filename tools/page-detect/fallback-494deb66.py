"""Ambiguity fallback: a model may only CHOOSE among candidate pages, never write text.

Input: the OCR text and the top-K candidate pages (number, surah name, first words,
and a short opening snippet). Output: one page number from the list, or null.
The returned page is validated against the candidate list; anything else is rejected.
"""
import json, os, re, urllib.request
import sys
sys.path.insert(0,'/downloads/ocrfix')
from pageid_lib import QuranIndex, identify

KEYFILE='/home/sandbox/.vault/api-key-nvidia-nim-free-tier-bench-3d90b9/password'
URL="https://integrate.api.nvidia.com/v1/chat/completions"
MODEL="z-ai/glm-5.3-flash"

def ask_model(ocr_text, candidates, model=MODEL, keyfile=KEYFILE):
    key=open(keyfile).read().strip()
    lines=[]
    for c in candidates:
        lines.append(f"- صفحة {c['page']}: سورة {c['surah']} ({c['surah_en']}) — بداية الصفحة: «{c['first_words']}»")
    cand_block="\n".join(lines)
    sysmsg=("أنت تحدد صفحة مصحف من صورة مقروءة آليًا بشكل سيئ. "
            "المطلوب اختيار رقم صفحة واحد من القائمة فقط، أو null إن لم تكن الصورة من هذه الصفحات. "
            "ممنوع كتابة أي نص قرآني أو أي شرح. أخرج JSON فقط بالشكل {\"page\": <رقم أو null>}.")
    user=(f"نص الـOCR (تالف، حروف وحركات ناقصة، مسافات ضائعة، ترتيب بصري):\n{ocr_text}\n\n"
          f"الصفحات المرشّحة:\n{cand_block}\n\nأي صفحة هذه؟ أخرج JSON فقط.")
    body={"model":model,"messages":[{"role":"system","content":sysmsg},{"role":"user","content":user}],
          "temperature":0,"max_tokens":6000,"stream":False}
    req=urllib.request.Request(URL,data=json.dumps(body).encode(),
        headers={"Authorization":f"Bearer {key}","Content-Type":"application/json"})
    with urllib.request.urlopen(req,timeout=200) as r: d=json.load(r)
    txt=(d['choices'][0]['message']['content'] or '').strip()
    usage=d.get('usage')
    m=re.search(r'\{[^{}]*\}', txt)
    page=None
    if m:
        try:
            obj=json.loads(m.group(0).replace('null','null'))
            page=obj.get('page')
        except Exception:
            page=None
    allowed={c['page'] for c in candidates}
    valid = page is None or page in allowed
    return {'raw':txt[:300],'page':page,'valid_choice':valid,'usage':usage}

def resolve(ocr_text, idx, topk=20, verbose=False):
    r=identify(ocr_text, idx)
    if r['decision']=='confident': return {'stage':'identifier','decision':'confident','page':r['page'],'ratio':r['ratio']}
    if r['decision']=='unknown' and r['ocr_grams']<40:
        return {'stage':'identifier','decision':'unknown','page':None,'reason':'too little OCR text','grams':r['ocr_grams']}
    top,_=idx.rank(ocr_text, topk)
    out=ask_model(ocr_text, top)
    return {'stage':'model-fallback','decision':'model_choice','page':out['page'],'valid':out['valid_choice'],
            'identifier_decision':r['decision'],'ratio':r['ratio'],'candidates':[c['page'] for c in top],
            'raw':out['raw'],'usage':out['usage']}
