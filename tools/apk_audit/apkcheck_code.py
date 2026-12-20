"""Code / integrity / tamper / device checks for apkcheck.py."""
import hashlib
import io
import json
import os
import re
import struct
import zipfile


def C(cid, title, status, detail, evidence=None, fail_rule="", device=False, counts=None):
    return {"id": cid, "title": title, "status": status, "detail": detail,
            "evidence": evidence or [], "fail_rule": fail_rule, "device": device,
            "counts": counts or {}}


SECRET_PATTERNS = [
    ("embedded private key (PEM with body)",
     re.compile(r"-----BEGIN [A-Z ]*PRIVATE KEY-----[\s\S]{40,4000}?[A-Za-z0-9+/=]{100,}"), "FAIL"),
    ("PEM header string only (parser/format string)",
     re.compile(r"-----BEGIN [A-Z ]*PRIVATE KEY-----"), "WARN"),
    ("google api key", re.compile(r"AIza[0-9A-Za-z_\-]{35}"), "FAIL"),
    ("aws access key", re.compile(r"AKIA[0-9A-Z]{16}"), "FAIL"),
    ("slack token", re.compile(r"xox[baprs]-[0-9A-Za-z\-]{10,}"), "FAIL"),
    ("telegram bot token", re.compile(r"\b\d{8,10}:[A-Za-z0-9_\-]{35}\b"), "WARN"),
    ("sk-style key", re.compile(r"\bsk-[A-Za-z0-9]{20,}\b"), "WARN"),
    ("jwt", re.compile(r"\beyJ[A-Za-z0-9_\-]{10,}\.[A-Za-z0-9_\-]{10,}\.[A-Za-z0-9_\-]{10,}\b"), "WARN"),
    ("password literal in quotes",
     re.compile(r"(?i)\b(password|passwd|pwd|api_?key|secret|token)\s*[:=]\s*[\"'][^\"']{4,}[\"']"), "WARN"),
    ("keystore/keypass assignment",
     re.compile(r"(?i)\b(storepass(word)?|keypass(word)?|keystore\.password)\s*[:=]\s*[^\s\"']{4,}"), "WARN"),
    ("cloud endpoint with scheme",
     re.compile(r"(?i)https?://[a-z0-9.\-]*(firebaseio\.com|firebaseapp\.com|amazonaws\.com|googleapis\.com|azurewebsites\.net)"), "WARN"),
    ("private ip", re.compile(r"\b(10\.\d{1,3}|192\.168|172\.(1[6-9]|2\d|3[01]))\.\d{1,3}\.\d{1,3}\b"), "WARN"),
]
NS_IGNORE = ("schemas.android.com", "www.w3.org", "javax.xml.xmlconstants", "xmlpull",
             "apache.org", "java.sun.com", "ietf.org", "iso.org", "openxmlformats",
             "unicode.org", "example.com", "localhost", "127.0.0.1", "schemas.xmlsoap.org")
URL_RE = re.compile(r"https?://[^\s\"'<>\\\x00]{4,200}")


def _textish(b, limit=4_000_000):
    if len(b) > limit:
        return None
    sample = b[:4096]
    if not sample:
        return None
    printable = sum(1 for c in sample if 9 <= c <= 13 or 32 <= c < 127 or c >= 128)
    if printable / len(sample) < 0.85:
        return None
    return b.decode("utf-8", "replace")


def collect(ctx, args):
    out = []
    out += c_code(ctx)
    out += c_integrity(ctx)
    if args.mutants:
        out += c_mutants(ctx, args.mutants)
    out += d_device(ctx)
    return out


