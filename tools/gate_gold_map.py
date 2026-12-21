#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_gold_map.py — خريطة الذهب نفسها تخضع لبوابة: لو الـgold غلط، كل رقم بعده غلط وبيبان صح.

مقاس (٢١ ديسمبر ٢٠٢٦): gold_map أول نسخة كان ١٥ صف بـ١٠ `chapter_id` فريد، ٥ صفوف كلهم `bidaya:1`
(H01 بخاري · H02 بداية · H03 موطأ · H15 موطأ) — الاقتباس اتلقط في كتاب تاني غير كتاب السؤال.
البوابة دي بترفض: book_id مش من كتاب السؤال · chapter_id مش موجود في الشجرة · عنوان الباب مش
بيشترك في كلمة مع hint · صف مكرّر · chapter_id واحد بيغطي أغلب الصفوف (توقيع «كله على الباب الأول»).

  python3 tools/gate_gold_map.py gold_map.tsv --tree app/src/main/assets/vol/data/oi_lz
  python3 tools/gate_gold_map.py --canary
"""
import csv
import os
import re
import sys
import tempfile

DIA = re.compile(r'[\u064B-\u0652\u0670\u0640]')
# 2026-12-21 (أمر main): «باب فرض الجمعة» عدّى مقابل «باب فرض صدقة الفطر» لأن المشترك كان
# «باب» و«فرض». الكلمات دي هيكلية (بتتكرر في آلاف العناوين) فمش دالة على موضوع.
STOP = {'باب', 'كتاب', 'فصل', 'مسألة', 'حديث', 'ذكر', 'ما', 'جاء', 'في', 'من', 'على', 'عن',
        'كان', 'الذي', 'هذا', 'وهو', 'قال', 'فرض', 'وقال', 'عنه', 'عنها', 'عليه', 'بين'}


def norm(s):
    s = DIA.sub('', s or '')
    s = s.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ى', 'ي').replace('ة', 'ه')
    return re.sub(r'\s+', ' ', re.sub(r'[^\w\s]', ' ', s)).strip()


def words(s):
    return {w for w in norm(s).split() if len(w) > 3 and w not in STOP}


def check(path, tree):
    bad = []
    rows = list(csv.DictReader(open(path, encoding='utf-8'), delimiter='\t'))
    if not rows:
        return ['الملف فاضي'], rows
    seen = {}
    chap = {}
    for r in rows:
        qid = r.get('qid', '')
        if qid in seen:
            bad.append('صف مكرّر: %s' % qid)
        seen[qid] = 1
        bid = (r.get('book_id') or '').strip()
        cid = (r.get('chapter_id') or '').strip()
        if not bid or not cid:
            continue                      # unmatched مسموح
        chap[cid] = chap.get(cid, 0) + 1
        # ١) book_id لازم يبدأ بمفتاح كتاب السؤال
        keys = [k for k in (r.get('keys_resolved') or '').split(',') if k]
        if keys and not any(bid.startswith(k) for k in keys):
            bad.append('%s: book_id=%s مش من كتاب السؤال (%s)' % (qid, bid, ','.join(keys)))
        # ٢) chapter_id موجود في الشجرة
        key, _, _idx = cid.partition(':')
        if tree and not (os.path.exists(os.path.join(tree, key + '_idx.lzma'))):
            bad.append('%s: chapter_id=%s — المفتاح مش في الشجرة' % (qid, cid))
        # ٣) عنوان الباب بيشترك في كلمة مع hint
        ct = words(r.get('section_title') or r.get('chapter_title', ''))
        sh = words(r.get('section_hint', ''))
        if ct and sh and not (ct & sh):
            bad.append('%s: chapter_title مش بيشترك في كلمة مع section_hint' % qid)
    matched = sum(1 for r in rows if (r.get('chapter_id') or '').strip())
    if matched and chap:
        top = max(chap.values())
        if top >= max(3, int(0.5 * matched)):
            bad.append('chapter_id واحد بيغطي %d من %d صف — توقيع «كله على الباب الأول»' % (top, matched))
    return bad, rows


def main():
    if '--canary' in sys.argv:
        fd, p = tempfile.mkstemp(suffix='.tsv')
        with os.fdopen(fd, 'w', encoding='utf-8') as f:
            w = csv.writer(f, delimiter='\t')
            w.writerow(['qid', 'book_id', 'chapter_id', 'chapter_title', 'section_title', 'section_hint', 'keys_resolved'])
            w.writerow(['H01', 'bidaya01', 'bidaya:1', 'مقدمة', 'مقدمة', 'باب زكاة الفطر', 'bk1681'])
            w.writerow(['H01', 'bidaya01', 'bidaya:1', 'مقدمة', 'مقدمة', 'باب زكاة الفطر', 'bk1681'])
            # الحالة اللي main طلبها: عنوانين بيتشاركوا في «باب» و«فرض» بس
            w.writerow(['H02', 'bk168101', 'bk1681:2', 'باب فرض الجمعة', 'باب فرض الجمعة', 'باب فرض صدقة الفطر', 'bk1681'])
        bad, _ = check(p, None)
        os.unlink(p)
        if len(bad) >= 4:
            print('CANARY PASS — %d عيب متمسك: %s' % (len(bad), bad[0]))
            return 0
        print('CANARY FAIL — البوابة عدّت على خريطة غلط')
        return 1
    args = [a for a in sys.argv[1:] if not a.startswith('--')]
    tree = 'app/src/main/assets/vol/data/oi_lz'
    if '--tree' in sys.argv:
        tree = sys.argv[sys.argv.index('--tree') + 1]
        args = [a for a in args if a != tree]
    if not args:
        print('usage: gate_gold_map.py <gold_map.tsv> [--tree DIR] | --canary')
        return 2
    bad, rows = check(args[0], tree)
    print('GOLD rows=%d matched=%d' % (len(rows), sum(1 for r in rows if (r.get('chapter_id') or '').strip())))
    if bad:
        for b in bad:
            print('::error::' + b)
        return 1
    print('GOLD_MAP_OK')
    return 0


if __name__ == '__main__':
    sys.exit(main())
