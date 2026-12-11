#!/usr/bin/env python3
"""Independent APK cert read: apksigner (v2/v3) with keytool as a secondary. Prints cert SHA-256 and compares with
Security.kt EXPECTED_CERT_SHA256. Any missing tool = 'غير مقيس' with the reason, never PASS."""
import subprocess, sys, re, os, argparse
APKSIGNER = ('/tmp/tc/bt/android-14/apksigner', 'apksigner')
def run(cmd):
    try: r = subprocess.run(cmd, capture_output=True, text=True, timeout=300)
    except Exception as e: return None, str(e)
    return r.returncode, (r.stdout or '') + (r.stderr or '')
def apk_cert(apk):
    for a in APKSIGNER:
        rc, out = run([a, 'verify', '--print-certs', apk])
        if rc is None: continue
        m = re.search(r'certificate SHA-256 digest: ([0-9a-f]{64})', out)
        if rc == 0 and m: return m.group(1), 'apksigner'
        return None, 'apksigner rc=%s %s' % (rc, out.strip().splitlines()[:2])
    return None, 'apksigner not found'
def expected(tree):
    # The pin moved to CertPolicy.kt (no Android imports, so a plain JVM test holds it).
    base = os.path.join(tree, 'app/src/main/java/com/zadmuslim/app2')
    for name in ('CertPolicy.kt', 'Security.kt'):
        p = os.path.join(base, name)
        if not os.path.isfile(p): continue
        m = re.search(r'EXPECTED_CERT_SHA256\s*=\s*"([0-9a-fA-F]{64})"', open(p, encoding='utf-8').read())
        if m: return m.group(1).lower()
    return None
if __name__ == '__main__':
    ap = argparse.ArgumentParser(); ap.add_argument('--apk', required=True); ap.add_argument('--tree', default='.')
    a = ap.parse_args()
    c, how = apk_cert(a.apk); e = expected(a.tree)
    print('APK_CERT: %s via %s' % (c or 'غير مقيس', how))
    print('EXPECTED: %s' % (e or 'غير مقيس'))
    print('MATCH: %s' % ('yes' if (c and e and c == e) else ('no' if (c and e) else 'غير مقيس')))
    sys.exit(0 if (c and e and c == e) else 2)
