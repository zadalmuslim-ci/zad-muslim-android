#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G_WORKFLOWS — كل ملف في `.github/workflows` لازم يتحمّل، وكل job له خطوات سليمة.

السبب (٢١ ديسمبر ٢٠٢٦، مقيس): تعديل على `apk-only.yml` حطّ خطوة **بين** `- name:` و`uses:` بتاع
خطوة الرفع. الـYAML فضل «صالح» عند أي محلّل، بس GitHub رفض الملف: **الرن طلع `failure` بصفر
jobs** — يعني مش فشل بناء، ده فشل ملف، وحد يقراه يفتكره فشل ترجمة.

البوابة بتفحص:
  ١) الملف بيتحلّل YAML.
  ٢) عنده `jobs` وكل job عنده `runs-on` وخطوات.
  ٣) كل خطوة عندها **واحد بالظبط** من `uses` أو `run` — لا الاتنين ولا ولا واحد.
  ٤) مفيش خطوة فيها `with` بلا `uses` (ده توقيع الخطوة المكسورة فوق).

  python3 tools/gate_workflows.py --tree .
  python3 tools/gate_workflows.py --canary
"""
import argparse
import glob
import os
import shutil
import sys
import tempfile


def _yaml():
    try:
        import yaml  # noqa: F401
        return yaml
    except ImportError:
        sys.exit('FAIL: محتاج PyYAML — python3 -m pip install pyyaml')


def _dup_keys(path):
    """مفاتيح YAML مكررة على نفس المستوى — GitHub بيرفض الملف كله بصمت، و`safe_load` بيبلعها.

    2026-12-21 (أمر main): البوابة كانت بتقول في وصفها «عدّاد مفاتيح مكررة» ومكانش فيه عدّاد.
    الكاناري بيزرع `env:` مرتين والبوابة كانت بتعدّيه ⇒ MISSED. PyYAML بياخد الأخير ويسكت،
    فالكشف لازم يكون على شجرة الـnodes قبل البناء، مش بعد `safe_load`.
    """
    yaml = _yaml()
    out = []
    try:
        nodes = list(yaml.compose_all(open(path, encoding='utf-8').read()))
    except Exception:
        return out
    def walk(node, trail):
        if isinstance(node, yaml.MappingNode):
            seen = set()
            for k, v in node.value:
                key = getattr(k, 'value', None)
                if key in seen:
                    out.append('%s: مفتاح YAML مكرر %r تحت %s'
                               % (os.path.basename(path), key, trail or 'الجذر'))
                seen.add(key)
                walk(v, trail + '/' + str(key))
        elif isinstance(node, yaml.SequenceNode):
            for i, v in enumerate(node.value):
                walk(v, trail + '[%d]' % i)
    for n in nodes:
        walk(n, '')
    return out

def check_file(path):
    yaml = _yaml()
    try:
        d = yaml.safe_load(open(path, encoding='utf-8'))
    except Exception as e:
        return ['%s: YAML مش بيتحلّل — %s' % (os.path.basename(path), str(e)[:120])]
    if not isinstance(d, dict):
        return ['%s: مش mapping' % os.path.basename(path)]
    dup = _dup_keys(path)
    if dup:
        return dup
    jobs = d.get('jobs')
    if not isinstance(jobs, dict) or not jobs:
        return ['%s: صفر jobs — GitHub بيرفض الملف والرن بيطلع failure بلا job' % os.path.basename(path)]
    bad = []
    for jn, j in jobs.items():
        if not isinstance(j, dict):
            bad.append('%s/%s: job مش mapping' % (os.path.basename(path), jn))
            continue
        if not j.get('runs-on') and not j.get('uses'):
            bad.append('%s/%s: مفيش runs-on' % (os.path.basename(path), jn))
        steps = j.get('steps')
        if not steps:
            bad.append('%s/%s: صفر خطوات' % (os.path.basename(path), jn))
            continue
        for i, st in enumerate(steps):
            if not isinstance(st, dict):
                bad.append('%s/%s#%d: خطوة مش mapping' % (os.path.basename(path), jn, i))
                continue
            has_uses, has_run = 'uses' in st, 'run' in st
            name = st.get('name') or st.get('uses') or ('#' + str(i))
            if has_uses and has_run:
                bad.append('%s/%s#%d (%s): فيها uses وrun مع بعض' % (os.path.basename(path), jn, i, name))
            if not has_uses and not has_run:
                bad.append('%s/%s#%d (%s): مفيش uses ولا run — الخطوة مش هتتنفذ أبدًا' % (os.path.basename(path), jn, i, name))
            if 'with' in st and not has_uses:
                bad.append('%s/%s#%d (%s): فيها with بلا uses — توقيع الخطوة المكسورة' % (os.path.basename(path), jn, i, name))
    return bad


def check(tree):
    files = sorted(glob.glob(os.path.join(tree, '.github/workflows/*.yml')) +
                   glob.glob(os.path.join(tree, '.github/workflows/*.yaml')))
    if not files:
        return False, 'مفيش ملفات workflows — مش قياس'
    bad = []
    for f in files:
        bad += check_file(f)
    if bad:
        return False, '%d عيب في %d ملف:\n  ' % (len(bad), len(files)) + '\n  '.join(bad[:12])
    return True, '%d ملف workflow كلهم بيتحلّلوا وكل job له خطوات سليمة' % len(files)


def canary():
    tmp = tempfile.mkdtemp(prefix='wf_canary_')
    bad = 0
    wf = os.path.join(tmp, '.github/workflows')
    os.makedirs(wf)
    try:
        # ١) خطوة بلا uses ولا run (نفس عيب apk-only)
        open(os.path.join(wf, 'broken.yml'), 'w', encoding='utf-8').write(
            "name: x\non: push\njobs:\n  a:\n    runs-on: ubuntu-latest\n    steps:\n"
            "      - name: Upload\n        if: always()\n      - name: Gate\n        run: echo hi\n"
            "        uses: actions/upload-artifact@v4\n")
        ok, why = check(tmp)
        if ok:
            print('FAIL canary/broken-step — البوابة قبلت خطوة بلا uses ولا run'); bad += 1
        else:
            print('PASS canary/broken-step — %s' % why.splitlines()[0][:80])

        # ٢) صفر jobs
        open(os.path.join(wf, 'broken.yml'), 'w', encoding='utf-8').write("name: x\non: push\njobs: {}\n")
        ok, why = check(tmp)
        if ok:
            print('FAIL canary/no-jobs — البوابة قبلت صفر jobs'); bad += 1
        else:
            print('PASS canary/no-jobs — %s' % why.splitlines()[0][:80])

        # ٣) YAML مكسور
        open(os.path.join(wf, 'broken.yml'), 'w', encoding='utf-8').write("name: x\njobs:\n  a: [\n")
        ok, why = check(tmp)
        if ok:
            print('FAIL canary/bad-yaml — البوابة قبلت YAML مكسور'); bad += 1
        else:
            print('PASS canary/bad-yaml — %s' % why.splitlines()[0][:80])

        # ٤) الشكل السليم لازم يعدّي
        open(os.path.join(wf, 'broken.yml'), 'w', encoding='utf-8').write(
            "name: x\non: push\njobs:\n  a:\n    runs-on: ubuntu-latest\n    steps:\n"
            "      - uses: actions/checkout@v4\n      - name: run\n        run: echo hi\n")
        ok, why = check(tmp)
        if not ok:
            print('FAIL canary/positive — رفضت الشكل السليم: %s' % why[:80]); bad += 1
        else:
            print('PASS canary/positive — الشكل السليم عدّى')

        # ٥) مفتاح YAML مكرر على نفس المستوى (نفس عيب fast-lane.yml — `env:` مرتين)
        open(os.path.join(wf, 'broken.yml'), 'w', encoding='utf-8').write(
            "name: x\non: push\nenv:\n  A: 1\nenv:\n  B: 2\njobs:\n  a:\n    runs-on: ubuntu-latest\n"
            "    steps:\n      - run: echo hi\n")
        ok, why = check(tmp)
        if ok:
            print('FAIL canary/dup-key — البوابة قبلت مفتاح YAML مكرر'); bad += 1
        else:
            print('PASS canary/dup-key — %s' % why.splitlines()[0][:80])

        print('CANARY %s — %d حالة فشلت' % ('FAIL' if bad else 'OK', bad))
        return 1 if bad else 0
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default=None)
    # 2026-12-21: الـselftest بيرمي مسار الشجرة **موضعيًا** لكل بوابة (`gates.py --selftest`).
    # البوابة دي كانت بتاخد `--tree` بس، فكل تشغيل تحت الـselftest كان بيطلع ٢
    # (`unrecognized arguments: /tmp/...`) و`gate_selftest_report` كان بيعتبره فشل.
    ap.add_argument('path', nargs='?', default=None, help='جذر الشجرة (نفس معنى --tree)')
    ap.add_argument('--canary', action='store_true')
    a = ap.parse_args()
    a.tree = a.tree or a.path or '.'
    if a.canary:
        return canary()
    ok, why = check(a.tree)
    print(('workflows: PASS — ' if ok else 'workflows: FAIL — ') + why)
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main())
