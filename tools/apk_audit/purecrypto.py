"""Pure-Python DER / X.509 / RSA / ECDSA verification (no third-party deps).

Used by apksig.py when `cryptography` is not installed on the machine running
the audit, so the harness stays a single zip you can drop on any box.
"""
import hashlib

# ---------------------------------------------------------------- DER
class Der:
    __slots__ = ("tag", "value", "raw")

    def __init__(self, tag, value, raw):
        self.tag = tag
        self.value = value
        self.raw = raw

    def __repr__(self):
        return "<Der tag=0x%02x len=%d>" % (self.tag, len(self.value))


def parse_tlv(data, off=0):
    if off + 2 > len(data):
        raise ValueError("truncated TLV")
    tag = data[off]
    i = off + 1
    ln = data[i]
    i += 1
    if ln & 0x80:
        n = ln & 0x7F
        if n == 0 or i + n > len(data):
            raise ValueError("bad length")
        ln = int.from_bytes(data[i:i + n], "big")
        i += n
    end = i + ln
    if end > len(data):
        raise ValueError("TLV past end")
    return Der(tag, data[i:end], data[off:end]), end


def parse_children(node):
    out = []
    off = 0
    while off < len(node.value):
        child, off = parse_tlv(node.value, off)
        out.append(child)
    return out


def _int(node):
    return int.from_bytes(node.value, "big", signed=False)


