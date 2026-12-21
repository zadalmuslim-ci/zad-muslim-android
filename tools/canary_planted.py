# -*- coding: utf-8 -*-
"""tools/canary_planted.py — كاناري حقيقي للبوابات اللي مالهاش: يزرع العيب اللي البوابة اتولدت عشانه
في شجرة مؤقتة ويشترط إنها تحمر، وبعدين شجرة نضيفة ويشترط إنها تعدّي.

ليه ملف مشترك: عشر بوابات كاناريها نفس الشكل (شجرة مصنوعة + عيب مزروع + الاتجاهين)،
فكتابة عشر نسخ من نفس الهيكل = عشر فرص للغلط. كل بوابة بتنادي `run('<اسم البوابة>')`.

الاستخدام من البوابة نفسها:
    if '--canary' in sys.argv:
        import canary_planted; sys.exit(canary_planted.run('gate_display_numbers'))
"""
import os
import shutil
import subprocess
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))


def _write(root, rel, text):
    p = os.path.join(root, rel)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w', encoding='utf-8') as f:
        f.write(text)


def _run(gate, root):
    return subprocess.run([sys.executable, os.path.join(HERE, gate + '.py'), root],
                          capture_output=True, text=True, timeout=180).returncode


# كل حالة: (ملفات الشجرة النضيفة, ملفات العيب المزروع) — العيب بيتضاف فوق النضيفة.
CASES = {
    'gate_display_numbers': (
        {'app/src/main/java/com/zadmuslim/app2/CanaryScreen.kt':
         'package com.zadmuslim.app2\nval canaryText = "الحجم " + CorpusImport.BYTES\n'},
        {'app/src/main/java/com/zadmuslim/app2/CanaryScreen.kt':
         'package com.zadmuslim.app2\nval canaryText = "الحجم 339 ميجا"\n'},
    ),
    'gate_drawable_refs': (
        {'app/src/main/res/drawable/zz_canary.xml': '<shape/>\n',
         'app/src/main/java/com/zadmuslim/app2/CanaryUse.kt':
         'package com.zadmuslim.app2\nval canaryIcon = R.drawable.zz_canary\n'},
        {'app/src/main/java/com/zadmuslim/app2/CanaryUse.kt':
         'package com.zadmuslim.app2\nval canaryIcon = 0\n'},
    ),
}


def run(gate):
    if gate not in CASES:
        print('CANARY %s: مفيش حالة مكتوبة — الكاناري ده لسه ما اتعملش' % gate)
        return 2
    clean, defect = CASES[gate]
    ok = True

    tmp = tempfile.mkdtemp(prefix='canary-clean-')
    try:
        for rel, text in clean.items():
            _write(tmp, rel, text)
        rc = _run(gate, tmp)
        good = (rc == 0)
        print('CANARY %-24s شجرة نضيفة: rc=%d %s' % (gate, rc, 'OK' if good else 'FAIL — البوابة حمرّت على شجرة سليمة'))
        ok = ok and good
    finally:
        shutil.rmtree(tmp, ignore_errors=True)

    tmp = tempfile.mkdtemp(prefix='canary-defect-')
    try:
        for rel, text in clean.items():
            _write(tmp, rel, text)
        for rel, text in defect.items():
            _write(tmp, rel, text)
        rc = _run(gate, tmp)
        good = (rc != 0)
        print('CANARY %-24s عيب مزروع: rc=%d %s' % (gate, rc, 'OK — مسك العيب' if good else 'FAIL — العيب عدّى'))
        ok = ok and good
    finally:
        shutil.rmtree(tmp, ignore_errors=True)

    print('CANARY %s %s' % (gate, 'OK' if ok else 'FAIL'))
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(run(sys.argv[1] if len(sys.argv) > 1 else ''))
