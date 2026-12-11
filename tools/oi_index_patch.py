#!/usr/bin/env python3
# © زاد المسلم · 2026
"""تصحيح إملائي لعناوين oi_index.js كفهرس مستقل — بـpatch على المواضع، مش إعادة كتابة الملف.

- مفيش أي محاولة مطابقة مع المتن.
- كل تصحيح بموضعه: (المفتاح · الجزء · الموضع · قبل · بعد).
- البايتات اللي بره العناوين المصححة ما تتغيّرش خالص.

الاستخدام:
  python3 tools/oi_index_patch.py --index oi_index.js --out DIR [--only key1,key2]
"""
import argparse
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import spell_audit as SA  # noqa: E402
import spell_apply as AP  # noqa: E402
from oi_title_sync import fix_title  # noqa: E402


def key_spans(txt):
    """(المفتاح → (بداية قيمته, نهايتها)) داخل نص الملف."""
    spans = {}
    for m in SA.re.finditer(r'"([^"\\]{1,40})"\s*:\s*\[', txt):
        key = m.group(1)
        start = m.end() - 1
        end = SA._span(txt, start)
        if end > 0:
            spans[key] = (start, end)
    return spans


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--index', required=True)
    ap.add_argument('--out', required=True)
    ap.add_argument('--freq', default='/tmp/az/spell_freq.json')
    ap.add_argument('--only', default='')
    ap.add_argument('--apply', action='store_true')
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    freq = SA.load_freq(a.freq)
    txt = open(a.index, encoding='utf-8').read()
    idx = None
    for _t, obj in SA.assignments(txt):
        idx = obj
        break
    spans = key_spans(txt)
    only = {k for k in a.only.split(',') if k} if a.only else None
    patch = []
    out = txt
    for key in idx:
        if only and key not in only:
            continue
        span = spans.get(key)
        if not span:
            continue
        start, end = span
        seg = out[start:end]
        cur = 0
        for vol in idx[key] if isinstance(idx[key], list) else []:
            if not isinstance(vol, dict):
                continue
            for pos, s in enumerate(vol.get('secs') or []):
                if not isinstance(s, str) or not s.strip():
                    continue
                fixed, n = fix_title(s, freq)
                if not n or fixed == s:
                    continue
                needle = json.dumps(s, ensure_ascii=False)
                at = seg.find(needle, cur)
                if at < 0:
                    continue
                seg = seg[:at] + json.dumps(fixed, ensure_ascii=False) + seg[at + len(needle):]
                cur = at + len(json.dumps(fixed, ensure_ascii=False))
                patch.append({'key': key, 'vol': vol.get('id'), 'pos': pos,
                              'before': s, 'after': fixed})
        out = out[:start] + seg + out[end:]
    json.dump(patch, open(os.path.join(a.out, 'index_patch.json'), 'w', encoding='utf-8'),
              ensure_ascii=False, indent=1)
    changed = len(patch)
    report = {'patches': changed, 'keys_touched': len({p['key'] for p in patch}),
              'chars_before': len(txt), 'chars_after': len(out),
              'delta': len(out) - len(txt)}
    json.dump(report, open(os.path.join(a.out, 'index_patch_report.json'), 'w', encoding='utf-8'),
              ensure_ascii=False, indent=1)
    if a.apply:
        open(os.path.join(a.out, 'oi_index_patched.js'), 'w', encoding='utf-8').write(out)
        # تحقق: نفس المفاتيح، والتغييرات بس في المواضع المعلنة
        after = next(iter(SA.assignments(out)))[1]
        bad = []
        for k in idx:
            if k in {p['key'] for p in patch}:
                continue
            if idx[k] != after.get(k):
                bad.append(k)
        report['untouched_keys_changed'] = bad
        report['keys_before'] = len(idx)
        report['keys_after'] = len(after)
        json.dump(report, open(os.path.join(a.out, 'index_patch_report.json'), 'w',
                               encoding='utf-8'), ensure_ascii=False, indent=1)
    print(json.dumps(report, ensure_ascii=False))
    return 0


if __name__ == '__main__':
    sys.exit(main())
