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
import re
import os
import sys
import tempfile

APP = "app/src/main/java/com/zadmuslim/app2/"
K = APP + "%s.kt"

FILES = [
    K % "Security", K % "BackupIo", K % "ReaderSurface", K % "ContentScreen",
    K % "Packs", K % "MushafPack", K % "MushafPageImage", K % "QuranScreens", K % "WhereAmIScreen",
    K % "DesignSpec",
    K % "SelfCheckScreen", K % "MainActivity",
    "tools/gates.py", "tools/gate/gate_core.py", "tools/reach_map.py",
    ".github/workflows/verify.yml", ".github/workflows/ci.yml",
    ".github/workflows/ci-apk.yml",
]


def glob_all_kt(root):
    import glob as _g
    out = []
    for p in _g.glob(os.path.join(root, "**", "*.kt"), recursive=True):
        if "/build/" in p or "/test" in p.lower():
            continue
        out.append(p)
    return out


def load(root):
    out = {}
    out["__root__"] = root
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
FLOOR_CELL_DP = 34.0


def R09(f):
    """خلايا خريطة المصحف بتكبر مع حجم خط المستخدم — **القياس على الرقم مش على شكل النص**.

    2026-12-13 (R09 + R26): البوابة كانت بتدوّر على النص الحرفي `heightIn(min = 34.dp)`، والشاشة
    بتكتب `heightIn(min = dpx(DesignTokens.WHERE_CELL_MIN_H_DP))` والقيمة 34f في `DesignSpec.kt`.
    يعني كود سليم كان بيحمرّ، والكاناري كان بيزرع نص مش موجود أصلًا (كاناري ميت). دلوقتي البوابة
    بتقرا التوكن من `DesignSpec` وبتقارن الرقم بالأرضية، وأي تعبير مش مقروء بيتبلّغ بالاسم.
    """
    t = need(f, K % "WhereAmIScreen")
    spec = need(f, K % "DesignSpec")
    consts = dict((m.group(1), float(m.group(2)))
                  for m in re.finditer(r'const\s+val\s+(\w+)\s*=\s*([0-9]+(?:\.[0-9]+)?)f', spec))
    fixed = re.findall(r'\.height\(\s*([0-9]+(?:\.[0-9]+)?)\.dp\s*\)', t)
    if fixed:
        return False, "لسه فيه ارتفاع ثابت: .height(%s.dp)" % " · ".join(fixed)
    vals = []
    for m in re.finditer(r'heightIn\(\s*min\s*=\s*dpx\(\s*([^)]+?)\s*\)\s*\)', t):
        expr = m.group(1).strip()
        tm = re.match(r'DesignTokens\.(\w+)$', expr)
        if tm:
            if tm.group(1) not in consts:
                return False, "التوكن مش موجود في DesignSpec: %s" % tm.group(1)
            vals.append((tm.group(1), consts[tm.group(1)]))
        elif re.match(r'^[0-9]+(?:\.[0-9]+)?f?$', expr):
            vals.append((expr, float(expr.rstrip("f"))))
        else:
            return False, "قيمة غير مقيسة: heightIn(min = dpx(%s))" % expr
    if not vals:
        return False, "مفيش heightIn(min = …) في الشاشة"
    under = ["%s=%.0f" % (n, v) for n, v in vals if v < FLOOR_CELL_DP]
    if under:
        return False, "تحت الأرضية %.0f: %s" % (FLOOR_CELL_DP, " · ".join(under))
    return True, "heightIn(min) = %s ≥ %.0f · صفر ارتفاع ثابت" % (
        " · ".join("%s=%.0f" % (n, v) for n, v in vals), FLOOR_CELL_DP)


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
    # 2026-12-12: كان الـregex بيلقط **أمثلة** مكتوبة في شروح البوابات (سطر في docstring فيه
    # GATES.append(("G76", "…")) جوّه باكتيكس) ويحسبها تسجيل حقيقي ⇒ «G76 عنوان فاضي» وهو مش موجود.
    # القاعدة: التسجيل الحقيقي بيبدأ السطر بـGATES. — الأمثلة في الشرح مش بداية سطر.
    regs = re.findall(r'(?m)^\s*GATES\.append\(\("([A-Za-z0-9_]+)",\s*"([^"]*)"', src)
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
    # 2026-12-11: التوقيع بقى def run(root, skip=()) لما --skip اتضاف، والبوابة كانت بتدور على
    # النص الحرفي القديم فتقول «مفيش run». بنوحّد التوقيع قبل البحث بدل ما نغيّر التوقيع نفسه.
    src = src.replace("def run(root, skip=())", "def run(root)")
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
    """إلغاء تلقائي مسموح للتستات، ممنوع على أي بناء بينتج artifact يتسلّم.

    2026-12-11 (قرار المالك): `cancel-in-progress: true` على job تستات **صح** — ٦ رنات اتزامنوا
    على نفس الـrunners وبقوا بيتنافسوا. اللي غلط: إلغاء بناء بينتج artifact، لأن الـAPK اللي
    بيتسلّم لازم يكون من كوميت معروف ومكتمل. البوابة بتفشل على التاني بس.
    """
    import re as _re
    allowed, bad, scanned = [], [], 0
    for rel in (".github/workflows/ci.yml", ".github/workflows/verify.yml",
                ".github/workflows/ci-apk.yml", ".github/workflows/gates.yml"):
        txt = f.get(rel)
        if txt is None:
            continue
        scanned += 1
        short = rel.split("/")[-1]
        head = txt.split("\njobs:")[0]
        if _re.search(r'cancel-in-progress:\s*true', head) and \
           _re.search(r'assemble\w*|bundle\w*|\.apk|\.aab|release', txt, _re.I):
            bad.append(short + ":workflow")
            continue
        job, buf, jobs = None, [], []
        for ln in txt.splitlines():
            m = _re.match(r'^  ([A-Za-z0-9_-]+):\s*$', ln)
            if m:
                if job:
                    jobs.append((job, "\n".join(buf)))
                job, buf = m.group(1), []
                continue
            if job is not None:
                buf.append(ln)
        if job:
            jobs.append((job, "\n".join(buf)))
        for name, body in jobs:
            if not _re.search(r'cancel-in-progress:\s*true', body):
                continue
            if _re.search(r'assemble\w*|bundle\w*|\.apk|\.aab|release', body, _re.I):
                bad.append("%s:%s" % (short, name))
            else:
                allowed.append("%s:%s" % (short, name))
    if scanned == 0:
        return None, "مفيش workflows — مفيش حاجة تتقاس"
    if bad:
        return False, "إلغاء تلقائي على بناء بينتج artifact: " + " · ".join(bad)
    return True, "ملغي مسموح (تستات)=%d · على بناء=0 · ملفات=%d" % (len(allowed), scanned)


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
    # 2026-12-11 (red team): كاناري R05 كان بيدوّر على نص حرفي في SelfCheckScreen.kt — ولما
    # صاحب الشجرة صلّح المواضع التلاتة بقى النص مش موجود، فما زرش العيب والبوابة قالت PASS (كاناري ميت).
    # دلوقتي بيلزق نداء جديد بلا لف في آخر الملف: ما بيعتمدش على أي نص قديم.
    "R05": (K % "SelfCheckScreen", "__APPEND__",
            "\n" + ("// " + ("حشوة كاناري " * 8) + "\n") * 8 +
            "private fun canaryImport() { BackupIo.importBody(null) }\n"),
    "R06": (K % "MushafPageImage", "DisposableEffect(src) { onDispose { runCatching { src?.close() } } }", "Unit"),
    "R07": (K % "MushafPack", "renameTo(prev)", "delete()"),
    "R08": (K % "SelfCheckScreen", "SafeRead.bytesOrNull(i, SafeRead.MAX_PACK)", "i.readBytes()"),
    # 2026-12-13 (R26): الكاناري كان بيزرع نص `heightIn(min = 34.dp)` اللي مابقاش موجود في الشجرة ⇒
    # كاناري ميت (زرع صفر وحاجة، والبوابة عدّت). دلوقتي بيعدّل **قيمة التوكن** نفسها اللي البوابة بتقراها.
    "R09": (K % "DesignSpec", "const val WHERE_CELL_MIN_H_DP = 34f", "const val WHERE_CELL_MIN_H_DP = 20f"),
    "R10": (K % "ReaderSurface", "if (Notes.write(", "run { Notes.write("),
    "R11": ("tools/gate/gate_core.py", "def compare(base, cur, deletions=None, size_tol=1.0):", "def compare(base, cur, deletions=None, size_tol=1.0):\n    return []\n\ndef _dead(base, cur, deletions=None, size_tol=1.0):"),
    # ٣١ مقاسًا مكتوبًا باليد: يعدّي سقف ٣٠
    # ٣٢ مقاسًا مكتوبًا باليد ⇒ فوق سقف ٣٠
    "R12": (K % "WhereAmIScreen", "fun WhereAmIScreen() {",
            "fun WhereAmIScreen() { val _c = listOf(" + ", ".join("%d.dp" % i for i in range(1, 33)) + ")"),
    "R13": (K % "MainActivity", "super.onCreate(savedInstanceState)", "super.onCreate(savedInstanceState)\n        loadAll()"),
    "R14": ("tools/gates.py", 'GATES.append(("G85", "', 'GATES.append(("G85", "TODO'),
    "R15": ("tools/gates.py", '\nif __name__ == "__main__":\n    _args = sys.argv[1:]', '\nif __name__ == "__main__":\n    GATES.append(("G999", "ميتة", G1))\n    _args = sys.argv[1:]'),
    "R16": ("tools/gates.py", "        return 2", "        return 1"),
    "R17": ("tools/reach_map.py", "def gate(root):", "def gate(root):\n    return True, \"ok\"\n\ndef _dead_gate(root):"),
    "R18": (".github/workflows/verify.yml", "    steps:", "    steps:\n      - run: ./gradlew assembleRelease || true"),
    # 2026-12-11: الكاناري القديم كان بيقلب `cancel-in-progress` في ci.yml — والموضع ده بقى job
    # تستات ومسموح بقرار المالك، فالبوابة كانت بتعدّيه (كاناري بايت). الجديد بيلزق job **بيبني
    # APK** بإلغاء شغّال، والبوابة لازم تفشل عليه.
    "R19": (".github/workflows/ci.yml", "__APPEND__",
            "\n  canary-apk-build:\n    name: canary build\n    concurrency:\n"
            "      group: canary\n      cancel-in-progress: true\n    steps:\n"
            "      - run: gradle :app:assembleCiTest\n"),
}


