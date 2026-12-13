#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# © زاد المسلم · 2026
"""يتحقق إن بايتات `quran.js` مطابقة لمصدر مجمع الملك فهد — **وما بيعدّلش حاجة**.

**سجل القرار (2026-12-14):** النسخة القديمة من الملف ده كانت بتحوّل U+00A0 ← U+0020 في ١٩٩ موضع،
ومكتوب فيها إنه «قرار محمد». **مفيش سند من كلام محمد على ده** (اتدوّر في كل رسايله ١٠–١٤ ديسمبر:
صفر رسالة عن المسافة غير الفاصلة). ولما المصدر الرسمي اتنزّل واتقارن، طلع **المصدر نفسه عنده
U+00A0 في الـ١٩٩ موضع** — يعني الاستبدال بعّد الملف عن المصدر. فاترجّع، والملف بقى **يتحقق بس**.

  python3 tools/fix_quran_nbsp.py --tree .        # يطبع نتيجة المقارنة، صفر كتابة
كود الخروج: ٠ = مطابق · ١ = مش مطابق · ٢ = المصدر مش موجود (MISSING).
"""
import argparse
import importlib.util
import os
import sys


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    a = ap.parse_args()
    p = os.path.join(a.tree, 'tools', 'gate_quran_source.py')
    if not os.path.isfile(p):
        print('MISSING — tools/gate_quran_source.py مش في الشجرة')
        return 2
    spec = importlib.util.spec_from_file_location('g329src', p)
    m = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(m)
    ok, msg = m.gate(a.tree)
    print(('PASS ' if ok else ('MISSING ' if ok is None else 'FAIL ')) + msg)
    print('ملاحظة: الملف ده **ما بيكتبش** على quran.js — التحقق فقط. أي تعديل على النص مرفوض بلا مصدر رسمي ببصمة.')
    return 0 if ok else (2 if ok is None else 1)


if __name__ == '__main__':
    sys.exit(main())
