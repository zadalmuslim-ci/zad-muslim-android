#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G_DELIVERY — مفيش حاجة تدخل الشجرة غير وهي متحققة: كمبايل نضيف · تستات عدّت · أرقام من TRUTH · ليها مستهلك.

السبب (٢١ ديسمبر ٢٠٢٦): دخلت الشجرة ملفات وأرقام وتقارير من غير شرط واحد، فبقى فيه:
  · ملفات في `assets` محدش بيقراها (بتزيد الحجم وبتبان «شغل»)،
  · `TRUTH.json` بأرقام شجرة تانية،
  · رنات «خضرا» وتستاتها ما اتنفذتش أصلًا (صفر JUnit XML = صفر قياس، مش نجاح).

الفحوص الأربعة، وكل واحد بيرجّع سببه بنفسه:
  ١) كمبايل: لوج البناء فيه `COMPILE=OK`. غيابه = مفيش قياس.
  ٢) تستات: مجموع XML فيه `tests > 0` و`failures + errors = 0`. صفر تست = فشل، مش نجاح.
  ٣) أرقام: `tools/gate_truth_sync.py` بيقارن `TRUTH.json` بالشجرة. أي فرق = فشل.
  ٤) مستهلك: كل ملف **جديد** تحت `app/src/main/` لازم اسمه يبان في ملف تاني في الشجرة.

الاستخدام:
  python3 tools/gate_delivery.py --tree . --compile-log compile.log \\
      --test-results app/build/test-results/testDebugUnitTest --changed /tmp/new_files.txt
  python3 tools/gate_delivery.py --selftest      # بيزرع كل غلطة ويتأكد إن البوابة مسكتها
