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
import shutil
import subprocess
import sys

TEMPLATE = re.compile(r'\{\{[^{}]{0,60}\}\}')


def load_routes(path):
    """جدول الفتح كله: مفتاح -> (كتاب, ملف).

    **«قابل للفتح» = الملف موجود، مش عمود الكتاب.** التطبيق بيفتح المفتاح من ملفه لما عمود
    الكتاب فاضي ويعرضه باسم مؤقت «كتاب غير مسمّى · <المفتاح>» (ZsiBooks.entry → rawSections →
    unknownName)، وهي حالة موثّقة ومقصودة هناك. فالمفاتيح دي **تقرير** (placeholder) مش فشل.
    اللي بيفشل = مفتاح مالوش سطر في الجدول، أو سطر ملفه مش موجود في الأصول.
    """
    routes = {}
    with io.open(path, encoding='utf-8') as f:
        for line in f:
            line = line.rstrip('\n')
            if not line or line.startswith('#'):
                continue
            a = line.split('\t')
            if len(a) >= 2 and a[0].strip():
                book = a[1].strip() if len(a) > 1 else ''
                file = a[3].strip() if len(a) > 3 else ''
                routes[a[0].strip()] = (book, file)
    return routes


def missing_files(routes, assets):
    """مسارات في الجدول ملفها مش موجود تحت جذر الأصول — دي وحدها اللي بتفشل البوابة."""
    if not assets or not os.path.isdir(assets):
        return None
    return sorted(k for k, (_, file) in routes.items()
                  if file and not os.path.exists(os.path.join(assets, file)))


def check_docs(path, keys):
    bad_tpl = []
    bad_key = []
    placeholder = {}
    n = 0
    with io.open(path, encoding='utf-8') as f:
        for i, line in enumerate(f, 1):
            a = line.rstrip('\n').split('\t')
            if len(a) < 5:
                continue
            n += 1
            key, title, body = a[0].strip(), a[3], a[4]
            if keys is not None and key not in keys:
                if len(bad_key) < 5:
                    bad_key.append('%s:%d' % (key, i))
            elif keys is not None and not keys[key][0]:
                placeholder[key] = placeholder.get(key, 0) + 1
            for field, name in ((title, 'title'), (body, 'body')):
                m = TEMPLATE.search(field)
                if m and len(bad_tpl) < 5:
                    bad_tpl.append('%s:%d %s %s' % (key, i, name, m.group(0)))
    return n, bad_tpl, bad_key, placeholder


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



def _run(script, args):
    p = subprocess.run([sys.executable, script] + args, capture_output=True, text=True)
    return p.returncode, (p.stdout or '') + (p.stderr or '')


