#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G_NO_REJ — ملف `.rej` في الشجرة = باتش دخل نصه وفشل باقيه ومحدش شاف.

**ليه (2026-12-21، مقاس):** أربع بصمات في `Integrity.kt` كانت لملفات `.rej`
(`content_manifest.txt.rej` · `facts.json.rej` · `oi_books.json.rej` · `onthisday.json.rej`).
الملفات نفسها مش في الشجرة، والبصمات فضلت — فـ`seal_and_record` كان بيرفض يكتب أي بصمة
(«would drop 4 pin(s) not named by --drop-pin»)، وده وقّف **كل** تعديل محتوى على الفرع.
ملف `.rej` في الشجرة عيب في نفسه، وبصمته عيب تاني.

    python3 tools/gate_no_rej.py .            # FAIL لو فيه أي .rej
    python3 tools/gate_no_rej.py --canary     # بتزرع واحد وتشترط إنها تمسكه
"""
import argparse
import os
import shutil
import sys
import tempfile

SKIP_DIRS = ('.git', 'build', '.gradle', '.idea', '__pycache__')


def scan(tree):
    hits = []
    for dp, dn, fn in os.walk(tree):
        dn[:] = [d for d in dn if d not in SKIP_DIRS]
        for f in fn:
            if f.endswith('.rej') or f.endswith('.orig'):
                p = os.path.relpath(os.path.join(dp, f), tree)
                hits.append((p, os.path.getsize(os.path.join(dp, f))))
    return sorted(hits)


def gate(tree):
    hits = scan(tree)
    if hits:
        print('FAIL — %d ملف باتش فاشل في الشجرة:' % len(hits))
        for p, s in hits[:20]:
            print('  %8d  %s' % (s, p))
        return 1
    print('OK — صفر ملف .rej/.orig في الشجرة')
    return 0


def canary():
    tmp = tempfile.mkdtemp(prefix='rej_canary_')
    fails = []

    def check(label, want, got):
        ok = want == got
        print('%s %s (متوقع %s · طلع %s)' % ('PASS' if ok else 'FAIL', label, want, got))
        if not ok:
            fails.append(label)

    try:
        os.makedirs(os.path.join(tmp, 'app/src/main/assets'))
        open(os.path.join(tmp, 'app/src/main/assets/x.json'), 'w').write('{}')
        check('١) شجرة نضيفة', 0, gate(tmp))
        open(os.path.join(tmp, 'app/src/main/assets/x.json.rej'), 'w').write('patch hunk')
        check('٢) .rej مزروع', 1, gate(tmp))
        os.unlink(os.path.join(tmp, 'app/src/main/assets/x.json.rej'))
        open(os.path.join(tmp, 'app/src/main/assets/y.json.orig'), 'w').write('old')
        check('٣) .orig مزروع', 1, gate(tmp))
        os.unlink(os.path.join(tmp, 'app/src/main/assets/y.json.orig'))
        os.makedirs(os.path.join(tmp, '.git'))
        open(os.path.join(tmp, '.git/z.rej'), 'w').write('x')
        check('٤) .rej جوّه .git مش محسوب', 0, gate(tmp))
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    if fails:
        print('CANARY FAIL: %d حالة مش متمسكة' % len(fails))
        return 1
    print('CANARY OK — كل الحالات متمسكة')
    return 0


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument('tree', nargs='?', default='.')
    ap.add_argument('--canary', action='store_true')
    a = ap.parse_args(argv)
    if a.canary:
        return canary()
    return gate(a.tree)


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
