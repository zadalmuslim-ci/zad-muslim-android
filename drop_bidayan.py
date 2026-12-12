#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""حذف «البداية والنهاية» (bidayan) بأمر محمد الصريح (١٢/١٢ ٠١:٥٠ و٠١:٥١ «نهائيًا واي فضلات تخصه»)،
وتسجيله في سجل الحذف **بالمصدر** مش بالمفتاح، وتوسيع G133 يمنع رجوع نفس المصدر بمفتاح جديد.
"""
import glob
import io
import json
import os
import re
import subprocess

A = 'app/src/main/assets'
CAT = os.path.join(A, 'oi_books.json')
SRC = '0774IbnKathir.Bidaya.Shamela0004445'
KEY = 'bidayan'

# ١) الملفات
files = sorted(glob.glob(os.path.join(A, 'vol/data/oi_lz/bidayan*.lzma')))
print('files:', len(files), [os.path.basename(f) for f in files][:3], '…')
for f in files:
    subprocess.run(['git', 'rm', '-q', '-f', f], check=True)

# ٢) البصمات في Integrity.kt
p = 'app/src/main/java/com/zadmuslim/app2/Integrity.kt'
lines = io.open(p, encoding='utf-8').read().split('\n')
keep, dropped = [], 0
for ln in lines:
    if '"vol/data/oi_lz/bidayan' in ln or '"vol/data/oi_lz/bidayan_idx' in ln:
        dropped += 1
        continue
    keep.append(ln)
io.open(p, 'w', encoding='utf-8').write('\n'.join(keep))
print('pins dropped:', dropped)

# ٣) صف الكتالوج
raw = io.open(CAT, encoding='utf-8').read()
d = json.loads(raw)
assert json.dumps(d, ensure_ascii=False, indent=1) == raw
before = len(d['books'])
d['books'] = [b for b in d['books'] if b['key'] != KEY]
print('catalog rows: %d -> %d' % (before, len(d['books'])))
io.open(CAT, 'w', encoding='utf-8').write(json.dumps(d, ensure_ascii=False, indent=1))

# ٤) السجل
reg = io.open('tools/REMOVED.tsv', encoding='utf-8').read()
if 'book_bidaya_nihaya_bidayan' not in reg:
    reg += ('book_bidaya_nihaya_bidayan\t«البداية والنهاية» — ابن كثير — نسخة OpenITI (bidayan)\tbook\t2026-12-12\t'
            'محمد ١٢ ديسمبر ٠١:٥٠:٣٨ «احذف البداية والنهاية وشرحها وعرفني» + ٠١:٥١:٥٠ «احذف البداية والنهاية نهائيًا واي فضلات تخصه»\t'
            'gone\t'
            'نسخة تالتة من نفس الكتاب بمفتاح تاني: ٢١ مجلدًا + فهرس، مصدرها OpenITI ' + SRC + ' (Shamela0004445). '
            'دخلت في 2067eda (١٢/١٢ ٠٦:٢٤) بعد ما 4713371 (٠١:٥٢) حذف نسخة bid — يعني أمر محمد اتنفّذ على نسختين '
            'ورجعت التالتة بعد ساعتين ونص. اتشالت ٢١ ملف + ٢٢ بصمة + الصف. '
            'التسجيل بالمصدر مش بالمفتاح: ده اللي يمنع الرجوع رابع مرة.\n')
    io.open('tools/REMOVED.tsv', 'w', encoding='utf-8').write(reg)

paths = io.open('tools/REMOVED_PATHS.tsv', encoding='utf-8').read()
if 'book_bidaya_nihaya_bidayan' not in paths:
    add = [
        ('assets', 'file', 'app/src/main/assets/vol/data/oi_lz/bidayan*.lzma', '—', '٢٢ ملفًا (٢١ مجلدًا + فهرس)'),
        ('catalog', 'line', CAT + '::' + SRC, '—', 'أي صف كتالوج بمصدر الكتاب ده = الكتاب رجع، مهما كان مفتاحه'),
        ('pins', 'line', p + '::bidayan', '—', 'بصمة أصل لـbidayan'),
        ('pack', 'text', SRC, '—', 'المصدر مذكور في أي كود أو جدول'),
    ]
    for plane, typ, loc, where, note in add:
        paths += 'book_bidaya_nihaya_bidayan\t%s\t%s\t%s\t%s\t%s\n' % (plane, typ, loc, where, note)
    io.open('tools/REMOVED_PATHS.tsv', 'w', encoding='utf-8').write(paths)
print('register + paths updated')
