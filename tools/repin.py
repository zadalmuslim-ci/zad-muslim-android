#!/usr/bin/env python3
# © زاد المسلم · 2026
"""أمر واحد: ابنِ حزمة المحتوى من الشجرة، وثبّت بصمتها في الكود والوثائق.

المحتوى بيتصلّح كل يوم (تدقيق إملائي · تنقية · دمج)، فالـpin بيتحرك معاه. الشغل بالإيد في كل مرة =
غلط مضمون (حصل فعلًا: pin لباك مش موجود · «٣٣٩ ميجا» و«١٧٢٤ ملف» على الشاشة · ١٩ كتاب برّه الحزمة).

    python3 tools/repin.py [--tree app/src/main/assets] [--out final_pack/zad_corpus.pack] [--dry-run]

اللي بيعمله بالترتيب:
  1. يولّد قائمة المفاتيح **من الشجرة** (كل `vol/data/oi_lz/*.lzma`) — مش ملف بيتصان بالإيد.
  2. يبني الباك بـ`tools/build_pack.py --verify` (حتمي، ويفشل لو أي مدخل غير مقيس).
  3. يقرا sha256 والحجم وعدد المداخل من ناتج البناء.
  4. **يفشل لو عدد المداخل ≠ عدد ملفات `.lzma` في الشجرة** — ده اللي كان هيسرّب ١٩ كتاب للسوق.
  5. يحدّث `CorpusImport.kt` (EXPECTED_SHA · BYTES · ENTRIES) و`SOURCES.md` و`tools/facts.json`.
  6. يطبع الأربعة أرقام. `--dry-run` بيقيس ويطبع ومالوش دعوة بالملفات.

الرفع على `corpus-v1` مش هنا: `tools/repin.py --upload` بيتطلب توكن، والرفع بيتم بأمر منفصل في الـCI/الوكيل.
"""
import argparse
import glob
import json
import os
import re
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def tree_keys(tree):
    return sorted(os.path.relpath(p, tree) for p in glob.glob(os.path.join(tree, 'vol/data/oi_lz/*.lzma')))


def run_build(keys_path, tree, out, manifest):
    cmd = [sys.executable, os.path.join(ROOT, 'tools/build_pack.py'),
           '--keys', keys_path, '--src', tree, '--out', out,
           '--manifest-out', manifest, '--verify', '--json']
    p = subprocess.run(cmd, capture_output=True, text=True)
    if p.returncode != 0:
        print(p.stdout[-3000:])
        print(p.stderr[-3000:], file=sys.stderr)
        raise SystemExit("FAIL: build_pack.py رجع %d — الحزمة مش هتتثبت" % p.returncode)
    return json.loads(p.stdout[p.stdout.index('{'):])


def update_kt(path, sha, nbytes, entries):
    s = open(path, encoding='utf-8').read()
    s2 = re.sub(r'(const val EXPECTED_SHA = ")[0-9a-f]{64}(")', r'\g<1>%s\g<2>' % sha, s, count=1)
    s2 = re.sub(r'(const val BYTES = )[0-9_]+L', r'\g<1>%dL' % nbytes, s2, count=1)
    s2 = re.sub(r'(const val ENTRIES = )[0-9_]+', r'\g<1>%d' % entries, s2, count=1)
    if s2 == s:
        raise SystemExit("FAIL: مقدرتش أحدّث CorpusImport.kt — الأنماط اتغيّرت")
    open(path, 'w', encoding='utf-8').write(s2)


def update_sources(path, sha, nbytes, entries):
    s = open(path, encoding='utf-8').read()
    row = ('| حزمة المحتوى (المرجع الحالي) | GitHub Release asset `zad_corpus.pack` على تاج `corpus-v1` | `%s` | %s | '
           'مبنية بأمر `tools/repin.py` — %d مدخل · `pack_audit` = كامل |' % (sha, format(nbytes, ','), entries))
    s2 = re.sub(r'\| حزمة المحتوى \(المرجع الحالي\) \|[^\n]*\|', row, s, count=1)
    if s2 == s:
        s2 = s.rstrip('\n') + '\n' + row + '\n'
    open(path, 'w', encoding='utf-8').write(s2)


def update_facts(path, sha, nbytes, entries):
    d = json.load(open(path, encoding='utf-8'))
    d['corpus'] = {'file': 'zad_corpus.pack', 'bytes': nbytes, 'sha256': sha, 'magic': 'ZPK1',
                   'entries': entries, 'external': True, 'verified_here': True,
                   'source': 'مبني من الشجرة بأمر tools/repin.py (build_pack.py --verify + pack_audit.py).'}
    json.dump(d, open(path, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default=os.path.join(ROOT, 'app/src/main/assets'))
    ap.add_argument('--out', default=os.path.join(ROOT, 'final_pack/zad_corpus.pack'))
    ap.add_argument('--dry-run', action='store_true')
    a = ap.parse_args()

    keys = tree_keys(a.tree)
    if not keys:
        print("FAIL: مفيش ولا ملف .lzma في %s" % a.tree)
        return 1
    os.makedirs(os.path.dirname(os.path.abspath(a.out)), exist_ok=True)
    kp = os.path.join('/tmp', 'corpus_keys_repin.txt')
    open(kp, 'w', encoding='utf-8').write('\n'.join(keys) + '\n')
    manifest = a.out + '.manifest'
    info = run_build(kp, a.tree, a.out, manifest)

    sha = info['sha256']
    nbytes = info['bytes']
    entries = info['entries']
    print("PACK    entries=%d bytes=%d sha256=%s" % (entries, nbytes, sha))
    print("TREE    %d ملف .lzma" % len(keys))
    if entries != len(keys):
        print("FAIL    عدد المداخل %d ≠ عدد ملفات الشجرة %d — %d ملف مش داخل الحزمة"
              % (entries, len(keys), len(keys) - entries))
        return 1
    if info.get('unmeasured_files'):
        print("FAIL    مداخل غير مقيسة: %s" % info['unmeasured_files'])
        return 1
    if a.dry_run:
        print("DRY-RUN: مش هكتب أي ملف")
        return 0

    update_kt(os.path.join(ROOT, 'app/src/main/java/com/zadmuslim/app2/CorpusImport.kt'), sha, nbytes, entries)
    update_sources(os.path.join(ROOT, 'SOURCES.md'), sha, nbytes, entries)
    update_facts(os.path.join(ROOT, 'tools/facts.json'), sha, nbytes, entries)
    print("PINNED  CorpusImport.kt + SOURCES.md + tools/facts.json")
    print("NEXT    ارفع %s على تاج corpus-v1: البوابة corpus-pin بتقيسه قبل أي gradle" % a.out)
    return 0


if __name__ == '__main__':
    sys.exit(main())
