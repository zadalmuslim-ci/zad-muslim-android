#!/usr/bin/env python3
# © زاد المسلم · 2026
"""عنوان مركّب لقسم عنوانه مجرّد رقم أو عنوانه ناقص — كله من كلمات المتن.

المشكلة: في كتب زي `ole` العنوان في الزوج مجرّد رقم («2 -»)، وفي `olr` الفهرس القديم كان
من نسخة نص تانية. العنوان الفقير بيضر المستخدم في قايمة الأبواب وفي نتيجة البحث.

القاعدة (بلا اختراع حرف): العنوان = «<عنوان الزوج إن كان مفيدًا>: <أول ٦ كلمات من المتن>»،
مقصوصًا عند ٧٠ حرفًا. لو عنوان الزوج رقم/فاضي، العنوان = أول ٧٠ حرفًا من المتن.

الاستخدام:
  zsi_title_compose.py <assets_dir> <book> [--out FILE]     # يطبع/يكتب عناوين الأقسام
  zsi_title_compose.py <assets_dir> <book> --apply          # يكتب <book>_idx.lzma
"""
import json
import lzma
import os
import re
import sys

SP = re.compile(r'[\t\r\n]+')
NUM = re.compile(r'^[\d\s\-\.\(\)\[\]]*$')
HEAD = 'window.DB=window.DB||{};DB.oiIdx=DB.oiIdx||{};DB.oiIdx["%s"]='
CAP = 70
WORDS = 6


def cl(s):
    return SP.sub(' ', str(s)).strip()


def load(path, marker):
    d = lzma.open(path).read().decode('utf-8', 'replace')
    m = re.search(marker + r'\["([^"]+)"\]\s*=', d)
    if not m:
        return None, []
    i = d.index('[', m.end())
    j = d.rindex(']')
    return m.group(1), json.loads(d[i:j + 1])


def useful(t):
    return bool(t) and not NUM.match(t) and len(t) >= 4


def compose(t, x):
    words = ' '.join(x.split()[:WORDS])
    if useful(t):
        s = t if not words else t + ': ' + words
    else:
        s = words or t
    return s[:CAP].strip()


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        return 2
    assets, book = sys.argv[1], sys.argv[2]
    apply_ = '--apply' in sys.argv
    out_file = None
    if '--out' in sys.argv:
        out_file = sys.argv[sys.argv.index('--out') + 1]
    key, vols = load(os.path.join(assets, book + '_idx.lzma'), 'DB\\.oiIdx')
    out = []
    for vol in vols:
        vid = int(vol.get('id', 0))
        path = os.path.join(assets, '%s%02d.lzma' % (book, vid))
        if not os.path.isfile(path):
            out.append(vol)
            continue
        _, pairs = load(path, 'DB\\.oi')
        secs = []
        for p in pairs:
            t = cl(p[0] if len(p) > 0 else '')
            x = cl(p[1] if len(p) > 1 else '')
            secs.append(compose(t, x))
        out.append({'id': vid, 'secs': secs})
        print('vol %d: أقسام=%d · عنوان مركّب=%d · من المتن وحده=%d'
              % (vid, len(secs), sum(1 for s in secs if ': ' in s),
                 sum(1 for s in secs if ': ' not in s)))
    if out_file:
        with open(out_file, 'w', encoding='utf-8') as w:
            for vol in out:
                for i, s in enumerate(vol['secs']):
                    w.write('%s\t%d\t%s\n' % (book, i, s))
    if apply_:
        data = (HEAD % book) + json.dumps(out, ensure_ascii=False, separators=(',', ':'))
        open(os.path.join(assets, book + '_idx.lzma'), 'wb').write(
            lzma.compress(data.encode('utf-8'), format=lzma.FORMAT_ALONE, preset=6))
        print('WROTE', book + '_idx.lzma')
    return 0


if __name__ == '__main__':
    sys.exit(main())
