#!/usr/bin/env python3
# © زاد المسلم · 2026
"""حمولة كتاب من باك مضغوط — عشان G53 تفحص ماركر كل كتاب جوّه الباك.

المشكلة اللي بيحلها: كتب الكتالوج اللي ملفاتها جوّه باك (`data/oi_lz/*.lzma`، `data/bid/*.js`، …)
مش على الشجرة كـ`.js`. بوابة بتتخطاها مش بوابة — دي صفحة بيضا ومحدش عارف ليه.

الباكات على الشجرة **v3 مقفولة** (كل chunk مشفّر AES-256-GCM بمفتاح DEK خاص بالباك)، فمفيش فك ضغط
مباشر. الطريق اللي بيفتحها بدون جهاز (نفس طريق التطبيق في `KeyRing`):
  ١. `keys.bin` فيه لكل باك: `id nonce blob` (blob = ٤ حصص × ٣٢ بايت ملفوفة كلها مرة واحدة).
  ٢. KEK = HKDF-SHA256(بصمة شهادة التوقيع, "zad-muslim-kek-v1", "content-dek") — والبصمة موجودة
     في الشجرة نفسها: `SignatureGuard.EXPECTED_CERT_SHA256`.
  ٣. DEK = XOR الحصص الأربعة بعد فك GCM بـAAD="keys.bin".
  ٤. كل chunk: nonce(12) || GCM(مضغوط)، والـAAD = "v3|<packId>|<رقم الchunk>|<crc8hex>"،
     والداخل LZMA2 خام بـdict=chunkSize.
  ٥. ملف الكتاب جوّه الباك ممكن يكون `.js` عادي أو `.lzma` (فك تاني بـFORMAT_AUTO).

كل خطوة هنا مقيسة على `app/src/main/assets/oi_new6.pack` (٦ كتب) و`fatawa_plain.pack` (٩٧ ملف).
اللي مش مقروء بيتقال `غير_متاح` بسببه، مش بيتخطى بصمت.

الاستخدام:
  python3 tools/corpus_lz.py <tree>            # مسح G53 كامل: كل كتاب في الكتالوج له ملفات
  python3 tools/corpus_lz.py <tree> <path>     # ملف واحد: الحمولة والماركرات
"""
import glob
import hashlib
import hmac
import json
import lzma
import os
import re
import struct
import sys
import zlib

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

SALT = b"zad-muslim-kek-v1"
INFO = b"content-dek"
MAGIC = 0x314B505A


def _aesgcm():
    try:
        from cryptography.hazmat.primitives.ciphers.aead import AESGCM
        return AESGCM
    except Exception:
        return None


def hkdf(ikm, salt, info, n=32):
    prk = hmac.new(salt, ikm, hashlib.sha256).digest()
    return hmac.new(prk, info + b"\x01", hashlib.sha256).digest()[:n]


def release_pin(root):
    """بصمة شهادة التوقيع من الشجرة نفسها — مش ثابت مخترع هنا."""
    for p in (glob.glob(os.path.join(root, "**", "CertPolicy.kt"), recursive=True)
              + glob.glob(os.path.join(root, "**", "Security.kt"), recursive=True)):
        if "/build/" in p:
            continue
        m = re.search(r'EXPECTED_CERT_SHA256\s*=\s*"([0-9a-fA-F]{64})"', open(p, encoding="utf-8", errors="replace").read())
        if m:
            return m.group(1).lower(), p
    return None, None


