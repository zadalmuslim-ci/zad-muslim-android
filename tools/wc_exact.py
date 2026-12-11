#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""عدّ الكلمات بالتعريف الرسمى — ملف واحد مستقل، بايثون ٣ قياسى، بلا مكتبات.
الاستخدام:  python3 wc_exact.py b044_mustalah_final5.js b001_final3_34_files.txt
التعريف: كلمة = رمز مفصول بمسافة (أى whitespace) وفيه حرف عربى واحد على الأقل بعد شيل التشكيل والتطويل.
"""
import sys, re, json

TASH = re.compile('[\u064B-\u0652\u0670\u0640]')   # تشكيل + تطويل (بيتشال قبل العدّ)
ARAB = re.compile('[\u0621-\u064A]')                # حرف عربى (بيتحسب وجوده فى الرمز)

def words(text):
    """عدد الكلمات فى نص واحد."""
    t = TASH.sub('', text or '')
    return sum(1 for tok in t.split() if ARAB.search(tok))

def read_entries(path):
    """يرجّع [(اسم, عنوان, نص)] من أى من صيغتين: DB.mustalah=[{t,m}] أو DB.asd[1]=[[t,x]]"""
    s = open(path, encoding='utf-8').read()
    out = []
    if 'DB.mustalah' in s:
        i = s.index('['); j = s.rindex(']')
        for e in json.loads(s[i:j + 1]):
            out.append(('mustalah', e.get('t', ''), e.get('m', '')))
        return out
    parts = re.split(r'^===== FILE: (\S+) =====$', s, flags=re.M)
    for k in range(1, len(parts), 2):
        name, body = parts[k], parts[k + 1]
        for m in re.finditer(r'\[\[(.*?)\]\]', body, re.S):
            try:
                arr = json.loads('[[' + m.group(1) + ']]')
            except Exception:
                continue
            for t, x in arr:
                out.append((name, t, x))
    return out

def main():
    tot_e = tot_w = 0
    per = {}
    for p in sys.argv[1:]:
        es = read_entries(p)
        w = sum(words(x) for _, _, x in es)
        per[p] = (len(es), w)
        tot_e += len(es); tot_w += w
        print('%-32s إدخالات=%-6d كلمات=%d' % (p, len(es), w))
    print('-' * 60)
    print('الإجمالى: إدخالات=%d · كلمات=%d' % (tot_e, tot_w))
    # جدول لكل ملف فرعى لو الملف مجمّع
    for p in sys.argv[1:]:
        es = read_entries(p)
        if len({n for n, _, _ in es}) > 1:
            print('\nلكل ملف:')
            g = {}
            for n, _, x in es:
                a, b = g.get(n, (0, 0))
                g[n] = (a + 1, b + words(x))
            for n in sorted(g):
                print('  %-14s إدخالات=%-5d كلمات=%d' % (n, g[n][0], g[n][1]))

if __name__ == '__main__':
    main()