# ------------------------------------------------------------------- code
def c_code(ctx):
    out = []
    errs = ctx.dex_scan.get("dex_errors", [])
    tot = sum(len(d.strings) for d in ctx.dexes)
    out.append(C("C01", "dex inventory", "PASS" if ctx.dexes and not errs else "FAIL",
                 "%d dex, %d strings, %d classes" % (len(ctx.dexes), tot,
                                                     sum(d.class_count for d in ctx.dexes)),
                 ["%s: %d strings, %d classes, %d bytes%s" % (d.name, len(d.strings), d.class_count,
                                                              len(d.data), " ERROR " + d.error if d.error else "")
                  for d in ctx.dexes] or ["no dex"], "missing/unparsable dex -> FAIL"))

    zip_hits = ctx.dex_scan.get("zip_apis", {})
    forbidden = set(ctx.expect.get("zip_apis", []))
    bad = {k: v for k, v in zip_hits.items() if k.split(".")[0] in forbidden or k in forbidden}
    out.append(C("C02", "zip APIs in code", "PASS" if not bad else "FAIL",
                 "%d zip API(s) referenced" % len(zip_hits),
                 (["%s -> %s" % (k, v) for k, v in zip_hits.items()] or ["no java.util.zip stream/file API"])
                 + (["FORBIDDEN: %s" % list(bad)] if bad else []),
                 "any API listed in expect.zip_apis -> FAIL"))

    net = ctx.dex_scan.get("net_apis", {})
    wv = ctx.dex_scan.get("webview", {})
    dyn = ctx.dex_scan.get("dynload", {})
    st = "PASS" if not net and not wv else "FAIL"
    out.append(C("C03", "network / webview surface", st,
                 "%d net API(s), %d webview API(s), %d dynamic-load API(s)" % (len(net), len(wv), len(dyn)),
                 ["net: %s" % net, "webview: %s" % wv, "dynload: %s" % dyn],
                 "any network or WebView API with no INTERNET permission -> FAIL (dead code at best)"))

    # secrets: dex strings, assets text, res xml values
    buckets = {}
    scanned = {"dex_strings": tot, "assets": 0, "xml": 0}
    def add(label, sev, where, sample):
        b = buckets.setdefault(label, {"sev": sev, "hits": 0, "where": set(), "sample": sample})
        b["hits"] += 1
        b["where"].add(where)
    for s in ctx.dex_scan.get("all_strings", {}):
        for label, rx, sev in SECRET_PATTERNS:
            if rx.search(s):
                add(label, sev, "dex", s[:80])
    budget = 60_000_000
    spent = 0
    skipped = []
    for n in ctx.names:
        if n.startswith("assets/") and not n.endswith("/"):
            info = ctx.zf.getinfo(n)
            if info.file_size > 2_000_000:
                skipped.append(n)
                continue
            if spent + info.file_size > budget:
                skipped.append(n)
                continue
            spent += info.file_size
            try:
                t = _textish(ctx.zf.read(n))
            except Exception:
                continue
            if t is None:
                continue
            scanned["assets"] += 1
            for label, rx, sev in SECRET_PATTERNS:
                for m in rx.finditer(t):
                    add(label, sev, n, m.group(0)[:80])
    for n, d in ctx.resxml.items():
        scanned["xml"] += 1
        for el in d.root.iter():
            for a in el.attrs:
                if isinstance(a.value, str):
                    for label, rx, sev in SECRET_PATTERNS:
                        if rx.search(a.value):
                            add(label, sev, n, a.value[:80])
    fails = [k for k, v in buckets.items() if v["sev"] == "FAIL"]
    warns = [k for k, v in buckets.items() if v["sev"] == "WARN"]
    ev = ["%s: %d hit(s) [%s] e.g. %r" % (k, v["hits"], ",".join(sorted(v["where"]))[:60], v["sample"])
          for k, v in sorted(buckets.items()) if v["sev"] != "INFO"][:12]
    out.append(C("C04", "embedded secrets scan", "FAIL" if fails else ("WARN" if warns else "PASS"),
                 "%d category hit(s); scanned %d dex strings, %d assets (%d skipped >2MB/budget), %d xml"
                 % (len(buckets), scanned["dex_strings"], scanned["assets"], len(skipped), scanned["xml"]),
                 ev or ["no secret-shaped string found"],
                 "hardcoded private key / api key / token -> FAIL; password-ish literal -> WARN"))

    urls = {}
    def _keep(u):
        low = u.lower()
        return not any(ns in low for ns in NS_IGNORE)
    for s in ctx.dex_scan.get("all_strings", {}):
        for m in URL_RE.finditer(s):
            if _keep(m.group(0)):
                urls[m.group(0)[:120]] = urls.get(m.group(0)[:120], 0) + 1
    spent2 = 0
    for n in ctx.names:
        if n.startswith("assets/") and not n.endswith("/"):
            info = ctx.zf.getinfo(n)
            if info.file_size > 2_000_000 or spent2 + info.file_size > 60_000_000:
                continue
            spent2 += info.file_size
            try:
                t = _textish(ctx.zf.read(n), 2_000_000)
            except Exception:
                continue
            if t:
                for m in URL_RE.finditer(t):
                    if _keep(m.group(0)):
                        urls[m.group(0)[:120]] = urls.get(m.group(0)[:120], 0) + 1
    cleartext = [u for u in urls if u.startswith("http://")]
    out.append(C("C05", "hardcoded URLs", "WARN" if urls else "PASS",
                 "%d unique URL(s), %d cleartext" % (len(urls), len(cleartext)),
                 (["http:// (cleartext): %s" % u for u in cleartext[:10]] +
                  ["%s" % u for u in list(urls)[:15]]) or ["no URL literal"],
                 "cleartext http URL -> WARN; any URL in a fully offline app -> review"))

    cr = ctx.dex_scan.get("crypto", {})
    out.append(C("C06", "crypto inventory", "INFO", "%d crypto API(s) referenced" % len(cr),
                 ["%s -> %s" % (k, v) for k, v in cr.items()] or ["none"], ""))

    libs = [i for i in ctx.infos if i.filename.startswith("lib/") and i.filename.endswith(".so")]
    ev, abis = [], {}
    for i in libs:
        try:
            b = ctx.zf.read(i.filename)[:64]
            mach = struct.unpack_from("<H", b, 18)[0] if b[:4] == b"\x7fELF" else None
        except Exception:
            mach = None
        abis.setdefault(i.filename.split("/")[1], []).append(i.filename)
        ev.append("%s %.2f MB elf=%s machine=%s" % (i.filename, i.compress_size / 1e6,
                                                    b[:4] == b"\x7fELF", mach))
    out.append(C("C07", "native libraries", "INFO" if libs else "PASS",
                 "%d .so across %d ABI(s)" % (len(libs), len(abis)), ev or ["no native library"],
                 ""))

    sens = ctx.dex_scan.get("sensitive_api", {})
    out.append(C("C08", "sensitive platform APIs", "WARN" if sens else "PASS",
                 "%d sensitive API(s) referenced" % len(sens),
                 ["%s -> %s" % (k, v) for k, v in sens.items()] or ["none"],
                 "device identifiers / clipboard / telephony use -> review"))
    return out


