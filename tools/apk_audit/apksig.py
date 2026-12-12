"""APK signature + zip forensics. Pure stdlib (+cryptography for cert math).

Implements:
  * EOCD / central directory / APK Signing Block parsing
  * APK Signature Scheme v2 and v3 cryptographic verification
    (signature over signed-data + recomputed content digests)
  * v1 (JAR) MANIFEST.MF digest verification
  * signer certificate extraction and fingerprinting
"""
import os
import struct
import hashlib
import base64

import purecrypto

USE_CRYPTO = True
try:
    import cryptography  # noqa: F401
except Exception:
    USE_CRYPTO = False
if os.environ.get("APKCHECK_NO_CRYPTO"):
    USE_CRYPTO = False

APK_SIG_BLOCK_MAGIC = b"APK Sig Block 42"
V2_ID = 0x7109871A
V3_ID = 0xF05368C0
V31_ID = 0x1B93AD61
VERITY_PADDING_ID = 0x42726577
SOURCE_STAMP_ID = 0x2B09189E

ALGS = {
    0x0101: ("RSASSA-PSS", "sha256", "pss"),
    0x0102: ("RSASSA-PSS", "sha512", "pss"),
    0x0103: ("RSASSA-PKCS1-v1_5", "sha256", "pkcs1"),
    0x0104: ("RSASSA-PKCS1-v1_5", "sha512", "pkcs1"),
    0x0201: ("ECDSA", "sha256", "ecdsa"),
    0x0202: ("ECDSA", "sha512", "ecdsa"),
    0x0301: ("DSA", "sha256", "dsa"),
    0x0421: ("verity-RSA", "sha256", "verity"),
    0x0423: ("verity-ECDSA", "sha256", "verity"),
    0x0425: ("verity-DSA", "sha256", "verity"),
}


class SigError(Exception):
    pass


class Reader:
    def __init__(self, data, off=0, end=None):
        self.d = data
        self.o = off
        self.end = len(data) if end is None else end

    def u32(self):
        if self.o + 4 > self.end:
            raise SigError("u32 past end at %d/%d" % (self.o, self.end))
        v = struct.unpack_from("<I", self.d, self.o)[0]
        self.o += 4
        return v

    def lpslice(self):
        """length-prefixed: returns (bytes, Reader over the value)."""
        n = self.u32()
        if self.o + n > self.end:
            raise SigError("length-prefixed %d past end (%d/%d)" % (n, self.o, self.end))
        raw = self.d[self.o:self.o + n]
        r = Reader(self.d, self.o, self.o + n)
        self.o += n
        return raw, r

    def lp_seq(self):
        """length-prefixed sequence of length-prefixed items -> list[bytes]."""
        out = []
        raw, seq = self.lpslice()
        while seq.o < seq.end:
            out.append(seq.lpslice()[0])
        return out


def find_eocd(data):
    n = len(data)
    idx = data.rfind(b"PK\x05\x06", max(0, n - 65557))
    if idx < 0:
        raise SigError("no EOCD")
    return idx


def zip_layout(data):
    eocd = find_eocd(data)
    cd_size, cd_off = struct.unpack_from("<II", data, eocd + 12)
    if cd_off == 0xFFFFFFFF or cd_size == 0xFFFFFFFF:
        raise SigError("zip64 EOCD not supported")
    return {"eocd_off": eocd, "cd_off": cd_off, "cd_size": cd_size,
            "eocd": data[eocd:eocd + 22]}


def signing_block(data, cd_off):
    if cd_off < 32:
        return None
    foot = data[cd_off - 24:cd_off]
    if foot[8:] != APK_SIG_BLOCK_MAGIC:
        return None
    size = struct.unpack_from("<Q", foot, 0)[0]
    start = cd_off - size - 8
    if start < 0 or start >= cd_off:
        raise SigError("signing block size out of range")
    if struct.unpack_from("<Q", data, start)[0] != size:
        raise SigError("signing block header/footer size mismatch")
    pairs = {}
    order = []
    o = start + 8
    while o + 12 <= cd_off - 24:
        ln = struct.unpack_from("<Q", data, o)[0]
        pid = struct.unpack_from("<I", data, o + 8)[0]
        val = data[o + 12:o + 8 + ln]
        pairs[pid] = val
        order.append(pid)
        o += 8 + ln
    return {"start": start, "size": size, "pairs": pairs, "ids": order}


def _chunked_digest(sections, alg="sha256"):
    """APK v2/v3 content digest: every 1 MiB chunk of every section (in order,
    chunk boundaries restarting per section) becomes H(0xa5 || uint32le(len) ||
    chunk); the APK digest is H(0x5a || uint32le(chunk_count) || all chunks)."""
    chunk_digests = []
    for sec in sections:
        for i in range(0, len(sec), 1024 * 1024):
            ch = sec[i:i + 1024 * 1024]
            d = hashlib.new(alg)
            d.update(b"\xa5" + struct.pack("<I", len(ch)) + ch)
            chunk_digests.append(d.digest())
    d = hashlib.new(alg)
    d.update(b"\x5a" + struct.pack("<I", len(chunk_digests)))
    for cd in chunk_digests:
        d.update(cd)
    return d.digest()


