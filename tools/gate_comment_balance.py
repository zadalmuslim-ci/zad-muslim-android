#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_comment_balance.py — توازن تعليقات الكتلة في كوتلن، بماسح بيتخطّى النصوص.

ليه: عدّاد ساذج (`count('/*')` مقابل `count('*/')`) طلّع ٢٣ ملف سليم «غير متوازن»، لأن
`*/` و`/*` بيظهروا جوّه سلاسل ("*/" في تعبير نمطي) ومسارات. بوابة بتحمرّ على ٢٣ ملف سليم
بتعلّم الناس تتخطى الأحمر — وساعتها الحالة الحقيقية بتعدّي معاهم.

الخوارزمية: امشِ حرف حرف، وبتخطّى السلاسل ("..." و\"\"\"...\"\"\") والحروف ('...') وتعليقات السطر //.
بعد كده: /* يزيد العمق · */ ينقصه. **الحكم: العمق == 0 في آخر الملف** — مش «مايكونش سالب»:
`*/` زيادة بيسيب الكود بره تعليق، وده كمان خطأ.

الاستخدام: python3 tools/gate_comment_balance.py <tree>   ·  exit 0 نضيف · 1 فيه ملف مكسور · 3 استخدام
"""
import os
import sys


def scan(text):
    """(depth, line_open, error) — العمق في آخر الملف، وأول سطر فتح تعليق مااتقفلش، وأول خطأ."""
    depth = 0
    opened_at = None
    i, n = 0, len(text)
    line = 1
    while i < n:
        c = text[i]
        nx = text[i + 1] if i + 1 < n else ""
        if c == "\n":
            line += 1
            i += 1
            continue
        if depth > 0:
            # جوّه تعليق كتلة: مفيش سلاسل ولا حروف — بس /* (متداخل، وده مسموح في كوتلن) و */.
            if c == "/" and nx == "*":
                depth += 1
                i += 2
                continue
            if c == "*" and nx == "/":
                depth -= 1
                i += 2
                continue
            i += 1
            continue
        if c == "/" and nx == "/":
            j = text.find("\n", i)
            i = n if j < 0 else j
            continue
        if c == "/" and nx == "*":
            depth += 1
            if depth == 1:
                opened_at = line
            i += 2
            continue
        if c == "*" and nx == "/":
            depth -= 1
            if depth < 0:
                return depth, opened_at, "*/ بلا فتح — الكود بيطلع من تعليق مش مفتوح (سطر %d)" % line
            i += 2
            continue
        if text[i:i + 3] == '"""':
            j = i + 3
            while j < n and text[j:j + 3] != '"""':
                j += 1
            i = j + 3
            continue
        if c == '"':
            i += 1
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == '"':
                    i += 1
                    break
                i += 1
            continue
        if c == "'":
            i += 1
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == "'":
                    i += 1
                    break
                i += 1
            continue
        i += 1
    if depth > 0:
        return depth, opened_at, "تعليق كتلة مفتوح مااتقفلش (فتح في سطر %s)" % opened_at
    return 0, None, None


def check(root):
    bad, files = [], 0
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = [d for d in dirnames if d not in (".git", "build", ".gradle", ".idea")]
        for f in sorted(filenames):
            if not f.endswith(".kt"):
                continue
            p = os.path.join(dirpath, f)
            files += 1
            try:
                t = open(p, encoding="utf-8", errors="ignore").read()
            except OSError:
                continue
            _d, _ln, err = scan(t)
            if err:
                bad.append("%s — %s" % (os.path.relpath(p, root), err))
    if files == 0:
        return False, "صفر ملف .kt اتفحص — الفحص أعمى (صفر مش PASS)"
    head = "ملفات=%d · غير_متوازن=%d" % (files, len(bad))
    if bad:
        return False, head + " || " + " · ".join(bad[:8])
    return True, head + " · كل تعليق كتلة اتقفل"


def canary():
    """بتزرع التعليق المكسور — وبتتأكد كمان إن `*/` جوّه سلسلة مش بيولّد بلاغ كاذب."""
    import shutil, tempfile
    tmp = tempfile.mkdtemp(prefix='cmt_canary_')
    fails = []

    def check(label, want, got):
        ok = want == got
        print('%s %s (متوقع %s · طلع %s)' % ('PASS' if ok else 'FAIL', label, want, got))
        if not ok:
            fails.append(label)

    def write(text):
        d = os.path.join(tmp, 'app/src/main/java/x')
        os.makedirs(d, exist_ok=True)
        open(os.path.join(d, 'A.kt'), 'w', encoding='utf-8').write(text)

    try:
        write('/* مفتوح بلا قفل\nval x = 1\n')
        check('١) تعليق مش مقفول', 1, main(['x', tmp]))
        write('/* مقفول */\nval x = 1\n')
        check('٢) تعليق سليم', 0, main(['x', tmp]))
        write('val r = Regex("*/")\nval s = "/*"\nval x = 1\n')
        check('٣) علامات جوّه سلاسل (مش عطل)', 0, main(['x', tmp]))
        write('val x = 1\n*/\n')
        check('٤) قفل زيادة', 1, main(['x', tmp]))
        os.unlink(os.path.join(tmp, 'app/src/main/java/x/A.kt'))
        check('٥) صفر ملف .kt (فحص أعمى)', 1, main(['x', tmp]))
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    if fails:
        print('CANARY FAIL: %d حالة مش متمسكة' % len(fails))
        return 1
    print('CANARY OK — كل الحالات متمسكة')
    return 0


def main(argv):
    if len(argv) > 1 and argv[1] == '--canary':
        return canary()
    root = argv[1] if len(argv) > 1 else "."
    ok, msg = check(root)
    print(("PASS " if ok else "FAIL ") + msg)
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
