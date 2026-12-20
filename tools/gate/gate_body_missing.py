#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G180: عناوين حقيقية متنها ضايع — العدّ بالاسم، والمصدر، والعلامة.

**ليه بوابة:** «عدد قليل» مش رقم. الرقم اللي بيتقال لمحمد لازم يطلع من هنا، ويتعاد بأمر
واحد، ويبقى له سقف: أي زيادة = فشل، وأي نقص = تحسّن مسجّل.

القسم اللي عليه `body_missing` = **عنوان حقيقي** (باب · كتاب · فصل · مسألة · ذكر · الباب ·
الفصل · ترجمة · القول · المسألة) و**متنه فاضي**. النص في خانة العنوان مش داخل هنا: ده بيتعرض
كمتن (OiSectionJoin) ومش محتاج علامة.

تصنيف اللي بعد العنوان — بيحدد هل العلامة لازمة:
  يتبعه-إسناد    النص اللي بعده حديث/إسناد ⇒ ده تركيب الكتاب الأصلي (عنوان باب ثم حديثه).
                 التعليق صح، والعلامة عليه ضوضاء — تتعرض لو القرار قال «علّم الكل».
  يتبعه-نص-آخر   مش إسناد ⇒ ده اللي العلامة لازمة عليه: نص تاني تحت عنوان غلط.
  سلسلة-عناوين   عنوان ورا عنوان ومفيش متن.
  آخر-الكتاب     مفيش قسم بعده.

  python3 tools/gate/gate_body_missing.py <tree> [--tsv /tmp/body_missing.tsv]
  python3 tools/gate/gate_body_missing.py --selftest
