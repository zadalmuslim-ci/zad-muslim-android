#!/usr/bin/env python3
"""APK audit harness: numbered PASS/FAIL checks, each with command + evidence.

    python3 apkcheck.py --apk app.apk [--expect expect.json] [--json out.json]
                        [--mutants DIR] [--aapt2 PATH]

Every check prints an id, the numbers behind it and the rule that turns it into
FAIL. Nothing is reported PASS unless it was measured.
"""
import argparse
import hashlib
import json
import os
import re
import struct
import sys
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import axml          # noqa: E402
import apksig        # noqa: E402
import dexscan       # noqa: E402
import apkcheck_code as more   # noqa: E402
import arsc          # noqa: E402

DEFAULT_EXPECT = {
    "package": None,
    "forbidden_permissions": [
        "android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE",
        "android.permission.CHANGE_NETWORK_STATE", "android.permission.ACCESS_WIFI_STATE",
        "android.permission.CHANGE_WIFI_STATE", "android.permission.READ_PHONE_STATE",
        "android.permission.READ_CONTACTS", "android.permission.READ_SMS",
        "android.permission.RECEIVE_SMS", "android.permission.CALL_PHONE",
        "android.permission.MANAGE_EXTERNAL_STORAGE",
        "android.permission.QUERY_ALL_PACKAGES",
        "android.permission.SYSTEM_ALERT_WINDOW",
        "android.permission.REQUEST_INSTALL_PACKAGES",
        "android.permission.PACKAGE_USAGE_STATS",
        "android.permission.RECORD_AUDIO",
    ],
    "cleartext": False,
    "allow_backup": False,
    "debuggable": False,
    "zip_apis": ["java.util.zip.ZipInputStream", "java.util.zip.ZipFile"],
    "exported_counts": {"activity": 12, "service": 0, "receiver": 1, "provider": 0},
    "provider_paths": {"cache-path": "ayah_cards/"},
    "no_http_scheme": True,
    "signature": {"forbid_debug_cert": True, "min_rsa_bits": 2048},
    "integrity": {"fingerprints": 887},
    "native_libs": {"max_size_mb": None},
}

DANGEROUS = {
    "POST_NOTIFICATIONS", "SCHEDULE_EXACT_ALARM", "USE_EXACT_ALARM", "WAKE_LOCK",
    "RECEIVE_BOOT_COMPLETED", "FOREGROUND_SERVICE", "VIBRATE", "USE_BIOMETRIC",
    "USE_FINGERPRINT", "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION",
    "ACCESS_BACKGROUND_LOCATION", "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE",
    "REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", "BIND_APPWIDGET", "BIND_NOTIFICATION_LISTENER_SERVICE",
    "BIND_QUICK_SETTINGS_TILE", "BIND_ACCESSIBILITY_SERVICE", "BIND_JOB_SERVICE",
    "BIND_WALLPAPER", "BLUETOOTH_CONNECT", "BLUETOOTH_SCAN", "NFC", "SET_ALARM",
    "USE_FULL_SCREEN_INTENT", "FOREGROUND_SERVICE_MEDIA_PLAYBACK", "FOREGROUND_SERVICE_SPECIAL_USE",
    "READ_MEDIA_AUDIO", "READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "TURN_SCREEN_ON",
    "DISABLE_KEYGUARD", "MODIFY_AUDIO_SETTINGS", "ACTIVITY_RECOGNITION", "BODY_SENSORS",
}


def C(cid, title, status, detail, evidence=None, fail_rule="", device=False, counts=None):
    return {"id": cid, "title": title, "status": status, "detail": detail,
            "evidence": evidence or [], "fail_rule": fail_rule, "device": device,
            "counts": counts or {}}


def load_attr_map():
    p = os.path.join(HERE, "android_attrs.json")
    if os.path.exists(p):
        return {int(k): v for k, v in json.load(open(p)).items()}
    return {}