# ───────────────────────── ٢٠ · بوابة بتقول PASS وهي ما قاستش ─────────────────────────
NOT_MEASURED = ("مفيش قياس", "غير مقيس", "not measured", "الشجرة دي صناعية", "مش قادرة تقيس")
# بوابات مستقلة عن الشجرة بطبيعتها (بتقرا الملف نفسه، مش الشجرة)
TREE_FREE = {"G108"}


def R20(f):
    """بوابة ما بتقولش PASS وهي معلنة إنها ما قاستش — لا بالنص ولا بالسلوك."""
    src = need(f, "tools/gates.py")
    import re as _re
    lies = []
    for m in _re.finditer(r'return True,\s*"([^"]*)"', src):
        msg = m.group(1)
        if any(p in msg for p in NOT_MEASURED):
            lies.append(msg[:60])
    if lies:
        return False, "نصوص PASS بتعلن إنها ما قاستش: " + " · ".join(lies[:3])

    # سلوكيًا: شغّل كل بوابة على شجرة فاضية — أي PASS يعني البوابة ما بتقيسش وجود المدخل
    import tempfile, importlib.util, sys as _sys
    empty = tempfile.mkdtemp()
    saved = _sys.path[:]
    root = f.get("__root__", ".")
    _sys.path.insert(0, os.path.join(root, "tools"))
    try:
        spec = importlib.util.spec_from_file_location("gates_probe", os.path.join(root, "tools", "gates.py"))
        g = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(g)
    except BaseException as e:  # noqa: BLE001
        return False, "gates.py مش بيتحمّل: " + str(e)[:60]
    finally:
        _sys.path[:] = saved
    passing = []
    for gid, name, fn in g.GATES:
        if gid in TREE_FREE:
            continue
        try:
            ok, _d = fn(empty)
        except BaseException:  # noqa: BLE001
            continue
        if ok is True:
            passing.append(gid)
    if passing:
        return False, "بوابات PASS على شجرة فاضية (%d): %s" % (len(passing), " ".join(passing))
    return True, "صفر بوابة بتعدّي بلا مدخل · صفر نص PASS بيعلن إنه ما قاسش"


