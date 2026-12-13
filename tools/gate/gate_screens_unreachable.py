#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G226 — شاشة مبنية ومفيش طريق بيوصلها.

ليه: الشغل بيتبني والشاشة بتفضل مخفية، والتقرير يقول «الشاشات شغالة». القياس على مستوى الرمز
(`@Composable fun XScreen(`) مش على مستوى الملف، لأن الملف ممكن يكون موصول بحاجة تانية.

القواعد (كلها اتولدت من عطل حقيقي 2026-12-13):
  · التعريف ≠ الاستخدام: النداء اللي جوّه تعريف الشاشة نفسه مايتعدّش استهلاك.
  · الكومنتات بتتشال قبل البحث، وإلا اسم في تعليق بيعدّي شاشة ميتة.
  · خط الأساس في `tools/SCREENS_UNREACHABLE_BASELINE.tsv` بأسماء صريحة وأسباب — أي شاشة جديدة
    مش موصولة = FAIL. البوابة بتمنع الزيادة، مش بتطلب صفر من أول يوم.

الاستخدام: gate_screens_unreachable.py [TREE]
كود الخروج: 0 PASS · 1 FAIL · 2 مش مقروء
"""
import os
import re
import sys

NAME = 'شاشة مبنية ومفيش طريق بيوصلها — خط أساس وأي زيادة تفشل'
# 2026-12-13: كان G226، وG226 محجوز لبوابة الأيقونات (A11Y) ⇒ تكرار معرّف. أول فاضي G228.
GATE_ID = 'G228'
AUTO_REGISTER = True
SRC = 'app/src/main/java/com/zadmuslim/app2'
BASELINE = os.path.join('tools', 'SCREENS_UNREACHABLE_BASELINE.tsv')


def _strip(t):
    t = re.sub(r'/\*.*?\*/', ' ', t, flags=re.S)
    return re.sub(r'//[^\n]*', ' ', t)


def scan(root):
    d = os.path.join(root, SRC)
    if not os.path.isdir(d):
        return None, 'MISSING: %s مش موجود' % SRC
    texts = {}
    for f in sorted(os.listdir(d)):
        if f.endswith('.kt'):
            texts[f] = _strip(open(os.path.join(d, f), encoding='utf-8', errors='replace').read())
    decl = []                       # (name, file, line)
    for f, t in texts.items():
        for m in re.finditer(r'@Composable\s+(?:private |internal |public )?fun (\w*Screen)\s*\(', t):
            decl.append((m.group(1), f, t[:m.start()].count('\n') + 1))
    unwired = []
    for name, f, line in decl:
        called = False
        for f2, t2 in texts.items():
            for m in re.finditer(r'\b%s\s*\(' % re.escape(name), t2):
                ln = t2[:m.start()].count('\n') + 1
                if f2 == f and abs(ln - line) <= 2:      # تعريفه نفسه
                    continue
                called = True
                break
            if called:
                break
        if not called:
            unwired.append((name, f, line))
    return unwired, '%d شاشة معلنة · %d بلا مسار' % (len(decl), len(unwired))


def baseline(root):
    p = os.path.join(root, BASELINE)
    if not os.path.isfile(p):
        return set()
    out = set()
    for ln in open(p, encoding='utf-8'):
        if ln.startswith('#') or not ln.strip():
            continue
        out.add(ln.split('\t')[0].strip())
    return out


def check(root):
    unwired, why = scan(root)
    if unwired is None:
        return None, why
    base = baseline(root)
    new = [u for u in unwired if u[0] not in base]
    if new:
        return False, ('%s · شاشات جديدة بلا مسار: %s'
                       % (why, ' · '.join('%s (%s:%d)' % (n, f, l) for n, f, l in new[:6])))
    return True, '%s · كلهم في خط الأساس (%d)' % (why, len(unwired))


def main(argv=None):
    argv = list(sys.argv[1:] if argv is None else argv)
    root = argv[0] if argv else '.'
    ok, why = check(root)
    print(('PASS' if ok else 'FAIL' if ok is False else 'N/A') + ' - G_SCREENS_UNREACHABLE: ' + why)
    return 0 if ok else (1 if ok is False else 2)


if __name__ == '__main__':
    sys.exit(main())


# العقد الموحّد: AUTO_REGISTER بينادي gate(root)
gate = check

# 2026-12-13: كاناري G228 — شاشة معلنة ومحدش بينادي عليها لازم تفشل بالاسم.
CANARY = {"G228": ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/OrphanCanaryScreen.kt",
     "package com.zadmuslim.app2\n"
     "@Composable\n"
     "fun OrphanCanaryScreen() { Text(\"كاناري\") }\n"),
])}
