# -*- coding: utf-8 -*-
"""يستعيد النص الساقط في mustalah.js من المصدر b044_mustalah_v7 — بلا مساس بأي إدخال سليم.

القاعدة: لكل إدخال، أطول بادئة مشتركة بين النص المسلَّم ونص المصدر. لو النص المسلَّم بادئة
حقيقية (>= 95% من طوله)، النص الجديد = المسلَّم + بقية المصدر. مفيش حرف من المسلَّم بيتشال.
الأمر: python3 restore_mustalah.py  ⇒ /tmp/mustalah_fixed.js + /tmp/mustalah_restore.csv
"""
import json, re, csv, hashlib, sys

SHIPPED = '/tmp/packtree/data/mustalah.js'
SOURCE = 'b044_mustalah_v7-ef9ce193.js'
OUT = '/tmp/mustalah_fixed.js'
CSVOUT = '/tmp/mustalah_restore.csv'
TASH = re.compile('[\u064B-\u0652\u0670\u0640]')
ARAB = re.compile('[\u0621-\u064A]')


def words(t):
    return sum(1 for x in TASH.sub('', t or '').split() if ARAB.search(x))


def load(p):
    s = open(p, encoding='utf-8').read()
    return s[:s.index('[')], s[s.index('['):s.rindex(']') + 1], s[s.rindex(']') + 1:]


head, body, tail = load(SHIPPED)
S = json.loads(body)
V = json.loads(load(SOURCE)[1])
assert len(S) == len(V), (len(S), len(V))

rows = []
restored = 0
kept = 0
bad = []
for i, (a, b) in enumerate(zip(S, V)):
    sm, vm = a.get('m', ''), b.get('m', '')
    if sm == vm:
        kept += 1
        rows.append((i + 1, a.get('t', ''), 'identical', 0, words(sm)))
        continue
    # longest common prefix on the raw bytes
    n = min(len(sm), len(vm))
    k = 0
    while k < n and sm[k] == vm[k]:
        k += 1
    if k < 0.95 * len(sm):
        bad.append((i + 1, a.get('t', ''), k, len(sm), len(vm)))
        rows.append((i + 1, a.get('t', ''), 'NOT_A_PREFIX', len(vm) - k, words(sm)))
        continue
    a['m'] = sm + vm[k:]
    restored += 1
    rows.append((i + 1, a.get('t', ''), 'restored', len(vm) - k, words(a['m'])))

out = head + json.dumps(S, ensure_ascii=False) + tail
open(OUT, 'w', encoding='utf-8').write(out)

# ---- verification ----
S2 = json.loads(load(OUT)[1])
same_untouched = sum(1 for i in range(len(S)) if rows[i][2] == 'identical' and S2[i] == S[i])
prefix_ok = 0
word_ok = 0
for i, (a, b) in enumerate(zip(S2, V)):
    if rows[i][2] == 'restored':
        orig = json.loads(body)[i]['m']
        if a['m'].startswith(orig):
            prefix_ok += 1
        if words(a['m']) == words(b['m']):
            word_ok += 1
tot = sum(words(e['m']) for e in S2)
src_tot = sum(words(e['m']) for e in V)
with open(CSVOUT, 'w', encoding='utf-8', newline='') as f:
    w = csv.writer(f)
    w.writerow(['entry', 'title', 'action', 'chars_restored', 'words_after'])
    w.writerows(rows)
print('entries', len(S2), '| identical', kept, '| restored', restored, '| not-a-prefix', len(bad))
print('untouched entries still byte-identical:', same_untouched, '/', kept)
print('restored entries keep every shipped char as a prefix:', prefix_ok, '/', restored)
print('restored entries now match the source word count:', word_ok, '/', restored)
print('total words', tot, '| source total', src_tot, '| equal:', tot == src_tot)
print('bytes', len(out.encode()), '| md5', hashlib.md5(out.encode()).hexdigest())
if bad:
    print('NOT A PREFIX:', bad[:10])
PY_END = None