# ───────────────────────── ٢٢ · حالة مشتركة بلا @Volatile ─────────────────────────
def R22(f):
    """كل `var` في `object Data` موسوم `@Volatile`، و`hij` كمان."""
    t = need(f, K % "MainActivity")
    i = t.find("object Data {")
    if i < 0:
        return False, "مفيش object Data"
    j = t.find("\n", i)
    line = t[i:j if j > 0 else len(t)]
    import re as _re
    decls = [d for d in line.split(";") if _re.search(r"\bvar\s", d)]
    bare = [d.strip()[:40] for d in decls if "@Volatile" not in d]
    if bare:
        return False, "متغيّرات بلا @Volatile في object Data: %d — %s" % (len(bare), bare[0])
    if "var " not in line:
        return False, "object Data بقى بلا أي var — البوابة مش قادرة تقيس"
    return True, "object Data: كل var موسوم @Volatile (%d)" % line.count("@Volatile")


# ───────────────────────── ٢٣ · المخزن بيتحقق من ready ─────────────────────────
def R23(f):
    """`read` و`commit` بيرجّعوا حالة فارغة قبل `init`، مش استثناء."""
    t = need(f, K % "Security")
    r = code(body(t, "fun read(name: String)") or "")
    c = code(body(t, "private fun commit(") or "")
    if "if (!ready) return null" not in r:
        return False, "read بلا حارس ready"
    if "if (!ready) return false" not in c:
        return False, "commit بلا حارس ready"
    if not order(r, "if (!ready) return null", "File(dir"):
        return False, "حارس read بعد استخدام dir"
    return True, "read/commit بيرجّعوا قبل أي لمس لـdir"


