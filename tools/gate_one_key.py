#!/usr/bin/env python3
# © زاد المسلم · 2026
"""بوابة المفتاح الواحد — التلاتة لازم يكونوا بصمة واحدة، وبتتقاس من الملفات نفسها.

    ١) بصمة الشهادة اللي وقّعت الـAPK            (بتتقري من بلوك التوقيع جوّه الـAPK)
    ٢) الپين اللي `assets/keys.bin` جوّه الـAPK بيفك تحتيه (بمحاولة فك حقيقية)
    ٣) الثابت في الكود `CertPolicy.EXPECTED_CERT_SHA256`

ليه البوابة دي: التلاتة اتفرّقوا فعلًا (2026-12-13) — الـAPK المشحون كان بشهادة مؤقتة اتولدت جوّه الرن
وضاعت، و`keys.bin` كان مختوم على بصمة تانية، والكود بيقارن بتالتة. كل بوابة كانت بتشوف حتة وتقول أخضر.

الاستخدام:
    python3 tools/gate_one_key.py --apk app.apk --tree .
    python3 tools/gate_one_key.py --apk app.apk --tree . --expect-fail   # اختبار سالب: لازم يحمر
"""
import argparse, hashlib, importlib.util, os, re, struct, sys, zipfile

V2 = 0x7109871A
V3 = 0xF05368C0
V31 = 0x1B93AD61


def _lp(b, o):
    n = struct.unpack('<I', b[o:o + 4])[0]
    return b[o + 4:o + 4 + n], o + 4 + n


def apk_cert_sha256(apk_path):
    """بصمة شهادة التوقيع من بلوك APK Signing Block (v2 أو v3) — من غير apksigner ومن غير SDK."""
    d = open(apk_path, 'rb').read()
    eocd = d.rfind(b'PK\x05\x06')
    if eocd < 0:
        raise SystemExit('not a zip/apk: no EOCD')
    cd_off = struct.unpack('<I', d[eocd + 16:eocd + 20])[0]
    if d[cd_off - 16:cd_off] != b'APK Sig Block 42':
        raise SystemExit('no APK Signing Block (v2/v3 missing) — v1-only or unsigned')
    size = struct.unpack('<Q', d[cd_off - 24:cd_off - 16])[0]
    off, end = cd_off - 8 - size + 8, cd_off - 24
    pairs = {}
    while off < end:
        ln = struct.unpack('<Q', d[off:off + 8])[0]
        pid = struct.unpack('<I', d[off + 8:off + 12])[0]
        pairs[pid] = d[off + 12:off + 8 + ln]
        off += 8 + ln
    for pid in (V31, V3, V2):
        if pid not in pairs:
            continue
        signers, _ = _lp(pairs[pid], 0)
        o = 0
        while o < len(signers):
            signer, o = _lp(signers, o)
            signed, _ = _lp(signer, 0)
            _, o2 = _lp(signed, 0)          # digests
            certs, _ = _lp(signed, o2)      # certificates
            c, o3 = 0, 0
            while o3 < len(certs):
                cert, o3 = _lp(certs, o3)
                return hashlib.sha256(cert).hexdigest(), {V31: 'v3.1', V3: 'v3', V2: 'v2'}[pid]
    raise SystemExit('signing block has no v2/v3 signer')


def _zpk(tree):
    p = os.path.join(tree, 'tools', 'zpk_unseal.py')
    spec = importlib.util.spec_from_file_location('zpk_unseal', p)
    m = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(m)
    return m


def deks_under(keys_bin_text, pin, zpk):
    """كم DEK بيفك تحت الپين ده — محاولة فك حقيقية، مش مقارنة نص."""
    opened = 0
    for _rid, nonce, blob in zpk.parse(keys_bin_text):
        try:
            zpk.unwrap(zpk.kek(pin), nonce, blob)
            opened += 1
        except Exception:
            pass
    return opened


def code_pin(tree):
    p = os.path.join(tree, 'app/src/main/java/com/zadmuslim/app2/CertPolicy.kt')
    t = open(p, encoding='utf-8').read()
    m = re.search(r'EXPECTED_CERT_SHA256\s*=\s*"([0-9a-f]{64})"', t)
    if not m:
        raise SystemExit('EXPECTED_CERT_SHA256 not found in CertPolicy.kt')
    return m.group(1)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--apk', required=True)
    ap.add_argument('--tree', default='.')
    ap.add_argument('--expect-fail', action='store_true',
                    help='اختبار سالب: البوابة لازم تحمر، ولو عدّت يبقى البوابة مطفية')
    a = ap.parse_args()

    cert, scheme = apk_cert_sha256(a.apk)
    zpk = _zpk(a.tree)
    with zipfile.ZipFile(a.apk) as z:
        names = [n for n in z.namelist() if n.endswith('assets/keys.bin')]
        if not names:
            raise SystemExit('assets/keys.bin مش جوّه الـAPK')
        kb = z.read(names[0]).decode('utf-8')
    total = len(zpk.parse(kb))
    seal_under_cert = deks_under(kb, cert, zpk)
    kode = code_pin(a.tree)
    seal_under_code = deks_under(kb, kode, zpk)

    print('CERT:      %s (%s)' % (cert, scheme))
    print('KEYSBIN:   %s — %d/%d DEK بيفك تحت شهادة الـAPK · %d/%d بيفك تحت الثابت في الكود'
          % (names[0], seal_under_cert, total, seal_under_code, total))
    print('CODE:      %s (CertPolicy.EXPECTED_CERT_SHA256)' % kode)

    bad = []
    if seal_under_cert != total or total == 0:
        bad.append('keys.bin جوّه الـAPK مش بيفك تحت شهادة الـAPK — المفتاح اللي ختم المفاتيح مش هو اللي بيوقّع')
    if cert != kode:
        bad.append('شهادة الـAPK ≠ الثابت في الكود — نسختين بهويتين')
    for b in bad:
        print('FAIL: ' + b)
    ok = not bad
    print('VERDICT: ' + ('PASS' if ok else 'FAIL'))

    if a.expect_fail:
        print('EXPECT_FAIL: ' + ('PASS — البوابة حمرت زي ما لازم' if not ok else 'FAIL — البوابة عدّت وهي المفروض تحمر'))
        return 0 if not ok else 1
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main())
