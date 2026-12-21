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

def canary() -> int:
    """كاناري في الاتجاهين: فهرس أقل من الكوربوس يحمر، وفهرس مساوي يعدّي."""
    import os, subprocess, tempfile
    hdr = "corpus_sha\tsections_corpus\tsections_index\tsha256_index\n"
    ok = True
    with tempfile.TemporaryDirectory() as d:
        for name, idx, want_rc in (("good.tsv", 725532, 0), ("stale.tsv", 304599, 1)):
            p = os.path.join(d, name)
            open(p, "w", encoding="utf-8").write(hdr + "x\t725532\t%d\tdeadbeef\n" % idx)
            rc = subprocess.run([sys.executable, __file__, "--meta", p],
                                capture_output=True, text=True).returncode
            good = (rc == want_rc)
            ok = ok and good
            print("CANARY gate_index_fresh %-10s sections_index=%d rc=%d %s" % (
                name, idx, rc, "OK" if good else "FAIL — اتجاه غلط"))
    print("CANARY gate_index_fresh %s" % ("OK" if ok else "FAIL"))
    return 0 if ok else 1


def main():
    # 2026-12-21 (main): كاناري في الاتجاهين.
    if '--canary' in sys.argv:
        return canary()
    ap = argparse.ArgumentParser()
    ap.add_argument('--meta', default='tools/index_meta.tsv')
    # ٢١ ديسمبر ٢٠٢٦ (قرار main): الرقم من صف الـmeta اللي الباني كتبه، مش مكتوب بالإيد في ci.yml.
    ap.add_argument('--corpus-sections', type=int, default=None)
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