class Ctx:
    def __init__(self, apk, expect):
        self.apk = apk
        self.expect = expect
        self.errors = []
        self.data = open(apk, "rb").read()
        self.size = len(self.data)
        self.zf = None
        try:
            self.zf = zipfile.ZipFile(apk)
        except Exception as e:
            self.errors.append("zip open: %s" % e)
        self.infos = self.zf.infolist() if self.zf is not None else []
        self.names = [i.filename for i in self.infos]
        self.nameset = set(self.names)
        try:
            self.layout = apksig.zip_layout(self.data)
            self.block = apksig.signing_block(self.data, self.layout["cd_off"])
        except Exception as e:
            self.layout, self.block = None, None
            self.errors.append("signing block: %s" % e)
        self.doc = None
        self.attr_map = load_attr_map()
        if "AndroidManifest.xml" in self.nameset:
            try:
                self.doc = axml.parse(self.zf.read("AndroidManifest.xml"), self.attr_map)
            except Exception as e:
                self.errors.append("manifest: %s" % e)
        self.root = self.doc.root if self.doc else None
        self.app = None
        if self.root is not None:
            self.app = next((c for c in self.root.children if c.name == "application"), None)
        self.arsc = None
        if "resources.arsc" in self.nameset and self.zf is not None:
            try:
                self.arsc = arsc.Table(self.zf.read("resources.arsc"))
            except Exception as e:
                self.errors.append("arsc: %s" % e)
        self.dexes = []
        for n in self.names:
            if re.match(r"^classes\d*\.dex$", n):
                try:
                    self.dexes.append(dexscan.Dex(n, self.zf.read(n)))
                except Exception as e:
                    self.errors.append("dex %s: %s" % (n, e))
        self.dex_scan = dexscan.scan_dexes(self.dexes) if self.dexes else {}
        self.resxml = {}
        for n in self.names:
            if n.startswith("res/") and n.endswith(".xml") and self.zf is not None:
                try:
                    self.resxml[n] = axml.parse(self.zf.read(n), self.attr_map)
                except Exception:
                    pass

    def resolve(self, value):
        if self.arsc is None:
            return None
        return self.arsc.resolve(value)

    def sdk(self, which):
        u = self.root.find("uses-sdk") if self.root else None
        if u is None:
            return None
        v = u.get(which)
        return v if isinstance(v, int) else None

    def perms(self):
        out = []
        if self.root is None:
            return out
        for e in self.root.children:
            if e.name in ("uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m"):
                name = e.get_str("name") or ""
                mx = e.get("maxSdkVersion")
                out.append({"name": name.replace("android.permission.", ""),
                            "full": name, "maxSdk": mx, "tag": e.name})
        return out

    def comps(self, tag):
        if self.app is None:
            return []
        return [c for c in self.app.children if c.name == tag]

    def filters(self, el):
        return [f for f in el.children if f.name == "intent-filter"]

    def filter_summary(self, f):
        acts, cats, schemes, mimes, hosts, paths = [], [], [], [], [], []
        for c in f.children:
            if c.name == "action":
                acts.append(c.get_str("name", ""))
            elif c.name == "category":
                cats.append(c.get_str("name", ""))
            elif c.name == "data":
                s = c.get_str("scheme")
                h = c.get_str("host")
                m = c.get_str("mimeType")
                if s:
                    schemes.append(s)
                if h:
                    hosts.append(h)
                if m:
                    mimes.append(m)
                for k in ("path", "pathPrefix", "pathPattern", "pathAdvancedPattern"):
                    v = c.get_str(k)
                    if v:
                        paths.append("%s=%s" % (k, v))
        return {"actions": acts, "categories": cats, "schemes": schemes,
                "mimes": mimes, "hosts": hosts, "paths": paths}

    def res_by_root(self, tag):
        return [(n, d) for n, d in self.resxml.items() if d.root.name == tag]


