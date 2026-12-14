#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G192 — بوابة «التصحيحات اللي رجعت غلط»، بعد إعادة التصنيف على المصدر (١٤ ديسمبر ٢٠٢٦).

خلفية العيب اللي اتصلح:
  `spelling_log.csv` كان بيقرأ كأنه **سجل تنفيذ**، وهو **قائمة توقعات**. البوابة القديمة كانت
  بتعدّ كل صف نصّه لسه فيه الكلمة القديمة على إنه «كلمة رجعت غلط» — والنتيجة ٢١٨ «عطل».
  المقارنة بالمصدر (١١ ملف، ٤٥ صف) قالت إن **٨١ موضع من ٨١** المصدر فيهم بنفس الصيغة المشحونة،
  يعني النص المشحون صح والمصحّح هو الغلط. فالـ٢١٨ مكانوش أعطال.

الحالات السبع، وكل واحدة ليها معنى واحد:
  applied               التصحيح متنفّذ في النص (الكلمة المصححة موجودة في الفقرة).
                        **دي الوحيدة اللي البوابة بتقيسها**: لو الكلمة القديمة رجعت في نصّها ⇒ فشل.
  pending               اتقارن بالمصدر والمصدر **خالف** المشحون ⇒ تصحيح مستحق. **دلوقتي = ٠.**
  rejected-by-source    اتقارن بالمصدر والمصدر **طابق** المشحون ⇒ التصحيح المقترح غلط. متتقاسش.
  rejected-by-ratio     الكلمة «الصح» أقل من ٢٠:١ في المدونة ⇒ قرار مقيس. متتقاسش.
  unmeasured            مصدره مش موجود (x08504 · okf01 · x08501) ⇒ **مش مقيس**، ومتقولش عليه صح ولا غلط.
  excluded-by-policy    كتب الحديث/الأذكار ⇒ خارج نطاق التصحيح. متتقاسش.
  stale                 الصف نفسه بايظ: الكلمة القديمة مش في الفقرة المسجّلة ولا في الملف.
                        العمود `note` بيقول السبب (fix-elsewhere · word-elsewhere · absent-from-file).

القواعد:
  * قيمة `status` مش من السبع ⇒ **فشل إعداد**، مش تخطّي (و`appliedd` أخطر من الغياب).
  * العمود نفسه ناقص ⇒ فشل.
  * السطر بيطبع **كل** العدادات دايمًا — `unmeasured` و`stale` عمرهم ما يتخفّوا ورا أخضر.
"""
import collections
import json
import lzma
import os
import re

AR_LETTERS = 'ءآأؤإئابةتثجحخدذرزسشصضطظعغفقكلمنهوىي'
STATUSES = ('applied', 'pending', 'rejected-by-source', 'rejected-by-ratio',
            'unmeasured', 'excluded-by-policy', 'stale')
MEASURED = ('applied',)


def _counts(log, si, ni):
    c = collections.Counter()
    notes = collections.Counter()
    for line in open(log, encoding='utf-8'):
        f = line.rstrip('\n').split(',')
        if len(f) <= si or '/oi_lz/' not in f[0]:
            continue
        c[f[si].strip()] += 1
        if len(f) > ni and f[si].strip() == 'stale':
            notes[f[ni].strip() or '?'] += 1
    return c, notes


def _line(c, notes):
    parts = ['%s=%d' % (k, c.get(k, 0)) for k in STATUSES]
    if notes:
        parts.append('stale(' + ' · '.join('%s=%d' % (k, v) for k, v in sorted(notes.items())) + ')')
    return ' · '.join(parts)


LAYER_DIR = os.path.join('app', 'src', 'main', 'assets', 'vol', 'data', 'oi_fix')


def _layer_edits(root):
    """عدد تعديلات الطبقة الإملائية فوق نص الكتب (صفر = مفيش طبقة)."""
    d = os.path.join(root, LAYER_DIR)
    if not os.path.isdir(d):
        return 0
    n = 0
    for f in sorted(os.listdir(d)):
        if f.startswith('_') or not f.endswith('.json'):
            continue
        try:
            n += len(json.load(open(os.path.join(d, f), encoding='utf-8')).get('edits') or [])
        except Exception:
            n += 1
    return n


def G192(root):
    # البوابة الأولى: مفيش طبقة إملاء فوق نص الكتب. كل تعديل مش مقارن بمصدره تغيير لنص الكتاب
    # (٢٬٢٥٧ من ٢٬٣٦٧ اتقاسوا والمصدر كان فيهم بالصيغة الأصلية — tools/spell/LAYER_REMOVED.md).
    n = _layer_edits(root)
    if n:
        return False, ("طبقة إملاء فوق نص الكتب: %d تعديل في oi_fix — نص الكتاب لازم يطابق مصدره. "
                       "شوف tools/spell/LAYER_REMOVED.md" % n)
    log = os.path.join(root, 'spelling_log.csv')
    if not os.path.isfile(log):
        return None, "spelling_log.csv مش موجود — مفيش لوج تصحيحات يتقاس"
    head = open(log, encoding='utf-8').readline().rstrip('\n').split(',')
    if 'status' not in head:
        return False, ("spelling_log.csv مفيهوش عمود status — البوابة متقدرش تفرّق بين "
                       "«رجعت» و«ما اشتغلتش» و«المصدر خالف». العمود إلزامي.")
    si = head.index('status')
    ni = head.index('note') if 'note' in head else -1

    c, notes = _counts(log, si, ni)
    unknown = [k for k in c if k not in STATUSES]
    if unknown:
        return False, ("%d صف بـstatus مش معروف: %s — لازم واحد من %s"
                       % (sum(c[k] for k in unknown), ' · '.join(sorted(unknown)[:4]), list(STATUSES)))

    want = collections.defaultdict(set)
    for line in open(log, encoding='utf-8'):
        f = line.rstrip('\n').split(',')
        if len(f) <= si or '/oi_lz/' not in f[0]:
            continue
        if f[si].strip() not in MEASURED:
            continue
        try:
            para = int(f[1])
        except ValueError:
            continue
        want[f[0]].add((para, f[3]))

    summary = _line(c, notes)

    if not want:
        return True, "0 صف applied — مفيش تصحيح متنفّذ يتقاس · " + summary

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
                       + " · ".join("%s ← %s" % (p, w) for p, w in bad[:5])
                       + ' ‖ ' + summary)
    return True, ("%d ملف · %d صف applied لسه مصحح ‖ " % (len(want), sum(len(v) for v in want.values()))
                  + summary)
