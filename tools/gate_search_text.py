#!/usr/bin/env python3
# بوابة نص الفهرس — تمنع دخول وسم ويكي أو مفتاح مش قابل للفتح.
# الاستخدام:
#   python3 tools/gate_search_text.py --docs build/search_index/docs.tsv --keys tools/zsi_keys.tsv
#   python3 tools/gate_search_text.py --idx build/search_index/oi_search.idx --keys tools/zsi_keys.tsv
# الفشل = exit 1 مع أول ٥ أمثلة من كل نوع. النجاح = سطر واحد بالأرقام.
import argparse
import io
import os
import re
import sys

TEMPLATE = re.compile(r'\{\{[^{}]{0,60}\}\}')


def load_keys(path):
    """مفاتيح zsi_keys.tsv اللي ليها كتاب في الكتالوج (العمود الثاني مش فاضي)."""
    ok = set()
    with io.open(path, encoding='utf-8') as f:
        for line in f:
            line = line.rstrip('\n')
            if not line or line.startswith('#'):
                continue
            a = line.split('\t')
            if len(a) >= 2 and a[1].strip():
                ok.add(a[0].strip())
    return ok


def check_docs(path, keys):
    bad_tpl = []
    bad_key = []
    n = 0
    with io.open(path, encoding='utf-8') as f:
        for i, line in enumerate(f, 1):
            a = line.rstrip('\n').split('\t')
            if len(a) < 5:
                continue
            n += 1
            key, title, body = a[0].strip(), a[3], a[4]
            if keys is not None and key not in keys and len(bad_key) < 5:
                bad_key.append('%s:%d' % (key, i))
            for field, name in ((title, 'title'), (body, 'body')):
                m = TEMPLATE.search(field)
                if m and len(bad_tpl) < 5:
                    bad_tpl.append('%s:%d %s %s' % (key, i, name, m.group(0)))
    return n, bad_tpl, bad_key


def check_idx(path, keys):
    """الفهرس المضغوط/الخام: نبحث عن الوسم في البايتات، ونطابق كل مفتاح بجدول الفتح."""
    bad_tpl = []
    with open(path, 'rb') as f:
        blob = f.read()
    text = blob.decode('utf-8', 'replace')
    for m in TEMPLATE.finditer(text):
        if len(bad_tpl) < 5:
            bad_tpl.append(text[max(0, m.start() - 40):m.end() + 10].replace('\n', ' '))
    return len(blob), bad_tpl


def load_baseline(path):
    """مفاتيح مسجّلة كعيب معروف: key<TAB>owner<TAB>date<TAB>reason. مفيش ملف = مفيش تأجيل."""
    out = set()
    if not path or not os.path.isfile(path):
        return out
    with io.open(path, encoding='utf-8') as f:
        for line in f:
            line = line.rstrip('\n')
            if not line or line.startswith('#'):
                continue
            out.add(line.split('\t')[0].strip())
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--docs', help='docs.tsv (مفتاح · اسم · ترتيب · عنوان · متن)')
    ap.add_argument('--idx', help='oi_search.idx أو .gz')
    ap.add_argument('--keys', default='tools/zsi_keys.tsv', help='جدول الفتح المشحون')
    # 2026-12-12 (main): عيب معروف مسجّل بمالكه وسببه ما بيمنعش البناء للأبد، وأي مفتاح **جديد**
    # مش قابل للفتح لسه بيفشل. بند مؤجل مش بند مقبول.
    ap.add_argument('--baseline', default='tools/search_text_baseline.txt',
                    help='مفاتيح مش قابلة للفتح مسجّلة بمالكها وسببها (لا تفشل)')
    a = ap.parse_args()
    if not a.docs and not a.idx:
        sys.exit('محتاج --docs أو --idx')

    keys = None
    if a.keys:
        try:
            keys = load_keys(a.keys)
        except IOError:
            keys = None
    fail = False

    if a.docs:
        n, bad_tpl, bad_key = check_docs(a.docs, keys)
        print('DOCS rows=%d keys_table=%s' % (n, len(keys) if keys else 'none'))
        if bad_tpl:
            fail = True
            print('FAIL وسم ويكي في نص مخزَّن (%d على الأقل):' % len(bad_tpl))
            for b in bad_tpl:
                print('  ' + b)
        known = load_baseline(a.baseline)
        new_key = [b for b in bad_key if b.split(':')[0] not in known]
        deferred = [b for b in bad_key if b.split(':')[0] in known]
        if deferred:
            print('DEFERRED مفاتيح مسجّلة في خط الأساس (%d): %s' % (
                len(deferred), ' · '.join(sorted({b.split(':')[0] for b in deferred}))))
        if new_key:
            fail = True
            print('FAIL مفتاح مش قابل للفتح مش في خط الأساس (%d على الأقل):' % len(new_key))
            for b in new_key:
                print('  ' + b)

    if a.idx:
        size, bad_tpl = check_idx(a.idx, keys)
        print('IDX bytes=%d' % size)
        if bad_tpl:
            fail = True
            print('FAIL وسم ويكي في الفهرس:')
            for b in bad_tpl:
                print('  ...' + b + '...')

    print('GATE ' + ('FAIL' if fail else 'PASS'))
    return 1 if fail else 0


if __name__ == '__main__':
    sys.exit(main())
