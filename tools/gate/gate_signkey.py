#!/usr/bin/env python3
"""بوابة البند ٤٠: النسخة موقّعة بمفتاح محمد + نسخة احتياطية فى مكانين.

بند ٤٠ من سجل الأوامر: «النسخة موقّعة بمفتاح محمد + نسخة احتياطية فى مكانين».
حد النجاح: (١) التوقيع يتحقق، (٢) نسختين فى مسارين مختلفين.

البوابة بتفحص خمس حاجات وكل واحدة بترجّع رقم مشتق:
  COPIES   عدد نسخ الـkeystore وعدد المسارات المختلفة (لازم >= 2 مسار)
  SAME     sha256 لكل نسخة (لازم كلها متطابقة) + الحجم
  KEY      keytool يقرا الـalias وبيطلّع بصمة الشهادة SHA-256
  PIN      بصمة الشهادة = EXPECTED_CERT_SHA256 فى Security.kt
  APK      توقيع الـAPK (لو اتمرر) = نفس البصمة

قاعدة: أى مدخل ناقص أو أداة مش موجودة = FAIL صريح، مش صفر ومش PASS.
«غير مقيس» مش PASS.

الاستخدام:
  python3 gate_signkey.py --keystore /path/a/zad-release.jks --keystore /path/b/zad-release.jks \
      --pwfile /tmp/kt/keys/store.pw --alias zad --tree /tmp/kt/zad2 [--apk app-ship.apk]
  python3 gate_signkey.py --selftest
"""
import os, sys, hashlib, argparse, subprocess, shutil, tempfile

KEYTOOL_CANDIDATES = ('keytool', '/tmp/tc/jdk/bin/keytool')


