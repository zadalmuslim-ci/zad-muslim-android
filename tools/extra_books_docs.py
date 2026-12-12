#!/usr/bin/env python3
# يحوّل الـ١٦ كتابًا الجديدة إلى صفوف docs.tsv بصيغة الفهرس، بعد تفكيك وسوم ويكي مصدر.
#   python3 tools/extra_books_docs.py --tree . --out build/search_index/extra.tsv
# السطور: key · name · ordinal · title · body  (نفس عقد docs.tsv في search_index_build.py)
#
# ٩ كتب في الكتالوج بمفتاح data:… أو data/… (ملفاتها .js في الأصول)
# ٧ كتب مصادرها في corpus/archive/oi_lz/*.lzma
# المفتاح = data/<اسم الملف بلا .js> للكتب التسعة، ومفتاح الكتاب للسبعة.
# المكرر يُسقط بالملف (نفس المسار = كتاب واحد) — مثال: data:متون الحفظ = data/mutun.
import argparse
import glob
import io
import json
import lzma
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, '/downloads/work')

from wiki_expand import expand  # noqa: E402

ARCHIVE = ['ojg', 'ojk', 'olq', 'olr', 'mizan', 'oir_hilal', 'oir_tabacina']
ROOTS = ['app/src/main/assets', 'app/src/main/assets/vol', 'app/src/main/assets/data',
         'app/src/main/assets/vol/data']
# كتب أسباب النزول مشمولة في الفهرس أصلًا بمفتاح asbab1 — مش بتتضاف تاني.
SKIP_KEYS = {'data:أسباب النزول'}
WANT_FILES = {'tafsir_jalalayn.js', 'sira_hisham.js', 'omda.js', 'qis.js', 'mutun.js',
              'had_arbaeen.js', 'arbaeen_sharh.js', 'jazariyya.js', 'burda_busiri.js'}
# الكتب المطلوبة بالاسم — أي كتاب direct تاني مش في القائمة مش بيتضاف (بعضه مشمول أصلًا في الفهرس).
WANT_KEYS = {'data:تفسير الجلالين لجلال الدين المحلي (ت ٨٦٤هـ) وجلال الدين السيوطي (ت ٩١١هـ',
             'data:السيرة النبوية لابن هشام', 'data:أبواب الطهارة من «شرح العمدة في الفقه» لشيخ الإسلام ابن تيمية (ت ٧٢٨هـ',
             'data/omda', 'data/qis', 'data/متون الحفظ: الأربعون النووية وتحفة الأطفال', 'data/mutun',
             'data:الأربعون النووية', 'data/arbaeen_sharh',
             'data:المقدمة الجزرية في التجويد لابن الجزري (المتوفى ٨٣٣هـ)', 'data/jazariyya',
             'data/dp/burda_busiri'}


def load_js(path):
    text = io.open(path, encoding='utf-8').read()
    at = text.find('=')
    if at < 0:
        raise ValueError('مفيش = في الملف')
    body = text[at + 1:].strip().rstrip(';').strip()
    return json.loads(body)


def convert(obj):
    """نفس أشكال Direct.kt — أي شكل مش معروف يرجّع [] (رفض، مش تخمين)."""
    import direct_books_docs as D
    return D.convert(obj)


def payload(path):
    """ملف oi_lz: oi["key"]=[[title, body], …]."""
    js = lzma.open(path).read().decode('utf-8', 'replace')
    m = re.search(r'oi\["([^"]+)"\]\s*=', js)
    if not m:
        return None, None
    at = js.index('=', m.start())
    arr = json.loads(js[at + 1:].strip().rstrip(';'))
    return m.group(1), arr


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--out', required=True)
    a = ap.parse_args()
    cat = json.load(io.open(os.path.join(a.tree, 'app/src/main/assets/oi_books.json'), encoding='utf-8'))

    seen_files = set()
    out = io.open(a.out, 'w', encoding='utf-8')
    per = {}

    # ١) كتب الكتالوج ذات الملفات المباشرة
    for b in cat['books']:
        if b.get('src') != 'direct' or b['key'] in SKIP_KEYS:
            continue
        if not any(os.path.basename(f) in WANT_FILES for f in (b.get('files') or [])):
            continue
        for f in b.get('files') or []:
            p = next((os.path.join(a.tree, r, f) for r in ROOTS if os.path.exists(os.path.join(a.tree, r, f))), None)
            if not p:
                print('SKIP %s: %s مش موجود' % (b['key'], f), file=sys.stderr)
                continue
            if p in seen_files:
                print('DUP  %s: نفس الملف %s — اتخطى' % (b['key'], f), file=sys.stderr)
                continue
            try:
                obj = load_js(p)
                shape, rows = convert(obj)
            except Exception as e:
                print('REFUSE %s: %s' % (b['key'], e.__class__.__name__), file=sys.stderr)
                continue
            if not rows:
                print('REFUSE %s: شكل مش معروف' % b['key'], file=sys.stderr)
                continue
            seen_files.add(p)
            key = 'data/' + os.path.basename(f)[:-3]
            name = b.get('name') or key
            for i, (t, body) in enumerate(rows):
                title, _ = expand(t or '')
                body, _ = expand(body or '')
                out.write('\t'.join([key, name, str(i), title[:120], body]) + '\n')
            per[key] = len(rows)

    # ٢) السبعة من الأرشيف
    for k in ARCHIVE:
        parts = sorted(p for p in glob.glob(os.path.join(a.tree, 'corpus/archive/oi_lz', k + '*.lzma'))
                       if '_idx' not in p)
        if not parts:
            print('REFUSE %s: مفيش ملفات في corpus/archive/oi_lz' % k, file=sys.stderr)
            continue
        o = 0
        for p in parts:
            key, arr = payload(p)
            if not arr:
                print('REFUSE %s: %s مش مقروء' % (k, os.path.basename(p)), file=sys.stderr)
                continue
            for pr in arr:
                if not isinstance(pr, list) or len(pr) < 2:
                    continue
                t = str(pr[0]) if pr[0] is not None else ''
                x = str(pr[1]) if pr[1] is not None else ''
                title, _ = expand(t)
                body, _ = expand((t + ' ' + x).strip())
                if not body:
                    continue
                out.write('\t'.join([k, k, str(o), title[:120], body]) + '\n')
                o += 1
        per[k] = o

    out.close()
    total = sum(per.values())
    for k, v in sorted(per.items(), key=lambda x: -x[1]):
        print('BOOK %-24s %6d' % (k, v), file=sys.stderr)
    print('TOTAL books=%d rows=%d' % (len(per), total), file=sys.stderr)


if __name__ == '__main__':
    main()
