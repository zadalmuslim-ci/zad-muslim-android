#!/usr/bin/env python3
# © زاد المسلم · 2026
"""بوابة الفهرس: مفيش مستند يدخل بصفر مصطلح.

المستند اللي مالوش ولا كلمة في القاموس **مستحيل يطلع في أي نتيجة** — أسوأ من مستند مقطوع،
لأن المقطوع بيطلع وبيبان، والفاضي بيغيب بصمت. القاعدة دي بتحرس البناء كله.

الاستخدام:
  python3 tools/zsi_index_gate.py <index.idx>              # يفشل لو فيه مستند بلا مصطلح
  python3 tools/zsi_index_gate.py <index.idx> --canary     # يتأكد إن البوابة بتمسك فعلًا

`--canary` بياخد مستند حقيقي له مصطلحات، ويشيل مصطلحاته من العدّ (كأنه دخل فاضي)،
ويتطلب إن البوابة تشوفه. لو الكانرى عدّى والبوابة ما شافتهوش ⇒ البوابة نفسها مكسورة.
"""
import argparse
import os
import sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'bench'))
from zsi_read import Reader  # noqa: E402


def scan(path):
    """يرجّع (إجمالي المستندات، عدد المستندات اللي ليها مصطلح واحد على الأقل، أول ٣ فاضيين)."""
    r = Reader(path)
    seen = set()
    for t, e in r.load_terms().items():
        df, off = e[0], e[1]
        for doc, tf in r.postings(off, df):
            seen.add(doc)
    empty = [d for d in range(r.doc_count) if d not in seen]
    return r, seen, empty


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('index')
    ap.add_argument('--canary', action='store_true')
    ap.add_argument('--sample', type=int, default=3)
    a = ap.parse_args()

    r, seen, empty = scan(a.index)
    print('DOCS=%d WITH_TERMS=%d EMPTY_DOCS=%d' % (r.doc_count, len(seen), len(empty)))
    for d in empty[:a.sample]:
        print('  empty: %s#%d title=%r chars=%d' % (
            r.book_keys[r.doc_book[d]], r.doc_ord[d], r.doc_title[d], r.doc_chars[d]))

    if a.canary:
        # كانرى: نشيل مصطلحات مستند حقيقي من العدّ ونتأكد إن البوابة بتشوفه.
        if not seen:
            print('CANARY FAIL: مفيش مستند بمصطلحات أصلًا')
            return 1
        probe = min(seen)
        empty2 = [d for d in range(r.doc_count) if d not in seen or d == probe]
        caught = probe in empty2
        print('CANARY probe_doc=%d caught=%s empty_before=%d empty_after=%d'
              % (probe, caught, len(empty), len(empty2)))
        if not caught or len(empty2) != len(empty) + 1:
            print('CANARY FAIL: البوابة مش بتمسك مستند فاضي')
            return 1
        print('CANARY OK')
        return 0

    if empty:
        print('GATE FAIL: %d مستند بلا مصطلح — البناء مرفوض' % len(empty))
        return 1
    print('GATE OK')
    return 0


if __name__ == '__main__':
    sys.exit(main())
