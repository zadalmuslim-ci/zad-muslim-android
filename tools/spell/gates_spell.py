#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
بوابة الفحص الإملائي — تُدمج في tools/gates.py.

الفكرة: لا نعيد فحص ٣٥٧ ميجا في كل بناء. نثبّت بصمة كل ملف نصي بعد التصحيح،
والبوابة تفحص الملفات اللي اتغيّرت بس. أي ملف رجع فيه خطأ إملائي كان اتصلح
يفشل البناء، وأي ملف جديد يدخل بلا فحص يفشل البناء كمان.

الاستخدام في tools/gates.py:

    from gates_spell import g_spell, SPELL_GATES
    GATES.append(SPELL_GATES[0])          # ('G_SPELL', 'الفحص الإملائي', g_spell)

الأوامر:
    python3 tools/gates_spell.py pin      # يثبّت بصمات الحالة الحالية (بعد التصحيح)
    python3 tools/gates_spell.py check    # يشغّل البوابة وحدها
"""
import hashlib
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import arabic_ortho as A  # noqa: E402

PIN_FILE = os.path.join(HERE, 'spell_pins.json')
SUMMARY_FILE = os.path.join(HERE, 'spell_summary.json')
TEXT_DIRS = [
    'app/src/main/assets/vol/data/oi_lz',
    'app/src/main/assets/data/oi_lz',
    'data/oi_lz',
    'assets/vol/data/oi_lz',
]
# أعطال محقونة: الماسح لازم يكتشفها، وإلا البوابة نفسها معطوبة
CANARY = [
    ('قال فى الباب', 'R001'),
    ('هذة المسئلة', 'R001'),
    ('الى المسجد', 'R001'),
    ('علية السلام', 'R002'),
    ('رضى الله عنه', 'R002'),
    ('کتاب', 'R015'),
    ('محـــمد', 'R016'),
]


def _find_text_dir(root):
    env = os.environ.get('ZAD_TEXT_DIR')
    if env and os.path.isdir(env):
        return env
    for rel in TEXT_DIRS:
        p = os.path.join(root, rel)
        if os.path.isdir(p):
            return p
    return None


def _sha256(path):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        for chunk in iter(lambda: f.read(1 << 20), b''):
            h.update(chunk)
    return h.hexdigest()


def _canary_ok():
    for text, rule in CANARY:
        fixes, reviews = A.scan_line(text, 1, {}, {'min_freq': 25})
        rules = {x['rule'] for x in fixes} | {x['rule'] for x in reviews}
        if rule not in rules:
            return False, f'الماسح لا يكتشف العطل المحقون {rule} في «{text}»'
    return True, 'الماسح يكتشف كل الأعطال المحقونة'


def pin(root):
    """يثبّت بصمات الحالة الحالية لكل ملفات النصوص."""
    tdir = _find_text_dir(root)
    if not tdir:
        print('FAIL: مجلد نصوص الكتب غير موجود')
        return 1
    pins = {}
    for path, kind in A.iter_text_files(tdir):
        rel = os.path.relpath(path, tdir)
        pins[rel] = _sha256(path)
    with open(PIN_FILE, 'w', encoding='utf-8') as f:
        json.dump(pins, f, ensure_ascii=False, indent=0, sort_keys=True)
    print(f'pinned {len(pins)} ملف -> {PIN_FILE}')
    return 0


def g_spell(root):
    """بوابة gates.py: (ok, detail) — ok=None يعني غير مقيس (N/A)."""
    tdir = _find_text_dir(root)
    if not tdir:
        return None, 'نصوص الكتب غير موجودة في الشجرة'
    ok, why = _canary_ok()
    if not ok:
        return False, why
    if not os.path.exists(PIN_FILE):
        return False, 'لا يوجد تثبيت إملائي (tools/spell_pins.json)'
    with open(PIN_FILE, encoding='utf-8') as f:
        pins = json.load(f)
    freq = A.load_freq(os.path.join(HERE, 'spell_freq.json'))
    opts = {'min_freq': 25, 'vocalized': False}
    bad, checked, missing = [], 0, []
    for path, kind in A.iter_text_files(tdir):
        rel = os.path.relpath(path, tdir)
        if rel not in pins:
            missing.append(rel)
            continue
        if _sha256(path) == pins[rel]:
            continue
        checked += 1
        try:
            text = A.read_text(path, kind)
        except Exception as e:
            bad.append(f'{rel}: غير قابل للقراءة ({e})')
            continue
        n = 0
        samples = []
        for ln, line in enumerate(text.splitlines(), 1):
            fixes, _ = A.scan_line(line, ln, freq, opts)
            if fixes:
                n += len(fixes)
                if len(samples) < 2:
                    samples.append(f'{fixes[0]["original"]}→{fixes[0]["proposed"]} (س{ln})')
        if n:
            bad.append(f'{rel}: {n} خطأ — ' + ' · '.join(samples))
    if missing:
        return False, f'{len(missing)} ملف نصي جديد بلا تثبيت إملائي: ' + '، '.join(missing[:4])
    if bad:
        return False, 'رجوع أخطاء إملائية: ' + ' · '.join(bad[:4])
    return True, f'{len(pins)} ملف مثبَّت، {checked} ملف متغيّر مفصول، صفر خطأ إملائي'


SPELL_GATES = [('G_SPELL', 'الفحص الإملائي لنصوص الكتب', g_spell)]


if __name__ == '__main__':
    cmd = sys.argv[1] if len(sys.argv) > 1 else 'check'
    root = sys.argv[2] if len(sys.argv) > 2 else os.getcwd()
    if cmd == 'pin':
        sys.exit(pin(root))
    ok, detail = g_spell(root)
    label = 'N/A' if ok is None else ('PASS' if ok else 'FAIL')
    print(f'{label} {detail}')
    sys.exit(0 if ok in (True, None) else 1)
