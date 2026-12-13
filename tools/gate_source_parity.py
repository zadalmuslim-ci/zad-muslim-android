#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G230 — بوابة «المشحون = مصدره المعلن» (حروف + تغطية نوافذ + تكافؤ نصي).

ليه موجودة
----------
مقيس ٢٠٢٦-١٢-١٣: `ola` (مسند أحمد) كان مشحونًا بـ٦٬٧١٢٬١٠٨ حرفًا مقابل ٧٬٨٧٩٬٠٦٦ في مصدره
المعلن (−14.8%)، وترتيب صفوفه مبعثر، و٦٦٬٥٥٣ مقطع 8-gram فيه مش في المصدر (وصلات صفوف بعد حذف).
ولا بوابة في الشجرة كانت بتقارن المشحون بمصدره أصلًا: `content_build.py gate` بيقيس كتب مجلد العمل
وقت البناء، وبعد الدمج مفيش حاجة بتفتش الملف المشحون تاني.

الحكم لكل كتاب عندنا مصدره في `--work/src/<key>.txt`:
  1) فرق الحروف (بعد تجريد التشكيل، حروف عربية فقط) ≤ 1.0% من المصدر.
  2) تغطية النوافذ: ٢٠٠ نافذة عشوائية بطول ١٥٠ حرفًا من المشحون، لازم ≥ 95% منها موجود في المصدر.
صفر كتاب عنده مصدر = MISSING (فشل)، مش نجاح.

الاستخدام:
  gate_source_parity.py --work /tmp/w_fix2 --tree /tmp/spell2
  gate_source_parity.py --canary --tree /tmp/spell2
