#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_content_hash_parity.py — G140: كل مدخل في `content_manifest.txt` لازم يتقرا بنفس البايتات المعلنة.

**السبب المقيس (2026-12-13):** النسخة المشحونة `deliver-20261213-9729e4f` فيها ١٥٩٥ مدخل في المانيفست،
واحد منهم (`data/oi_search.idx.gz`) مثبّت ومش موجود أصلًا، وواحد (`data/had_arbaeen.js`) التطبيق بيقرا
نسخة `vol/data/had_arbaeen.js` مختلفة عنه (٤٣٦٥٤ بايت · بصمة `58b24d94…`) بينما المانيفست مثبّت
`had_arbaeen.js` (٤٣٦٦٠ بايت · `e4b6efb5…`). ولا بوابة كانت بتقارن **البايتات اللي المصدر بيرجّعها**
بالبصمة المعلنة: `gate_asset_pins` بتقيس التثبيت، و`gate_asset_pack_parity` بتقيس assets ضد الباك،
و`gate_pack_hash` بتقيس الباك نفسه. الفجوة كانت في النص: المانيفست ↔ اللي بيتقرا فعلًا.

**القاعدة (نفس ترتيب `AssetPaths.variants(preferVol = true)` في التطبيق):**
  · لكل مدخل: `vol/<path>` ثم `<path>` ثم `<path>` بعد شيل `data/` — **أول واحد موجود هو اللي المستخدم بيقراه**.
  · لو مفيش في `assets/`، يتقرا من الباكات (`*.pack`) بنفس صيغة ZPK1؛ v3 بيتفك بمفتاح `keys.bin`
    والبصمة المحقونة في `Integrity.EXPECTED_CERT_SHA256` (أو `--pin`).
  · أي مدخل مش موجود = FAIL · أي بصمة مش مطابقة = FAIL باسم الكتاب وحجم الفرق.
  · الباك v3 اللي مش بيتفك = «غير مقيس» بصريح السبب، مش PASS صامت.

    python3 tools/gate_content_hash_parity.py <tree> [--assets DIR] [--pin HEX]
    python3 tools/gate_content_hash_parity.py --selftest     # كاناري: تعديل بايت واحد لازم يحمّر البوابة
