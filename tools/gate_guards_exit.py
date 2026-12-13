#!/usr/bin/env python3
"""G221 — guards-exit-nonzero.

كل خطوة في أي workflow بتقول «مامقاسش» لازم **تفشل**. التحذير اللي بيعدّي هو الطريقة اللي بيبني
بيها بايبلاين أخضر وبيقفل تطبيق مكسور.

المقاس النهاردة (2026-12-13) أربع مرات في نفس اليوم: G189 · G215 · G218 · core-path.yml.
كل مرة كانت عيب مستقل، وكل مرة اتصلحت لوحدها. البوابة دي بتقفل العيب من أصله: أي خطوة جديدة
بتتكتب بعد كده بتقع تحت نفس الفحص.

القاعدة: في أي ملف `.github/workflows/*.yml`، لو خطوة فيها نداء بيقول «صفر/مامقاسش/not measured»
أو بتحرس على عدّاد == 0، لازم في نفس الخطوة (أو في الخطوة اللي بعدها بـ`if: always()`)
`exit 1` أو `raise SystemExit(1)` أو `::error::` **متبوع بخروج غير صفري**.

الاستثناء المسموح: `::error::` جوه خطوة فيها `exit 1` أو `raise SystemExit` بالفعل.
"""
import os, re, sys

WORKFLOWS = os.path.join('.github', 'workflows')

# نداءات «مامقاسش» — أي واحدة منها في خطوة معناها إن الخطوة بتقدر تخلص بلا قياس.
NOT_MEASURED = re.compile(
    r'مامقاسش|مش مقيس|صفر\s+JUnit|ZERO_|NOT_MEASURED|not\s+measured|NO_TESTS|صفر\s+تست'
)
# دليل إن الخطوة بتفشل فعلًا.
# 2026-12-13: `exit $rc` (نشر كود خروج أمر) حارس سليم زي `exit 1` بالحرف — الشرط إن `rc` متحسوب
# في نفس الخطوة من `PIPESTATUS` أو `$?`. قبل كده كان بيتحسب «بيعدّي» وهو بينشر الفشل.
EXITS = re.compile(r'exit\s+[1-9]|exit\s+["\']?\$|raise\s+SystemExit\(\s*[1-9]|sys\.exit\(\s*[1-9]')
RC_ASSIGNED = re.compile(r'\brc\s*=\s*(?:\$\{?PIPESTATUS|\$\?|"\$\{?PIPESTATUS)')


def strip_comments(body):
    """التعليق مش نداء. سطر بيقول «شغال ومش مقيس» جوه تعليق مش إعلان إن الخطوة مامقاسش.
    (قِيس 2026-12-13: G221 كانت بتحمرّ على تعليق في خطوة بتنشر `rc` صح.)"""
    return "\n".join(l for l in body.splitlines() if not l.strip().startswith('#'))


def steps(text):
    """(اسم الخطوة, نص الخطوة) — تقسيم بسيط على `- name:`/`- uses:`."""
    out = []
    cur = None
    buf = []
    for line in text.splitlines():
        if re.match(r'^\s{4,6}-\s+(name|uses):', line):
            if cur is not None:
                out.append((cur, '\n'.join(buf)))
            cur = line.strip()
            buf = [line]
        elif cur is not None and re.match(r'^\s{0,4}\S', line) and line.strip():
            # سطر بمسافة بادئة 0-4 = مفتاح جوب أو مفتاح أعلى ⇒ الخطوة خلصت.
            # من غير الشرط ده، تعليقات الجوب اللي بعدها كانت بتتحسب جوه الخطوة،
            # و`ci.yml :: verifyCorpusSha` اتمسكت غلط بسبب تعليق بيقول «صفر JUnit XML»
            # في جوب تاني. بوابة بتعلّم على خطوة سليمة أسوأ من بوابة مش موجودة.
            out.append((cur, '\n'.join(buf)))
            cur = None
            buf = []
        elif cur is not None:
            buf.append(line)
    if cur is not None:
        out.append((cur, '\n'.join(buf)))
    return out