# ───────────────────────── ٢٤ · قناة الباك بتتقفل عند الفشل ─────────────────────────
def R24(f):
    """كل دالة في `Packs` بتفتح `ZpkReader`: كل مسار فشل بعد الفتح بيقفل القناة."""
    t = need(f, K % "Packs")
    leaks, checked, seen = [], 0, set()
    idx = 0
    while True:
        i = t.find("ZpkReader.open(", idx)
        if i < 0:
            break
        idx = i + 1
        j = t.rfind("fun ", 0, i)
        k = t.find("{", i)
        if j < 0 or k < 0:
            continue
        sig = t[j:k]
        if sig in seen:
            continue
        seen.add(sig)
        ob = body(t, sig)
        if not ob:
            continue
        checked += 1
        tail = ob[ob.find("ZpkReader.open("):]
        returns = tail.count("return@packTry null") + tail.count("return@orNull null")
        closes = tail.count("close()")
        if returns > closes:
            name = sig.split("(")[0].replace("fun", "").strip()
            leaks.append("%s: %d مسار فشل · %d close()" % (name, returns, closes))
    if not checked:
        return None, "مفيش دالة بتفتح ZpkReader — مفيش حاجة تتقاس"
    if leaks:
        return False, "تسريب قناة: " + " · ".join(leaks)
    return True, "%d دالة بتفتح قناة — كل مسار فشل بعد الفتح بيقفل" % checked


GATES.extend([
    ("R20", "بوابة ما بتقولش PASS وهي ما قاستش", R20),
    ("R22", "object Data: كل var موسوم @Volatile", R22),
    ("R23", "المخزن بيتحقق من ready", R23),
    ("R24", "قناة الباك بتتقفل عند الفشل", R24),
])

CANARY.update({
    "R20": ("tools/gates.py", 'if __name__ == "__main__":',
            'def _lie(root):\n    return True, "\u063a\u064a\u0631 \u0645\u0642\u064a\u0633: \u0645\u0641\u064a\u0634 \u0645\u0644\u0641\u0627\u062a"\n\n\nif __name__ == "__main__":'),
    "R22": (K % "MainActivity", "@Volatile var content", "var content"),
    "R23": (K % "Security", "        if (!ready) return null\n", ""),
    # 2026-12-11: كاناري بالبنية — بيلزق دالة بتفتح قناة وترجع بلا close()، بدل ما يشيل
    # `runCatching { r.close() }` من نص موجود (كان بيموت مع أول تعديل في Packs.kt).
    "R24": (K % "Packs", "__APPEND__",
            "\n    // canary (red team): opens a channel then returns on failure without closing\n"
            "    private fun canaryLeak(f: File, id: String): zpk.ZpkReader? = packTry {\n"
            "        val r = zpk.ZpkReader.open(f, CACHE_BUDGET, id, KeyRing.dek(id))\n"
            "        if (id.isEmpty()) { return@packTry null }\n"
            "        r\n    }\n"),
})

