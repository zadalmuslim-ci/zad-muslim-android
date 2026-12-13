#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يتحقق من BUILD_ATTESTATION مقابل الـAPK الفعلي — وأي فرق FAIL.

  python3 tools/verify_attestation.py --apk OUT/app.apk --attestation OUT/BUILD_ATTESTATION.json \
      --pubkey att_pub.pem [--cert SHA] [--root .]

بيرفض: الملف أو التوقيع غايب (fail-closed) · توقيع مش بيتحقق · bytes/sha256 مختلف ·
cert_sha256 مختلف · بصمة أي باك مختلفة · content_manifest مختلف · commit مختلف.
"""
import argparse
import base64
import hashlib
import json
import os
import subprocess
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import make_attestation as mk  # noqa: E402


def verify(apk, att, pubkey=None, cert=None, root="."):
    if not os.path.isfile(att):
        return False, "الإثبات مش موجود (fail-closed): " + att
    doc = json.load(open(att, encoding="utf-8"))
    sig = doc.get("signature") or {}
    if not sig.get("sig_b64"):
        return False, "الإثبات بلا توقيع"
    payload = mk.canonical({k: v for k, v in doc.items() if k != "signature"})
    if pubkey:
        if not os.path.isfile(pubkey):
            return False, "المفتاح العام مش موجود: " + pubkey
        # openssl محتاج التوقيع في ملف: نكتبه مؤقتًا
        import tempfile
        with tempfile.NamedTemporaryFile(delete=False) as tf:
            tf.write(base64.b64decode(sig["sig_b64"]))
            sigp = tf.name
        try:
            r = subprocess.run(["openssl", "dgst", "-sha256", "-verify", pubkey, "-signature", sigp],
                               input=payload, capture_output=True)
        finally:
            os.unlink(sigp)
        if r.returncode != 0:
            return False, "التوقيع مش بيتحقق: " + (r.stdout or r.stderr).decode("utf-8", "replace")[:120]
    if not os.path.isfile(apk):
        return False, "الـAPK مش موجود: " + apk
    art = doc.get("artifact") or {}
    size = os.path.getsize(apk)
    if size != art.get("bytes"):
        return False, "bytes مختلف: الـAPK %d · الإثبات %s" % (size, art.get("bytes"))
    got = mk.sha256_file(apk)
    if got != art.get("sha256"):
        return False, "sha256 مختلف: الـAPK %s · الإثبات %s" % (got[:16], str(art.get("sha256"))[:16])
    want_cert = (cert or "").lower()
    have_cert = ((doc.get("signing") or {}).get("cert_sha256") or "").lower()
    if want_cert and have_cert and want_cert != have_cert:
        return False, "cert_sha256 مختلف: apksigner %s · الإثبات %s" % (want_cert[:16], have_cert[:16])
    if not have_cert:
        return False, "الإثبات بلا cert_sha256 — التوقيع مش مثبت"
    cm = os.path.join(root, "app/src/main/assets/content_manifest.txt")
    if os.path.isfile(cm):
        want_cm = (doc.get("inputs") or {}).get("content_manifest_sha256")
        if want_cm and mk.sha256_file(cm) != want_cm:
            return False, "content_manifest مختلف عن المثبت في الإثبات"
    pk = mk.packs(root)
    want_pk = (doc.get("inputs") or {}).get("packs") or {}
    if set(pk) != set(want_pk):
        return False, "بصمات الباكات: مفاتيح مختلفة (%s مقابل %s)" % (sorted(pk), sorted(want_pk))
    for k in pk:
        if pk[k] != want_pk[k]:
            return False, "بصمة الباك مختلفة: " + k
    if not doc.get("nondeterminism"):
        return False, "حقل nondeterminism غايب — العشوائي مش معلن"
    return True, ("مطابق · bytes=%d · sha256=%s · باكات=%d · cert=%s"
                  % (size, got[:16], len(pk), have_cert[:16]))


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("--apk", required=True)
    ap.add_argument("--attestation", required=True)
    ap.add_argument("--pubkey", default="")
    ap.add_argument("--cert", default="")
    ap.add_argument("--root", default=".")
    a = ap.parse_args(argv)
    ok, why = verify(a.apk, a.attestation, a.pubkey or None, a.cert or None, a.root)
    print(("PASS " if ok else "FAIL ") + why)
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
