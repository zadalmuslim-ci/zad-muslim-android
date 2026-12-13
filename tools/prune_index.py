"""يمسح من `corpus/oi_index.js` أي مفتاح مالوش صف كتالوج ولا ملف متن.

السبب: `integrate` بيضيف/يحدّث مدخلات الكتب اللي اتبنت، بس مابيشيلش مدخل قديم لكتاب
اتشال من الكتالوج — فيفضل الفهرس بيوعد بكتاب مش موجود.

  python3 tools/prune_index.py [--tree DIR] [--apply]

بلا `--apply` بيطبع اللي هيتشال بس.
"""
import io, json, os, re, sys

TREE = '/tmp/zad'
APPLY = '--apply' in sys.argv
for i, a in enumerate(sys.argv):
    if a == '--tree' and i + 1 < len(sys.argv):
        TREE = sys.argv[i + 1]

assets = os.path.join(TREE, 'app/src/main/assets')
oi = os.path.join(assets, 'vol/data/oi_lz')
idx_p = os.path.join(TREE, 'corpus/oi_index.js')

books = {b.get('key') for b in json.load(io.open(os.path.join(assets, 'oi_books.json'), encoding='utf-8'))['books']}
disk = set()
for f in os.listdir(oi):
    if not f.endswith('.lzma'):
        continue
    if f.endswith('_idx.lzma'):
        disk.add(f[:-9])
        continue
    m = re.match(r'^(.*?)(\d{2})\.lzma$', f)
    disk.add(m.group(1) if m else f[:-5])

s = io.open(idx_p, encoding='utf-8').read()
c = s.index('DB.oiIdx=') + len('DB.oiIdx=')
idx = json.loads(s[c:s.rindex('}') + 1])
tail = s[s.rindex('}') + 1:]

stale = sorted(k for k in idx if k not in books and k not in disk)
print('index keys %d | books %d | files %d | مدخلات بلا صف وبلا ملف: %d' % (len(idx), len(books), len(disk), len(stale)))
for k in stale:
    print('  STALE', k)
if APPLY and stale:
    for k in stale:
        idx.pop(k, None)
    io.open(idx_p, 'w', encoding='utf-8').write(s[:c] + json.dumps(idx, ensure_ascii=False, separators=(', ', ': ')) + tail)
    print('اتمسح %d مدخل' % len(stale))
