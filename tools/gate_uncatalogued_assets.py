#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G_UNCATALOGUED_ASSETS — متن كتب مشحونة في الأصول بلا صف في الكتالوج = المستخدم عمره ما يشوفها.

**ليه البوابة دي موجودة (2026-12-21):** `tools/assets_uncatalogued.py` بيقيس الحالة وبيخرج بـ1،
ومع ذلك ٢٣١ مجلد متن (١٨١٧٩١٠١٦ بايت) شاحنين في الأصول ومحدش شافهم، لأن مفيش وركفلو بينده الأداة.
أداة بتفشل ومحدش بيشغّلها = مش موجودة.

**القاعدة:** المكتبة بتقرا مفاتيح `app/src/main/assets/oi_books.json` (`OiLib.kt:74` `Oi.load`).
ملف `<key><NN>.lzma` في `vol/data/oi_lz` مفيهوش مفتاح = صفر طريق للمستخدم.

**الرatcheت:** القايمة الحالية (`tools/UNCATALOGUED_BASELINE.tsv`) مسموحة، وأي ملف جديد بلا مفتاح بيفشل.
القايمة بتنقص بس: الكتاب اللي بيتضاف للكتالوج بيخرج منها بـ`--write-baseline`.

  python3 tools/gate_uncatalogued_assets.py .              # البوابة
  python3 tools/gate_uncatalogued_assets.py . --write-baseline
  python3 tools/gate_uncatalogued_assets.py --selftest     # بتزرع العطل وتشترط تمسكه
