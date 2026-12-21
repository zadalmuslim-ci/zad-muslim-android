#!/usr/bin/env python3
"""رقم واحد: من كل كتاب عنده فهرس، كام واحد فهرسه مساوي لمتنه؟

المقارنة **مجلد بمجلد**: كل ملف متن له مدخل بنفس رقم المجلد، وعدد secs = عدد الصفوف.
بيطبع الرقم + جدول الفاشلين مرتب بالفرق (الأسوأ الأول).

الاستخدام: zsi_index_sync.py <assets_dir> [--tsv out.tsv]
"""
import json
import lzma
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import search_index_build as sb  # noqa: E402


def body_count(path):
    """عدد صفوف ملف المتن — json.loads مباشرة أسرع من المسح حرف بحرف."""
    d = lzma.open(path).read().decode('utf-8', errors='replace')
    e = d.index('=', d.index('DB.oi['))
    i = d.index('[', e)
    j = d.rindex(']')
    arr = json.loads(d[i:j + 1])
    return len(arr) if isinstance(arr, list) else 0


def read_index(path):
    raw = lzma.open(path).read().decode('utf-8', errors='replace')
    m = re.search(r'DB\.oiIdx\["([^"]+)"\]\s*=\s*', raw)
    if not m:
        return None, []
    i = raw.index('[', m.end())
    depth = 0
    instr = False
    esc = False
    end = None
    for j in range(i, len(raw)):
        c = raw[j]
        if instr:
            if esc:
                esc = False
            elif c == '\\':
                esc = True
            elif c == '"':
                instr = False
        else:
            if c == '"':
                instr = True
            elif c == '[':
                depth += 1
            elif c == ']':
                depth -= 1
                if depth == 0:
                    end = j + 1
                    break
    return m.group(1), json.loads(raw[i:end])


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        return 2
    assets = sys.argv[1]
    out_tsv = None
    if len(sys.argv) >= 4 and sys.argv[2] == '--tsv':
        out_tsv = sys.argv[3]
    # المفتاح ممكن ينتهي بأرقام (x018 · bk16817 · ed2_tm140)، فمش بنقسّم الاسم لمجموعة+رقم.
    # الأساس هو اسم ملف الفهرس، والمجلد = الأرقام اللي بعد الأساس. الأطول أولًا.
    idx_bases = sorted((f[:-9] for f in os.listdir(assets) if f.endswith('_idx.lzma')),
                       key=len, reverse=True)
    body_files = {}
    unassigned = []
    for stem in sorted(f[:-5] for f in os.listdir(assets)
                       if f.endswith('.lzma') and not f.endswith('_idx.lzma')):
        for base in idx_bases:
            if stem.startswith(base) and stem[len(base):].isdigit():
                body_files.setdefault(base, []).append((int(stem[len(base):]), stem + '.lzma'))
                break
        else:
            unassigned.append(stem)
    idx_bases = sorted(idx_bases)
    rows = []
    for base in idx_bases:
        key, arr = read_index(os.path.join(assets, base + '_idx.lzma'))
        vols = {int(v.get('id', 0)): len(v.get('secs', [])) for v in arr}
        body = {}
        for num, f in body_files.get(base, []):
            body[num] = body_count(os.path.join(assets, f))
        body_total = sum(body.values())
        idx_total = sum(vols.values())
        missing = sorted(set(body) - set(vols))
        extra = sorted(set(vols) - set(body))
        mismatch = [n for n in sorted(set(body) & set(vols)) if body[n] != vols[n]]
        ok = not missing and not extra and not mismatch
        rows.append((base, body_total, idx_total, idx_total - body_total, len(missing), len(extra), len(mismatch), ok))
    # فصل طبقتين: فهرس كتاب (المفتاح اللي القارئ بيفتحه) وفهرس سلسلة (بيغطي مجلدات سلسلة كاملة).
    series = sorted(b for b in idx_bases if any(o != b and o.startswith(b) for o in idx_bases))
    per_book = [r for r in rows if r[0] not in series]
    ser = [r for r in rows if r[0] in series]
    total = len(per_book)
    good = sum(1 for r in per_book if r[7])
    # 2026-12-21 (main): كتاب بلا متن مش «فشل فهرس» — دي مشكلة تانية ولها سطرها.
    # فالمقام = كتب ليها متن فعلًا (298 − NO_BODY)، والحساب مقفول: 310 = 295 + 3 + 12.
    no_body = [r[0] for r in per_book if r[1] == 0]
    with_body = [r for r in per_book if r[1] != 0]
    print('NO_BODY %d — ليها فهرس ومالهاش ولا ملف متن: %s' % (len(no_body), ', '.join(no_body)))
    print('BOOKS-SYNC %d/%d كتاب فهرسه مساوي لمتنه (مجلد بمجلد) — الرقم المعتمد'
          % (sum(1 for r in with_body if r[7]), len(with_body)))
    print('SERIES-SYNC %d/%d فهرس سلسلة (طبقة تانية، مش رقم الكتاب)'
          % (sum(1 for r in ser if r[7]), len(ser)))
    # 2026-12-21 (main): الرقم مش بيتعتمد وهو مش مفهوم. السطرين دول بيسمّوا الفئتين اللي
    # بتفسّر الفرق: كتب ليها فهرس ومالهاش متن (فئة مستقلة، مش فشل فهرس)، وفهارس سلسلة
    # مستبعدة من المقام (طبقة تانية). من غيرهم 251/298 رقم بلا تفسير.
    print('EXCLUDED %d — فهارس سلسلة مستبعدة من المقام (طبقة تانية، بتتقاس في SERIES-SYNC): %s'
          % (len(ser), ', '.join(b for b, *_ in ser)))
    if unassigned:
        print('BODY-WITHOUT-INDEX %d: %s' % (len(unassigned), unassigned[:8]))
    bad = sorted([r for r in with_body if not r[7]], key=lambda r: -abs(r[3]))
    print('FAIL %d كتاب · أسوأ ١٥:' % len(bad))
    for b, bt, it, d, mi, ex, mm, _ in bad[:15]:
        print('   %-14s متن=%-6d فهرس=%-6d فرق=%-6d مجلدات-ناقصة=%d زيادة=%d عدم-تطابق=%d'
              % (b, bt, it, d, mi, ex, mm))
    if out_tsv:
        with open(out_tsv, 'w', encoding='utf-8') as w:
            w.write('book\tbody\tindex\tdiff\tvol_missing\tvol_extra\tvol_mismatch\tok\n')
            for b, bt, it, d, mi, ex, mm, ok in sorted(rows, key=lambda r: -abs(r[3])):
                w.write('%s\t%d\t%d\t%d\t%d\t%d\t%d\t%s\n' % (b, bt, it, d, mi, ex, mm, 'OK' if ok else 'FAIL'))
    return 0 if good == total else 1


if __name__ == '__main__':
    sys.exit(main())