def _oid(node):
    b = node.value
    if not b:
        return ""
    parts = [b[0] // 40, b[0] % 40]
    val = 0
    for byte in b[1:]:
        val = (val << 7) | (byte & 0x7F)
        if not byte & 0x80:
            parts.append(val)
            val = 0
    return ".".join(str(p) for p in parts)


OID_CN = "2.5.4.3"
OID_O = "2.5.4.10"
OID_OU = "2.5.4.11"
OID_C = "2.5.4.6"
OID_ST = "2.5.4.8"
OID_L = "2.5.4.7"
OID_RSA = "1.2.840.113549.1.1.1"
OID_EC = "1.2.840.10045.2.1"
OID_P256 = "1.2.840.10045.3.1.7"
OID_P384 = "1.3.132.0.34"


def _name(node):
    """Name -> 'CN=..,O=..,C=..' (reverse order like RFC4514)."""
    parts = []
    for rdn in parse_children(node):
        for atv in parse_children(rdn):
            kids = parse_children(atv)
            if len(kids) < 2:
                continue
            oid = _oid(kids[0])
            val = kids[1].value
            if kids[1].tag == 0x1E:      # BMPString
                txt = val.decode("utf-16-be", "replace")
            elif kids[1].tag == 0x14:    # TeletexString
                txt = val.decode("latin-1", "replace")
            else:
                txt = val.decode("utf-8", "replace")
            key = {OID_CN: "CN", OID_O: "O", OID_OU: "OU", OID_C: "C",
                   OID_ST: "ST", OID_L: "L"}.get(oid, oid)
            parts.append("%s=%s" % (key, txt))
    return ", ".join(reversed(parts))


def _time(node):
    s = node.value.decode("ascii", "replace")
    if node.tag == 0x17:  # UTCTime YYMMDDHHMMSSZ
        yy = int(s[0:2])
        year = 2000 + yy if yy < 50 else 1900 + yy
        return "%04d-%s-%sT%s:%s:%s" % (year, s[2:4], s[4:6], s[6:8], s[8:10], s[10:12])
    # GeneralizedTime YYYYMMDDHHMMSSZ
    return "%s-%s-%sT%s:%s:%s" % (s[0:4], s[4:6], s[6:8], s[8:10], s[10:12], s[12:14])


def cert_parse(der):
    """Minimal X.509 parse -> dict(subject, issuer, serial, not_before, not_after,
    key_alg, key_bits, pubkey, curve)."""
    cert, _ = parse_tlv(der)
    top = parse_children(cert)
    tbs = parse_children(top[0])
    i = 0
    if tbs[0].tag == 0xA0:  # version
        i = 1
    serial = _int(tbs[i]); i += 1
    i += 1                      # signature AlgorithmIdentifier
    issuer = _name(tbs[i]); i += 1
    validity = parse_children(tbs[i]); i += 1
    not_before = _time(validity[0])
    not_after = _time(validity[1])
    subject = _name(tbs[i]); i += 1
    spki = parse_children(tbs[i])
    alg = parse_children(spki[0])
    key_oid = _oid(alg[0])
    curve = None
    if key_oid == OID_EC and len(alg) > 1:
        curve = _oid(alg[1])
    bits = spki[1].value
    if bits and bits[0] == 0:
        bits = bits[1:]
    out = {"subject": subject, "issuer": issuer, "serial": "%x" % serial,
           "not_before": not_before, "not_after": not_after,
           "self_signed": subject == issuer, "key_oid": key_oid, "curve": curve,
           "pubkey_der": None, "pubkey": None}
    if key_oid == OID_RSA:
        rsa_seq = parse_children(parse_tlv(bits)[0])
        n = _int(rsa_seq[0])
        e = _int(rsa_seq[1])
        out.update({"key_alg": "RSA", "key_bits": n.bit_length(), "pubkey": (n, e)})
    elif key_oid == OID_EC:
        point = bits
        out.update({"key_alg": "EC-%s" % (curve or "?"),
                    "key_bits": {"1.2.840.10045.3.1.7": 256, "1.3.132.0.34": 384}.get(curve, 0),
                    "pubkey": point})
    else:
        out.update({"key_alg": key_oid, "key_bits": 0, "pubkey": None})
    return out


def pubkey_parse(der):
    """SubjectPublicKeyInfo DER -> same shape as cert_parse's key fields."""
    spki = parse_children(parse_tlv(der)[0])
    alg = parse_children(spki[0])
    key_oid = _oid(alg[0])
    curve = _oid(alg[1]) if key_oid == OID_EC and len(alg) > 1 else None
    bits = spki[1].value
    if bits and bits[0] == 0:
        bits = bits[1:]
    out = {"key_oid": key_oid, "curve": curve, "key_alg": key_oid, "key_bits": 0, "pubkey": None}
    if key_oid == OID_RSA:
        seq = parse_children(parse_tlv(bits)[0])
        n = _int(seq[0])
        e = _int(seq[1])
        out.update({"key_alg": "RSA", "key_bits": n.bit_length(), "pubkey": (n, e)})
    elif key_oid == OID_EC:
        out.update({"key_alg": "EC-%s" % (curve or "?"),
                    "key_bits": {OID_P256: 256, OID_P384: 384}.get(curve, 0), "pubkey": bits})
    return out


# --------------------------------------------------------------- RSA
DIGEST_INFO = {
    "sha256": bytes.fromhex("3031300d060960864801650304020105000420"),
    "sha512": bytes.fromhex("3051300d060960864801650304020305000440"),
}


def _i2osp(x, n):
    return x.to_bytes(n, "big")


def rsa_pkcs1_verify(n, e, sig, data, hname="sha256"):
    k = (n.bit_length() + 7) // 8
    if len(sig) != k:
        return False
    s = int.from_bytes(sig, "big")
    if s >= n:
        return False
    em = _i2osp(pow(s, e, n), k)
    h = hashlib.new(hname, data).digest()
    t = DIGEST_INFO[hname] + h
    if em[0] != 0x00 or em[1] != 0x01:
        return False
    pad_end = em.find(b"\x00", 2)
    if pad_end < 10:
        return False
    if em[2:pad_end] != b"\xff" * (pad_end - 2):
        return False
    return em[pad_end + 1:] == t


def _mgf1(seed, length, hname="sha256"):
    out = b""
    counter = 0
    while len(out) < length:
        out += hashlib.new(hname, seed + counter.to_bytes(4, "big")).digest()
        counter += 1
    return out[:length]


def rsa_pss_verify(n, e, sig, data, hname="sha256", salt_len=None):
    k = (n.bit_length() + 7) // 8
    if len(sig) != k:
        return False
    s = int.from_bytes(sig, "big")
    if s >= n:
        return False
    em = _i2osp(pow(s, e, n), k)
    hlen = hashlib.new(hname).digest_size
    if salt_len is None:
        salt_len = hlen
    if em[-1] != 0xBC:
        return False
    masked_db = em[:k - hlen - 1]
    h = em[k - hlen - 1:k - 1]
    zero_bits = 8 * k - (n.bit_length() - 1) - 1
    top = masked_db[0] >> (8 - zero_bits) if zero_bits else 0
    if top != 0:
        return False
    db = bytes(a ^ b for a, b in zip(masked_db, _mgf1(h, len(masked_db), hname)))
    db = bytes([db[0] & (0xFF >> zero_bits)]) + db[1:]
    ps_len = len(db) - salt_len - 1
    if ps_len < 0 or db[:ps_len] != b"\x00" * ps_len or db[ps_len] != 0x01:
        return False
    salt = db[ps_len + 1:]
    mprime = b"\x00" * 8 + hashlib.new(hname, data).digest() + salt
    return hashlib.new(hname, mprime).digest() == h


# -------------------------------------------------------------- ECDSA
CURVES = {
    OID_P256: {"p": 2**256 - 2**224 + 2**192 + 2**96 - 1,
               "a": -3,
               "b": 0x5AC635D8AA3A93E7B3EBBD55769886BC651D06B0CC53B0F63BCE3C3E27D2604B,
               "n": 0xFFFFFFFF00000000FFFFFFFFFFFFFFFFBCE6FAADA7179E84F3B9CAC2FC632551,
               "gx": 0x6B17D1F2E12C4247F8BCE6E563A440F277037D812DEB33A0F4A13945D898C296,
               "gy": 0x4FE342E2FE1A7F9B8EE7EB4A7C0F9E162BCE33576B315ECECBB6406837BF51F5},
    OID_P384: {"p": 2**384 - 2**128 - 2**96 + 2**32 - 1,
               "a": -3,
               "b": 0xB3312FA7E23EE7E4988E056BE3F82D19181D9C6EFE8141120314088F5013875AC656398D8A2ED19D2A85C8EDD3EC2AEF,
               "n": 0xFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFC7634D81F4372DDF581A0DB248B0A77AECEC196ACCC52973,
               "gx": 0xAA87CA22BE8B05378EB1C71EF320AD746E1D3B628BA79B9859F741E082542A385502F25DBF55296C3A545E3872760AB7,
               "gy": 0x3617DE4A96262C6F5D9E98BF9292DC29F8F41DBD289A147CE9DA3113B5F0B8C00A60B1CE1D7E819D7A431D7C90EA0E5F},
}


def _ec_add(P, Q, p, a):
    if P is None:
        return Q
    if Q is None:
        return P
    x1, y1 = P
    x2, y2 = Q
    if x1 == x2 and (y1 + y2) % p == 0:
        return None
    if P == Q:
        lam = (3 * x1 * x1 + a) * pow(2 * y1, -1, p) % p
    else:
        lam = (y2 - y1) * pow(x2 - x1, -1, p) % p
    x3 = (lam * lam - x1 - x2) % p
    y3 = (lam * (x1 - x3) - y1) % p
    return (x3, y3)


def _ec_mul(k, P, p, a):
    R = None
    while k:
        if k & 1:
            R = _ec_add(R, P, p, a)
        P = _ec_add(P, P, p, a)
        k >>= 1
    return R


def ecdsa_verify(point, sig_der, data, curve_oid, hname="sha256"):
    c = CURVES.get(curve_oid)
    if c is None or not point or point[0] != 0x04:
        return False
    p, a, n = c["p"], c["a"], c["n"]
    half = (len(point) - 1) // 2
    Q = (int.from_bytes(point[1:1 + half], "big"), int.from_bytes(point[1 + half:], "big"))
    seq = parse_children(parse_tlv(sig_der)[0])
    r = _int(seq[0])
    s = _int(seq[1])
    if not (1 <= r < n and 1 <= s < n):
        return False
    h = hashlib.new(hname, data).digest()
    z = int.from_bytes(h, "big")
    if hname == "sha512":
        z >>= (len(h) * 8 - n.bit_length())
    else:
        z = z >> (len(h) * 8 - n.bit_length()) if len(h) * 8 > n.bit_length() else z
    w = pow(s, -1, n)
    u1 = z * w % n
    u2 = r * w % n
    G = (c["gx"], c["gy"])
    X = _ec_add(_ec_mul(u1, G, p, a), _ec_mul(u2, Q, p, a), p, a)
    if X is None:
        return False
    return X[0] % n == r


def verify(pubkey_info, sig, data, alg_id):
    """alg_id -> bool. Mirrors apksig.ALGS."""
    kind = pubkey_info["key_alg"]
    hname = "sha256" if alg_id in (0x0101, 0x0103, 0x0201, 0x0301) else "sha512"
    mode = {0x0101: "pss", 0x0102: "pss", 0x0103: "pkcs1", 0x0104: "pkcs1",
            0x0201: "ecdsa", 0x0202: "ecdsa"}.get(alg_id)
    if kind == "RSA" and mode == "pkcs1":
        n, e = pubkey_info["pubkey"]
        return rsa_pkcs1_verify(n, e, sig, data, hname)
    if kind == "RSA" and mode == "pss":
        n, e = pubkey_info["pubkey"]
        return rsa_pss_verify(n, e, sig, data, hname)
    if kind.startswith("EC") and mode == "ecdsa":
        return ecdsa_verify(pubkey_info["pubkey"], sig, data, pubkey_info["curve"], hname)
    return False
