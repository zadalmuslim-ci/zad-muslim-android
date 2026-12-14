#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""قناع الاقتباس اللي التصحيح بيستخدمه — نقطة واحدة، عشان البوابة تقدر تقارنه بقناع الفاحص.

الفكرة (١٤ ديسمبر ٢٠٢٦): عطل `olr01` حصل لأن التصحيح استخدم قناع، والفاحص بيستخدم قناع تاني.
بدل ما نصالح الاتنين، بنخلي الاتنين يتقاسوا: البوابة `gate_spell_inside_quotes.py` بتقارن
عدد الحروف المتقنّصة هنا بعدد الحروف المتقنّصة في `check_quote_spans.span_mask`.
أي اختلاف ⇒ الملف يتحجب من التصحيح ويظهر بالاسم، ومفيش تصحيح بنص القناعين.

القناع هنا **متحفظ** بنص التصميم: فاتح جديد بيقفل اللي قبله، وفاتح بلا قافل بيمتد لآخر الملف.
"""
import re

QUOTE = re.compile(r'[{﴿«}﴾»]')
PAIRS = {'{': '}', '﴿': '﴾', '«': '»'}


def quote_spans(text):
    spans = []
    for op, cl in PAIRS.items():
        opened = None
        for m in QUOTE.finditer(text):
            ch = m.group()
            if ch == op:
                if opened is not None:
                    spans.append((opened, m.start()))
                opened = m.start()
            elif ch == cl and opened is not None:
                spans.append((opened, m.start() + 1))
                opened = None
        if opened is not None:
            spans.append((opened, len(text)))
    spans.sort()
    return spans