def content_digest(data, layout, block_start, alg="sha256"):
    """v2/v3 content digest over the three sections (zero-copy on big files)."""
    mv = memoryview(data)
    sec1 = mv[:block_start]
    sec2 = mv[layout["cd_off"]:layout["cd_off"] + layout["cd_size"]]
    eocd = bytearray(layout["eocd"])
    struct.pack_into("<I", eocd, 16, block_start)
    return _chunked_digest([sec1, sec2, bytes(eocd)], alg)


def verify_with_cert(pubkey_der, sig, signed_bytes, alg_id):
    name, hname, mode = ALGS.get(alg_id, (None, None, None))
    if name is None:
        raise SigError("unknown signature algorithm 0x%04x" % alg_id)
    if mode == "verity":
        raise SigError("verity content digest alg unsupported")
    if USE_CRYPTO:
        from cryptography.hazmat.primitives.serialization import load_der_public_key
        from cryptography.hazmat.primitives.asymmetric import padding, ec
        from cryptography.hazmat.primitives import hashes
        key = load_der_public_key(pubkey_der)
        h = hashes.SHA256() if hname == "sha256" else hashes.SHA512()
        if mode == "pkcs1":
            key.verify(sig, signed_bytes, padding.PKCS1v15(), h)
        elif mode == "pss":
            key.verify(sig, signed_bytes,
                       padding.PSS(mgf=padding.MGF1(h), salt_length=h.digest_size), h)
        elif mode == "ecdsa":
            key.verify(sig, signed_bytes, ec.ECDSA(h))
        elif mode == "dsa":
            key.verify(sig, signed_bytes, h)
        else:
            raise SigError("unsupported mode %s" % mode)
        return True
    info = purecrypto.pubkey_parse(pubkey_der)
    if not purecrypto.verify(info, sig, signed_bytes, alg_id):
        raise SigError("signature rejected by pure-python verifier")
    return True


def parse_signer(blob, version):
    """One signer block: signed_data, [minSdk,maxSdk], signatures, publicKey."""
    r = Reader(blob)
    signed_raw, sd = r.lpslice()
    min_sdk = max_sdk = None
    if version >= 3:
        min_sdk = r.u32()
        max_sdk = r.u32()
    sigs_raw, sg = r.lpslice()
    pubkey = r.lpslice()[0]

    digests = []
    _draw, digs = sd.lpslice()
    while digs.o < digs.end:
        item = digs.lpslice()[0]
        rr = Reader(item)
        alg = rr.u32()
        digests.append((alg, rr.lpslice()[0]))
    certs = []
    if sd.o < sd.end:
        _craw, cr = sd.lpslice()
        while cr.o < cr.end:
            certs.append(cr.lpslice()[0])
    sd_min = sd_max = None
    if version >= 3 and sd.o + 8 <= sd.end:
        sd_min = sd.u32()
        sd_max = sd.u32()
    signatures = []
    sr = Reader(sigs_raw)
    while sr.o < sr.end:
        item = sr.lpslice()[0]
        rr = Reader(item)
        alg = rr.u32()
        signatures.append((alg, rr.lpslice()[0]))
    return {"signed_raw": signed_raw, "digests": digests, "certs": certs,
            "signatures": signatures, "pubkey": pubkey,
            "min_sdk": min_sdk, "max_sdk": max_sdk,
            "signed_min_sdk": sd_min, "signed_max_sdk": sd_max}


def verify_scheme(data, layout, block, scheme_id, version, digest_cache=None):
    blob = block["pairs"].get(scheme_id)
    if blob is None:
        return None
    out = {"scheme": "v%d" % version, "signers": [], "ok": True, "count": 0}
    r = Reader(blob)
    signer_blobs = r.lp_seq()
    out["count"] = len(signer_blobs)
    for i, sblob in enumerate(signer_blobs):
        try:
            info = parse_signer(sblob, version)
        except SigError as e:
            out["ok"] = False
            out["signers"].append({"index": i, "error": "parse: %s" % e, "ok": False})
            continue
        res = {"index": i, "signature_ok": False, "digest_ok": False,
               "algs": [], "certs": len(info["certs"]),
               "min_sdk": info["min_sdk"], "max_sdk": info["max_sdk"]}
        for (alg_id, sig) in info["signatures"]:
            try:
                verify_with_cert(info["pubkey"], sig, info["signed_raw"], alg_id)
                res["signature_ok"] = True
                res["algs"].append("0x%04x %s/%s" % ((alg_id,) + ALGS[alg_id][:2]))
                break
            except Exception as e:
                res.setdefault("sig_errors", []).append(
                    "%s: %s" % (ALGS.get(alg_id, ("0x%04x" % alg_id,))[0], e))
        for (alg_id, want) in info["digests"]:
            name, hname, mode = ALGS.get(alg_id, (None, None, None))
            if hname is None or mode == "verity":
                res.setdefault("digest_errors", []).append("unsupported alg 0x%04x" % alg_id)
                continue
            if digest_cache is not None and hname in digest_cache:
                got = digest_cache[hname]
            else:
                got = content_digest(data, layout, block["start"], hname)
                if digest_cache is not None:
                    digest_cache[hname] = got
            if got == want:
                res["digest_ok"] = True
                break
            res.setdefault("digest_errors", []).append(
                "%s mismatch want=%s got=%s" % (hname, want.hex()[:16], got.hex()[:16]))
        if info["certs"]:
            res["cert_sha256"] = hashlib.sha256(info["certs"][0]).hexdigest()
            res["cert_der"] = info["certs"][0]
        res["ok"] = res["signature_ok"] and res["digest_ok"]
        if not res["ok"]:
            out["ok"] = False
        out["signers"].append(res)
    return out


