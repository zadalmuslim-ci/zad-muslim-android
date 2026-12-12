#!/usr/bin/env python3
"""يرجّع عناوين الفصول من المصدر الموثّق — بلا تعديل بالإيد.

ليه: كتاب `ibnhs` مبني على عناوين المستوى الثالث (`###`) ومش شايل عناوين الفصول الأعلى،
فالقارئ بيدوّر على «نهج ابن هشام في هذا الكتاب» ومش بيلاقيه رغم إن الفصل موجود.

الطريقة: ينزّل المصدر من `SOURCES_PIN.txt`، **يتحقق من sha256** (فشل باسم الملف لو اختلف)،
يستخرج العناوين اللي مش موجودة كعنوان في الكتاب، ويحط كل واحد قبل القسم اللي بيبدأ بنصه.
حتمي: نفس المصدر ⇒ نفس العناوين ⇒ نفس المواضع. صفر تغيير في المتن.
"""
import hashlib, json, lzma, os, re, sys
sys.path.insert(0, 'tools')
from atomic_write import write_bytes

D = 'app/src/main/assets/vol/data/oi_lz'
PIN = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'SOURCES_PIN.txt')
HEAD = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)
MK = re.compile(r'\s*(?:ms\d+|PageV\d+P\d+)(?:\s+(?:ms\d+|PageV\d+P\d+))*(?=\s|$)')

def norm(s):
    s = re.sub('[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640]', '', s)
    s = re.sub('[^\u0600-\u06ff\\s]', ' ', s)
    return re.sub(r'\s+', ' ', s).strip()

def fetch(src, sha):
    """المصدر من جوّه الشجرة — البناء ما بيعتمدش على شبكة.

    لو الملف مش موجود أو بصمته اختلفت، السكربت **يفشل باسمه** ولا يكمّل.
    """
    here = os.path.dirname(os.path.abspath(__file__))
    p = os.path.join(here, src)
    if not os.path.exists(p):
        raise SystemExit(f'FAIL {src} — الملف المصدر مش موجود في الشجرة')
    b = lzma.decompress(open(p, 'rb').read(), format=lzma.FORMAT_ALONE)
    got = hashlib.sha256(b).hexdigest()
    if got != sha:
        raise SystemExit(f'FAIL {src} — البصمة اختلفت: {got[:16]} != {sha[:16]}')
    return b.decode('utf-8', 'replace')

def main():
    pins = []
    for ln in open(PIN, encoding='utf-8'):
        ln = ln.strip()
        if not ln or ln.startswith('#'):
            continue
        k, url, sha = ln.split('\t')
        pins.append((k, url, sha))
    total = 0
    for key, src, sha in pins:
        p = os.path.join(D, key + '01.lzma')
        if not os.path.exists(p):
            print(f'  {key}: ملف المتن مش موجود — متخطّى'); continue
        raw = fetch(src, sha)
        lines = [l.strip() for l in raw.split('\n')]
        heads = []
        for i, l in enumerate(lines):
            if l.startswith('### '):
                t = MK.sub('', re.sub(r'^#+\s*\|?\s*', '', l)).strip()
                nxt = ''
                for j in range(i + 1, min(i + 6, len(lines))):
                    q = lines[j]
                    if q and not q.startswith('#'):
                        nxt = ' '.join(norm(q).split()[:6]); break
                if t and nxt:
                    heads.append((t, nxt))
        t = lzma.decompress(open(p, 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
        m = HEAD.match(t)
        obj, end = json.JSONDecoder().raw_decode(t[m.end():]); tail = t[m.end() + end:]
        present = {norm(r[0] or '') for r in obj}
        flat = [' '.join(norm((r[0] or '') + ' ' + (r[1] or '')).split()) for r in obj]
        ins = {}; ptr = 0; added = 0
        for ti, nx in heads:
            if norm(ti) in present:
                continue
            for k in range(ptr, len(flat)):
                if nx in flat[k]:
                    ins.setdefault(k, []).append(ti); ptr = k; added += 1; break
        if not added:
            print(f'  {key}: كل العناوين موجودة — لا تغيير'); continue
        new = []
        for k, r in enumerate(obj):
            for ti in ins.get(k, []):
                new.append([ti, ''])
            new.append(r)
        out = m.group(1) + json.dumps(new, ensure_ascii=False, separators=(', ', ': ')) + tail
        write_bytes(p, lzma.compress(out.encode('utf-8'), format=lzma.FORMAT_ALONE))
        print(f'  {key}: {len(obj)} ← {len(new)} قسم · عناوين رجعت {added}')
        total += added
    print(f'عناوين رجعت: {total}')

if __name__ == '__main__':
    main()
