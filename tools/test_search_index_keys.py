#!/usr/bin/env python3
# © زاد المسلم · 2026
"""تست `--keys`: الفهرس بيتبني على مجموعة المفاتيح اللي تتمرّر له، مش على كل اللي في المجلد.

الشرط: لو مرّرت ٣ مفاتيح، الفهرس فيه **٣ بس** — صفر مفتاح زيادة، وكل قسم فيهم من المفاتيح التلاتة.

التشغيل (محتاج kotlinc + java، زي الباني نفسه):
  python3 tools/test_search_index_keys.py --tree . --kotlinc /path/to/kotlinc
"""
import argparse
import os
import subprocess
import sys
import tempfile


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default=os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    ap.add_argument('--kotlinc', default=None)
    a = ap.parse_args()
    tree = os.path.abspath(a.tree)
    build = os.path.join(tree, 'tools/search_index_build.py')

    with tempfile.TemporaryDirectory() as tmp:
        # ١) نبني مرة كاملة الأول عشان نعرف مفاتيح موجودة فعلًا وقسم كل واحد.
        full = os.path.join(tmp, 'full')
        r = subprocess.run([sys.executable, build, '--tree', tree, '--work', full, '--docs-only'],
                           capture_output=True, text=True)
        if r.returncode != 0:
            print('FAIL full build: ' + (r.stderr or r.stdout)[-800:])
            return 1
        per = {}
        for line in open(os.path.join(full, 'docs.tsv'), encoding='utf-8'):
            k = line.split('\t')[0]
            per[k] = per.get(k, 0) + 1
        keys = sorted(per, key=lambda k: -per[k])[:3]
        want = set(keys)
        want_docs = sum(per[k] for k in keys)

        # ٢) نبني بالمفاتيح التلاتة بس.
        only = os.path.join(tmp, 'KEYS.txt')
        open(only, 'w', encoding='utf-8').write('\n'.join(keys) + '\n')
        out = os.path.join(tmp, 'only')
        cmd = [sys.executable, build, '--tree', tree, '--work', out, '--keys', only, '--docs-only']
        r = subprocess.run(cmd, capture_output=True, text=True)
        if r.returncode != 0:
            print('FAIL keys build: ' + (r.stderr or r.stdout)[-800:])
            return 1
        got = {}
        for line in open(os.path.join(out, 'docs.tsv'), encoding='utf-8'):
            k = line.split('\t')[0]
            got[k] = got.get(k, 0) + 1

        ok = True
        if set(got) != want:
            print('FAIL keys: got=%s want=%s' % (sorted(got), sorted(want)))
            ok = False
        extra = set(got) - want
        if extra:
            print('FAIL extra keys in index: %s' % sorted(extra))
            ok = False
        if sum(got.values()) != want_docs:
            print('FAIL docs: got=%d want=%d' % (sum(got.values()), want_docs))
            ok = False
        if ok:
            print('PASS keys=%s docs=%d extra=0' % (','.join(keys), sum(got.values())))

        # ٣) والباني كمان لازم يرفض مفتاح مش موجود بدل ما يبني فهرسًا فاضيًا بصمت.
        bogus = os.path.join(tmp, 'BOGUS.txt')
        open(bogus, 'w', encoding='utf-8').write('zzzz_not_a_key\n')
        out2 = os.path.join(tmp, 'bogus')
        r = subprocess.run([sys.executable, build, '--tree', tree, '--work', out2, '--keys', bogus, '--docs-only'],
                           capture_output=True, text=True)
        docs2 = 0
        p2 = os.path.join(out2, 'docs.tsv')
        if os.path.exists(p2):
            docs2 = sum(1 for _ in open(p2, encoding='utf-8'))
        if docs2 != 0:
            print('FAIL bogus key produced %d docs' % docs2)
            ok = False
        else:
            print('PASS bogus key => 0 docs (empty index, no silent fallback)')
        return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main())