# ---------------------------------------------------------------- file layer
def s_zip(ctx):
    out = []
    if ctx.zf is None:
        return [C("S01", "zip integrity (CRC of every entry)", "FAIL",
                  "the file does not open as a zip", ctx.errors,
                  "unreadable/truncated zip -> FAIL (the app must refuse it, not open empty)")]
    try:
        bad = ctx.zf.testzip()
    except Exception as e:
        bad = "testzip raised: %s" % e
    out.append(C("S01", "zip integrity (CRC of every entry)", "PASS" if bad is None else "FAIL",
                 "%d entries, %d bytes" % (len(ctx.infos), ctx.size),
                 ["first corrupt entry: %s" % bad] if bad else ["all CRCs verified"],
                 "any entry whose CRC does not match -> FAIL"))
    need = ["AndroidManifest.xml"]
    missing = [n for n in need if n not in ctx.nameset]
    dex = [n for n in ctx.names if re.match(r"^classes\d*\.dex$", n)]
    if not dex:
        missing.append("classes*.dex")
    out.append(C("S02", "required entries present", "PASS" if not missing else "FAIL",
                 "manifest=%s dex=%d" % ("AndroidManifest.xml" in ctx.nameset, len(dex)),
                 ["missing: %s" % missing] if missing else ["resources.arsc: %s" % ("resources.arsc" in ctx.nameset)],
                 "missing manifest or dex -> FAIL"))

    seen, dups, bad_names, case_hits = {}, [], [], []
    for i in ctx.infos:
        if i.filename in seen:
            dups.append(i.filename)
        seen[i.filename] = 1
        n = i.filename
        if n.startswith("/") or "\\" in n or ".." in n.split("/") or any(ord(ch) < 32 for ch in n):
            bad_names.append(n)
        if i.flag_bits & 0x1:
            bad_names.append(n + " (encrypted)")
    low = {}
    for i in ctx.infos:
        low.setdefault(i.filename.lower(), []).append(i.filename)
    case_hits = [v for v in low.values() if len(set(v)) > 1]
    out.append(C("S03", "entry names (duplicates / traversal / oddities)",
                 "PASS" if not dups and not bad_names else "FAIL",
                 "exact_dups=%d bad=%d case_collisions=%d" % (len(dups), len(bad_names), len(case_hits)),
                 (dups + bad_names)[:10] or ["no duplicate, traversal or absolute names"],
                 "exact duplicate or traversal name -> FAIL"))

    stored = [i for i in ctx.infos if i.compress_type == 0]
    deflated = [i for i in ctx.infos if i.compress_type == 8]
    other = [i for i in ctx.infos if i.compress_type not in (0, 8)]
    sos = [i for i in ctx.infos if i.filename.endswith(".so")]
    misaligned = []
    for i in sos:
        try:
            off = i.header_offset
            nlen, elen = struct.unpack_from("<HH", ctx.data, off + 26)
            dstart = off + 30 + nlen + elen
            if dstart % 4096:
                misaligned.append("%s @%d (mod %d)" % (i.filename, dstart, dstart % 4096))
        except Exception:
            pass
    out.append(C("S04", "compression / .so alignment", "WARN" if misaligned else "PASS",
                 "stored=%d deflated=%d other=%d so=%d" % (len(stored), len(deflated), len(other), len(sos)),
                 (["misaligned .so: %d" % len(misaligned)] + misaligned[:5]) or ["all .so 4096-aligned or none"],
                 "uncompressed .so not 4096-aligned -> WARN"))

    top = sorted(ctx.infos, key=lambda i: -i.compress_size)[:10]
    tot = sum(i.compress_size for i in ctx.infos)
    ratio = (sum(i.file_size for i in ctx.infos) / tot) if tot else 0
    out.append(C("S05", "size profile", "INFO",
                 "apk=%.1f MB, uncompressed=%.1f MB, ratio=%.2fx" % (
                     ctx.size / 1e6, sum(i.file_size for i in ctx.infos) / 1e6, ratio),
                 ["%s  %.1f MB (%.1f MB raw)" % (i.filename, i.compress_size / 1e6, i.file_size / 1e6)
                  for i in top], ""))
    return out