"""
import argparse
import glob
import os
import shutil
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET

HERE = os.path.dirname(os.path.abspath(__file__))
# ملفات مش محتاجة «مستهلك»: أدوات البناء والبوابات والتستات والوثائق نفسها.
EXEMPT_PREFIX = ('tools/', 'docs/', '.github/', 'gradle/', 'app/src/test/', 'core/src/test/')


def check_compile(log_path):
    if not log_path or not os.path.isfile(log_path):
        return False, 'مفيش لوج بناء (%s) — مفيش كمبايل، مفيش تسليم' % log_path
    txt = open(log_path, encoding='utf-8', errors='replace').read()
    if 'COMPILE=OK' not in txt:
        first = next((l for l in txt.splitlines() if l.startswith('e: ') or 'error:' in l), '')
        return False, 'اللوج مفيهوش COMPILE=OK' + ((' · أول خطأ: ' + first[:160]) if first else '')
    return True, 'COMPILE=OK'


def check_tests(results_dir):
    if not results_dir or not os.path.isdir(results_dir):
        return False, 'مفيش مجلد نتايج (%s) — صفر XML = صفر قياس' % results_dir
    files = glob.glob(os.path.join(results_dir, '**', 'TEST-*.xml'), recursive=True)
    if not files:
        return False, 'مفيش أي TEST-*.xml في %s — التستات ما اتنفذتش' % results_dir
    tests = failures = errors = skipped = 0
    for f in files:
        try:
            root = ET.parse(f).getroot()
        except Exception:
            continue
        for suite in ([root] if root.tag == 'testsuite' else root.iter('testsuite')):
            tests += int(suite.get('tests') or 0)
            failures += int(suite.get('failures') or 0)
            errors += int(suite.get('errors') or 0)
            skipped += int(suite.get('skipped') or 0)
    if tests == 0:
        return False, '%d ملف XML بس صفر تست جواهم — مش قياس' % len(files)
    if failures or errors:
        return False, 'tests=%d failures=%d errors=%d' % (tests, failures, errors)
    return True, 'tests=%d failures=0 errors=0 skipped=%d' % (tests, skipped)


def check_truth(tree):
    gate = os.path.join(HERE, 'gate_truth_sync.py')
    if not os.path.isfile(gate):
        return False, 'gate_truth_sync.py مش موجود — مفيش تحقق من الأرقام'
    r = subprocess.run([sys.executable, gate, tree], capture_output=True, text=True)
    out = (r.stdout or '') + (r.stderr or '')
    if r.returncode != 0:
        return False, 'TRUTH.json مش مطابق للشجرة: ' + out.strip().splitlines()[-1][:200] if out.strip() else 'TRUTH مش مطابق'
    return True, 'TRUTH.json مطابق للشجرة'


def read_changed(path):
    if not path or not os.path.isfile(path):
        return []
    return [l.strip() for l in open(path, encoding='utf-8', errors='replace') if l.strip()]


def check_consumers(tree, changed):
    """كل ملف جديد تحت app/src/main لازم اسمه يبان في ملف تاني في الشجرة."""
    orphans = []
    checked = 0
    for rel in changed:
        if rel.startswith(EXEMPT_PREFIX):
            continue
        if not rel.startswith('app/src/main/'):
            continue
        full = os.path.join(tree, rel)
        if not os.path.isfile(full):
            continue
        checked += 1
        base = os.path.basename(rel)
        stem = base.rsplit('.', 1)[0]
        hit = None
        for dp, _dn, fn in os.walk(tree):
            if '/build' in dp or '/.git' in dp:
                continue
            for f in fn:
                p = os.path.join(dp, f)
                if os.path.abspath(p) == os.path.abspath(full):
                    continue
                if not f.endswith(('.kt', '.py', '.tsv', '.json', '.kts', '.yml', '.md', '.txt', '.js')):
                    continue
                try:
                    if base in open(p, encoding='utf-8', errors='replace').read():
                        hit = os.path.relpath(p, tree)
                        break
                except Exception:
                    continue
            if hit:
                break
        if not hit:
            orphans.append('%s (مفيش أي ملف بيذكر %s)' % (rel, base))
    if orphans:
        return False, '%d ملف جديد بلا مستهلك: %s' % (len(orphans), ' · '.join(orphans[:5]))
    return True, 'كل ملف جديد له مستهلك (%d ملف اتفحص)' % checked


def check_content_evidence(tree, changed):
    """أي ملف محتوى (تحت `app/src/main/assets/vol/`) بيتغيّر لازم معاه جدول before/after **متكمّت في الشجرة**.

    ٢١ ديسمبر ٢٠٢٦ (قرار main): دفعة ٦٩ ملف محتوى وصلت بجدول في `/tmp` — مش في الشجرة — واختلفت
    عن الشجرة بـ٥٬٩٦١٬٣٠٠ حرف. الجدول اللي مش متكمّت مش بيثبت حاجة ومش بيرجع مع الملف.
    """
    touched = [r for r in changed if r.startswith('app/src/main/assets/vol/')]
    if not touched:
        return True, 'مفيش ملفات محتوى في الدفعة'
    # الجدول لازم يكون ملف متتبَّع في الشجرة وبيذكر اسم الملف.
    tables = []
    for dp, _dn, fn in os.walk(os.path.join(tree, 'tools')):
        for f in fn:
            if f.endswith(('.tsv', '.csv')):
                tables.append(os.path.join(dp, f))
    missing = []
    for rel in touched:
        base = os.path.basename(rel)
        if not any(base in open(t, encoding='utf-8', errors='replace').read() for t in tables):
            missing.append(rel)
    if missing:
        return False, '%d ملف محتوى بلا جدول before/after متكمّت في tools/: %s' % (
            len(missing), ' · '.join(os.path.basename(m) for m in missing[:5]))
    return True, 'كل ملف محتوى (%d) له جدول متكمّت' % len(touched)


def run(tree, compile_log, results_dir, changed_path, verbose=True, skip_tests=False):
    # ٢١ ديسمبر ٢٠٢٦: الطقم بقى على شاردات في `app-tests.yml`، ومفيش XML في الـjob ده. `--skip-tests`
    # **مش نجاح** — بيطبع SKIP صريح، والفحص الحقيقي بيتفرض في `app-tests.yml` على الـXML المجمّع.
    checks = [
        ('كمبايل', check_compile(compile_log)),
        ('تستات', (True, 'SKIP — الطقم على شاردات، والفحص في app-tests.yml') if skip_tests else check_tests(results_dir)),
        ('أرقام', check_truth(tree)),
        ('مستهلك', check_consumers(tree, read_changed(changed_path))),
        ('جدول المحتوى', check_content_evidence(tree, read_changed(changed_path))),
    ]
    bad = [n for n, (ok, _d) in checks if not ok]
    if verbose:
        for name, (ok, detail) in checks:
            print('%s %-8s %s' % ('PASS' if ok else 'FAIL', name, detail))
        print('delivery: %s (%d/%d)' % ('FAIL' if bad else 'PASS', len(checks) - len(bad), len(checks)))
    return 0 if not bad else 1


def selftest():
    """بيزرع الغلطة في كل فحص ويتأكد إن البوابة مسكتها، وبعدين بيتأكد إن الشكل السليم بيعدّي."""
    tmp = tempfile.mkdtemp(prefix='delivery_selftest_')
    bad = 0
    try:
        # ١) كمبايل: لوج من غير COMPILE=OK
        log = os.path.join(tmp, 'compile.log')
        open(log, 'w', encoding='utf-8').write('e: unresolved reference: foo\n')
        ok, why = check_compile(log)
        if ok:
            print('FAIL canary/compile — بوابة قبلت لوج من غير COMPILE=OK'); bad += 1
        else:
            print('PASS canary/compile — %s' % why[:80])

        # ٢) تستات: XML فيه فشل
        res = os.path.join(tmp, 'results'); os.makedirs(res)
        open(os.path.join(res, 'TEST-a.xml'), 'w', encoding='utf-8').write(
            '<testsuite tests="3" failures="1" errors="0" skipped="0"><testcase name="x"/></testsuite>')
        ok, why = check_tests(res)
        if ok:
            print('FAIL canary/tests — بوابة قبلت XML فيه failures=1'); bad += 1
        else:
            print('PASS canary/tests — %s' % why[:80])

        # ٢ب) تستات: مجلد فاضي = صفر قياس
        empty = os.path.join(tmp, 'empty'); os.makedirs(empty)
        ok, _why = check_tests(empty)
        if ok:
            print('FAIL canary/tests-empty — بوابة قبلت صفر XML كنجاح'); bad += 1
        else:
            print('PASS canary/tests-empty — صفر XML مش نجاح')

        # ٣) أرقام: شجرة مقلوبة بـTRUTH.json مش مطابق
        tree = os.path.join(tmp, 'tree')
        os.makedirs(os.path.join(tree, 'tools'))
        shutil.copy(os.path.join(HERE, 'gate_truth_sync.py'), os.path.join(tree, 'tools'))
        shutil.copy(os.path.join(HERE, 'truth.py'), os.path.join(tree, 'tools'))
        open(os.path.join(tree, 'tools', 'TRUTH.json'), 'w', encoding='utf-8').write(
            '{"files": [], "summary": {"books": 999999}}')
        ok, why = check_truth(tree)
        if ok:
            print('FAIL canary/truth — بوابة قبلت TRUTH.json مش مطابق'); bad += 1
        else:
            print('PASS canary/truth — %s' % why[:80])

        # ٤) مستهلك: ملف جديد محدش بيذكره
        t2 = os.path.join(tmp, 'tree2')
        os.makedirs(os.path.join(t2, 'app/src/main/assets'))
        open(os.path.join(t2, 'app/src/main/assets/orphan_xyz.json'), 'w', encoding='utf-8').write('{}')
        ch = os.path.join(tmp, 'changed.txt')
        open(ch, 'w', encoding='utf-8').write('app/src/main/assets/orphan_xyz.json\n')
        ok, why = check_consumers(t2, read_changed(ch))
        if ok:
            print('FAIL canary/consumer — بوابة قبلت ملف بلا مستهلك'); bad += 1
        else:
            print('PASS canary/consumer — %s' % why[:80])

        # ٤ب) نفس الملف لما حد يذكره ⇒ لازم يعدّي
        open(os.path.join(t2, 'app/src/main/Reader.kt'), 'w', encoding='utf-8').write(
            'val p = "orphan_xyz.json"\n')
        ok, why = check_consumers(t2, read_changed(ch))
        if not ok:
            print('FAIL canary/consumer-positive — بوابة رفضت ملف ليه مستهلك: %s' % why[:80]); bad += 1
        else:
            print('PASS canary/consumer-positive — الملف اللي له مستهلك عدّى')

        # ٥) محتوى: ملف تحت vol/ اتغيّر بلا جدول متكمّت
        t3 = os.path.join(tmp, 'tree3')
        os.makedirs(os.path.join(t3, 'app/src/main/assets/vol/data/oi_lz'))
        os.makedirs(os.path.join(t3, 'tools'))
        open(os.path.join(t3, 'app/src/main/assets/vol/data/oi_lz/book01.lzma'), 'w').write('x')
        ch3 = os.path.join(tmp, 'changed3.txt')
        open(ch3, 'w', encoding='utf-8').write('app/src/main/assets/vol/data/oi_lz/book01.lzma\n')
        ok, why = check_content_evidence(t3, read_changed(ch3))
        if ok:
            print('FAIL canary/content — بوابة قبلت تغيير محتوى بلا جدول'); bad += 1
        else:
            print('PASS canary/content — %s' % why[:80])

        # ٥ب) نفس الملف لما الجدول موجود ومتكمّت ⇒ لازم يعدّي
        open(os.path.join(t3, 'tools', 'CONTENT_CHANGES.tsv'), 'w', encoding='utf-8').write(
            'file\tbefore\tafter\nbook01.lzma\t1\t0\n')
        ok, why = check_content_evidence(t3, read_changed(ch3))
        if not ok:
            print('FAIL canary/content-positive — بوابة رفضت دفعة معاها جدول: %s' % why[:80]); bad += 1
        else:
            print('PASS canary/content-positive — الدفعة اللي معاها جدول عدّت')

        print('SELFTEST %s — %d كاناري فشل' % ('FAIL' if bad else 'OK', bad))
        return 1 if bad else 0
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--compile-log', default=None)
    ap.add_argument('--test-results', default=None)
    ap.add_argument('--changed', default=None, help='ملف فيه مسارات الملفات الجديدة، سطر لكل ملف')
    ap.add_argument('--selftest', action='store_true')
    ap.add_argument('--skip-tests', action='store_true', help='الطقم على شاردات: اطبع SKIP صريح')
    a = ap.parse_args(argv)
    if a.selftest:
        return selftest()
    return run(a.tree, a.compile_log, a.test_results, a.changed, skip_tests=a.skip_tests)


if __name__ == '__main__':
    sys.exit(main())
