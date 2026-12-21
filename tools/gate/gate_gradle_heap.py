#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G670 — كل workflow فيه Gradle لازم يحدّد GRADLE_OPTS، وgradle.properties هو الأرضية.

العطل اللي بتمنعه (مقاس ٤ مرات في يوم واحد ٢٠٢٦-١٢-١٤): جوب بلا `GRADLE_OPTS` بياخد الـheap من
`gradle.properties` (كان `-Xmx1100m`)، فـ`:app:packageDebugUnitTestForUnitTest` بيموت بـ
`java.lang.OutOfMemoryError: Java heap space` جوّه `com.android.zipflinger.Compressor.deflate`
⇒ صفر تست وصفر صورة، والجوب يبان «فشل في التستات» وهو ما وصلش للتستات.
آخرها: جوب `screens` في رن 49184701669 (RENDERED=0 COVERAGE_ROWS=0) · وجوب `single-test`.

القاعدة:
  ١) `gradle.properties` لازم يكون فيه `org.gradle.jvmargs` بـ`-Xmx4g` أو أكتر (الأرضية).
  ٢) أي ملف في `.github/workflows/` بينادي `gradle` أو `./gradlew` لازم يذكر `GRADLE_OPTS`.
  ٣) صفر workflow بـGradle = **أحمر** (بوابة على صفر مدخلات مش بوابة).

  python3 tools/gate/gate_gradle_heap.py --tree .
  python3 tools/gate/gate_gradle_heap.py --tree . --selftest
