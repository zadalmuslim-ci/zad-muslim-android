#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gen_catalogue_pins.py — الأرقام المثبّتة للكتالوج تتولّد، ما تتكتبش بالإيد.

ليه: `OiBooksAssetTest.kt` كان فيه `assertEquals("catalogue rows in the file", 321, …)`.
الملف بقى ١٥٢٨ صف، والرقم فضل ٣٢١ — و`G367` كان بيحمّر بسببه. الدرس (main، ٢١ ديسمبر ٢٠٢٦):
**الثابت ما يتحدّثش لرقم جديد، يتولّد.** الرقم اللي بيتكتب بالإيد هيقدم بكرة، لكن اللي بيتولّد
من الملف بيتجدّد بأمر واحد.

    python3 tools/gen_catalogue_pins.py [root]

بيكتب `app/src/test/java/com/zadmuslim/app2/CataloguePins.kt`، والتست بيقارن بيه،
و`tools/gate/gate_catalogue_counts.py` (G367) بيقارن نفس الملف بالكتالوج.
"""
import json
import os
import re
import sys

REL = os.path.join('app', 'src', 'test', 'java', 'com', 'zadmuslim', 'app2', 'CataloguePins.kt')
CAT = os.path.join('app', 'src', 'main', 'assets', 'oi_books.json')


def counts(root):
    text = open(os.path.join(root, CAT), encoding='utf-8').read()
    books = json.loads(text)['books']
    return {
        'ROWS': len(books),
        'ALIAS_ROWS': len(re.findall(r'"alias":', text)),
        'HIDDEN_ROWS': sum(1 for b in books if b.get('hidden') is True),
    }


def render(c):
    return '''/* \u00a9 \u0632\u0627\u062f \u0627\u0644\u0645\u0633\u0644\u0645 \u00b7 2026 */
package com.zadmuslim.app2

/**
 * \u0623\u0631\u0642\u0627\u0645 \u0627\u0644\u0643\u062a\u0627\u0644\u0648\u062c \u0627\u0644\u0645\u062b\u0628\u0651\u062a\u0629 \u2014 **\u0645\u0648\u0644\u0651\u062f\u0629** \u0628\u0640`tools/gen_catalogue_pins.py` \u0645\u0646 `oi_books.json`.
 *
 * \u0645\u0627 \u062a\u062a\u0639\u062f\u0651\u0644\u0634 \u0628\u0627\u0644\u0625\u064a\u062f: \u0634\u063a\u0651\u0644 \u0627\u0644\u0645\u0648\u0644\u0651\u062f \u0628\u0639\u062f \u0623\u064a \u062a\u063a\u064a\u064a\u0631 \u0641\u064a \u0627\u0644\u0643\u062a\u0627\u0644\u0648\u062c.
 * \u0627\u0644\u0633\u0628\u0628: \u0631\u0642\u0645 \u0645\u0643\u062a\u0648\u0628 \u0628\u0627\u0644\u0625\u064a\u062f \u0641\u0636\u0644 321 \u0648\u0627\u0644\u0645\u0644\u0641 \u0628\u0642\u0649 1528\u060c \u0648\u0627\u0644\u062a\u0633\u062a \u0648\u0627\u0644\u0628\u0648\u0627\u0628\u0629 \u0627\u062a\u062d\u0645\u0651\u0631\u0648\u0627 \u0628\u0639\u062f\u0647\u0627.
 */
object CataloguePins {
    const val ROWS = %(ROWS)d
    const val ALIAS_ROWS = %(ALIAS_ROWS)d
    const val HIDDEN_ROWS = %(HIDDEN_ROWS)d
}
''' % c


def main(argv):
    root = argv[1] if len(argv) > 1 else os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    c = counts(root)
    out = os.path.join(root, REL)
    os.makedirs(os.path.dirname(out), exist_ok=True)
    open(out, 'w', encoding='utf-8').write(render(c))
    print('CataloguePins: ROWS=%(ROWS)d ALIAS_ROWS=%(ALIAS_ROWS)d HIDDEN_ROWS=%(HIDDEN_ROWS)d' % c)
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
