"""يشيل ماركرات الخط الآلي من أول العناوين المعروضة في `corpus/oi_index.js`.

  python3 tools/clean_titles.py [--tree DIR] [--apply]

بيشيل بس الماركر من **أول** العنوان (`AUTO ` · `EDITOR|` · `CHECK:` …) — بقية العنوان ما تتلمسش.
بلا `--apply` بيطبع اللي هيتغيّر بس.
"""
import io, json, os, re, sys

TREE = '/tmp/zad'
APPLY = '--apply' in sys.argv
for i, a in enumerate(sys.argv):
    if a == '--tree' and i + 1 < len(sys.argv):
        TREE = sys.argv[i + 1]

MARK = re.compile(r'^\s*(AUTO|EDITOR|CHECK)\s*[|\]:\-]?\s*')
idx_p = os.path.join(TREE, 'corpus/oi_index.js')

s = io.open(idx_p, encoding='utf-8').read()
c = s.index('DB.oiIdx=') + len('DB.oiIdx=')
idx = json.loads(s[c:s.rindex('}') + 1])
tail = s[s.rindex('}') + 1:]

changed = 0
books = set()
for k, vols in idx.items():
    for v in (vols or []):
        secs = v.get('secs') or []
        for i, t in enumerate(secs):
            if isinstance(t, str) and MARK.match(t):
                new = MARK.sub('', t, count=1).strip()
                print('  %-12s %s  ->  %s' % (k, t[:40], new[:40] or '(فاضي)'))
                secs[i] = new
                changed += 1
                books.add(k)
print('عناوين هتتنضف: %d في %d كتابًا' % (changed, len(books)))
if APPLY and changed:
    io.open(idx_p, 'w', encoding='utf-8').write(
        s[:c] + json.dumps(idx, ensure_ascii=False, separators=(', ', ': ')) + tail)
    print('اتنضف %d عنوان' % changed)
