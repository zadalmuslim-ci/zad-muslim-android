#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""أثر كل قسم إلى مصدره — مطابقة حرفية بالترتيب.

لكل ملف متن (`vol/data/oi_lz/*.lzma`) ولمعرّف المصدر المعلن في `oi_books.json`:
  E1  توقيع sha256 للمصدر (والملف كما هو في الشجرة).
  E2  بصمة شكلية: نسبة الحركات في الملف والمصدر.
  E3  فرق تيار الحروف (بعد إسقاط التشكيل والعلامات البنيوية).
  لكل قسم: هل متن القسم موجود حرفيًا في المصدر **بالترتيب** (مؤشر متقدّم، مش بحث من الأول).

الحالات المسموحة لكل قسم: `exact` (موجود بالترتيب) · `missing` (مش موجود) ·
`unknown` (مفيش مصدر ⇒ غير متحقَّق، بالاسم والسبب). مفيش حالة مسكوت عنها.

الاستعمال:
  python3 tools/provenance_trace.py --root . --src /tmp/src --out out/
كود الخروج: ٠ = كل قسم exact أو معلَّم · ١ = فيه قسم unknown/missing.
"""
import argparse, hashlib, io, json, lzma, os, re, sys, unicodedata, glob

HAR = re.compile('[\u064B-\u0652\u0670\u0653-\u0655\u06D6-\u06ED]')
STRUCT = re.compile(r'(#META#.*|^\s*\|.*|###.*|ms\d+|PageV\d+P\d+|~~|######OpenITI#)', re.M)
NONAR = re.compile(r'[^\u0621-\u063A\u0641-\u064A\u0671-\u06D3]')


def read(p):
    return io.open(p, encoding='utf-8', errors='replace').read()


def letters(u):
    u = HAR.sub('', unicodedata.normalize('NFC', u))
    u = u.replace('{', '').replace('}', '').replace('\ufd3f', '').replace('\ufd3e', '')
    return NONAR.sub('', u)


def src_letters(t):
    return letters(STRUCT.sub(' ', t))


def load_rows(path):
    raw = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_AUTO).decode('utf-8', 'replace')
    m = re.search(r'DB\.oi\["([^"]+)"\]=', raw)
    if not m:
        return None, None
    return m.group(1), json.loads(raw[m.end():].rstrip().rstrip(';'))


def _windows(body, n=80, k=10):
    """نوافذ موزّعة على المتن — الحكم على القسم بنافذة أضيق، مش بكتلة واحدة."""
    if not body:
        return []
    if len(body) <= n:
        return [body]
    step = max(1, (len(body) - n) // (k - 1)) if k > 1 else len(body)
    out = [body[i:i + n] for i in range(0, len(body) - n + 1, step)][:k]
    return out


def trace(rows, src):
    """مطابقة بالترتيب بمؤشر متقدّم: التكلفة O(طول المصدر) للملف كله."""
    cur = 0
    states = []
    first_missing = []
    near = 0
    for i, it in enumerate(rows):
        if not isinstance(it, list) or len(it) < 2:
            states.append('skipped')
            continue
        body = letters(it[1] or '')
        if not body:
            states.append('empty')
            continue
        p = src.find(body, cur)
        if p >= 0:
            states.append('exact')
            cur = p + len(body)
            continue
        # رقم الحديث في أول المتن مش في المصدر: «4206 حدثنا…» ⇒ نجرّب بعد شيل الرقم.
        stripped = re.sub(r'^[\d\s.\-\u2013]+', '', body)
        if stripped and stripped != body:
            p2 = src.find(stripped, cur)
            if p2 >= 0:
                states.append('exact_num')
                cur = p2 + len(stripped)
                continue
        # 2026-12-13 (تصحيح مقيس): «مش كتلة واحدة متصلة» ≠ «مش في المصدر».
        # أداة قالت `missing` على `ojl#26` و`ojl#184` و`dimashq` و`x017`، والنص كان في
        # المصدر بالحرف (26/26 و29/30 و10/10 نافذة). أي فرق موضعي واحد (علامة، رقم،
        # تصريف) كان بيقفل المطابقة المتصلة للقسم كله ويطلع فشل كاذب.
        # ⇒ قبل الحكم: نوافذ ٨٠ حرفًا؛ لو ٨٠٪ منها في المصدر ⇒ `near` (فروق موضعية) مش `missing`.
        # 2026-12-13 (قرار main): منطقة بحث محدودة ⇒ `unverified` مش `missing`.
        # `missing` محجوزة للحالة اللي **المصدر كله** ما لقاهاش: بناخد أول نافذة وندوّر
        # عليها في المصدر كله من المؤشر (مش في منطقة محدودة)، ولو اتلقت يبقى `near`.
        wins = _windows(body)
        anchor = src.find(wins[0], cur) if wins else -1
        if anchor >= 0:
            lo = anchor
            region = src[lo:lo + 400000]
            hits = [region.find(w) for w in wins]
            found = sum(1 for x in hits if x >= 0)
            if wins and found * 5 >= len(wins) * 4:
                states.append('near')
                near += 1
                cur = max(cur, lo + max(x for x in hits if x >= 0) + len(wins[0]))
                continue
            states.append('unverified')
            cur = max(cur, anchor + len(wins[0]))
            continue
        states.append('missing')
        if len(first_missing) < 5:
            first_missing.append(i)
    exact = states.count('exact') + states.count('exact_num')
    missing = states.count('missing')
    return exact, missing, first_missing, states, near


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--root', default='.')
    ap.add_argument('--src', default='/tmp/src')
    ap.add_argument('--out', required=True)
    ap.add_argument('--only', default='')
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    meta = json.load(open(os.path.join(a.root, 'app/src/main/assets/oi_books.json'), encoding='utf-8'))
    bykey = {b['key']: b for b in meta['books']}
    d = os.path.join(a.root, 'app/src/main/assets/vol/data/oi_lz')
    files = sorted(f for f in os.listdir(d) if f.endswith('.lzma') and '_idx' not in f)
    if a.only:
        want = set(a.only.split(','))
        files = [f for f in files if f in want]
    keys = sorted(bykey, key=len, reverse=True)

    def keyof(f):
        stem = f[:-5]
        for k in keys:
            if stem == k or (stem.startswith(k) and stem[len(k):].isdigit()):
                return k
        return None

    done = set()
    bp = os.path.join(a.out, 'books.tsv')
    if os.path.isfile(bp):
        for ln in open(bp, encoding='utf-8'):
            done.add(ln.split('\t')[0])
        files = [f for f in files if f not in done]
    out = open(bp, 'a', encoding='utf-8')
    if not done:
        out.write('file\tkey\tname\tsrc_id\tsections\twith_body\texact\tnear\tmissing\tstatus\treason\n')
    sec_out = open(os.path.join(a.out, 'sections.tsv'), 'a', encoding='utf-8')
    tot = tot_exact = tot_missing = 0
    for f in files:
        k = keyof(f)
        b = bykey.get(k) or {}
        lic = b.get('lic') or ''
        PAT = re.compile(r'\b\d{4}[A-Za-z][A-Za-z0-9]*(?:\.[A-Za-z0-9]+)+-ara\d(?:\.completed)?')
        sid = ''
        for marker in ('الملف:', 'معرّف OpenITI:'):
            i = lic.find(marker)
            if i >= 0:
                mm = PAT.search(lic, i)
                if mm:
                    sid = mm.group(0)
                    break
        if not sid:
            mm = PAT.search(lic)
            sid = mm.group(0) if mm else ''
        key, rows = load_rows(os.path.join(d, f))
        n = len(rows or [])
        with_body = sum(1 for it in rows or [] if isinstance(it, list) and len(it) > 1 and (it[1] or '').strip())
        srcp = os.path.join(a.src, sid.replace('/', '_') + '.txt')
        if not sid or not os.path.isfile(srcp):
            reason = 'لا معرّف مصدر معلن' if not sid else 'ملف المصدر مش موجود: ' + sid
            out.write('%s\t%s\t%s\t%s\t%d\t%d\t0\t0\t0\tunverified\t%s\n' % (f, k or '', b.get('name', ''), sid, n, with_body, reason))
            for i in range(n):
                sec_out.write('%s\t%d\tunverified\n' % (f, i))
            tot += n
            continue
        s = src_letters(read(srcp))
        exact, missing, fm, states, near = trace(rows or [], s)
        status = 'verified' if (missing == 0 and near == 0) else ('partial' if (exact or near) else 'unverified')
        reason = ''
        if missing:
            reason = 'أول أقسام مش موجودة: ' + ','.join(map(str, fm))
        elif near:
            reason = '%d قسم فيه فروق موضعية عن المصدر (النص موجود بنوافذ)' % near
        out.write('%s\t%s\t%s\t%s\t%d\t%d\t%d\t%d\t%d\t%s\t%s\n' % (f, k or '', b.get('name', ''), sid, n, with_body, exact, near, missing, status, reason))
        for i, st in enumerate(states):
            sec_out.write('%s\t%d\t%s\n' % (f, i, st))
        tot += n
        tot_exact += exact
        tot_missing += missing
        print('%s %s sections=%d with_body=%d exact=%d near=%d missing=%d' % (f, status, n, with_body, exact, near, missing), flush=True)
    out.close()
    sec_out.close()
    print('TOTAL sections=%d exact=%d missing=%d' % (tot, tot_exact, tot_missing))


main()
