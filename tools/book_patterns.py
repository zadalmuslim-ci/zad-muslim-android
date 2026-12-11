#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""مسح أنماط عيوب الاستخراج في نصوص الكتب المشحونة.

أربعة أنماط (كلها عيوب خط استخراج، مش فروق إملائية):
  P1  الصلاة على النبي في آخر الجملة:  - ﷺ: .   (أو :» أو :" بعدها)
  P2  العبارة مكتوبة مرتين: العبارة بالحروف ثم الرمز المدمج (أو العكس)
  P3  مرجع صفحة/جزء مطبوع باقٍ في المتن: [ص: N] · [ج: N]
  P4  رمز مدمج جوّه آية قرآنية (بين ﴿ و﴾)

الاستعمال:
  python3 tools/book_patterns.py <root-or-file> [...] [--json]
بيطبع عدد كل نمط والملفات اللي فيها، وكود الخروج 1 لو فيه أي إصابة.
"""
import io, json, os, re, sys

LIG = '\ufdfa'          # ﷺ
SBT = '\ufdfe'          # ﷾
RAD = '\ufd41'          # ﵁
LIG_ALL = re.compile('[\uFD40-\uFD4F\uFDFA-\uFDFF]')
BRACKETS = {'\ufd3e', '\ufd3f'}

P1 = re.compile(r'-\s*' + LIG + r'\s*:\s*[.»"]')
P2 = re.compile(r'(?:صلى\s+الله\s+عليه\s+وسلم\s*' + LIG + '|' + LIG + r'\s*صلى\s+الله\s+عليه\s+وسلم'
                r'|سبحانه\s+وتعالى\s*' + SBT + '|' + SBT + r'\s*سبحانه\s+وتعالى)')
P3 = re.compile(r'\[(?:ص|ج)\s*:\s*[٠-٩0-9]+\s*\]')
VERSE = re.compile('\ufd3f([^\ufd3e]*)\ufd3e')

HARAKAT = re.compile('[\u064B-\u0652\u0670\u0653-\u0655\u06D6-\u06ED]')


def scan_text(txt):
    # الكشف على نص منزوع التشكيل: العبارات المكتوبة بالحروف بتيجي مشكولة،
    # فالمطابقة على الحروف وحدها. السياق اللي بيترجع كمان بلا تشكيل.
    txt = HARAKAT.sub('', txt)
    hits = {'P1': [], 'P2': [], 'P3': [], 'P4': []}
    for m in P1.finditer(txt):
        hits['P1'].append(txt[max(0, m.start() - 60):m.end() + 20])
    for m in P2.finditer(txt):
        hits['P2'].append(txt[max(0, m.start() - 60):m.end() + 20])
    for m in P3.finditer(txt):
        hits['P3'].append(txt[max(0, m.start() - 60):m.end() + 20])
    for m in VERSE.finditer(txt):
        for ch in m.group(1):
            if LIG_ALL.match(ch) and ch not in BRACKETS:
                hits['P4'].append(m.group(1)[:120])
                break
    return hits

def files_of(targets):
    out = []
    for t in targets:
        if os.path.isdir(t):
            for dp, dn, fn in os.walk(t):
                dn[:] = [d for d in dn if d not in ('build', '.git')]
                out += [os.path.join(dp, f) for f in fn if f.endswith(('.js', '.json'))]
        else:
            out.append(t)
    return sorted(set(out))

def main(argv):
    as_json = '--json' in argv
    targets = [a for a in argv if not a.startswith('--')] or ['.']
    files = files_of(targets)
    per = {}
    for p in files:
        try:
            txt = io.open(p, encoding='utf-8', errors='replace').read()
        except OSError:
            continue
        h = scan_text(txt)
        if any(h.values()):
            per[p] = {k: len(v) for k, v in h.items()}
    totals = {k: sum(v.get(k, 0) for v in per.values()) for k in ('P1', 'P2', 'P3', 'P4')}
    res = {'files_scanned': len(files), 'files_with_hits': len(per), 'totals': totals, 'per_file': per}
    if as_json:
        print(json.dumps(res, ensure_ascii=False, indent=1))
    else:
        print('# ملفات مقروءة %d · فيها إصابات %d' % (len(files), len(per)))
        for k in ('P1', 'P2', 'P3', 'P4'):
            print('  %s %d' % (k, totals[k]))
        for p, v in sorted(per.items()):
            print('   %s -> %s' % (p, v))
    return 1 if sum(totals.values()) else 0

if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
