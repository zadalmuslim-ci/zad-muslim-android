#!/usr/bin/env python3
# © زاد المسلم · 2026
"""يعيد لفّ مفاتيح `keys.bin` تحت بصمة شهادة توقيع تانية — بلا أي تغيير في الباكات نفسها.

الفكرة: كل DEK في `keys.bin` ملفوف بـKEK_cert = HKDF-SHA256(بصمة الشهادة, "zad-muslim-kek-v1", "content-dek").
الباكات مشفّرة بالـDEK، فإعادة اللف تحت بصمة تانية بتخلي نسخة موقّعة بمفتاح تاني تقدر تفتح نفس البايتات
— من غير ما نلمس حزمة واحدة، ومن غير ما نعرف المفتاح الخاص بأي حد.

الاستخدام (جوّه الـjob بتاع ciTest، بمفتاح مؤقت بيتولد في نفس الـjob):

    python3 tools/zpk_unseal.py \
        --keys-bin app/src/main/assets/keys.bin \
        --from-pin 0bb9dec...  \
        --to-pin   <بصمة شهادة مفتاح الـCI> \
        --out      app/src/ciTest/assets/keys.bin

بيتحقق بنفسه بعد الكتابة: بيفك الملف الجديد بالبصمة الجديدة ويقارن كل DEK بالقديم، ولو واحد اختلف بيرجع
بكود فشل. المسار ده ما بيستخدمش أي سر: بصمة الإصدار منشورة في `CertPolicy.kt`، والبصمة الجديدة بتتولد
من الـkeystore المؤقت اللي في الـjob.
"""
import argparse
import hashlib
import hmac
import os
import sys

from cryptography.hazmat.primitives.ciphers.aead import AESGCM

SALT = b"zad-muslim-kek-v1"
INFO = b"content-dek"
AAD = b"keys.bin"
HEADER = "ZADKEYS1"


def hkdf(ikm: bytes, salt: bytes, info: bytes, length: int = 32) -> bytes:
    prk = hmac.new(salt, ikm, hashlib.sha256).digest()
    out = b""
    t = b""
    counter = 1
    while len(out) < length:
        t = hmac.new(prk, t + info + bytes([counter]), hashlib.sha256).digest()
        out += t
        counter += 1
    return out[:length]


def kek(pin: str) -> bytes:
    return hkdf(pin.encode("ascii"), SALT, INFO)


def unwrap(k: bytes, nonce: bytes, blob: bytes) -> bytes:
    """يرجّع الكتلة المفكوكة كما هي (١٢٨ بايت = أربع حصص لـDEK). الحصص بتتخزن زي ما هي:
    الـDEK نفسه = XOR الحصص الأربع، فإعادة تقسيمه بأربع نسخ متطابقة بتطلّع صفرًا — خطأ صامت
    كان هيسيب كل حزمة مقفولة. إعادة اللف بتحافظ على نفس الحصص بالحرف."""
    packed = AESGCM(k).decrypt(nonce, blob, AAD)
    if len(packed) != 128:
        raise ValueError("unwrapped share block is %d bytes, expected 128" % len(packed))
    return packed


def wrap(k: bytes, packed: bytes):
    nonce = os.urandom(12)
    return nonce, AESGCM(k).encrypt(nonce, packed, AAD)


def parse(text: str):
    if not text.startswith(HEADER):
        raise SystemExit("not a keys.bin: header is %r" % text[:9])
    rows = []
    for line in text.splitlines()[1:]:
        line = line.strip()
        if not line:
            continue
        p = line.split(" ")
        if len(p) != 3:
            raise SystemExit("bad line: %r" % line[:40])
        rows.append((p[0], bytes.fromhex(p[1]), bytes.fromhex(p[2])))
    if not rows:
        raise SystemExit("keys.bin has no entries")
    return rows


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--keys-bin", required=True)
    ap.add_argument("--from-pin", required=True, help="بصمة الشهادة اللي المفاتيح ملفوفة بيها دلوقتي")
    ap.add_argument("--to-pin", required=True, help="بصمة الشهادة الجديدة")
    ap.add_argument("--out", required=True)
    a = ap.parse_args()

    with open(a.keys_bin, "r", encoding="utf-8") as f:
        text = f.read()
    rows = parse(text)
    k_from = kek(a.from_pin)
    k_to = kek(a.to_pin)

    deks = {}
    for rid, nonce, blob in rows:
        deks[rid] = unwrap(k_from, nonce, blob)

    lines = [HEADER]
    for rid, _, _ in rows:
        nonce, blob = wrap(k_to, deks[rid])
        lines.append(rid + " " + nonce.hex() + " " + blob.hex())
    new_text = "\n".join(lines) + "\n"

    # التحقق قبل الكتابة: نفس المفاتيح تحت البصمة الجديدة، مفتاح بمفتاح.
    for rid, nonce, blob in parse(new_text):
        if unwrap(k_to, nonce, blob) != deks[rid]:
            raise SystemExit("re-wrap check failed for %s" % rid)
    # والقديم ما بيفتحش بالجديدة (تأكيد إن اللف اتغيّر فعلًا)
    first = parse(new_text)[0]
    try:
        unwrap(k_from, first[1], first[2])
    except Exception:
        pass
    else:
        raise SystemExit("the re-wrapped file still opens under the old pin — refusing to write")

    os.makedirs(os.path.dirname(os.path.abspath(a.out)), exist_ok=True)
    with open(a.out, "w", encoding="utf-8") as f:
        f.write(new_text)
    print("rewrapped %d DEK(s) -> %s (from %s… to %s…)" % (len(deks), a.out, a.from_pin[:8], a.to_pin[:8]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