def load_deks(root):
    """(deks: id→bytes, سبب لو فشل). بيفك keys.bin بالبصمة اللي في الشجرة."""
    AESGCM = _aesgcm()
    if AESGCM is None:
        return {}, "مفيش AES-GCM في بايثون (مكتبة cryptography) — الباكات v3 مقفولة"
    pin, where = release_pin(root)
    if not pin:
        return {}, "مفيش EXPECTED_CERT_SHA256 في الشجرة"
    kp = None
    for p in glob.glob(os.path.join(root, "**", "keys.bin"), recursive=True):
        if "/build/" not in p:
            kp = p
            break
    if kp is None:
        return {}, "مفيش keys.bin على الشجرة"
    text = open(kp, "rb").read().decode("ascii", "replace")
    if not text.startswith("ZADKEYS1"):
        return {}, "keys.bin هيدره غلط"
    kek = hkdf(pin.encode(), SALT, INFO)
    out = {}
    for line in text.splitlines()[1:]:
        p = line.strip().split(" ")
        if len(p) != 3:
            continue
        try:
            nonce, blob = bytes.fromhex(p[1]), bytes.fromhex(p[2])
            packed = AESGCM(kek).decrypt(nonce, blob, b"keys.bin")
        except Exception:
            continue
        if len(packed) != 128:
            continue
        out[p[0]] = bytes(packed[j] ^ packed[32 + j] ^ packed[64 + j] ^ packed[96 + j] for j in range(32))
    return out, None if out else "ولا DEK اتفك — البصمة مش بتاعة التغليف"


class Pack:
    """قارئ باك v2 (زي zpk_v2) وv3 (مقفول بمفتاح) — نفس التخطيط، والفرق في الchunk بس."""

    def __init__(self, path, deks):
        self.path = path
        self.name = os.path.basename(path)
        self.f = open(path, "rb")
        self.size = os.fstat(self.f.fileno()).st_size
        hb = self._rd(0, 40)
        magic, self.ver, self.chunkSize, cc, fc, io, self.total, hcrc = struct.unpack("<IIIIIQQI", hb)
        if magic != MAGIC:
            raise ValueError("bad magic")
        if zlib.crc32(hb[:36]) & 0xFFFFFFFF != hcrc:
            raise ValueError("header crc")
        ia = self._rd(io, self.size - io)
        if zlib.crc32(ia[:-4]) & 0xFFFFFFFF != struct.unpack("<I", ia[-4:])[0]:
            raise ValueError("index crc")
        self.cOff, self.cLen, self.cCrc = [], [], []
        p = 0
        for _ in range(cc):
            o, ln, c = struct.unpack_from("<QII", ia, p)
            p += 16
            self.cOff.append(o); self.cLen.append(ln); self.cCrc.append(c)
        self.files = {}
        pool = cc * 16 + fc * 32
        for _ in range(fc):
            po, pl, st, ln, fcrc, _pad = struct.unpack_from("<IIQQII", ia, p)
            p += 32
            self.files[ia[pool + po: pool + po + pl].decode("utf-8")] = (st, ln, fcrc)
        self.dek = None
        self.locked = None
        if self.ver == 3:
            base = self.name[:-5] if self.name.endswith(".pack") else self.name
            cand = [k for k in deks if base.startswith(k)]
            if not cand:
                self.locked = "مفيش DEK لـ%s في keys.bin" % base
            else:
                self.dek = deks[max(cand, key=len)]
        elif self.ver != 2:
            self.locked = "نسخة باك مش معروفة: %d" % self.ver
        self._cache = {}

    def _rd(self, pos, n):
        self.f.seek(pos)
        b = self.f.read(n)
        if len(b) != n:
            raise ValueError("short read")
        return b

    def _chunk(self, n):
        if n in self._cache:
            return self._cache[n]
        comp = self._rd(self.cOff[n], self.cLen[n])
        if self.ver == 3:
            AESGCM = _aesgcm()
            if AESGCM is None or self.dek is None:
                raise ValueError(self.locked or "v3 بلا مفتاح")
            aad = ("v3|%s|%d|%08x" % (self._pack_id(), n, self.cCrc[n])).encode("ascii")
            comp = AESGCM(self.dek).decrypt(comp[:12], comp[12:], aad)
        want = self.total - n * self.chunkSize if n == len(self.cOff) - 1 else self.chunkSize
        out = lzma.decompress(comp, format=lzma.FORMAT_RAW,
                              filters=[{"id": lzma.FILTER_LZMA2, "dict_size": self.chunkSize}])
        if len(out) != want:
            raise ValueError("chunk %d length" % n)
        if zlib.crc32(out) & 0xFFFFFFFF != self.cCrc[n]:
            raise ValueError("chunk %d crc" % n)
        if len(self._cache) > 3:
            self._cache.clear()
        self._cache[n] = out
        return out

    def _pack_id(self):
        base = self.name[:-5] if self.name.endswith(".pack") else self.name
        return base.split("-")[0]

    def read(self, name):
        st, ln, fcrc = self.files[name]
        out = bytearray()
        pos, left = st, ln
        while left > 0:
            ci, off = pos // self.chunkSize, pos % self.chunkSize
            c = self._chunk(ci)
            take = min(left, len(c) - off)
            out += c[off:off + take]
            pos += take
            left -= take
        if zlib.crc32(out) & 0xFFFFFFFF != fcrc:
            raise ValueError("file crc: " + name)
        return bytes(out)