def sha256f(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        for c in iter(lambda: f.read(1 << 20), b''):
            h.update(c)
    return h.hexdigest()


def check_copies(paths):
    """عدد النسخ + عدد المسارات (مجلدات) المختلفة. ملف مش موجود = نسخة مش موجودة."""
    live = [p for p in paths if os.path.isfile(p)]
    dirs = {os.path.dirname(os.path.realpath(p)) for p in live}
    missing = [p for p in paths if not os.path.isfile(p)]
    ok = len(live) >= 2 and len(dirs) >= 2
    return ok, {'copies': len(live), 'paths': len(dirs), 'missing': len(missing)}, missing


def check_same(paths):
    live = [p for p in paths if os.path.isfile(p)]
    if not live:
        return False, {'hashes': 0, 'sizes': 0, 'sha256': ''}, []
    hs = [(p, sha256f(p), os.path.getsize(p)) for p in live]
    uniq = {h for _, h, _ in hs}
    ok = len(uniq) == 1
    return ok, {'hashes': len(uniq), 'sizes': len({s for _, _, s in hs}),
                'sha256': sorted(uniq)[0][:16] if ok else ''}, hs


def find_keytool():
    for c in KEYTOOL_CANDIDATES:
        if os.path.isabs(c):
            if os.path.isfile(c) and os.access(c, os.X_OK):
                return c
        else:
            w = shutil.which(c)
            if w:
                return w
    return None


def cert_sha256(keystore, pwfile, alias):
    """بصمة الشهادة من الـkeystore. None لو keytool مش موجود أو فشل."""
    kt = find_keytool()
    if kt is None or not os.path.isfile(keystore):
        return None, 'keytool مش موجود' if kt is None else 'keystore مش موجود'
    cmd = [kt, '-list', '-v', '-keystore', keystore, '-alias', alias]
    if pwfile and os.path.isfile(pwfile):
        cmd += ['-storepass:file', pwfile]
    p = subprocess.run(cmd, capture_output=True, text=True)
    if p.returncode != 0:
        return None, 'keytool فشل: ' + (p.stderr or p.stdout).strip()[-160:]
    import re
    m = re.search(r'SHA256:\s*([0-9A-Fa-f:]{95})', p.stdout)
    if not m:
        return None, 'مفيش SHA256 فى خرج keytool'
    return m.group(1).replace(':', '').lower(), ''


def pin_in_tree(tree):
    """EXPECTED_CERT_SHA256 من Security.kt. None لو مش موجود."""
    import re
    for dp, _, fs in os.walk(tree):
        for f in fs:
            if f in ('CertPolicy.kt', 'Security.kt'):
                t = open(os.path.join(dp, f), encoding='utf-8', errors='ignore').read()
                m = re.search(r'EXPECTED_CERT_SHA256\s*=\s*"([0-9a-fA-F]{64})"', t)
                if m:
                    return m.group(1).lower()
    return None


APKSIGNER_CANDIDATES = ('apksigner', '/tmp/tc/bt/android-14/apksigner',
                       '/tmp/tc/sdk/build-tools/*/apksigner', '/opt/android-sdk/build-tools/*/apksigner',
                       '/downloads/android-sdk/build-tools/*/apksigner',
                       '/tmp/tc/sdk/build-tools/*/lib/apksigner.jar',
                       '/opt/android-sdk/build-tools/*/lib/apksigner.jar',
                       '/downloads/android-sdk/build-tools/*/lib/apksigner.jar')


def apksigner_candidates():
    """2026-12-13: القايمة كانت مثبّتة على مسارات بوكس واحد. على رانر GitHub الأداة موجودة في
    `$ANDROID_HOME/build-tools/<ver>/apksigner`، والبوابة قالت «مفيش apksigner» ووقّفت البناء على
    APK سليم (fast-apk 49095034019 على 3134665c: COPIES/SAME/KEY/PIN كلهم PASS وVERDICT: FAIL
    بسبب الأداة). فالمسارات بقت مشتقة من متغيّرات البيئة، وكل إصدارات build-tools بتتقرا مش واحد مثبت
    بالاسم — إصدار جديد على الرانر ما يكسرش البوابة."""
    import glob
    out = ['apksigner']
    roots = []
    for env in ('ANDROID_HOME', 'ANDROID_SDK_ROOT', 'ANDROID_SDK'):
        v = os.environ.get(env)
        if v:
            roots.append(v)
    roots += ['/usr/local/lib/android/sdk', '/tmp/tc/sdk', '/opt/android-sdk', '/downloads/android-sdk']
    seen = set()
    for r in roots:
        if r in seen:
            continue
        seen.add(r)
        out.append(os.path.join(r, 'build-tools', '*', 'apksigner'))
        out.append(os.path.join(r, 'build-tools', '*', 'lib', 'apksigner.jar'))
    out += ['/tmp/tc/bt/android-14/apksigner']
    return tuple(out)


def searched_paths():
    """المسارات اللي دوّرنا فيها فعليًا — تتطبع مع الفشل عشان الرسالة تقول الحقيقة مش «مفيش apksigner»."""
    import glob
    hits = []
    for c in apksigner_candidates():
        if '*' in c:
            hits.extend(sorted(glob.glob(c)))
        else:
            hits.append(c)
    return hits


def find_apksigner():
    import glob
    for c in apksigner_candidates():
        if '*' in c:
            for g in sorted(glob.glob(c), reverse=True):
                if os.path.isfile(g) and os.access(g, os.X_OK):
                    return g
        elif os.path.isabs(c):
            if os.path.isfile(c) and os.access(c, os.X_OK):
                return c
        else:
            w = shutil.which(c)
            if w:
                return w
    return None


def parse_keytool_v1(rc, out):
    """قرار keytool الخام. keytool بيرجّع rc=0 ومعاه 'Not a signed jar file' على APK من غير توقيع v1،
    فالرسالة هى الحكم مش كود الخروج. (state, cert, why)."""
    import re
    low = (out or '').lower()
    if 'not a signed jar' in low or 'not signed' in low:
        return 'absent', None, 'مفيش توقيع v1 (JAR)'
    if rc != 0:
        first = ((out or '').strip().splitlines() or ['بدون رسالة'])[0][:90]
        return 'unmeasured', None, 'keytool فشل: ' + first
    m = re.search(r'SHA256:[ \t]*([0-9A-Fa-f:]{95})', out or '')
    if not m:
        return 'unmeasured', None, 'مفيش SHA256 فى خرج keytool'
    return 'present', m.group(1).replace(':', '').lower(), 'v1'


def parse_apksigner(rc, out):
    """قرار apksigner الخام. (state, cert, why)."""
    import re
    if rc != 0:
        low = (out or '').lower()
        if 'does not verify' in low or 'missing' in low:
            return 'absent', None, 'مفيش توقيع v2/v3'
        first = ((out or '').strip().splitlines() or ['بدون رسالة'])[0][:90]
        return 'unmeasured', None, 'apksigner فشل: ' + first
    m = re.search(r'SHA-256 digest:[ \t]*([0-9a-fA-F]{64})', out or '')
    if not m:
        return 'unmeasured', None, 'مفيش SHA-256 فى خرج apksigner'
    return 'present', m.group(1).lower(), 'v2/v3'


def apk_v1(apk):
    """توقيع JAR v1 عبر keytool."""
    kt = find_keytool()
    if not kt:
        return 'unmeasured', None, 'مفيش keytool'
    p = subprocess.run([kt, '-printcert', '-jarfile', apk], capture_output=True, text=True)
    return parse_keytool_v1(p.returncode, (p.stdout or '') + (p.stderr or ''))


def apk_v2(apk):
    """توقيع APK v2/v3 عبر apksigner."""
    a = find_apksigner()
    if not a:
        tried = [p for p in searched_paths() if p][:6]
        return 'unmeasured', None, 'مفيش apksigner — دوّرت في: ' + ' · '.join(tried)
    # apksigner.jar لازم يتشغّل بـjava -jar: سكربت الغلاف بيفشل على البوكس ده.
    argv = [a, 'verify', '--print-certs', apk]
    if a.endswith('.jar'):
        java = find_keytool()
        java = os.path.join(os.path.dirname(java), 'java') if java else 'java'
        argv = [java, '-jar'] + argv
    p = subprocess.run(argv, capture_output=True, text=True, timeout=900)
    return parse_apksigner(p.returncode, (p.stdout or '') + (p.stderr or ''))


def apk_verdict(v1, v2, cert):
    """قرار سطر APK: الاتنين لازم يتقاسوا، v2/v3 لازم يكون موجود، وكل بصمة موجودة = بصمة المفتاح.
    أى أداة مش موجودة = غير مقيس = FAIL."""
    s1, c1, w1 = v1
    s2, c2, w2 = v2
    if s1 == 'unmeasured' or s2 == 'unmeasured':
        return False, 'غير مقيس: ' + (w1 if s1 == 'unmeasured' else w2)
    if s1 == 'absent' and s2 == 'absent':
        return False, 'مفيش توقيع خالص (v1 وv2 الاتنين غايبين)'
    if s2 != 'present':
        return False, 'مفيش توقيع v2/v3 — التوقيع الحديث إلزامى'
    for s, c, w in ((s1, c1, w1), (s2, c2, w2)):
        if s == 'present' and (not cert or c != cert):
            return False, 'بصمة %s مش مطابقة لبصمة المفتاح' % w
    return True, ''


def run(keystores, pwfile, alias, tree, apk, injected_cert=None, ship=True):
    """ship=True (الافتراضي): شرط المسارين مطبّق — ده مسار الشحن.

    ship=False (رن قياس، `--measure`): شرط المسارين **مش مطبّق**، والسبب إن الغرض من الشرط
    إن نسختين من الـAPK الموقّع موجودين وقت الشحن؛ رن القياس مش بيشحن حاجة، فشرط مسارين فيه
    بيقيس حاجة مش موجودة ويفشل بناء سليم. **الشرط مش بيتخطّى في صمت** — بيتطبع صريح.
    SAME · KEY · PIN · APK شغالين في الحالتين: التطابق والتوقيع والبصمة لازم يكونوا صح دايمًا.
    2026-12-21 (قرار main، مقيس على 50765881833): copies=1 paths=1 → COPIES=FAIL → البناء وقع.
    """
    lines, ok_all = [], True

    ok, n, missing = check_copies(keystores)
    if ship:
        lines.append('COPIES: copies=%d paths=%d missing=%d · %s'
                     % (n['copies'], n['paths'], n['missing'], 'PASS' if ok else 'FAIL'))
        ok_all &= ok
    else:
        lines.append('COPIES: copies=%d paths=%d missing=%d · قياس — الشرط مش مطبّق (مسارين لازمة وقت الشحن بس)'
                     % (n['copies'], n['paths'], n['missing']))

    ok2, n2, hs = check_same(keystores)
    lines.append('SAME:   distinct_sha256=%d distinct_size=%d sha256=%s · %s'
                 % (n2['hashes'], n2['sizes'], n2['sha256'] or '-', 'PASS' if ok2 else 'FAIL'))
    ok_all &= ok2

    if injected_cert:
        cert, why = injected_cert.lower(), '(محقون للاختبار)'
    else:
        first = next((p for p in keystores if os.path.isfile(p)), None)
        cert, why = (cert_sha256(first, pwfile, alias) if first else (None, 'مفيش keystore'))
    lines.append('KEY:    cert_sha256=%s · %s%s'
                 % (cert[:16] + '…' if cert else 'غير مقيس',
                    'PASS' if cert else 'FAIL', ' ' + why if why and not cert else ''))
    ok_all &= bool(cert)

    if tree:
        pin = pin_in_tree(tree)
        ok4 = bool(cert and pin and cert == pin)
        lines.append('PIN:    pin=%s match=%s · %s'
                     % (pin[:16] + '…' if pin else 'غير موجود', 'yes' if ok4 else 'no',
                        'PASS' if ok4 else 'FAIL'))
        ok_all &= ok4

    if apk:
        v1 = apk_v1(apk); v2 = apk_v2(apk)
        ok5, why5 = apk_verdict(v1, v2, cert)
        lines.append('APKv1: state=%s cert=%s · %s'
                     % (v1[0], v1[1][:16] + '…' if v1[1] else '-', v1[2] or 'ok'))
        lines.append('APKv2: state=%s cert=%s · %s'
                     % (v2[0], v2[1][:16] + '…' if v2[1] else '-', v2[2] or 'ok'))
        lines.append('APK:    match=%s · %s%s'
                     % ('yes' if ok5 else 'no', 'PASS' if ok5 else 'FAIL',
                        ' ' + why5 if why5 else ''))
        ok_all &= ok5

    lines.append('VERDICT: %s' % ('PASS' if ok_all else 'FAIL'))
    return ok_all, lines


def selftest():
    """اختبار عدائى: ٦ حالات، لازم البوابة تفرّق بينهم كلهم."""
    root = tempfile.mkdtemp(prefix='g40_')
    a = os.path.join(root, 'a'); b = os.path.join(root, 'b'); c = os.path.join(root, 'c')
    for d in (a, b, c):
        os.makedirs(d)
    ka, kb, kc = (os.path.join(d, 'zad-release.jks') for d in (a, b, c))
    blob = b'\xfe\xed\xfe\xedFAKEKEYSTORE' + bytes(range(64))
    for p in (ka, kb, kc):
        open(p, 'wb').write(blob)
    tree = os.path.join(root, 'tree', 'src')
    os.makedirs(tree)
    good = 'a' * 64
    open(os.path.join(tree, 'Security.kt'), 'w').write('const val EXPECTED_CERT_SHA256 = "%s"\n' % good)
    cases = [
        ('نسختين مسارين مختلفين + بصمة مطابقة', [ka, kb], good, True),
        ('نسخة واحدة بس', [ka], good, False),
        ('نسختين فى نفس المسار', [ka, os.path.join(a, 'copy.jks')], good, False),
        ('نسختين محتواهم مختلف', [ka, kc], good, False),
        ('بصمة الشهادة مش مطابقة للـpin', [ka, kb], 'b' * 64, False),
        ('keystore مش موجود', [os.path.join(root, 'nope.jks')], good, False),
    ]
    # الحالة ٣: نسخة تانية فى نفس المجلد
    open(os.path.join(a, 'copy.jks'), 'wb').write(blob)
    # الحالة ٤: نسخة مختلفة المحتوى
    open(kc, 'wb').write(blob + b'x')
    caught = 0
    for name, ks, cert, expect in cases:
        ok, lines = run(ks, None, 'zad', tree, None, injected_cert=cert)
        got = ok == expect
        caught += 1 if got else 0
        print('  %-40s expect=%-4s got=%-4s %s' % (name, 'PASS' if expect else 'FAIL',
                                                   'PASS' if ok else 'FAIL', 'ok' if got else 'WRONG'))
    # حالات سطر APK: القرار بيُختبر لوحده بمدخلات مصنوعة، وكل حالة بترجّع PASS/FAIL متوقع.
    apk_cases = [
        ('v1+v2 موجودين ومطابقين', ('present', good, 'v1'), ('present', good, 'v2'), True),
        ('v2 بس (حالة APK الحديث)', ('absent', None, 'مفيش v1'), ('present', good, 'v2'), True),
        ('v1 بس من غير v2', ('present', good, 'v1'), ('absent', None, 'مفيش v2'), False),
        ('مفيش توقيع خالص', ('absent', None, 'x'), ('absent', None, 'y'), False),
        ('apksigner مش موجود (غير مقيس)', ('present', good, 'v1'), ('unmeasured', None, 'مفيش apksigner'), False),
        ('keytool مش موجود (غير مقيس)', ('unmeasured', None, 'مفيش keytool'), ('present', good, 'v2'), False),
        ('v2 ببصمة مختلفة', ('absent', None, 'x'), ('present', 'c' * 64, 'v2'), False),
        ('v1 ببصمة مختلفة', ('present', 'c' * 64, 'v1'), ('present', good, 'v2'), False),
    ]
    for name, v1, v2, expect in apk_cases:
        ok, _why = apk_verdict(v1, v2, good)
        got = ok == expect
        caught += 1 if got else 0
        print('  APK %-38s expect=%-4s got=%-4s %s' % (name, 'PASS' if expect else 'FAIL',
                                                       'PASS' if ok else 'FAIL', 'ok' if got else 'WRONG'))
    raw_cases = [
        ('keytool: Not a signed jar file (rc=0)', parse_keytool_v1, 0, 'Not a signed jar file', 'absent'),
        ('keytool: توقيع موجود', parse_keytool_v1, 0,
         'Certificate fingerprints:\n\t SHA256: ' + ':'.join(['aa'] * 32).upper(), 'present'),
        ('keytool: خطأ أداة', parse_keytool_v1, 1, 'keytool error: java.io.IOException', 'unmeasured'),
        ('apksigner: موقّع', parse_apksigner, 0,
         'Signer #1 certificate SHA-256 digest: ' + 'b' * 64, 'present'),
        ('apksigner: DOES NOT VERIFY', parse_apksigner, 1, 'DOES NOT VERIFY', 'absent'),
    ]
    for name, fn, rc, out, expect in raw_cases:
        st = fn(rc, out)[0]
        got = st == expect
        caught += 1 if got else 0
        print('  RAW %-38s expect=%-10s got=%-10s %s' % (name, expect, st, 'ok' if got else 'WRONG'))
    # 2026-12-21 (قرار main): وضع القياس لازم يبقى مثبت في الاتجاهين — نسخة واحدة تعدّي في القياس،
    # وتفشل في الشحن. لو الوضعين اتصرفوا زي بعض، ده عيب في البوابة مش ميزة.
    mode_cases = [
        ('قياس: نسخة واحدة ⇒ PASS', [ka], False, True),
        ('قياس: نسختين ⇒ PASS', [ka, kb], False, True),
        ('شحن: نسخة واحدة ⇒ FAIL', [ka], True, False),
        ('شحن: نسختين ⇒ PASS', [ka, kb], True, True),
    ]
    for name, ks, ship, expect in mode_cases:
        ok, _lines = run(ks, None, 'zad', tree, None, injected_cert=good, ship=ship)
        got = ok == expect
        caught += 1 if got else 0
        print('  %-40s expect=%-4s got=%-4s %s' % (name, 'PASS' if expect else 'FAIL',
                                                   'PASS' if ok else 'FAIL', 'ok' if got else 'WRONG'))
    total = len(cases) + len(apk_cases) + len(raw_cases) + len(mode_cases)
    shutil.rmtree(root, ignore_errors=True)
    print('SELFTEST: cases=%d · correct=%d · verdict=%s'
          % (total, caught, 'PASS' if caught == total else 'FAIL'))
    return caught == total


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--keystore', action='append', default=[])
    ap.add_argument('--pwfile', default=os.environ.get('ZAD_STORE_PASSWORD_FILE', '/tmp/kt/keys/store.pw'))
    ap.add_argument('--alias', default=os.environ.get('ZAD_KEY_ALIAS', 'zad'))
    ap.add_argument('--tree', default=None)
    ap.add_argument('--apk', default=None)
    ap.add_argument('--selftest', action='store_true')
    ap.add_argument('--measure', action='store_true',
                    help='رن قياس مش شحن: شرط المسارين مش مطبّق (SAME/KEY/PIN/APK شغالين زي ما هم)')
    a = ap.parse_args()
    if a.selftest:
        sys.exit(0 if selftest() else 1)
    ship = not (a.measure or os.environ.get('ZAD_MEASURE') == '1')
    ks = a.keystore or [os.environ.get('ZAD_STORE_FILE', '/tmp/kt/keys/zad-release.jks')]
    ok, lines = run(ks, a.pwfile, a.alias, a.tree, a.apk, ship=ship)
    print('\n'.join(lines))
    sys.exit(0 if ok else 1)


if __name__ == '__main__':
    main()