# ───────────────────────── ٢١ · تسجيل البوابات نفسه ─────────────────────────
def R21(f):
    """`tools/gates.py`: كل بوابة مسجّلة لها كاناري، مفيش معرّف مكرر، ومفيش تسجيل بعد نقطة الدخول.

    G108 بيحسب `GATES.append((` بس، فباقي التسجيلات (`GATES.extend([...])` والقائمة الأولية)
    مش داخلة في العدّ: بيقول «المكتوب=47 · المسجّل=97» وبيعُدّ نفسه ناجحًا. البوابة دي بتقرا
    كل أشكال التسجيل، وبتطلب كاناري لكل معرّف — وهو اللي G108 ما بيفحصهوش أبدًا.
    """
    import re as _re
    src = need(f, "tools/gates.py")
    marker = 'if __name__ == "__main__":'
    if marker not in src:
        return False, "مفيش نقطة دخول في gates.py — مش قادر أفحص"
    head, after = src.rsplit(marker, 1)

    def ids_in(block):
        # 2026-12-12: نفس عيب R14 — الأمثلة في شروح البوابات كانت بتتحسب معرّفات مسجّلة.
        return _re.findall(r'(?m)^\s*GATES\.\w+\([^\n]*?\("(G\d+)"\s*,', block)

    def brace_block(text, start):
        """من أول '{' بعد start لحد قوسه المقابل."""
        i = text.find("{", start)
        if i < 0:
            return ""
        d = 0
        for k in range(i, len(text)):
            if text[k] == "{":
                d += 1
            elif text[k] == "}":
                d -= 1
                if d == 0:
                    return text[i:k + 1]
        return text[i:]

    # معرّف البوابة نفسه نص حرفي، فما ينفعش نشيل النصوص كلها. الكاناري اللي بيكتب تسجيلًا حرفيًا
    # بيتكتب بالجمع (شوف CANARY["G108"]) عشان ما يتحسبش تسجيلًا هنا.
    # 2026-12-13 (R21): البحث كان بلا تثبيت على أول السطر، فمثال التوثيق في تعليق
    # (`GATES.append(("G76", …))` في شرح G171) كان بيتحسب **تسجيلًا تاني** — فالبوابة كانت بتقول
    # «معرّفات مكرّرة: G76» وفيه تسجيل حقيقي واحد بس. نفس عيب `ids_in` اللي اتصلّح فوق: التعليق مش كود.
    reg = _re.findall(r'(?m)^\s*GATES\.append\(\("(G\d+)"', head)
    def bracket_block(text, start):
        """من أول '[' بعد start لحد قوسه المقابل — مش أول ']' في أول العمود."""
        i = text.find("[", start)
        if i < 0:
            return ""
        d = 0
        for k in range(i, len(text)):
            if text[k] == "[":
                d += 1
            elif text[k] == "]":
                d -= 1
                if d == 0:
                    return text[i:k + 1]
        return text[i:]

    for m in _re.finditer(r'GATES\.extend\(', head):
        blk = bracket_block(head, m.end())
        # 2026-12-13 (R21): نفس سبب القائمة الأولية — صفوف `extend` مكتوبة `("G36", …)` بلا `GATES.`.
        reg += _re.findall(r'\(\s*"(G\d+)"\s*,', blk) + ids_in(blk)
    # 2026-12-13 (R21): القائمة الأولية `GATES = [("G1", …), …]` مش مكتوبة بصيغة `GATES.append(`،
    # فـ`ids_in` (اللي بيطلب `GATES.` في أول السطر) عمره ما قراها — والنتيجة إن ٥٠ كاناري كانوا
    # بيتقال عليهم «لبوابة مش مسجّلة». الفحص ده كان مخبّي ورا فشل «المعرّف المكرر» اللي فوقه.
    for m in _re.finditer(r'^GATES = ', head, flags=_re.M):
        blk = bracket_block(head, m.end())
        reg += _re.findall(r'\(\s*"(G\d+)"\s*,', blk) + ids_in(blk)
    dead = _re.findall(r'GATES\.append\(\("(G\d+)"', after)

    # الكاناري بيتكتب بشكلين: CANARY["Gx"] = ... أو مفتاح جوه CANARY = { / CANARY.update({.
    # العدّ سطري عن قصد: عدّ الأقواس بيتلغبط لأن نصوص الكاناري نفسها فيها أقواس كوتلن.
    can = set(_re.findall(r'CANARY\["(G\d+)"\]\s*=', src))
    # 2026-12-13 (R21): كان بياخد **أي** مفتاح بالشكل `"Gx":` في الملف كله — فمفاتيح جداول الشروح
    # (`"G151": "tools/gates_registry.tsv"` في `_REQUIRES_REAL_DATA`) كانت بتتحسب كاناري، والبوابة
    # بتقول «كاناري لبوابة مش مسجّلة». الكاناري بيتقرا من `CANARY = {…}` و`CANARY.update({…})` بس.
    # حدود الكتلة بتتقري بالسطر اللي بيقفلها (`}` / `})` في أول العمود)، **مش بعدّ الأقواس**:
    # جوه الكاناري نصوص كوتلن فيها `{` و`}` (زي `tasks.named("…") { … }`)، وعدّ الأقواس كان
    # بيقصّ الكتلة عند أول قوس جوه نص — فبوابات كتير كانت بتظهر «بلا كاناري» وهي ليها كاناري.
    for m in _re.finditer(r'(?m)^CANARY\s*=\s*\{', src):
        tail = src[m.start():]
        end = tail.find("\n}")
        can |= set(_re.findall(r'"(G\d+)"\s*:', tail[:end if end > 0 else len(tail)]))
    for m in _re.finditer(r'(?m)^CANARY\.update\(\s*\{', src):
        tail = src[m.start():]
        end = tail.find("\n})")
        can |= set(_re.findall(r'"(G\d+)"\s*:', tail[:end if end > 0 else len(tail)]))

    # 2026-12-13 (main): التسجيل بقى ذاتيًا — الوحدة في tools/gate/gate_*.py بتعرّف
    # GATE_ID + AUTO_REGISTER، وgates.py بيلقطها بحلقة قبل نقطة الدخول. التحليل النصّي لـgates.py
    # لوحده مايشوفهاش، فالبوابة كانت هتقول «كاناري لبوابة مش مسجّلة» على كل وحدة جديدة.
    # بنقرا المصدرين، وبنشترط نفس الشروط على الاتنين.
    import glob as _glob, os as _os
    _root = f.get("__root__") or "."
    _mods = 0
    for _mp in sorted(_glob.glob(_os.path.join(_root, "tools", "gate", "gate_*.py"))):
        try:
            _mt = io.open(_mp, encoding="utf-8", errors="replace").read()
        except Exception:
            continue
        if "AUTO_REGISTER" not in _mt:
            continue
        _gm = _re.search(r'(?m)^GATE_ID\s*=\s*["\'](G\d+)["\']', _mt)
        if not _gm:
            continue
        _mods += 1
        reg.append(_gm.group(1))
        can |= set(_re.findall(r'"(G\d+)"\s*:', _mt))
        can |= set(_re.findall(r'CANARY\["(G\d+)"\]\s*=', _mt))

    if not reg:
        return False, "صفر تسجيل مقروء — البوابة مش قادرة تقيس"
    # 2026-12-13 (main): العدّاد لازم يتساوى. `len(reg)` هو عدد التسجيلات، `len(set(reg))` عدد
    # المعرّفات. أي فرق = تكرار، وده يتقال بالرقم مش بالوصف.
    if len(reg) != len(set(reg)):
        _d = sorted(i for i in set(reg) if reg.count(i) > 1)
        return False, "total=%d != unique=%d — معرّفات مكرّرة: %s" % (len(reg), len(set(reg)), " · ".join(_d))
    if dead:
        return False, "تسجيل بعد نقطة الدخول (عمره ما بيتنفّذ): " + " · ".join(sorted(set(dead)))
    dupes = sorted(set(i for i in reg if reg.count(i) > 1))
    if dupes:
        return False, "معرّفات مكرّرة: " + " · ".join(dupes)
    missing = sorted(set(reg) - can)
    if missing:
        return False, "%d بوابة بلا كاناري (ما ينفعش نعرف لو بتكشف): %s" % (len(missing), " · ".join(missing))
    orphan = sorted(can - set(reg))
    if orphan:
        return False, "كاناري لبوابة مش مسجّلة: " + " · ".join(orphan)
    return True, ("مسجّل=%d · فريد=%d · كاناري=%d · وحدات=%d · مكرّر=0 · ميت=0"
                  % (len(reg), len(set(reg)), len(can), _mods))