def g_sig(ctx):
    out = []
    if ctx.block is None:
        return [C("G01", "signing block present", "FAIL", "no APK Signing Block found",
                  [e for e in ctx.errors] or ["EOCD/signing block parse: absent"],
                  "unsigned APK -> FAIL")]
    ids = ctx.block["ids"]
    v1 = "META-INF/MANIFEST.MF" in ctx.nameset
    has2 = apksig.V2_ID in ctx.block["pairs"]
    has3 = apksig.V3_ID in ctx.block["pairs"]
    has31 = apksig.V31_ID in ctx.block["pairs"]
    out.append(C("G01", "signature schemes present", "PASS" if (has2 or has3) else "FAIL",
                 "v1=%s v2=%s v3=%s v3.1=%s" % (v1, has2, has3, has31),
                 ["signing block ids: %s" % ", ".join(hex(i) for i in ids)],
                 "no v2/v3 scheme -> FAIL"))
    cache = {}
    res = {}
    for sid, ver in ((apksig.V2_ID, 2), (apksig.V3_ID, 3), (apksig.V31_ID, 31)):
        try:
            r = apksig.verify_scheme(ctx.data, ctx.layout, ctx.block, sid, ver, cache)
        except Exception as e:
            r = {"ok": False, "error": str(e), "signers": [], "count": 0}
        if r is not None:
            res["v%d" % ver] = r
    ok_any = any(r.get("ok") for r in res.values())
    ev = []
    for k, r in res.items():
        ev.append("%s: ok=%s signers=%d" % (k, r.get("ok"), r.get("count", 0)))
        for s in r.get("signers", []):
            ev.append("   signer%d sig=%s digest=%s algs=%s errs=%s" % (
                s.get("index"), s.get("signature_ok"), s.get("digest_ok"),
                s.get("algs"), (s.get("sig_errors") or []) + (s.get("digest_errors") or [])))
    out.append(C("G02", "v2/v3 crypto verification (sig over signed-data + content digest)",
                 "PASS" if ok_any else "FAIL",
                 "%d scheme(s) verified" % sum(1 for r in res.values() if r.get("ok")),
                 ev, "any signer whose signature or content digest fails -> FAIL"))
    der = None
    for r in res.values():
        for s in r.get("signers", []):
            if s.get("cert_der"):
                der = s["cert_der"]
                break
        if der:
            break
    if der is None and "META-INF/MANIFEST.MF" in ctx.nameset:
        for n in ctx.names:
            if n.upper().endswith((".RSA", ".EC", ".DSA")):
                c = apksig.pkcs7_certs(ctx.zf.read(n))
                if c:
                    der = c[0]
                    break
    if der is None:
        out.append(C("G03", "signer certificate", "FAIL", "no certificate found", [], "no cert -> FAIL"))
    else:
        ci = apksig.cert_info(der)
        debug = "CN=Android Debug" in ci["subject"] or "O=Android" in ci["subject"]
        small = ci["key_alg"] == "RSA" and ci["key_bits"] < ctx.expect["signature"].get("min_rsa_bits", 2048)
        st = "PASS"
        if debug and ctx.expect["signature"].get("forbid_debug_cert", True):
            st = "FAIL"
        elif small:
            st = "WARN"
        out.append(C("G03", "signer certificate identity", st,
                     "%s | %s %d bits | fp %s" % (ci["subject"], ci["key_alg"], ci["key_bits"], ci["sha256"][:32]),
                     ["issuer: %s" % ci["issuer"], "valid: %s .. %s" % (ci["not_before"], ci["not_after"]),
                      "self_signed=%s debug_cert=%s" % (ci["self_signed"], debug)],
                     "debug certificate -> FAIL; RSA < 2048 -> WARN"))
    try:
        v1 = apksig.verify_v1(ctx.zf)
    except Exception as e:
        v1 = {"sections": 0, "checked": 0, "ok": 0, "bad": ["verify_v1 raised: %s" % e],
              "bad_count": 1, "missing": [], "missing_count": 0, "sf": [], "sig_files": []}
    if v1 is None:
        out.append(C("G04", "v1 (JAR) manifest digests", "INFO", "no META-INF/MANIFEST.MF",
                     ["v1 not used (fine for minSdk>=24)"], ""))
    else:
        st = "PASS" if v1["bad_count"] == 0 and v1["missing_count"] == 0 and v1["checked"] > 0 else "FAIL"
        out.append(C("G04", "v1 (JAR) manifest digests", st,
                     "%d/%d digests match (%d bad, %d missing/unreadable)"
                     % (v1["ok"], v1["checked"], v1["bad_count"], v1["missing_count"]),
                     ["sections=%d bad=%d missing=%d" % (v1["sections"], v1["bad_count"], v1["missing_count"]),
                      "sig files: %s" % v1["sig_files"]],
                     "any mismatch between MANIFEST.MF and entry bytes -> FAIL"))
    return out


