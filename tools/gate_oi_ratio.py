#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G340 — G340 — G-RATIO — طول متن كل كتاب مقابل CLENGTH المرجعي.
السبب الجذري اللي البوابة دي بتمنعه: قواعد التحويل كانت بتشيل نص بصمت (علامة صفحة بعدها كلام،
ترويسة ببليوغرافية بتاكل المتن)، والكتاب كان بيتشحن ناقص من غير ما حد يشوف.
  python3 tools/gate_oi_ratio.py            # PASS/FAIL
  python3 tools/gate_oi_ratio.py --selftest # كاناري: جزء مقطوع ⇒ FAIL
المدى المقبول 1.05–1.60 (المقيس على 277 كتابًا: وسيط 1.25).
صفر مدخلات = MISSING مش PASS.
"""
import argparse, json, lzma, os, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
D = os.path.join(ROOT, 'app/src/main/assets/vol/data/oi_lz')
REF = os.path.join(ROOT, 'tools/OI_CLENGTH.tsv')
LO, HI = 1.05, 1.60
def letters(path):
    r = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
    i = r.find('[[')
    arr = json.loads(r[i:r.rindex(']') + 1])
    return sum(len(x[0]) + len(x[1]) for x in arr)
def idx_secs(path):
    r = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
    return len(json.loads(r[r.index('"]=[') + 2:r.rindex(']') + 1])[0]['secs'])


def load_ref():
    out = {}
    for line in open(REF, encoding='utf-8'):
        if line.startswith('#') or line.startswith('key\t') or not line.strip(): continue
        p = line.rstrip('\n').split('\t')
        if len(p) >= 2 and p[1].strip().isdigit(): out[p[0]] = int(p[1])
    return out
def run(d=D, ref=None):
    ref = load_ref() if ref is None else ref
    bad, checked = [], 0
    for k, cl in ref.items():
        p = os.path.join(d, k + '01.lzma')
        if not os.path.exists(p): continue
        checked += 1
        ratio = letters(p) / cl
        if not (LO <= ratio <= HI): bad.append((k, round(ratio, 3), cl))
    return checked, bad


def main():
    ap = argparse.ArgumentParser(); ap.add_argument('--selftest', action='store_true'); a = ap.parse_args()
    if a.selftest:
        import tempfile, shutil
        tmp = tempfile.mkdtemp(); k = sorted(load_ref())[0]
        src = os.path.join(D, k + '01.lzma')
        r = lzma.decompress(open(src, 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
        i = r.find('[['); arr = json.loads(r[i:r.rindex(']') + 1])
        cut = arr[: max(1, len(arr) // 3)]                      # نزرع الغلطة: نقلّم الكتاب لتلت
        blob = (r[:i] + json.dumps(cut, ensure_ascii=False) + ';').encode('utf-8')
        open(os.path.join(tmp, k + '01.lzma'), 'wb').write(
            lzma.compress(blob, format=lzma.FORMAT_ALONE, filters=[{'id': lzma.FILTER_LZMA1, 'preset': 6, 'dict_size': 1 << 23}]))
        checked, bad = run(d=tmp, ref={k: load_ref()[k]})
        print('CANARY: جزء مقطوع (%s) ⇒ checked=%d bad=%d %s' % (k, checked, len(bad), bad))
        shutil.rmtree(tmp)
        return 0 if bad else 1
    checked, bad = run()
    print('G-RATIO checked=%d band=%s..%s bad=%d' % (checked, LO, HI, len(bad)))
    for b in bad[:10]: print('  FAIL', b)
    if checked == 0: print('MISSING — صفر جزء مقيس'); return 2
    print('PASS' if not bad else 'FAIL')
    return 0 if not bad else 1
if __name__ == '__main__':
    sys.exit(main())