"""
import json
import os
import shutil
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
# مصدر واحد لقاعدة المطابقة (أطول مفتاح بادئةً) — مفيش نسخة تانية هنا.
from assets_uncatalogued import catalog_keys, owner  # noqa: E402

BASELINE = os.path.join(HERE, 'UNCATALOGUED_BASELINE.tsv')
LZ = 'app/src/main/assets/vol/data/oi_lz'


def scan(tree):
    """(مسار, بايت) لكل ملف متن بلا مفتاح، وعدد مفاتيح الكتالوج."""
    assets = os.path.join(tree, 'app/src/main/assets')
    keys = catalog_keys(assets)
    lz = os.path.join(tree, LZ)
    rows = []
    if os.path.isdir(lz):
        for f in sorted(os.listdir(lz)):
            if not f.endswith('.lzma') or f.endswith('_idx.lzma'):
                continue
            if owner(f, keys) is None:
                rows.append(('vol/data/oi_lz/' + f, os.path.getsize(os.path.join(lz, f))))
    return rows, len(keys)


def read_baseline(path):
    d = {}
    if os.path.isfile(path):
        for line in open(path, encoding='utf-8'):
            if line.startswith('#') or not line.strip():
                continue
            p = line.rstrip('\n').split('\t')
            if len(p) >= 2:
                d[p[0]] = int(p[1])
    return d


def write_baseline(path, rows):
    with open(path, 'w', encoding='utf-8') as f:
        f.write('# متن كتب مشحونة بلا مفتاح في الكتالوج — قايمة أساس بوابة G_UNCATALOGUED_ASSETS\n')
        f.write('# المسار\tالبايت — تتولّد بـ--write-baseline وبتنقص بس\n')
        for p, b in rows:
            f.write('%s\t%d\n' % (p, b))


def gate(tree, baseline_path=BASELINE, write=False):
    rows, nkeys = scan(tree)
    cur = dict(rows)
    if write:
        write_baseline(baseline_path, rows)
        print('BASELINE مكتوب: %d ملف · %d بايت · مفاتيح الكتالوج=%d'
              % (len(rows), sum(cur.values()), nkeys))
        return 0
    base = read_baseline(baseline_path)
    new = sorted(set(cur) - set(base))
    gone = sorted(set(base) - set(cur))
    grew = sorted(p for p in cur if p in base and cur[p] != base[p])
    print('مفاتيح الكتالوج=%d · ملفات بلا مفتاح=%d · قايمة الأساس=%d' % (nkeys, len(cur), len(base)))
    if gone:
        print('انخفض (خير): %d ملف بقى له مفتاح — شيلهم من القايمة بـ--write-baseline' % len(gone))
        for p in gone[:10]:
            print('  -', p)
    if grew:
        print('ملاحظة: %d ملف اتغيّر حجمه (مش عيب في حد ذاته)' % len(grew))
    if new:
        print('FAIL — ملفات متن جديدة بلا مفتاح في الكتالوج (المستخدم مش هيشوفها): %d' % len(new))
        for p in new[:40]:
            print('  +', p, cur[p])
        if len(new) > 40:
            print('  … و%d غيرهم' % (len(new) - 40))
        return 1
    print('OK — مفيش ملف متن جديد بلا مفتاح')
    return 0


def _mk(root, keys, files):
    lz = os.path.join(root, LZ)
    os.makedirs(lz, exist_ok=True)
    with open(os.path.join(root, 'app/src/main/assets/oi_books.json'), 'w', encoding='utf-8') as f:
        json.dump({'books': [{'key': k, 'cat': 'x', 'name': k, 'n': 1} for k in keys]}, f)
    for name, size in files.items():
        with open(os.path.join(lz, name), 'wb') as f:
            f.write(b'x' * size)


def selftest():
    """كل خطوة بتزرع عطل وتشترط إن البوابة تمسكه — البوابة اللي مش بتمسك عطل مش بوابة."""
    tmp = tempfile.mkdtemp(prefix='gate_uncat_')
    fails = []

    def check(label, want, got):
        ok = want == got
        print('%s %s (متوقع %d · طلع %d)' % ('PASS' if ok else 'FAIL', label, want, got))
        if not ok:
            fails.append(label)

    try:
        base = os.path.join(tmp, 'base.tsv')
        tree = os.path.join(tmp, 't1')
        _mk(tree, ['aaa'], {'aaa01.lzma': 10, 'zzz01.lzma': 20})
        check('١) ملف بلا مفتاح من أول مرة', 1, gate(tree, base))
        check('٢) كتابة القايمة الأساس', 0, gate(tree, base, write=True))
        check('٣) نفس الشجرة بعد الأساس', 0, gate(tree, base))

        # ٤) عطل جديد: ملف متن بيتشحن ومش في الكتالوج
        open(os.path.join(tree, LZ, 'yyy01.lzma'), 'wb').write(b'x' * 30)
        check('٤) ملف جديد بلا مفتاح', 1, gate(tree, base))

        # ٥) الرatcheت ينزل: الملف اللي بقى له مفتاح بيخرج من القايمة
        os.remove(os.path.join(tree, LZ, 'yyy01.lzma'))
        os.remove(os.path.join(tree, LZ, 'zzz01.lzma'))
        check('٥) القايمة بتنقص من غير فشل', 0, gate(tree, base))

        # ٦) العيب اللي حصل فعلًا (٣٢٢ ← ١٤٨): مفتاح بيتشال من الكتالوج فمتنه يبقى غير مرئي
        check('٦) مفتاح اتشال من الكتالوج', 0, gate(tree, base, write=True))
        _mk(tree, [], {'aaa01.lzma': 10})
        check('٧) الكتالوج فضى ومتنه لسه شاحن', 1, gate(tree, base))
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    if fails:
        print('SELFTEST FAIL: %d حالة مش متمسكة' % len(fails))
        return 1
    print('SELFTEST OK — كل حالة متمسكة')
    return 0


def main(argv):
    if '--selftest' in argv:
        return selftest()
    write = '--write-baseline' in argv
    rest = [a for a in argv if not a.startswith('--')]
    tree = rest[0] if rest else '.'
    base = BASELINE
    if '--baseline' in argv:
        base = argv[argv.index('--baseline') + 1]
    return gate(tree, base, write)


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
