#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G_TRUTH_SYNC — التقرير المحفوظ لازم يطابق الشجرة، والفرق بيتقال بالملف والرقم.

`tools/TRUTH.json` هو مصدر الأرقام لأي بوابة أو تقرير. لو الشجرة اتغيّرت والمقرر ما اتحدّثش،
كل بوابة بتقرا منه بتبقى بتكدب بهدوء. البوابة دي بتعيد القياس وتقارن:

  python3 tools/gate_truth_sync.py .            # FAIL لو فيه أي فرق
  python3 tools/gate_truth_sync.py --canary     # بتزرع الفرق وتشترط إنها تمسكه
"""
import argparse
import json
import os
import shutil
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import truth  # noqa: E402

FIELDS = ('sha256', 'bytes', 'type', 'key', 'visible', 'in_index', 'in_pack')


def compare(saved, fresh, limit=20):
    """(فروق, رسالة) — فروق على مستوى الملف والملخص."""
    diffs = []
    old = {r['path']: r for r in saved.get('files') or []}
    new = {r['path']: r for r in fresh.get('files') or []}
    for p in sorted(set(old) | set(new)):
        if p not in old:
            diffs.append('جديد في الشجرة: %s' % p)
            continue
        if p not in new:
            diffs.append('مش موجود في الشجرة: %s' % p)
            continue
        for f in FIELDS:
            if old[p].get(f) != new[p].get(f):
                diffs.append('%s · %s: %r → %r' % (p, f, old[p].get(f), new[p].get(f)))
    so, sn = saved.get('summary') or {}, fresh.get('summary') or {}
    # 2026-12-21: المفاتيح دي بتتكتب في `write()` ومش موجودة في `build()`، و`generated_at`
    # بيتغيّر كل توليد — فمقارنتها في الملخص بتخلّي البوابة تفشل **دايمًا** على شجرة سليمة.
    # مكانها `meta` ومقارنة الجذر، مش مقارنة الملخص.
    _META = {'generated_by', 'generated_at', 'tree_sha', 'gates_basis', 'in_pack_basis'}
    for k in sorted((set(so) | set(sn)) - _META):
        if so.get(k) != sn.get(k):
            diffs.append('ملخص · %s: %r → %r' % (k, so.get(k), sn.get(k)))
    return diffs[:limit], len(diffs)


def run(tree, saved_path, limit=20, sections=True, cache=None):
    if not os.path.isfile(saved_path):
        print('FAIL — مفيش تقرير محفوظ: %s (شغّل tools/truth.py)' % saved_path)
        return 1
    saved = json.load(open(saved_path, encoding='utf-8'))
    files, summary, _names = truth.build(tree, sections=sections, cache_path=cache)
    fresh = {'summary': summary, 'files': files}
    diffs, total = compare(saved, fresh, limit)
    if total:
        print('FAIL — %d فرق بين التقرير المحفوظ والشجرة:' % total)
        for d in diffs:
            print('  -', d)
        return 1
    print('OK — التقرير مطابق للشجرة (%d ملف)' % len(files))
    return 0


def canary():
    tmp = tempfile.mkdtemp(prefix='truth_sync_canary_')
    fails = []

    def check(label, want, got):
        ok = want == got
        print('%s %s (متوقع %s · طلع %s)' % ('PASS' if ok else 'FAIL', label, want, got))
        if not ok:
            fails.append(label)

    try:
        tree = os.path.join(tmp, 'tree')
        lz = os.path.join(tree, truth.ASSETS, 'vol/data/oi_lz')
        os.makedirs(lz)
        json.dump({'books': [{'key': 'aaa', 'cat': 'x', 'name': 'ك', 'n': 1}]},
                  open(os.path.join(tree, truth.ASSETS, truth.CATALOGUE), 'w', encoding='utf-8'))
        open(os.path.join(lz, 'aaa01.lzma'), 'wb').write(b'x' * 10)
        saved = os.path.join(tmp, 'TRUTH.json')
        files, summary, _ = truth.build(tree, sections=False, cache_path=None)
        json.dump({'summary': summary, 'files': files}, open(saved, 'w', encoding='utf-8'), ensure_ascii=False)
        check('١) تقرير مطابق', 0, run(tree, saved, sections=False))
        open(os.path.join(lz, 'aaa01.lzma'), 'wb').write(b'y' * 10)  # نفس الحجم، بايت مختلف
        check('٢) محتوى اتغيّر بنفس الحجم', 1, run(tree, saved, sections=False))
        open(os.path.join(lz, 'bbb01.lzma'), 'wb').write(b'x' * 5)
        check('٣) ملف جديد في الشجرة', 1, run(tree, saved, sections=False))
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    if fails:
        print('CANARY FAIL: %d حالة مش متمسكة' % len(fails))
        return 1
    print('CANARY OK — كل الحالات متمسكة')
    return 0


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument('tree', nargs='?', default='.')
    ap.add_argument('--saved', default=os.path.join(HERE, 'TRUTH.json'))
    ap.add_argument('--canary', action='store_true')
    a = ap.parse_args(argv)
    if a.canary:
        return canary()
    return run(a.tree, a.saved, cache=os.path.join(HERE, 'TRUTH.cache.json'))


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
