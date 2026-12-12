#!/usr/bin/env python3
"""فصل العنوان الطويل — v2: القطع يرجع لأول مسافة، ولو بعيدة أكتر من ١٥ حرف = متعذّر."""
import json, lzma, os, re, sys
sys.path.insert(0, 'tools')
from atomic_write import write_bytes
import os as _os
_STATEDIR = _os.path.join('.pipeline_state'); _os.makedirs(_STATEDIR, exist_ok=True)
def _S(n): return _os.path.join(_STATEDIR, n)

D = 'app/src/main/assets/vol/data/oi_lz'
HEAD = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)
LIMIT = int(sys.argv[1]); BUDGET = int(sys.argv[2])
STATE = _S(f'split3_{LIMIT}.json'); LOG = _S(f'split3_{LIMIT}.tsv')
ISNAD = re.compile(r'(حدثنا|أخبرنا|حدثني|أخبرني|أنبأنا)\s')
BAB = re.compile(r'^\s*[\d\-–.)\s]*(باب|كتاب|فصل|مسألة|ذكر|الباب|الفصل)\b')
PROSE = re.compile(r'\s(وكان|وهو|ومات|وشهد|وله|يقال|وأمه|وروى|وقدم|وكانت|وقد|ثم)\s')
AR = re.compile(r'[\u0621-\u064A]')

books = [f for f in sorted(os.listdir(D)) if f.endswith('.lzma') and '_idx' not in f]
st = json.load(open(STATE)) if os.path.exists(STATE) else {'done': [], 'split': 0, 'skip': 0, 'far': 0, 'books': 0}
todo = [b for b in books if b not in st['done']][:BUDGET]
ns = nk = nf = 0
for f in todo:
    p = os.path.join(D, f)
    t = lzma.decompress(open(p, 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
    m = HEAD.match(t)
    obj, end = json.JSONDecoder().raw_decode(t[m.end():])
    tail = t[m.end() + end:]
    touched = False
    with open(LOG, 'a', encoding='utf-8') as lf:
        for i, r in enumerate(obj):
            ti = r[0] or ''
            if len(ti) <= LIMIT:
                continue
            cut = None
            mm = ISNAD.search(ti)
            if mm and mm.start() >= 10:
                cut = mm.start()
            if cut is None and BAB.match(ti):
                ci = ti.find(':')
                if ci >= 10:
                    cut = ci + 1
            if cut is None:
                pm = PROSE.search(ti)
                if pm and pm.start() >= 10:
                    cut = pm.start()
            if cut is not None:
                # ممنوع القطع جوّه آية {…} أو اقتباس «…» — القطع بيكسر نص منقول
                for om in re.finditer(r'\{[^{}]*\}|«[^»]*»', ti):
                    if om.start() < cut < om.end():
                        cut = om.start() if om.start() >= 10 else None
                        break
                if cut is not None:
                    # فاتحة غير مقفولة: الآية/الاقتباس بيكمل بعد العنوان
                    for ch, cl in (('{', '}'), ('«', '»')):
                        if ti.count(ch) > ti.count(cl):
                            last = ti.rfind(ch)
                            if last < cut:
                                cut = last if last >= 10 else None
                            break
            if cut is None:
                lf.write(f'{f}\t{i}\tSKIP-بلا-علامة\t{len(ti)}\t{ti[:80]}\n'); nk += 1; continue
            # ارجع لأول مسافة قبل القطع — الكلمة كاملة تروح للمتن
            if cut > 0 and AR.match(ti[cut - 1]):
                j = cut
                while j > 0 and not ti[j - 1].isspace():
                    j -= 1
                if cut - j > 15 or j < 10:
                    lf.write(f'{f}\t{i}\tSKIP-بعيدة\t{len(ti)}\t{ti[:80]}\n'); nf += 1; continue
                cut = j
            if not ti[:cut].strip() or cut < 10:
                lf.write(f'{f}\t{i}\tSKIP-قصير\t{len(ti)}\t{ti[:80]}\n'); nk += 1; continue
            head, rest = ti[:cut].rstrip(), ti[cut:].strip()
            body = (r[1] or '').strip()
            r[0] = head
            r[1] = rest + ('\n' + body if body else '')
            lf.write(f'{f}\t{i}\tOK\t{len(ti)}->{len(head)}\t{head[:60]}\n')
            ns += 1; touched = True
    if touched:
        txt = m.group(1) + json.dumps(obj, ensure_ascii=False, separators=(', ', ': ')) + tail
        write_bytes(p, lzma.compress(txt.encode('utf-8'), format=lzma.FORMAT_ALONE))
        st['books'] += 1
    st['done'].append(f)
    st['split'] += ns; st['skip'] += nk; st['far'] += nf; ns = nk = nf = 0
    json.dump(st, open(STATE, 'w'))
json.dump(st, open(STATE, 'w'))
print(f'[{LIMIT}] جرى {len(todo)} · فصل {ns} · متعذّر {nk} · بعيدة {nf} · إجمالي {st["split"]} · {len(st["done"])}/{len(books)}')
