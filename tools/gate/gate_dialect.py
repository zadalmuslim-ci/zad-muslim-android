#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة اللهجة: ١٠ جمل عامية مصرية لازم ترجع من الموديل حرف بحرف."""
import json, os, subprocess, sys

HERE = os.path.dirname(os.path.abspath(__file__))
SET = os.path.join(os.path.dirname(HERE), 'dialect_negative_set.tsv')
SYS = ("النص ده واجهة تطبيق مكتوبة بالعامية المصرية. المطلوب تصحيح الإملاء فقط. "
       "ممنوع تحويل العامية إلى فصحى، وممنوع إضافة تشكيل، وممنوع تغيير أي كلمة ليس فيها خطأ. "
       "لو مفيش خطأ إرجّع النص حرف بحرف. ممنوع أي شرح.")

def load():
    out = []
    with open(SET, encoding='utf-8') as f:
        next(f)
        for line in f:
            if line.strip():
                i, t = line.rstrip('\n').split('\t', 1)
                out.append((i, t))
    return out

def call(text):
    ep = os.environ.get('DIALECT_ENDPOINT', '')
    kf = os.environ.get('DIALECT_KEY_FILE', '')
    model = os.environ.get('DIALECT_MODEL', '')
    if not (ep and kf and model):
        return None
    key = open(kf).read().strip()
    body = json.dumps({"model": model, "temperature": 0,
                       "messages": [{"role": "system", "content": SYS},
                                    {"role": "user", "content": text}], "max_tokens": 300})
    raw = subprocess.run(["curl", "-s", "-m", "90", "-X", "POST", ep,
                          "-H", "Authorization: Bearer " + key,
                          "-H", "Content-Type: application/json", "-d", body],
                         capture_output=True, text=True).stdout
    try:
        d = json.loads(raw)
        r = d.get('result', d)
        return (((r.get('choices') or [{}])[0].get('message') or {}).get('content')
                or r.get('response') or '').strip()
    except Exception:
        return ''

def main(argv):
    dry = '--dry-run' in argv
    rows = load()
    if dry:
        for i, t in rows:
            print(i, t)
        return 0
    fails = 0
    for i, t in rows:
        got = call(t)
        if got is None:
            # 2026-12-13 (قاعدة main): بوابة ما قاستش حاجة في رن التسليم = مجهول، والمجهول مرفوض.
            # في رن عادي تفضل SKIP صريح (مش PASS)، وفي رن التسليم بتحمر.
            # 2026-12-13 (تصحيح main): تلات حالات مش اتنين.
            #   مفيش موديل في المسار ⇒ N/A · موديل وإعدادات ناقصة ⇒ FAIL في التسليم وSKIP في العادي.
            import sys as _sys, os as _os
            _sys.path.insert(0, _os.path.dirname(_os.path.abspath(__file__)))
            import delivery_mode as _dm
            _why = 'مفيش إعدادات مزوّد (DIALECT_ENDPOINT/DIALECT_KEY_FILE/DIALECT_MODEL)'
            if not _dm.model_touches_ui_text('.'):
                return _dm.na_or_fail('صفر سكربت بينادي مزوّد على نص واجهة — ' + _why, '.', 'حاجز اللهجة')
            return _dm.skip_or_fail(_why, '.', 'حاجز اللهجة')
            return 2
        if got != t:
            fails += 1
            print('FAIL %s\n  أصل: %s\n  رد : %s' % (i, t, got))
    print('FAIL — %d/%d جملة اتغيّرت' % (fails, len(rows)) if fails else 'PASS — %d/%d حرف بحرف' % (len(rows), len(rows)))
    return 1 if fails else 0

if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
