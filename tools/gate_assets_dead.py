#!/usr/bin/env python3
# © زاد المسلم · 2026
"""ملف في `app/src/main/assets/` محدش بيقراه ومش في المانيفست = بناء فاشل.

**المشكلة اللي بتحلها (مقاسة 2026-12-14):** `app/src/main/assets/oi_search.idx.gz.gz` — **10,164,314
بايت** — كان في الشجرة، مش في الـAPK، ومش هو اللي التطبيق بيفتحه، ومع ذلك بصمته كانت قاعدة على اسم
الفهرس الحقيقي في `Integrity.kt`. ملف ميت ١٠ ميجا عدّى من غير ما حد يشوفه.

**القاعدة:** الملف بيتحسب «مقروء» لو واحد من التلاتة:
  ١. اسمه (basename) أو مساره النسبي مكتوب كنص في أي مصدر كوتلن (`app/src/main`, `app/src/main/kotlin`,
     `core/src`).
  ٢. اسمه في `app/src/main/assets/content_manifest.txt`.
  ٣. اسمه في `tools/assets_sha256.txt`.

غير كده = ميت. `--list` بيطبع القايمة بس (خروج 0)، والافتراضي بيحكم (خروج 1 لو فيه واحد).

    python3 tools/gate_assets_dead.py --tree .            # يحكم
    python3 tools/gate_assets_dead.py --tree . --list     # يعرض بس
"""
import argparse
import os
import re
import sys

SRC_DIRS = ('app/src/main/java', 'app/src/main/kotlin', 'core/src')
ASSETS = 'app/src/main/assets'
MANIFEST = os.path.join(ASSETS, 'content_manifest.txt')
ASSETS_SHA = 'tools/assets_sha256.txt'


def kotlin_literals(tree):
    lits = set()
    for d in SRC_DIRS:
        base = os.path.join(tree, d)
        if not os.path.isdir(base):
            continue
        for cur, _dirs, names in os.walk(base):
            for n in names:
                if not n.endswith('.kt'):
                    continue
                try:
                    t = open(os.path.join(cur, n), encoding='utf-8').read()
                except OSError:
                    continue
                for m in re.finditer(r'"([^"\\\n]{1,200})"', t):
                    lits.add(m.group(1))
    return lits


CANDIDATES_RE = re.compile(r'val CANDIDATES: List<String> = listOf\(([^)]*)\)', re.S)


def candidate_names(tree):
    """أسماء `ZsiIndex.CANDIDATES` — قايمة مرشّحين، مش قارئ.

    2026-12-14 (قرار main): الاسم اللي في القايمة دي ومش موجود في الشجرة **غياب متوقع**، مش ملف ميت.
    والملف اللي موجود في الشجرة وكل ذكره في الكود هو القايمة دي **ميت**: مفيش حاجة بتفتحه.
    """
    p = os.path.join(tree, 'app/src/main/java/com/zadmuslim/app2/ZsiIndex.kt')
    if not os.path.isfile(p):
        return set()
    m = CANDIDATES_RE.search(open(p, encoding='utf-8').read())
    if not m:
        return set()
    return set(re.findall(r'"([^"]+)"', m.group(1)))


def names_from_file(path, first_field=None):
    out = set()
    if not os.path.isfile(path):
        return out
    for ln in open(path, encoding='utf-8', errors='replace'):
        ln = ln.strip()
        if not ln or ln.startswith('#'):
            continue
        parts = ln.split('\t') if first_field is None else ln.split()
        out.add(parts[0].strip())
    return out