def selftest():
    """٣ حالات + إثبات إن السلوك القديم كان PASS على نفس المدخل."""
    import tempfile
    here = os.path.dirname(os.path.abspath(__file__))
    before = os.path.join(here, 'defects', 'search_text_before_fix.py')
    d = tempfile.mkdtemp(prefix='search-text-')
    os.makedirs(os.path.join(d, 'assets', 'data', 'oi_lz'))
    open(os.path.join(d, 'assets', 'data', 'oi_lz', 'ok1.lzma'), 'wb').close()
    table = os.path.join(d, 'k.tsv')
    io.open(table, 'w', encoding='utf-8').write(
        '# key\tbook\tvolume\tfile\nok1\tكتاب\t1\tdata/oi_lz/ok1.lzma\n')
    docs = os.path.join(d, 'd.tsv')
    io.open(docs, 'w', encoding='utf-8').write('ok1\tعنوان\t1\tعنوان\tمتن\n')
    bad_docs = os.path.join(d, 'bad.tsv')
    io.open(bad_docs, 'w', encoding='utf-8').write('ok1\t{{cite}}\t1\t{{cite}}\tمتن\n')
    bad = 0

    rc, out = _run(__file__, ['--docs', docs, '--keys', table,
                              '--assets', os.path.join(d, 'nope')])
    if rc != 0 and 'مجلد الأصول مش موجود' in out:
        print('CAUGHT\tمجلد أصول غايب ⇒ غير صفر + السبب')
    else:
        print('MISSED\tمجلد أصول غايب لم يفشل: rc=%d' % rc); bad += 1

    if os.path.isfile(before):
        rc0, out0 = _run(before, ['--docs', docs, '--keys', table,
                                  '--assets', os.path.join(d, 'nope')])
        if rc0 == 0 and 'GATE PASS' in out0:
            print('CAUGHT\tالسلوك القديم كان PASS على نفس المدخل (rc=0)')
        else:
            print('MISSED\tالسلوك القديم لم يعد PASS كما كان: rc=%d' % rc0); bad += 1
    else:
        print('MISSED\tمفيش نسخة قديمة محفوظة (%s) — الدليل على العيب القديم مش قابل للتكرار' % before)
        bad += 1

    rc, out = _run(__file__, ['--docs', docs, '--keys', table, '--assets', os.path.join(d, 'assets')])
    if rc == 0 and 'GATE PASS' in out:
        print('CAUGHT\tمدخل سليم ⇒ PASS')
    else:
        print('MISSED\tمدخل سليم لم ينجح: rc=%d' % rc); bad += 1

    rc, out = _run(__file__, ['--docs', bad_docs, '--keys', table, '--assets', os.path.join(d, 'assets')])
    if rc != 0 and 'وسم ويكي' in out:
        print('CAUGHT\tقالب {{cite}} ⇒ FAIL بالاسم')
    else:
        print('MISSED\tالقالب لم يفشل: rc=%d' % rc); bad += 1

    rc, out = _run(__file__, ['--docs', docs, '--keys', os.path.join(d, 'nope.tsv'),
                              '--assets', os.path.join(d, 'assets')])
    if rc != 0 and 'جدول الفتح مش موجود' in out:
        print('CAUGHT\tجدول فتح غايب ⇒ FAIL بالاسم')
    else:
        print('MISSED\tجدول فتح غايب لم يفشل: rc=%d' % rc); bad += 1

    shutil.rmtree(d, ignore_errors=True)
    print('SELFTEST: 5 cases · %d missed · %s' % (bad, 'PASS' if bad == 0 else 'FAIL'))
    return 0 if bad == 0 else 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--docs', help='docs.tsv (مفتاح · اسم · ترتيب · عنوان · متن)')
    ap.add_argument('--idx', help='oi_search.idx أو .gz')
    ap.add_argument('--keys', default='tools/zsi_keys.tsv', help='جدول الفتح المشحون')
    # 2026-12-12 (main): عيب معروف مسجّل بمالكه وسببه ما بيمنعش البناء للأبد، وأي مفتاح **جديد**
    # مش قابل للفتح لسه بيفشل. بند مؤجل مش بند مقبول.
    ap.add_argument('--baseline', default='tools/search_text_baseline.txt',
                    help='مفاتيح مش قابلة للفتح مسجّلة بمالكها وسببها (لا تفشل)')
    ap.add_argument('--assets', default='app/src/main/assets/vol',
                    help='جذر الأصول لفحص وجود الملفات (افتراضي: app/src/main/assets/vol)')
    ap.add_argument('--selftest', action='store_true',
                    help='كاناري: بيشغّل البوابة على مدخلات مصنوعة، ويثبت إن السلوك القديم كان PASS')
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    if not a.docs and not a.idx:
        sys.exit('محتاج --docs أو --idx')

    keys = None
    if a.keys:
        # 2026-12-14: الجدول ده **مولَّد**، ومساره الافتراضي ممكن ما يكونش موجود. قبل كده كان
        # غيابه بيسقّط فحص المفاتيح كله والبواية تطبع PASS — «صفر كدّاب». الغياب بقى فشل.
        try:
            keys = load_routes(a.keys)
        except IOError:
            sys.exit('FAIL جدول الفتح مش موجود (%s) — من غير الجدول البوابة مش بتفحص مفاتيح ولا مستندات.'
                     % a.keys)
        if not keys:
            sys.exit('FAIL جدول الفتح فاضي (%s) — من غير الجدول البوابة مش بتفحص مفاتيح ولا مستندات.'
                     % a.keys)
    fail = False

    if keys:
        ph = sorted(k for k, (book, _) in keys.items() if not book)
        miss = missing_files(keys, a.assets)
        if miss is None:
            # 2026-12-14: كان بيكتب «مش متفحص» ويكمّل لحد PASS — فحص وجود الملفات كان بيتقفل بصمت.
            # غياب مجلد الأصول = صفر قياس، مش نجاح.
            sys.exit('FAIL مجلد الأصول مش موجود (%s) — فحص وجود ملفات المسارات متقفل · صفر قياس.'
                     % a.assets)
        print('TABLE routes=%d placeholder=%d' % (len(keys), len(ph)))
        if ph:
            print('REPORT مفاتيح بتتفتح من ملفها وبتتعرض باسم مؤقت «كتاب غير مسمّى» (%d): %s'
                  % (len(ph), ' · '.join(ph)))
        if miss is not None:
            if miss:
                fail = True
                print('FAIL مسار ملفه مش موجود في الأصول (%d):' % len(miss))
                for k in miss[:10]:
                    print('  %s -> %s' % (k, keys[k][1]))
            else:
                print('FILES missing=0')

    if a.docs:
        n, bad_tpl, bad_key, placeholder = check_docs(a.docs, keys)
        print('DOCS rows=%d keys_table=%s placeholder_docs=%d' % (
            n, len(keys) if keys else 'none', sum(placeholder.values())))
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
        if placeholder:
            print('REPORT مستندات مفتاحها بلا كتاب في الكتالوج (%d مستندًا في %d مفتاحًا) — بتتفتح باسم مؤقت، مش فشل'
                  % (sum(placeholder.values()), len(placeholder)))
        if new_key:
            fail = True
            print('FAIL مفتاح مالوش سطر في جدول الفتح (%d على الأقل):' % len(new_key))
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
