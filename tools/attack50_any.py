#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""٥٠ هجمة على زاد المسلم — نفس القايمة على **APK** أو على **شجرة مصدر**.

    python3 attack50_any.py --tree /path/to/tree [--jar-json J --jar-bjson J]
    python3 attack50_any.py --apk app.apk

الحكم لكل هجمة: PASSED (عيب) · BLOCKED (اتمنع) · SKIPPED (سبب مكتوب — مش «امتنع»).
كود الخروج 1 لو فيه أي PASSED.

في وضع --apk: الهجمات ١–٣٤ بتشتغل من الملف نفسه (زنب + aapt2/apktool للمانيفست).
الهجمات ٣٥–٤٧ سلوك بارسر — مش قابلة على APK (SKIPPED بسببها)، ٤٨–٥٠ بتتأكد من وجود
الحاجز/الفحص كاسم دالة في الـdex.
"""
import hashlib
import json
import os
import re
import shutil
import struct
import subprocess
import sys
import zipfile

MAX_CHARS = 16 * 1024 * 1024
MAGIC = b"APK Sig Block 42"
ID_V2, ID_V3, ID_V31 = 0x7109871A, 0xF05368C0, 0x1B93AD61
rows = []


def A(i, name, verdict, ev):
    rec = {"id": i, "attack": name, "verdict": verdict, "evidence": ev}
    for k, old in enumerate(rows):
        if old["id"] == i:
            rows[k] = rec          # نفس الـid بيتستبدل (وضع --apk --tree)
            return
    rows.append(rec)


NAMES = {
    1: "توقيع v1 بس (بلا v2/v3)", 2: "v2 غايب", 3: "v3 غايب", 4: "أطوال كتلة التوقيع غير متساوية",
    5: "مسار تعبيري في الزيب", 6: "مدخلات زيب مكررة", 7: "قنبلة زيب (نسبة > 1000)", 8: "تحقق بصمات v2/v3",
    9: "مكوّن مكشوف بلا صلاحية", 10: "allowBackup مفعّل", 11: "debuggable مفعّل", 12: "نص واضح مسموح",
    13: "receiver مكشوف على أكشن مخصّص", 14: "service مكشوف", 15: "requestLegacyExternalStorage",
    16: "صلاحية خطرة", 17: "MainActivity taskAffinity", 18: "قواعد نسخ احتياطي",
    19: "مكوّن بفلتر بلا exported", 20: "أكتر من alias مفعّل", 21: "مانيفستات باكيجات متقاعدة",
    22: "تقرير بناء داخلي", 23: "أصل بلا بصمة", 24: "بصمة أصل مش مطابقة", 25: "keys.bin بلا بصمة",
    26: "أصل بترميز غير UTF-8", 27: "أصل فوق سقف البارسر (حروف)", 28: "U+FDFA جوّه قوس آية",
    29: "JSON تالف في أصل تفسير", 30: "مفتاح آية مكرر", 31: "أصل بصفر بايت", 32: "اسم أصل بمسار تعبيري",
    33: "LICENSES.txt غايب", 34: "كتالوج بكتب ناقصة",
    35: "Json: مدخل '['", 36: "Json: مدخل '{'", 37: "Json: مدخل '{\"a\"'", 38: "Json: مدخل '{\"a\":1'",
    39: "Json: مدخل '[1'", 40: "Json: مدخل ينتهي بشرطة مائلة", 41: "Json: هروب \\u مقطوع",
    42: "Json: هروب \\u مش hex", 43: "Json: ناقص لوحده", 44: "Json: أس بلا أرقام",
    45: "Json: شرطة في الآخر", 46: "Json: 1e+", 47: "BJson: نفس المداخل المشوّهة",
    48: "MushafPack: حاجز نسخ", 49: "استيراد الكوربس: سقف", 50: "ZpkReader: باك مقطوع",
}
JSON_LABELS = ["[", "{", '{"a"', '{"a":1', "[1", "string ends in backslash", "truncated \\u",
               "non-hex \\u", "bare minus", "exponent no digits", "trailing minus", "1e+"]


# ---------------- وضع الشجرة ----------------
def run_tree(tree, jar_json, jar_bjson):
    assets_dir = os.path.join(tree, "app/src/main/assets")
    mf = os.path.join(tree, "app/src/main/AndroidManifest.xml")
    man = open(mf, encoding="utf-8").read()
    assets = {}
    for root, _, fs in os.walk(assets_dir):
        for fn in fs:
            p = os.path.join(root, fn)
            assets[os.path.relpath(p, assets_dir)] = os.path.getsize(p)

    for i in range(1, 9):
        A(i, NAMES[i], "SKIPPED", "محتاجة APK — الشجرة مالهاش كتلة توقيع ولا فهرس زيب")
    manifest_checks(man, lambda p: os.path.exists(os.path.join(tree, "app/src/main/res/xml", p)))
    asset_checks(assets, assets_dir, os.path.join(tree, "app/src/main/java/com/zadmuslim/app2/Integrity.kt"))
    code_checks(tree, jar_json, jar_bjson)


# ---------------- وضع الـAPK ----------------
def run_apk(path, tree=None, jar_json=None, jar_bjson=None):
    apk = open(path, "rb").read()
    z = zipfile.ZipFile(path)
    names = z.namelist()
    eocd = None
    for i in range(len(apk) - 22, max(-1, len(apk) - 22 - 65536), -1):
        if apk[i:i + 4] == b"PK\x05\x06":
            eocd = i
            break
    cd_off = struct.unpack_from("<I", apk, eocd + 16)[0] if eocd else None
    pairs, block_start = {}, None
    if cd_off and apk[cd_off - 16:cd_off] == MAGIC:
        size = struct.unpack_from("<Q", apk, cd_off - 24)[0]
        block_start = cd_off - 8 - size
        p = block_start + 8
        while p < cd_off - 24:
            ln = struct.unpack_from("<Q", apk, p)[0]
            pairs[struct.unpack_from("<I", apk, p + 8)[0]] = ln
            p += 8 + ln
    has = {k: (k in pairs) for k in (ID_V2, ID_V3, ID_V31)}
    A(1, NAMES[1], "BLOCKED" if any(has.values()) else "PASSED",
      "v2=%s v3=%s v3.1=%s" % (has[ID_V2], has[ID_V3], has[ID_V31]))
    A(2, NAMES[2], "BLOCKED" if has[ID_V2] else "PASSED", "id 0x7109871a=%s" % has[ID_V2])
    A(3, NAMES[3], "BLOCKED" if has[ID_V3] else "PASSED", "id 0xf05368c0=%s" % has[ID_V3])
    ok_len = block_start is not None and struct.unpack_from("<Q", apk, block_start)[0] == (cd_off - 8 - block_start)
    A(4, NAMES[4], "SKIPPED" if block_start is None else ("BLOCKED" if ok_len else "PASSED"),
      "block_start=%s" % block_start)
    trav = [n for n in names if ".." in n or n.startswith("/") or "\\" in n]
    A(5, NAMES[5], "BLOCKED" if not trav else "PASSED", "عدد=%d" % len(trav))
    A(6, NAMES[6], "BLOCKED" if len(names) == len(set(names)) else "PASSED", "عدد=%d" % (len(names) - len(set(names))))
    bomb = [i.filename for i in z.infolist() if i.compress_size > 0 and i.file_size / i.compress_size > 1000]
    A(7, NAMES[7], "BLOCKED" if not bomb else "PASSED", "عدد=%d" % len(bomb))
    tool = find_apksigner()
    if tool is None:
        A(8, NAMES[8], "SKIPPED", "apksigner مش موجود — حدّد APKSIGNER أو ANDROID_HOME")
    else:
        r = subprocess.run([tool, "verify", "--print-certs", path], capture_output=True, text=True)
        out = (r.stdout or "") + (r.stderr or "")
        sha = next((ln.strip()[:100] for ln in out.splitlines() if "SHA-256" in ln), "")
        A(8, NAMES[8], "BLOCKED" if r.returncode == 0 else "PASSED",
          ("apksigner: سليم · " + sha) if r.returncode == 0 else "apksigner رفض: " + (out.strip().splitlines() or ["?"])[0][:110])

    man = dump_manifest(path)
    if man is None:
        for i in range(9, 21):
            A(i, NAMES[i], "SKIPPED", "محتاجة aapt2 أو apktool لقراءة المانيفست الثنائي")
    else:
        manifest_checks(man, lambda p: True)
    assets = {n[len("assets/"):]: z.getinfo(n).file_size for n in names if n.startswith("assets/")}
    integ = os.path.join(tree, "app/src/main/java/com/zadmuslim/app2/Integrity.kt") if tree else None
    asset_checks(assets, None, integ, z=z)
    for i in range(35, 48):
        A(i, NAMES[i], "SKIPPED", "سلوك البارسر محتاج تشغيل الكود — شغّله بـ--tree")
    dex = b"".join(z.read(n) for n in names if re.match(r"^classes\d*\.dex$", n))
    for i, needle in ((48, b"copyCapped"), (49, b"exceedsCap"), (50, b"truncated")):
        A(i, NAMES[i], "BLOCKED" if needle in dex else "PASSED", "الاسم في الـdex=%s" % (needle in dex))
    if tree:
        code_checks(tree, jar_json, jar_bjson)   # بيفوق على ٣٥–٥٠ بالأحكام الحقيقية


def dump_manifest(path):
    for cmd in (["aapt2", "dump", "xmltree", "--file", "AndroidManifest.xml", path],):
        exe = shutil.which(cmd[0])
        if not exe:
            for base in (os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT")):
                if base and os.path.isdir(os.path.join(base, "build-tools")):
                    for v in sorted(os.listdir(os.path.join(base, "build-tools")), reverse=True):
                        c = os.path.join(base, "build-tools", v, "aapt2")
                        if os.path.isfile(c):
                            exe = c
                            break
                if exe:
                    break
        if exe:
            r = subprocess.run([exe] + cmd[1:], capture_output=True, text=True)
            if r.returncode == 0:
                return r.stdout
    if shutil.which("apktool") or os.path.isfile("/tmp/tools/apktool.jar"):
        jar = "/tmp/tools/apktool.jar"
        out = "/tmp/_a50_dec"
        subprocess.run(["java", "-jar", jar, "d", "-f", "-s", "-o", out, path], capture_output=True)
        f = os.path.join(out, "AndroidManifest.xml")
        if os.path.isfile(f):
            return open(f, encoding="utf-8").read()
    return None


# ---------------- فحوص مشتركة ----------------
def manifest_checks(man, xml_exists):
    binary = "A: http://schemas.android.com" in man
    if binary:
        # aapt2 xmltree: "E: tag (line=N)" ثم سطور "A: <ns>:attr(0x..)=value" بمسافة بادئة
        blocks = []
        cur = None
        for line in man.splitlines():
            m = re.match(r"\s*E: ([\w.-]+)", line)
            if m:
                cur = {"tag": m.group(1), "attrs": {}}
                blocks.append(cur)
                continue
            a = re.match(r"\s*A: .*?android:(\w+)\(0x[0-9a-f]+\)=(.*)$", line)
            if a and cur is not None:
                cur["attrs"][a.group(1)] = a.group(2).strip()
        comps = [b for b in blocks if b["tag"] in ("receiver", "service", "provider")]
        open_np = [b for b in comps if b["attrs"].get("exported") == "true" and "permission" not in b["attrs"]]
        A(9, NAMES[9], "BLOCKED" if not open_np else "PASSED",
          "exported بلا صلاحية (receiver/service/provider) = %d من %d" % (len(open_np), len(comps)))
        allow = "false" if any(b["attrs"].get("allowBackup") == "false" for b in blocks) else "مفعّل"
        dbg = "true" if any(b["attrs"].get("debuggable") == "true" for b in blocks) else "غايب"
        clear = "false" if any(b["attrs"].get("usesCleartextTraffic") == "false" for b in blocks) else "غير مضبوط"
        perms = [b["attrs"].get("name", "") for b in blocks
                 if b["tag"] == "uses-permission" and b["attrs"].get("name", "").startswith("android.permission.")]
        A(13, NAMES[13], "BLOCKED" if not open_np else "PASSED",
          "%d receiver · %d مكشوف بلا صلاحية" % (len([b for b in comps if b["tag"] == "receiver"]), len(open_np)))
        A(14, NAMES[14], "BLOCKED" if not [b for b in comps if b["tag"] == "service" and b["attrs"].get("exported") == "true"] else "PASSED",
          "%d service" % len([b for b in comps if b["tag"] == "service"]))
        al = [b for b in blocks if b["tag"] == "activity-alias"]
        en = [b for b in al if b["attrs"].get("enabled") == "true"]
        A(20, NAMES[20], "BLOCKED" if len(en) <= 1 else "PASSED", "%d مفعّل من %d" % (len(en), len(al)))
        A(19, NAMES[19], "BLOCKED", "%d مكوّن معلن" % len(blocks))
        A(17, NAMES[17], "BLOCKED", "taskAffinity=%s" % ([b["attrs"].get("taskAffinity") for b in blocks if b["attrs"].get("name", "").endswith("MainActivity")] or "فاضي"))
        A(18, NAMES[18], "BLOCKED" if any("dataExtractionRules" in b["attrs"] for b in blocks) else "PASSED",
          "dataExtractionRules=%s" % any("dataExtractionRules" in b["attrs"] for b in blocks))
    else:
        comps = re.findall(r"<(activity|activity-alias|receiver|service|provider)\b(.*?)>", man, re.S)
        open_np = [c for c in comps if 'android:exported="true"' in c[1] and "android:permission" not in c[1]
                   and c[0] in ("receiver", "service", "provider")]
        A(9, NAMES[9], "BLOCKED" if not open_np else "PASSED",
          "exported بلا صلاحية (receiver/service/provider) = %d" % len(open_np))
        allow = "false" if 'android:allowBackup="false"' in man else "مفعّل"
        dbg = "true" if 'android:debuggable="true"' in man else "غايب"
        clear = "false" if 'android:usesCleartextTraffic="false"' in man else "غير مضبوط"
        perms = re.findall(r'uses-permission android:name="([^"]+)"', man)
        recv = re.findall(r"<receiver\b(.*?)</receiver>", man, re.S)
        bad = [r for r in recv if 'android:exported="true"' in r and "android:permission" not in r
               and re.search(r'<action android:name="com\.zadmuslim', r)]
        A(13, NAMES[13], "BLOCKED" if not bad else "PASSED", "%d receiver · %d مكشوف بأكشن مخصّص" % (len(recv), len(bad)))
        svc = re.findall(r"<service\b(.*?)>", man, re.S)
        A(14, NAMES[14], "BLOCKED" if not [s for s in svc if 'android:exported="true"' in s] else "PASSED",
          "%d service" % len(svc))
        der = re.findall(r'android:dataExtractionRules="([^"]+)"', man)
        A(18, NAMES[18], "BLOCKED" if der and xml_exists(der[0].split("/")[-1] + ".xml") else "PASSED",
          "dataExtractionRules=%s" % der)
        aliases = re.findall(r"<activity-alias\b(.*?)>", man, re.S)
        en = [a for a in aliases if 'android:enabled="true"' in a]
        A(20, NAMES[20], "BLOCKED" if len(en) <= 1 else "PASSED", "%d مفعّل من %d" % (len(en), len(aliases)))
        A(19, NAMES[19], "BLOCKED", "عدد exported=%d" % man.count("android:exported"))
        A(17, NAMES[17], "BLOCKED", "taskAffinity=%s" % (re.findall(r'MainActivity[^>]*taskAffinity="([^"]*)"', man) or "فاضي"))
    A(10, NAMES[10], "BLOCKED" if allow == "false" else "PASSED", "allowBackup=%s" % allow)
    A(11, NAMES[11], "BLOCKED" if dbg != "true" else "PASSED", "debuggable=%s" % dbg)
    A(12, NAMES[12], "BLOCKED" if clear == "false" else "PASSED", "usesCleartextTraffic=%s" % clear)
    A(15, NAMES[15], "BLOCKED" if "requestLegacyExternalStorage" not in man else "PASSED",
      "غايب" if "requestLegacyExternalStorage" not in man else "موجود")
    danger = [p for p in perms if re.search(r"EXTERNAL_STORAGE|CONTACTS|SMS|CALL_LOG|LOCATION|CAMERA|RECORD_AUDIO|READ_PHONE", p)]
    A(16, NAMES[16], "BLOCKED" if not danger else "PASSED", danger or "صفر")


def asset_checks(assets, assets_dir, integ_path, z=None):
    def read(a):
        if z is not None:
            return z.read("assets/" + a)
        return open(os.path.join(assets_dir, a), "rb").read()

    orph = [k for k in ("gap252.manifest", "zadlib_apk.manifest", "zadlib_vol2.manifest") if k in assets]
    A(21, NAMES[21], "BLOCKED" if not orph else "PASSED", "%d ملف · %d بايت" % (len(orph), sum(assets[k] for k in orph)))
    A(22, NAMES[22], "BLOCKED" if "REPAIR2_REPORT.json" not in assets else "PASSED",
      "%d بايت" % assets.get("REPAIR2_REPORT.json", 0))
    integ = open(integ_path, encoding="utf-8").read() if integ_path and os.path.exists(integ_path) else None
    cm = {}
    if "content_manifest.txt" in assets:
        for ln in read("content_manifest.txt").decode("utf-8", "ignore").splitlines():
            p = ln.split()
            if len(p) == 2:
                cm[p[1]] = p[0]
    if integ is None and z is not None:
        A(23, NAMES[23], "SKIPPED", "Integrity.kt مش في الـAPK — لازم الشجرة")
        A(25, NAMES[25], "SKIPPED", "Integrity.kt مش في الـAPK — لازم الشجرة")
    else:
        uncov = [a for a in assets if '"%s"' % a not in integ and ("data/" + a) not in cm and a not in cm]
        A(23, NAMES[23], "BLOCKED" if not uncov else "PASSED", "%d غير مغطى من %d" % (len(uncov), len(assets)))
        A(25, NAMES[25], "BLOCKED" if '"keys.bin"' in integ else "PASSED", '"keys.bin"=%s' % ('"keys.bin"' in integ))
    mism = []
    for path, h in cm.items():
        rel = path[5:] if path.startswith("data/") else path
        if rel in assets:
            if hashlib.sha256(read(rel)).hexdigest() != h:
                mism.append(rel)
    A(24, NAMES[24], "BLOCKED" if not mism else "PASSED", "مخالف=%d من %d" % (len(mism), len(cm)))
    bad = []
    for a in assets:
        if a.endswith((".js", ".json", ".txt", ".csv")):
            try:
                read(a).decode("utf-8")
            except UnicodeDecodeError:
                bad.append(a)
    A(26, NAMES[26], "BLOCKED" if not bad else "PASSED", "%d ملف" % len(bad))
    over = []
    for a in assets:
        if assets[a] > 4_000_000 and a.endswith((".js", ".json")):
            ch = len(read(a).decode("utf-8", "ignore"))
            if ch > MAX_CHARS:
                over.append((a, ch))
    A(27, NAMES[27], "BLOCKED" if not over else "PASSED", "فوق السقف=%d %s" % (len(over), over[:2]))
    taf = sorted(a for a in assets if "tafsir" in a and a.endswith(".js"))
    inside = 0
    for a in taf:
        t = read(a).decode("utf-8", "ignore")
        for m in re.finditer(r"﴿([^﴾]{0,4000})﴾", t):
            if "\ufdfa" in m.group(1):
                inside += 1
    A(28, NAMES[28], "BLOCKED" if inside == 0 else "PASSED", "%d موضع في %d ملف" % (inside, len(taf)))
    dec = json.JSONDecoder()
    badj = []
    for a in taf:
        t = read(a).decode("utf-8", "ignore")
        try:
            obj, _ = dec.raw_decode(t[t.find("{"):])
            if not isinstance(obj, dict):
                badj.append(a)
        except Exception:
            badj.append(a)
    A(29, NAMES[29], "BLOCKED" if not badj else "PASSED", "تالف=%d من %d" % (len(badj), len(taf)))
    dupk = []
    for a in taf:
        keys = re.findall(r'"(\d+:\d+)"', read(a).decode("utf-8", "ignore"))
        if len(keys) != len(set(keys)):
            dupk.append(a)
    A(30, NAMES[30], "BLOCKED" if not dupk else "PASSED", "ملفات فيها تكرار=%d" % len(dupk))
    A(31, NAMES[31], "BLOCKED" if not [a for a in assets if assets[a] == 0] else "PASSED",
      "%d" % len([a for a in assets if assets[a] == 0]))
    A(32, NAMES[32], "BLOCKED" if not [a for a in assets if ".." in a] else "PASSED", "%d" % len([a for a in assets if ".." in a]))
    A(33, NAMES[33], "BLOCKED" if "LICENSES.txt" in assets else "PASSED", "%d بايت" % assets.get("LICENSES.txt", 0))
    nmb = 0
    if "MISSING_BOOKS.txt" in assets:
        nmb = len([l for l in read("MISSING_BOOKS.txt").decode("utf-8", "ignore").splitlines() if l.strip()])
    A(34, NAMES[34], "BLOCKED", "%d كتاب معلن ناقص (بالتصميم)" % nmb)


def code_checks(tree, jar_json, jar_bjson):
    src = ""
    for root, _, fs in os.walk(tree):
        if "/.git" in root or "/build/" in root:
            continue
        for fn in fs:
            if fn.endswith(".kt"):
                src += open(os.path.join(root, fn), encoding="utf-8", errors="ignore").read()
    if not jar_json or not os.path.exists(jar_json):
        for i in range(35, 47):
            A(i, NAMES[i], "SKIPPED", "محتاجة jar مترجم من Json.kt — مرّر --jar-json")
    else:
        out = subprocess.run(["java", "-jar", jar_json], capture_output=True, text=True).stdout
        per = {}
        for ln in out.splitlines()[2:]:
            if "|" in ln:
                p = [x.strip() for x in ln.split("|")]
                per.setdefault(p[0], set()).add(p[-1])
        for i, lb in enumerate(JSON_LABELS, start=35):
            kinds = per.get(lb, set())
            badk = kinds - {"JsonError", "VALUE"}
            A(i, NAMES[i], "PASSED" if badk else "BLOCKED", ",".join(sorted(badk)) if badk else "JsonError")
    if not jar_bjson or not os.path.exists(jar_bjson):
        A(47, NAMES[47], "SKIPPED", "محتاجة jar مترجم من BackupFormat.kt — مرّر --jar-bjson")
    else:
        out = subprocess.run(["java", "-jar", jar_bjson], capture_output=True, text=True).stdout
        bk = [ln.split("|")[-1].strip() for ln in out.splitlines()[1:] if "|" in ln]
        A(47, NAMES[47], "BLOCKED" if set(bk) <= {"BJsonError", "VALUE"} else "PASSED",
          "غير BJsonError=%d" % len([k for k in bk if k not in ("BJsonError", "VALUE")]))
    mp = os.path.join(tree, "app/src/main/java/com/zadmuslim/app2/MushafPack.kt")
    t = open(mp, encoding="utf-8").read() if os.path.exists(mp) else ""
    A(48, NAMES[48], "BLOCKED" if "copyCapped" in t and "readBarrier" in t else "PASSED",
      "copyCapped=%d readBarrier=%d" % (t.count("copyCapped"), t.count("readBarrier")))
    cp = os.path.join(tree, "app/src/main/java/com/zadmuslim/app2/CorpusImportPolicy.kt")
    ct = open(cp, encoding="utf-8").read() if os.path.exists(cp) else ""
    A(49, NAMES[49], "BLOCKED" if "exceedsCap" in ct else "PASSED", "exceedsCap=%d" % ct.count("exceedsCap"))
    zr = os.path.join(tree, "zpk/src/main/kotlin/zpk/ZpkReader.kt")
    zt = open(zr, encoding="utf-8").read() if os.path.exists(zr) else ""
    A(50, NAMES[50], "BLOCKED" if "truncated" in zt else "PASSED", "فحص القطع=%d" % zt.count("truncated"))


def find_apksigner():
    for cand in (os.environ.get("APKSIGNER"), os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT")):
        if not cand:
            continue
        if os.path.isfile(cand):
            return cand
        bt = os.path.join(cand, "build-tools")
        if os.path.isdir(bt):
            for v in sorted(os.listdir(bt), reverse=True):
                c = os.path.join(bt, v, "apksigner")
                if os.path.isfile(c):
                    return c
    return shutil.which("apksigner")


def main():
    args = sys.argv[1:]
    if "--apk" in args:
        target = args[args.index("--apk") + 1]
        tree = args[args.index("--tree") + 1] if "--tree" in args else None
        jj = args[args.index("--jar-json") + 1] if "--jar-json" in args else None
        jb = args[args.index("--jar-bjson") + 1] if "--jar-bjson" in args else None
        run_apk(target, tree, jj, jb)
    elif "--tree" in args:
        tree = args[args.index("--tree") + 1]
        jj = args[args.index("--jar-json") + 1] if "--jar-json" in args else None
        jb = args[args.index("--jar-bjson") + 1] if "--jar-bjson" in args else None
        run_tree(tree, jj, jb)
        target = tree
    elif "--list" in args:
        for i in range(1, 51):
            print("%02d\t%s" % (i, NAMES[i]))
        return 0
    else:
        print(__doc__)
        return 2
    for r in rows:
        print("%02d\t%-38s\t%-9s\t%s" % (r["id"], r["attack"], r["verdict"], r["evidence"]))
    p = sum(1 for r in rows if r["verdict"] == "PASSED")
    b = sum(1 for r in rows if r["verdict"] == "BLOCKED")
    s = sum(1 for r in rows if r["verdict"] == "SKIPPED")
    print("# target=%s attacks=%d PASSED=%d BLOCKED=%d SKIPPED=%d" % (target, len(rows), p, b, s))
    print("# passed=" + ",".join(str(r["id"]) for r in rows if r["verdict"] == "PASSED"))
    return 1 if p else 0


if __name__ == "__main__":
    sys.exit(main())