GATES.append(("R21", "تسجيل البوابات: كل مسجّل له كاناري، مفيش مكرر ولا ميت", R21))

# كاناري بالبنية: بيلزق تسجيل في آخر الملف (بعد نقطة الدخول) بدل ما يمسح نص حرفي موجود.
CANARY["R21"] = ("tools/gates.py", "__APPEND__", '\nGATES.' + 'append(("G999", "x", G1))\n')


# ───────────────────────── ٢٥ · catch بياكل استثناء بلا سجل ─────────────────────────
def R25(f):
    """صفر `catch` بياكل الاستثناء بلا سجل — و«failclosed» في تعليق مش سجل.

    G19 بتعفي أي catch فيه كلمة failclosed، فالعيب بيعيش والبوابة بتقول PASS
    (`FridayScheduler.kt:63` مثال حي). البوابة دي ما بتعفيش بالكلمة: لازم نداء تسجيل جوه نفس الـcatch.
    """
    import re as _re
    import glob as _glob
    root = f.get("__root__", ".")
    bad, scanned = [], 0
    for path in sorted(_glob.glob(os.path.join(root, "**", "*.kt"), recursive=True)):
        rel = os.path.relpath(path, root)
        if "/build/" in rel or "/test/" in rel or rel.startswith("src/"):
            continue
        try:
            src = io.open(path, encoding="utf-8", errors="replace").read()
        except OSError:
            continue
        for m in _re.finditer(r'catch\s*\(\s*\w+\s*:\s*[\w.<>?]+\s*\)\s*\{', src):
            i = src.find("{", m.start())
            d, end = 0, None
            for k in range(i, len(src)):
                if src[k] == "{":
                    d += 1
                elif src[k] == "}":
                    d -= 1
                    if d == 0:
                        end = k
                        break
            if end is None:
                continue
            scanned += 1
            body = src[i:end + 1]
            body_nc = _re.sub(r'/\*.*?\*/|//[^\n]*', '', body, flags=_re.S)
            if body_nc.strip("{} \t\r\n"):
                continue
            if "ErrLog" in body or "Log." in body or "record(" in body:
                continue
            line = src[:m.start()].count("\n") + 1
            bad.append("%s:%d" % (rel, line))
    if scanned == 0:
        return None, "مفيش catch في الشجرة — مفيش حاجة تتقاس"
    if bad:
        return False, "%d catch بياكل استثناء بلا سجل: %s" % (len(bad), " · ".join(bad[:5]))
    return True, "catch مقيس=%d · صفر بلا سجل" % scanned


