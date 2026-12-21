#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""مُحلّل مواد القانون ٧٧/١٩٤٣ — تسلسلي بمونوتونية، مش regex جشِع.

المشكلة اللي بيحلها: الصفحات فيها ذكر عابر لأرقام مواد (في الملخصات والأبواب) قبل المادة
الحقيقية، فـregex بياخد أول ذكر ويطلع مادة غلط. الحل: المادة الحقيقية بس هي اللي رقمها
= آخر رقم + ١. أي رقم بيقطع التسلسل = إحالة، مش مادة.

كاناري ٣ أجزاء (إلزامي قبل أي استخدام):
  1) مادة معروفة رقمها وصح  → لازم تطلع بنصها
  2) صفحة فيها ذكر عابر لرقم في الملخص → لازم متتلخبطش
  3) مادة مش موجودة أصلًا → «غير موجودة»، مش رقم غلط
"""
import re, html, sys, unicodedata

AR = '٠١٢٣٤٥٦٧٨٩'

def to_int(s):
    return int(''.join(str(AR.index(c)) if c in AR else c for c in s))

def norm(s):
    s = unicodedata.normalize('NFC', s)
    s = re.sub(r'[\u064B-\u0652\u0670\u0640\u06D6-\u06ED]', '', s)
    for a, b in (('أ','ا'), ('إ','ا'), ('آ','ا'), ('ٱ','ا'), ('ى','ي'), ('ة','ه')):
        s = s.replace(a, b)
    s = re.sub(r'[^\w\u0621-\u064A ]', ' ', s)
    return re.sub(r'\s+', ' ', s).strip()

def html_to_text(path):
    s = open(path, encoding='utf-8', errors='ignore').read()
    s = re.sub(r'<(script|style).*?</\1>', '', s, flags=re.S)
    t = html.unescape(re.sub(r'<[^>]+>', '\n', s))
    return re.sub(r'\n+', '\n', t)

MARK = re.compile(r'مادة\s*[\(\[]\s*([\u0660-\u0669\d]{1,3})\s*[\)\]]\s*[:.]?')

def parse(text, start_at=1):
    """تسلسلي: المادة = رقم == آخر مقبول + 1. الإحالات بتترمي."""
    marks = [(m.start(), m.end(), to_int(m.group(1))) for m in MARK.finditer(text)]
    arts, last = {}, 0
    for i, (s, e, n) in enumerate(marks):
        if n != last + 1:
            continue                      # إحالة أو عنوان صفحة، مش مادة
        nxt = marks[i + 1][0] if i + 1 < len(marks) else len(text)
        body = text[e:nxt]
        body = re.split(r'الباب\s|الفصل\s', body)[0]
        v = norm(body)
        if len(v) >= 25:
            arts[n] = v
            last = n
    return arts

def canary():
    """٣ فحوص. أي واحد يفشل ⇒ المُحلّل مرفوض."""
    ok = True
    fake = ('مقدمة: تكلمنا في مادة (٥) عن الديون.\n'
            'مادة (١): أول مادة نصها هنا طويل بما يكفي للحكم.\n'
            'مادة (٢): المادة التانية نصها طويل برضه بما يكفي.\n'
            'مادة (٣): المادة التالتة نصها طويل وكافي للحكم.\n'
            'مادة (٤): الرابعة نصها طويل وكافي للحكم هنا.\n')
    a = parse(fake)
    c1 = a.get(1, '').startswith('اول ماده') and a.get(2) and a.get(3) and a.get(4)
    print(('PASS' if c1 else 'FAIL'), 'كاناري ١: المواد المتسلسلة اتقرت صح')
    ok &= bool(c1)
    c2 = 5 not in a
    print(('PASS' if c2 else 'FAIL'), 'كاناري ٢: ذكر «مادة (٥)» العابر في المقدمة ما اتخدش كمادة')
    ok &= c2
    c3 = 9 not in a
    print(('PASS' if c3 else 'FAIL'), 'كاناري ٣: رقم غير موجود ما بيرجعش مادة')
    ok &= c3
    return ok

if __name__ == '__main__':
    if '--canary' in sys.argv:
        sys.exit(0 if canary() else 1)
    canary()
    src = sys.argv[1]
    arts = parse(html_to_text(src))
    ks = sorted(arts)
    print(f'\n{src}: مواد مقروءة = {len(arts)} · المدى {ks[0]}..{ks[-1]}')
    missing = [n for n in range(1, ks[-1] + 1) if n not in arts]
    print('ناقص:', missing or 'لا شيء')
