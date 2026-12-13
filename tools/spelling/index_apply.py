#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Apply oi_index_proposal.json to app/src/main/assets/oi_index.js.

The proposal was built from each book's own row titles, so every entry is literal text the app
already carries — zero generation. Keys are replaced whole; a key whose proposal has fewer parts
than the current bundle is skipped and reported.
"""
import json, os, sys

TREE = os.environ.get('ZAD_TREE', '.')
IDX = os.path.join(TREE, 'app/src/main/assets/oi_index.js')
PROP = os.path.join(TREE, 'tools/spelling/oi_index_proposal.json')


def main():
    s = open(IDX, encoding='utf-8').read()
    pre = 'window.DB=window.DB||{};DB.oiIdx='
    i = s.index(pre) + len(pre)
    j = s.rindex('}')
    bundle = json.loads(s[i:j + 1])
    prop = json.load(open(PROP, encoding='utf-8'))
    MODEL = os.path.join(TREE, 'tools/spelling/oi_index_model_titles.json')
    if os.path.exists(MODEL):
        prop.update(json.load(open(MODEL, encoding='utf-8')))
    changed = skipped = 0
    added = 0
    for k, parts in prop.items():
        cur = bundle.get(k) or []
        if cur and len(parts) < len(cur):
            print('SKIP %s proposal=%d bundle=%d' % (k, len(parts), len(cur)))
            skipped += 1
            continue
        old_parts = len(cur)
        bundle[k] = parts
        changed += 1
        added += max(0, len(parts) - old_parts)
    out = pre + json.dumps(bundle, ensure_ascii=False) + s[j + 1:]
    open(IDX, 'w', encoding='utf-8').write(out)
    print('books_replaced=%d parts_added=%d skipped=%d' % (changed, added, skipped))


if __name__ == '__main__':
    main()