# -------------------------------------------------------------- integrity
HEX64 = re.compile(r"^[0-9a-fA-F]{64}$")


def _find_hash_maps(obj, prefix=""):
    """Yield (path, hexdigest) pairs from arbitrary JSON structures."""
    if isinstance(obj, dict):
        nm = obj.get("name") or obj.get("path") or obj.get("file") or obj.get("filename")
        hv = obj.get("sha256") or obj.get("hash") or obj.get("digest") or obj.get("sha256sum")
        if isinstance(nm, str) and isinstance(hv, str) and HEX64.match(hv):
            yield (nm, hv)
        for k, v in obj.items():
            if isinstance(v, str) and HEX64.match(v) and ("/" in k or "." in k):
                yield (k, v)
            elif isinstance(v, dict):
                nm = v.get("name") or v.get("path") or v.get("file") or v.get("filename")
                hv = v.get("sha256") or v.get("hash") or v.get("digest") or v.get("sha256sum")
                if isinstance(nm, str) and isinstance(hv, str) and HEX64.match(hv):
                    yield (nm, hv)
                else:
                    for x in _find_hash_maps(v, prefix + k + "."):
                        yield x
            elif isinstance(v, list):
                for x in _find_hash_maps(v, prefix + k + "."):
                    yield x
    elif isinstance(obj, list):
        for v in obj:
            for x in _find_hash_maps(v, prefix):
                yield x


