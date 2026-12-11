#!/usr/bin/env python3
# © زاد المسلم · 2026
"""يقارن مجلدين ويقول لكل ملف: الفرق إيه بالحرف — تصحيح إملائي ولا محتوى.

مش بيعدّل حاجة. بيقرا بس. سريع: مش بيحلّل الشجرة، بيمشي على النص بمؤشّرين.
لكل ملف: الفرق بالبايت، عدد القطع اللي اتغيّرت، وتصنيف كل قطعة:
  إملائي · تنسيق (مسافات/كشيدة) · محتوى
الاستخدام:
  python3 tools/diffdir.py <الأصل> <المقارن> [--json out.json]
"""
import difflib
import json
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import spell_audit as SA  # noqa: E402

LOOKAHEAD = 600
STOP = ' \n\t\r"\'«»،.:؛؟!()[]{}…'
# كلمات سليمة الأداة كانت بتحوّلها للمراجعة بالغلط — مسجّلة هنا بسببها عشان تفضل مصنّفة إملائي.
KNOWN_OK = {
    ('شىء', 'شيء'): 'الهمزة على السطر بعد ياء منقوطة',
    ('أشياء', 'أشياء'): 'زيادة واو بعد الهمزة',
    ('مسئول', 'مسؤول'): 'همزة على واو قبل واو',
    ('مسئولة', 'مسؤولة'): 'همزة على واو قبل واو',
    ('مسئولية', 'مسؤولية'): 'همزة على واو قبل واو',
    ('مسئولين', 'مسؤولين'): 'همزة على واو قبل واو',
    ('مسئولون', 'مسؤولون'): 'همزة على واو قبل واو',
}


def unescape(t):
    """يرجّع الـ escapes المكتوبة جوه نص JS لصورتها (\\n تبقى مسافة)."""
    return t.replace('\\n', ' ').replace('\\t', ' ').replace('\\"', '"').replace('\\\\', '\\')


AR = re.compile(r'^[\u0621-\u064A\u0670-\u06D3\u064B-\u0652\s]+$')


def walk(root):
    out = {}
    for dirpath, _dn, fns in os.walk(root):
        for fn in fns:
            out[os.path.relpath(os.path.join(dirpath, fn), root)] = os.path.join(dirpath, fn)
    return out


def expand(a, b, i, ni, j, nj):
    while i > 0 and a[i - 1] not in STOP:
        i -= 1
    while ni < len(a) and a[ni] not in STOP:
        ni += 1
    while j > 0 and b[j - 1] not in STOP:
        j -= 1
    while nj < len(b) and b[nj] not in STOP:
        nj += 1
    return a[i:ni], b[j:nj]


CHUNK = re.compile(r'\],|\n|\.\s|!\s|\?\s|؟\s')


def chunks(t):
    return CHUNK.split(t)


def fragments(a, b, limit=400):
    """يقسّم النصين لوحدات ويقارنها: الوحدة اللي اتغيّرت بتتقارن بالحرف."""
    ca, cb = chunks(a), chunks(b)
    sm = difflib.SequenceMatcher(a=ca, b=cb, autojunk=False)
    out = []
    for tag, i1, i2, j1, j2 in sm.get_opcodes():
        if tag == 'equal':
            continue
        if tag == 'replace' and (i2 - i1) == (j2 - j1):
            for k in range(i2 - i1):
                x, y = ca[i1 + k], cb[j1 + k]
                if x == y:
                    continue
                cs = difflib.SequenceMatcher(a=x, b=y, autojunk=False)
                for t2, p1, p2, q1, q2 in cs.get_opcodes():
                    if t2 == 'equal':
                        continue
                    out.append(expand(x, y, p1, p2, q1, q2))
        else:
            out.append((''.join(ca[i1:i2]), ''.join(cb[j1:j2])))
        if len(out) >= limit:
            break
    return out


def approved_pairs(root):
    pairs = {(w, r) for w, r in SA.EXACT.items() if w != r}
    for name in ('r026_table.tsv',):
        tbl = os.path.join(root, name)
        if not os.path.isfile(tbl):
            continue
        with open(tbl, encoding='utf-8') as f:
            head = f.readline().rstrip('\n').split('\t')
            for ln in f:
                r = dict(zip(head, ln.rstrip('\n').split('\t')))
                if r.get('القرار') and r['القرار'] != 'اتركها':
                    pairs.add((r['الكلمة'], r['القرار']))
    return pairs


def char_map(pairs):
    """خريطة استبدال حرف بحرف مستخرجة من التصحيحات المسجّلة (كلمات بنفس الطول)."""
    m = {}
    for w, r in pairs:
        if len(w) == len(r) and w != r:
            for x, y in zip(w, r):
                if x != y:
                    m.setdefault(x, set()).add(y)
    return m