def find_packs(root, extra=()):
    out = [p for p in glob.glob(os.path.join(root, "**", "*.pack"), recursive=True)
           if "/build/" not in p and os.path.isfile(p)]
    # 2026-12-11: كان بياخد أي باك في /downloads — بايتات من برّه الشجرة بتتحسب في القياس،
    # فأي باك قديم هناك بيغيّر نتيجة G54. القياس بقى على الشجرة بس، وأي مجلد زيادة بالطلب الصريح.
    _extra_dir = os.environ.get("ZAD_PACKS_DIR")
    if _extra_dir:
        out += [p for p in glob.glob(os.path.join(_extra_dir, "*.pack")) if os.path.isfile(p)]
    out += [p for p in extra if os.path.isfile(p)]
    return sorted(dict.fromkeys(out))


class Source:
    """مصدر موحّد: باكات (v2/v3) + ملفات الشجرة + نسخ lzma_samples."""

    def __init__(self, root, extra_packs=()):
        self.root = root
        self.packs, self.pack_err = [], {}
        deks, self.dek_err = load_deks(root)
        self.dek_count = len(deks)
        self.samples = {}
        for sp in glob.glob(os.path.join(root, "**", "lzma_samples", "*.lzma"), recursive=True):
            b = os.path.basename(sp)
            if b.startswith("oi_lz__"):
                self.samples[b[len("oi_lz__"):]] = sp
        for p in find_packs(root, extra_packs):
            try:
                self.packs.append(Pack(p, deks))
            except BaseException as e:
                self.pack_err[os.path.basename(p)] = str(e)[:70]

    def _raw_one(self, path):
        """(bytes, مصدر) أو (None, سبب).
        2026-12-11: السبب بقى بيفرّق بين تلات حالات مختلفة كانت بتطلع كلها «مش على الشجرة ولا في باك»:
        باك مقفول (مفتاحه مش في keys.bin) · امتداد مختلف (.lzma في الباك والكتالوج بيطلب .js أو العكس) ·
        مش موجود خالص. الأولين عيب بناء/مفاتيح، والتالت هو اللي معناه إن الكوربس ناقص فعلًا."""
        for z in self.packs:
            if path in z.files:
                if z.locked:
                    return None, "مقفول: %s — %s" % (z.name, z.locked)
                try:
                    return z.read(path), "pack:" + z.name
                except BaseException as e:
                    return None, "%s: %s" % (z.name, str(e)[:60])
        if path.endswith(".lzma"):
            alts = [path[:-5]]
        else:
            # data/x.js ⇒ data/x.lzma (وبنفس الوقت data/x.js.lzma لو ده اللي متبع في الشجرة)
            _base, _ext = os.path.splitext(path)
            alts = [path + ".lzma"] + ([_base + ".lzma"] if _ext else [])
        for z in self.packs:
            for a in alts:
                if a in z.files:
                    return None, "امتداد مختلف: الكتالوج بيطلب %s واللي في %s هو %s" % (path, z.name, a)
        for base in (os.path.join(self.root, "app", "src", "main", "assets", "vol", path),
                     os.path.join(self.root, "app", "src", "main", "assets", path),
                     os.path.join(self.root, "app", "src", "main", path),
                     os.path.join(self.root, path)):
            if os.path.isfile(base):
                return open(base, "rb").read(), "tree"
        b = os.path.basename(path)
        if b in self.samples:
            return open(self.samples[b], "rb").read(), "samples"
        return None, "مش على الشجرة ولا في باك"

    def raw(self, path):
        """(bytes, مصدر) أو (None, سبب) — بنفس ترتيب بحث القارئ.
        2026-12-11 (توجيه المالك): `corpus_lz` كان بيبني `<key><vol>.lzma` بس، والقارئ
        (`OiLib.kt:193`) بيرجع للاسم المجرد `<key>.lzma` لو ملف المجلد مش موجود. ف٦ كتب
        في `oi_new6.pack` (ابن خزيمة، السنة، الأم…) كانت البوابة بتغلط في حقها.
        دلوقتي البوابة بتجرّب نفس الاسمين بنفس الترتيب."""
        tried = []
        for cand in [path] + _bare_volume_alt(path):
            raw, why = self._raw_one(cand)
            if raw is not None:
                if cand != path:
                    why = why + " · بالاسم المجرد " + cand
                return raw, why
            tried.append(why)
        return None, tried[0]

    def text(self, path):
        raw, why = self.raw(path)
        if raw is None:
            return None, why
        if path.endswith(".lzma"):
            for fmt in (lzma.FORMAT_AUTO, lzma.FORMAT_ALONE):
                try:
                    return lzma.decompress(raw, format=fmt).decode("utf-8", "replace"), why
                except Exception:
                    continue
            return None, "فك lzma فشل (%d بايت)" % len(raw)
        return raw.decode("utf-8", "replace"), why


