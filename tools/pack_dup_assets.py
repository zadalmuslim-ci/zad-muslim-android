#!/usr/bin/env python3
# © زاد المسلم · 2026
"""ملفات الأصول اللي بايتاتها مطابقة بالبصمة لمدخل في حزمة المحتوى — الليستة اللي الـAPK بيستبعدها.

الاستخدام:  python3 tools/pack_dup_assets.py --pack <zad_corpus.pack> --assets app/src/main/assets --out build/dedupe/excluded.txt

بيطبع: عدد المداخل في الباك · عدد ملفات الأصول المطابقة · البايتات · أكبر ٥ مطابقات.
المخرج: سطر لكل مسار أصول (نسبة لجذر assets) + تقرير JSON جنبه.
الباك لازم يكون مقروء (v2). الباك المختوم v3 بيتفكّ ختمه أولًا — الأداة بتفشل بصوت عالي بدل ما تعدّي بصمت.
"""
import argparse, hashlib, json, os, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))


def sha256_file(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        while True:
            b = f.read(1 << 20)
            if not b:
                break
            h.update(b)
    return h.hexdigest()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--pack', required=True)
    ap.add_argument('--assets', required=True)
    ap.add_argument('--out', required=True)
    a = ap.parse_args()
    from zpk_v2 import Zpk
    try:
        pk = Zpk(a.pack)
    except Exception as e:
        raise SystemExit('pack_dup_assets: الباك مش مقروء (%s) — باك v3 مختوم لازم يتفكّ ختمه قبل القياس' % e)
    by_sha = {}
    for name in pk.files:
        by_sha.setdefault(hashlib.sha256(pk.read(name)).hexdigest(), []).append(name)
    dup = []
    total = 0
    for root, _dirs, files in os.walk(a.assets):
        for fn in files:
            p = os.path.join(root, fn)
            rel = os.path.relpath(p, a.assets)
            h = sha256_file(p)
            if h in by_sha:
                size = os.path.getsize(p)
                dup.append({'asset': rel, 'pack_entry': by_sha[h][0], 'bytes': size})
                total += size
    dup.sort(key=lambda d: -d['bytes'])
    os.makedirs(os.path.dirname(os.path.abspath(a.out)) or '.', exist_ok=True)
    with open(a.out, 'w', encoding='utf-8') as f:
        for d in dup:
            f.write(d['asset'] + '\n')
    rep = os.path.splitext(a.out)[0] + '.json'
    with open(rep, 'w', encoding='utf-8') as f:
        json.dump({'pack': a.pack, 'pack_entries': len(pk.files), 'files': len(dup),
                   'bytes': total, 'MiB': round(total / 1048576.0, 2),
                   'top': dup[:5]}, f, ensure_ascii=False, indent=1)
    print('pack_dup_assets: pack_entries=%d duplicate_files=%d bytes=%d MiB=%.2f out=%s'
          % (len(pk.files), len(dup), total, total / 1048576.0, a.out))
    return 0


if __name__ == '__main__':
    sys.exit(main())
