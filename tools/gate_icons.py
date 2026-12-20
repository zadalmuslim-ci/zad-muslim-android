# -*- coding: utf-8 -*-
"""بوابة الأيقونات: كل معرّف شاشة لازم يرجّع أيقونة من ZadIcons.section — صفر null.
كل أيقونة مربوطة لازم يكون ملفها موجود في res/drawable."""
import glob
import os
import re
import sys


def main(root):
    ids = set()
    for f in glob.glob(os.path.join(root, 'app/src/main/java/**/*.kt'), recursive=True):
        t = open(f, encoding='utf-8').read()
        ids |= set(re.findall(r'ScreenDef\("([A-Za-z0-9]+)"', t))
        ids |= set(re.findall(r'SpecRegistry\.of\("([A-Za-z0-9]+)"\)', t))
    src = open(os.path.join(root, 'app/src/main/java/com/zadmuslim/app2/ZadDesign.kt'), encoding='utf-8').read()
    m = re.search(r'fun section\(id: String\): Int\? = when \(id\) \{(.*?)\n    \}', src, re.S)
    body = m.group(1)
    mapped = {}
    pending = []
    for tok in re.finditer(r'"([A-Za-z0-9]+)"|R\.drawable\.([A-Za-z0-9_]+)', body):
        if tok.group(1) is not None:
            pending.append(tok.group(1))
        else:
            for k in pending:
                mapped[k] = tok.group(2)
            pending = []
    unmapped = sorted(i for i in ids if i not in mapped)
    bad_names = sorted({v for v in mapped.values() if not re.match(r'^[a-z0-9_]+$', v)})
    missing = sorted({v for v in mapped.values()
                      if not os.path.exists(os.path.join(root, 'app/src/main/res/drawable', v + '.png'))
                      and not os.path.exists(os.path.join(root, 'app/src/main/res/drawable-nodpi', v + '.png'))})
    print('screens=%d mapped=%d unmapped=%d missing_files=%d bad_names=%d'
          % (len(ids), len(mapped), len(unmapped), len(missing), len(bad_names)))
    if bad_names:
        print('BAD RESOURCE NAME (لازم ^[a-z0-9_]+$): ' + ', '.join(bad_names))
    ok = not unmapped and not missing and not bad_names
    if unmapped:
        print('UNMAPPED: ' + ', '.join(unmapped))
    if missing:
        print('MISSING FILE: ' + ', '.join(missing))
    print('GATE sectionIconsNeverNull ' + ('PASS' if ok else 'FAIL'))
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else '.'))
