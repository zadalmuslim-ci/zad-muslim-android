#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G225 — الفحص الذاتي لازم يثبت في اللوج إنه اشتغل، مش إنه موجود في الكود.

ليه: `Startup.auto = false` خلّى مسار الفحص عند الإقلاع ميّت، والبند عاش سنين مكتوب عليه
«٣٠ دورة عند كل إقلاع» — والقياس: صفر (Guard.kt:776)، و٦٠٤ حساب صفحة لكل ضغطة (Guard.kt:695).
الرقم اللي مفيش عدّاد بيثبته = رقم مكتوب بالإيد.

القرار (2026-12-13): الفحص بيشتغل **مرة واحدة بعد كل تحديث** (versionName جديد)، مش كل إقلاع.
فالبوابة بتقبل `skipped=same-version` **بس لو فيه سطر سابق `cycles>0` لنفس النسخة** —
يعني بتشترط دليل إنه اشتغل مرة، مش إنه شغال كل مرة.

الحالات:
  · آخر سطر `cycles>0`                       ⇒ PASS
  · آخر سطر `skipped=same-version version=V`  + سطر أقدم `cycles>0 version=V` ⇒ PASS
  · آخر سطر `skipped=same-version` بلا سطر أقدم لنفس النسخة ⇒ FAIL (ادّعى إنه اشتغل قبل كده، ومفيش دليل)
  · آخر سطر `cycles=0 skipped=auto-false`     ⇒ FAIL (الفلاج قافله)
  · مفيش سطر `selfcheck cycles=`              ⇒ FAIL (العدّاد مش موجود)
  · مفيش لوج إقلاع أصلاً                      ⇒ N/A بسبب مكتوب (FAIL في --release)

الاستخدام: gate_selfcheck_ran.py [TREE] [--log PATH]
كود الخروج: 0 PASS · 1 FAIL · 2 مش مقروء
"""
import argparse
import os
import re
import sys

NAME = 'الفحص الذاتي: عدّاد في لوج الإقلاع يثبت إنه اشتغل بعد أول فريم'
GATE_ID = 'G225'
AUTO_REGISTER = True   # 2026-12-13: تسجيل ذاتي (كان بيتسجّل بعد __main__ فما كانش بيشتغل)
DEFAULT_LOG = os.path.join('RESULTS', 'startup.log')
LINE = re.compile(r'selfcheck\s+cycles=(\d+)(?:\s+failed=(-?\d+))?(?:\s+skipped=([\w-]+))?(?:\s+version=(\S+))?(?:\s+started=([\w-]+))?')


def check(path):
    if not os.path.isfile(path):
        return None, 'MISSING: مفيش لوج إقلاع (%s) — الفحص مش مقيس' % path
    seen = []          # (cycles, skipped, version)
    for ln in open(path, encoding='utf-8', errors='replace'):
        m = LINE.search(ln)
        if m:
            seen.append((int(m.group(1)), m.group(3), m.group(4), m.group(5)))
    if not seen:
        return False, 'FAIL: مفيش سطر selfcheck cycles= في اللوج — العدّاد مش موجود'
    cycles, skipped, version, started = seen[-1]
    if cycles > 0:
        # 2026-12-13 (قرار main): الفحص بعد أول فريم، مش في مسار الإقلاع. اللوج لازم يقولها،
        # وإلا مفيش دليل إنه خرج من المسار الحرج.
        if started != 'post-first-frame':
            return False, ('FAIL: cycles=%d اتشغّل في مسار الإقلاع (started=%s) — مطلوب '
                           'started=post-first-frame' % (cycles, started or 'بلا قيمة'))
        return True, 'selfcheck cycles=%d version=%s started=post-first-frame' % (cycles, version or '?')
    if skipped == 'same-version':
        prior = [c for c, _s, v, st in seen[:-1]
                 if c > 0 and st == 'post-first-frame' and (version is None or v == version)]
        if prior:
            return True, ('selfcheck cycles=0 skipped=same-version version=%s — بس فيه سطر سابق cycles=%d '
                          'لنفس النسخة' % (version or '?', prior[-1]))
        return False, ('FAIL: skipped=same-version version=%s بلا أي سطر cycles>0 سابق لنفس النسخة — '
                       'ادّعى إنه اتفحص قبل كده، ومفيش دليل' % (version or '?'))
    if skipped == 'auto-false':
        return False, 'FAIL: selfcheck cycles=0 skipped=auto-false — الفلاج قافل الفحص'
    return False, 'FAIL: selfcheck cycles=0 (%s)' % (skipped or 'بلا سبب مكتوب')


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument('tree', nargs='?', default='.')
    ap.add_argument('--log', default=None)
    a = ap.parse_args(argv)
    path = a.log or os.path.join(a.tree, DEFAULT_LOG)
    ok, why = check(path)
    print(('PASS' if ok else 'FAIL' if ok is False else 'N/A') + ' - G_SELFCHECK_RAN: ' + why)
    return 0 if ok else (1 if ok is False else 2)


if __name__ == '__main__':
    sys.exit(main())


# العقد الموحّد: AUTO_REGISTER بينادي gate(root)
def gate(root):
    return check(os.path.join(root, "RESULTS", "startup.log"))

# 2026-12-13: كاناري G225 — لوج بيقول إن الفحص اشتغل **قبل** أول فريم لازم يفشل.
CANARY = {"G225": ("__files__", [
    ("RESULTS/startup.log", "boot\nselfcheck cycles=30 failed=0 version=9.9 started=pre-first-frame\n"),
])}