def cert_info(der):
    if not USE_CRYPTO:
        c = purecrypto.cert_parse(der)
        c["sha256"] = hashlib.sha256(der).hexdigest()
        c.setdefault("sig_alg", "-")
        return c
    from cryptography import x509
    from cryptography.hazmat.primitives.asymmetric import rsa, ec, dsa
    try:
        c = x509.load_der_x509_certificate(der)
    except Exception:
        # Java keytool writes EC certs that the strict ASN.1 parser rejects
        # (empty parameters in the TBS signature algorithm). Fall back.
        out = purecrypto.cert_parse(der)
        out["sha256"] = hashlib.sha256(der).hexdigest()
        out.setdefault("sig_alg", "-")
        out["parser"] = "purecrypto (cryptography rejected the DER)"
        return out
    try:
        nb, na = c.not_valid_before_utc, c.not_valid_after_utc
    except AttributeError:
        nb, na = c.not_valid_before, c.not_valid_after
    pk = c.public_key()
    if isinstance(pk, rsa.RSAPublicKey):
        kalg, kbits = "RSA", pk.key_size
    elif isinstance(pk, ec.EllipticCurvePublicKey):
        kalg, kbits = "EC-%s" % pk.curve.name, pk.key_size
    elif isinstance(pk, dsa.DSAPublicKey):
        kalg, kbits = "DSA", pk.key_size
    else:
        kalg, kbits = type(pk).__name__, 0
    return {"subject": c.subject.rfc4514_string(), "issuer": c.issuer.rfc4514_string(),
            "serial": "%x" % c.serial_number,
            "not_before": nb.isoformat(), "not_after": na.isoformat(),
            "key_alg": kalg, "key_bits": kbits,
            "sig_alg": c.signature_algorithm_oid._name,
            "sha256": hashlib.sha256(der).hexdigest(),
            "self_signed": c.subject == c.issuer}


def verify_v1(zf):
    names = set(zf.namelist())
    if "META-INF/MANIFEST.MF" not in names:
        return None
    text = zf.read("META-INF/MANIFEST.MF").decode("utf-8", "replace")
    sections = []
    cur = {}
    key = None
    for line in text.splitlines():
        if not line.strip():
            if cur:
                sections.append(cur)
            cur, key = {}, None
            continue
        if line.startswith(" ") and key:
            cur[key] += line[1:]
            continue
        if ":" in line:
            k, v = line.split(":", 1)
            key = k.strip()
            cur[key] = v.strip()
    if cur:
        sections.append(cur)
    checked = ok = 0
    bad, missing = [], []
    for sec in sections:
        name = sec.get("Name")
        if not name:
            continue
        if name not in names:
            missing.append(name)
            continue
        try:
            body = zf.read(name)
        except Exception as e:
            bad.append("%s (unreadable: %s)" % (name, type(e).__name__))
            continue
        for algo, field in (("sha-256", "SHA-256-Digest"), ("sha1", "SHA1-Digest"),
                            ("sha-512", "SHA-512-Digest")):
            if field in sec:
                want = base64.b64decode(sec[field])
                got = hashlib.new(algo, body).digest()
                checked += 1
                if got == want:
                    ok += 1
                else:
                    bad.append(name)
                break
    sf = [n for n in names if n.startswith("META-INF/") and n.upper().endswith(".SF")]
    sig_files = [n for n in names if n.startswith("META-INF/") and
                 n.upper().endswith((".RSA", ".DSA", ".EC"))]
    return {"sections": len(sections), "checked": checked, "ok": ok,
            "bad": bad[:20], "bad_count": len(bad), "missing": missing[:20],
            "missing_count": len(missing), "sf": sf, "sig_files": sig_files}


def pkcs7_certs(der):
    """Extract certificates from a PKCS#7 SignedData blob (v1 .RSA/.EC file)."""
    if not USE_CRYPTO:
        return []
    from cryptography.hazmat.primitives.serialization import pkcs7
    from cryptography.hazmat.primitives.serialization import Encoding
    try:
        certs = pkcs7.load_der_pkcs7_certificates(der)
    except Exception:
        return []
    return [c.public_bytes(Encoding.DER) for c in certs]