"""
import argparse
import os
import pathlib
import re
import shutil
import sys
import tempfile

NAME = "كل workflow فيه Gradle بيحدّد GRADLE_OPTS + gradle.properties هو الأرضية"
MIN_HEAP_GB = 2   # 2026-12-21 (أمر main): أقل من ٢g ⇒ R8/dex بيموت OOM
MAX_HEAP_GB = 4   # وأعلى من ٤g بيجوّع الـrunner (٧ جيجا، نواتين)
GRADLE_CALL = re.compile(r'(^|[\s;&|(])\.?/?gradlew?\b', re.M)
OPTS = 'GRADLE_OPTS'


def _heap_gb(text):
    m = re.search(r'-Xmx(\d+)([gGmM])', text or '')
    if not m:
        return 0.0
    n = int(m.group(1))
    return float(n) if m.group(2) in 'gG' else n / 1024.0


def gate(root='.'):
    """(ok, msg) — الشرح فوق."""
    tree = pathlib.Path(root).resolve()
    props = tree / 'gradle.properties'
    wf_dir = tree / '.github' / 'workflows'
    if not props.is_file():
        return False, 'MISSING gradle.properties — الأرضية مش معروفة'
    if not wf_dir.is_dir():
        return False, 'MISSING .github/workflows — مفيش حاجة تتقاس'

    floor = _heap_gb(props.read_text(encoding='utf-8', errors='replace'))
    gradle_wf, missing = [], []
    for p in sorted(wf_dir.glob('*.yml')) + sorted(wf_dir.glob('*.yaml')):
        text = p.read_text(encoding='utf-8', errors='replace')
        if not GRADLE_CALL.search(text):
            continue
        gradle_wf.append(p.name)
        if OPTS not in text:
            missing.append(p.name)

    if not gradle_wf:
        return False, 'صفر workflow بينادي Gradle — الفحص مش قايس حاجة (FAIL مش PASS)'

    problems = []
    # 2026-12-21 (أمر main): مدى، مش أرضية. ٤g نفسه عدّى (البناء نجح عليه فعلًا @bb354cb7).
    if floor < MIN_HEAP_GB or floor > MAX_HEAP_GB:
        problems.append('gradle.properties org.gradle.jvmargs=%sg خارج المدى (%dg ≤ X ≤ %dg)'
                        % (floor, MIN_HEAP_GB, MAX_HEAP_GB))
    if missing:
        problems.append('%d/%d workflow بـGradle بلا %s: %s'
                        % (len(missing), len(gradle_wf), OPTS, ' · '.join(missing)))
    if problems:
        return False, 'FAIL — ' + ' | '.join(problems)
    return True, ('مدى %d–%dg في gradle.properties (القياس %sg) · %d/%d workflow بـGradle فيهم %s'
                  % (MIN_HEAP_GB, MAX_HEAP_GB, floor, len(gradle_wf), len(gradle_wf), OPTS))


def selftest():
    d = tempfile.mkdtemp()
    try:
        def build(props, wf_text):
            wf = os.path.join(d, '.github', 'workflows')
            shutil.rmtree(os.path.join(d, '.github'), ignore_errors=True)
            os.makedirs(wf, exist_ok=True)
            open(os.path.join(d, 'gradle.properties'), 'w', encoding='utf-8').write(props)
            open(os.path.join(wf, 'ci.yml'), 'w', encoding='utf-8').write(wf_text)
            return gate(d)

        good = build('org.gradle.jvmargs=-Xmx4g -XX:MaxMetaspaceSize=1g\n',
                     'env:\n  GRADLE_OPTS: "-Dorg.gradle.jvmargs=-Xmx4g"\nsteps:\n  - run: gradle :app:assembleCiTest\n')
        bad_floor = build('org.gradle.jvmargs=-Xmx1100m\n',
                          'env:\n  GRADLE_OPTS: "-Dorg.gradle.jvmargs=-Xmx4g"\nsteps:\n  - run: gradle :app:assembleCiTest\n')
        bad_wf = build('org.gradle.jvmargs=-Xmx4g\n',
                       'steps:\n  - run: gradle :app:testDebugUnitTest\n')
        empty = build('org.gradle.jvmargs=-Xmx4g\n', 'steps:\n  - run: echo hi\n')
        # 2026-12-21: الكاناري بيزرع القيمة اللي البوابة المفروض ترفضها — ٨g فوق السقف و١g تحت الأرضية.
        bad_high = build('org.gradle.jvmargs=-Xmx8g\n',
                         'env:\n  GRADLE_OPTS: "-Dorg.gradle.jvmargs=-Xmx4g"\nsteps:\n  - run: gradle :app:assembleCiTest\n')
        bad_low = build('org.gradle.jvmargs=-Xmx1g\n',
                        'env:\n  GRADLE_OPTS: "-Dorg.gradle.jvmargs=-Xmx4g"\nsteps:\n  - run: gradle :app:assembleCiTest\n')
        ok = (good[0] and not bad_floor[0] and not bad_wf[0] and not empty[0]
              and not bad_high[0] and not bad_low[0])
        print('  سليم: %s — %s' % ('PASS' if good[0] else 'FAIL (غلط!)', good[1]))
        print('  أرضية ١١٠٠م: %s — %s' % ('FAIL (المطلوب)' if not bad_floor[0] else 'PASS (غلط!)', bad_floor[1]))
        print('  workflow بلا GRADLE_OPTS: %s — %s' % ('FAIL (المطلوب)' if not bad_wf[0] else 'PASS (غلط!)', bad_wf[1]))
        print('  صفر Gradle: %s — %s' % ('FAIL (المطلوب)' if not empty[0] else 'PASS (غلط!)', empty[1]))
        print('  سقف ٨g: %s — %s' % ('FAIL (المطلوب)' if not bad_high[0] else 'PASS (غلط!)', bad_high[1]))
        print('  أرضية ١g: %s — %s' % ('FAIL (المطلوب)' if not bad_low[0] else 'PASS (غلط!)', bad_low[1]))
        print('CANARY %s' % ('PASS' if ok else 'FAIL'))
        return 0 if ok else 1
    finally:
        shutil.rmtree(d, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    ok, msg = gate(a.tree)
    print('GATE GRADLE-HEAP: %s — %s' % ('OK' if ok else 'FAIL', msg))
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main())