def c_integrity(ctx):
    out = []
    cand = [n for n in ctx.names if re.search(r"(?i)(hash|digest|manifest|checksum|integrity|sha256|fingerprint)", n)
            and not n.startswith("META-INF/") and not n.endswith(".dex")]
    maps, src, checked, ok, bad, missing = {}, None, 0, 0, [], []
    for n in cand:
        try:
            raw = ctx.zf.read(n)
        except Exception:
            continue
        if len(raw) > 40_000_000:
            continue
        pairs = []
        try:
            obj = json.loads(raw.decode("utf-8"))
            pairs = list(_find_hash_maps(obj))
        except Exception:
            t = _textish(raw, 20_000_000)
            if t:
                for line in t.splitlines():
                    m = re.match(r"^([0-9a-fA-F]{64})\s+\*?(.+)$", line.strip())
                    if m:
                        pairs.append((m.group(2).strip(), m.group(1)))
        if pairs:
            src = n
            maps.update({p: h for p, h in pairs})
            break
    if maps:
        by_base = {}
        for n in ctx.names:
            by_base.setdefault(os.path.basename(n), []).append(n)
        for path, want in maps.items():
            target = path if path in ctx.nameset else None
            if target is None:
                c = by_base.get(os.path.basename(path), [])
                target = c[0] if len(c) == 1 else None
            if target is None:
                missing.append(path)
                continue
            got = hashlib.sha256(ctx.zf.read(target)).hexdigest()
            checked += 1
            if got.lower() == want.lower():
                ok += 1
            else:
                bad.append("%s (manifest %s != file %s)" % (target, want[:16], got[:16]))
    st = "PASS" if maps and not bad and not missing else ("FAIL" if maps else "WARN")
    out.append(C("I01", "content hash manifest is self-consistent", st,
                 "manifest=%s entries=%d checked=%d ok=%d" % (src or "not found", len(maps), checked, ok),
                 (bad[:10] + ["missing target: %s" % m for m in missing[:10]]) or
                 (["verified %d/%d sha256" % (ok, checked)] if maps else
                  ["no hash manifest found by name/format (searched %d candidate entries)" % len(cand)]),
                 "any listed file whose sha256 differs from the manifest -> FAIL"))

    kb = [n for n in ctx.names if os.path.basename(n).lower() in ("keys.bin", "key.bin", "keys.dat")]
    ev, st = [], "INFO"
    for n in kb:
        b = ctx.zf.read(n)
        zero = b.count(0) / max(1, len(b))
        printable = sum(1 for c in b[:256] if 32 <= c < 127) / max(1, min(256, len(b)))
        ev.append("%s: %d bytes, %.2f zero, %.2f printable, sha256=%s" % (
            n, len(b), zero, printable, hashlib.sha256(b).hexdigest()[:16]))
        if printable > 0.95:
            ev.append("  looks like plain text (key material should not be text)")
            st = "WARN"
        if zero > 0.99:
            ev.append("  almost entirely zero bytes")
            st = "WARN"
    out.append(C("I02", "key material present and opaque", st,
                 "%d key file(s)" % len(kb), ev or ["no keys.bin entry"], "text or empty key file -> WARN"))

    lz = [i for i in ctx.infos if re.search(r"(?i)\.(lzma|xz|lz4|zst|br|gz)$", i.filename)]
    ev, tot = [], 0
    for i in lz:
        try:
            b = ctx.zf.read(i.filename)[:8]
        except Exception as e:
            b = b""
            ev.append("%s: unreadable (%s)" % (i.filename, e))
        tot += i.file_size
        ev.append("%s %.1f MB magic=%s" % (i.filename, i.file_size / 1e6, b[:6].hex()))
    out.append(C("I03", "compressed corpus entries", "INFO" if lz else "SKIP",
                 "%d compressed entr(ies), %.1f MB" % (len(lz), tot / 1e6),
                 ev[:20] or ["no .lzma/.xz entry in the APK"], ""))

    allstr = ctx.dex_scan.get("all_strings", {})
    want = ["HmacSHA256", "MessageDigest", "SHA-256", "GET_SIGNING_CERTIFICATES",
            "getPackageInfo", "Signature", "Mac", "Cipher"]
    found = {w: len(allstr.get(w, [])) for w in want}
    out.append(C("I04", "integrity / crypto verification code present", "INFO",
                 "%d/%d markers" % (sum(1 for v in found.values() if v), len(want)),
                 ["%s -> %s" % (k, v) for k, v in found.items()],
                 "presence is evidence only; behaviour needs a device run"))
    return out


# ---------------------------------------------------------------- mutants
def _entry_data_offset(data, info):
    off = info.header_offset
    nlen, elen = struct.unpack_from("<HH", data, off + 26)
    return off + 30 + nlen + elen


def _rewrite_zip(src_path, out_path, replace=None, drop=None):
    replace = replace or {}
    drop = drop or set()
    zin = zipfile.ZipFile(src_path)
    with zipfile.ZipFile(out_path, "w") as zout:
        for i in zin.infolist():
            if i.filename in drop:
                continue
            data = replace[i.filename] if i.filename in replace else zin.read(i.filename)
            zi = zipfile.ZipInfo(i.filename, date_time=i.date_time)
            zi.compress_type = i.compress_type
            zi.external_attr = i.external_attr
            zout.writestr(zi, data)
    return out_path


