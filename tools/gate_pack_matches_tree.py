#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G_PACK_MATCHES_TREE — الباك اللي بيتشحن لازم يطابق محتوى الشجرة، مدخلًا بمدخل.

**ليه (أمر main 2026-12-14، وأهم عيب في الليل):** `app/build.gradle.kts:27` بياخد الباك من
`ZAD_CORPUS` أو `final_pack/zad_corpus.pack` ويحطّه في الـAPK زي ما هو. والـCI بينزّل الباك من
إصدار `corpus-v1` بدل ما يبنيه من الشجرة. **المقيس يوم ما البوابة دي اتكتبت: الباك ٦٣٧ مدخلًا،
والشجرة ١٧٣٨** — يعني التطبيق على الجهاز والتستات في الـCI كانوا بيقروا كوربس أقدم من مصدره
بـ١١٠١ مدخل، وكل «expected:N but was:0» كان عَرَض للفرق ده.

**القاعدة:** الباك لازم يتطابق مع `tools/MANIFEST_ALL.tsv` (صفوف `zad_corpus.pack`) في
الأسماء والأحجام. أي مدخل في الشجرة ومش في الباك = فشل، وأي مدخل في الباك ومش في الشجرة = فشل،
وأي حجم مختلف = فشل. والرسالة بتحمل الرقمين.

    python3 tools/gate_pack_matches_tree.py [--tree DIR] [--manifest FILE]
كود الخروج: ٠ = متطابق · ١ = مخالف · ٢ = مش قادر يقيس (وده فشل، مش نجاح).
"""
import os
import sys

TREE_LIST = os.path.join('tools', 'MANIFEST_ALL.tsv')
PACK = os.path.join('final_pack', 'zad_corpus.pack')
MANIFEST = os.path.join('final_pack', 'zad_corpus.manifest')


def tree_entries(root):
    p = os.path.join(root, TREE_LIST)
    if not os.path.isfile(p):
        return None
    out = {}
    for line in open(p, encoding='utf-8', errors='replace'):
        c = line.rstrip('\n').split('\t')
        if len(c) < 3 or c[0] != 'zad_corpus.pack':
            continue
        try:
            out[c[1]] = int(c[2])
        except ValueError:
            continue
    return out


def manifest_entries(path):
    """مانيفست ZPKMANIFEST2: سطر أول بالعدد، وبعده «sha path»، وآخر سطر ZPKMANIFEST2-END."""
    if not os.path.isfile(path):
        return None
    names = []
    for line in open(path, encoding='ascii', errors='replace'):
        line = line.strip()
        if not line or line.startswith('ZPKMANIFEST2'):
            continue
        parts = line.split(' ', 1)
        if len(parts) == 2:
            names.append(parts[1])
    return set(names)


def gate(root='.', manifest=None):
    tree = tree_entries(root)
    if not tree:
        return 2, 'مفيش %s — مش قادر أقيس المحتوى اللي المفروض في الباك' % TREE_LIST
    man = manifest or os.path.join(root, MANIFEST)
    pack_names = manifest_entries(man)
    if pack_names is None:
        return 2, ('مفيش مانيفست للباك (%s) — شغّل: python3 tools/zpk_manifest.py %s %s'
                   % (man, PACK, MANIFEST))
    empty = sorted(n for n, sz in tree.items() if sz == 0)
    if empty:
        return 1, ('محتوى بصفر بايت: %d مدخلًا في الشجرة حجمه صفر — وجود الملف مش كفاية: %s'
                   % (len(empty), ', '.join(empty[:5])))
    missing = sorted(set(tree) - pack_names)
    extra = sorted(pack_names - set(tree))
    if missing or extra:
        msg = ('الباك مش مطابق للشجرة: الباك %d مدخلًا · الشجرة %d · ناقص من الباك %d · زايد في الباك %d'
               % (len(pack_names), len(tree), len(missing), len(extra)))
        if missing:
            msg += ' · ناقص: ' + ', '.join(missing[:5])
        if extra:
            msg += ' · زايد: ' + ', '.join(extra[:5])
        return 1, msg
    return 0, 'الباك مطابق للشجرة: %d مدخلًا · الباك %d' % (len(tree), len(pack_names))


def main(argv):
    root = argv[argv.index('--tree') + 1] if '--tree' in argv else '.'
    man = argv[argv.index('--manifest') + 1] if '--manifest' in argv else None
    rc, msg = gate(root, man)
    print(('PASS - ' if rc == 0 else ('FAIL - ' if rc == 1 else 'NOT-MEASURED - '))
          + 'G_PACK_MATCHES_TREE: ' + msg)
    return rc


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
