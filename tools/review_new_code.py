# -*- coding: utf-8 -*-
"""مراجعة آلية للكود الجديد (Res/Faults · سقف Json · sync_pins · تغطية البصمات).
الأمر: python3 review_new_code.py <root>"""
import os, re, sys

ROOT = sys.argv[1] if len(sys.argv) > 1 else 'src3'
K = [os.path.join(d, f) for d, _, fs in os.walk(ROOT) for f in fs if f.endswith('.kt')]
ALL = [os.path.join(d, f) for d, _, fs in os.walk(ROOT) for f in fs if f.endswith(('.kt', '.kts'))]
def rd(p): return open(p, encoding='utf-8', errors='replace').read()
def find(name): return [p for p in K if p.endswith('/' + name)]
rows = []
def add(n, v, lim, ok): rows.append((n, v, lim, 'PASS' if ok else 'FAIL'))

res = find('Res.kt')
add('Res.kt موجود', len(res), '= 1', len(res) == 1)
if res:
    s = rd(res[0])
    add('sealed class Res', int(bool(re.search(r'sealed class Res', s))), '= 1', bool(re.search(r'sealed class Res', s)))
    add('object Faults', int(bool(re.search(r'object Faults', s))), '= 1', bool(re.search(r'object Faults', s)))
    add('Faults.bad', len(re.findall(r'fun bad\(', s)), '>= 1', bool(re.search(r'fun bad\(', s)))
    add('Faults.last', int(bool(re.search(r'val last|var last', s))), '= 1', bool(re.search(r'val last|var last', s)))
    msgs = re.findall(r'"([^"]*[\u0621-\u064A][^"]*)"', s)
    add('رسايل عربية', len(msgs), '>= 9', len(msgs) >= 9)
    add('رسايل بكلمات لاتينية', sum(1 for m in msgs if re.search(r'[A-Za-z]', m)), '= 0', not any(re.search(r'[A-Za-z]', m) for m in msgs))
else:
    for n in ['sealed class Res', 'object Faults', 'Faults.bad', 'Faults.last', 'رسايل عربية', 'رسايل لاتينية']:
        add(n, 'غائب', '-', False)

jsonf = [p for p in K if p.endswith('/Json.kt')]
if jsonf:
    s = rd(jsonf[0])
    cap = re.findall(r'(16_?777_?216|MAX_LEN|MAX_SIZE|MAX_CHARS)', s)
    add('سقف حجم فى Json', len(cap), '>= 1', bool(cap))
    add('السقف قبل التحليل', int(bool(re.search(r'(if \(s\.length >|require\(s\.length)', s))), '= 1', bool(re.search(r'(if \(s\.length >|require\(s\.length)', s)))
    add('السقف على بايتات', int(bool(re.search(r'toByteArray\(\)\.size', s))), 'معلوم', True)
else:
    add('Json.kt', 'غائب', '-', False)

main = [p for p in K if '/src/main/' in p]
tot = swallow = 0
for p in main:
    L = rd(p).split('\n')
    for i, l in enumerate(L):
        if re.search(r'catch\s*\(\s*\w*\s*:\s*Exception', l):
            tot += 1
            nxt = ' '.join(L[i:i + 4])
            if not re.search(r'Faults\.bad|ErrLog|Res\.Bad|Result\.Bad|throw', nxt):
                swallow += 1
add('catch بيسجّل السبب', tot - swallow, '= الإجمالى', swallow == 0)
add('catch بيبلع', swallow, '= 0', swallow == 0)

tools_dir = os.path.join(ROOT, 'tools')
pins = os.listdir(tools_dir) if os.path.isdir(tools_dir) else []
add('sync_pins.py', int('sync_pins.py' in pins), '= 1', 'sync_pins.py' in pins)
integ = [p for p in K if p.endswith('/Integrity.kt')]
if integ:
    s = rd(integ[0])
    n = len(re.findall(r'"[a-f0-9]{60,64}"', s))
    add('بصمات Integrity', n, '>= 37', n >= 37)

# سقف القراءة: كل ملف بيقرأ نص لازم يفحص الحجم قبل readText
unguarded = [p for p in main if 'readText' in rd(p) and not re.search(r'length\(\)\s*>|MAX_BYTES|MAX_DATA_BYTES|checkedText', rd(p))]
add('قارئ بلا فحص حجم', len(unguarded), '= 0', not unguarded)

# وصلة Res/Faults: عدد مواضع الاستخدام خارج Res.kt
wired = 0
for p in main:
    if p.endswith('/Res.kt'):
        continue
    wired += len(re.findall(r'Res\.of\(|Faults\.bad\(|Faults\.last', rd(p)))
add('وصلة Res/Faults', wired, '>= 1', wired >= 1)

# حاجز التوقيع: البناء يرفض يطلّع APK غير موقّع
bg = [p for p in ALL if p.endswith('/app/build.gradle.kts')]
if bg:
    g = rd(bg[0])
    m = re.search(r'gradle\.taskGraph\s*\.\s*whenReady\s*\{', g)
    block = ''
    if m:
        i = m.end() - 1; depth = 0
        for j in range(i, len(g)):
            if g[j] == '{': depth += 1
            elif g[j] == '}':
                depth -= 1
                if depth == 0: block = g[i:j + 1]; break
    guard = bool(block) and 'GradleException' in block
    tasks_cov = sum(1 for t in ('assembleRelease', 'bundleRelease', 'assembleShip', 'bundleShip') if t in block)
    add('حاجز keystore', int(guard), '= 1', guard)
    add('تغطية المهام', tasks_cov, '= 4', tasks_cov == 4)
    add('forkEvery', int('forkEvery' in g), '= 1', 'forkEvery' in g)
else:
    add('build.gradle.kts', 0, '= 1', False)

for r in rows:
    print('%-28s %-12s %-12s %s' % r)
print('VERDICT:', 'PASS' if all(r[3] == 'PASS' for r in rows) else 'FAIL (%d)' % sum(1 for r in rows if r[3] == 'FAIL'))

if __name__ == '__main__':
    pass
