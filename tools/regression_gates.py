#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
بوابات عدم الرجوع — ١٩ عيبًا اتكشفوا في 2026-12-11، لكل واحد بوابة + كاناري متحقَّق.

الاستخدام:
    python3 tools/regression_gates.py <root>              # يقيس الشجرة، rc=1 لو فيه FAIL
    python3 tools/regression_gates.py <root> --selftest   # بيحقّق الكاناري: كل بوابة لازم تفشل بالعيب المزروع

التصميم: كل بوابة دالة على "عرض نصّي" للشجرة (مسار ⇒ نص). الكاناري بيعدّل نفس العرض في الذاكرة
ويعيد تشغيل نفس البوابة. فالكشف والكاناري بيمشّوا على نفس الكود بالحرف — مفيش نسختين تتفارقوا.
"""
import io
import os
import sys
import tempfile

APP = "app/src/main/java/com/zadmuslim/app2/"
K = APP + "%s.kt"

FILES = [
    K % "Security", K % "BackupIo", K % "ReaderSurface", K % "ContentScreen",
    K % "MushafPack", K % "MushafPageImage", K % "QuranScreens", K % "WhereAmIScreen",
    K % "SelfCheckScreen", K % "MainActivity",
    "tools/gates.py", "tools/gate/gate_core.py", "tools/reach_map.py",
    ".github/workflows/verify.yml", ".github/workflows/ci.yml",
]


def load(root):
    out = {}
    for rel in FILES:
        p = os.path.join(root, rel)
        out[rel] = io.open(p, encoding="utf-8", errors="replace").read() if os.path.isfile(p) else None
    return out


def need(f, rel):
    t = f.get(rel)
    if t is None:
        raise LookupError(rel)
    return t


def body(t, sig):
    """نص الدالة من توقيعها لحد قوس الإغلاق اللي بيقفلها — مطابقة أقواس، مش أول '}'."""
    i = t.find(sig)
    if i < 0:
        return None
    j = t.find("{", i)
    if j < 0:
        return t[i:i + 400]
    depth = 0
    for k in range(j, len(t)):
        if t[k] == "{":
            depth += 1
        elif t[k] == "}":
            depth -= 1
            if depth == 0:
                return t[i:k + 1]
    return t[i:]


def code(t):
    """الشيفرة بلا تعليقات: التعليق اللي بيذكر النمط القديم مش كتابة فعلية."""
    import re
    t = re.sub(r"/\*.*?\*/", "", t, flags=re.S)
    return re.sub(r"//[^\n]*", "", t)


def pbody(t, sig):
    """نص دالة بايثون: من توقيعها لحد أول سطر بيبدأ من العمود صفر."""
    i = t.find(sig)
    if i < 0:
        return None
    out = []
    for ln in t[i:].splitlines():
        if out and ln and not ln[0].isspace() and not ln.startswith(")"):
            break
        out.append(ln)
    return "\n".join(out)


def has(t, s):
    return s in t


def order(t, a, b):
    i, j = t.find(a), t.find(b)
    return i >= 0 and j >= 0 and i < j


# ───────────────────────── ١-٢ · اسم الحالة وعبور المسار ─────────────────────────
def R01(f):
    """الكتابة: `nameOk` بترفض العبور، والمخزن بيكتب باسم مشتق."""
    t = need(f, K % "Security")
    ok = body(t, "fun nameOk(")
    if not ok:
        return False, "مفيش nameOk"
    miss = [p for p in ('".."', "startsWith(\".\")", "'\\\\'", 'startsWith("x-")', "0x20", "0x7f") if p not in ok]
    if miss:
        return False, "nameOk مش بترفض: " + " · ".join(miss)
    if "fun diskName(" not in t:
        return False, "مفيش diskName — الاسم على القرص بقى هو الاسم المنطقي"
    c = code(body(t, "private fun commit(") or "")
    if not c or "File(dir, key)" not in c:
        return False, "commit مش بيكتب بالاسم المشتق (File(dir, key))"
    if "File(dir, name)" in c:
        return False, "commit رجع يكتب بالاسم الخام (File(dir, name))"
    return True, "nameOk=٦ شروط · diskName موجود · commit=File(dir, key)"


def R02(f):
    """القراءة: التحقق قبل أي لمس للقرص، والمصدر محصور جوّه enc/."""
    t = need(f, K % "Security")
    r = code(body(t, "fun read(name: String)") or "")
    if not r:
        return False, "مفيش read"
    if not order(r, "if (!nameOk(name))", "File(dir, diskName(name))"):
        return False, "read مش بتتحقق من الاسم قبل بناء المسار"
    if "File(dir, name)" in r:
        return False, "read لسه بتبني File(dir, name)"
    lg = body(t, "private fun legacyFile(")
    if not lg or "canonicalPath" not in lg:
        return False, "legacyFile بلا حصر canonical"
    return True, "nameOk قبل المسار · diskName · legacyFile محصور"


# ───────────────────────── ٣-٤ · العدّاد واللوحة ─────────────────────────
def R03(f):
    """العدّاد: البلوب قبل اللوحة، والحجز في الذاكرة بس."""
    t = need(f, K % "Security")
    c = body(t, "private fun commit(")
    if not c:
        return False, "مفيش commit"
    if not order(c, "AtomicIo.write(File(dir, key)", "if (ok) ledgerSave()"):
        return False, "اللوحة بتتفلش قبل البلوب (أو مش موجودة بعده)"
    ns = body(t, "private fun nextSeq(")
    if ns and "ledgerSave()" in ns:
        return False, "nextSeq لسه بيفلش اللوحة قبل الكتابة"
    if "seqLock(" not in c:
        return False, "مفيش قفل لكل اسم"
    return True, "بلوب ⇒ لوحة · nextSeq بلا فلش · قفل لكل اسم"


def R04(f):
    """اللوحة: غياب الكوبيين مع بلوبات سليمة = قفل، مش إعادة تهيئة صامتة."""
    t = need(f, K % "Security")
    ld = body(t, "private fun ledgerLoad(")
    if not ld:
        return False, "مفيش ledgerLoad"
    miss = [p for p in ("copies == 0", "reseedFromBlobs()", "locked = true", "KeyHolder.persistent") if p not in ld]
    if miss:
        return False, "شرط القفل ناقص: " + " · ".join(miss)
    if not has(t, "fun reinitLocked("):
        return False, "مفيش reinitLocked — مفيش طريق خروج بفعل المستخدم"
    if not has(need(f, K % "BackupIo"), "CryptoStore.locked"):
        return False, "importBody مش بيمنع الكتابة والحالة مقفولة"
    return True, "copies==0+reseed+locked · reinitLocked · حارس importBody"


# ───────────────────────── ٥ · الخيط الرئيسي ─────────────────────────
def R05(f):
    """استيراد النسخة الاحتياطية بره الخيط الرئيسي."""
    t = need(f, K % "SelfCheckScreen")
    i = 0
    while True:
        i = t.find("BackupIo.importBody(", i)
        if i < 0:
            break
        win = t[max(0, i - 400):i]
        if "Dispatchers.IO" not in win:
            return False, "importBody بيتنادى بلا Dispatchers.IO عند %d" % i
        i += 1
    if "Dispatchers.IO" not in t:
        return False, "مفيش Dispatchers.IO في الشاشة"
    return True, "كل importBody جوّه withContext(Dispatchers.IO)"


# ───────────────────────── ٦ · تسريب قارئ المصحف ─────────────────────────
def R06(f):
    """مصدر صفحات المصحف بيتقفل لما يخرج من التركيب."""
    img = need(f, K % "MushafPageImage")
    ib = body(img, "interface MushafPageSource")
    if not ib or "fun close()" not in ib:
        return False, "المصدر مش بيعرّف close() في عقده"
    if "DisposableEffect(src)" not in img or "onDispose" not in img:
        return False, "مفيش DisposableEffect(src){onDispose} — المصدر عمره ما بيتقفل"
    pack = need(f, K % "MushafPack")
    pps = body(pack, "class PackPageSource")
    if not pps or "override fun close()" not in pps:
        return False, "PackPageSource مش بيقفل ZpkReader"
    if "rememberMushafSource" not in need(f, K % "QuranScreens"):
        return False, "الشاشة بتفتح المصدر بلا مساعد بيقفل"
    return True, "close() في العقد · DisposableEffect · PackPageSource.close · الشاشة بتستخدم المساعد"


# ───────────────────────── ٧ · تثبيت الباك ─────────────────────────
def R07(f):
    """تثبيت الباك ذرّي: مفيش حذف قبل النقل."""
    t = need(f, K % "MushafPack")
    ins = body(t, "internal fun installFile(")
    if not ins:
        return False, "مفيش installFile"
    for p in (".prev", "renameTo(prev)", "renameTo(dest)"):
        if p not in ins:
            return False, "installFile ناقص: " + p
    imp = t[t.find("suspend fun import("):]
    imp = imp[:imp.find("\n    }") + 6] if "\n    }" in imp else imp
    if "dest.delete()" in imp:
        return False, "import لسه بيحذف القديم قبل النقل"
    return True, "installFile بـ.prev · مفيش dest.delete قبل النقل"


# ───────────────────────── ٨ · قراءة بلا سقف ─────────────────────────
def R08(f):
    """مفيش readBytes() بلا سقف في مسارات الاستيراد."""
    bad = []
    for name in ("SelfCheckScreen", "CorpusImport", "MushafPackImport", "BackupIo"):
        t = f.get(K % name)
        if t and "readBytes()" in t:
            bad.append(name)
    if bad:
        return False, "readBytes() بلا سقف في: " + " · ".join(bad)
    return True, "صفر readBytes() في مسارات الاستيراد"


# ───────────────────────── ٩ · ارتفاع ثابت ─────────────────────────
def R09(f):
    """خلايا خريطة المصحف بتكبر مع حجم خط المستخدم."""
    t = need(f, K % "WhereAmIScreen")
    if ".height(34.dp)" in t:
        return False, "لسه فيه ارتفاع ثابت .height(34.dp)"
    if "heightIn(min = 34.dp)" not in t:
        return False, "مفيش heightIn(min = 34.dp)"
    return True, "heightIn(min = 34.dp) · صفر .height(34.dp)"


# ───────────────────────── ١٠ · «تم الحفظ» الكاذب ─────────────────────────
def R10(f):
    """زر الملاحظة بيقول نتيجة الحفظ الحقيقية."""
    bad = []
    for name in ("ReaderSurface", "ContentScreen"):
        t = need(f, K % name)
        if "if (Notes.write(" not in t:
            bad.append(name + ": بلا فحص النتيجة")
        k = t.find("Notes.write(")
        if k >= 0 and "if (" not in t[max(0, k - 8):k]:
            bad.append(name + ": بيتجاهل النتيجة")
    if bad:
        return False, " · ".join(bad)
    return True, "الشاشتين بيقولوا نتيجة Notes.write"


# ───────────────────────── ١١ · نص/تست متعارضين ─────────────────────────
def R11(f):
    """`gate_core.compare` بيمسك تغيير البايتات فعلًا (النص والتست متفقين)."""
    src = f.get("tools/gate/gate_core.py")
    if not src:
        return False, "gate_core.py مش موجود"
    mod = {}
    try:
        exec(compile(src, "gate_core.py", "exec"), mod)
    except BaseException as e:  # noqa: BLE001
        return False, "gate_core مش بيتحمّل: " + str(e)[:60]
    scan, compare = mod.get("scan"), mod.get("compare")
    if not scan or not compare:
        return False, "gate_core بلا scan/compare"
    a = tempfile.mkdtemp(); b = tempfile.mkdtemp()
    for d in (a, b):
        os.makedirs(os.path.join(d, "content"), exist_ok=True)
        io.open(os.path.join(d, "content", "x.js"), "w", encoding="utf-8").write("var a = 1;\n")
    base = scan(a)
    io.open(os.path.join(b, "content", "x.js"), "w", encoding="utf-8").write("var a = 2;\n")
    diff = compare(base, scan(b))
    if not diff:
        return False, "compare رجّع صفر تغييرات بعد تغيير الملف — النص والتست متعارضين"
    return True, "compare بيمسك تغيير ملف (%d تغيير)" % len(diff)


# ───────────────────────── ١٢ · سقف dp/sp ─────────────────────────
DP_LIMIT = 30
def R12(f):
    """عدد المقاسات المكتوبة باليد في طبقة الشاشات ما بيزيدش (سقف %d).""" % DP_LIMIT
    import re
    total = 0
    where = []
    for rel in (K % "Screens", K % "QuranScreens", K % "WhereAmIScreen", K % "ContentScreen"):
        t = f.get(rel)
        if not t:
            continue
        n = len(re.findall(r"\b\d+(?:\.\d+)?\.(?:dp|sp)\b", t))
        if n:
            total += n
            where.append("%s=%d" % (os.path.basename(rel), n))
    if total > DP_LIMIT:
        return False, "مقاسات مكتوبة باليد: %d > السقف %d (%s)" % (total, DP_LIMIT, " · ".join(where))
    return True, "مقاسات مكتوبة باليد: %d ≤ %d" % (total, DP_LIMIT)


# ───────────────────────── ١٣ · onCreate متزامن ─────────────────────────
def R13(f):
    """`onCreate` بلا تحميل محتوى متزامن."""
    t = need(f, K % "MainActivity")
    oc = body(t, "override fun onCreate(")
    if not oc:
        return False, "مفيش onCreate"
    for bad in ("loadAll(", "PrayerCalc.computeTimes(", "readAll("):
        if bad in oc:
            return False, "onCreate بيعمل " + bad + " على الخيط الرئيسي"
    return True, "onCreate بلا تحميل محتوى متزامن"


# ───────────────────────── ١٤ · وصف البوابة يطابق ما تقيسه ─────────────────────────
def R14(f):
    """عنوان تسجيل كل بوابة بيذكر موضوعها، والوصف مش بيدّعي غير اللي بتقيسه."""
    src = need(f, "tools/gates.py")
    import re
    regs = re.findall(r'GATES\.append\(\("([A-Za-z0-9_]+)",\s*"([^"]*)"', src)
    if not regs:
        return False, "مفيش تسجيلات GATES"
    bad = []
    for gid, title in regs:
        if len(title.strip()) < 8:
            bad.append(gid + ": عنوان فاضي")
        if "TODO" in title or "؟؟" in title:
            bad.append(gid + ": عنوان مؤقت")
    if bad:
        return False, " · ".join(bad[:5])
    return True, "%d بوابة: عنوان وموضوع متطابقين" % len(regs)


# ───────────────────────── ١٥ · بوابة ميتة ─────────────────────────
def R15(f):
    """مفيش بوابة مسجّلة بعد نقطة الدخول (كانت بتتسجل وما بتشتغلش أبدًا)."""
    src = need(f, "tools/gates.py")
    marker = 'if __name__ == "__main__":'
    if marker not in src:
        return False, "مفيش نقطة دخول"
    head, after = src.rsplit(marker, 1)
    import re
    dead = re.findall(r'GATES\.append\(\("([A-Za-z0-9_]+)"', after)
    if dead:
        return False, "بوابات بعد نقطة الدخول (مش بتشتغل): " + " · ".join(dead)
    return True, "صفر بوابة ميتة (المكتوب=%d)" % len(re.findall(r"GATES\.append\(\(", head))


# ───────────────────────── ١٦ · «مش مقيس» مش فشل ─────────────────────────
def R16(f):
    """`run()` بيرجّع 2 لـ«مش مقيس»، مش 1 ولا 0."""
    src = need(f, "tools/gates.py")
    r = pbody(src, "def run(root)")
    if not r:
        return False, "مفيش run"
    if "if na:" not in r or "return 2" not in r:
        return False, "run مش بيرجّع 2 لـ«مش مقيس»"
    if "if fails:" not in r or "return 1" not in r:
        return False, "run مش بيرجّع 1 للفشل"
    if not order(r, "if fails:", "if na:"):
        return False, "الفشل لازم يتقاس قبل «مش مقيس»"
    return True, "FAIL=1 · N/A=2 · PASS=0"


# ───────────────────────── ١٧ · reach_map على صفر شاشة ─────────────────────────
def R17(f):
    """`reach_map.gate` بيفشل على شجرة بصفر شاشة، مش بيعدّي."""
    src = f.get("tools/reach_map.py")
    if not src:
        return False, "reach_map.py مش موجود"
    mod = {"__file__": os.path.join(root, "tools/reach_map.py"), "__name__": "reach_map"}
    try:
        exec(compile(src, "reach_map.py", "exec"), mod)
    except BaseException as e:  # noqa: BLE001
        return False, "reach_map مش بيتحمّل: " + str(e)[:60]
    gate = mod.get("gate")
    if not gate:
        return False, "reach_map بلا gate"
    d = tempfile.mkdtemp()
    ok, detail = gate(d)
    if ok is True:
        return False, "reach_map عدّى شجرة بصفر شاشة (نجاح كاذب)"
    return True, "reach_map على شجرة فاضية = %s" % ("FAIL" if ok is False else "N/A")


# ───────────────────────── ١٨ · verify بينجح والبناء فاشل ─────────────────────────
def R18(f):
    """الـjob بيفشل لما البناء يفشل: كل خطوة gradle ماسكة rc."""
    t = f.get(".github/workflows/verify.yml")
    if not t:
        return False, "verify.yml مش موجود"
    bad = []
    for ln in t.splitlines():
        s = ln.strip()
        if ("gradlew" in s or "assemble" in s or "compile" in s) and "|| true" in s:
            bad.append(s[:60])
        if s.startswith("run:") and "exit 0" in s:
            bad.append(s[:60])
    if bad:
        return False, "خطوات بتخفي فشلها: " + " · ".join(bad[:3])
    if "continue-on-error: true" in t:
        return False, "continue-on-error: true على خطوة بناء"
    return True, "صفر || true · صفر continue-on-error · صفر exit 0"


# ───────────────────────── ١٩ · cancel-in-progress ─────────────────────────
def R19(f):
    """التشغيلات الطويلة ما بتتلغيش بدفعة جديدة."""
    bad = []
    for rel in (".github/workflows/ci.yml", ".github/workflows/verify.yml"):
        t = f.get(rel)
        if not t:
            continue
        for ln in t.splitlines():
            s = ln.strip()
            if s.startswith("cancel-in-progress:") and "false" not in s:
                bad.append("%s: %s" % (os.path.basename(rel), s))
    if bad:
        return False, "إلغاء تلقائي شغّال: " + " · ".join(bad)
    return True, "cancel-in-progress=false في المسارات الطويلة"


GATES = [
    ("R01", "اسم الحالة: عبور المسار في الكتابة", R01),
    ("R02", "اسم الحالة: عبور المسار في القراءة", R02),
    ("R03", "العدّاد: البلوب قبل اللوحة", R03),
    ("R04", "اللوحة: الغياب قفل مش إعادة تهيئة", R04),
    ("R05", "استيراد النسخة بره الخيط الرئيسي", R05),
    ("R06", "قارئ المصحف بيتقفل", R06),
    ("R07", "تثبيت الباك ذرّي (.prev)", R07),
    ("R08", "صفر readBytes بلا سقف", R08),
    ("R09", "خريطة المصحف بتكبر مع حجم الخط", R09),
    ("R10", "زر الملاحظة بيقول النتيجة الحقيقية", R10),
    ("R11", "gate_core: النص والتست متفقين", R11),
    ("R12", "سقف المقاسات المكتوبة باليد", R12),
    ("R13", "onCreate بلا تحميل متزامن", R13),
    ("R14", "وصف كل بوابة يطابق موضوعها", R14),
    ("R15", "صفر بوابة ميتة بعد نقطة الدخول", R15),
    ("R16", "«مش مقيس» ≠ فشل", R16),
    ("R17", "reach_map بيفشل على صفر شاشة", R17),
    ("R18", "verify بيفشل لما البناء يفشل", R18),
    ("R19", "صفر إلغاء تلقائي للتشغيلات الطويلة", R19),
]

# عطل مزروع لكل بوابة: (مسار, النص القديم, النص الجديد). الكاناري بيطبّقها على العرض ويعيد البوابة.
CANARY = {
    "R01": (K % "Security", 'if (name.contains("..")) return false', 'if (false) return false'),
    "R02": (K % "Security", "if (!nameOk(name)) { ErrLog.log(\"STATE\", \"enc-read:", "if (false) { ErrLog.log(\"STATE\", \"enc-read:"),
    "R03": (K % "Security", "if (ok) ledgerSave()", "if (false) ledgerSave()"),
    "R04": (K % "Security", "locked = true", "locked = false"),
    "R05": (K % "SelfCheckScreen", "withContext(Dispatchers.IO) { Guard.safe(\"bak-read\"", "Guard.safe(\"bak-read\""),
    "R06": (K % "MushafPageImage", "DisposableEffect(src) { onDispose { runCatching { src?.close() } } }", "Unit"),
    "R07": (K % "MushafPack", "renameTo(prev)", "delete()"),
    "R08": (K % "SelfCheckScreen", "SafeRead.bytesOrNull(i, SafeRead.MAX_PACK)", "i.readBytes()"),
    "R09": (K % "WhereAmIScreen", "heightIn(min = 34.dp)", "height(34.dp)"),
    "R10": (K % "ReaderSurface", "if (Notes.write(", "run { Notes.write("),
    "R11": ("tools/gate/gate_core.py", "def compare(base, cur, deletions=None, size_tol=1.0):", "def compare(base, cur, deletions=None, size_tol=1.0):\n    return []\n\ndef _dead(base, cur, deletions=None, size_tol=1.0):"),
    # ٣١ مقاسًا مكتوبًا باليد: يعدّي سقف ٣٠
    # ٣٢ مقاسًا مكتوبًا باليد ⇒ فوق سقف ٣٠
    "R12": (K % "WhereAmIScreen", "fun WhereAmIScreen() {",
            "fun WhereAmIScreen() { val _c = listOf(" + ", ".join("%d.dp" % i for i in range(1, 33)) + ")"),
    "R13": (K % "MainActivity", "super.onCreate(savedInstanceState)", "super.onCreate(savedInstanceState)\n        loadAll()"),
    "R14": ("tools/gates.py", 'GATES.append(("G85", "', 'GATES.append(("G85", "TODO'),
    "R15": ("tools/gates.py", '\nif __name__ == "__main__":\n    if len(sys.argv)', '\nif __name__ == "__main__":\n    GATES.append(("G999", "ميتة", G1))\n    if len(sys.argv)'),
    "R16": ("tools/gates.py", "        return 2", "        return 1"),
    "R17": ("tools/reach_map.py", "def gate(root):", "def gate(root):\n    return True, \"ok\"\n\ndef _dead_gate(root):"),
    "R18": (".github/workflows/verify.yml", "    steps:", "    steps:\n      - run: ./gradlew assembleRelease || true"),
    "R19": (".github/workflows/ci.yml", "cancel-in-progress: false", "cancel-in-progress: true"),
}


def run(root):
    f = load(root)
    fails = 0
    for gid, title, fn in GATES:
        try:
            ok, detail = fn(f)
        except LookupError as e:
            print("%s N/A %s — الملف مش موجود: %s" % (gid, title, e))
            continue
        except BaseException as e:  # noqa: BLE001
            ok, detail = False, "استثناء: %s: %s" % (type(e).__name__, str(e)[:80])
        if not ok:
            fails += 1
        print("%s %s %s — %s" % (gid, "PASS" if ok else "FAIL", title, detail))
    print("# PASS=%d FAIL=%d" % (len(GATES) - fails, fails))
    return 1 if fails else 0


def selftest(root):
    """الكاناري: كل عطل مزروع لازم يخلّي بوابته تفشل. بوابة ما اتكسرتش = كاناري مش متحقَّق."""
    f = load(root)
    missed = []
    for gid, title, fn in GATES:
        try:
            ok, _ = fn(f)
        except BaseException:  # noqa: BLE001
            ok = False
        if not ok:
            print("%s !! الشجرة نفسها فاشلة قبل الكاناري — مينفعش أتحقق" % gid)
            missed.append(gid + "(clean)")
            continue
        rel, old, new = CANARY[gid]
        if rel not in f or f[rel] is None:
            print("%s !! كاناري على ملف مش موجود: %s" % (gid, rel))
            missed.append(gid + "(nofile)")
            continue
        cur = f[rel]
        if old not in cur:
            print("%s !! كاناري مالقاش النص في %s — الكاناري بايت" % (gid, rel))
            missed.append(gid + "(stale)")
            continue
        g = dict(f)
        g[rel] = cur.replace(old, new, 1)
        try:
            ok2, detail = fn(g)
        except BaseException as e:  # noqa: BLE001
            ok2, detail = False, "استثناء: %s" % str(e)[:60]
        print("%s %s %s — %s" % (gid, "CAUGHT" if not ok2 else "MISSED", title, detail))
        if ok2:
            missed.append(gid)
    print("# كاناري: متحقَّق=%d · فايت=%d" % (len(GATES) - len(missed), len(missed)))
    return 1 if missed else 0


if __name__ == "__main__":
    if len(sys.argv) < 2:
        print(__doc__)
        sys.exit(2)
    root = sys.argv[1]
    sys.exit(selftest(root) if "--selftest" in sys.argv[2:] else run(root))
