#!/usr/bin/env python3
"""أربع قواعد تنسيق محدَّدة بمكانها — مش قواعد عامة.

1) `PARATEXT|` في **أول** العنوان            ⇒ بيتشال (والعنوان لو فضل فاضي، `filltitles` بيولّده).
3) `<` + مسافة/سطر جديد + `>` (ماركر فارغ)    ⇒ بيتشال من العنوان والنص.
3) `* N * |` في **أول** النص                  ⇒ بيتشال.

**مش** بيتشال: `* N *` جوّه الجملة (أرقام صفحات في وسط الكلام) — دي بتتعدّ وتتسجل، مش بتتمس.
2) العنوان اللي بينتهي بـ `]` ومفيش `[` فيه ⇒ بيتعامل كأنه فاضي، و`filltitles` بيولّد من المتن.
"""
import json, lzma, os, re, sys
sys.path.insert(0, 'tools')
from atomic_write import write_bytes

D = 'app/src/main/assets/vol/data/oi_lz'
HEAD = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)
R1 = re.compile(r'^\s*PARATEXT\|\s*')
R3 = re.compile(r'<\s*>')
R4 = re.compile(r'^\s*\*\s*\d+\s*\*\s*\|\s*')
INLINE_STAR = re.compile(r'\*\s*\d+\s*\*')

def _state_dir():
    d = '.pipeline_state'; os.makedirs(d, exist_ok=True); return d

def main():
    budget = int(sys.argv[1]) if len(sys.argv) > 1 else 600
    sp = os.path.join(_state_dir(), 'fix_format_state.json')
    lp = os.path.join(_state_dir(), 'fix_format_log.tsv')
    st = json.load(open(sp)) if os.path.exists(sp) else {'done': [], 'n': 0, 'books': 0, 'inline': 0}
    books = [f for f in sorted(os.listdir(D)) if f.endswith('.lzma') and '_idx' not in f]
    todo = [b for b in books if b not in st['done']][:budget]
    n = 0; inline = 0
    for f in todo:
        p = os.path.join(D, f)
        t = lzma.decompress(open(p, 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
        m = HEAD.match(t); obj, end = json.JSONDecoder().raw_decode(t[m.end():]); tail = t[m.end() + end:]
        touched = False
        with open(lp, 'a', encoding='utf-8') as lf:
            for i, r in enumerate(obj):
                ti = r[0] or ''; bo = r[1] or ''
                new_ti, new_bo = ti, bo
                if R1.search(new_ti):
                    new_ti = R1.sub('', new_ti); lf.write(f'{f}\t{i}\t0\tPARATEXT\n'); n += 1
                if new_ti.rstrip().endswith(']') and '[' not in new_ti:
                    new_ti = ''; lf.write(f'{f}\t{i}\t0\tقوس-صفحة-فراغ\n'); n += 1
                if R3.search(new_ti):
                    new_ti = R3.sub('', new_ti); lf.write(f'{f}\t{i}\t0\tangle-title\n'); n += 1
                if R3.search(new_bo):
                    new_bo = R3.sub('', new_bo); lf.write(f'{f}\t{i}\t1\tangle-body\n'); n += 1
                if R4.search(new_bo):
                    new_bo = R4.sub('', new_bo); lf.write(f'{f}\t{i}\t1\tstar-head\n'); n += 1
                inline += len(INLINE_STAR.findall(new_bo)) + len(INLINE_STAR.findall(new_ti))
                if new_ti != ti or new_bo != bo:
                    r[0] = new_ti; r[1] = new_bo; touched = True
        if touched:
            txt = m.group(1) + json.dumps(obj, ensure_ascii=False, separators=(', ', ': ')) + tail
            write_bytes(p, lzma.compress(txt.encode('utf-8'), format=lzma.FORMAT_ALONE))
            st['books'] += 1
        st['done'].append(f); st['n'] += n; st['inline'] += inline; n = 0; inline = 0
        json.dump(st, open(sp, 'w'))
    json.dump(st, open(sp, 'w'))
    print(f'جرى {len(todo)} · قواعد اتطبّقت {st["n"]} · كتب {st["books"]} · `* N *` جوّه الجمل (متلمستش) {st["inline"]} · مكتمل {len(st["done"])}/{len(books)}')

if __name__ == '__main__':
    main()
