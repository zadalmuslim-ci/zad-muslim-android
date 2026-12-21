#!/usr/bin/env python3
# © زاد المسلم · 2026
"""بوابة: ممنوع رقم مكتوب بالإيد في نص بيظهر للمستخدم.

السبب المقيس (2026-12-12): `OiLib.kt:342` كان بيقول للمستخدم «(٣٣٩ ميجا)» و`CorpusImport.kt:194` «فيه ١٧٢٤ ملف».
الاتنين أرقام مش بتاعة أي حزمة موجودة، والاتنين نصوص على الشاشة — فلو الحزمة اتغيّرت، الشاشة بتفضل تكدب.
القاعدة: أي رقم زي ده بياخد قيمته من `CorpusImport.BYTES` / `CorpusImport.ENTRIES`، مش حرف.

بيفحص سطور الكود **بعد شيل التعليقات** فقط (التعليقات مسموح فيها الرقم كسياق تاريخي).

    python3 tools/gate_display_numbers.py <tree>
"""
import glob
import os
import re
import sys

#  مش كفاية: 0.17241 فيه 1724 جوّاه. لازم حدود رقمية على الجانبين.
BAD = [(re.compile(r"٣٣٩\s*ميجا"), "حجم الحزمة القديم مكتوب بالإيد"),
       (re.compile(r"\b339\s*ميجا"), "حجم الحزمة القديم مكتوب بالإيد"),
       (re.compile(r"(?<![\d.])1724(?![\d.])"), "عدد مداخل مكتوب بالإيد"),
       (re.compile(r"(?<![\d.])١٧٢٤(?![\d.])"), "عدد مداخل مكتوب بالإيد")]


def strip_comments(line):
    # نص فيه // مش تعليق — بنشيل من أول // اللي برّه علامات التنصيص
    out = []
    inq = False
    i = 0
    while i < len(line):
        c = line[i]
        if c == '"' and (i == 0 or line[i - 1] != '\\'):
            inq = not inq
        if not inq and c == '/' and i + 1 < len(line) and line[i + 1] == '/':
            break
        out.append(c)
        i += 1
    return ''.join(out)


def main() -> int:
    # 2026-12-21 (main): كاناري في الاتجاهين — شجرة نضيفة تعدّي، وعيب مزروع يحمر.
    if '--canary' in sys.argv:
        import canary_planted
        return canary_planted.run('gate_display_numbers')
    root = sys.argv[1] if len(sys.argv) > 1 else '.'
    hits = []
    for f in sorted(glob.glob(os.path.join(root, 'app/src/main/java/**/*.kt'), recursive=True)):
        src = open(f, encoding='utf-8', errors='replace').read()
        # شيل تعليقات الكتل
        src = re.sub(r'/\*.*?\*/', '', src, flags=re.S)
        for no, line in enumerate(src.splitlines(), 1):
            code = strip_comments(line)
            for rx, why in BAD:
                m = rx.search(code)
                if m:
                    hits.append("%s:%d: «%s» — %s" % (f, no, m.group(0), why))
    if hits:
        print("FAIL: رقم مكتوب بالإيد في نص معروض للمستخدم — لازم ياخد قيمته من CorpusImport:")
        for h in hits:
            print("  " + h)
        return 1
    print("OK: صفر رقم حزمة مكتوب بالإيد في نصوص التطبيق")
    return 0


if __name__ == '__main__':
    sys.exit(main())
