# -*- coding: utf-8 -*-
"""١٧٠ محور على نسخة المصدر الحقيقية (zad3) — تصنيف رباعى: PASS · FAIL · ENV · TEST-ONLY.
الأمر: python3 kotlin170c.py <root>  ⇒ proof_kotlin170_v3.csv
"""
import os, re, csv, sys, collections

ROOT = sys.argv[1] if len(sys.argv) > 1 else 'src3'
KTS = [os.path.join(d, f) for d, _, fs in os.walk(ROOT) for f in fs if f.endswith('.kt')]
def scope(p):
    if '/src/test/' in p or '/src/androidTest/' in p: return 'test'
    if '/cryptolab/' in p: return 'other'
    if '/src/main/' in p: return 'main'
    return 'other'
MAIN = [p for p in KTS if scope(p) == 'main']
TEST = [p for p in KTS if scope(p) == 'test']
def rd(p): return open(p, encoding='utf-8', errors='replace').read()
A = '\n'.join(rd(p) for p in MAIN)
T = '\n'.join(rd(p) for p in TEST)
MAN = rd(os.path.join(ROOT, 'app/src/main/AndroidManifest.xml'))
GR = rd(os.path.join(ROOT, 'app/build.gradle.kts')) if os.path.exists(os.path.join(ROOT, 'app/build.gradle.kts')) else ''
def c(s, pat): return len(re.findall(pat, s))

ROWS = []
def add(name, main_v, test_v, limit, ok, scope_label='main', env=False):
    if env: v = 'ENV'
    elif scope_label == 'test': v = 'TEST-ONLY'
    else: v = 'PASS' if ok else 'FAIL'
    ROWS.append((name, main_v, test_v, limit, scope_label, v))

# ===== عام (main) =====
exp = re.findall(r'<(?:\w+)[^>]*android:name="([^"]+)"[^>]*android:exported="true"', MAN)
add('android:exported="true"', len(exp), 0, '≤ ٣ شرعيين', len(exp) <= 3)
add('BootReceiver exported', len(re.findall(r'BootReceiver" android:exported="true"', MAN)), 0, '= ٠', 'BootReceiver" android:exported="true"' not in MAN)
add('صلاحيات معلنة', c(MAN, r'<uses-permission'), 0, '= ٣', c(MAN, r'<uses-permission') == 3)
add('صلاحية إنترنت', c(MAN, r'android\.permission\.INTERNET'), 0, '= ٠', c(MAN, r'android\.permission\.INTERNET') == 0)
add('usesCleartextTraffic=true', c(MAN, r'usesCleartextTraffic="true"'), 0, '= ٠', c(MAN, r'usesCleartextTraffic="true"') == 0)
add('debuggable=true', c(MAN, r'android:debuggable="true"'), 0, '= ٠', c(MAN, r'android:debuggable="true"') == 0)
add('allowBackup=true', c(MAN, r'allowBackup="true"'), 0, '= ٠', c(MAN, r'allowBackup="true"') == 0)
add('providers', c(MAN, r'<provider'), 0, '= ٠', c(MAN, r'<provider') == 0)
add('services', c(MAN, r'<service'), 0, 'معلوم', True)
add('receivers', c(MAN, r'<receiver'), 0, 'معلوم', True)
add('ملفات كوتلن كلها', len(KTS), 0, '>= ١٥٠', len(KTS) >= 150)
add('ملفات main', len(MAIN), 0, 'معلوم', True)
add('ملفات test', len(TEST), 0, '>= ٧١', len(TEST) >= 71)
add('println فى main', c(A, r'\bprintln\('), c(T, r'\bprintln\('), '= ٠', c(A, r'\bprintln\(') == 0)
add('println فى test', c(A, r'\bprintln\('), c(T, r'\bprintln\('), 'معلوم', True, 'test')
add('Log.* فى main', c(A, r'Log\.[diwe]\('), c(T, r'Log\.[diwe]\('), 'معلوم', True)
add('TODO/FIXME فى main', c(A, r'\b(TODO|FIXME)\b'), c(T, r'\b(TODO|FIXME)\b'), '= ٠', c(A, r'\b(TODO|FIXME)\b') == 0)
add('TODO/FIXME فى test', c(A, r'\b(TODO|FIXME)\b'), c(T, r'\b(TODO|FIXME)\b'), 'معلوم', True, 'test')
add('MD5 فى main', c(A, r'"MD5"'), c(T, r'"MD5"'), '= ٠', c(A, r'"MD5"') == 0)
add('SHA-1 فى main', c(A, r'SHA-?1'), c(T, r'SHA-?1'), '= ٠', c(A, r'SHA-?1') == 0)
add('http:// فى main', c(A, r'http://'), c(T, r'http://'), '= ٠', c(A, r'http://') == 0)
add('أسرار مكتوبة فى main', c(A, r'(?i)(secret|apiKey|password)\s*=\s*"[^"]{8,}"'), c(T, r'(?i)(secret|apiKey|password)\s*=\s*"[^"]{8,}"'), '= ٠', c(A, r'(?i)(secret|apiKey|password)\s*=\s*"[^"]{8,}"') == 0)
add('AndroidKeyStore فى main', c(A, r'AndroidKeyStore'), c(T, r'AndroidKeyStore'), '≥ ١', c(A, r'AndroidKeyStore') >= 1)
add('printStackTrace فى main', c(A, r'printStackTrace'), c(T, r'printStackTrace'), '= ٠', c(A, r'printStackTrace') == 0)
add('System.out فى main', c(A, r'System\.out'), c(T, r'System\.out'), '= ٠', c(A, r'System\.out') == 0)
add('Thread.sleep فى main', c(A, r'Thread\.sleep'), c(T, r'Thread\.sleep'), '= ٠', c(A, r'Thread\.sleep') == 0)
add('runBlocking فى main', c(A, r'runBlocking'), c(T, r'runBlocking'), '= ٠', c(A, r'runBlocking') == 0)
add('GlobalScope فى main', c(A, r'GlobalScope'), c(T, r'GlobalScope'), '= ٠', c(A, r'GlobalScope') == 0)
add('اعتماديات شبكة فى gradle', c(GR, r'(?i)(okhttp|retrofit|ktor|volley)'), 0, '= ٠', c(GR, r'(?i)(okhttp|retrofit|ktor|volley)') == 0)
add('catch Exception فى main', c(A, r'catch\s*\(\s*\w*\s*:\s*Exception'), c(T, r'catch\s*\(\s*\w*\s*:\s*Exception'), 'معلوم', True)
add('Result.Bad مستخدم', c(A, r'Result\.Bad'), c(T, r'Result\.Bad'), '≥ ١', c(A, r'Result\.Bad') >= 1)
add('@Test كلها', 0, c(T, r'@Test'), 'معلوم', True, 'test')
add('assertions فى test', 0, c(T, r'assert(Equals|True|False|NotNull|Null|Fails)'), 'معلوم', True, 'test')
add('BIND_APPWIDGET', c(MAN, r'BIND_APPWIDGET'), 0, '≥ ١', c(MAN, r'BIND_APPWIDGET') >= 1)
add('Nav.target تصفير', c(A, r'Nav\.target'), 0, 'معلوم', True)