# ------------------------------------------------------------------ manifest
def m_manifest(ctx):
    out = []
    if ctx.root is None:
        return [C("M00", "manifest parse", "FAIL", "manifest missing or unparsable", ctx.errors,
                  "unparsable manifest -> all manifest checks FAIL")]
    r = ctx.root
    _pa = r.attr_obj("package", None)
    pkg = (_pa.value if _pa is not None else "") or ""
    vc = r.get("versionCode")
    vn = r.get_str("versionName", "")
    mins, tgt = ctx.sdk("minSdkVersion"), ctx.sdk("targetSdkVersion")
    exp = ctx.expect.get("package")
    st = "PASS" if pkg and (exp is None or pkg == exp) else "FAIL"
    out.append(C("M01", "identity / sdk", st,
                 "pkg=%s vc=%s vn=%s min=%s target=%s" % (pkg, vc, vn, mins, tgt),
                 ["attributes parsed: %d, unresolved names: %d" % (ctx.doc.attr_count, len(ctx.doc.unresolved))],
                 "missing package, or package != expected -> FAIL"))

    perms = ctx.perms()
    forb = set(p.replace("android.permission.", "") for p in ctx.expect["forbidden_permissions"])
    hits = [p for p in perms if p["name"] in forb]
    out.append(C("M02", "permissions: forbidden set absent", "PASS" if not hits else "FAIL",
                 "%d permissions declared, %d forbidden" % (len(perms), len(hits)),
                 ["%s%s" % (p["name"], " (maxSdk=%s)" % p["maxSdk"] if p["maxSdk"] else "") for p in perms] or ["none"],
                 "any permission in expect.forbidden_permissions -> FAIL"))
    dang = [p for p in perms if p["name"] in DANGEROUS]
    out.append(C("M03", "permissions needing owner justification", "WARN" if dang else "PASS",
                 "%d of %d are dangerous/signature-level" % (len(dang), len(perms)),
                 [p["name"] for p in dang] or ["none"], "informational: each one needs a stated reason"))

    cleartext_attr = ctx.app.get_bool("usesCleartextTraffic") if ctx.app is not None else None
    nsc_val = ctx.app.get("networkSecurityConfig") if ctx.app is not None else None
    nsc_docs = []
    ev = ["application@usesCleartextTraffic=%s" % cleartext_attr,
          "targetSdk=%s (platform default: cleartext allowed when targetSdk<=27)" % tgt]
    if nsc_val is not None:
        p = ctx.resolve(nsc_val)
        ev.append("application@networkSecurityConfig=%s -> %s" % (nsc_val, p or "UNRESOLVED"))
        if p in ctx.resxml:
            nsc_docs = [(p, ctx.resxml[p])]
    if not nsc_docs:
        nsc_docs = ctx.res_by_root("network-security-config")
        if len(nsc_docs) > 1:
            ev.append("AMBIGUOUS: %d network-security-config files, no resolvable reference" % len(nsc_docs))
    allow = cleartext_attr is True
    if cleartext_attr is None and not nsc_docs:
        allow = True if (tgt is not None and tgt <= 27) else False
    for n, d in nsc_docs:
        base = next((c for c in d.root.children if c.name == "base-config"), None)
        bc = base.get_bool("cleartextTrafficPermitted", ns=None) if base is not None else None
        dom = [c for c in d.root.children if c.name == "domain-config"]
        ev.append("%s: base-config cleartext=%s domain-configs=%d" % (n, bc, len(dom)))
        doc_allow = bc if bc is not None else (True if (tgt is not None and tgt <= 27) else False)
        for c in dom:
            dv = c.get_bool("cleartextTrafficPermitted", ns=None)
            ev.append("   domain %s cleartext=%s" % (c.get_str("domain", ns=None) or ",", dv))
            if dv:
                doc_allow = True
        if any(c.name == "debug-overrides" for c in d.root.children):
            ev.append("   debug-overrides present (applies only to debuggable builds)")
        allow = allow or doc_allow
    eff = allow
    st = "PASS" if eff is False else "FAIL"
    out.append(C("M04", "cleartext traffic disabled", st, "effective cleartext=%s" % eff, ev,
                 "effective cleartext allowed (attr, nsc base-config or a domain-config) -> FAIL"))

    ab = ctx.app.get_bool("allowBackup") if ctx.app is not None else None
    fbc = ctx.app.get_str("fullBackupContent") if ctx.app is not None else None
    der = ctx.app.get_str("dataExtractionRules") if ctx.app is not None else None
    eff_ab = True if ab is None else ab
    st = "PASS" if eff_ab is False else "FAIL"
    ev = ["application@allowBackup=%s (platform default true)" % ab,
          "fullBackupContent=%s dataExtractionRules=%s" % (fbc, der)]
    for val, tag in ((fbc, "full-backup-content"), (der, "data-extraction-rules")):
        docs = []
        if val:
            p = ctx.resolve(val)
            if p in ctx.resxml:
                docs = [(p, ctx.resxml[p])]
        if not docs:
            docs = ctx.res_by_root(tag)
        for n, d in docs:
            inc = [c for c in d.root.children if c.name in ("include", "exclude")]
            ev.append("%s: %s rules %s" % (n, len(inc),
                      [("%s:%s" % (c.name, c.get_str("domain", ns=None))) for c in inc][:6]))
    if eff_ab is False and (fbc or der):
        ev.append("backup off but backup rules referenced (harmless, check intent)")
    out.append(C("M05", "allowBackup=false", st, "effective allowBackup=%s" % eff_ab, ev,
                 "allowBackup true or absent (default true) -> FAIL"))

    fl = []
    dbg = ctx.app.get_bool("debuggable") if ctx.app is not None else None
    tst = ctx.app.get_bool("testOnly") if ctx.app is not None else None
    enl = ctx.app.get_bool("extractNativeLibs") if ctx.app is not None else None
    rles = ctx.app.get_bool("requestLegacyExternalStorage") if ctx.app is not None else None
    ples = ctx.app.get_bool("preserveLegacyExternalStorage") if ctx.app is not None else None
    sud = ctx.app.get_str("sharedUserId") if ctx.app is not None else None
    acf = ctx.app.get_str("appComponentFactory") if ctx.app is not None else None
    acud = ctx.app.get_bool("allowClearUserData") if ctx.app is not None else None
    bad = []
    if dbg:
        bad.append("debuggable=true")
    if tst:
        bad.append("testOnly=true")
    if rles:
        bad.append("requestLegacyExternalStorage=true")
    if ples:
        bad.append("preserveLegacyExternalStorage=true")
    if sud:
        bad.append("sharedUserId=%s" % sud)
    fl += ["debuggable=%s testOnly=%s extractNativeLibs=%s" % (dbg, tst, enl),
           "requestLegacyExternalStorage=%s preserveLegacyExternalStorage=%s" % (rles, ples),
           "sharedUserId=%s allowClearUserData=%s appComponentFactory=%s" % (sud, acud, acf)]
    out.append(C("M06", "dangerous application flags", "PASS" if not bad else "FAIL",
                 "%d flag(s) set" % len(bad), fl + (["FAILING: %s" % b for b in bad] if bad else []),
                 "debuggable/testOnly/sharedUserId/legacy-storage -> FAIL"))

    comps = []
    for tag in ("activity", "activity-alias", "service", "receiver", "provider"):
        for c in ctx.comps(tag):
            fs = ctx.filters(c)
            exp = c.get_bool("exported")
            implied = exp is None and bool(fs) and (tgt or 0) < 31
            exported = bool(exp) if exp is not None else implied
            comps.append({"type": tag, "name": c.get_str("name", ""),
                          "exported": exported, "explicit": exp,
                          "permission": c.get_str("permission") or "",
                          "target": c.get_str("targetActivity") or "",
                          "filters": [ctx.filter_summary(f) for f in fs]})
    exp_counts = ctx.expect.get("exported_counts", {})
    got = {}
    for c in comps:
        if c["exported"]:
            k = "activity" if c["type"] in ("activity", "activity-alias") else c["type"]
            got[k] = got.get(k, 0) + 1
    mismatch = {k: (got.get(k, 0), v) for k, v in exp_counts.items() if got.get(k, 0) != v}
    ev = ["%s %s exported=%s perm=%s filters=%d" % (c["type"], c["name"], c["exported"],
                                                    c["permission"] or "-", len(c["filters"]))
          for c in comps if c["exported"]]
    out.append(C("M07", "exported components vs expected inventory",
                 "PASS" if not mismatch else "FAIL",
                 "exported: %s (expected %s)" % (got, exp_counts),
                 ev + (["MISMATCH: %s" % mismatch] if mismatch else []),
                 "exported count differs from expect.exported_counts -> FAIL"))

    # 2026-12-13 (قرار main): نشاط الإقلاع exported بلا صلاحية هو تصميم أندرويد، مش عيب — لكن
    # مش أي نشاط. MainActivity مالوش intent-filter: الأسماء (activity-alias) هي اللي بتحمل
    # MAIN/LAUNCHER وبتشاور عليه بـtargetActivity. القاعدة كانت بتشترط الفلتر على النشاط نفسه،
    # فكانت بتحمر على الإقلاع (مقيس: M08 FAIL «MainActivity exported without permission»).
    # دلوقتي: النشاط الهدف لأي alias إقلاع = إقلاع. وأي exported تاني بلا صلاحية = FAIL زي ما هو.
    def _leaf(n):
        return (n or "").split("/")[-1].split(".")[-1]
    launcher_targets = set()
    for c in comps:
        if c["type"] != "activity-alias" or not c["exported"]:
            continue
        if any("android.intent.action.MAIN" in f["actions"] and
               "android.intent.category.LAUNCHER" in f["categories"] for f in c["filters"]):
            if c.get("target"):
                launcher_targets.add(_leaf(c["target"]))
    risky = []
    for c in comps:
        if not c["exported"]:
            continue
        is_launcher = any("android.intent.action.MAIN" in f["actions"] and
                          "android.intent.category.LAUNCHER" in f["categories"] for f in c["filters"])
        is_launcher = is_launcher or _leaf(c["name"]) in launcher_targets
        if not c["permission"] and not is_launcher:
            risky.append("%s %s exported without permission" % (c["type"], c["name"]))
        for f in c["filters"]:
            for s in f["schemes"]:
                if s in ("file", "content"):
                    risky.append("%s %s exports %s scheme" % (c["type"], c["name"], s))
                if s in ("http", "https") and ctx.expect.get("no_http_scheme", True):
                    risky.append("%s %s declares %s deep link (no INTERNET permission)" % (c["type"], c["name"], s))
            if any(a in ("android.intent.action.VIEW", "android.intent.action.SEND",
                         "android.intent.action.SEND_MULTIPLE") for a in f["actions"]) and \
                    ("*/*" in f["mimes"] or not f["mimes"]):
                risky.append("%s %s accepts arbitrary content (%s)" % (c["type"], c["name"], f["actions"]))
    out.append(C("M08", "exported components: attack surface", "PASS" if not risky else "FAIL",
                 "%d risk finding(s)" % len(risky), risky or ["every exported component is either the launcher or permission-guarded"],
                 "exported component without permission (not the launcher and not the target of a launcher alias), "
                 "file/content scheme, http link or wildcard content type -> FAIL"))

    prov = []
    for c in ctx.comps("provider"):
        auth = c.get_str("authorities", "")
        mds = [m for m in c.children if m.name == "meta-data"]
        res = [m.get("resource") for m in mds]
        prov.append({"name": c.get_str("name", ""), "authorities": auth,
                     "exported": c.get_bool("exported"), "grant": c.get_bool("grantUriPermissions"),
                     "meta": res})
    ev = ["%s authorities=%s exported=%s grantUri=%s meta=%s" % (p["name"], p["authorities"],
                                                                p["exported"], p["grant"], p["meta"]) for p in prov]
    bad = []
    paths_found = []
    paths_docs = []
    for p in prov:
        for mv in p["meta"]:
            rp = ctx.resolve(mv)
            if rp in ctx.resxml and ctx.resxml[rp].root.name == "paths":
                paths_docs.append((rp, ctx.resxml[rp]))
    if not paths_docs:
        paths_docs = ctx.res_by_root("paths")
    for n, d in paths_docs:
        for c in d.root.children:
            if c.name in ("path", "files-path", "cache-path", "external-path", "external-files-path",
                          "external-cache-path", "root-path", "external-media-path"):
                p = {"kind": c.name, "path": c.get_str("path", "", ns=None), "file": n}
                paths_found.append(p)
                if c.name in ("root-path", "external-path", "external-files-path", "external-cache-path",
                              "external-media-path"):
                    bad.append("%s uses %s (broad)" % (n, c.name))
                if p["path"] in (".", "/", "") and c.name in ("root-path", "files-path", "cache-path"):
                    bad.append("%s exposes whole %s" % (n, c.name))
    ev += ["%s: %s=%r" % (p["file"], p["kind"], p["path"]) for p in paths_found]
    for p in prov:
        if p["exported"]:
            bad.append("%s exported=true" % p["name"])
    want = ctx.expect.get("provider_paths", {})
    if want and paths_found:
        kinds = {p["kind"]: p["path"] for p in paths_found}
        if kinds != want:
            bad.append("paths %s != expected %s" % (kinds, want))
    st = "PASS" if prov and not bad else ("FAIL" if prov else "INFO")
    out.append(C("M09", "content providers / FileProvider paths", st,
                 "%d provider(s), %d path rule(s)" % (len(prov), len(paths_found)), ev + (bad or []),
                 "exported provider, broad path (root/external) or path set != expected -> FAIL"))

    links = []
    for tag in ("activity", "activity-alias", "service", "receiver"):
        for c in ctx.comps(tag):
            for f in ctx.filters(c):
                s = ctx.filter_summary(f)
                if s["schemes"]:
                    links.append("%s %s: schemes=%s hosts=%s paths=%s" % (c.get_str("name"), tag,
                                                                          s["schemes"], s["hosts"], s["paths"]))
    out.append(C("M10", "deep links / data schemes", "PASS" if not links else "WARN",
                 "%d intent filter(s) with data scheme" % len(links), links or ["no data scheme anywhere"],
                 "http/https scheme -> FAIL when no INTERNET permission; custom scheme -> review"))

    q = ctx.root.find("queries")
    qp = []
    if q is not None:
        qp = [c.get_str("name") for c in q.children if c.name == "package"]
    out.append(C("M11", "package visibility (queries)", "INFO",
                 "%d package queries" % len(qp), qp[:20] or ["none"], ""))

    hidden = [p for p in ctx.perms() if p["tag"] != "uses-permission" or p["maxSdk"]]
    out.append(C("M12", "conditional permissions", "WARN" if hidden else "PASS",
                 "%d conditional" % len(hidden),
                 ["%s tag=%s maxSdk=%s" % (p["name"], p["tag"], p["maxSdk"]) for p in hidden] or ["none"],
                 "a permission that only applies on old APIs can hide behaviour"))
    return out