def main(root='.'):
    wf = os.path.join(root, WORKFLOWS)
    if not os.path.isdir(wf):
        print('G221 غير مقيس · مفيش %s' % wf)
        return 2
    files = sorted(f for f in os.listdir(wf) if f.endswith(('.yml', '.yaml')))
    if not files:
        print('G221 غير مقيس · صفر ملف workflow')
        return 2
    bad = []
    checked = 0
    skipped = 0
    for f in files:
        text = open(os.path.join(wf, f), encoding='utf-8', errors='replace').read()
        for name, body in steps(text):
            code = strip_comments(body)
            if not NOT_MEASURED.search(code):
                continue
            # خطوة بشرط `if:` على مستوى الخطوة معناها «يجوز إنها ماتشتغلش» — GitHub بيطبعها
            # `skipped` في الواجهة، وده صادق وبيبان. المسموح: skipped. الممنوع: تحذير جوه خطوة خضرا.
            if re.search(r'^\s{6,8}if:\s*\S', body, re.M):
                skipped += 1
                continue
            checked += 1
            guarded = EXITS.search(code) and (not code.count('exit $') or RC_ASSIGNED.search(code))
            if not guarded:
                first = (NOT_MEASURED.search(body).group(0) if NOT_MEASURED.search(body) else '')
                bad.append((f, name, first))
    # الحكم بالعدّاد مش بكلمة: «أخضر» كلمة، `measured=7 · not_measured=0` رقم.
    counters = ('measured=%d · skipped=%d · failed=%d · not_measured=%d'
                % (checked, skipped, len(bad), len(bad)))
    if bad:
        for f, name, what in bad:
            print('FAIL %s :: %s :: «%s» وبيعدّي بلا خروج غير صفري' % (f, name, what))
        print('G221 FAIL · ' + counters)
        return 1
    print('G221 PASS · ' + counters + ' · ملفات=%d' % len(files))
    return 0


def selftest():
    """حالتان سالبتان — البوابة اللي مالهاش حالة سالبة مانعرفش هي بتشتغل ولا لأ.
    (١) «مامقاسش» + `if:` ⇒ skipped مش failed.
    (٢) «مامقاسش» بلا `if:` ⇒ failed.
    """
    import tempfile, shutil
    ok = True
    tmp = tempfile.mkdtemp()
    try:
        wf = os.path.join(tmp, WORKFLOWS)
        os.makedirs(wf)
        open(os.path.join(wf, 'a.yml'), 'w', encoding='utf-8').write(
            "jobs:\n  j:\n    steps:\n      - name: measured-ish\n"
            "        if: always()\n        run: |\n          echo 'مامقاسش'\n")
        rc = main(tmp)
        if rc != 0:
            ok = False
            print('SELFTEST FAIL: خطوة بـif: اتحسبت فشل')
        else:
            print('SELFTEST OK: «مامقاسش» + if: ⇒ skipped')
        open(os.path.join(wf, 'b.yml'), 'w', encoding='utf-8').write(
            "jobs:\n  j:\n    steps:\n      - name: bad\n"
            "        run: |\n          echo 'مامقاسش'\n")
        rc = main(tmp)
        if rc == 0:
            ok = False
            print('SELFTEST FAIL: خطوة بلا if: عدّت')
        else:
            print('SELFTEST OK: «مامقاسش» بلا if: ⇒ failed')
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    print('SELFTEST: ' + ('PASS' if ok else 'FAIL'))
    return 0 if ok else 1


def cli(argv):
    """عقد `tools/gate/*`: `--tree <root>` و`verdict=PASS/FAIL` في آخر سطر، وrc=0/1/2.

    2026-12-13: الموديول ده كان معرّف ومحدش بيناديه (G203: موديول بوابة مش متوصّل). اتوصّل بـG221،
    وده العقد اللي `_gate_script` بيقراه.
    """
    if '--selftest' in argv:
        return selftest()
    root = '.'
    for i, a in enumerate(argv):
        if a == '--tree' and i + 1 < len(argv):
            root = argv[i + 1]
        elif a.startswith('--tree='):
            root = a.split('=', 1)[1]
        elif not a.startswith('--') and i == 0:
            root = a
    rc = main(root)
    if rc == 2:
        print('verdict=NOT_MEASURED')
        return 2
    print('verdict=' + ('PASS' if rc == 0 else 'FAIL'))
    return 0 if rc == 0 else 1


if __name__ == '__main__':
    sys.exit(cli(sys.argv[1:]))
