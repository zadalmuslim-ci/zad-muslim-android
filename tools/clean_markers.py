#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تنقية علامات الميتاداتا/الناشر من متن الكتب — خطوة في البايبلاين (تنفّذ G671).

قاعدتان حاكمتان، وممنوع أي تبسيط يخالفهما:

١) **كل نمط بسقف حروف محدود، وذيوله ASCII بس.** أول نسخة كانت بتمسك «السطر كله» فبلعت ٩٤٤٠ حرف
   من ٩٦٩٥ في `usul` — لأن أقسام الملف مفيهاش أسطر جديدة، فالـ«سطر» كان المتن كله.

٢) **صفر حرف عربي أقل** (قاعدة محمد: «اوعى تحذف حاجة من المحتوى، صلح آه، أما تحذف لا»). علامات
   `CHECK [..]` و`AUTO (..)` بيتشال منها الكلمة والقوسين بس، **والنص العربي اللي جوّاها بيفضل مكانه**.
   ولو حروف عربية بعد < قبل ⇒ `SystemExit`، مش تحذير.

الاستخدام:
  python3 tools/clean_markers.py --check DIR        # يفحص كل *.lzma (rc=1 لو فيه علامة)
  python3 tools/clean_markers.py --selftest         # كاناري
  python3 tools/clean_markers.py --clean IN OUT     # ينضّف ملف واحد