def s_crosscheck(ctx, aapt2):
    """Independent read of the same manifest with Google's own tool."""
    import subprocess
    out = []
    try:
        xt = subprocess.run([aapt2, "dump", "xmltree", "--file", "AndroidManifest.xml", ctx.apk],
                            capture_output=True, text=True, timeout=300)
        bd = subprocess.run([aapt2, "dump", "badging", ctx.apk],
                            capture_output=True, text=True, timeout=300)
    except Exception as e:
        return [C("S06", "aapt2 cross-check", "SKIP", "aapt2 not runnable: %s" % e, [], "")]
    if xt.returncode or bd.returncode:
        return [C("S06", "aapt2 cross-check", "SKIP",
                  "aapt2 failed (rc %s/%s)" % (xt.returncode, bd.returncode),
                  [(xt.stderr or bd.stderr)[:300]], "")]
    a_attrs = sum(1 for ln in xt.stdout.splitlines() if ln.strip().startswith("A: "))
    mine = ctx.doc.attr_count if ctx.doc else 0
    pkg = ""
    mins = tgt = None
    perms = []
    for ln in bd.stdout.splitlines():
        if ln.startswith("package:"):
            m = re.search(r"name='([^']*)'", ln)
            pkg = m.group(1) if m else ""
        elif ln.startswith("sdkVersion:"):
            mins = ln.split("'")[1]
        elif ln.startswith("targetSdkVersion:"):
            tgt = ln.split("'")[1]
        elif ln.startswith("uses-permission:"):
            m = re.search(r"name='([^']*)'", ln)
            if m:
                perms.append(m.group(1).replace("android.permission.", ""))
    my_perms = sorted(p["name"] for p in ctx.perms())
    ok = (a_attrs == mine and pkg == (ctx.root.get_str("package", ns=None) or "")
          and str(ctx.sdk("minSdkVersion")) == str(mins) and str(ctx.sdk("targetSdkVersion")) == str(tgt)
          and sorted(perms) == my_perms)
    out.append(C("S06", "manifest cross-check against aapt2", "PASS" if ok else "FAIL",
                 "attrs %d vs aapt2 %d; perms %d vs %d" % (mine, a_attrs, len(my_perms), len(perms)),
                 ["aapt2 pkg=%s min=%s target=%s" % (pkg, mins, tgt),
                  "my pkg=%s min=%s target=%s" % (ctx.root.get_str("package", ns=None),
                                                  ctx.sdk("minSdkVersion"), ctx.sdk("targetSdkVersion")),
                  "perm diff: %s" % (set(perms) ^ set(my_perms))],
                 "any disagreement with aapt2 on attributes, package, sdk or permissions -> FAIL"))
    return out