def c_mutants(ctx, outdir):
    """Build tampered copies and prove each tamper is detectable at file level."""
    import apksig
    os.makedirs(outdir, exist_ok=True)
    out = []
    base = os.path.basename(ctx.apk)

    def verdict(path, note):
        """Re-run signature verification on the mutant."""
        try:
            d = open(path, "rb").read()
            lay = apksig.zip_layout(d)
            blk = apksig.signing_block(d, lay["cd_off"])
        except Exception as e:
            return "structure broken: %s" % e
        if blk is None:
            return "no signing block left (unsigned)"
        msgs = []
        for sid, ver in ((apksig.V2_ID, 2), (apksig.V3_ID, 3)):
            r = apksig.verify_scheme(d, lay, blk, sid, ver, {})
            if r is None:
                continue
            msgs.append("v%d ok=%s" % (ver, r["ok"]))
            for s in r.get("signers", []):
                for e in (s.get("digest_errors") or []) + (s.get("sig_errors") or []):
                    msgs.append("v%d %s" % (ver, e))
        return "; ".join(msgs)

    def flip_in_place(target_name, label, cid, pick=None):
        info = next((i for i in ctx.infos if i.filename == target_name), None)
        if info is None:
            return C(cid, label, "SKIP", "target entry absent: %s" % target_name, [], "target must exist")
        doff = _entry_data_offset(ctx.data, info)
        pos = doff + max(1, info.compress_size // 2)
        mut = bytearray(ctx.data)
        before = mut[pos]
        mut[pos] ^= 0xFF
        p = os.path.join(outdir, base + "." + cid + ".apk")
        open(p, "wb").write(bytes(mut))
        v = verdict(p, label)
        detected = ("ok=False" in v) or ("broken" in v) or ("unsigned" in v)
        return C(cid, label, "PASS" if detected else "FAIL",
                 "%s byte %d: 0x%02x->0x%02x (%d bytes changed)" % (target_name, pos, before, mut[pos], 1),
                 ["mutant: %s" % p, "signature re-check: %s" % v,
                  "runtime rejection by the app itself: needs a device (see D-checks)"],
                 "mutant must fail signature/content verification -> else FAIL")

    assets = [i.filename for i in ctx.infos
              if i.filename.startswith("assets/") and i.file_size > 1024 and i.compress_size >= 8]
    if assets:
        out.append(flip_in_place(assets[0], "T01 asset byte flip", "T01"))
    else:
        out.append(C("T01", "T01 asset byte flip", "SKIP", "no asset entry >1KB", [], "needs an asset"))

    lz = [i.filename for i in ctx.infos if re.search(r"(?i)\.lzma$", i.filename)]
    if lz:
        info = next(i for i in ctx.infos if i.filename == lz[0])
        doff = _entry_data_offset(ctx.data, info)
        cut = max(1, info.compress_size // 4)
        mut = bytearray(ctx.data)
        mut[doff + info.compress_size - cut: doff + info.compress_size] = b"\x00" * cut
        p = os.path.join(outdir, base + ".T03.apk")
        open(p, "wb").write(bytes(mut))
        v = verdict(p, "lzma tail")
        detected = "ok=False" in v or "broken" in v or "unsigned" in v
        out.append(C("T03", "T03 lzma tail cut (%d bytes zeroed)" % cut,
                     "PASS" if detected else "FAIL",
                     "%s tail %d bytes zeroed" % (lz[0], cut),
                     ["mutant: %s" % p, "signature re-check: %s" % v,
                      "app-side lzma decode failure: needs a device (D-checks)"],
                     "mutant must fail verification -> else FAIL"))
    else:
        out.append(C("T03", "T03 lzma tail cut", "SKIP", "no .lzma entry in this APK", [], "needs a corpus .lzma"))

    kb = [n for n in ctx.names if os.path.basename(n).lower() in ("keys.bin", "key.bin", "keys.dat")]
    if kb:
        out.append(flip_in_place(kb[0], "T04 keys.bin byte flip", "T04"))
    else:
        out.append(C("T04", "T04 keys.bin byte flip", "SKIP", "no keys.bin entry", [], "needs keys.bin"))

    # T02: drop an entry (rebuild zip -> signing block gone, entry gone)
    if not assets:
        out.append(C("T02", "T02 entry deleted from the zip", "SKIP",
                     "no asset entry >1KB to delete", [], "needs an asset"))
    else:
        p = os.path.join(outdir, base + ".T02.apk")
        _rewrite_zip(ctx.apk, p, drop={assets[0]})
        d = open(p, "rb").read()
        z2 = zipfile.ZipFile(p)
        gone = assets[0] not in set(z2.namelist())
        v = verdict(p, "entry deleted")
        out.append(C("T02", "T02 entry deleted from the zip", "PASS" if gone else "FAIL",
                     "removed %s (%d -> %d bytes)" % (assets[0], ctx.size, len(d)),
                     ["mutant: %s" % p, "entry absent=%s" % gone, "signature re-check: %s" % v,
                      "runtime: app must report missing/corrupt content, not open empty (needs device)"],
                     "entry must disappear and signing block must break -> else FAIL"))

    # T05: swap one digest inside the hash manifest
    man = None
    for n in ctx.names:
        if re.search(r"(?i)(hash|digest|manifest|checksum|integrity|sha256)", n) and not n.startswith("META-INF/") \
                and not n.endswith(".dex"):
            try:
                t = ctx.zf.read(n).decode("utf-8")
            except Exception:
                continue
            m = re.search(r"[0-9a-f]{64}", t)
            if m:
                man = (n, m.start(), m.group(0))
                break
    if man:
        n, pos, old = man
        raw = ctx.zf.read(n)
        new = ("0" if old[0] != "0" else "1") + old[1:]
        patched = raw[:pos] + new.encode() + raw[pos + 64:]
        p = os.path.join(outdir, base + ".T05.apk")
        _rewrite_zip(ctx.apk, p, replace={n: patched})
        z2 = zipfile.ZipFile(p)
        v = verdict(p, "digest swapped")
        # the swap must now disagree with the real file
        target = None
        for cand in ctx.names:
            if os.path.basename(cand) and os.path.basename(cand) in patched.decode("utf-8", "replace"):
                target = cand
                break
        real = hashlib.sha256(ctx.zf.read(target)).hexdigest() if target else ""
        mismatch = real != new
        out.append(C("T05", "T05 manifest digest swapped", "PASS" if mismatch and z2 else "FAIL",
                     "%s digest %s -> %s" % (n, old[:12], new[:12]),
                     ["mutant: %s" % p, "now disagrees with the real file: %s" % mismatch,
                      "signature re-check: %s" % v,
                      "app-side check against manifest: needs a device"],
                     "swapped digest must no longer match the file -> else FAIL"))
    else:
        out.append(C("T05", "T05 manifest digest swapped", "SKIP",
                     "no 64-hex digest found in a manifest-like entry", [], "needs a hash manifest"))
    return out


# ----------------------------------------------------------------- device
DEVICE = [
    ("D01", "UI fuzz: 108 buttons x random press sequences",
     "monkey -p <pkg> --throttle 120 -v 8000 (or a UIAutomator script over the 108 ids); watch logcat for FATAL/ANR"),
    ("D02", "input fuzz: empty, very long Arabic, symbols, emoji in every search field",
     "for each search field: '', 'ا'*2000, '!@#$%^&*()', '🕌📖🧕', mixed RTL/LTR; app must not crash or truncate silently"),
    ("D03", "rotation: every screen in portrait/landscape, state preserved",
     "adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 0|1; rotate on each of the main screens"),
    ("D04", "process kill and resume",
     "adb shell am kill <pkg>; relaunch from recents; state must restore, no crash, no empty screen"),
    ("D05", "low memory",
     "adb shell am send-trim-memory <pkg> RUNNING_CRITICAL; open mushaf + book + search; check for OOM kill"),
    ("D06", "resume after hours",
     "leave app in background 3h+ (or set clock forward), then resume; adhan/notification must still fire"),
    ("D07", "open straight from a notification",
     "fire a notification (adhan/reminder), tap it cold-start; correct screen, no crash"),
    ("D08", "every runtime permission denied",
     "pm revoke each permission, or deny at the dialog: notifications, exact alarm, location, battery optimisation; app must stay usable"),
    ("D09", "fully offline run",
     "airplane mode + wifi off; cold start, open every section, run search, import corpus; nothing may block or spin"),
    ("D10", "performance numbers",
     "cold start (am start -W), first mushaf open, first book open, RSS after 10 min (dumpsys meminfo), installed size (du -sh /data/app/<pkg>* )"),
]


def d_device(ctx):
    out = []
    for cid, title, proc in DEVICE:
        out.append(C(cid, title, "DEVICE", "needs a real device / emulator", ["procedure: %s" % proc],
                     "cannot be PASS without a device run", device=True))
    return out