def _bare_volume_alt(path):
    """الاسم المجرد اللي القارئ بيرجع له: `data/oi_lz/<key><vol>.lzma` ⇒ `data/oi_lz/<key>.lzma`.
    مصدر السلوك: `OiLib.kt:193` — مفيش تخمين، ده نفس المسار اللي التطبيق بيقرأه."""
    m = re.match(r"^(data/oi_lz/)(.+?)(\d{1,2})\.lzma$", path)
    if not m:
        return []
    return [m.group(1) + m.group(2) + ".lzma"]


def _cat_path(root):
    """مسار الكتالوج: المسار المعتاد الأول، وبعده أي oi_books.json في الشجرة (الترتيب مش شرط)."""
    p = os.path.join(root, "app", "src", "main", "assets", "oi_books.json")
    if os.path.isfile(p):
        return p
    hits = [q for q in glob.glob(os.path.join(root, "**", "oi_books.json"), recursive=True) if "/build/" not in q]
    return sorted(hits)[0] if hits else None


def _kind(why):
    """تصنيف سبب الغياب: مقفول · امتداد · مفقود — عشان الأرقام تتجمّع بالفئة مش بالمسار."""
    w = why or ""
    if w.startswith("مقفول"):
        return "مقفول"
    if w.startswith("امتداد مختلف"):
        return "امتداد"
    return "مفقود"


def markers_for(shape, glob_, key=""):
    """كل الماركرات المقبولة للكتاب. 2026-12-11: كان ماركر واحد، وshape:"oi" كان بيطلع
    «DB.oi_lz=» — والملف الحقيقي مكتوب `DB.oi["<المفتاح>"]=`، فكتاب سليم كان بيتحسب «ميت»."""
    if shape in ("had", "mapdata", "zm"):
        return ["window." + glob_ + "="]
    if shape == "dp":
        return ["DB.dp["]
    if shape == "oi":
        out = ["DB.oi_lz="]
        if key:
            out.insert(0, 'DB.oi["%s"]=' % key)
        return out
    return ["DB." + glob_ + "="]


def marker_for(shape, glob_):
    """نفس `Direct.marker` بالحرف."""
    if shape in ("had", "mapdata", "zm"):
        return "window." + glob_ + "="
    if shape == "dp":
        return "DB.dp["
    return "DB." + glob_ + "="