"""
import argparse
import glob
import json
import lzma
import os
import random
import re
import shutil
import subprocess
import sys
import tempfile

HAR = re.compile('[\u064B-\u0652\u0670\u0653-\u0655\u06D6-\u06ED]')
AR = re.compile('[\u0621-\u06D3]')
KEYRE = re.compile(r'DB\.oi\["([^"]+)"\]\s*=\s*\[')
LETTER_TOL = 0.01
WINDOW_TOL = 0.95
WIN = 150
NWIN = 200


def balanced(txt, start):
    depth = 0
    ins = False
    esc = False
    for i in range(start, len(txt)):
        c = txt[i]
        if ins:
            if esc:
                esc = False
            elif c == '\\':
                esc = True
            elif c == '"':
                ins = False
        else:
            if c == '"':
                ins = True
            elif c == '[':
                depth += 1
            elif c == ']':
                depth -= 1
                if depth == 0:
                    return txt[start:i + 1]
    return None


def rows_of(path):
    raw = lzma.open(path).read().decode('utf-8', 'replace')
    out = []
    for m in KEYRE.finditer(raw):
        arr = balanced(raw, raw.index('[', m.end() - 1))
        if arr:
            out += json.loads(arr)
    return out


def norm(s):
    return ''.join(AR.findall(HAR.sub('', s)))


def book_letters(files):
    n = 0
    for f in files:
        for row in rows_of(f):
            a = row[0] if len(row) > 0 else ''
            b = row[1] if len(row) > 1 else ''
            n += len(norm((a or '') + (b or '')))
    return n


def shipped_files(oi_dir, key):
    out = []
    for f in sorted(os.listdir(oi_dir)):
        if not f.endswith('.lzma') or f.endswith('_idx.lzma'):
            continue
        stem = f[:-5]
        if stem.startswith(key) and (stem[len(key):] == '' or stem[len(key):].isdigit()):
            out.append(os.path.join(oi_dir, f))
    return out


def check(work, tree):
    src_dir = os.path.join(work, 'src')
    oi_dir = os.path.join(tree, 'app/src/main/assets/vol/data/oi_lz')
    keys = sorted(f[:-4] for f in os.listdir(src_dir) if f.endswith('.txt'))
    if not keys:
        return None, []
    rows = []
    for k in keys:
        files = shipped_files(oi_dir, k)
        if not files:
            rows.append((k, None, None, None, 'MISSING-FILE'))
            continue
        src = norm(open(os.path.join(src_dir, k + '.txt'), encoding='utf-8', errors='replace').read())
        ship = ''.join(norm(((r[0] if len(r) > 0 else '') or '') + ((r[1] if len(r) > 1 else '') or ''))
                       for f in files for r in rows_of(f))
        if not src:
            rows.append((k, 0, 0, None, 'EMPTY-SOURCE'))
            continue
        dl = (len(ship) - len(src)) / float(len(src))
        random.seed(17)
        if len(ship) > WIN:
            wins = [ship[i:i + WIN] for i in sorted(random.sample(range(len(ship) - WIN), min(NWIN, len(ship) - WIN)))]
            cov = sum(1 for w in wins if w in src) / float(len(wins))
        else:
            cov = 1.0 if ship in src else 0.0
        ok = abs(dl) <= LETTER_TOL and cov >= WINDOW_TOL
        rows.append((k, len(src), len(ship), (dl, cov), 'ok' if ok else 'FAIL'))
    return keys, rows


def report(keys, rows):
    bad = [r for r in rows if r[4] != 'ok']
    if not keys:
        print('G230 FAIL: MISSING — صفر كتاب عنده مصدر في src/ (صفر مدخلات مش نجاح)')
        return 1
    for k, sl, sh, dc, st in rows:
        if dc is None:
            print('  %-12s %s' % (k, st))
        else:
            print('  %-12s source=%-9d shipped=%-9d delta=%+6.2f%% window_cov=%5.1f%% %s'
                  % (k, sl, sh, 100.0 * dc[0], 100.0 * dc[1], st))
    if bad:
        print('G230 FAIL: books=%d bad=%d' % (len(keys), len(bad)))
        return 1
    print('G230 ok: books=%d delta<=%.0f%% window_cov>=%.0f%%' % (len(keys), LETTER_TOL * 100, WINDOW_TOL * 100))
    return 0


def canary(tree):
    """يستخرج ola القديم (قبل إعادة البناء) ويشغّل البوابة عليه ⇒ لازم تحمرّ."""
    tmp = tempfile.mkdtemp(prefix='g230-')
    try:
        oi = os.path.join(tmp, 'app/src/main/assets/vol/data/oi_lz')
        os.makedirs(oi)
        old = subprocess.run(['git', '-C', tree, 'show', '2a38d606:app/src/main/assets/vol/data/oi_lz/ola01.lzma'],
                             capture_output=True)
        if old.returncode != 0:
            print('G230 canary: مش قادر أجيب ola القديم من git')
            return 1
        open(os.path.join(oi, 'ola01.lzma'), 'wb').write(old.stdout)
        work = os.path.join(tmp, 'w')
        os.makedirs(os.path.join(work, 'src'))
        shutil.copyfile('/tmp/w_fix2/src/ola.txt', os.path.join(work, 'src', 'ola.txt'))
        keys, rows = check(work, tmp)
        rc = report(keys, rows)
        print('G230 canary step1: الملف القديم (2a38d606) ⇒ rc=%d (المطلوب 1 = حمرّت)' % rc)
        if rc != 1:
            return 1
        keys, rows = check(work, tree)
        rc2 = report(keys, rows)
        print('G230 canary step2: الملف الحالي ⇒ rc=%d (المطلوب 0 = عدّى)' % rc2)
        return 0 if rc2 == 0 else 1
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--work', default='')
    ap.add_argument('tree_pos', nargs='?', default=None)
    ap.add_argument('--tree', default=os.environ.get('ZAD_TREE') or '.')
    ap.add_argument('--canary', action='store_true')
    a = ap.parse_args()
    if a.tree_pos:
        a.tree = a.tree_pos
    if a.canary:
        return canary(a.tree)
    if not a.work:
        raise SystemExit('لازم --work (مجلد فيه src/<key>.txt) أو --canary')
    keys, rows = check(a.work, a.tree)
    return report(keys, rows)


if __name__ == '__main__':
    sys.exit(main())
