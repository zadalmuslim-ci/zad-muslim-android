import os, re
os.chdir('/tmp/zad')
rows = [l.rstrip('\n').split('\t') for l in open('tools/feature_registry.tsv', encoding='utf-8')
        if not l.startswith('#') and l.strip()]
un = [(r[1], r[4]) for r in rows if len(r) >= 5 and r[4] in ('unavailable', 'missing')]
files = []
for dp, dn, fn in os.walk('app/src/main/java'):
    for f in fn:
        if f.endswith('.kt'):
            files.append(os.path.join(dp, f))
texts = {f: open(f, encoding='utf-8', errors='replace').read() for f in files}


def sd(code):
    for f, t in texts.items():
        m = re.search(r'ScreenDef\(\s*"%s"' % re.escape(code), t)
        if m:
            return '%s:%d' % (os.path.relpath(f), t[:m.start()].count('\n') + 1)
    return None


hit = [(c, st, sd(c)) for c, st in un]
found = [h for h in hit if h[2]]
print('unavailable/missing total', len(hit), 'with ScreenDef anywhere', len(found))
for h in found[:15]:
    print(' ', h)
with open('/downloads/REGISTRY_UNAVAILABLE_CHECK.tsv', 'w', encoding='utf-8') as f:
    f.write('code\tstate\tscreendef\tverdict\n')
    for c, st, s in sorted(hit):
        f.write('\t'.join([c, st, s or 'none',
                           'screen exists' if s else 'no ScreenDef in any kt file']) + '\n')