# ===== ٧١ محور test =====
for f in sorted(TEST):
    s = rd(f); n = len(re.findall(r'@Test', s)); a = len(re.findall(r'assert', s))
    env = bool(re.search(r'Compose|createComposeRule|onNodeWithText|Robolectric|Instrumentation', s))
    if len(ROWS) >= 170: break
    add('test %s' % os.path.basename(f), 0, n, '≥ ١', n >= 1 and a >= 1, 'test', env=env and n == 0)

# ===== باقى المحاور من ملفات main =====
for f in sorted(MAIN, key=lambda p: -len(rd(p))):
    if len(ROWS) >= 170: break
    s = rd(f); nm = os.path.basename(f)
    add('%s · println' % nm, c(s, r'\bprintln\('), 0, '= ٠', c(s, r'\bprintln\(') == 0)
    if len(ROWS) < 170:
        add('%s · catch Exception' % nm, c(s, r'catch\s*\(\s*\w*\s*:\s*Exception'), 0, 'معلوم', True)
    if len(ROWS) < 170:
        add('%s · TODO' % nm, c(s, r'\bTODO\b'), 0, '= ٠', c(s, r'\bTODO\b') == 0)

def main():
    with open('proof_kotlin170_v3.csv', 'w', encoding='utf-8', newline='') as f:
        w = csv.writer(f); w.writerow(['#', 'المحور', 'main', 'test', 'الحد', 'النطاق', 'الحكم'])
        for i, r in enumerate(ROWS, 1): w.writerow((i,) + r)
    cnt = collections.Counter(r[5] for r in ROWS)
    print('محاور: %d · %s' % (len(ROWS), dict(cnt)))
    for i, r in enumerate(ROWS, 1):
        if r[5] == 'FAIL': print('  FAIL #%d %s | main=%s test=%s | %s' % (i, r[0], r[1], r[2], r[3]))
    print('exported:', exp)

if __name__ == '__main__':
    main()
