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


SPLITS = os.path.join(ROOT, 'tools/OI_SPLIT_KEYS.tsv')
def load_splits():
    """مفاتيح اتقسمت عندنا من مصدر مجلد واحد — القياس عليها مجموع الأجزاء (CLENGTH = الكتاب كله)."""
    out = set()
    if os.path.exists(SPLITS):
        for line in open(SPLITS, encoding='utf-8'):
            if line.startswith('#') or not line.strip(): continue
            out.add(line.split('\t')[0].strip())
    return out


def load_ref():
    out = {}
    for line in open(REF, encoding='utf-8'):
        if line.startswith('#') or line.startswith('key\t') or not line.strip(): continue
        p = line.rstrip('\n').split('\t')
        if len(p) >= 2 and p[1].strip().isdigit(): out[p[0]] = int(p[1])
    return out
def key_parts(d, k):
    """كل أجزاء الكتاب <key><NN>.lzma — بنعدّها عشان تبان، مش عشان نقيس عليها.

    2026-12-13: `dimashq` اتقسم جزءين (10.3 ميجا > سقف مدخل الحزمة). القياس اللي تحت على الجزء
    الأول بس، لأن `OI_CLENGTH.tsv` مقيس على **الجزء الأول** من مصدر OpenITI: لـ`ibnqybadai`
    (٤ أجزاء: 1,473,582 + 415,179 + 398,804 + 306,846 حرف) الـCLENGTH = 1,184,978، وده 1.24×
    الجزء الأول بالظبط. مجموع الأجزاء على الـCLENGTH بيطلع 2.19 وده مش عطل — دي كتب متعددة
    الأجزاء. فالقياس على الجزء الأول، وعدد الأجزاء بيتطبع في السطر عشان محدش يحسبه تغطية كاملة.
    """
    out = []
    for name in sorted(os.listdir(d)):
        if not name.endswith('.lzma') or name.endswith('_idx.lzma'):
            continue
        stem = name[:-len('.lzma')]
        if len(stem) > 2 and stem[-2:].isdigit() and stem[:-2] == k:
            out.append(os.path.join(d, name))
    return out


def run(d=D, ref=None):
    ref = load_ref() if ref is None else ref
    splits = load_splits()
    bad, checked, multi = [], 0, {}
    for k, cl in ref.items():
        ps = key_parts(d, k)
        if not ps: continue
        checked += 1
        if len(ps) > 1: multi[k] = len(ps)
        measured = sum(letters(p) for p in ps) if k in splits else letters(ps[0])
        ratio = measured / cl
        if not (LO <= ratio <= HI): bad.append((k, round(ratio, 3), cl))
    return checked, bad, multi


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
        checked, bad, _multi = run(d=tmp, ref={k: load_ref()[k]})
        print('CANARY: جزء مقطوع (%s) ⇒ checked=%d bad=%d %s' % (k, checked, len(bad), bad))
        shutil.rmtree(tmp)
        return 0 if bad else 1
    checked, bad, multi = run()
    print('G-RATIO checked=%d band=%.2f..%.2f bad=%d multi_part_on_vol1=%d %s' % (checked, LO, HI, len(bad), len(multi), multi or '—'))
    for b in bad[:10]: print('  FAIL', b)
    if checked == 0: print('MISSING — صفر جزء مقيس'); return 2
    print('PASS' if not bad else 'FAIL')
    return 0 if not bad else 1
if __name__ == '__main__':
    sys.exit(main())
