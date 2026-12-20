#!/usr/bin/env python3
# © زاد المسلم · 2026
"""بوابة صفوف قياس المحاكي: صف بلا حكم = FAIL، وصف بلا اسم شاشة = FAIL، و«غير مقيس» = FAIL.

    python3 tools/gate_smoke_rows.py --tsv emulator_smoke.tsv
"""
import argparse, csv, sys


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tsv', required=True)
    a = ap.parse_args()
    with open(a.tsv, encoding='utf-8') as f:
        rows = list(csv.DictReader(f, delimiter='\t'))
    if not rows:
        print('FAIL: مفيش صفوف في ' + a.tsv)
        return 1
    yes = [r for r in rows if (r.get('reached') or '').strip() == 'yes' and (r.get('shot') or '').strip()]
    no_verdict = [r for r in rows if not (r.get('reached') or '').strip()]
    no_name = [r for r in rows if not (r.get('feature') or '').strip()]
    not_reached = [r for r in rows if (r.get('reached') or '').strip() == 'not_reached']
    unmeasured = [r for r in rows if (r.get('reached') or '').strip() == 'unmeasured']
    print('SMOKE_ROWS rows=%d reached_with_shot=%d not_reached=%d unmeasured=%d no_verdict=%d no_feature_name=%d'
          % (len(rows), len(yes), len(not_reached), len(unmeasured), len(no_verdict), len(no_name)))
    for r in not_reached[:10]:
        print('FAIL not_reached: %s %s' % ((r.get('feature') or '?'), (r.get('exception') or '')))
    for r in unmeasured[:10]:
        print('FAIL unmeasured: %s %s' % ((r.get('feature') or '?'), (r.get('exception') or '')))
    bad = bool(no_verdict or no_name or not_reached or unmeasured or not yes)
    print('VERDICT: ' + ('FAIL' if bad else 'PASS'))
    return 1 if bad else 0


if __name__ == '__main__':
    sys.exit(main())
