#!/usr/bin/env python3
# © زاد المسلم · 2026
"""يقرا لوج ترجمة Kotlin فاشلة ويطلّع **الأسماء الناقصة** بالاسم والموضع.

السبب: «COMPILE=FAIL» مش بتقول لمين. اتقاس ٢٠٢٦-١٢-١٢ على التسعة: الفشل كان
`Unresolved reference 'drawLayer'` في ReaderKit.kt:31 — والرسالة العامة ما كانتش بتوصّل
الاسم لصاحب الملف، فدورة CI كاملة ضاعت.

الاستخدام: python3 tools/parse_compile_errors.py compile-main.log
"""
import collections
import re
import sys

RX = re.compile(r'^e: (?:file://)?(\S+?):(\d+):(\d+) (.*)$')
UNRES = re.compile(r"Unresolved reference(?::? '([^']+)')?")


def parse(path):
    names = collections.OrderedDict()
    other = []
    with open(path, encoding='utf-8', errors='replace') as f:
        for raw in f:
            m = RX.match(raw.strip())
            if not m:
                continue
            fpath, ln, _col, msg = m.groups()
            fpath = fpath.split('/zad-muslim-android/')[-1]
            n = UNRES.search(msg)
            if n:
                key = n.group(1) or msg
                rec = names.setdefault(key, [0, '%s:%s' % (fpath, ln)])
                rec[0] += 1
            else:
                other.append('%s:%s %s' % (fpath, ln, msg[:90]))
    return names, other


def main(argv):
    if len(argv) < 2:
        print('usage: parse_compile_errors.py <compile-log>')
        return 2
    names, other = parse(argv[1])
    print('UNRESOLVED_NAMES=%d' % len(names))
    for k, (cnt, first) in names.items():
        print('  MISSING %-34s uses=%-3d first=%s' % (k, cnt, first))
    if other:
        print('OTHER_ERRORS=%d' % len(other))
        for o in other[:15]:
            print('  ERR ' + o)
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv))
