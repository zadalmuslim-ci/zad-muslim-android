#!/usr/bin/env python3
# © زاد المسلم · 2026
"""canary_proof.py — رن واحد بيشغّل **كل** كاناري مسجّل ويكتب النتيجة في ملف واحد.

ليه الملف ده موجود (2026-12-13): «البوابة ليها كاناري» كانت بتتحسب من وجود مدخل في
`CANARY`، والمدخل موجود مش معناه إنه بيحمرّ. والمخرج ده بيقيس الفعل: كل كاناري بيتزرع،
والبوابة بتتشغّل، والحكم من المخرج.

المدخل: السجل الحقيقي `GATES`/`CANARY` (بيتقرأ وقت التشغيل، مش قايمة ثابتة).
المخرج: TSV فيه صف لكل حالة + الأربعة أرقام:
  (١) عدد البوابات المسجّلة
  (٢) كاناري حمرّ فعلًا (بالمخرج)
  (٣) كاناري «مستني رن» / غير مقيس  ⇒ يتسمّى بسبب
  (٤) بوابات بلا كاناري            ⇒ يتسمّى
كود الخروج: 0 لو (٣) و(٤) صفر وكل كاناري حمرّ · 1 غير كده.

  python3 tools/canary_proof.py [--out tools/CANARY_PROOF.tsv] [--chunk 30] [--only G1,G2]
"""
import argparse
import os
import re
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
TREE = os.path.dirname(HERE)
CASE = re.compile(r'^(G\d+) (أمسكت|فوتت) \[([^\]]*)\] (.*)$')
SUM = re.compile(r'اتمسك=(\d+)/(\d+)')
NOCAN = re.compile(r'^(G\d+) بلا عطل مزروع في CANARY')


def registered():
    sys.path.insert(0, HERE)
    import gates
    ids = [g[0] for g in gates.GATES]
    return ids, set(gates.CANARY)


def run_chunk(ids):
    env = dict(os.environ, ZAD_SELFTEST_ONLY=','.join(ids))
    p = subprocess.run([sys.executable, os.path.join(HERE, 'gates.py'), '--selftest'],
                       capture_output=True, text=True, env=env, cwd=TREE)
    return p.stdout + p.stderr


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--out', default=os.path.join(HERE, 'CANARY_PROOF.tsv'))
    ap.add_argument('--chunk', type=int, default=30)
    ap.add_argument('--only', default='')
    a = ap.parse_args()

    ids, canary = registered()
    nocan = sorted(set(ids) - canary, key=lambda x: int(x[1:]))
    if a.only:
        want = {x.strip() for x in a.only.split(',') if x.strip()}
        ids = [i for i in ids if i in want]
    rows, seen, caught, total, missed = [], set(), 0, 0, []
    for i in range(0, len(ids), a.chunk):
        out = run_chunk(ids[i:i + a.chunk])
        for ln in out.split('\n'):
            m = SUM.search(ln)
            if m:
                caught += int(m.group(1))
                total += int(m.group(2))
            m = CASE.match(ln)
            if m:
                gid, verdict, case, detail = m.groups()
                k = (gid, case)
                if k in seen:
                    continue
                seen.add(k)
                rows.append((gid, case, 'CAUGHT' if verdict == 'أمسكت' else 'MISSED', detail.strip()[:200]))
    for gid, case, res, det in rows:
        if res == 'MISSED':
            missed.append(gid)

    with open(a.out, 'w', encoding='utf-8') as f:
        f.write('# canary_proof · head=%s · %d بوابة مسجّلة\n' % (
            subprocess.run(['git', '-C', TREE, 'rev-parse', '--short', 'HEAD'],
                           capture_output=True, text=True).stdout.strip() or '?', len(ids)))
        f.write('# بوابات=%d · حالات_كاناري=%d · حمرّت=%d · فوتت=%d · بلا_كاناري=%d\n' % (
            len(ids), total, caught, len(set(missed)), len(nocan)))
        f.write('gid\tcase\toutcome\tdetail\n')
        for gid, case, res, det in sorted(rows, key=lambda r: (int(r[0][1:]), r[1])):
            f.write('%s\t%s\t%s\t%s\n' % (gid, case, res, det.replace('\t', ' ')))
        for g in nocan:
            f.write('%s\t-\tNO_CANARY\tمفيش مدخل في CANARY — البوابة مش بتتثبت\n' % g)

    print('(١) بوابات مسجّلة: %d' % len(ids))
    print('(٢) كاناري حمرّ فعلًا: %d/%d' % (caught, total))
    print('(٣) فوتت (مش حمرّ): %d %s' % (len(set(missed)), sorted(set(missed), key=lambda x: int(x[1:]))))
    print('(٤) بوابات بلا كاناري: %d %s' % (len(nocan), nocan))
    print('TSV: %s' % a.out)
    return 0 if (not missed and not nocan and caught == total and total > 0) else 1


if __name__ == '__main__':
    sys.exit(main())
