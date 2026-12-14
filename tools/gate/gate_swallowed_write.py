#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G445 — دالة `Unit` فيها كتابة، وفشل الكتابة **مهضوم**.

`Unit` مش عيب — الشاشة بترجّع `Unit` وده الصح. العيب إن الكتابة تفشل ومحدش يعرف: لا الشرط بيتقرا،
ولا رسالة بتظهر، ولا عدّاد بيزيد، ولا استثناء بيطلع. المستخدم بيفتكر إن الحاجة اتخزنت وهي مش متخزنة.

تلات درجات للتعامل مع الفشل، والبوابة بتقبل التلاتة:
  ١) النتيجة **مستخدمة** في نفس المكان: `if (UserData.put(...))` · `val ok = ...` · `when { ... -> UserData.add(...) }`.
  ٢) **متحوّلة** في نفس الدالة: WriteFaults.fail · fail = · ErrLog.log · throw · require · ?: · runCatching · catch · ReadFail.fail · StatusReport.
  ٣) **متحوّلة في المنادي**: كل نداء للدالة جوه runCatching/try/Guard.safe/.onFailure (قياس بالاسم عبر الشجرة،
     ولازم **كل** المنادين — واحد سايب ⇒ عيب). مفيش منادي ⇒ FAIL بسببه.