def scan(root, extra_packs=()):
    """مسح G53: كل كتاب في الكتالوج له `files` — ماركره موجود في ملفه (على الشجرة أو جوّه باك)؟"""
    src = Source(root, extra_packs)
    cat_p = _cat_path(root)
    if cat_p is None:
        return {"حالة": "غير مقيس", "السبب": "مفيش oi_books.json", "كتب": 0}
    cat = json.load(open(cat_p, encoding="utf-8"))
    books = [b for b in cat.get("books", []) if b.get("files")]
    res = {"كتب": len(books), "ملفات": 0, "سليم": 0, "ميت": [], "غير_متاح": [], "باكات": len(src.packs),
           "مفاتيح": src.dek_count, "سبب_المفاتيح": src.dek_err}
    seen = set()
    for b in books:
        shape, glob_ = b.get("shape", ""), b.get("glob", "")
        mks = markers_for(shape, glob_, b.get("key", ""))
        mk = mks[0]
        for f in b["files"]:
            res["ملفات"] += 1
            txt, why = src.text(f)
            key = (f, mk)
            if txt is None:
                res["غير_متاح"].append({"كتاب": b["key"], "ملف": f, "سبب": why,
                                        "نوع": _kind(why)})
                continue
            if key in seen:
                res["سليم"] += 1
                continue
            # 2026-12-11: مجلد متعدد الأجزاء ماركره هو `<key><vol>` مش `<key>`، والملف
            # اللي بالاسم المجرد بيحمل ماركر المجلد اللي جواه. من غير ده ١٧ مجلد سليم
            # كان بيتحسب «ميت» بعد ما الـfallback بقى يلاقي الملف.
            mks_file = list(mks)
            if "بالاسم المجرد" in (why or ""):
                mks_file.insert(0, 'DB.fiqhBooks["%s"]=' % (b.get("key") or ""))
            _vm = re.search(r"(\d{1,2})\.lzma$", f)
            if _vm and b.get("key"):
                _vmk = 'DB.oi["%s%d"]=' % (b["key"], int(_vm.group(1)))
                if _vmk not in mks_file:
                    mks_file.insert(0, _vmk)
            hit = next((m for m in mks_file if m in txt), None)
            if hit:
                seen.add((f, hit))
                res["سليم"] += 1
            else:
                res["ميت"].append({"كتاب": b["key"], "ملف": f, "ماركر": mk,
                                   "اللي_موجود": sorted(set(re.findall(r"(?:DB|window)\.\w+\s*=", txt)))[:3],
                                   "مصدر": why})
    return res


def oi_paths(book):
    """نفس `OiPaths.volumePath`/`dbKey`: (ملف, مفتاح الداتا) لكل مجلد."""
    out = []
    parts = book.get("parts") or []
    n = int(book.get("n") or 1)
    if parts:
        for part in parts:
            pk = part.split("|")[0].strip() or book["key"]
            out.append(("data/oi_lz/%s01.lzma" % pk, pk + "1"))
        return out
    for v in range(1, n + 1):
        pad = "0" if v < 10 else ""
        out.append(("data/oi_lz/%s%s%d.lzma" % (book["key"], pad, v), "%s%d" % (book["key"], v)))
    return out


