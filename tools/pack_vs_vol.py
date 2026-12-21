#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""pack_vs_vol.py — هل الكتب موجودة مرتين في الـAPK: مرة في assets/vol ومرة في zad_corpus.pack؟

الاستخدام: python3 tools/pack_vs_vol.py PACK VOL_DIR OUT_TXT

بيقرا الحزمة بمفكّك zpk_unpack (نفس القارئ اللي بيشحن)، ويفك كل ملفات vol المضغوطة (.lzma)،
وبيقارن **بالبصمة مش بالاسم**: sha256 للنص بعد الفك. المخرج تقرير نصي صغير يتبعت كمرفق.
"""
import hashlib
import lzma
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from zpk_unpack import Zpk  # noqa: E402


def sha(s):
    return hashlib.sha256(s.encode('utf-8', 'surrogateescape')).hexdigest()


def read_vol(path):
    with open(path, 'rb') as f:
        raw = f.read()
    if path.endswith('.lzma'):
        try:
            raw = lzma.decompress(raw)
        except Exception:
            return None
    try:
        return raw.decode('utf-8', 'surrogateescape')
    except Exception:
        return None


def main():
    if len(sys.argv) < 4:
        print('usage: pack_vs_vol.py PACK VOL_DIR OUT_TXT')
        return 2
    pack_path, vol_dir, out = sys.argv[1], sys.argv[2], sys.argv[3]

    z = Zpk(pack_path)
    pack = {}
    for name in list(z.files.keys()):
        data = z.read(name)
        text = data.decode('utf-8', 'surrogateescape')
        pack[name] = (len(text), sha(text))

    vol = {}
    for dp, _dn, fn in os.walk(vol_dir):
        for f in fn:
            p = os.path.join(dp, f)
            t = read_vol(p)
            if t is None:
                continue
            rel = os.path.relpath(p, vol_dir)
            vol[rel] = (len(t), sha(t))

    pack_by_sha = {}
    for name, (n, h) in pack.items():
        pack_by_sha.setdefault(h, []).append(name)
    vol_by_sha = {}
    for name, (n, h) in vol.items():
        vol_by_sha.setdefault(h, []).append(name)

    same = [h for h in vol_by_sha if h in pack_by_sha]
    same_path_diff = [r for r in vol if r in pack and vol[r][1] != pack[r][1]]
    only_vol = [r for r in vol if vol[r][1] not in pack_by_sha]
    only_pack = [r for r in pack if pack[r][1] not in vol_by_sha]

    with open(out, 'w', encoding='utf-8') as w:
        w.write('PACK=%s bytes=%d entries=%d\n' % (pack_path, os.path.getsize(pack_path), len(pack)))
        w.write('VOL=%s files=%d\n' % (vol_dir, len(vol)))
        w.write('SAME_CONTENT_BY_SHA=%d\n' % len(same))
        w.write('SAME_PATH_DIFFERENT_BYTES=%d\n' % len(same_path_diff))
        w.write('ONLY_IN_VOL=%d\n' % len(only_vol))
        w.write('ONLY_IN_PACK=%d\n' % len(only_pack))
        w.write('\n== أول ٣٠٠ مدخل في الحزمة ==\n')
        for name in sorted(pack)[:300]:
            w.write('%s\t%d\t%s\n' % (name, pack[name][0], pack[name][1]))
        w.write('\n== أول ٣٠٠ ملف في vol ==\n')
        for name in sorted(vol)[:300]:
            w.write('%s\t%d\t%s\n' % (name, vol[name][0], vol[name][1]))
        w.write('\n== عيّنة: مسارات متشابهة ببايتات مختلفة (أول ٣٠) ==\n')
        for r in same_path_diff[:30]:
            w.write('%s\tvol=%d\tpack=%d\n' % (r, vol[r][0], pack[r][0]))
        w.write('\n== ٣ كتب بالتفصيل ==\n')
        picks = ['oumd01', 'dimashq01']
        biggest = sorted(vol.items(), key=lambda kv: -kv[1][0])[:1]
        picks += [b[0].split('/')[0].split('.')[0] for b in biggest]
        for key in picks:
            vn = [r for r in vol if key in r]
            pn = [n for n in pack if key in n]
            w.write('\n-- %s: vol=%d ملف · pack=%d مدخل\n' % (key, len(vn), len(pn)))
            for r in vn[:3]:
                w.write('   vol  %s chars=%d sha=%s\n' % (r, vol[r][0], vol[r][1]))
            for n in pn[:3]:
                w.write('   pack %s chars=%d sha=%s\n' % (n, pack[n][0], pack[n][1]))
            if vn and pn:
                t1 = read_vol(os.path.join(vol_dir, vn[0])) or ''
                t2 = z.read(pn[0]).decode('utf-8', 'surrogateescape')
                first = []
                for i in range(min(len(t1), len(t2))):
                    if t1[i] != t2[i]:
                        first.append(i)
                        if len(first) >= 3:
                            break
                w.write('   الفرق في الحروف: vol=%d · pack=%d · فرق=%d\n'
                        % (len(t1), len(t2), len(t2) - len(t1)))
                w.write('   أول ٣ مواضع مختلفة: %s\n' % (first if first else 'مفيش — النص متطابق'))
                w.write('   تشكيل في vol=%s · في pack=%s\n'
                        % (any('\u064b' <= ch <= '\u0652' for ch in t1[:5000]),
                           any('\u064b' <= ch <= '\u0652' for ch in t2[:5000])))
    print(open(out, encoding='utf-8').read()[:800])
    return 0


if __name__ == '__main__':
    sys.exit(main())
