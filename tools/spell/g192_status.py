#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G192 الجديدة — تعدّ الصفوف `applied` بس.

العيب اللي اتصلح (تحليل ١٤ ديسمبر ٢٠٢٦ على `051783b2`):
`spelling_log.csv` كان بيقرأ كأنه **سجل تنفيذ**، وهو **قائمة توقعات**. البوابة كانت بتعدّ
كل صف نصّه لسه فيه الكلمة القديمة على إنه «كلمة رجعت غلط»، والواقع إن ٢٠١ من ٢١٣ صف
المصحّح فيهم **مش موجود أصلًا** في الفقرة ولا في اللي قبلها ولا اللي بعدها — يعني ما اشتغلوش،
مش رجعوا.

القاعدة الجديدة:
  * الصف بيقول عن نفسه: `status` ∈ applied · pending · rejected-by-ratio · excluded-by-policy.
  * **`applied` بس** هو اللي البوابة بتقيسه: لو الكلمة القديمة رجعت في نصّه ⇒ فشل.
  * `pending` **مش فشل** (ما اشتغلتش، ده شغل ناقص مش تراجع).
  * `rejected-by-ratio` قرار مقيس (الكلمة الصح أقل من ٢٠:١) ⇒ متتقاسش.
  * `excluded-by-policy` (كتب الحديث) ⇒ متتقاسش.
  * صف بلا `status` = **فشل إعداد**، مش تخطّي: البوابة تقول إن العمود ناقص.

التركيب في `tools/gates.py`: استبدل جسم `G192` بالدالة اللي تحت، والكاناري يفضل زي ما هو
(بس يتزوّد عمود `status` في اللوج المصنوع).
"""
import collections
import json
import lzma
import os
import re

AR_LETTERS = 'ءآأؤإئابةتثجحخدذرزسشصضطظعغفقكلمنهوىي'
ALLOWED = {'applied', 'pending', 'rejected-by-ratio', 'excluded-by-policy'}


def G192(root):
    log = os.path.join(root, 'spelling_log.csv')
    if not os.path.isfile(log):
        return None, "spelling_log.csv مش موجود — مفيش لوج تصحيحات يتقاس"
    head = open(log, encoding='utf-8').readline().rstrip('\n').split(',')
    if 'status' not in head:
        return False, ("spelling_log.csv مفيهوش عمود status — البوابة متقدرش تفرّق بين "
                       "«رجعت» و«ما اشتغلتش». العمود إلزامي.")
    si = head.index('status')
    want = collections.defaultdict(set)
    unknown = 0
    for line in open(log, encoding='utf-8'):
        f = line.rstrip('\n').split(',')
        if len(f) <= si or '/oi_lz/' not in f[0]:
            continue
        s = f[si].strip()
        if s not in ALLOWED:
            unknown += 1
            continue
        if s != 'applied':
            continue
        try:
            para = int(f[1])
        except ValueError:
            continue
        want[f[0]].add((para, f[3]))
    if unknown:
        return False, "%d صف بـstatus مش معروف — لازم واحد من %s" % (unknown, sorted(ALLOWED))
    if not want:
        # صفر applied مش «مش مقيس»: مفيش تصحيح متنفّذ يتقاس. بنقول العدد ونعدّي،
        # بس الرسالة بتفضل تقول كام صف لسه pending عشان محدش يفهم الأخضر على إنه خلاص.
        pend = 0
        for line in open(log, encoding='utf-8'):
            f = line.rstrip('\n').split(',')
            if len(f) > si and '/oi_lz/' in f[0] and f[si].strip() == 'pending':
                pend += 1
        return True, "0 صف applied — مفيش تصحيح متنفّذ يتقاس · pending=%d (شغل ناقص مش تراجع)" % pend
    bad = []
    for path, words in sorted(want.items()):
        full = os.path.join(root, path)
        if not os.path.exists(full):
            bad.append((path, 'الملف مش موجود'))
            continue
        raw = lzma.decompress(open(full, 'rb').read()).decode('utf-8', 'replace')
        m = re.search(r'DB\.oi\["[^"]+"\]\s*=\s*(\[.*\]);?\s*$', raw.strip(), re.S)
        if not m:
            bad.append((path, 'مفيش صفوف'))
            continue
        rows = json.loads(m.group(1))
        for para, w in words:
            body = rows[para][1] if para < len(rows) and len(rows[para]) > 1 else ''
            if re.search(r'(?<![' + AR_LETTERS + r'])' + re.escape(w) + r'(?![' + AR_LETTERS + r'])', body):
                bad.append((path + ':' + str(para), w))
    if bad:
        return False, ("%d كلمة applied رجعت غلط: " % len(bad)
                       + " · ".join("%s ← %s" % (p, w) for p, w in bad[:5]))
    return True, "%d ملف · %d صف applied لسه مصحح" % (len(want), sum(len(v) for v in want.values()))