def scan_oi(root, src=None, limit=None):
    """كل كتاب `src=oi` في الكتالوج: ملفه في الباك لازم يحمل DB.oi["<key><vol>"]="""
    src = src or Source(root)
    cp = _cat_path(root)
    if cp is None:
        return {"كتب": 0, "مجلدات": 0, "سليم": 0, "ميت": [], "غير_متاح": [], "مصادر": {}}
    cat = json.load(open(cp, encoding="utf-8"))
    books = [b for b in cat.get("books", []) if b.get("src", "oi") == "oi" and not b.get("files")]
    res = {"كتب": len(books), "مجلدات": 0, "سليم": 0, "ميت": [], "غير_متاح": [], "مصادر": {}}
    for b in (books[:limit] if limit else books):
        for path, dbkey in oi_paths(b):
            res["مجلدات"] += 1
            txt, why = src.text(path)
            if txt is None:
                res["غير_متاح"].append({"كتاب": b["key"], "ملف": path, "سبب": why,
                                        "نوع": _kind(why)})
                continue
            res["مصادر"][why] = res["مصادر"].get(why, 0) + 1
            mk = 'DB.oi["%s"]=' % dbkey
            # نفس اللي القارئ بيعمله بعد إصلاح 11 ديسمبر: الكتاب أحادي المجلد ممكن يخزّن المفتاح المجرّد.
            bk = (b.get("parts") or [""])[0].split("|")[0].strip() or b["key"]
            bare = 'DB.oi["%s"]=' % bk
            marks = [mk] if bare == mk else [mk, bare]
            # 2026-12-11 (توجيه المالك): المسار التاني في `OiLib.kt:193` (`<key>.lzma` بالاسم
            # المجرد) مش بيتقرا بـ`DB.oi` خالص — `Books.fiqhSections` بيدوّر على
            # `DB.fiqhBooks["<key>"]`. من غير الماركر ده ١٧ مجلد شغال كان بيتحسب «ميت».
            marks.append('DB.fiqhBooks["%s"]=' % bk)
            if any(m in txt for m in marks):
                res["سليم"] += 1
            else:
                res["ميت"].append({"كتاب": b["key"], "ملف": path, "ماركر": mk,
                                   "أول_٨٠": txt[:80].replace("\n", " ")})
    return res


def gate(root, full_oi=True):
    """بوابة G53: ترجّع (PASS/FAIL, سطر, تفاصيل). صفر مقيس = FAIL، واللي مش مقيس بيتسمّى بسببه."""
    d = scan(root)
    o = scan_oi(root) if full_oi else None
    measured = d["سليم"] + (o["سليم"] if o else 0)
    dead = d["ميت"] + (o["ميت"] if o else [])
    miss = d["غير_متاح"] + (o["غير_متاح"] if o else [])
    reasons, examples = {}, {}
    for m in miss:
        k = m.get("نوع") or _kind(m.get("سبب"))
        reasons[k] = reasons.get(k, 0) + 1
        examples.setdefault(k, m.get("ملف"))
    line = "كتب=%d · ملفات=%d · سليم=%d · ميت=%d · غير_متاح=%d · باكات=%d · مفاتيح=%d" % (
        d["كتب"], d["ملفات"] + (o["مجلدات"] if o else 0), measured, len(dead), len(miss),
        d["باكات"], d["مفاتيح"])
    if reasons:
        line += " · أسباب: " + " · ".join("%s=%d (مثال %s)" % (k, v, examples.get(k, "?"))
                                          for k, v in sorted(reasons.items(), key=lambda x: -x[1])[:3])
    if dead:
        line += " · ميت: " + " · ".join("%s(%s)" % (x["كتاب"], x["ملف"]) for x in dead[:5])
    ok = measured > 0 and not dead and not miss
    return ("PASS" if ok else "FAIL"), line, {"direct": d, "oi": o}


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        return 2
    root = sys.argv[1]
    if len(sys.argv) > 2:
        src = Source(root)
        path = sys.argv[2]
        txt, why = src.text(path)
        if txt is None:
            print("غير_متاح: %s (%s)" % (why, path))
            return 1
        print("%s · %d حرف · من %s" % (path, len(txt), why))
        print("DB:", sorted(set(re.findall(r"DB\.([A-Za-z_]\w*)\s*=", txt))))
        print("ids:", sorted(set(re.findall(r'DB\.[A-Za-z_]\w*\["([^"]+)"\]', txt)))[:8])
        return 0
    r = scan(root)
    print(json.dumps(r, ensure_ascii=False, indent=1)[:4000])
    return 0 if not r.get("ميت") and not r.get("غير_متاح") else 1


if __name__ == "__main__":
    sys.exit(main())
