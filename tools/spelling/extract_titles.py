#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Model-assisted heading extraction for books whose text carries no titles (okc, oke).

The model only *selects* a row and *copies* a phrase from it. Every proposed heading is then checked
to be a literal prefix of that row's own text; anything that is not an exact substring is dropped.
"""
import json, re, sys, time, os
sys.path.insert(0, '/downloads/zad_spell')
import gen_candidates as G
import llm

TREE = os.environ.get('ZAD_TREE', '.')
SRC = os.path.join(TREE, 'app/src/main/assets/vol/data/oi_lz')
PROP = os.path.join(TREE, 'tools/spelling/oi_index_proposal.json')
SYS = ("تقرأ صفوفًا مرقّمة من كتاب تراثي مطبوع. حدّد الصفوف التي تبدأ موضوعًا/بابًا/فصلًا جديدًا فقط. "
       "العنوان لازم يكون منسوخًا حرفيًا من بداية نص الصف نفسه، بأول ٢ إلى ٨ كلمات كما هي، بلا زيادة ولا تأليف. "
       "أعد JSON فقط: [{\"row\":رقم,\"title\":\"نص حرفي من بداية الصف\"}] — و[] لو مفيش عناوين.")
BATCH = 80


def ask(rows, base):
    lines = []
    for n, r in enumerate(rows):
        txt = (r[1] if len(r) > 1 else '').strip().replace('\n', ' ')[:130]
        lines.append('%d) %s' % (base + n, txt))
    user = 'الصفوف:\n' + '\n'.join(lines) + '\n\nأعد JSON فقط.'
    txt, prov, el = llm.call(SYS, user, max_tokens=1200, timeout=120)
    if not txt:
        return [], prov
    a, b = txt.find('['), txt.rfind(']')
    if a < 0:
        return [], prov
    try:
        return json.loads(txt[a:b + 1]), prov
    except Exception:
        return [], prov


def main():
    key = sys.argv[1]
    path = '%s/%s01.lzma' % (SRC, key)
    rows = G.read_oi(path)
    secs = [''] * len(rows)
    found = dropped = 0
    STATE = os.path.join(TREE, 'tools/spelling/oi_titles_state.json')
    state = json.load(open(STATE, encoding='utf-8')) if os.path.exists(STATE) else {}
    start = state.get(key, 0)
    if start:
        prop0 = json.load(open(PROP, encoding='utf-8')) if os.path.exists(PROP) else {}
        old = prop0.get(key) or [{}]
        old = (old[0].get('secs') or [])
        if len(old) == len(rows):
            secs = list(old)
            found = sum(1 for x in secs if x.strip())
        print('resume %s from row %d (%d headings already)' % (key, start, found), flush=True)
    for base in range(start, len(rows), BATCH):
        chunk = rows[base:base + BATCH]
        got, prov = ask(chunk, base)
        for o in got:
            try:
                i = int(o.get('row'))
                t = str(o.get('title') or '').strip()
            except Exception:
                continue
            if not (base <= i < base + len(chunk)) or not t:
                dropped += 1
                continue
            body = (rows[i][1] if len(rows[i]) > 1 else '').strip()
            head = body[:200]
            if t not in head:
                dropped += 1
                continue
            pos = head.find(t)
            if pos > 3:
                dropped += 1
                continue
            secs[i] = t
            found += 1
        prop = json.load(open(PROP, encoding='utf-8')) if os.path.exists(PROP) else {}
        prop[key] = [{'id': 1, 'secs': secs}]
        json.dump(prop, open(PROP, 'w', encoding='utf-8'), ensure_ascii=False)
        state = json.load(open(STATE, encoding='utf-8')) if os.path.exists(STATE) else {}
        state[key] = min(base + BATCH, len(rows))
        json.dump(state, open(STATE, 'w', encoding='utf-8'))
        print('%s rows %d-%d -> %d headings (dropped %d) via %s' % (key, base, base + len(chunk) - 1, found, dropped, prov), flush=True)
    prop = json.load(open(PROP, encoding='utf-8'))
    prop[key] = [{'id': 1, 'secs': secs}]
    json.dump(prop, open(PROP, 'w', encoding='utf-8'), ensure_ascii=False)
    print('TOTAL %s: headings=%d dropped=%d rows=%d' % (key, found, dropped, len(rows)))


if __name__ == '__main__':
    main()
