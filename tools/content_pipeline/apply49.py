#!/usr/bin/env python3
"""تصحيح ٤٩ كلمة (ه→ة) على شجرة 1068c63d.

قاعدة اتسجلت ١٢ ديسمبر: «ه في آخر الكلمة ⇒ ة» **مش بتنطبق على أسماء الأعلام
ولا المصطلحات**، وأي كلمة تكرارها بالآلاف تتراجع كاسم قبل ما تتحسب غلطة.
الدليل: «ابن ماجه» 3,999 مقابل «ابن ماجة» 1,013 في نفس المكتبة — الأغلب هو الصح.
"""
import csv, json, lzma, os, re, sys
sys.path.insert(0, 'tools')
from atomic_write import write_bytes
import os as _os
_STATEDIR = _os.path.join('.pipeline_state'); _os.makedirs(_STATEDIR, exist_ok=True)
def _S(n): return _os.path.join(_STATEDIR, n)

D = 'app/src/main/assets/vol/data/oi_lz'
HEAD = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)
STATE = _S('apply49_state.json')
LOG = _S('apply49_log.tsv')
EXCLUDE = {'ماجه', 'العضه'}
NAME_PREFIX = re.compile(r'(ابن|أبى|أبي|بن|أبو)\s+$')
PROT = re.compile(r'﴿[^﴾]*﴾|«[^»]*»|"[^"]*"')

rows = [r for r in list(csv.reader(open(_os.path.join(_os.path.dirname(_os.path.abspath(__file__)), 'SPELL_REVIEW_57.tsv'), encoding='utf-8'), delimiter='\t'))[1:]
        if r[1] not in EXCLUDE and r[4] != 'اسم علم — يتراجع']
M = {r[0]: r[1] for r in rows}
pat = re.compile(r'(?<![\u0621-\u064A])(' + '|'.join(sorted(map(re.escape, M), key=len, reverse=True)) + r')(?![\u0621-\u064A])')
books = [f for f in sorted(os.listdir(D)) if f.endswith('.lzma') and '_idx' not in f]
if '--init-state' in sys.argv:
    if os.path.exists(STATE):
        print('INIT: %s موجود بالفعل — مش هلمسه' % STATE); sys.exit(0)
    json.dump({"done": [], "occ": 0, "books": 0}, open(STATE, 'w', encoding='utf-8'))
    print('INIT: %s اتعمل (صفر كتب متنفّذة)' % STATE); sys.exit(0)
if not os.path.exists(STATE):
    print('FAIL — apply49.py: STATE غايب، مفيش سجل للي اتعمل. أول تشغيل نضيف: شغّل نفس الأمر بـ --init-state')
    sys.exit(2)
st = json.load(open(STATE))
budget = int(sys.argv[1]) if len(sys.argv) > 1 else 140
todo = [b for b in books if b not in st['done']][:budget]
occ = 0
for f in todo:
    p = os.path.join(D, f)
    t = lzma.decompress(open(p, 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
    m = HEAD.match(t)
    obj, end = json.JSONDecoder().raw_decode(t[m.end():])
    tail = t[m.end() + end:]
    touched = False
    with open(LOG, 'a', encoding='utf-8') as lf:
        for i, r in enumerate(obj):
            for fld in (0, 1):
                s = r[fld] or ''
                if not s:
                    continue
                prot = [(pm.start(), pm.end()) for pm in PROT.finditer(s)]
                def inside(a):
                    return any(x <= a < y for x, y in prot)
                out = []; last = 0; changed = False
                for mo in pat.finditer(s):
                    w = mo.group(1)
                    if inside(mo.start()):
                        continue
                    if NAME_PREFIX.search(s[max(0, mo.start() - 8):mo.start()]):
                        lf.write(f'{f}\t{i}\t{fld}\t{w}\t{ M[w] }\tSKIP-بعد-ابن\n')
                        continue
                    out.append(s[last:mo.start()]); out.append(M[w]); last = mo.end()
                    lf.write(f'{f}\t{i}\t{fld}\t{w}\t{M[w]}\tOK\n')
                    occ += 1; changed = True
                if changed:
                    out.append(s[last:]); r[fld] = ''.join(out); touched = True
    if touched:
        txt = m.group(1) + json.dumps(obj, ensure_ascii=False, separators=(', ', ': ')) + tail
        write_bytes(p, lzma.compress(txt.encode('utf-8'), format=lzma.FORMAT_ALONE))
        st['books'] += 1
    st['done'].append(f); st['occ'] += occ; occ = 0
    json.dump(st, open(STATE, 'w'))
st['occ'] += occ
json.dump(st, open(STATE, 'w'))
print(f'جرى {len(todo)} · تصحيحات {occ} · إجمالي {st["occ"]} · كتب متلمسة {st["books"]} · مكتمل {len(st["done"])}/{len(books)}')
