#!/usr/bin/env python3
# © زاد المسلم · 2026
"""يولّد tools/CONTENT_BACKLOG.tsv من الحقيقة الحالية — نفس أعمدة وقيم G111.

المخزون = المفاتيح المولّدة (`GenEntry`) اللي مش معروضة للمستخدم: مالهاش `ScreenDef`/`SpecRegistry`،
ولا سطور في `screens_snap.json`، ولا مسار في `LegacyRoutes` بيوصل لشاشة معروفة.
اللي بقى له محتوى بيتشال من السجل تلقائيًا — عشان الملف ما يبقاش بايت.
"""
import glob, json, os, re, sys

def rd(p):
    try:
        return open(p, encoding='utf-8').read()
    except Exception:
        return ''

def compute(root):
    import importlib.util
    spec = importlib.util.spec_from_file_location('gates', os.path.join(root, 'tools', 'gates.py'))
    g = importlib.util.module_from_spec(spec)
    sys.modules['gates'] = g
    spec.loader.exec_module(g)
    hand = g._screen_ids(root)
    spec_ids = set()
    for q in glob.glob(os.path.join(root, 'app', 'src', 'main', '**', '*.kt'), recursive=True):
        spec_ids |= set(re.findall(r'SpecRegistry\.of\(\s*"([A-Za-z0-9_]+)"', rd(q)))
    known = hand | spec_ids
    snap = {}
    sp = os.path.join(root, 'app', 'src', 'main', 'assets', 'screens_snap.json')
    if os.path.isfile(sp):
        try:
            snap = json.loads(rd(sp))
        except Exception:
            snap = {}
    snap_ok = set(k for k, v in snap.items()
                  if isinstance(v, dict) and [x for x in (v.get('l') or []) if str(x).strip()])
    lr = os.path.join(root, 'app', 'src', 'main', 'java', 'com', 'zadmuslim', 'app2', 'LegacyRoutes.kt')
    routes = dict(re.findall(r'"([A-Za-z0-9_]+)"\s*to\s*"([^"]+)"', rd(lr)))
    gp = os.path.join(root, 'app', 'src', 'main', 'java', 'com', 'zadmuslim', 'app2', 'Gen713.kt')
    gen = set(re.findall(r'GenEntry\("([A-Za-z0-9_]+)"', rd(gp)))
    return sorted(gen - known - snap_ok - set(routes))

def main(root):
    p = os.path.join(root, 'tools', 'CONTENT_BACKLOG.tsv')
    old = {}
    if os.path.isfile(p):
        for line in open(p, encoding='utf-8'):
            if line.startswith('#') or line.startswith('screen\t') or not line.strip():
                continue
            c = line.rstrip('\n').split('\t')
            if len(c) >= 3:
                old[c[0]] = (c[1], c[2])
    backlog = compute(root)
    with open(p, 'w', encoding='utf-8') as f:
        f.write('screen\tstate\tmissing_source\n')
        for k in backlog:
            st, src = old.get(k, ('needs_content', 'غير مسمّى'))
            f.write(f'{k}\t{st}\t{src}\n')
    print(f'CONTENT_BACKLOG: {len(backlog)} مدخل (كان {len(old)})')

if __name__ == '__main__':
    main(sys.argv[1] if len(sys.argv) > 1 else '.')
