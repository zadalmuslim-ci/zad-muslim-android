#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يجرد البصمات والأرقام المثبتة بالإيد: مين منها بقى **متأخر عن الشجرة**.

السؤال اللي بيجاوب عليه: بوابة بتقارن قيمة مثبتة (بصمة/رقم/مانيفست) — هل القيمة دي لسه
هي الصح، ولا الشجرة اتغيّرت والبوابة بقت **بتفرض القديم على إنه الصح**؟

الطريقة: لكل مولّد عنده `--check` (المولّد هو صاحب الحقيقة، مش تقرير حد)، بنشغّله على الشجرة
ونصنّف نتيجته: IN_STEP / STALE / UNMEASURED.

  python3 tools/audit_stale_pins.py --root . [--tsv out.tsv]
كود الخروج: ٠ = كل حاجة متزامنة · ١ = في مثبّتات متأخرة · ٢ = صفر مولّد اتقاس (MISSING).
"""
import argparse
import os
import subprocess
import sys

# (المولّد, الملف المثبّت اللي بيحرسه, بوابة)
PINS = [
    ('gen_tree_manifest.py', 'tools/TREE_MANIFEST.txt', 'G58'),
    ('sync_pins.py', 'app/.../Integrity.kt + tools/assets_sha256.txt', 'G233'),
    ('numbers.py --sha HEAD', 'docs/NUMBERS.md', 'G--'),
    ('gen_content_backlog.py', 'tools/CONTENT_BACKLOG.tsv', 'G--'),
    ('gen_feature_registry.py', 'tools/FEATURE_REGISTRY.tsv', 'G46/G79'),
    ('gen_hidden.py', 'tools/HIDDEN.tsv', 'G--'),
    ('gen_permissions.py', 'permissions.json', 'G--'),
    ('mushaf_manifest.py', 'mushaf manifest', 'G--'),
    ('gen_daily_hadith.py', 'daily_hadith.json', 'G--'),
    ('gate_owners.py', 'tools/OWNERS.tsv', 'G128'),
    ('gate_pack_hash.py', 'Integrity.kt CORPUS_PACKS', 'G--'),
]

STALE_WORDS = ('STALE', 'متأخر', 'مش مطابق', 'FAIL', 'missing', 'غير مطابق')


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--root', default='.')
    ap.add_argument('--tsv', default='')
    a = ap.parse_args()
    root = os.path.abspath(a.root)
    rows = []
    measured = 0
    for gen, pin, gate in PINS:
        p = os.path.join(root, 'tools', gen)
        if not os.path.isfile(p):
            rows.append((gen, pin, gate, 'NO_GENERATOR', 'المولّد مش في الشجرة'))
            continue
        try:
            extra = ['--sha', subprocess.run(['git', 'rev-parse', 'HEAD'], cwd=root, capture_output=True, text=True).stdout.strip()] if gen.startswith('numbers.py') else []
            r = subprocess.run([sys.executable, p, '--check'] + extra, cwd=root,
                               capture_output=True, text=True, timeout=60)
            out = (r.stdout + r.stderr).strip().splitlines()
            last = out[-1] if out else ''
        except Exception as e:  # noqa: BLE001
            last = '%s: %s' % (type(e).__name__, e)
        if 'NOT MEASURED' in last or 'NO_DATA' in last or 'مش موجود' in last or 'مفيش' in last:
            verdict = 'UNMEASURED'
        elif any(w in last for w in STALE_WORDS):
            verdict = 'STALE'
        elif 'OK' in last or 'PASS' in last or 'مطابق' in last or 'in step' in last:
            verdict = 'IN_STEP'
        else:
            verdict = 'UNKNOWN'
        if verdict != 'NO_GENERATOR':
            measured += 1
        rows.append((gen, pin, gate, verdict, last[:150]))
    if a.tsv:
        with open(a.tsv, 'w', encoding='utf-8') as f:
            f.write('generator\tpinned_file\tgate\tverdict\tlast_line\n')
            for r in rows:
                f.write('\t'.join(r) + '\n')
    for gen, pin, gate, verdict, last in rows:
        print('%-8s %-24s %-10s %s' % (verdict, gen, gate, last))
    stale = [r for r in rows if r[3] == 'STALE']
    in_step = [r for r in rows if r[3] == 'IN_STEP']
    print('مقيس=%d · متزامن=%d · **متأخر=%d** · غير مقيس=%d'
          % (measured, len(in_step), len(stale), len([r for r in rows if r[3] == 'UNMEASURED'])))
    print('المتأخرة: ' + ' · '.join('%s (%s)' % (r[0], r[2]) for r in stale))
    if measured == 0:
        print('MISSING — صفر مولّد اتقاس')
        return 2
    return 0 if not stale else 1


if __name__ == '__main__':
    sys.exit(main())
