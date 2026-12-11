#!/usr/bin/env python3
# © زاد المسلم · 2026
"""مزامنة عناوين الفهرس مع المتن، كتاب كتاب، في نفس الدفعة.

لكل كتاب: بيصحح عناوين المتن وعناوين الفهرس بنفس القواعد (همزة/ألف/ياء بس)،
وبيقيس: كام عنوان اتغيّر في المتن · كام في الفهرس · كام بقى متطابق بعد التصحيح ·
كام عنوان في المتن مش في الفهرس (والعكس).

الاستخدام:
  python3 tools/oi_title_sync.py --index oi_index.js --book x030:file01.lzma [...]
                                  --out DIR [--apply]
"""
import argparse
import json
import lzma
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import spell_audit as SA  # noqa: E402
import spell_apply as AP  # noqa: E402


def fix_title(t, freq):
    """(العنوان بعد التصحيح, عدد التصحيحات) — بنفس قواعد spell_apply."""
    fixes, _reviews, _ex = SA.scan_line(t, freq, {'min_freq': 25, 'vocalized': False})
    out = t
    n = 0
    for rule, col, orig, prop, _why in sorted(fixes, key=lambda x: -x[1]):
        ok, _ = AP.allowed(orig, prop)
        if not ok:
            continue
        if out[col:col + len(orig)] != orig:
            continue
        out = out[:col] + prop + out[col + len(orig):]
        n += 1
    return out, n


def body_titles(txt):
    """عناوين المتن في ترتيبها مع مسارها."""
    out = []
    for _t, obj in SA.assignments(txt):
        for path, body in SA.sections_of(obj):
            if path.endswith('[0]'):
                out.append((path, body))
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--index', required=True)
    ap.add_argument('--book', action='append', required=True, help='key:path')
    ap.add_argument('--out', required=True)
    ap.add_argument('--freq', default='/tmp/az/spell_freq.json')
    ap.add_argument('--apply', action='store_true')
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    freq = SA.load_freq(a.freq)
    idx_txt = open(a.index, encoding='utf-8').read()
    anchor = idx_txt.index('oiIdx=')
    prefix = idx_txt[:anchor + len('oiIdx=')]
    idx = None
    for _t, obj in SA.assignments(idx_txt):
        idx = obj
        break
    patch = []
    report = []
    for spec in a.book:
        key, path = spec.split(':', 1)
        raw = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_AUTO).decode('utf-8')
        bt = body_titles(raw)
        it = []
        for vol in idx.get(key) or []:
            if isinstance(vol, dict):
                for s in vol.get('secs') or []:
                    if isinstance(s, str):
                        it.append((vol.get('id'), s))
        idx_vol1 = [s for (vid, s) in it if vid == 1]
        # المتن
        new_body = raw
        changed_body = 0
        for path_, title in bt:
            fixed, n = fix_title(title, freq)
            if n and fixed != title:
                enc_old = SA._enc(title)
                enc_new = SA._enc(fixed)
                new_body = new_body.replace(enc_old, enc_new, 1)
                changed_body += 1
        # الفهرس
        changed_index = 0
        for i, (vid, s) in enumerate(it):
            fixed, n = fix_title(s, freq)
            if n and fixed != s:
                changed_index += 1
                patch.append({'key': key, 'vol': vid, 'pos': i, 'before': s, 'after': fixed})
                for vol in idx.get(key) or []:
                    if isinstance(vol, dict) and vol.get('id') == vid:
                        secs = vol.get('secs') or []
                        for j, x in enumerate(secs):
                            if x == s:
                                secs[j] = fixed
                                break
                        break
        # مقارنة موضعية: الفهرس والمتن مرتّبين بنفس الترتيب
        bl = [t.strip() for _p, t in bt]
        il = [x.strip() for x in idx_vol1]
        n = min(len(bl), len(il))
        eq_before = sum(1 for i in range(n) if bl[i] == il[i])
        nbl = [fix_title(t, freq)[0].strip() for t in bl]
        nil = [fix_title(x, freq)[0].strip() for x in il]
        eq_after = sum(1 for i in range(n) if nbl[i] == nil[i])
        bset, iset = set(bl), set(il)
        nbset, niset = set(nbl), set(nil)
        covered_before = sum(1 for x in il if x in bset)
        covered_after = sum(1 for x in nil if x in nbset)
        report.append({'key': key, 'body_titles': len(bt), 'index_titles': len(idx_vol1),
                       'changed_body': changed_body, 'changed_index': changed_index,
                       'compared': n, 'equal_before': eq_before, 'equal_after': eq_after,
                       'covered_before': covered_before, 'covered_after': covered_after,
                       'body_extra': max(0, len(bl) - len(il)),
                       'index_extra': max(0, len(il) - len(bl))})
        if a.apply:
            dst = os.path.join(a.out, os.path.basename(path))
            open(dst, 'wb').write(lzma.compress(new_body.encode('utf-8'),
                                                format=lzma.FORMAT_ALONE, filters=SA.LZ_FILTERS))
    if a.apply and patch:
        out_idx = prefix + json.dumps(idx, ensure_ascii=False, separators=(',', ':')) + ';\n'
        open(os.path.join(a.out, 'oi_index.js'), 'w', encoding='utf-8').write(out_idx)
    json.dump(patch, open(os.path.join(a.out, 'index_patch.json'), 'w', encoding='utf-8'),
              ensure_ascii=False, indent=1)
    json.dump(report, open(os.path.join(a.out, 'sync_report.json'), 'w', encoding='utf-8'),
              ensure_ascii=False, indent=1)
    for r in report:
        print(f"{r['key']:6s} متن {r['body_titles']:5d} فهرس {r['index_titles']:5d} "
              f"| اتغيّر متن {r['changed_body']:4d} فهرس {r['changed_index']:4d} "
              f"| عنوان فهرس موجود في المتن {r['covered_before']:4d}→{r['covered_after']:4d} "
              f"| زيادة في المتن {r['body_extra']} في الفهرس {r['index_extra']}")
    return 0


if __name__ == '__main__':
    sys.exit(main())
