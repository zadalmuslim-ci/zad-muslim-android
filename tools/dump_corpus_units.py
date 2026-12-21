# -*- coding: utf-8 -*-
"""dump_v3.py — وحدة = باب حقيقي أو مقطع، بخمسة حقول كلها بمعنى.

book_title: اسم الكتالوج (277 مفتاح) · أو من رأس الكتاب مقصوصًا قبل «بسم الله» (22 مفتاح مش في الكتالوج)
chapter_id: <key>:<id> من الـ_idx — ثابت
chapter_title: أول عنوان قسم في الباب من الـ_idx (مش رقم صفحة)
kind: chapter | chunk
text_500: أقسام الباب متسلسلة لحد ٥٠٠+ حرف (بحد أقصى ٧٠٠)
"""
import json, lzma, os, re, collections

ASSETS = '/tmp/wt4/app/src/main/assets'
D = os.path.join(ASSETS, 'vol/data/oi_lz')
OUT = '/workspace/zad/units_v3.jsonl'
CHUNK = 50
MINC = 500
MAXC = 700

def dec(p):
    b = open(p, 'rb').read()
    try:
        return lzma.decompress(b, format=lzma.FORMAT_ALONE)
    except Exception:
        return lzma.decompress(b, format=lzma.FORMAT_XZ)

def jsn(t):
    m = re.search(r'\]\s*=\s*(\[.*\])\s*;?\s*$', t, re.S)
    if not m: return None
    try: return json.loads(m.group(1))
    except Exception: return None

PAGE = re.compile(r'^\[?ص[:\s]*\d+\]?$|^\d+$|^[\d\s\-–—·|]+$')
CUTS = ('بسم الله الرحمن الرحيم', 'الحمد لله', 'قال أبو', 'حدثنا ')

def clean_title(t, key):
    t = re.sub(r'\s+', ' ', str(t or '')).strip()
    # عنوان بيبدأ بـ«بسم الله الرحمن الرحيم» ⇒ شيلها وشوف اللي بعدها
    for _ in range(3):
        hit = None
        for c in CUTS:
            if t.startswith(c):
                hit = c; break
        if not hit:
            break
        t = t[len(hit):].strip(' :،.-')
    for c in CUTS:
        i = t.find(c)
        if i > 3:
            t = t[:i].strip()
    if len(t) > 160:
        t = t[:160].rsplit(' ', 1)[0].strip()
    if not t or len(t) < 3:
        t = key
    return t

def gather(part, arr=None, after=0):
    out = []
    for e in part:
        if len(e) > 1 and str(e[1]).strip():
            out.append(str(e[1]).strip())
        if sum(len(x) for x in out) >= MAXC:
            break
    # قسم قصير ⇒ نكمّل من الأقسام اللي بعده لحد ٥٠٠ حرف (النص للدمج، مش للعرض)
    if arr is not None and sum(len(x) for x in out) < MINC:
        j = after
        while j < len(arr) and sum(len(x) for x in out) < MINC:
            if len(arr[j]) > 1 and str(arr[j][1]).strip():
                out.append(str(arr[j][1]).strip())
            j += 1
    return ' '.join(out)[:MAXC]


def section_chapters(key, byk, D):
    """خريطة رقم القسم → chapter_id لنفس المفتاح. **دي الدالة الوحيدة اللي بتشتق الباب.**
    أي أداة تانية (gold_map مثلاً) بتستوردها بدل ما تعيد اشتقاق المنطق — مصدر واحد.
    """
    arr = []
    volof = []
    for f in sorted(byk.get(key, [])):
        a = jsn(dec(os.path.join(D, f)).decode('utf-8', 'replace'))
        if not a:
            continue
        arr.extend(a)
        volof.extend([f[:-5]] * len(a))
    idp = os.path.join(D, key + '_idx.lzma')
    idx = jsn(dec(idp).decode('utf-8', 'replace')) if os.path.exists(idp) else None
    s2c = {}
    if idx:
        off = 0
        for u in idx:
            secs = u.get('secs') or []
            cid = '%s:%s' % (key, u.get('id', off))
            for j in range(off, min(off + len(secs), len(arr))):
                s2c[j] = cid
            off += len(secs)
    return arr, volof, s2c

names = {}
bj = json.load(open(os.path.join(ASSETS, 'oi_books.json'), encoding='utf-8'))
names = {b['key']: b.get('name', '') for b in bj['books']}

byk = collections.defaultdict(list)
for f in sorted(os.listdir(D)):
    if f.endswith('.lzma') and not f.endswith('_idx.lzma'):
        byk[re.sub(r'\d\d\.lzma$', '', f)].append(f)

rows = nch = nck = empty = keys_n = 0
fo = open(OUT, 'w', encoding='utf-8')
for key in sorted(byk):
    arr = []; volof = []
    for f in sorted(byk[key]):
        a = jsn(dec(os.path.join(D, f)).decode('utf-8', 'replace'))
        if not a: continue
        arr.extend(a); volof.extend([f[:-5]] * len(a))
    if not arr: continue
    keys_n += 1
    title = clean_title(names.get(key, ""), key) or clean_title(arr[0][1] if len(arr[0]) > 1 else '', key)
    idp = os.path.join(D, key + '_idx.lzma')
    idx = jsn(dec(idp).decode('utf-8', 'replace')) if os.path.exists(idp) else None
    if idx:
        off = 0
        for u in idx:
            secs = u.get('secs') or []
            ut = ''
            for sv in secs:
                sv = (sv or '').strip()
                if sv and not PAGE.match(sv):
                    ut = sv; break
            cid = '%s:%s' % (key, u.get('id', off))
            ct = clean_title(ut, cid)
            end = min(off + len(secs), len(arr))
            if len(secs) <= CHUNK:
                txt = gather(arr[off:end], arr, end)
                fo.write(json.dumps({'book_id': volof[off] if off < len(volof) else volof[-1],
                    'book_title': title, 'chapter_id': cid, 'chapter_title': ct, 'kind': 'chapter',
                    'unit_idx': u.get('id', off), 'text_500': txt,
                    'tail': len(txt.strip()) < MINC}, ensure_ascii=False) + '\n')
                rows += 1; nch += 1
                if len(txt.strip()) < MINC: empty += 1
            else:
                for ci, q in enumerate(range(off, end, CHUNK)):
                    part = arr[q:min(q + CHUNK, end)]
                    txt = gather(part, arr, min(q + CHUNK, end))
                    fo.write(json.dumps({'book_id': volof[q], 'book_title': title,
                        'chapter_id': cid, 'chapter_title': ct, 'kind': 'chunk',
                        'unit_idx': ci, 'text_500': txt,
                        'tail': len(txt.strip()) < MINC}, ensure_ascii=False) + '\n')
                    rows += 1; nck += 1
                    if len(txt.strip()) < MINC: empty += 1
            off += len(secs)
fo.close()
print('keys=%d rows=%d chapter=%d chunk=%d short_text=%d bytes=%d'
      % (keys_n, rows, nch, nck, empty, os.path.getsize(OUT)))