"""
import argparse
import hashlib
import lzma
import os
import apk_names
import re
import struct
import sys
import tempfile
import zlib
from gate_scanned import scanned

GID = "G191"
NAME = "محتوى المانيفست مطابق بايت ببايت للي المصدر بيرجّعه — صفر ناقص وصفر محرّف"

MAGIC = 0x314B505A


# ---------------------------------------------------------------- أسماء الكتب
def book_names(assets):
    """مسار → اسم كتاب، من الخرائط المشحونة. مفيش خريطة = اسم الملف."""
    names = {}
    for f, keys in (("HADITH_CODE_MAP.tsv", ("file", "code", "name")),
                    ("data/HADITH_CODE_MAP.tsv", ("file", "code", "name"))):
        p = os.path.join(assets, f)
        if not os.path.exists(p):
            continue
        try:
            head = open(p, encoding="utf-8").readline()
            cols = [c.strip() for c in head.rstrip("\n").split("\t")]
            for line in open(p, encoding="utf-8").readlines()[1:]:
                row = [c.strip() for c in line.rstrip("\n").split("\t")]
                if len(row) != len(cols):
                    continue
                d = dict(zip(cols, row))
                for k in ("file", "path", "asset"):
                    if d.get(k):
                        names[d[k]] = d.get("name") or d.get("book") or d[k]
        except Exception:
            pass
        break
    return names


def name_of(path, names):
    base = os.path.basename(path)
    for k, v in names.items():
        if k == path or os.path.basename(k) == base:
            return v
    return base


# ---------------------------------------------------------------- قراءة ZPK1
class Pack(object):
    def __init__(self, path):
        self.path = path
        self.files = {}
        self.ver = None
        self.reason = None
        self.dek = None
        self._cache = {}
        try:
            self._open()
        except Exception as e:  # باك تالف = سبب مكتوب، مش استثناء بيوقف البوابة
            self.reason = "%s: %s" % (type(e).__name__, e)
            self.files = {}

    def _open(self):
        f = self.f = open(self.path, "rb")
        h = f.read(40)
        if len(h) < 40:
            raise ValueError("header قصير")
        magic, ver, cs, cc, fc, io, total, hcrc = struct.unpack("<IIIIIQQI", h)
        if magic != MAGIC:
            raise ValueError("مش ZPK1")
        if zlib.crc32(h[:36]) & 0xFFFFFFFF != hcrc:
            raise ValueError("header crc")
        if ver not in (2, 3):
            raise ValueError("نسخة %d" % ver)
        self.ver, self.cs, self.cc, self.total, self.io = ver, cs, cc, total, io
        f.seek(io)
        idx = f.read()
        if len(idx) < 4 or struct.unpack("<I", idx[-4:])[0] != zlib.crc32(idx[:-4]) & 0xFFFFFFFF:
            raise ValueError("index crc")
        self.cOff, self.cLen, self.cCrc = [], [], []
        for i in range(cc):
            o, l, c = struct.unpack_from("<QiI", idx, i * 16)
            self.cOff.append(o)
            self.cLen.append(l)
            self.cCrc.append(c)
        base = cc * 16
        pool = cc * 16 + fc * 32
        for i in range(fc):
            po, pl, st, ln, fcrc, _x = struct.unpack_from("<IIqqiI", idx, base + i * 32)
            nm = idx[pool + po:pool + po + pl].decode("utf-8")
            self.files[nm] = (st, ln, fcrc)

    def set_key(self, dek, pack_id):
        self.dek, self.pack_id = dek, pack_id

    def chunk(self, n):
        if n in self._cache:
            return self._cache[n]
        want = self.total - n * self.cs if n == self.cc - 1 else self.cs
        self.f.seek(self.cOff[n])
        blob = self.f.read(self.cLen[n])
        if self.ver == 3:
            if self.dek is None:
                raise ValueError("مقفول بلا مفتاح")
            from cryptography.hazmat.primitives.ciphers.aead import AESGCM
            aad = ("v3|%s|%d|%08x" % (self.pack_id, n, self.cCrc[n] & 0xFFFFFFFF)).encode()
            blob = AESGCM(self.dek).decrypt(blob[:12], blob[12:], aad)
        out = lzma.decompress(blob, format=lzma.FORMAT_RAW,
                              filters=[{"id": lzma.FILTER_LZMA2, "dict_size": self.cs}])
        if len(out) != want:
            raise ValueError("شريحة %d طولها %d مش %d" % (n, len(out), want))
        self._cache = {n: out}
        return out

    def read(self, path):
        st, ln, _crc = self.files[path]
        out = bytearray()
        pos = st
        while len(out) < ln:
            c = self.chunk(pos // self.cs)
            co = pos % self.cs
            k = min(ln - len(out), len(c) - co)
            out += c[co:co + k]
            pos += k
        return bytes(out)


def hkdf(ikm, salt, info, n=32):
    import hmac
    prk = hmac.new(salt, ikm, hashlib.sha256).digest()
    return hmac.new(prk, info + b"\x01", hashlib.sha256).digest()[:n]


def unwrap_dek(kek, nonce, blob):
    from cryptography.hazmat.primitives.ciphers.aead import AESGCM
    if len(nonce) != 12 or len(blob) != 144:
        return None
    packed = AESGCM(kek).decrypt(nonce, blob, b"keys.bin")
    out = bytearray(32)
    for i in range(32):
        out[i] = packed[i] ^ packed[32 + i] ^ packed[64 + i] ^ packed[96 + i]
    return bytes(out)


def keyring(assets, pin):
    """id → DEK من keys.bin. فاضي لو مفيش مفتاح أو مفيش pin."""
    p = os.path.join(assets, "keys.bin")
    if not pin or not os.path.exists(p):
        return {}
    text = open(p, encoding="utf-8").read()
    if not text.startswith("ZADKEYS1"):
        return {}
    k = hkdf(pin.encode(), b"zad-muslim-kek-v1", b"content-dek")
    out = {}
    for line in text.splitlines()[1:]:
        parts = line.strip().split(" ")
        if len(parts) != 3:
            continue
        try:
            dek = unwrap_dek(k, bytes.fromhex(parts[1]), bytes.fromhex(parts[2]))
        except Exception:
            continue
        if dek:
            out[parts[0]] = dek
    return out


def pin_from_tree(tree):
    p = os.path.join(tree, "app", "src", "main", "java", "com", "zadmuslim", "app2", "Integrity.kt")
    if not os.path.exists(p):
        return None
    m = re.search(r'EXPECTED_CERT_SHA256\s*=\s*"([0-9a-fA-F]{64})"', open(p, encoding="utf-8").read())
    if m:
        return m.group(1).lower()
    p2 = os.path.join(tree, "app", "src", "main", "java", "com", "zadmuslim", "app2", "CertPolicy.kt")
    if os.path.exists(p2):
        m = re.search(r'EXPECTED_CERT_SHA256\s*=\s*"([0-9a-fA-F]{64})"', open(p2, encoding="utf-8").read())
        if m:
            return m.group(1).lower()
    return None


# ---------------------------------------------------------------- الفحص
def variants(path):
    """نفس ترتيب AssetPaths.variants(preferVol = true) في التطبيق."""
    v = ["vol/" + path, path]
    if path.startswith("data/"):
        v.append(path[5:])
    return v


def walk_assets(assets):
    names = set()
    for root, dirs, files in os.walk(assets):
        rel = os.path.relpath(root, assets).replace(os.sep, "/")
        for f in files:
            names.add(f if rel == "." else rel + "/" + f)
    return names


def check(assets, pin=None, verbose=True):
    """(ok, detail) — القاعدة: صفر ناقص وصفر محرّف."""
    man_path = os.path.join(assets, "content_manifest.txt")
    if not os.path.exists(man_path):
        return False, "مفيش content_manifest.txt تحت %s — البوابة مش قادرة تقيس" % assets
    entries = []
    for line in open(man_path, encoding="utf-8"):
        line = line.rstrip("\n")
        if len(line) > 66:
            entries.append((line[:64], line[65:]))
    if not entries:
        return False, "المانيفست فاضي"

    names = walk_assets(assets)
    bookmap = book_names(assets)
    ring = keyring(assets, pin)
    packs = []
    for f in sorted(os.listdir(assets)):
        if f.endswith(".pack"):
            p = Pack(os.path.join(assets, f))
            pid = f[:-5]
            if p.ver == 3 and pid in ring:
                p.set_key(ring[pid], pid)
            packs.append((pid, p))
    sealed = [(pid, p.reason) for pid, p in packs if p.ver == 3 and p.dek is None]

    ok = 0
    bad = []
    missing = []
    for sha, path in entries:
        data = None
        src = None
        for v in variants(path):
            # المانيفست بيسمّي **مدخل الـAPK**؛ والملف في الشجرة ممكن يكون `X.gz.gz`
            real = apk_names.resolve(assets, v)
            if real is not None:
                try:
                    data = open(real, "rb").read()
                    src = "assets/" + os.path.relpath(real, assets).replace(os.sep, "/")
                except Exception:
                    data = None
                break
        if data is None:
            for pid, p in packs:
                if p.ver == 3 and p.dek is None:
                    continue
                for v in variants(path):
                    if v in p.files:
                        try:
                            data = p.read(v)
                            src = "%s.pack:%s" % (pid, v)
                        except Exception:
                            data = None
                        break
                if data is not None:
                    break
        if data is None:
            missing.append((path, sha))
            continue
        got = hashlib.sha256(data).hexdigest()
        if got == sha:
            ok += 1
        else:
            bad.append((path, sha, got, len(data), src, name_of(path, bookmap)))

    if verbose:
        print("G191 content-hash parity: %d/%d مطابق · محرّف %d · ناقص %d"
              % (ok, len(entries), len(bad), len(missing)))
        for path, want, got, size, src, book in bad[:20]:
            print("  محرّف: %s · %s" % (book, path))
            print("     المصدر: %s · %d بايت" % (src, size))
            print("     متوقع: %s" % want)
            print("     الفعلي: %s" % got)
        for path, want in missing[:20]:
            print("  ناقص: %s · %s · متوقع %s" % (name_of(path, bookmap), path, want))
        for pid, why in sealed:
            print("  غير مقيس (باك مقفول): %s.pack — %s" % (pid, why))

    if missing:
        return False, "ناقص %d مدخل (أولها %s) · محرّف %d" % (len(missing), missing[0][0], len(bad))
    if bad:
        b = bad[0]
        return False, "محرّف %d مدخل (أولها %s · %s: متوقع %s والفعلي %s) · ناقص 0" % (
            len(bad), b[0], b[5], b[1][:12], b[2][:12])
    return True, ("%d مدخل مطابق بايت ببايت · صفر ناقص · صفر محرّف" % ok) + " · " + scanned(ok, 'entries')


def gate(root):
    """عقد البوابات: (ok, detail) على شجرة."""
    return check(os.path.join(root, "app", "src", "main", "assets"), pin_from_tree(root), verbose=False)


# ---------------------------------------------------------------- كاناري
def selftest():
    """شجرة مصنوعة: ملف سليم + بصمته، ثم بايت واحد بيتغيّر ⇒ البوابة لازم تحمرّ."""
    root = tempfile.mkdtemp(prefix="g140-")
    assets = os.path.join(root, "app", "src", "main", "assets")
    os.makedirs(assets)
    body = "بسم الله الرحمن الرحيم\n".encode("utf-8")
    open(os.path.join(assets, "basmala.txt"), "wb").write(body)
    good = hashlib.sha256(body).hexdigest()
    man = os.path.join(assets, "content_manifest.txt")

    open(man, "w", encoding="utf-8").write("%s data/basmala.txt\n" % good)
    ok_clean, detail_clean = check(assets, verbose=False)
    if not ok_clean:
        print("SELFTEST FAIL: الشجرة النظيفة ما عدّتش: %s" % detail_clean)
        return 1

    open(os.path.join(assets, "basmala.txt"), "wb").write(body[:-2] + b"\n")
    ok_bad, detail_bad = check(assets, verbose=False)
    if ok_bad:
        print("SELFTEST FAIL: بايت واحد اتغيّر والبوابة عدّت — بوابة ميتة")
        return 1
    if "basmala.txt" not in detail_bad:
        print("SELFTEST FAIL: البوابة حمّرت بس مش سامّة الملف: %s" % detail_bad)
        return 1

    open(os.path.join(assets, "basmala.txt"), "wb").write(body)
    os.remove(man)
    open(man, "w", encoding="utf-8").write("%s data/missing_book.js\n" % good)
    ok_missing, detail_missing = check(assets, verbose=False)
    if ok_missing:
        print("SELFTEST FAIL: مدخل ناقص والبوابة عدّت")
        return 1

    print("SELFTEST OK: نظيف PASS · بايت واحد FAIL · مدخل ناقص FAIL")
    return 0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("tree", nargs="?", default=".")
    ap.add_argument("--assets", default=None)
    ap.add_argument("--pin", default=None)
    ap.add_argument("--selftest", action="store_true")
    ap.add_argument("--quiet", action="store_true")
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    assets = a.assets or os.path.join(a.tree, "app", "src", "main", "assets")
    pin = a.pin or pin_from_tree(a.tree)
    ok, detail = check(assets, pin, verbose=not a.quiet)
    if not ok:
        print("CONTENT_HASH_PARITY=FAIL " + detail)
        return 1
    print("CONTENT_HASH_PARITY=PASS " + detail)
    return 0


if __name__ == "__main__":
    sys.exit(main())
