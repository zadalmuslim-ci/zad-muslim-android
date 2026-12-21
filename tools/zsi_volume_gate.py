#!/usr/bin/env python3
"""بوابة المجلدات: لكل كتاب، قارن مجلد بمجلد بين متن الكتاب (ملفات .lzma)
وفهرسه (<key>_idx.lzma -> DB.oiIdx["<key>"] = [{id, secs:[...]}]).

القواعد:
  1. كل ملف متن لازم له مدخل في الفهرس بنفس رقم المجلد.
  2. عدد secs في المدخل = عدد صفوف الملف. صفر فرق.
  3. عنوان الفهرس لازم يكون بادئة لعنوان المتن (الفهرس بيقص عند 70 حرفا).

الاستخدام: zsi_volume_gate.py <assets_dir> [key ...]
"""
import json
import lzma
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import search_index_build as sb  # noqa: E402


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
    want = set(sys.argv[2:])
    files = sorted(f for f in os.listdir(assets) if f.endswith('.lzma') and not f.endswith('_idx.lzma'))
    books = {}
    for f in files:
        m = re.match(r'^([A-Za-z]+)0*(\d+)$', f[:-5])
        if not m:
            continue
        base, num = m.group(1), int(m.group(2))
        if want and base not in want:
            continue
        books.setdefault(base, []).append((num, f))
    bad = 0
    for base in sorted(books):
        idx_path = os.path.join(assets, base + '_idx.lzma')
        key, arr = read_index(idx_path) if os.path.isfile(idx_path) else (None, [])
        vols = {int(v.get('id', 0)): v.get('secs', []) for v in arr}
        body = {}
        for num, f in sorted(books[base]):
            k, pairs = sb.parse_payload(os.path.join(assets, f))
            body[num] = [(str(p[0]) if p else '') for p in (pairs or [])]
        missing = sorted(set(body) - set(vols))
        extra = sorted(set(vols) - set(body))
        print('== %s  files=%d  index_vols=%d' % (base, len(body), len(vols)))
        if missing:
            print('   MISSING-IN-INDEX %d vols -> %s' % (len(missing), missing))
            bad += len(missing)
        if extra:
            print('   INDEX-WITHOUT-FILE %d -> %s' % (len(extra), extra))
            bad += len(extra)
        for num in sorted(set(body) & set(vols)):
            b = [' '.join(x.split()) for x in body[num]]
            s = [' '.join(str(x).split()) for x in vols[num]]
            if len(b) != len(s):
                print('   vol %d: body=%d index=%d diff=%d' % (num, len(b), len(s), len(b) - len(s)))
                bad += 1
                continue
            cut = sum(1 for x in range(len(b)) if s[x] != b[x])
            notpref = [x + 1 for x in range(len(b)) if s[x] != b[x] and not b[x].startswith(s[x])]
            if cut:
                print('   vol %d: same %d/%d · diff %d · not-a-prefix %d %s'
                      % (num, len(b) - cut, len(b), cut, len(notpref), notpref[:5]))
    print('GATE-VOLUMES %s' % ('OK' if bad == 0 else 'FAIL %d' % bad))
    return 0 if bad == 0 else 1


if __name__ == '__main__':
    sys.exit(main())
