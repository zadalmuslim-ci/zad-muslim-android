#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يولّد ثوابت TopicIndex من الأصل المشحون نفسه — مفيش رقم مكتوب بالإيد.

العطل اللي بيمنعه (2026-12-14): `TopicIndex.BYTES = 260220` والأصل بقى **260224**، و`SHA256` قديمة كمان.
`load()` كان بيقرا ٢٦٠ كيلو + SHA-256 في كل نداء ويفشل، و`ScreenDef("topics")` الـlabel بتاعتها بتنادي
`load()` في كل پروب ⇒ الشجرة ما بتهداش (`Compose did not get idle`).

الاستخدام:
  python3 tools/gen_topic_index_pins.py           # يكتب الملف من الأصل
  python3 tools/gen_topic_index_pins.py --check   # rc=1 لو الملف متأخر، rc=2 لو الأصل مش موجود
"""
import hashlib
import os
import sys

ROOT = os.environ.get('ZAD_ROOT') or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSET = os.path.join(ROOT, 'app/src/main/assets/topic_index.js')
OUT = os.path.join(ROOT, 'app/src/main/java/com/zadmuslim/app2/TopicIndexPins.kt')

TEMPLATE = '''/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * ثوابت فهرس الموضوعات — **مولّدة، ممنوع تتكتب بالإيد.**
 *
 * المولّد: `tools/gen_topic_index_pins.py` بيقرا `app/src/main/assets/topic_index.js` ويكتب الملف ده.
 * `--check` بيرجّع ١ لو الملف متأخر عن الأصل. (٢٠٢٦-١٢-١٤: الرقم كان مكتوب بالإيد، والأصل اتغيّر مرتين
 * والثابت ما اتحركش — ٢٦٠٢٢٠ مقابل ٢٦٠٢٢٤ — فكل `load()` كان بيفشل ويقرا الملف من الأول.)
 */
object TopicIndexPins {
    const val BYTES = %d
    const val SHA256 = "%s"
}
'''


def measure():
    b = open(ASSET, 'rb').read()
    return len(b), hashlib.sha256(b).hexdigest()


def main(argv):
    if not os.path.isfile(ASSET):
        print('الأصل مش موجود: %s — مش قياس' % ASSET)
        return 2
    n, sha = measure()
    body = TEMPLATE % (n, sha)
    if '--check' in argv:
        if not os.path.isfile(OUT):
            print('الملف المولّد مش موجود — شغّل المولّد')
            return 1
        cur = open(OUT, encoding='utf-8').read()
        if cur != body:
            print('متأخر: الأصل %d بايت · %s' % (n, sha))
            return 1
        print('مطابق: %d بايت · %s' % (n, sha))
        return 0
    open(OUT, 'w', encoding='utf-8').write(body)
    print('كتبت %s من الأصل: %d بايت · %s' % (os.path.relpath(OUT, ROOT), n, sha))
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
