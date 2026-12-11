"""Full size breakdown of a built APK: where the bytes actually are.

Usage: python3 tools/apk_breakdown.py <apk> [--top N]
Prints: total bytes, code vs assets vs resources, per-assets-subdir bytes, every entry > 1 MiB,
and the duplicate-byte report (same sha256 under two paths) with the paths.
"""
import collections
import hashlib
import os
import sys
import zipfile

apk = sys.argv[1]
top_n = 20
if '--top' in sys.argv:
    top_n = int(sys.argv[sys.argv.index('--top') + 1])

size = os.path.getsize(apk)
z = zipfile.ZipFile(apk)
infos = z.infolist()
print('APK', apk)
print('APK_BYTES', size, 'MiB', round(size / 1048576.0, 2))
print('ENTRIES', len(infos))


def bucket(name):
    if name.startswith('assets/'):
        return 'assets'
    if name.endswith('.dex') or name.startswith('lib/') or name.startswith('kotlin/'):
        return 'code'
    if name.startswith('res/') or name == 'resources.arsc':
        return 'resources'
    if name.startswith('META-INF/'):
        return 'meta'
    return 'other'


by = collections.Counter()
for i in infos:
    by[bucket(i.filename)] += i.compress_size
print('\n-- buckets (compressed bytes in the APK) --')
for k, v in by.most_common():
    print('%-10s %12d  %8.2f MiB  %5.1f%%' % (k, v, v / 1048576.0, 100.0 * v / size))
print('sum(buckets)', sum(by.values()), '(APK also holds the central directory)')

print('\n-- assets/ by top subdirectory --')
sub = collections.Counter()
for i in infos:
    if not i.filename.startswith('assets/'):
        continue
    parts = i.filename.split('/')
    key = '/'.join(parts[:3]) if len(parts) > 3 else '/'.join(parts[:2])
    sub[key] += i.compress_size
for k, v in sub.most_common(25):
    print('%-45s %12d  %8.2f MiB' % (k, v, v / 1048576.0))

print('\n-- every entry > 1 MiB (compressed), largest first --')
big = sorted(((i.compress_size, i.file_size, i.filename) for i in infos), reverse=True)
shown = 0
for c, raw, n in big:
    if c < 1048576:
        break
    print('%9.2f MiB comp  %9.2f MiB raw  %s' % (c / 1048576.0, raw / 1048576.0, n))
    shown += 1
print('entries over 1 MiB:', shown)

print('\n-- duplicate content (same sha256, different paths) --')
hashes = collections.defaultdict(list)
for i in infos:
    if i.is_dir() or i.file_size < 100000:
        continue
    h = hashlib.sha256(z.read(i.filename)).hexdigest()
    hashes[h].append((i.filename, i.file_size, i.compress_size))
dups = {h: v for h, v in hashes.items() if len(v) > 1}
waste = 0
for h, v in sorted(dups.items(), key=lambda kv: -sum(x[2] for x in kv[1][1:])):
    extra = sum(x[2] for x in v[1:])
    waste += extra
    print('sha', h[:12], 'x%d' % len(v), 'wasted_comp', extra)
    for n, raw, comp in v:
        print('    %9.2f MiB raw %9.2f MiB comp  %s' % (raw / 1048576.0, comp / 1048576.0, n))
print('DUPLICATE_GROUPS', len(dups), 'WASTED_COMPRESSED_BYTES', waste)
