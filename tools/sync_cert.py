#!/usr/bin/env python3
"""Pin the build's signing certificate into Security.kt. Run after any key change.

Reads the keystore named by ZAD_STORE_FILE (default /tmp/kt/keys/zad-release.jks)
with the password in ZAD_STORE_PASSWORD_FILE (default /tmp/kt/keys/store.pw),
takes the SHA-256 of the certificate, and rewrites EXPECTED_CERT_SHA256.
A pin typed by hand goes stale; this one cannot.
"""
import os, re, subprocess, sys
KEYTOOL = '/tmp/tc/jdk/bin/keytool'
KS = os.environ.get('ZAD_STORE_FILE', '/tmp/kt/keys/zad-release.jks')
PW = os.environ.get('ZAD_STORE_PASSWORD_FILE', '/tmp/kt/keys/store.pw')
ALIAS = os.environ.get('ZAD_KEY_ALIAS', 'zad')
SEC = os.environ.get('ZAD_SEC', '/tmp/kt/zad2/app/src/main/java/com/zadmuslim/app2/CertPolicy.kt')
out = subprocess.run([KEYTOOL, '-list', '-v', '-keystore', KS, '-alias', ALIAS,
                      '-storepass:file', PW], capture_output=True, text=True)
if out.returncode != 0:
    sys.exit('keytool failed: ' + out.stderr[-300:])
m = re.search(r'SHA256:\s*([0-9A-F:]{95})', out.stdout)
if not m:
    sys.exit('no SHA256 in keytool output')
sha = m.group(1).replace(':', '').lower()
src = open(SEC, encoding='utf-8').read()
new = re.sub(r'EXPECTED_CERT_SHA256 = "[0-9a-f]{64}"',
             'EXPECTED_CERT_SHA256 = "%s"' % sha, src)
if new == src:
    print('pin already correct', sha)
else:
    open(SEC, 'w', encoding='utf-8').write(new)
    print('pinned', sha)
