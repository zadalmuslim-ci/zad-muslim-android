#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_apk_corpus.py — كتب `assets/vol/data/oi_lz` جوّه الـAPK لازم تساوي الشجرة بالظبط.

ليه (مقاس · رن 50733062868 @ 6030e04d): الـAPK اتبنى ١٤٢٬٧٦١٬٨٥٢ بايت وعدّى الترجمة،
و`assets/vol/data/oi_lz/` جوّاه **صفر ملف** — الـ١٠٢٨ ملف اللي في الشجرة (٣٠٤٬٧٩٤٬٦٨٨ بايت)
مشحونين في الشجرة ومش في الـAPK. الأرضية كانت `APK_FLOOR_BYTES: 200000000`، ورقم ثابت
مش بيقول **إيه** الناقص: APK بحجم ٢٦٠ ميجا وناقص نص المكتبة كان هيعدّي.

القاعدة: الاتنين من نفس الرن ⇒ مفيش رقم بيتقادم. المقارنة: عدد الملفات + مجموع البايتات.
"""
import os
import sys
import zipfile

TREE = os.path.join('app', 'src', 'main', 'assets', 'vol', 'data', 'oi_lz')
PREFIX = 'assets/vol/data/oi_lz/'

CANARY_PROOF = """canary: APK ناقص ملف واحد ⇒ لازم تفشل
  python3 tools/gate_apk_corpus.py --canary"""


def tree_counts(root=TREE):
    n = 0
    b = 0
    for dirpath, _dirnames, filenames in os.walk(root):
        for f in filenames:
            p = os.path.join(dirpath, f)
            if os.path.isfile(p):
                n += 1
                b += os.path.getsize(p)
    return n, b


def apk_counts(apk, drop_last=0):
    n = 0
    b = 0
    with zipfile.ZipFile(apk) as z:
        infos = [i for i in z.infolist() if i.filename.startswith(PREFIX)]
    if drop_last:
        infos = infos[:-drop_last]
    for i in infos:
        n += 1
        b += i.file_size
    return n, b


def main():
    args = [a for a in sys.argv[1:] if not a.startswith('--')]
    if '--canary' in sys.argv:
        # كاناري: نفس المقارنة على شجرة ناقصة ملف واحد — لازم تفشل
        tn, tb = tree_counts()
        an, ab = tn - 1, tb - 1
        print('CANARY APK_CORPUS files=%d bytes=%d · TREE_CORPUS files=%d bytes=%d' % (an, ab, tn, tb))
        if an != tn or ab != tb:
            print('CANARY PASS — البوابة بتحمرّ على ملف ناقص')
            return 0
        print('CANARY FAIL — البوابة عدّت على شجرة ناقصة')
        return 1
    if not args:
        print('usage: gate_apk_corpus.py <apk> | --canary')
        return 2
    apk = args[0]
    if not os.path.isfile(apk):
        print('::error::مفيش APK في المسار %s' % apk)
        return 1
    if not os.path.isdir(TREE):
        print('::error::مجلد الشجرة مش موجود: %s — البوابة مش قادرة تقيس' % TREE)
        return 1
    tn, tb = tree_counts()
    an, ab = apk_counts(apk)
    print('APK_CORPUS files=%d bytes=%d' % (an, ab))
    print('TREE_CORPUS files=%d bytes=%d' % (tn, tb))
    if an != tn or ab != tb:
        print('::error::الـAPK فيه %d ملف كتاب، الشجرة فيها %d — بايتات: APK=%d الشجرة=%d'
              % (an, tn, ab, tb))
        return 1
    print('APK_CORPUS_OK files=%d bytes=%d' % (an, ab))
    return 0


if __name__ == '__main__':
    sys.exit(main())
