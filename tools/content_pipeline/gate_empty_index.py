#!/usr/bin/env python3
"""بوابة الفهرس الفاضي: أي كتاب **معروض** فهرسه فاضي ⇒ FAIL باسمه.

ليه: كتاب متنه كامل وفهرسه فاضي = المستخدم يفتحه يلاقي كتاب بلا فصول.
اللي بيتقاس: `oi_index.js` مقابل `oi_books.json`.
الكتب المخفية (`hidden`) والـ`unavailable` والـ`alias` ومفاتيح مش في القايمة: مش معروضة، فمش داخلة البوابة — بس بتتطبع بالاسم كل مرة.

Usage: gate_empty_index.py [ROOT]      Exit: 0 = PASS · 1 = FAIL · 2 = الملفات مش موجودة
"""
import json, os, re, sys

def load(root):
    idx = os.path.join(root, 'app/src/main/assets/oi_index.js')
    books = os.path.join(root, 'app/src/main/assets/oi_books.json')
    s = open(idx, encoding='utf-8').read()
    i = s.index('DB.oiIdx=') + len('DB.oiIdx=')
    bundle = json.loads(s[i:s.rindex('}') + 1])
    cat = json.load(open(books, encoding='utf-8'))['books']
    return bundle, {b['key']: b for b in cat}

def truthy(v):
    return str(v).strip().lower() in ('true', '1', 'yes')

def nonempty(v):
    return bool(v) and any((x or '').strip() for sec in v for x in (sec.get('secs') or []))

def main():
    root = sys.argv[1] if len(sys.argv) > 1 else '.'
    try:
        bundle, cat = load(root)
    except Exception as e:
        print('G_EMPTY_INDEX: الملفات مش مقروءة —', e); return 2
    shown = {k: b for k, b in cat.items() if ':' not in k and '/' not in k and not truthy(b.get('hidden')) and not truthy(b.get('unavailable')) and not truthy(b.get('alias'))}
    bad = sorted(k for k in shown if not nonempty(bundle.get(k)))
    missing = sorted(k for k in shown if k not in bundle)
    offstage = sorted(k for k, v in bundle.items() if not nonempty(v) and k not in shown)
    print(f'G_EMPTY_INDEX: معروض {len(shown)} · فاضية فيهم {len(bad)} · مش في الباندل {len(missing)} · خارج العرض وفاضي {len(offstage)}')
    if offstage:
        print('  خارج العرض (مش داخلة البوابة):', ' '.join(offstage))
    if bad or missing:
        print('  FAIL:', ' '.join(bad + missing)); return 1
    print('  PASS'); return 0

if __name__ == '__main__':
    sys.exit(main())
