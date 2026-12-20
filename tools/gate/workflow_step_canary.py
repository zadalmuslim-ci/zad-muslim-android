#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""كاناري خطوات الـworkflow: الخطوة اللي بتقيس جودة لازم تفشل لما القياس يفشل.

الفكرة: فيه خطوات في الـworkflow بتشغّل أمر قياس (gradle · gates.py) وبعدها بتقرا نتيجته.
الخطوة اللي بتبلع فشل الأمر (`|| true` أو `exit 0` في آخرها) بتعدّي وهي مش بتقيس حاجة —
يعني بوابة ميتة. الكاناري ده بيشغّل **نفس جسم الخطوة** مرتين: مرة والأمر بيفشل عمدًا
(المفروض الخطوة ترجّع غير صفر)، ومرة وهو بينجح عمدًا (المفروض ترجّع صفر).

مفيش شبكة ومفيش gradle: الأمر نفسه بيتشال من الجسم ويتحط مكانه stub.

usage: workflow_step_canary.py [--tree DIR] [--only ID,ID] [--verbose]
exit 0 لما كل الحالات تمسك، 1 لما فيه خطوة ميتة أو كاناري مكسور.
"""
import argparse
import os
import re
import subprocess
import sys
import tempfile

# (id, file, اسم الخطوة, نص السطر اللي بيتشال, stub الفشل, stub النجاح)
CASES = [
    dict(id="judge-gates", file=".github/workflows/judge.yml", step="٣ · البوابات",
         match="timeout 1500 python3 tools/gates.py",
         fail="rc=124",                       # انهيار/تجاوز وقت: مفيش gates.log خالص
         ok="printf '# PASS=1 FAIL=1 N/A=0\\nG1 FAIL x\\nG2 PASS y\\n' > gates.log; rc=1"),
    dict(id="judge-sweep", file=".github/workflows/judge.yml", step="sweep shard",
         match="gradle :app:testDebugUnitTest --tests '*ButtonSweepRobolectricTest*'",
         fail="false", ok="true", mode="static"),
    dict(id="apptests-sweep", file=".github/workflows/app-tests.yml", step="Run the sweep",
         match="gradle :app:testDebugUnitTest --tests '*ButtonSweepRobolectricTest*'",
         fail="false", ok="true", mode="static"),
    # 2026-12-14: الخطوة دي بقت قابلة للقياس بالتشغيل — الـfixture بيحط XML لكل فلتر،
    # فالبلوك اللي بيعدّ الإصابات بيلاقي حاجة، والفشل المزروع هو اللي بيحدد كود الخروج.
    dict(id="judge-topic", file=".github/workflows/judge.yml", step="٤ · TopicIndexReadsTest",
         match='gradle :app:testDebugUnitTest --tests "$F"',
         fail="rc_all=1", ok="rc_all=0",
         fixture=[("app/build/test-results/testDebugUnitTest/a.xml",
                   '<testsuite><testcase classname="com.zadmuslim.app2.TopicIndexReadsTest" name="t">'
                   '<failure message="boom"/></testcase></testsuite>'),
                  ("app/build/test-results/testDebugUnitTest/b.xml",
                   '<testsuite><testcase classname="com.zadmuslim.app2.IdleProbeTest" name="t">'
                   '<failure message="boom"/></testcase></testsuite>')]),
]

GH_EXPR = re.compile(r'\$\{\{[^}]*\}\}')


def step_body(text, step_name):
    """جسم run للخطوة اللي اسمها فيه step_name، بعد فك الإزاحة."""
    lines = text.split('\n')
    start = None
    for i, l in enumerate(lines):
        m = re.match(r'\s*- name:\s*(.+?)\s*$', l)
        if m and step_name in m.group(1):
            start = i
            break
    if start is None:
        return None
    for j in range(start + 1, min(start + 40, len(lines))):
        if re.match(r'\s*run:\s*\|', lines[j]):
            base = len(lines[j]) - len(lines[j].lstrip())
            body = []
            for k in range(j + 1, len(lines)):
                cur = lines[k]
                if cur.strip() and (len(cur) - len(cur.lstrip())) <= base:
                    break
                body.append(cur[base + 2:] if cur.strip() else '')
            return body
    return None


def replace_command(body, match, stub):
    """يشيل الأمر (مع استمرار الأسطر بـ\\) ويحط مكانه stub."""
    out, i, hit = [], 0, False
    while i < len(body):
        if not hit and match in body[i]:
            out.append(stub)
            hit = True
            while body[i].rstrip().endswith('\\') and i + 1 < len(body):
                i += 1
            i += 1
            continue
        out.append(body[i]); i += 1
    return out, hit


def run_body(body, cwd):
    script = '\n'.join(body) + '\n'
    script = GH_EXPR.sub('0', script)          # تعبيرات GitHub مش موجودة بره الـrunner
    p = os.path.join(cwd, 'step.sh')
    open(p, 'w', encoding='utf-8').write(script)
    r = subprocess.run(['bash', p], cwd=cwd, capture_output=True, text=True, timeout=120)
    return r.returncode, (r.stdout or '') + (r.stderr or '')


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--only', default='')
    ap.add_argument('--verbose', action='store_true')
    a = ap.parse_args()
    want = {x.strip() for x in a.only.split(',') if x.strip()}
    cases = [c for c in CASES if not want or c['id'] in want]
    dead, broken, unproven, ok = [], [], [], 0
    for c in cases:
        path = os.path.join(a.tree, c['file'])
        text = open(path, encoding='utf-8').read()
        body = step_body(text, c['step'])
        if body is None:
            print('BROKEN %s — الخطوة مش موجودة في %s' % (c['id'], c['file']))
            broken.append(c['id']); continue
        if c.get('mode') == 'static':
            # الخطوة اللي جسمها مش مستقل (بتنادي gradle وبتقرا ملفاته) بتتقاس بالقراءة:
            # الأمر اللي بيقيس جودة وملحق بـ`|| true` (أو `; true`) = الفشل بيتبلع بالتعريف.
            i = next((k for k, l in enumerate(body) if c['match'] in l), None)
            block = []
            while i is not None and i < len(body):
                block.append(body[i])
                if not body[i].rstrip().endswith('\\'):
                    break
                i += 1
            tail = block[-1] if block else ''
            if re.search(r'(\|\||;)\s*(true|:)\s*$', tail.strip()):
                print('DEAD %s — الأمر ملحق بـ`|| true` فالخطوة مش بتعكس فشله (%s · %s)' % (c['id'], c['file'], c['step']))
                dead.append(c['id'])
            else:
                # 2026-12-14 (مراجعة عدائية): «مفيش || true» مش إثبات. الفلب بيحصل بـ`|| echo`
                # أو `|| RESULT=0` أو `set +e` أو `continue-on-error` برضه. القراءة بتشيل الشبهة
                # بس، فبتتسجّل NOT_PROVEN — مش PASS. الإثبات الحقيقي هو الوضع dynamic.
                print('NOT_PROVEN %s — مفيش `|| true` بس لسه متقاسش بتشغيل (%s · %s)' % (c['id'], c['file'], c['step']))
                unproven.append(c['id'])
            continue
        fail_body, hit_f = replace_command(list(body), c['match'], c['fail'])
        ok_body, hit_o = replace_command(list(body), c['match'], c['ok'])
        if not hit_f or not hit_o:
            print('BROKEN %s — الأمر مش موجود في الخطوة (%s)' % (c['id'], c['match'][:50]))
            broken.append(c['id']); continue
        with tempfile.TemporaryDirectory() as d1, tempfile.TemporaryDirectory() as d2:
            for d in (d1, d2):
                for rel, txt in c.get('fixture') or []:
                    fp = os.path.join(d, rel)
                    os.makedirs(os.path.dirname(fp), exist_ok=True)
                    open(fp, 'w', encoding='utf-8').write(txt)
            rc_fail, out_f = run_body(fail_body, d1)
            rc_ok, out_ok = run_body(ok_body, d2)
        if a.verbose:
            print('--- %s fail rc=%d\n%s' % (c['id'], rc_fail, out_f[-400:]))
            print('--- %s ok rc=%d\n%s' % (c['id'], rc_ok, out_ok[-400:]))
        if rc_fail == 0:
            print('DEAD %s — الأمر فشل والخطوة رجعت صفر (%s · %s)' % (c['id'], c['file'], c['step']))
            dead.append(c['id'])
        elif rc_ok != 0:
            print('BROKEN %s — الأمر نجح والخطوة رجعت %d (%s)' % (c['id'], rc_ok, c['file']))
            broken.append(c['id'])
        else:
            print('PASS %s — فشل⇒%d · نجاح⇒0' % (c['id'], rc_fail))
            ok += 1
    print('# CASES=%d PASS=%d DEAD=%d NOT_PROVEN=%d BROKEN=%d %s' % (
        len(cases), ok, len(dead), len(unproven), len(broken),
        ('DEAD=' + ','.join(dead) if dead else '')
        + (' NOT_PROVEN=' + ','.join(unproven) if unproven else '')
        + (' BROKEN=' + ','.join(broken) if broken else '')))
    return 0 if not dead and not broken else 1


if __name__ == '__main__':
    sys.exit(main())