def canary():
    """ملف مش مقروء = FAIL، ولما الكود يشاور عليه = PASS. الاتجاهين."""
    import shutil, tempfile
    tmp = tempfile.mkdtemp(prefix='dead_canary_')
    fails = []

    def check(label, want, got):
        ok = want == got
        print('%s %s (متوقع %s · طلع %s)' % ('PASS' if ok else 'FAIL', label, want, got))
        if not ok:
            fails.append(label)

    def run(tree):
        old = sys.argv
        sys.argv = ['gate_assets_dead.py', '--tree', tree]
        try:
            return main()
        finally:
            sys.argv = old

    try:
        a = os.path.join(tmp, ASSETS)
        kt = os.path.join(tmp, 'app/src/main/java/com/zadmuslim/app2')
        os.makedirs(a)
        os.makedirs(kt)
        open(os.path.join(a, 'alive.bin'), 'wb').write(b'x' * 10)
        open(os.path.join(a, 'dead.bin'), 'wb').write(b'x' * 20)
        open(os.path.join(kt, 'Reader.kt'), 'w', encoding='utf-8').write('val p = "alive.bin"\n')
        check('١) ملف ميت في الشجرة', 1, run(tmp))
        open(os.path.join(kt, 'Reader2.kt'), 'w', encoding='utf-8').write('val p = "dead.bin"\n')
        check('٢) الكود بيشاور على الاتنين', 0, run(tmp))
        open(os.path.join(a, 'orphan.pack'), 'wb').write(b'x' * 30)
        check('٣) ملف تالت محدش بيقراه', 1, run(tmp))
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    if fails:
        print('CANARY FAIL: %d حالة مش متمسكة' % len(fails))
        return 1
    print('CANARY OK — كل الحالات متمسكة')
    return 0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--canary', action='store_true')
    ap.add_argument('--list', action='store_true')
    a = ap.parse_args()
    if a.canary:
        return canary()
    tree = a.tree
    assets = os.path.join(tree, ASSETS)
    if not os.path.isdir(assets):
        print('::error::مفيش %s' % assets)
        return 1

    lits = kotlin_literals(tree)
    cands = candidate_names(tree)
    if cands:
        # القايمة مش قارئ: الاسم اللي كل ذكره فيها يخرج من «مقروء بالكود».
        zs = os.path.join(tree, 'app/src/main/java/com/zadmuslim/app2/ZsiIndex.kt')
        zt = open(zs, encoding='utf-8').read()
        m = CANDIDATES_RE.search(zt)
        without = zt[:m.start()] + zt[m.end():]
        elsewhere = set(mm.group(1) for mm in re.finditer(r'"([^"\\\n]{1,200})"', without))
        lits = (lits - cands) | (cands & elsewhere)
    man = names_from_file(os.path.join(tree, MANIFEST))
    sha = names_from_file(os.path.join(tree, ASSETS_SHA))

    # المانيفست بيكتب `data/<name>` — الاسم لوحده كفاية.
    man = {m[len('data/'):] if m.startswith('data/') else m for m in man}

    dead = []
    total = 0
    for cur, _dirs, names in os.walk(assets):
        for n in names:
            total += 1
            rel = os.path.relpath(os.path.join(cur, n), assets)
            if n in man or rel in man or n in sha or rel in sha:
                continue
            if n in lits or rel in lits:
                continue
            dead.append((os.path.getsize(os.path.join(cur, n)), rel))

    expected_absent = sorted(c for c in cands if not os.path.exists(os.path.join(assets, c)))
    print('CANDIDATES=%d expected_absent=%s' % (len(cands), expected_absent or 'none'))
    dead.sort(reverse=True)
    print('SCANNED=%d' % total)
    print('ASSETS=%d referenced_by_pin=%d referenced_by_code=%d dead=%d'
          % (total, len(man), len(lits), len(dead)))
    for size, rel in dead[:40]:
        print('  DEAD %10d  %s' % (size, rel))
    if len(dead) > 40:
        print('  ... and %d more' % (len(dead) - 40))
    if a.list:
        return 0
    if dead:
        print('::error::%d ملف في assets محدش بيقراه ومش في المانيفست — أولهم %s (%d بايت)'
              % (len(dead), dead[0][1], dead[0][0]))
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
