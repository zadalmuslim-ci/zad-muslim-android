#!/usr/bin/env python3
# tools/spell/gen_misspellings.py — يولّد misspellings.tsv من spelling_log.csv
#
#   python3 tools/spell/gen_misspellings.py [--root DIR] [--out PATH]
#
# المخرَج: TSV بعمودين `wrong<TAB>right` — الصيغة اللي `tools/verify_apk.sh --misspellings`
# بيقراها عشان يعدّ الصيغ الغلط اللي لسه ظاهرة في نصوص الـAPK.
#
# القاعدة: `spelling_log.csv` هو المصدر الوحيد. الملف مش بيتشال ولا بيتكتب بالإيد،
# ولو اللوج فاضي أو مفيش زوج واحد صالح، السكربت يفشل ويقول الرقم (مش يطلع TSV فاضي).
import argparse
import csv
import os
import sys


def build(root):
    log = os.path.join(root, 'spelling_log.csv')
    if not os.path.isfile(log):
        sys.stderr.write('MISSING: %s\n' % log)
        return None, 0, 0
    rows = 0
    pairs = {}
    with open(log, encoding='utf-8', newline='') as fh:
        for row in csv.DictReader(fh):
            rows += 1
            before = (row.get('before') or '').strip()
            after = (row.get('after') or '').strip()
            if before and after and before != after:
                pairs.setdefault(before, after)
    return pairs, rows, len(pairs)


def main(argv):
    ap = argparse.ArgumentParser(prog='gen_misspellings.py')
    ap.add_argument('--root', default=os.getcwd())
    ap.add_argument('--out', default=None)
    args = ap.parse_args(argv[1:])
    root = os.path.abspath(args.root)
    out = args.out or os.path.join(root, 'misspellings.tsv')
    pairs, rows, count = build(root)
    if pairs is None:
        return 3
    if count == 0:
        sys.stderr.write('FAIL: spelling_log.csv فيه %d صف ومفيش زوج صالح — مفيش TSV يتكتب\n' % rows)
        return 1
    with open(out, 'w', encoding='utf-8', newline='') as fh:
        for wrong in sorted(pairs):
            fh.write('%s\t%s\n' % (wrong, pairs[wrong]))
    print('misspellings.tsv: rows=%d distinct_pairs=%d out=%s' % (rows, count, out))
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv))