GATES.append(("R25", "catch بياكل استثناء بلا سجل — failclosed مش عذر", R25))

CANARY["R25"] = ("__tmptree__",
                 "package p\n\nobject A {\n    fun f() {\n"
                 "        try { g() } catch (e: Exception) { /* failclosed: مش حرج */ }\n    }\n}\n",
                 None)


# ───────────────────────── ٢٦ · كاناري ميت ─────────────────────────
def R26(f):
    """كاناري نصّي نصه راح من الشجرة = عيب: البوابة بتقول PASS وهي مش بتقيس.

    حصل فعلًا مرتين: `R05` (النص اتصلّح فما زرش العيب) و`G97` في gates.py. الكاناري النصّي
    الحيّ مش عيب — بيمسك عطله — فده رقم مقيس مش فشل. الفشل على الميت بس.
    """
    entries = f.get("__canary__") or CANARY
    live, dead, structural, deads = 0, 0, 0, []
    for gid, entry in sorted(entries.items()):
        rel, old = entry[0], entry[1]
        if old in ("__APPEND__", "__tmptree__"):
            structural += 1
            continue
        cur = f.get(rel)
        if cur is None:
            structural += 1
            continue
        if old in cur:
            live += 1
        else:
            dead += 1
            deads.append(gid)
    if dead:
        return False, "كاناري ميت %d: %s · نصّي حيّ=%d · بنيوي=%d" % (dead, " · ".join(deads), live, structural)
    return True, "نصّي حيّ=%d · نصّي ميت=0 · بنيوي=%d" % (live, structural)


GATES.append(("R26", "كاناري ميت: نصه راح من الشجرة والبوابة بتقول PASS", R26))

CANARY["R26"] = ("__deadcanary__", None, None)


# ───────────────────────── ٢٧ · نطاق البوابات ─────────────────────────
def R27(f):
    """كل مجلد مصدر فيه كود لازم يكون جوه نطاق بوابة — مجلد بره النطاق = FAIL.

    `G79`/`G99` بيعّدوا `app2` بس، و`core/zadcore` (٥٥ ملفًا) و`zpk` (١١) مكانوش بيتقاسوا
    خالص: `EgyptDst` و`EgyptHolidays` عاشوا مكتوبين ومش موصولين ومحدش مسكهم.
    """
    import re as _re
    root = f.get("__root__", ".")
    gates = f.get("tools/gates.py")
    if gates is None:
        gates = io.open(os.path.join(root, "tools", "gates.py"), encoding="utf-8", errors="replace").read()
    dirs = {}
    for path in glob_all_kt(root):
        rel = os.path.relpath(path, root).split(os.sep)
        if len(rel) < 2:
            continue
        dirs[rel[0]] = dirs.get(rel[0], 0) + 1
    for skip in ("tools", "src", "rig", "build"):
        dirs.pop(skip, None)
    if not dirs:
        return None, "مفيش مجلدات مصدر — مفيش حاجة تتقاس"
    outside = []
    for d, n in sorted(dirs.items()):
        pat1 = r'join\(\s*root\s*,\s*"%s"' % _re.escape(d)
        pat2 = r'"%s[/\\]' % _re.escape(d)
        if not (_re.search(pat1, gates) or _re.search(pat2, gates)):
            outside.append("%s(%d)" % (d, n))
    if outside:
        return False, "مجلدات مصدر بره نطاق أي بوابة: " + " · ".join(outside)
    return True, "مجلدات مقيسة=%d · صفر بره النطاق" % len(dirs)


