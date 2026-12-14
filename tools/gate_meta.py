#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G_META — بوابة على البوابات: ١٨٨ بوابة بتتقاس كلهم، مش عيّنة.

أربع قواعد، كل واحدة اتولدت من عطل حقيقي في 2026-12-13:

  ١) التسجيل قبل التنفيذ: أي `GATES.append(` بعد `if __name__ == "__main__"` بوابة مابشتغلش أبدًا.
  ٢) صفر مدخلات ≠ نجاح: كل بوابة بتتنادى على شجرة فاضية؛ اللي بترجع True على شجرة فاضية
     هي بوابة بتقول «تمام» وهي مش بتقيس.
  ٣) مفيش كاناري = مش بوابة: كل معرّف في GATES لازم يكون في CANARY.
  ٤) الكاناري بيغطي الشرط كله: مش مقيس آليًا (محتاج فهم الشرط) — بيتسجّل كـ«غير مقيس» مش PASS.

الاستخدام: gate_meta.py [TREE]
كود الخروج: 0 PASS · 1 FAIL · 2 مش مقروء
"""
import os
import signal
import sys
import tempfile
from gate_scanned import scanned

HERE = os.path.dirname(os.path.abspath(__file__))
PER_GATE_SECONDS = 5


class _Timeout(Exception):
    pass


def _alarm(_sig, _frm):
    raise _Timeout()


def check_registration_order(path):
    """(١) أي append بعد نقطة الدخول."""
    if not os.path.isfile(path):
        return None, 'gates.py مش موجود'
    lines = open(path, encoding='utf-8', errors='replace').read().split('\n')
    entry = next((i for i, l in enumerate(lines) if l.startswith('if __name__')), None)
    if entry is None:
        return [], 'مفيش نقطة دخول في gates.py (كل حاجة بتتسجل عند الاستيراد)'
    late = [i + 1 for i, l in enumerate(lines) if i > entry and 'GATES.append(' in l]
    return late, 'append بعد نقطة الدخول: %d' % len(late)


def load_registry(path=None):
    """السجل من **مسار**، مش من import.

    2026-12-13 (قرار main): الأداة كانت `import gates` — يعني بتقيس سجلها هي، ومستحيل
    يتزرع لها سجل معطوب في كاناري. نفس عيلة `git ls-files` اللي قرا شجرة تانية:
    المدخل لازم ييجي من مسار تحت سيطرة القياس.
    """
    import importlib.util
    path = path or os.path.join(HERE, 'gates.py')
    if not os.path.isfile(path):
        return None, 'السجل مش موجود: %s' % path
    spec = importlib.util.spec_from_file_location('meta_registry', path)
    mod = importlib.util.module_from_spec(spec)
    sys.path.insert(0, os.path.dirname(os.path.abspath(path)))
    spec.loader.exec_module(mod)
    return mod, ''


def check(root, registry=None):
    gates, why = load_registry(registry)
    if gates is None:
        return False, why

    problems = []
    late, why = check_registration_order(registry or os.path.join(HERE, 'gates.py'))
    if late is None:
        return None, why
    for ln in late:
        problems.append('GATES.append بعد نقطة الدخول (gates.py:%d)' % ln)

    ids = [g[0] for g in gates.GATES]
    canary = set(getattr(gates, 'CANARY', {}).keys())
    for gid in ids:
        if gid not in canary:
            problems.append('%s: مفيش كاناري' % gid)

    empty = tempfile.mkdtemp(prefix='meta-empty.')
    passed_on_nothing, errored = [], []
    old = signal.signal(signal.SIGALRM, _alarm)
    try:
        for gid, name, fn in gates.GATES:
            signal.alarm(PER_GATE_SECONDS)
            try:
                ok, detail = fn(empty)
            except _Timeout:
                errored.append('%s (تعدّى %dث)' % (gid, PER_GATE_SECONDS))
                continue
            except Exception as e:                      # بوابة بتقع = مش مقيسة، بس مش «بتعدّي»
                errored.append('%s (%s)' % (gid, type(e).__name__))
                continue
            finally:
                signal.alarm(0)
            if ok is True:
                passed_on_nothing.append(gid)
    finally:
        signal.alarm(0)
        signal.signal(signal.SIGALRM, old)

    for gid in passed_on_nothing:
        problems.append('%s: بتعدّي على شجرة فاضية (صفر مدخلات = PASS)' % gid)

    counts = getattr(gates, 'GATE_COUNTS', {})
    known = sum(1 for v in counts.values() if v is not None)
    detail = ('%d بوابة · %d كاناري · %d بتعدّي على شجرة فاضية · %d وقعت · %d مشكلة · عدّاد معروف %d/%d'
              % (len(ids), len(canary), len(passed_on_nothing), len(errored), len(problems),
                 known, len(ids)))
    if problems:
        return False, detail + ' || ' + ' · '.join(problems[:8])
    return True, detail + ' · ' + scanned(len(ids), 'gates')


def main(argv=None):
    argv = list(sys.argv[1:] if argv is None else argv)
    root = argv[0] if argv else '.'
    ok, why = check(root)
    print(('PASS' if ok else 'FAIL' if ok is False else 'N/A') + ' - G_META: ' + why)
    return 0 if ok else (1 if ok is False else 2)


if __name__ == '__main__':
    sys.exit(main())