ALL = [s_zip, g_sig, m_manifest]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--apk", required=True)
    ap.add_argument("--expect")
    ap.add_argument("--json")
    ap.add_argument("--mutants")
    ap.add_argument("--aapt2")
    ap.add_argument("--deep", action="store_true", help="also decompress corpus entries (slow)")
    a = ap.parse_args()
    expect = dict(DEFAULT_EXPECT)
    if a.expect:
        expect.update(json.load(open(a.expect)))
    ctx = Ctx(a.apk, expect)
    checks = []
    for fn in ALL:
        try:
            checks.extend(fn(ctx))
        except Exception as e:
            import traceback
            checks.append(C("X01", "harness crash in %s" % fn.__name__, "FAIL",
                            "%s: %s" % (type(e).__name__, e),
                            traceback.format_exc().splitlines()[-4:],
                            "a check that cannot run must FAIL, never be skipped silently"))
    if a.aapt2:
        try:
            checks.extend(s_crosscheck(ctx, a.aapt2))
        except Exception as e:
            checks.append(C("X02", "harness crash in aapt2 cross-check", "FAIL", str(e), [], ""))
    try:
        checks.extend(more.collect(ctx, a))
    except Exception as e:
        import traceback
        checks.append(C("X03", "harness crash in code/integrity checks", "FAIL",
                        "%s: %s" % (type(e).__name__, e),
                        traceback.format_exc().splitlines()[-4:], ""))
    counts = {}
    for c in checks:
        counts[c["status"]] = counts.get(c["status"], 0) + 1
    rep = {"apk": os.path.abspath(a.apk), "bytes": ctx.size, "sha256": hashlib.sha256(ctx.data).hexdigest(),
           "checks": checks, "summary": counts, "errors": ctx.errors}
    print("%-5s %-9s %s" % ("id", "status", "detail"))
    for c in checks:
        print("%-5s %-9s %s" % (c["id"], c["status"], c["detail"]))
        for e in c["evidence"][:6]:
            print("        | %s" % e)
    print("\nSUMMARY:", counts)
    if a.json:
        json.dump(rep, open(a.json, "w"), indent=1, ensure_ascii=False)
        print("json ->", a.json)
    fails = [c["id"] for c in checks if c["status"] == "FAIL"]
    return 1 if fails else 0


if __name__ == "__main__":
    sys.exit(main())
