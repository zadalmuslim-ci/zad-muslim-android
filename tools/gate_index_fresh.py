#!/usr/bin/env python3
# © زاد المسلم · 2026
"""بوابة حداثة فهرس البحث: **الفهرس المشحون ما يقلّش عن الكوربوس اللي بيوصفه**.

السبب (مقيس ٢١ ديسمبر ٢٠٢٦): المشحون كان ٣٠٤٬٥٩٩ قسم والكوربوس الحالي ٧٢٥٬٥٣٢ —
يعني المستخدم بيسأل في نص قديم والكتب الجديدة مش داخلة البحث. الفهرس بيتبني بـ
`tools/search_index_build.py`، وده بيسجّل الأرقام في `tools/index_meta.tsv` مع بصمة sha256.

القاعدة: `sections(index) >= sections(corpus)` وإلا البوابة تحمرّ.

  python3 tools/gate_index_fresh.py --meta tools/index_meta.tsv --corpus-sections 725532
"""
import argparse, csv, sys

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--meta', default='tools/index_meta.tsv')
    # 2026-12-21 (قرار main): الرقم بقى من صف الـmeta اللي الباني كتبه، مش مكتوب بالإيد في ci.yml.
    ap.add_argument('--corpus-sections', type=int, default=None,
                    help='اختياري: قارن برقم خارجي بدل sections_corpus اللي في صف الـmeta')
    a = ap.parse_args()
    row = None
    for r in csv.DictReader((l for l in open(a.meta, encoding='utf-8') if not l.startswith('#')), delimiter='\t'):
        row = r
    if row is None:
        sys.exit('FAIL: %s فاضي' % a.meta)
    corpus = a.corpus_sections if a.corpus_sections is not None else int(row['sections_corpus'])
    idx = int(row['sections_index'])
    if idx < corpus:
        print('FAIL index sections %d < corpus sections %d (sha %s)' % (idx, corpus, row.get('corpus_sha', '')))
        sys.exit(1)
    print('index-fresh: PASS sections=%d >= corpus=%d sha256=%s' % (idx, corpus, row['sha256_index'][:16]))

if __name__ == '__main__':
    main()