الاستخدام:  python3 tools/gate/gate_swallowed_write.py --tree .  |  --selftest
الخروج: 0 PASS · 1 FAIL · 2 NA (صفر مصادر/صفر نداءات = مش نجاح)
"""
import argparse
import os
import re
import shutil
import sys
import tempfile

ROOTS = ('app/src/main', 'core/src/main')

WRITE = re.compile(r'\b(?:UserData\.(?:put|add|removeAt|setFlag|setInput)|CryptoStore\.(?:writeNow|write)'
                   r'|AtomicIo\.(?:write|writeText|append)|\.writeText\s*\(|\.writeBytes\s*\(|FileOutputStream'
                   r'|\.renameTo\s*\(|\.delete\s*\()')
SURF = re.compile(r'WriteFaults\.fail\s*\(|\bfail\s*=\s*(?!null)|\bErrLog\.log\s*\(|\bthrow\b|\brequire\s*\('
                  r'|\bcheck\s*\(|\?\:|runCatching|\bcatch\s*\(|ReadFail\.fail\s*\(|StatusReport\.')
CALLER_SAFE = re.compile(r'runCatching|\btry\s*\{|Guard\.safe\s*\(|\.onFailure\s*\{')


def code_only(t):
    t = re.sub(r"/\*.*?\*/", lambda m: "\n" * m.group(0).count("\n"), t, flags=re.S)
    t = "\n".join(re.sub(r"//.*$", "", l) for l in t.split("\n"))
    out, i = [], 0
    while i < len(t):
        if t[i] == '"':
            j = i + 1
            while j < len(t):
                if t[j] == "\\":
                    j += 2
                    continue
                if t[j] == '"':
                    break
                j += 1
            out.append('""')
            i = j + 1
        else:
            out.append(t[i])
            i += 1
    return "".join(out)


def close(text, i):
    d = 0
    while i < len(text):
        if text[i] in "({[":
            d += 1
        elif text[i] in ")}]":
            d -= 1
            if d == 0:
                return i
        i += 1
    return len(text) - 1


def funcs(t):
    for m in re.finditer(r'\bfun\s+(?:<[^>]*>\s*)?(?:[\w.]+\.)?(\w+)\s*\(', t):
        i = close(t, m.end() - 1)
        rm = re.match(r'\s*:\s*([\w<>?.,\s]+?)\s*(?:\{|=(?!=))', t[i + 1:i + 200])
        ret = rm.group(1).strip() if rm else None
        j, d = i + 1, 0
        while j < len(t):
            if t[j] in '<([':
                d += 1
            elif t[j] in '>)]':
                d -= 1
            elif d == 0 and t[j] in '{=':
                break
            elif d == 0 and t[j] == '\n' and t[j - 1] != ',':
                break
            j += 1
        if j < len(t) and t[j] == '{':
            body = t[j:close(t, j) + 1]
        elif j < len(t) and t[j] == '=':
            body = t[j + 1:t.find("\n", j + 1)]
        else:
            body = ""
        yield m.group(1), ret, body, m.start()


def scan(root):
    tree = os.path.abspath(root)
    code = {}
    for r in ROOTS:
        base = os.path.join(tree, r)
        if not os.path.isdir(base):
            continue
        for dp, _, fs in os.walk(base):
            for f in fs:
                if f.endswith('.kt'):
                    p = os.path.join(dp, f)
                    code[os.path.relpath(p, tree)] = code_only(open(p, encoding='utf-8', errors='replace').read())
    sites = []
    for rel, t in code.items():
        for name, ret, body, _pos in funcs(t):
            if ret not in (None, 'Unit') or not body:
                continue
            for m in WRITE.finditer(body):
                s = max(body.rfind('{', 0, m.start()), body.rfind(';', 0, m.start()), body.rfind('\n', 0, m.start()))
                prefix = body[s + 1:m.start()].strip()
                used = prefix != '' and not re.fullmatch(r'(?:else|try|finally)?', prefix)
                line = t.count('\n', 0, t.find(body) + m.start()) + 1
                sites.append((rel, line, name, used, bool(SURF.search(body))))
    swallowed = []
    for rel, line, name, used, surfaced in sites:
        if used or surfaced:
            continue
        callers = []
        for crel, t in code.items():
            for cm in re.finditer(r'\b' + re.escape(name) + r'\s*\(', t):
                decl = t.find('fun ' + name)
                if decl >= 0 and abs(cm.start() - decl) < 200:
                    continue
                cs = max(t.rfind('{', 0, cm.start()), t.rfind(';', 0, cm.start()), t.rfind('\n', 0, cm.start()))
                callers.append((crel, bool(CALLER_SAFE.search(t[max(0, cs - 400):cm.start()]))))
        if callers and all(ok for _r, ok in callers):
            continue
        if not callers:
            swallowed.append((rel, line, name, 'مفيش منادي — الفشل مش متعامل معاه في أي مكان'))
        else:
            bad = [r for r, ok in callers if not ok]
            swallowed.append((rel, line, name, 'منادي مش متعامل: ' + bad[0]))
    return sites, swallowed


def verdict(root):
    tree = os.path.abspath(root)
    if not any(os.path.isdir(os.path.join(tree, r)) for r in ROOTS):
        return None, {'note': 'MISSING — مفيش app/src/main ولا core/src/main؛ صفر مصادر مش نجاح'}
    sites, swallowed = scan(tree)
    if not sites:
        return None, {'note': 'MISSING — صفر نداء كتابة في دوال Unit: الشجرة مش مقاسة، مش نظيفة'}
    return (len(swallowed) == 0), {'sites': len(sites),
                                   'used': sum(1 for s in sites if s[3]),
                                   'swallowed': swallowed}


def gate(root):
    ok, r = verdict(root)
    if ok is None:
        return None, r.get('note', 'غير مقيسة')
    detail = 'write_sites_in_unit_fns=%d · used=%d · swallowed=%d' % (r['sites'], r['used'], len(r['swallowed']))
    if ok:
        return True, detail
    return False, detail + ' · ' + '; '.join('%s:%d %s (%s)' % (a, b, c, d) for a, b, c, d in r['swallowed'][:5])


GOOD = '''package com.zadmuslim.app2

object ZzGoodSave {
    var fail: String? = null
    fun save(person: String) {
        if (person.isBlank()) { fail = "no name"; return }
        when {
            UserData.add(person, 1L) -> { fail = null }
            else -> fail = "not saved"
        }
    }
}
'''

BAD = '''package com.zadmuslim.app2

object ZzBadSave {
    fun save(f: java.io.File) {
        AtomicIo.write(f, byteArrayOf(1, 2, 3))
    }
}
'''


def selftest():
    base = tempfile.mkdtemp(prefix='g445-')
    ok = True
    try:
        for label, text, want in (('green-wave', GOOD, True), ('red-unhandled', BAD, False)):
            t = os.path.join(base, label)
            d = os.path.join(t, 'app/src/main/java/com/zadmuslim/app2')
            os.makedirs(d)
            open(os.path.join(d, label + '.kt'), 'w', encoding='utf-8').write(text)
            v, r = verdict(t)
            print('%-15s => %s %s' % (label, v, [x[:3] for x in r.get('swallowed', [])]))
            ok = ok and v is want
        t = os.path.join(base, 'empty')
        os.makedirs(os.path.join(t, 'app/src/main/java'))
        v, r = verdict(t)
        print('%-15s => %s %s' % ('empty', v, r.get('note', '')[:40]))
        ok = ok and v is None
        print('selftest=' + ('PASS' if ok else 'FAIL'))
        return 0 if ok else 1
    finally:
        shutil.rmtree(base, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    ok, r = verdict(a.tree)
    if ok is None:
        print('verdict=NA — ' + r.get('note', ''))
        return 2
    for a_, b_, c_, d_ in r['swallowed'][:40]:
        print('FAIL %s:%d %s() — %s' % (a_, b_, c_, d_))
    print('write_sites_in_unit_fns=%d used=%d swallowed=%d' % (r['sites'], r['used'], len(r['swallowed'])))
    print('verdict=' + ('PASS' if ok else 'FAIL'))
    return 0 if ok else 1


GATE_ID = 'G445'
NAME = 'دالة Unit فيها كتابة وفشلها مهضوم (النتيجة مش مستخدمة ومش متحوّلة لرسالة/عدّاد/استثناء)'
CANARY = ('__files__', [
    ('app/src/main/java/com/zadmuslim/app2/ZzSwallowedWrite.kt',
     'package com.zadmuslim.app2\n\nobject ZzSwallowedWrite {\n'
     '    fun save(f: java.io.File) {\n'
     '        AtomicIo.write(f, byteArrayOf(1, 2, 3))\n'
     '    }\n}\n'),
])

if __name__ == '__main__':
    sys.exit(main())