GATES.append(("R27", "نطاق البوابات: مجلد مصدر بره أي بوابة = FAIL", R27))

CANARY["R27"] = ("__tmptree__", "app/src/main/java/p/A.kt", "package p\nobject A\n")


# ───────────────────────── ٢٨ · موديول مختبَر بلا نداء إنتاجي ─────────────────────────
def R28(f):
    """موديول له تست ومالوش ولا نداء من كود الإنتاج = حماية نظرية.

    أول نسخة رمت `EgyptDst` على `0cfcac1` — وكان **صح على الشجرة دي**: هناك مفيش `TzOffset`
    بيناديه. على `4f6ee82` هو موصول (`TzOffset.kt:33` ← `PrayerAlarms.kt:105`) والبوابة بتخضر.
    يعني البوابة بتقيس الشجرة اللي قدامها، مش الذاكرة.
    """
    import re as _re
    root = f.get("__root__", ".")
    paths = glob_all_kt(root)
    texts, prod = {}, {}
    for path in paths:
        rel = os.path.relpath(path, root)
        s = io.open(path, encoding="utf-8", errors="replace").read()
        texts[rel] = s
        if "/test" in rel.lower() or rel.endswith("Test.kt"):
            continue
        for m in _re.finditer(r'^(?:internal\s+|private\s+|public\s+)?object\s+([A-Za-z_]\w*)', s, _re.M):
            prod.setdefault(m.group(1), set()).add(rel)
    if not prod:
        return None, "مفيش موديولات — مفيش حاجة تتقاس"
    orphans = []
    for name, files in sorted(prod.items()):
        refs = 0
        for rel, s in texts.items():
            if rel in files or "/test" in rel.lower():
                continue
            refs += len(_re.findall(r'\b' + _re.escape(name) + r'\b', s))
        tested = any(name in s for rel, s in texts.items() if "/test" in rel.lower())
        if refs == 0 and tested:
            orphans.append(name)
    if orphans:
        return False, "%d موديول مختبَر وبلا نداء إنتاجي: %s" % (len(orphans), " · ".join(orphans[:6]))
    return True, "موديولات مقيسة=%d · صفر مختبَر بلا نداء" % len(prod)


GATES.append(("R28", "موديول مختبَر بلا نداء إنتاجي — حماية نظرية", R28))

CANARY["R28"] = ("__tmptree__", "core/src/main/kotlin/z/CanaryOnly.kt",
                 "package z\nobject CanaryOnly { fun f() = 1 }\n")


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
        if rel == "__deadcanary__":
            try:
                ok2, detail = fn(dict(f, __canary__={"R99": ("tools/gates.py", "نص-مش-موجود-خالص", "")}))
            except BaseException as e:  # noqa: BLE001
                ok2, detail = False, "استثناء: %s" % str(e)[:60]
            print("%s %s %s — %s" % (gid, "CAUGHT" if not ok2 else "MISSED", title, detail))
            if ok2:
                missed.append(gid)
            continue
        if rel == "__tmptree__":
            import tempfile as _tf, shutil as _sh
            _d = _tf.mkdtemp()
            os.makedirs(os.path.join(_d, "app", "src", "main", "java", "p"))
            io.open(os.path.join(_d, "app", "src", "main", "java", "p", "Canary.kt"), "w",
                    encoding="utf-8").write(old)
            try:
                ok2, detail = fn({"__root__": _d})
            except BaseException as e:  # noqa: BLE001
                ok2, detail = False, "استثناء: %s" % str(e)[:60]
            _sh.rmtree(_d)
            print("%s %s %s — %s" % (gid, "CAUGHT" if not ok2 else "MISSED", title, detail))
            if ok2:
                missed.append(gid)
            continue
        if rel not in f or f[rel] is None:
            print("%s !! كاناري على ملف مش موجود: %s" % (gid, rel))
            missed.append(gid + "(nofile)")
            continue
        cur = f[rel]
        if old != "__APPEND__" and old not in cur:
            print("%s !! كاناري مالقاش النص في %s — الكاناري بايت" % (gid, rel))
            missed.append(gid + "(stale)")
            continue
        g = dict(f)
        # كاناري بالبنية: بيلزق نداء/تسجيل جديد بدل ما يدوّر على نص قديم بيموت مع أول إصلاح
        g[rel] = (cur + new) if old == "__APPEND__" else cur.replace(old, new, 1)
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