"""
import argparse
import json
import lzma
import os
import re
import sys

HEAD = re.compile(r'/\*(.*?)\*/\s*window\.DB', re.S)
AR = re.compile('[\u0621-\u063A\u0641-\u064A\u0671-\u06D3]')

ASCII_TAIL = r'[\sA-Za-z0-9_.,:/#\-]{0,80}'

PATTERNS = [
    ('VERS', re.compile(r'\b\d{0,3}#VERS#[A-Z]{2,10}#####:' + ASCII_TAIL)),
    ('ISSUES', re.compile(r'\b\d{0,3}#VERS#ISSUES###:' + ASCII_TAIL)),
    ('PV_removed', re.compile(r'\bPV removed' + ASCII_TAIL)),
    ('completed', re.compile(r'\b[A-Za-z0-9_./:-]{0,60}\.completed\b')),
    ('EDITOR', re.compile(r'\bEDITOR\b' + ASCII_TAIL)),
    ('url', re.compile(r'\bhttps?://[\x21-\x7e]{0,80}')),
    ('masaha', re.compile(r'\b[A-Za-z0-9_./:-]{0,40}masaha\.org\b[A-Za-z0-9_./:-]{0,40}')),
    ('img', re.compile(r'!\[\]\([\x21-\x7e]{0,120}\)')),
    ('CHECK', re.compile(r'CHECK\s*\[([^\]]{0,300})\]')),
    ('AUTO', re.compile(r'AUTO\s*\(([^()]{0,200})\)')),
    ('AUTO_nested', re.compile(r'AUTO\s*\(([^()]{0,200}\([^()]{0,200}\)[^()]{0,200})\)')),
    ('uri', re.compile(r'\b\d{4}[A-Za-z][A-Za-z0-9]*\.[A-Za-z0-9]+\.\w+-ara[12]\b')),
]

KEEP_INNER = {'CHECK', 'AUTO', 'AUTO_nested'}
OPEN = (('AUTO (', ')'), ('AUTO(', ')'), ('CHECK [', ']'), ('CHECK[', ']'))


def strip_text(text):
    counts = {}
    for name, pat in PATTERNS:
        if name in KEEP_INNER:
            text, k = pat.subn(lambda m: ' ' + m.group(1) + ' ', text)
        else:
            text, k = pat.subn(' ', text)
        if k:
            counts[name] = counts.get(name, 0) + k
    return text, counts


def count_markers(text):
    return sum(len(p.findall(text)) for _, p in PATTERNS)


def arabic_count(text):
    return len(AR.findall(text))


def assert_no_arabic_loss(before, after):
    a, b = arabic_count(before), arabic_count(after)
    if b < a:
        raise SystemExit('ARABIC_LOST: before %d after %d — ممنوع' % (a, b))
    return a, b


def load_book(path):
    raw = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8', 'replace')
    m = HEAD.search(raw[:2000])
    head = raw[:m.end()] if m else ''
    body = raw[m.end():] if m else raw
    km = re.search(r'DB\.oi\["([^"]+)"\]\s*=', body)
    obj, _ = json.JSONDecoder().raw_decode(body[km.end():])
    return head, km.group(1), obj


def clean_rows(obj):
    rows = []
    counts = {}
    for r in obj:
        cells = []
        open_with = None
        for c in r:
            if not c:
                cells.append(c)
                continue
            t = str(c)
            if open_with is not None:
                i = t.find(open_with)
                if i < 0:
                    # العلامة لسه مفتوحة: الخلية كلها نص جوّه العلامة ⇒ بيفضل
                    cells.append(t)
                    continue
                # بنشيل القفلة بس ونسيب النص اللي قبلها
                t = t[:i] + ' ' + t[i + 1:]
                open_with = None
                counts['span'] = counts.get('span', 0) + 1
            for opener, closer in OPEN:
                if opener in t:
                    i = t.index(opener)
                    if closer not in t[i:]:
                        # العلامة مفتوحة ومكمّلة في الخلية اللي بعدها — بنقفلها هناك
                        head_txt = t[:i]
                        inner = t[i + len(opener):]
                        t = head_txt + ' ' + inner
                        open_with = closer
                        counts['open'] = counts.get('open', 0) + 1
                    break
            t, k = strip_text(t)
            for a, b in k.items():
                counts[a] = counts.get(a, 0) + b
            cells.append(t)
        rows.append(cells)
    return rows, counts


def body_of(obj):
    return '\n'.join('\n'.join(str(x) for x in r if x) for r in obj)


def check_dir(d):
    bad = 0
    tot = 0
    for fn in sorted(os.listdir(d)):
        if '_idx' in fn or not fn.endswith('.lzma'):
            continue
        tot += 1
        try:
            _, _, obj = load_book(os.path.join(d, fn))
        except Exception as e:
            print('DECODE_FAIL', fn, str(e)[:60])
            bad += 1
            continue
        n = count_markers(body_of(obj))
        if n:
            bad += 1
            print('MARKER', fn, n)
    print('FILES %d · WITH_MARKER %d' % (tot, bad))
    return 0 if bad == 0 else 1


def selftest():
    ok = True
    t = 'نص عربي CHECK [اسم الكتاب] ونص تاني'
    out, c = strip_text(t)
    a = ('CHECK' in c) and ('CHECK' not in out) and ('اسم الكتاب' in out) and ('نص عربي' in out)
    print(('PASS' if a else 'FAIL') + ' — العلامة اتشالت والنص العربي جوّاها فضل')
    ok &= a
    clean = 'بسم الله الرحمن الرحيم ' * 200
    out2, c2 = strip_text(clean)
    b = (out2 == clean) and not c2
    print(('PASS' if b else 'FAIL') + ' — نص نظيف %d حرف ما اتغيّرش' % len(clean))
    ok &= b
    line = 'مقدمة الكتاب ' + '90#VERS#URI#####: 0001X.Y.Z-ara1 ' + 'وبعدين نص المتن ' * 100
    out3, c3 = strip_text(line)
    d = ('VERS' in c3) and (arabic_count(out3) == arabic_count(line))
    print(('PASS' if d else 'FAIL') + ' — أثر VERS اتشال وصفر حرف عربي ناقص')
    ok &= d
    e = count_markers('CHECK [أ] و CHECK [ب] و AUTO (ج)') == 3
    print(('PASS' if e else 'FAIL') + ' — العدّ ٣ علامات')
    ok &= e
    try:
        assert_no_arabic_loss('نص عربي', 'نص')
        f = False
    except SystemExit:
        f = True
    print(('PASS' if f else 'FAIL') + ' — فقدان حرف عربي بيفشل بـSystemExit')
    ok &= f
    return 0 if ok else 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--check')
    ap.add_argument('--clean', nargs=2)
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    if a.check:
        return check_dir(a.check)
    if a.clean:
        src, dst = a.clean
        head, key, obj = load_book(src)
        rows, counts = clean_rows(obj)
        x, y = assert_no_arabic_loss(body_of(obj), body_of(rows))
        print('ARABIC %d -> %d' % (x, y))
        js = head + 'window.DB=window.DB||{};DB.oi=DB.oi||{};DB.oi["%s"]=' % key + \
            json.dumps(rows, ensure_ascii=False, separators=(', ', ': ')) + ';'
        open(dst, 'wb').write(lzma.compress(js.encode('utf-8'), format=lzma.FORMAT_ALONE))
        print('CLEANED', os.path.basename(src), counts)
        return 0
    ap.print_help()
    return 2


if __name__ == '__main__':
    sys.exit(main())
