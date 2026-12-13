#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G137 — الفهرس مطابق لأجزائه، بالـsha للأقسام المستخرجة من الجزء نفسه.
السبب الجذري: فهارس كانت بتتولد في وقت غير أجزائها (٥٧ مفتاح في ٢٠٢٦-١٢-١٣، فرق ١٦٢ بايت في admuf)،
والمستخدم يدوس على باب فيروح لمكان تاني. النسخة القديمة كانت بتتخطى بصمت (ما طلعتش نتيجة في ١١٥ ثانية).
  python3 tools/gate_idx_parts.py [--selftest]
صفر أجزاء = MISSING مش PASS.
"""
import argparse, hashlib, json, lzma, os, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
D = os.path.join(ROOT, 'app/src/main/assets/vol/data/oi_lz')
def part_secs(path):
    r = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
    i = r.find('[[')
    return [x[0] for x in json.loads(r[i:r.rindex(']') + 1])]
def idx_vols(path):
    r = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
    i = r.index('"]=[') + 3
    return json.loads(r[i:r.rindex(']') + 1])
def run(d=D):
    keys = {}
    for f in os.listdir(d):
        if f.endswith('.lzma') and not f.endswith('_idx.lzma'):
            import re
            m = re.match(r'^(.*?)(\d\d)\.lzma$', f)
            if m: keys.setdefault(m.group(1), []).append((int(m.group(2)), f))
    bad, checked = [], 0
    for k, lst in sorted(keys.items()):
        lst.sort()
        ix = os.path.join(d, k + '_idx.lzma')
        if not os.path.exists(ix): bad.append((k, 'no-idx', 0, 0)); continue
        try: vols = {e['id']: e['secs'] for e in idx_vols(ix)}
        except Exception: bad.append((k, 'idx-unparsable', 0, 0)); continue
        for v, f in lst:
            checked += 1
            a = part_secs(os.path.join(d, f))
            b = vols.get(v)
            if b is None: bad.append((k, 'vol-%d-missing' % v, len(a), 0)); continue
            ha, hb = hashlib.sha256(json.dumps(a, ensure_ascii=False).encode()).hexdigest(), hashlib.sha256(json.dumps(b, ensure_ascii=False).encode()).hexdigest()
            if ha != hb: bad.append((k, 'v%02d' % v, len(a), len(b)))
    return checked, bad
def main():
    ap = argparse.ArgumentParser(); ap.add_argument('--selftest', action='store_true'); a = ap.parse_args()
    if a.selftest:
        import tempfile
        t = tempfile.mkdtemp()
        F = [{'id': lzma.FILTER_LZMA1, 'preset': 6, 'dict_size': 1 << 23}]
        arr = [['باب ١', 'نص'], ['باب ٢', 'نص'], ['باب ٣', 'نص']]
        open(os.path.join(t, 'k01.lzma'), 'wb').write(lzma.compress(('DB.oi["k1"]=' + json.dumps(arr, ensure_ascii=False) + ';').encode(), format=lzma.FORMAT_ALONE, filters=F))
        open(os.path.join(t, 'k_idx.lzma'), 'wb').write(lzma.compress(('window.DB=window.DB||{};DB.oiIdx=DB.oiIdx||{};DB.oiIdx["k"]=[{"id": 1, "secs": ["باب ١", "باب ٢"]}];').encode(), format=lzma.FORMAT_ALONE, filters=F))
        n, bad = run(t)
        print('CANARY: فهرس ناقص قسمًا ⇒ checked=%d bad=%d %s' % (n, len(bad), bad))
        return 0 if bad else 1
    n, bad = run()
    print('G137 checked=%d bad=%d' % (n, len(bad)))
    for b in bad[:12]: print('  FAIL', b)
    if n == 0: print('MISSING — صفر جزء'); return 2
    print('PASS' if not bad else 'FAIL')
    return 0 if not bad else 1
if __name__ == '__main__':
    sys.exit(main())