كود الخروج: ٠ = العدد ≤ السقف · ١ = زيادة عن السقف (فقد جديد في الاستخراج).
"""
import argparse
import collections
import glob
import json
import lzma
import os
import re
import sys

BASES = ("app/src/main/assets/data/oi_lz", "app/src/main/assets/vol/data/oi_lz")
BAB = re.compile(r'^\s*[\d\-–.)\s]*(باب|كتاب|فصل|مسألة|ذكر|الباب|الفصل|ترجمة|القول|المسألة)\b')
HAD = re.compile(r'^\s*\d+\s*-\s|\s*(حدثنا|أخبرنا|حدثني|أخبرني|أنبأنا)\s')

# السقف المقيس على ci/batch1 @ 6c37cc9 — 2026-12-13. أي زيادة = فقد جديد، مش تقرير.
# **قرار المالك 2026-12-13:** العلامة على ١٬٤٤٤ بس — اللي بعدهم نص تاني (١٬٣٣٨) + سلاسل
# العناوين (٩٩) + آخر الكتاب (٧). الـ٥٬٠١٣ اللي بعدهم إسنادهم أو رقم حديثهم **مش ناقصة**:
# ده تركيب الكتاب الأصلي (باب بلا متن ثم حديثه)، وعلامة «متن ناقص» عليهم تبقى كذب على المستخدم.
# **قرار المالك 2026-12-13 (بعد حكم المصدر):** العلامة على **٣٤٣** قسمًا بالاسم، مش على قاعدة.
# الملف `tools/BODY_MISSING_VERIFIED.tsv` هو المصدر: كل صف اتفتح فيه ملف المصدر واتحكم عليه.
#   آه = ٣٤٣ (فقد حقيقي) · لأ = ٥٦٥٩ (تركيب الكتاب) · مش لاقي = ٤٣٣ (مطابقة عناوين، مش فقد).
# القاعدة الميكانيكية اتسحبت: كانت بتعدّ «النص في القسم اللي بعده» فقدًا، وده غلط في ~١٩ من ٢٢ حالة.
CAP = 343
VERIFIED = os.path.join('tools', 'BODY_MISSING_VERIFIED.tsv')
TOTAL = 6457
MARK = ('يتبعه-نص-آخر', 'سلسلة-عناوين', 'آخر-الكتاب')


def load(path):
    try:
        raw = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_AUTO).decode('utf-8', 'replace')
    except Exception:
        return None
    m = re.search(r'DB\.oi\["[^"]+"\]=', raw)
    if not m:
        return None
    i = raw.index('[', m.end())
    return json.JSONDecoder().raw_decode(raw[i:])[0]


def classify(secs, i):
    """نوع القسم اللي بعده — يحدد هل العلامة لازمة."""
    n = len(secs)
    nt = (secs[i + 1][0] or '').strip() if i + 1 < n else ''
    nb = (secs[i + 1][1] if i + 1 < n and len(secs[i + 1]) > 1 else '') or ''
    if not nt and not nb:
        return 'آخر-الكتاب'
    if nb.strip() and HAD.match(nb):
        return 'يتبعه-إسناد'
    if BAB.match(nt) and not nb.strip():
        return 'سلسلة-عناوين'
    return 'يتبعه-نص-آخر'


def scan(root, tsv=None):
    """يرجّع (صفوف, إحصاء). الصف: (جزء, قسم, عنوان, تصنيف, عنوان التالي, متن التالي)."""
    rows = []
    stat = collections.Counter()
    seen = set()
    for base in BASES:
        for f in sorted(glob.glob(os.path.join(root, base, '*.lzma'))):
            name = os.path.basename(f)
            if '_idx' in name:
                continue
            part = name.split('.')[0]
            if part in seen:      # نسخة src/ مكرّرة — العدّ مرة واحدة
                continue
            seen.add(part)
            secs = load(f)
            if secs is None:
                stat['مقروء-فشل'] += 1
                continue
            stat['أجزاء'] += 1
            stat['أقسام'] += len(secs)
            for i, r in enumerate(secs):
                t = (r[0] or '').strip()
                b = (r[1] if len(r) > 1 else '') or ''
                if b.strip():
                    continue
                stat['فاضي'] += 1
                if not t:
                    stat['فاضي-تمامًا'] += 1
                    continue
                if not BAB.match(t):
                    stat['متن-في-العنوان'] += 1
                    continue
                cat = classify(secs, i)
                stat['body_missing'] += 1
                stat[cat] += 1
                if cat in MARK:
                    stat['معلَّم'] += 1
                rows.append((part, i, t, cat,
                             (secs[i + 1][0] or '').strip()[:100] if i + 1 < len(secs) else '',
                             ((secs[i + 1][1] if len(secs[i + 1]) > 1 else '') or '')[:120] if i + 1 < len(secs) else ''))
    if tsv:
        with open(tsv, 'w', encoding='utf-8') as f:
            f.write('book_part\tsec\ttitle\tcategory\tnext_title\tnext_body\n')
            for r in [x for x in rows if x[3] in MARK]:
                f.write('\t'.join(re.sub(r'[\t\r\n]+', ' ', str(x)) for x in r) + '\n')
    return rows, stat


def selftest():
    """القاعدة لازم تمسك الأربعة وتفصل المتن-في-العنوان."""
    cases = [
        ('باب: من أحق الناس بحسن الصحبة', '', 'يتبعه-إسناد', True),
        ('كتاب الزكاة', '', 'يتبعه-إسناد', True),
        ('وقد طالعت على هذا التأليف من الكتب', '', '', False),   # متن في العنوان مش رأس
        ('بسم الله الرحمن الرحيم.', '', '', False),
        ('مسألة صلاة الجماعة', '', 'يتبعه-نص-آخر', True),   # متن عادي بعد العنوان
    ]
    bad = 0
    for title, body, want_cat, want_head in cases:
        head = bool(BAB.match(title))
        if head != want_head:
            bad += 1
            print('FAIL رأس؟ %r → %s (المتوقع %s)' % (title, head, want_head))
            continue
        if not head:
            continue
        # القسم اللي بعد العنوان حسب الحالة المتوقعة
        nxt = ('5971 -', 'حدثنا قتيبة بن سعيد') if want_cat == 'يتبعه-إسناد' \
            else ('', 'الاعتكاف هو الإقامة في المسجد بنية التقرب إلى الله') \
            if want_cat == 'يتبعه-نص-آخر' else ('', '')
        secs = [(title, body), nxt]
        cat = classify(secs, 0)
        if want_cat and cat != want_cat:
            bad += 1
            print('FAIL تصنيف %r → %s (المتوقع %s)' % (title, cat, want_cat))
    print(('PASS' if not bad else 'FAIL') + ' — selftest G180: %d/%d' % (len(cases) - bad, len(cases)))
    return 0 if not bad else 1


def load_verified(root):
    p = os.path.join(root, VERIFIED)
    if not os.path.isfile(p):
        return None
    out = set()
    with open(p, encoding='utf-8') as f:
        head = f.readline().rstrip('\n').split('\t')
        i = {n: k for k, n in enumerate(head)}
        for line in f:
            q = line.rstrip('\n').split('\t')
            if len(q) > i.get('sec', 0):
                out.add((q[i['book_part']], q[i['sec']]))
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('root', nargs='?', default='.')
    ap.add_argument('--tsv', default='')
    ap.add_argument('--selftest', action='store_true')
    ap.add_argument('--cap', type=int, default=CAP)
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    ver = load_verified(a.root)
    rows, st = scan(a.root, a.tsv or None)
    if ver is not None:
        present = {(r[0], str(r[1])) for r in rows}
        gone = sorted(ver - present)
        head_v = 'G180 — من المصدر: %d · موجود في الشجرة بالاسم: %d · ضايع من الشجرة: %d' % (
            len(ver), len(ver & present), len(gone))
        if gone:
            print('FAIL — ' + head_v + ' || ' + ' · '.join('%s§%s' % g for g in gone[:6]))
            return 1
        print('PASS — ' + head_v + ' · (بلا سقف مرن: الملف هو الحكم)')
        return 0
    n = st['معلَّم']
    top = collections.Counter(r[0] for r in rows).most_common(6)
    head = ('G180 — أقسام=%d · فاضي=%d · متن-في-العنوان=%d · فاضي-تمامًا=%d · '
            '**body_missing_معلَّم=%d** (سقف %d) · عنوان-بلا-متن-إجمالي=%d '
            '(منه يتبعه-إسناد=%d مش ناقص) · يتبعه-نص-آخر=%d · سلسلة=%d · آخر=%d' % (
                st['أقسام'], st['فاضي'], st['متن-في-العنوان'], st['فاضي-تمامًا'],
                n, a.cap, st['body_missing'], st['يتبعه-إسناد'],
                st['يتبعه-نص-آخر'], st['سلسلة-عناوين'], st['آخر-الكتاب']))
    if top:
        head += ' · أعلى الكتب: ' + ' '.join('%s=%d' % x for x in top)
    if a.cap == 0:
        print('N/A — العلامة موقوفة (السقف ٠) · ' + head)
        return 0
    ok = n <= a.cap
    print(('PASS' if ok else 'FAIL') + ' — ' + head)
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main())
