#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تقرير المسح البصري — من لوج `ScreenSweepShotsTest` لجدول.

اللوج فيه سطر لكل شاشة:
    SWEEP <id> ok <w>x<h> <bytes> <ink> <path>
    SWEEP <id> fail — <Exception>: <message>
وسطر ختامي:
    SWEEP_TOTAL ok=.. fail=.. empty=[..]

usage: python3 tools/sweep_report.py <log> [--tsv OUT]
يطبع: جدول (الشاشة · فيها حبر؟ · إيه اللي ظاهر) + قايمة الأبيض + قايمة اللي فشلت فتح.
"""
import io
import re
import sys

OK = re.compile(r'^SWEEP (\S+) ok (\d+)x(\d+) (\d+) (\d+) (.+)$')
FAIL = re.compile(r'^SWEEP (\S+) fail — (.+)$')
TOTAL = re.compile(r'^SWEEP_TOTAL ok=(\d+) fail=(\d+) empty=\[(.*)\]$')


def main(argv):
    if len(argv) < 2:
        print(__doc__)
        return 2
    ok, bad, total = [], [], None
    for ln in io.open(argv[1], encoding='utf-8', errors='replace'):
        m = OK.match(ln.strip())
        if m:
            ok.append(dict(id=m.group(1), w=int(m.group(2)), h=int(m.group(3)),
                           bytes=int(m.group(4)), ink=int(m.group(5)), path=m.group(6).strip()))
            continue
        m = FAIL.match(ln.strip())
        if m:
            bad.append((m.group(1), m.group(2)))
            continue
        m = TOTAL.match(ln.strip())
        if m:
            total = m

    ok.sort(key=lambda r: r['ink'])
    print('الشاشة\tفيها حبر؟\tالحكم\tإيه اللي ظاهر (أرقام الصورة)')
    for r in ok:
        ink = 'نعم' if r['ink'] >= 50 else '**لأ**'
        verdict = 'بيضاء — تتصلح' if r['ink'] < 50 else 'فيها رسم'
        print('%s\t%s\t%s\t%d×%d · %d بايت · حبر=%d · %s'
              % (r['id'], ink, verdict, r['w'], r['h'], r['bytes'], r['ink'], r['path']))

    empty = [r['id'] for r in ok if r['ink'] < 50]
    print('\n== أبيض فعلًا (%d): %s' % (len(empty), ', '.join(empty) or '-'))
    print('== فشلت إنها تفتح (%d):' % len(bad))
    for i, why in bad:
        print('   %s — %s' % (i, why[:160]))
    if total:
        print('\nSWEEP_TOTAL: ok=%s fail=%s' % (total.group(1), total.group(2)))
    if '--tsv' in argv:
        out = argv[argv.index('--tsv') + 1]
        with io.open(out, 'w', encoding='utf-8') as f:
            f.write('screen\tink\tverdict\tw\th\tbytes\tpath\n')
            for r in ok:
                f.write('%s\t%d\t%s\t%d\t%d\t%d\t%s\n' % (
                    r['id'], r['ink'], 'empty' if r['ink'] < 50 else 'drawn',
                    r['w'], r['h'], r['bytes'], r['path']))
        print('TSV: ' + out)
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv))