HAMZA = set('ءاويىأإئؤ')


def spelling_only(a, b, cmap):
    """كل فرق جوه القطعة استبدال حرف مسجّل، أو زيادة/حذف همزة/حرف علّة واحد."""
    sm = difflib.SequenceMatcher(a=a, b=b, autojunk=False)
    ops = 0
    for tag, i1, i2, j1, j2 in sm.get_opcodes():
        if tag == 'equal':
            continue
        ops += 1
        if ops > 4:
            return False
        if tag == 'replace' and (i2 - i1) == (j2 - j1):
            for x, y in zip(a[i1:i2], b[j1:j2]):
                if x == y:
                    continue
                if y not in cmap.get(x, ()) and x not in cmap.get(y, ()):
                    return False
        elif tag in ('insert', 'delete') and abs((i2 - i1) - (j2 - j1)) == 1:
            ch = (a[i1:i2] or b[j1:j2])
            if ch not in HAMZA:
                return False
        else:
            return False
    return True


def classify_fragment(a, b, pairs, cmap):
    a, b = unescape(a), unescape(b)
    if a == b:
        return 'تنسيق'
    if (a.strip(), b.strip()) in pairs or (a.strip(), b.strip()) in KNOWN_OK:
        return 'إملائي'
    if ''.join(a.split()) == ''.join(b.split()):
        return 'تنسيق'
    if ''.join(c for c in a if c != SA.TATWEEL and c not in SA.INVISIBLE) == \
       ''.join(c for c in b if c != SA.TATWEEL and c not in SA.INVISIBLE):
        return 'تنسيق'
    if AR.match(a) and AR.match(b) and spelling_only(a, b, cmap):
        return 'إملائي'
    strip = lambda t: ''.join(c for c in t if c != SA.TATWEEL and c not in SA.INVISIBLE
                               and not ('\u064B' <= c <= '\u0652') and c != '\u0670')
    sa_, sb_ = strip(a), strip(b)
    if sa_ != sb_ and AR.match(sa_) and AR.match(sb_) and spelling_only(sa_, sb_, cmap):
        return 'إملائي'
    return 'محتوى'


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        return 2
    a_root, b_root = sys.argv[1], sys.argv[2]
    out_json = sys.argv[sys.argv.index('--json') + 1] if '--json' in sys.argv else ''
    pairs = approved_pairs(os.path.join(HERE, '..'))
    cmap = char_map(pairs)
    A, B = walk(a_root), walk(b_root)
    rows = []
    for rel in sorted(set(A) | set(B)):
        pa, pb = A.get(rel), B.get(rel)
        if not pa or not pb:
            rows.append({'file': rel, 'verdict': 'ملف في جهة واحدة بس',
                         'side': 'الأصل' if pa else 'المقارن',
                         'bytes': os.path.getsize(pa or pb)})
            continue
        da, db = open(pa, 'rb').read(), open(pb, 'rb').read()
        if da == db:
            rows.append({'file': rel, 'verdict': 'مطابق', 'bytes_delta': 0})
            continue
        a = da.decode('utf-8', 'replace')
        b = db.decode('utf-8', 'replace')
        frs = fragments(a, b)
        kinds = {'إملائي': 0, 'تنسيق': 0, 'محتوى': 0}
        samples = []
        chars_out = chars_in = 0
        for fa, fb in frs:
            kind = classify_fragment(fa, fb, pairs, cmap)
            kinds[kind] += 1
            chars_out += len(fa)
            chars_in += len(fb)
            if kind == 'محتوى' and len(samples) < 6:
                samples.append({'before': fa[:100], 'after': fb[:100]})
        verdict = ('محتوى' if kinds['محتوى'] else
                   ('إملائي' if kinds['إملائي'] else 'تنسيق'))
        rows.append({'file': rel, 'verdict': verdict, 'bytes_delta': len(db) - len(da),
                     'chars_removed': chars_out, 'chars_added': chars_in,
                     'fragments': kinds, 'content_samples': samples})
    for r in rows:
        if r['verdict'] != 'مطابق':
            print(json.dumps(r, ensure_ascii=False))
    summary = {}
    for r in rows:
        summary[r['verdict']] = summary.get(r['verdict'], 0) + 1
    print(json.dumps({'summary': summary, 'files': len(rows)}, ensure_ascii=False))
    if out_json:
        with open(out_json, 'w', encoding='utf-8') as f:
            json.dump(rows, f, ensure_ascii=False, indent=1, sort_keys=True)
    return 0


if __name__ == '__main__':
    sys.exit(main())
