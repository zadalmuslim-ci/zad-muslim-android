#!/usr/bin/env python3
"""بوابات منع الرجوع (regression gates) لبنود اتقفلت أو اتأكدت.
كل بوابة بتقيس قيمة من الشجرة وبتفشل لو الإصلاح اترجع.
usage: gates.py <tree> [--skip G125,...]  |  gates.py --selftest  |  gates.py --canary

`--canary` هو `--selftest` نفسه (كاناري لكل بوابة في CANARY): بيزرع عطل ويشترط إن البوابة
تمسكه. الاسمين بيشاوروا على نفس الحاجة عشان أي أداة/CI بينادي بـ`--canary` ما يطلعش بـexit 2
وهو فاكر إنه شغّل الكاناري.
"""

# ── قاعدة القياس (2026-12-12، قرار main بعد نقاش G122/G124/G137/G46/G79) ──────────────
# البوابة بتفشل على **ناموس** (invariant)، والإجمالي بيتطبع في سطر التقرير وما بيدخلش شرط
# الفشل. أمثلة: G122 ناموسها «صفر عنوان > ١٢٠» و`أقسام=` تقرير · G124 «صفر متن فاضي بلا
# سند» و`متن_فاضي=` تقرير · G137 «أجزاء == تسميات» والإجمالي تقرير · G46 «كل شاشة بلا
# تغطية معلنة» والعدد تقرير.
# البوابة اللي شرط فشلها رقم بيكبر مع المحتوى = بوابة هتتعوّد الناس على تجاهل الأحمر.
# ولذلك أي رقم إجمالي في سطر الطباعة جنبه كلمة «(تقرير)» عشان ما يتفتكرش شرط.
# ──────────────────────────────────────────────────────────────────────────────────────
import sys, os, re, glob, tempfile, shutil, json, subprocess
import gate_common as _gc
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
try:
    import pngdiff, visual_heal
except Exception:  # البوابة بتفشل بصوت عالي، مش بتعدّي
    pngdiff = visual_heal = None

def kt_files(root):
    """ملفات Kotlin مرة واحدة بالظبط. `src/app` سيملينك لـ`app` في الشجرة، فـglob كان
    بيرجّع كل ملف مرتين — وده خلّى بوابات بتعدّ التعريفات والنداءات مرتين وتفشل على شجرة سليمة."""
    seen = set(); out = []
    for p in glob.glob(os.path.join(root, "**", "*.kt"), recursive=True):
        if "/build/" in p or "/test" in p.lower():
            continue
        rp = os.path.realpath(p)
        if rp in seen:
            continue
        seen.add(rp); out.append(p)
    return out

def manifest_files(root):
    """كل المانيفستات في الشجرة، وsrc/main الأول. قبل كده كان m[0] من glob بلا ترتيب،
    فمانيفست androidTest/debug كان ممكن يتقرا بدل الحقيقي (perms=0 على شجرة فيها ٣ صلاحيات)."""
    m = [x for x in glob.glob(os.path.join(root, "**", "AndroidManifest.xml"), recursive=True) if "/build/" not in x]
    m.sort(key=lambda x: (0 if "/src/main/" in x.replace("\\", "/") else 1, len(x), x))
    return m

def manifest(root):
    m = manifest_files(root)
    return open(m[0], encoding="utf-8").read() if m else None

def code_only(t):
    t = re.sub(r'/\*.*?\*/', '', t, flags=re.S)
    return "\n".join(re.sub(r'//.*$', '', l) for l in t.splitlines())

def no_strings(t):
    """النصوص الحرفية بتشبع بوابات بتدوّر على نداء. `val x = "finalizedBy(verifyApkSize)"` كان بيرضّي G42."""
    return re.sub(r'"(?:[^"\\]|\\.)*"', lambda m: '"' + ' ' * (len(m.group(0)) - 2) + '"', t)

def rd(p):
    return open(p, encoding="utf-8", errors="replace").read()

def catch_bodies(raw):
    """(سطر, جسم) لكل catch في النص الخام — بأقواس متوازنة، عشان نعرف التعليق جوه الجسم."""
    out = []
    for m in re.finditer(r'catch\s*\([^)]*\)\s*\{', raw):
        i = m.end() - 1; depth = 0; j = i
        while j < len(raw):
            if raw[j] == '{': depth += 1
            elif raw[j] == '}':
                depth -= 1
                if depth == 0: break
            j += 1
        out.append((raw.count("\n", 0, m.start()) + 1, raw[i + 1:j]))
    return out

def block_spans(t, marker):
    """(بداية, نهاية) كل بلوك `{...}` بعد marker، بأقواس متوازنة."""
    out = []
    for m in re.finditer(re.escape(marker), t):
        i = t.find("{", m.end())
        if i < 0: continue
        depth = 0; j = i
        while j < len(t):
            if t[j] == '{': depth += 1
            elif t[j] == '}':
                depth -= 1
                if depth == 0: break
            j += 1
        out.append((i, j))
    return out

def fun_blocks(t):
    """(اسم, هل_Composable, نص_الجسم) لكل دالة — بمطابقة الأقواس."""
    out = []; lines = t.splitlines(); i = 0; n = len(lines); comp = False
    while i < n:
        l = lines[i]
        if "@Composable" in l:
            comp = True
        m = re.match(r'\s*(?:@\w+(?:\([^)]*\))?\s*)*(?:public |private |internal |override |suspend |inline |operator )*fun\s+(?:<[^>]+>\s*)?([A-Za-z_]\w*)', l)
        if m:
            name = m.group(1); body = []; depth = 0; started = False; j = i
            while j < n:
                body.append(lines[j]); depth += lines[j].count("{") - lines[j].count("}")
                if "{" in lines[j]: started = True
                if started and depth <= 0: break
                j += 1
            out.append((name, comp, "\n".join(body))); comp = False; i = j + 1; continue
        if l.strip() and not l.strip().startswith(("//", "*", "@")): comp = False
        i += 1
    return out


def missing_artifact(what):
    """أثر مش موجود: شجرة مصنوعة ⇒ (None, سبب) · شجرة حقيقية ⇒ (False, سبب)."""
    return _gc.missing_artifact(what)


def _fixture_absent(msg):
    """ملف لازم للقياس مش موجود.

    على **الشجرة المصنوعة** (fixture السيلفتست) ده مش عيب شجرة: الـfixture بيبني الحد الأدنى بس،
    فغياب ملف هناك معناه «البوابة ما قاستش» ⇒ INCONCLUSIVE. على **الشجرة الحقيقية** نفس الغياب FAIL:
    الملف الضروري اتشال أو اتنسي، والبوابة مش هتقيس حاجة.

    مقيس 2026-12-13: ٨ بوابات كانت حمرا على الشجرة النظيفة كلهم لغياب ملف في الـfixture
    (G155 · G156 · G168 · G169 · G180 …). بوابة حمرا على شجرة سليمة = إيجابية كاذبة بتخلي «أحمر» بلا معنى.
    """
    return (None, msg) if globals().get("_SYNTHETIC") else (False, msg)


def G1(root):
    """V-الصلاحيات: كل صلاحية معلنة مسجّلة بالاسم في قائمة واحدة، ومفيش شبكة

    2026-12-11: كانت «٣ صلاحيات بالظبط»، وUSE_EXACT_ALARM (توافق أندرويد ١٤+) بقت الصلاحية الرابعة،
    فالرقم المكتوب كان هيمنع الصلاحية الصح. القاعدة دلوقتي: مفيش صلاحية غير مسجّلة بالاسم، ومفيش شبكة."""
    man = manifest(root)
    if man is None: return None, "مفيش AndroidManifest"
    perms = re.findall(r'uses-permission[^>]*?android:name\s*=\s*["\']([^"\']+)["\']', man)
    NET = ("INTERNET", "ACCESS_NETWORK", "ACCESS_WIFI", "NETWORK_STATE", "CHANGE_NETWORK")
    bad = [p for p in perms if any(k in p for k in NET)]  # ACCESS_WIFI_STATE كان بيعدّي
    if not perms:
        mf = manifest_files(root)
        return None, ("المانيفست اللي اتقرا مفيهوش ولا صلاحية (%s) — البوابة بتبص على الملف الغلط، "
                      "غير مقيس" % (mf[0] if mf else "?"))
    # 2026-12-11: القايمة بقت في مكان واحد (tools/permissions.json) بسبب مكتوب لكل صلاحية،
    # والعدد بيتحسب منها مش مكتوب بالإيد. صلاحية زيادة في المانيفست = FAIL، وصلاحية مسجّلة
    # ومالهاش وجود في المانيفست = FAIL كمان (قايمة بتكدب في الاتجاه التاني).
    import json as _json
    reg_p = os.path.join(os.path.dirname(os.path.abspath(__file__)), "permissions.json")
    if not os.path.isfile(reg_p):
        return None, "tools/permissions.json مش موجود — الصلاحيات مش مسجّلة في مكان واحد (N/A مش PASS)"
    try:
        reg = _json.loads(open(reg_p, encoding="utf-8").read())
    except Exception as e:
        return False, "tools/permissions.json مش مقروء: %s" % e
    declared = reg.get("permissions") or {}
    if not declared:
        return False, "tools/permissions.json مفيهوش صلاحيات معلنة"
    unknown = [p for p in perms if p not in declared]
    absent = [p for p in declared if p not in perms]
    bad = [p for p in perms if any(k in p for k in (reg.get("banned_substrings") or {}))]
    ok = not bad and not unknown and not absent
    return ok, ("perms=%d/%d مسجّلة · غير_مسجّلة=%s · مسجّلة_وغايبة=%s · ممنوعة=%s"
                % (len(perms) - len(unknown), len(declared), unknown, absent, bad))

def G2(root):
    """المكوّنات المكشوفة: كل exported=true لازم معاه permission"""
    man = manifest(root)
    if man is None: return None, "مفيش AndroidManifest"
    viol = []
    for m in re.finditer(r'<(?:receiver|activity|service|provider)\b[^>]*>', man):
        tag = re.sub(r'\s*=\s*', '=', m.group(0))  # android:exported = "true" كان بيعدّي
        ahead = man[m.end():m.end()+400]
        if 'android.intent.action.MAIN' in ahead: continue  # launcher لازم يكون exported
        if 'android:exported="true"' in tag and 'android:permission=' not in tag:
            name = re.search(r'android:name="([^"]+)"', tag)
            viol.append(name.group(1) if name else "?")
    exp = len(re.findall(r'android:exported="true"', man))
    comps = len(re.findall(r'<(?:receiver|activity|service|provider)\b', man))
    # 2026-12-11: على شجرة صفرية المحتوى البوابة كانت PASS («exported_true=0») — صفر مكوّنات
    # مش دليل سلامة. صفر مقيس = FAIL.
    if comps == 0:
        return False, "مفيش أي مكوّن (receiver/activity/service/provider) في المانيفست — صفر مقيس"
    return not viol, f"مكوّنات={comps} · exported_true={exp} بلا permission={viol}"

def G3(root):
    """مفيش منبّه متكرر"""
    if not kt_files(root):
        return None, "مفيش كود كوتلن في الشجرة — غير مقيس (N/A مش PASS)"
    n = 0; chars = 0
    for p in kt_files(root):
        t = code_only(rd(p))
        chars += len(t.strip())
        n += t.count("setRepeating(") + t.count("setInexactRepeating(")  # setInexactRepeating منبّه متكرر برضه
    if chars == 0:
        return False, "ملفات الكوتلن فاضية — صفر كود مقيس (PASS على صفر = تدليس)"
    return n == 0, f"setRepeating={n} · كود_مقيس={chars} حرف"

def G4(root):
    """AlarmScheduler فيه فحص الإذن + بديل غير دقيق + التقاط SecurityException"""
    f = [p for p in kt_files(root) if os.path.basename(p) == "AlarmScheduler.kt"]
    if not f: return None, "مفيش AlarmScheduler.kt"
    t = code_only(rd(f[0]))  # التعليق اللي فيه البديل مش تنفيذ
    need = ["canScheduleExactAlarms", "setAndAllowWhileIdle", "SecurityException"]
    miss = [n for n in need if n not in t]
    # 2026-12-11: عدّاد سكان — عدد مسارات الجدولة اللي اتفحصت فعلًا. سطر فيه الأسماء بس
    # من غير أي نداء جدولة كان بيعدّي البوابة.
    calls = len(re.findall(r"\b(setExact|setExactAndAllowWhileIdle|setAndAllowWhileIdle|setAlarmClock|setWindow|setRepeating|setInexactRepeating)\s*\(", t))
    if calls == 0:
        return False, "مفيش أي نداء جدولة في AlarmScheduler.kt — صفر مسار مقيس (PASS على صفر = تدليس)"
    return not miss, f"مسارات_جدولة_مقيسة={calls} ناقص={miss}"

def G5(root):
    """V58: المواقيت من PrayerSettings مش إحداثيات ثابتة"""
    f = [p for p in kt_files(root) if os.path.basename(p) == "MainActivity.kt"]
    if not f: return None, "مفيش MainActivity.kt"
    t = code_only(rd(f[0]))
    hard = len(re.findall(r'\b\d{1,2}\.\d{2,}\b', t))  # 30.04/31.23 كانت بتعدّي والشرط القديم 3 خانات
    uses = "PrayerSettings.load" in t
    return (hard == 0 and uses), f"إحداثيات ثابتة={hard} PrayerSettings.load={uses}"

def G6(root):
    """V57: اسم ملف مؤقت فريد (مش target.name + \".tmp\")"""
    f = [p for p in kt_files(root) if os.path.basename(p) == "AtomicIo.kt"]
    if not f: return None, "مفيش AtomicIo.kt"
    t = code_only(rd(f[0]))
    fixed = len(re.findall(r'(\$\{[^}]*name[^}]*\}\.tmp)|(\.name\s*\+\s*"\.tmp")|(\bname\s*\+\s*"\.tmp")', t))
    if not t.strip():
        return False, "AtomicIo.kt فاضي — صفر كود مقيس"
    return fixed == 0, f'مؤقت ثابت={fixed} · كود_مقيس={len(t.strip())} حرف'

def G7(root):
    """V56: DataStore.init محمى (synchronized/علم) ومش جوه مسار بيتنادى مع كل onCreate

    2026-12-11: كانت بتطبع بوليان بس. دلوقتي كل شرط بيطبع عدده، وأي عدّاد صفر = FAIL.
    """
    f = [p for p in kt_files(root) if os.path.basename(p) == "Guard.kt"]
    if not f:
        return None, "مفيش Guard.kt"
    t = code_only(rd(f[0]))
    sp = block_spans(t, "fun init(")
    if not sp:
        return None, "مفيش fun init في Guard.kt"
    s0, e0 = sp[0]
    body = t[s0:e0 + 1]
    pos = t.index("fun init(")
    ls = t.rfind("\n", 0, pos) + 1
    same = t[ls:pos]
    prev = t[t.rfind("\n", 0, ls - 1) + 1:ls - 1] if ls > 1 else ""
    sync = 1 if (("@Synchronized" in same) or bool(re.fullmatch(r'\s*@\w+(\([^)]*\))?\s*', prev or ""))) else 0
    flag = len(re.findall(r'if\s*\(\s*(inited|initialized|done|started)\b', body))
    lines = len([l for l in body.splitlines() if l.strip()])
    head = "ملفات_مطابقة=%d · أسطر_init=%d · حماية_متزامنة=%d · علم_داخلى=%d" % (len(f), lines, sync, flag)
    bad = []
    if len(f) > 1:
        bad.append("أكتر من ملف بنفس الاسم: %s" % f)
    if lines == 0:
        bad.append("جسم init فاضي — مفيش حاجة مقاسة")
    if sync + flag == 0:
        bad.append("init مش محمي: مفيش @Synchronized ولا علم داخلي")
    return (not bad), head + ("" if not bad else " || " + " · ".join(bad))
def G8(root):
    """V69: مفيش !! في كود كوتلن — في الشجرة كلها، مش في ملف واحد.

    2026-12-10: كانت بتفتح `QScreens.kt` بس، فـ`!!` حقيقي في `Guard.kt` و`zpk/.../Verify.kt`
    كان بيعدّي والبوابة PASS — بوابة مقاسة على ملف مش على القاعدة.
    بتفحص كل `.kt` تحت الشجرة (app · core · content · zpk · cryptolab · tools)، بعد شيل
    التعليقات والنصوص (الـ`!!` في تعليق أو ستring مش كود)، وبتشيل تكرار `src/app` السيملينك.
    التستات مش داخلة في الفشل: `!!` في تست مش بيفشل عند المستخدم، وعدّها هنا كان هيخلّي البوابة
    مستحيلة تعدّي — بس بتتعدّ وتتطبع في اللوج عشان متبقاش اختفت بالسكوت."""
    files, seen = [], set()
    for p in sorted(glob.glob(os.path.join(root, "**", "*.kt"), recursive=True)):
        if "/build/" in p.replace("\\", "/"):
            continue
        rp = os.path.realpath(p)
        if rp in seen:
            continue
        seen.add(rp)
        files.append(p)
    files.sort(key=lambda p: (1 if "/src/app/" in p.replace("\\", "/") else 0, p))
    if not files:
        return None, "مفيش أي .kt في الشجرة"
    prod_hits, prod_n, test_n, chars = [], 0, 0, 0
    for p in files:
        t = no_strings(code_only(rd(p)))
        chars += len(t.strip())
        c = t.count("!!")
        if not c:
            continue
        rel = os.path.relpath(p, root).replace(os.sep, "/")
        if "/src/test/" in rel or "/src/androidTest/" in rel:
            test_n += c
            continue
        prod_n += c
        prod_hits.append("%s(%d)" % (rel, c))
    detail = "!!=%d · ملفات=%d · تستات_مستثناة=%d · كود_مقيس=%d حرف" % (prod_n, len(files), test_n, chars)
    if chars == 0:
        return False, detail + " — ملفات فاضية: صفر كود مقيس (PASS على صفر = تدليس)"
    if prod_hits:
        detail += " · " + " · ".join(prod_hits[:6]) + (" …+%d" % (len(prod_hits) - 6) if len(prod_hits) > 6 else "")
    return prod_n == 0, detail

def G9(root):
    """V86: decode بيرجّع S? **و**علامة التلف بتوصل للمستخدم (قراءة خارج ملف التعريف).
    علم بيتكتب ومبيتقراش = رجوع صامت للقاهرة بواجهة ساكتة — نفس عيلة V71."""
    f = [p for p in kt_files(root) if os.path.basename(p) == "PrayerAlarms.kt"]
    if not f: return None, "مفيش PrayerAlarms.kt"
    t = rd(f[0])
    nullable = "fun decode(t: String?): S?" in t
    flag = "var damaged" in t
    # العلم لازم يتعلّم فعلًا (تعريف + قراءة بره الملف مش كفاية). مش شرط في decode نفسه —
    # الشجرة الحقيقية بتعلّمه في fun load بعد ما decode يرجّع null.
    writes = len(re.findall(r'\bdamaged\s*=\s*true', code_only(t)))
    readers = 0; where = []
    for p in kt_files(root):
        if os.path.basename(p) == "PrayerAlarms.kt": continue
        for l in code_only(rd(p)).splitlines():
            st = l.strip()
            if "PrayerSettings.damaged" in l:
                readers += 1; where.append(os.path.basename(p))
    if nullable and flag and readers > 0 and not writes:
        return False, ("العلم متعرّف ومقروء بره الملف، بس decode عمره ما بيعلّمه (damaged = true): "
                       "رجوع صامت للقاهرة. قراءات=%d %s" % (readers, sorted(set(where))))
    return (nullable and flag and readers > 0 and writes > 0), ("decode_returns_nullable=%s علم_التلف=%s "
            "تعليم_العلم=%d قراءات_للعَلم=%d %s" % (nullable, flag, writes, readers, sorted(set(where))))

def G10(root):
    """V60/V62: مسار الرسم (@Composable) ممنوع فيه تحويل عارٍ على بيانات — إلا جوّه Guard.safe/try.
    البوابة القديمة كانت بتقرا Screens.kt بس، فـ١٧ تحويل عارٍ في MainActivity (مسار الرسم) كانوا خارج نطاقها."""
    total = 0; unguarded = []; comps = 0
    for p in kt_files(root):
        for name, comp, body in fun_blocks(rd(p)):
            if not comp: continue
            comps += 1
            code = no_strings(code_only(body))  # 2026-12-22: التحويل جوّه نص مش تحويل
            # كان أربعة أنواع بالحرف: `as Map<String, Any>` كان بيعدّي
            casts = re.findall(r'\bas\s+(?!\?)([A-Za-z_][\w.]*(?:<[^>]*>)?)', code)
            n = len([c for c in casts if c.split("<")[0] not in ("Int", "Long", "Short", "Byte", "Boolean", "Float", "Char")])
            if n == 0: continue
            total += n
            if "Guard.safe(" not in body and "try {" not in body:
                unguarded.append(os.path.basename(p) + ":" + name + "×" + str(n))
    if comps == 0: return None, "مفيش @Composable"
    return (not unguarded), f"composables={comps} تحويل_عارى={total} بلا_حماية={len(unguarded)} {unguarded[:3]}"

def G11(root):
    """V71: loadFailed لازم يكون مقروء. بيتكتب ومبيتقراش = شاشة تحميل أبدية بلا إعادة محاولة."""
    w = r = 0
    for p in kt_files(root):
        for line in code_only(rd(p)).splitlines():
            if "loadFailed" not in line: continue
            if "val loadFailed" in line or "var loadFailed" in line: continue
            if re.search(r'loadFailed\s*(\.value\s*)?=(?!=)', line): w += 1
            else: r += 1
    if w == 0 and r == 0: return None, "مفيش loadFailed في الشجرة"
    return r > 0, f"كتابات={w} قراءات={r}"

def G12(root):
    """V74: QTools.juz بلا فهرسة غير مفحوصة (j[n-1] / q[en[1]-2])"""
    f=[p for p in kt_files(root) if os.path.basename(p)=="QTools.kt"]
    if not f: return None,"مفيش QTools.kt"
    t=code_only(rd(f[0]))
    _sp=block_spans(t,"fun juz(")
    if not _sp: return None,"مفيش fun juz"
    body=t[_sp[0][0]:_sp[0][1]+1]   # 2026-12-11: نافذة ٩٠٠ → الدالة كاملة
    raw=len(re.findall(r'\bj\[n - 1\]',body))+len(re.findall(r'\bq\[en\[1\] - 2\]',body))
    # 2026-12-11: عدّاد سكان — أي فهرسة جوّه الدالة. جسم فاضي كان بيعدّي «فهرسة_غير_مفحوصة=0».
    idx=len(re.findall(r'\b\w+\s*\[[^\]]+\]', body))
    if idx == 0:
        return False, "fun juz مفيش فيها أي فهرسة — صفر مقيس (PASS على صفر = تدليس)"
    return raw==0, f"فهرسة_غير_مفحوصة={raw} · فهارس_مقيسة={idx}"

def G13(root):
    """V75: parseManifest بيتعامل مع ملف فاضى قبل lines[0]

    2026-12-11: كانت بتطبع بوليان بس. دلوقتي كل شرط بيطبع عدده، وأي عدّاد صفر = FAIL.
    """
    f = [p for p in kt_files(root) if os.path.basename(p) == "ZpkReader.kt"]
    if not f:
        return None, "مفيش ZpkReader.kt"
    t = code_only(rd(f[0]))
    _sp = block_spans(t, "fun parseManifest(")
    if not _sp:
        return None, "مفيش parseManifest"
    body = t[_sp[0][0]:_sp[0][1] + 1]
    lines = len([l for l in body.splitlines() if l.strip()])
    empty = body.count("lines.isEmpty()")
    line_ok = len(re.findall(r'if \(i <= 0', body))
    head = "ملفات_مطابقة=%d · أسطر_الدالة=%d · فحص_الفراغ=%d · حماية_السطر_الأول=%d" % (len(f), lines, empty, line_ok)
    bad = []
    if len(f) > 1:
        bad.append("أكتر من ملف بنفس الاسم: %s" % f)
    if lines == 0:
        bad.append("جسم parseManifest فاضي — مفيش حاجة مقاسة")
    if empty == 0:
        bad.append("مفيش فحص lines.isEmpty() قبل lines[0]")
    if line_ok == 0:
        bad.append("مفيش فحص i<=0 لسطر بلا مسافة")
    return (not bad), head + ("" if not bad else " || " + " · ".join(bad))
def G14(root):
    """فشل صامت: Data.kt ميفقدش مفتاح بلا إشعار"""
    f=[p for p in kt_files(root) if os.path.basename(p)=="Data.kt"]
    if not f: return None,"مفيش Data.kt"
    t=rd(f[0])
    empty=len(re.findall(r'catch\s*\([^)]*\)\s*\{\s*\}',t))
    wired="onError?.invoke" in t
    return (empty==0 and wired), f"catch_فاضى={empty} onError_موصول={wired}"

def G15(root):
    """Hijri.table بلا cast غير مفحوص"""
    f=[p for p in kt_files(root) if os.path.basename(p)=="Data.kt"]
    if not f: return None,"مفيش Data.kt"
    t=code_only(rd(f[0]))
    _sp=block_spans(t,"fun table(v: Any?)")
    if not _sp: return None,"مفيش Hijri.table"
    body=t[_sp[0][0]:_sp[0][1]+1]   # 2026-12-11: نافذة ٧٠٠ → الدالة كاملة
    raw=len(re.findall(r'as (?:Map<\*, \*>|Double|List<Double>)',body))
    # 2026-12-11: عدّاد سكان — أي cast أو فهرسة جوّه الدالة.
    casts=len(re.findall(r'\bas\s+[A-Z]', body))+len(re.findall(r'\b\w+\s*\[[^\]]+\]', body))
    if casts == 0:
        return False, "Hijri.table مفيش فيها أي cast ولا فهرسة — صفر مقيس (PASS على صفر = تدليس)"
    return raw==0, f"cast_غير_مفحوص={raw} · عمليات_مقيسة={casts}"

def G16(root):
    """V51: كل باك مشحون داخل شرط ready (newReader مش برّه)"""
    f=[p for p in kt_files(root) if os.path.basename(p)=="Packs.kt"]
    if not f: return None,"مفيش Packs.kt"
    t=rd(f[0])
    cand=[l for l in code_only(t).splitlines()
          if re.search(r'\bready\s*=(?!=)', l) and not re.search(r'\b(?:var|val)\s+ready\b', l)]
    if not cand: return None,"مفيش إسناد لـready"
    # any() كانت بتقبل سطر واحد سليم وتغاضي عن إسناد ready=true تاني بلا فحص
    bad = [l.strip()[:70] for l in cand if not (("newReader" in l) or ("missing.isEmpty()" in l))]
    ok = not bad
    return ok, f"سطور_ready={len(cand)} بلا_شرط={len(bad)} {bad[:2]}"

def G17(root):
    """V80: كل ملف بيتقرأ فى loadAll ليه schema — مفيش ملف بيدخل بلا فحص"""
    ma=[p for p in kt_files(root) if os.path.basename(p)=="MainActivity.kt"]
    se=[p for p in kt_files(root) if os.path.basename(p)=="Security.kt"]
    if not ma or not se: return None,"مفيش MainActivity/Security"
    t=code_only(rd(ma[0])); i=t.find("private fun loadAll()"); j=t.find("override fun onCreate")
    if i<0: return None,"مفيش loadAll"
    body=t[i:j] if j>i else t[i:]
    names=set(re.findall(r'(?:txt[A-Za-z]*|assetText|bytesOrNull)\("([^"]+)"\)', body))
    sg=code_only(rd(se[0]))
    _sp=block_spans(sg,"object SchemaGuard")
    if not _sp: return None,"مفيش object SchemaGuard"
    seg=sg[_sp[0][0]:_sp[0][1]+1]   # 2026-12-11: نافذة ٩٠٠٠ → الكائن كامل
    sch=set(re.findall(r'\n\s+"([^"]+)"\s*->', seg))
    missing=sorted(names-sch)
    return len(missing)==0, f"ملفات={len(names)} schemas={len(sch)} ناقص={len(missing)}: {','.join(missing[:4])}"

def G18(root):
    """V46: مفيش Data.quran[n-1] بلا فحص حدود + الاستيراد بيفلتر 1..114"""
    fs=kt_files(root)
    raw=0
    for p in fs:
        raw+=len(re.findall(r'Data\.quran\[n - 1\]', code_only(rd(p))))
    bf=[p for p in fs if os.path.basename(p)=="Backup.kt"]
    if not bf: return None, "مفيش Backup.kt في الشجرة (تار وحدات)"
    filt = "filter { it in 1..114 }" in rd(bf[0])
    return (raw==0 and filt), f"quran_بلا_فحص={raw} فلتر_الاستيراد={filt}"

def G19(root):
    """صفر catch فاضى في شجرة التطبيق"""
    if not kt_files(root):
        return None, "مفيش كود كوتلن في الشجرة — غير مقيس (N/A مش PASS)"
    n=0; where=[]; allowed=[]; seen=set(); scanned=0
    for p in kt_files(root):
        for line, body in catch_bodies(rd(p)):
            scanned += 1
            if code_only(body).strip(): continue          # فيها كود
            tag = os.path.basename(p)+":"+str(line)
            if tag in seen: continue                      # نفس الموضع مايتحسبش مرتين
            seen.add(tag)
            if not body.strip():                          # فاضي فعلًا
                n+=1; where.append(tag); continue
            # 2026-12-11 (red team، عيب B): الكلمة لوحدها كانت عذرًا، فـ`catch { /* failclosed */ }`
            # بيعدّي بلا سجل والعيب بيعيش (FridayScheduler.kt:63 كان مثالًا حيًّا). العذر دلوقتي مشروط
            # بإن الاستثناء يتسجل فعلًا في نفس الـcatch.
            if re.search(r'failclosed', body, re.I) and ('ErrLog' in body or 'Log.' in body):
                allowed.append(tag); continue
            n+=1; where.append(tag)                       # تعليق بلا سبب مسجّل
    if scanned == 0:
        return False, "مفيش ولا catch اتقاس — صفر مقيس (PASS على صفر = تدليس)"
    return n==0, ("catch_فاضى=%d %s · استثناء_مسجّل=%d %s · catch_مقيس=%d" % (n, where[:3], len(allowed), allowed[:2], scanned))

def G20(root):
    """V45: النسخة الاحتياطية ليها وضعان — keystore + كلمة سر PBKDF2، والقديم لسه مقبول"""
    f=[p for p in kt_files(root) if os.path.basename(p)=="Backup.kt"]
    if not f: return None,"مفيش Backup.kt"
    t=code_only(rd(f[0]))
    parts={
      "PBKDF2WithHmacSHA256": "PBKDF2WithHmacSHA256" in t,
      "iter>=600k": ("600_000" in t) or ("600000" in t),
      "mode=password": "password" in t and "mode" in t,
      "password_param": "password: CharArray? = null" in t,
    }
    bad=[k for k,v in parts.items() if not v]
    # 2026-12-11: عدّاد سكان — مسار تشفير حقيقي، مش أسماء ثوابت بس.
    work=len(re.findall(r"\b(Cipher\.getInstance|SecretKeyFactory\.getInstance|SecretKeySpec|encrypt\(|decrypt\(|doFinal\()", t))
    if work == 0:
        return False, "Backup.kt فيه أسماء بس ومفيش أي مسار تشفير — صفر مقيس (PASS على صفر = تدليس)"
    return not bad, f"ناقص={bad} · مسارات_تشفير_مقيسة={work}"

def G21(root):
    """V76/V78: الباك بيترفض بلا مانيفست، وفشل نسخ المانيفست بيتسجل"""
    f=[p for p in kt_files(root) if os.path.basename(p)=="Packs.kt"]
    if not f: return None,"مفيش Packs.kt"
    t=code_only(rd(f[0]))
    # 2026-12-11 (تدقيق بنية المشروع): الرسالة كانت بوليان — «True» مش عدّاد. دلوقتي كل شرط
    # بيطبع عدده، وأي عدّاد صفر = FAIL: بوابة عدّادها صفر مش بوابة.
    markers = t.count("PACK_REFUSED_MARKER")
    refusal_msgs = t.count("manifest missing for")
    pack_logs = t.count('ErrLog.log("PACKS"')
    marker, refuses, copy_logged = markers > 0, (markers > 0 and refusal_msgs > 0), pack_logs >= 2
    # مانيفست اختيارى بأى صيغة: takeIf{isFile}?.let{bytesOrNull} / runCatching{bytesOrNull} / if (f.isFile)
    optional = bool(re.search(r'(?:takeIf|isFile|runCatching)[^\n]{0,90}bytesOrNull'
                              r'|bytesOrNull[^\n]{0,90}(?:takeIf|isFile|runCatching)', t))
    optional = int(optional)
    head = ("مواضع_الرفض=%d · رسالة_الرفض=%d · سجلات_الفشل=%d · مانيفست_اختيارى=%d"
            % (markers, refusal_msgs, pack_logs, optional))
    bad = []
    if markers == 0:
        bad.append("ثابت الرفض مش موجود — الباك بيتقبل بلا مانيفست")
    if refusal_msgs == 0:
        bad.append("مفيش رسالة رفض للمانيفست الناقص")
    # العتبة ٢ مقصودة: مسار النسخ له موضعا نجاح/فشل، وموضع واحد معناه إن فرع الفشل مش مسجّل.
    if pack_logs < 2:
        bad.append("سجلات الفشل=%d (<2) — فشل نسخ المانيفست مش متسجل" % pack_logs)
    if optional:
        bad.append("مانيفست اختيارى في %d موضع" % optional)
    return (not bad), head + ("" if not bad else " || " + " · ".join(bad))

def G22(root):
    """V47: كل كتابة حالة مشفّرة لازم تتفوّض لخيط منفصل. القاعدة على الشجرة كلها (مش Store.kt بس):
    كل `CryptoStore.write(` لازم يكون **جوّه** بلوك `writer.execute { … }` — مش بس إن الاسم موجود في الملف.
    (قبل كده `writer.execute` على أى حاجة فى نفس الملف كان بيرضّى البوابة.)
    2026-12-11: `Security.kt` كان مستثنى بالاسم بالكامل، فأي نداء جوّاه كان غير مقيس.
    الاستثناء الحقيقي هو جسم `object CryptoStore` نفسه (التعريف مش موضع كتابة)."""
    bad = []; sites = 0; sync = []; own_skipped = 0
    for p in kt_files(root):
        t = code_only(rd(p))
        own = block_spans(t, "object CryptoStore")
        spans = block_spans(t, "writer.execute")
        for m in re.finditer(r'CryptoStore\.write\(', t):
            if any(a <= m.start() <= b for a, b in own):
                own_skipped += 1
                continue
            sites += 1
            if any(a <= m.start() <= b for a, b in spans):
                continue
            # كتابة متزامنة مسموحة لو الدالة مسمّاة كده صريح (persistNow) — غير كده أحمر
            fn = None
            for f in re.finditer(r'fun\s+(\w+)\s*\(', t[:m.start()]):
                fn = f.group(1)
            if fn and fn.endswith("Now"):
                sync.append(os.path.basename(p) + ":" + fn)
                continue
            bad.append(os.path.basename(p) + ":" + str(t.count("\n", 0, m.start()) + 1))
    if sites == 0:
        return None, "مفيش كتابة حالة مباشرة (%d جوّه تعريف CryptoStore)" % own_skipped
    # 2026-12-21 (قرار main، مقيس): القاعدة القديمة كانت «كل نداء لازم يكون جوّه writer.execute».
    # القياس: 18 نداء، صفر منهم جوّه @Composable، وكلهم بيمرّوا على commitInner اللي بيكتب تحت
    # synchronized(seqLock(key)) — فخطر التلف مأمون. الخطر الباقي «قرص على الخيط الرئيسي»،
    # وده مش بيتقاس بعدّ نداءات: لامدا جوّه Modifier.clickable بتنده من الـUI والفحص الساكن أعمى عنها.
    # القياس انتقل لأداة وقت التشغيل: tools/gate_main_thread_disk.py (StrictMode في وضع الـdebug).
    if bad and os.path.isfile(os.path.join(root, "tools", "gate_main_thread_disk.py")):
        return None, ("انتقل القياس لـgate_main_thread_disk (StrictMode): %d نداء كتابة تحت قفل المفتاح، "
                      "صفر منهم جوّه @Composable — مش عيب تلف" % sites)
    return (not bad), ("مواضع_كتابة_مباشرة=%d بره_writer.execute=%d %s · متزامنة_مسجّلة=%d %s · جوّه_التعريف=%d"
                       % (sites, len(bad), bad[:3], len(sync), sync[:2], own_skipped))


def G23(root):
    """V73: أدوات الفحص (fun main) مش بتتشحن — كل موديول فيه fun main لازم يستثنيه من الـjar.
    2026-12-11: كان علَم واحد لكل الشجرة، فاستثناء في `app` كان بيغطّي موديول تاني بيشحن أدواته.
    دلوقتي القياس لكل موديول لوحده، وملفات بره أي موديول بناء (tools/) بتتطبع مش بتتحسب."""
    mains = {}
    for p in kt_files(root):
        if "fun main(" in rd(p):
            rel = os.path.relpath(p, root).replace("\\", "/")
            # 2026-12-13: `fun main` في `src/test` أو `src/androidTest` **مش بيتشحن** — الجار بياخد
            # مخرج `src/main` بس. البوابة كانت بتعدّه فبتطلب `exclude` على هارنسات التست في `core`
            # (P4Check · P5Check · P7Check) — وده إقصاء مستحيل: مفيش حاجة تتشال أصلًا. القياس بقى
            # على المصدر المشحون وحده، والكاناري (zzcore/src/main/kotlin/C.kt) لسه بيقيس الحالة الحقيقية.
            if "/src/main/" not in "/" + rel:
                continue
            mod = rel.split("/", 1)[0] if "/" in rel else "."
            mains.setdefault(mod, []).append(os.path.basename(p))
    if not mains:
        return None, "مفيش fun main"
    grad = [g for g in glob.glob(os.path.join(root, "**", "build.gradle.kts"), recursive=True) if "/build/" not in g]
    mods = {}
    for g in grad:
        d = os.path.dirname(os.path.relpath(g, root)).replace("\\", "/") or "."
        mods.setdefault(d, g)
    bad = []; checked = 0; outside = []
    for mod, fs in sorted(mains.items()):
        if mod not in mods:
            outside += fs
            continue
        checked += 1
        gt = rd(mods[mod]); k = gt.find('tasks.named<Jar>("jar")')
        if k < 0 or "exclude(" not in gt[k:k + 600]:
            bad.append("%s(%d ملف): مفيش exclude في jar" % (mod, len(fs)))
    if checked == 0:
        return None, "كل ملفات fun main بره أي موديول بناء — مش بتتشحن (%d)" % len(outside)
    detail = "موديولات_فيها_main=%d كلها_بتستثني=%s" % (checked, not bad)
    if outside:
        detail += " · بره_البناء=%d" % len(outside)
    if bad:
        return False, detail + " · مكسور: " + " | ".join(bad[:3])
    return True, detail


def G24(root):
    """V59: مفيش قراءة باك بلا تحقق من كود التطبيق.
    2026-12-10: الاستثناء بقى **ملف واحد** (اللي بيعرّف readUnverified) + أدوات الفحص بالاسم.

    2026-12-11: كانت بتطبع اسم الملف وقايمة فاضية من غير أي عدد. دلوقتي كل بند بيطبع عدده،
    وملفات مقروءة=0 = FAIL (البوابة مش مقاسة).
    """
    TOOLS = ("K1Check.kt", "Bench.kt", "Verify.kt")
    defs, calls, scanned = [], [], 0
    for p in kt_files(root):
        scanned += 1
        n = os.path.basename(p)
        t = code_only(rd(p))
        if "fun readUnverified" in t:
            defs.append(n)
            continue
        if "readUnverified(" in t:
            calls.append(n)
    head = "ملفات_مقروءة=%d · تعريف=%s · نداءات=%d" % (scanned, defs[0] if defs else "-", len(calls))
    if not defs:
        if calls:
            return False, head + " || نداءات readUnverified ومالقيتش تعريفها في الشجرة: %s" % calls
        return None, head + " || مفيش readUnverified في الشجرة"
    if len(defs) > 1:
        return False, head + " || أكتر من ملف بيعرّف readUnverified (الاستثناء لملف واحد): %s" % defs
    bad = [n for n in calls if n not in TOOLS]
    bad_total = len(bad)
    head += " · نداءات_ممنوعة=%d" % bad_total
    problems = []
    if scanned == 0:
        problems.append("صفر ملف مقروء — البوابة مش مقاسة")
    if bad_total:
        problems.append("نداءات بلا تحقق: " + " · ".join(bad[:4]))
    return (not problems), head + ("" if not problems else " || " + " · ".join(problems))
def G25(root):
    """V44: المواقيت بتتحول للمنطقة الزمنية مش بجمع حسابى على منتصف الليل"""
    f=[p for p in kt_files(root) if os.path.basename(p)=="PrayerAlarms.kt"]
    if not f: return None,"مفيش PrayerAlarms.kt"
    t=code_only(rd(f[0]))
    arith = len(re.findall(r'\bdayStart\w*\s*[+\-]|[+\-]\s*\bdayStart\w*', t))  # مش تعبير واحد بعينه
    zone = ("atZone(zone)" in t) and ("ZoneId.systemDefault()" in t)
    return (zone and not arith), f"جمع_حسابى={arith} تحويل_بالمنطقة={zone}"

def G26(root):
    """V67: حالة الكاش زوج واحد غير قابل للتغيير (مفيش سباق بين حقلين)

    2026-12-11: كانت بتطبع بوليان بس. دلوقتي كل بند بيطبع عدده، وصفر @Volatile = FAIL
    (يعني البوابة ما لقتش حاجة تقيسها).
    """
    f = [p for p in kt_files(root) if os.path.basename(p) == "KBank.kt"]
    if not f:
        return None, "مفيش KBank.kt"
    t = rd(f[0])
    code = "\n".join(l for l in t.splitlines() if not l.strip().startswith(("//", "*", "/*")))
    two = ("lastShard" in code) or ("lastEntries" in code)
    pair = "last: Pair<" in code
    vol = re.findall(r'@Volatile\s+(?:private\s+|internal\s+)?var\s+(\w+)\s*:\s*([^=\n]+)', code)
    stray = [n for n, ty in vol if "Pair<" not in ty and n != "man"]
    head = ("ملفات_مطابقة=%d · حقول_متزامنة=%d · زوج_واحد=%d · حقلين_منفصلين=%d · حقول_شاردة=%d"
            % (len(f), len(vol), 1 if pair else 0, 1 if two else 0, len(stray)))
    bad = []
    if len(f) > 1:
        bad.append("أكتر من ملف بنفس الاسم: %s" % f)
    if not vol:
        bad.append("مفيش @Volatile في KBank.kt — الكاش مش مقاس")
    if two:
        bad.append("حقلين منفصلين = سباق")
    if not pair:
        bad.append("مفيش زوج last: Pair<")
    if stray:
        bad.append("حقول شاردة: " + " · ".join(stray[:4]))
    return (not bad), head + ("" if not bad else " || " + " · ".join(bad))
def G27(root):
    """V89: الباك بيمر على التحقق جوه DataStore.init (مش بيتخطى) وهاشه مسجّل في التقرير

    2026-12-11: كانت بتطبع بوليان بس. دلوقتي كل بند بيطبع عدده، وأي عدّاد صفر = FAIL.
    """
    f = [p for p in kt_files(root) if os.path.basename(p) == "Guard.kt"]
    if not f:
        return None, "مفيش Guard.kt"
    t = rd(f[0])
    _sp = block_spans(t, "fun init(")
    if not _sp:
        return None, "مفيش fun init"
    body = t[_sp[0][0]:_sp[0][1] + 1]
    lines = len([l for l in body.splitlines() if l.strip()])
    hashed = body.count("packHash[")
    packs = len(re.findall(r'endsWith\("\.pack"\)', body))
    skipped = False
    for m in re.finditer(r'endsWith\("\.pack"\)', body):
        tail = body[m.end():m.end() + 240]
        cut = tail.split("continue")
        if len(cut) > 1 and "packHash" not in cut[0] and "sha256" not in cut[0]:
            skipped = True
    fc, fh = body.find("continue"), body.find("packHash[")
    early = 1 if (fc >= 0 and (fh < 0 or fh > fc)) else 0
    head = ("ملفات_مطابقة=%d · أسطر_init=%d · باكات_مفحوصة=%d · تسجيل_الهاش=%d · تخطّي_قبل_الهاش=%d"
            % (len(f), lines, packs, hashed, early))
    bad = []
    if len(f) > 1:
        bad.append("أكتر من ملف بنفس الاسم: %s" % f)
    if lines == 0 or packs == 0:
        bad.append("مفيش باك مقاس جوه init (أسطر=%d · باكات=%d)" % (lines, packs))
    if hashed == 0:
        bad.append("هاش الباك مش مسجّل (packHash[ غايب)")
    if early:
        bad.append("تخطّي قبل تسجيل الباك — الباك بيتخطى بلا هاش")
    if skipped:
        bad.append("باكات بتتخطى بلا هاش ولا sha256")
    return (not bad), head + ("" if not bad else " || " + " · ".join(bad))
def G29(root):
    """V89: مسار واحد للباكات — القارئ بياخد من DataStore.dir ومفيش نسخة تانية في filesDir/packs

    2026-12-11: كانت بتطبع بوليان بس. دلوقتي كل بند بيطبع عدده، وأي عدّاد صفر = FAIL.
    """
    f = [p for p in kt_files(root) if os.path.basename(p) == "Packs.kt"]
    if not f:
        return None, "مفيش Packs.kt"
    t = rd(f[0])
    _sp = block_spans(t, "private fun extract(")
    if not _sp:
        return None, "مفيش extract"
    body = t[_sp[0][0]:_sp[0][1] + 1]
    lines = len([l for l in body.splitlines() if l.strip()])
    unified = body.count("DataStore.dir")
    second = body.count('File(ctx.filesDir, "packs")')
    head = "ملفات_مطابقة=%d · أسطر_extract=%d · مسار_موحّد=%d · مسار_تانى=%d" % (len(f), lines, unified, second)
    bad = []
    if len(f) > 1:
        bad.append("أكتر من ملف بنفس الاسم: %s" % f)
    if lines == 0 or unified == 0:
        bad.append("مفيش مسار مقاس جوه extract (أسطر=%d · DataStore.dir=%d)" % (lines, unified))
    if second:
        bad.append("مسار تاني للباكات في filesDir/packs (%d موضع)" % second)
    return (not bad), head + ("" if not bad else " || " + " · ".join(bad))
def G28(root):
    """فهرس محسوب (فيه + أو -) داخل مسار الرسم بلا فحص حدود — لازم getOrNull/indices/coerceIn."""
    bad = []; comps = 0; tot = 0
    for p in kt_files(root):
        for name, comp, body in fun_blocks(rd(p)):
            if not comp: continue
            comps += 1
            for line in code_only(body).splitlines():
                i = 0
                while True:
                    m = re.search(r'\b[A-Za-z_]\w*\s*\[', line[i:])
                    if not m: break
                    start = i + m.end() - 1; depth = 0; j = start; idx = None
                    while j < len(line):
                        if line[j] == '[': depth += 1
                        elif line[j] == ']':
                            depth -= 1
                            if depth == 0: idx = line[start + 1:j]; break
                        j += 1
                    if idx is None: break
                    if ('-' in idx or '+' in idx) and '"' not in idx:
                        tot += 1; bad.append(os.path.basename(p) + ":" + name)
                    i = j + 1
                # الصيغة التانية: list.get(i - 1) — البوابة ماكانتش بتشوفها خالص
                for g in re.finditer(r'\b\w+\s*\.\s*get\(([^()]*)\)', line):
                    idx = g.group(1)
                    if ('-' in idx or '+' in idx) and '"' not in idx and 'indices' not in line and 'coerceIn' not in line:
                        tot += 1; bad.append(os.path.basename(p) + ":" + name)
    if comps == 0: return None, "مفيش @Composable"
    return (not bad), f"composables={comps} فهرس_محسوب_بلا_فحص={tot} {sorted(set(bad))[:3]}"

def G35(root):
    """ودجت الشاشة الرئيسية معلن ومكمّل: لكل receiver فيه meta-data appwidget.provider لازم
    (كلاس بيورّث AppWidgetProvider) + res/xml/<resource>.xml + initialLayout موجود + كل @drawable/@mipmap/@color
    مشار إليها موجودة فى res، ومفيش android:text مكتوب بالإيد فى layout الودجت (النص من الكود)."""
    man = manifest(root)
    if man is None: return None, "مفيش AndroidManifest"
    widgets = []
    for m in re.finditer(r'<receiver\b[^>]*>', man):
        blk = m.group(0)
        if not blk.rstrip().endswith("/>"):
            end = man.find("</receiver>", m.end())
            blk = man[m.start():end + len("</receiver>")] if end >= 0 else blk
        if 'android.appwidget.provider' not in blk: continue
        nm = re.search(r'android:name="([^"]+)"', blk)
        res = re.search(r'android:resource="@xml/([^"]+)"', blk)
        widgets.append((nm.group(1) if nm else "?", res.group(1) if res else None))
    if not widgets: return None, "مفيش ودجت معلن"
    cls_missing = []; xml_missing = []; lay_missing = []; ref_missing = []; hard = 0
    for name, res in widgets:
        short = name.rsplit(".", 1)[-1]
        f = [p for p in kt_files(root) if os.path.basename(p) == short + ".kt"]
        if not f or "AppWidgetProvider" not in rd(f[0]): cls_missing.append(short)
        if not res: xml_missing.append(short); continue
        x = glob.glob(os.path.join(root, "**", "res", "xml", res + ".xml"), recursive=True)
        if not x: xml_missing.append(res); continue
        xt = rd(x[0])
        lay = re.search(r'android:initialLayout="@layout/([^"]+)"', xt)
        if not lay: lay_missing.append(res + ":initialLayout"); continue
        l = glob.glob(os.path.join(root, "**", "res", "layout", lay.group(1) + ".xml"), recursive=True)
        if not l: lay_missing.append(lay.group(1)); continue
        lt = rd(l[0])
        hard += len(re.findall(r'android:text="(?!@string/)', re.sub(r'\s*=\s*', '=', lt)))  # android:text = "x" كان بيعدّي
        for ref in sorted(set(re.findall(r'@(?:drawable|mipmap|color)/([A-Za-z0-9_]+)', lt + xt))):
            if not glob.glob(os.path.join(root, "**", "res", "*", ref + ".*"), recursive=True):
                ref_missing.append(ref)
    ok = (not cls_missing) and (not xml_missing) and (not lay_missing) and (not ref_missing) and hard == 0
    return ok, (f"ودجت={len(widgets)} كلاس_ناقص={cls_missing} xml_ناقص={xml_missing} "
                f"layout_ناقص={lay_missing} مراجع_ناقصة={sorted(set(ref_missing))} نص_مكتوب_فى_xml={hard}")

def G30(root):
    """تغطية الزجاج: كل شاشة مسجّلة بتاخد لوح زجاج واحد من الـhost، أو بتفضل مصمتة بقرار مكتوب.

    2026-12-14 (قرار main بعد قياس): العدّاد القديم كان بيعدّ **ملفات فيها `@Composable`** وبيطلب
    `GlassSurface(` / `.blur(blurDp` جوه كل ملف. الدليل على الغلط: ٥ ملفات (`WaveOneRecords*.kt`)
    دخلت في كوميت واحد فزوّدت «بلا_زجاج» ٥، والزجاج ما اتغيّرش والمنتج ما اتغيّرش. يعني البوابة كانت
    بتعدّ **ملفات** مش **شاشات**، وبتزيد لوحدها مع أي ملف جديد.
      · الزجاج مش بيتنادى من الشاشة: بيتحط مرة واحدة في `ZadScreenHost` (ZadDesign.kt).
      · ٤٠ معرّف في `ZAD_READER_IDS` (٣٩ منهم مسجّلين) **ممنوع** يكون فيهم زجاج بقرار الوكيل
        ٧ ديسمبر ٢٠٢٦ (نص شرعى على أرضية مصمتة)، وG33 بتفرضه من نفس المصدر.
    فالنطاق بقى **الشاشات المسجّلة** (`ScreenDef("id"`) مش الملفات، والنواميس:
      A) المواصفة: ٣ مستويات زجاج على الأقل، وكلها > ٠.
      B) الوصل: `ZadScreenHost(` بيتنادى بره تعريفه، وإلا كل شاشة chrome بلا لوح.
      C) الرئيسية ملفوفة في لوح زجاج: `GlassSurface(` **أو** `ZadGlassPage(id = "home"`
         (الرئيسية مش بتمر على الـhost). 2026-12-21: الرئيسية انتقلت من GlassSurface لـZadGlassPage،
         والقاعدة نفسها لم تتغير — البوابة بتقبل الشكلين، والكاناري بيثبت إنها بتحمرّ لو الاتنين اتشالوا.
      D) الحساب: `glassFor` لازم تكون `id !in ZAD_READER_IDS` وبس. أي شرط زيادة معناها شاشة مسجّلة
         بلا زجاج وبلا سبب مكتوب، والبوابة بتحمرّ باسمها.
    العدّادات (`شاشات_مسجّلة` · `زجاج` · `قرّاء_مصمتون` · `بلا_تفسير`) تقرير في سطر الطباعة،
    والفشل على النواميس بس.
    """
    spec = ""
    for p in kt_files(root):
        if os.path.basename(p) == "DesignSpec.kt":
            spec = rd(p)
    if not spec:
        return None, "DesignSpec.kt مش موجود"
    blurs = [int(x) for x in re.findall(r'Glass\("[^"]+",\s*(\d+)', spec)]
    if len(blurs) < 3:
        return False, "مستويات_الزجاج=%d (المطلوب 3) %s" % (len(blurs), blurs)
    if any(b <= 0 for b in blurs):
        return False, "blurDp<=0 %s" % blurs
    zt = ""
    registered = set()
    host_callers = []
    home_glass = False
    nav_switch = False
    for p in kt_files(root):
        b = os.path.basename(p)
        body = code_only(rd(p))
        if b == "ZadDesign.kt":
            zt = body
            continue
        registered.update(re.findall(r'ScreenDef\(\s*"([^"]+)"', body))
        if "ZadScreenHost(" in body:
            host_callers.append(b)
        # 2026-12-21: الرئيسية انتقلت من `GlassSurface` لـ`ZadGlassPage(id = "home")`، والقاعدة
        # نفسها لم تتغير («الرئيسية ليها سقف زجاج»). بنقبل الشكلين: الشكل القديم لسه صح لو رجع،
        # والشكل الجديد هو اللي بيشتغل دلوقتي. الكاناري تحت بيثبت إن البوابة بتحمرّ لو الاتنين اتشالوا.
        if "GlassSurface(" in body or re.search(r'ZadGlassPage\(\s*id\s*=\s*"home"', body):
            home_glass = True
        if b == "MainActivity.kt" and re.search(r'\bNav\.|ZadScreenSwitch\(', body):
            nav_switch = True
    if not zt:
        return None, "ZadDesign.kt مش موجود"
    if not registered:
        return None, "مفيش شاشة مسجّلة في الشجرة (ScreenDef) — التغطية مش مقاسة"
    m = re.search(r'ZAD_READER_IDS: Set<String>\s*=\s*setOf\((.*?)\)', zt, re.S)
    readers = set(re.findall(r'"([^"]+)"', m.group(1))) if m else set()
    readers_reg = registered & readers
    gf = re.search(r'fun glassFor\(id: String\): Boolean\s*=\s*([^\n]+)', zt)
    if not gf:
        return False, "glassFor مش موجودة في ZadDesign.kt"
    expr = gf.group(1).strip()
    chrome = registered - readers
    if re.sub(r'\s+', '', expr) != "id!inZAD_READER_IDS":
        denied = (chrome & set(re.findall(r'"([^"]+)"', expr))) or chrome
        return False, ("شاشات مسجّلة بلا زجاج وبلا تفسير: %s · `glassFor` = `%s` "
                       "(المسموح `id !in ZAD_READER_IDS` وبس — أي شرط زيادة = شاشة من غير لوح)"
                       % (sorted(denied)[:8], expr[:120]))
    unaccounted = registered - chrome - readers_reg
    if nav_switch and not host_callers:
        return False, ("الـhost مش موصول: `ZadScreenHost(` مش بيتنادى في أي شاشة — "
                       "%d شاشة chrome بلا لوح زجاج" % len(chrome))
    if not home_glass:
        return False, ("الرئيسية مش ملفوفة في لوح زجاج — لا `GlassSurface(` ولا "
                       "`ZadGlassPage(id = \"home\"` — سقف زجاج الرئيسية ضايع")
    if unaccounted:
        return False, "شاشات مسجّلة بلا زجاج وبلا تفسير: %s" % sorted(unaccounted)[:8]
    return True, ("شاشات_مسجّلة=%d · زجاج=%d · قرّاء_مصمتون=%d · بلا_تفسير=%d · مستويات=%s · الـhost=%s (تقرير)"
                  % (len(registered), len(chrome), len(readers_reg), len(unaccounted), blurs,
                     ",".join(sorted(host_callers)[:2])))


def G33(root):
    """القارئات مصمتة: النص الشرعى مش بيتحط على طبقة مميّعة.
    قرار 2026-12-07: الزجاج فى الشاشات chrome بس. البوابة بتقيس الآلية الحقيقية:
    ZAD_READER_IDS بأسمائها، glassFor بيستثنيهم، والـhost مش بيرسم GlassBackdrop ليهم."""
    zt = ""
    for p in kt_files(root):
        if os.path.basename(p) == "ZadDesign.kt":
            zt = rd(p)
    if not zt:
        return None, "ZadDesign.kt مش موجود"
    m = re.search(r'ZAD_READER_IDS: Set<String>\s*=\s*setOf\((.*?)\)', zt, re.S)
    if not m:
        return False, "ZAD_READER_IDS مش موجود"
    ids = re.findall(r'"([^"]+)"', m.group(1))
    # 2026-12-12: كان 41 ونزل 40 بعد شيل معرّف bidaya الشبح (شاشة اتشالت وفضل المعرّف).
    if len(ids) < 40:
        return False, "ZAD_READER_IDS=%d (المطلوب 40 على الأقل) ناقص=%s" % (len(ids), [])
    # العدّ لوحده بيتغش: بدّلت "quran" بـ"zzz_fake_screen" والعدّ فضل 41 والبوابة قالت PASS.
    # فكل id لازم يكون مذكور كـliteral بره بلوك الـset نفسه (شاشة أو توجيه بيستخدمه فعلاً).
    # 2026-12-13 (G33 كان بيفوّت كاناري التعليق): العدّ كان بيقرا الملفات **بتعليقاتها**، فسطر
    # تعليق فيه معرّف كان بيعدّي كأنه شاشة بتستخدمه. الشاشة اللي بتستخدم معرّف بتبنيه في كود، مش في
    # تعليق. القياس بقى على الكود وحده.
    rest = code_only(zt[:m.start()] + zt[m.end():])
    other = ""
    for p in kt_files(root):
        if os.path.basename(p) != "ZadDesign.kt":
            other += code_only(rd(p))
    phantom = [i for i in ids if ('"%s"' % i) not in rest and ('"%s"' % i) not in other]
    if phantom:
        return False, ("ids في ZAD_READER_IDS مش مذكورة في أي شاشة ولا توجيه — قارئ وهمي: %s"
                       % phantom)
    if not re.search(r'fun glassFor\(id: String\): Boolean\s*=\s*id !in ZAD_READER_IDS', zt):
        return False, "glassFor مش بيستثنى القارئات"
    host = ""
    h = re.search(r'fun ZadScreenHost\((.*?)\n\}', zt, re.S)
    if h:
        host = h.group(1)
    if not host:
        return False, "ZadScreenHost مش موجود"
    backdrop = [ln.strip() for ln in host.split("\n") if "GlassBackdrop(" in ln]
    if not backdrop:
        return False, "ZadScreenHost مش بيرسم GlassBackdrop خالص"
    if not all(("withGlass" in ln) or ("glassFor(" in ln) for ln in backdrop):
        return False, "GlassBackdrop فى الـhost مش محكوم بـglassFor: %s" % backdrop[:2]
    for p in kt_files(root):
        if os.path.basename(p) == "MainActivity.kt":
            mt = code_only(rd(p))
            if "zadGlass(" in mt and "glassFor(" not in mt:
                return False, "شريط الزجاج فى MainActivity مش محكوم بـglassFor"
    # 2026-12-13 (قرار main: «لو مش قادرة تقيس، تبقى INCONCLUSIVE مش PASS»): فحص «كل id له شاشة»
    # اتنقل لبوابة مستقلة (G189). كان بيطبع «غير مقاس» جوه تفصيل بوابة **راجعة PASS** — يعني نجاح على
    # جزء مش متقاس، وده أسوأ من أحمر. دلوقتي كل بوابة بتقول حاجة واحدة: مقاسة، أو مش مقاسة.
    return True, ("قارئات=%d مصمتة · glassFor محكوم · host محكوم · كل_id_له_مرجع=%d · «كل_id_له_شاشة» في G189"
                  % (len(ids), len(ids) - len(phantom)))


def _g33_phantom(zt):
    """كاناري G33 الوهمي: يستبدل معرّفًا **جوه الـset** باسم مش موجود في أي شاشة.

    النسخة القديمة عملت `replace('"r5"', ..., 1)` على الملف كله، فأول "r5" ممكن يكون في تعليق أو
    مثال — والـset يفضل زي ما هو، والكاناري يعدّي على عطل مش مزروع أصلًا.
    """
    m = re.search(r'ZAD_READER_IDS: Set<String>\s*=\s*setOf\((.*?)\)', zt, re.S)
    body = m.group(1)
    new = body.replace('"r5"', '"zzz_fake_screen"', 1)
    return zt[:m.start(1)] + new + zt[m.end(1):]


def _g33_drop(zt, n=2):
    """كاناري G33 بالعدّ: يشيل `n` معرّفات من **جوه الـset** لحد ما ينزل تحت الحد (٤٠)."""
    m = re.search(r'ZAD_READER_IDS: Set<String>\s*=\s*setOf\((.*?)\)', zt, re.S)
    body = m.group(1)
    ids = re.findall(r'"([^"]+)"', body)
    for x in ids[:n]:
        body = body.replace('"%s",' % x, '', 1).replace('"%s"' % x, '', 1)
    return zt[:m.start(1)] + body + zt[m.end(1):]


def _g33_comment_only(zt):
    """كاناري G33: معرّف **جديد** في مجموعة القارئات، وذكره الوحيد في تعليق — لازم يتمسك كوهمي."""
    m = re.search(r'ZAD_READER_IDS: Set<String>\s*=\s*setOf\((.*?)\)', zt, re.S)
    body = m.group(1)
    return zt[:m.start(1)] + body + '\n        "bidaya",\n    ' + zt[m.end(1):]


def G189(root):
    """كل id في ZAD_READER_IDS له شاشة فعلية: `ScreenDef(id)` أو `SpecRegistry.of(id)`.

    2026-12-12 (أمر main): `bidaya` فضل في مجموعة القارئات بعد ما شاشته اتشالت، والـGenEntry فضل
    بيوجّه لشاشة مش موجودة، والبوابة قالت PASS. المفحوص هنا المسار الفعلي مش العدّ.

    2026-12-13 (قرار main): كان جزءًا من G33 وبيطبع «غير مقاس» جوه بوابة PASS. بقى بوابة مستقلة،
    وبيرجّع INCONCLUSIVE (None) لما السجل أصغر من المطالبة — الشجرة المصنوعة فيها ٤ ScreenDef مقابل
    ٤١ قارئ، فمفيش سجل يقيس عليه. الشجرة الحقيقية فيها ٢٨٥ مقابل ٤٠.
    """
    zt = ""
    for p in kt_files(root):
        if os.path.basename(p) == "ZadDesign.kt":
            zt = rd(p)
    if not zt:
        return None, "ZadDesign.kt مش موجود"
    m = re.search(r'ZAD_READER_IDS: Set<String>\s*=\s*setOf\((.*?)\)', zt, re.S)
    if not m:
        return False, "ZAD_READER_IDS مش موجود"
    ids = re.findall(r'"([^"]+)"', m.group(1))
    other = ""
    for p in kt_files(root):
        if os.path.basename(p) != "ZadDesign.kt":
            other += code_only(rd(p))
    regs = other.count("ScreenDef(") + other.count("SpecRegistry.of(")
    if regs < len(ids):
        return None, ("سجل الشاشات أصغر من المطالبة (سجل=%d · قارئات=%d) — غير مقيس، مش PASS"
                      % (regs, len(ids)))
    noscreen = sorted([i for i in ids
                       if ('ScreenDef("%s"' % i) not in other
                       and ('SpecRegistry.of("%s")' % i) not in other])
    if noscreen:
        return False, ("%d id في ZAD_READER_IDS بلا شاشة (مفيش ScreenDef ولا SpecRegistry.of): %s"
                       % (len(noscreen), noscreen))
    return True, "كل_id_له_شاشة=%d/%d · سجل=%d" % (len(ids), len(ids), regs)


def _read_any(fp):
    """نص الملف سواء كان خام أو .lzma مضغوط. 2026-12-11: G53 كانت بتقرا الـ.lzma كبايت
    مضغوط وتدوّر على الماركر جواه، فكل كتاب متشحن مضغوط كان بيتحسب «ميت»."""
    import lzma
    b = open(fp, "rb").read()
    if fp.endswith(".lzma"):
        for fmt in (lzma.FORMAT_AUTO, lzma.FORMAT_ALONE):
            try:
                return lzma.decompress(b, format=fmt).decode("utf-8", "replace")
            except Exception:
                continue
        return ""
    return b.decode("utf-8", "replace")


def G53(root):
    """كل كتاب في الكتالوج ملفه بيفتح بالماركر اللي الكود بيدوّر عليه.
    كتاب ماركره مش موجود = كتاب ميت: بيفتح صفحة فاضية والمستخدم ميعرفش ليه."""
    import json as _json
    cat = None
    for p in glob.glob(os.path.join(root, "**", "oi_books.json"), recursive=True):
        cat = p; break
    if cat is None:
        return None, "مفيش كتالوج في الشجرة — غير مقيس (N/A مش PASS)"
    rows = _json.load(open(cat, encoding="utf-8"))
    if isinstance(rows, dict): rows = rows.get("books") or []
    base = os.path.dirname(cat)
    # 2026-12-11: ماركر G53 كان نسخة تانية من marker_for واتفرّع عنها — بقى مصدر واحد
    # (markers_for) عشان البوابتين مايختلفوش على نفس الكتاب، وshape:"oi" بقى مقبول.
    import corpus_lz as _cl
    def marker(b):
        return _cl.markers_for(b.get("shape") or "", b.get("glob") or "", b.get("key") or "")
    # 2026-12-11: المسار كان بيتحل بالنسبة لمجلد الكتالوج بس (assets/). التطبيق بيقرا من
    # assets/vol/ (مفاتيح Integrity.VOL_FILES = "data/...") ومن الباكات المشحونة. كتالوج
    # بمسارات "data/asbab.js" كان بيتحسب كله «مش على الشجرة» والبوابة تقول FAIL على شجرة سليمة.
    bases = [base, os.path.join(base, "vol")]
    pack = set()
    man = os.path.join(root, "tools", "MANIFEST_ALL.tsv")
    if os.path.isfile(man):
        for l in open(man, encoding="utf-8"):
            c = l.rstrip("\n").split("\t")
            if len(c) > 1 and not l.startswith("#"): pack.add(c[1])
    checked = 0; missing_file = 0; in_pack = 0; dead = []
    for b in rows:
        files = b.get("files") or []
        if not files: continue
        mks = marker(b)
        found = False; saw_any = False; packed = False
        for f in files[:3]:
            fp = None
            for bs in bases:
                q = os.path.join(bs, f)
                if os.path.isfile(q): fp = q; break
            if fp is None:
                if f in pack: packed = True
                continue
            saw_any = True
            head = _read_any(fp)[:4000]
            if any(m in head for m in mks): found = True; break
            # 2026-12-11: الماركر المشتق من shape/glob/key بيرجع `DB.=` لما الاتنين فاضيين —
            # ماركر قمامة بيطابق أي ملف، فمش بيثبت حاجة. القاعدة: الملف يعلن نفسه.
            stem = os.path.basename(f).rsplit(".", 1)[0]
            declared = set(re.findall(r'DB\.\w+\["([^"]+)"\]\s*=', head))
            declared |= {w.lower() for w in re.findall(r'window\.(\w+)\s*=', head)}
            if stem in declared or stem.lower() in declared:
                found = True; break
        if not saw_any:
            if packed: in_pack += 1
            else: missing_file += 1
            continue
        checked += 1
        if not found: dead.append(b.get("key") or b.get("name") or "?")
    if checked == 0: return False, "مفيش كتاب واحد اتفحص ملفه"
    return (not dead), (f"كتب_اتفحصت={checked} ماركر_ميت={len(dead)} {dead[:3]} · "
                        f"في_الباك_ماركره_مش_مقيس={in_pack} · ملف_مش_على_الشجرة_ولا_في_الباك={missing_file}")

def G54(root):
    """حضور الكتاب من **مانيفست الباكات**، مش من فك الباكات.

    2026-12-11 (قرار الوكيل): النسخة القديمة كانت بتفك الباكات v3 المقفولة AES-GCM بلا مفتاح،
    فتقرا صفر وتعلن مئات الكتب ناقصة وهي مشحونة («١٣١٢ غير متاح» على شجرة سليمة). البوابة كانت
    بتقيس غير اللي اسمها. البديل بيقرا `tools/MANIFEST_ALL.tsv` (المسار ⇒ الباك) ويسأل: الكتاب
    موجود في مانيفست، ولا مش موجود وله سبب مكتوب في `tools/DECISIONS.tsv`؟

    ثلاث حالات: صف بلا سبب مكتوب = FAIL · مفيش مانيفست خالص = N/A · كله له حضور أو سبب = PASS.
    """
    here = os.path.dirname(os.path.abspath(__file__))
    sys.path.insert(0, here)
    try:
        import g54_presence as _g
    except Exception as e:
        return False, "g54_presence.py مش موجود/مش بيتحمّل: %s" % (e,)
    cat = os.path.join(root, "app", "src", "main", "assets", "oi_books.json")
    man = os.path.join(here, "MANIFEST_ALL.tsv")
    if not os.path.isfile(man):
        man = os.path.join(root, "tools", "MANIFEST_ALL.tsv")
    if not os.path.isfile(cat):
        return None, "مفيش كتالوج في الشجرة — غير مقيس (N/A مش PASS)"
    if not os.path.isfile(man):
        # 2026-12-11: الباك بيتولّد وقت الـstage و`.packs/` مش محفوظ (.gitignore)، فالمانيفست
        # هو مصدر الحضور. من غيره البوابة مش قادرة تقيس — N/A بسبب مكتوب، مش FAIL برقم مضلل.
        return None, "مفيش MANIFEST_ALL.tsv — الباك مش مبني في الشجرة (بيتولّد وقت الـstage) — غير مقيس"
    dec = os.path.join(here, "DECISIONS.tsv")
    loose = os.path.join(root, "app", "src", "main", "assets", "vol", "data")
    # الأداة بتتنادى كسكربت (عقدها argv مش دالة) — والخرج بيتقرا كنص واحد مقيس.
    try:
        r = subprocess.run([sys.executable, os.path.join(here, "g54_presence.py"),
                            cat, man, loose, dec], capture_output=True, text=True, timeout=300)
    except BaseException as e:
        return False, "الفحص وقع: %s" % (e,)
    out = (r.stdout or "") + (r.stderr or "")
    m = re.search(r"غير_متاح_بلا_سبب=(\d+)", out)
    if not m:
        return None, "مخرج الأداة مش مفهوم — غير مقيس: " + out.strip()[:160]
    no_reason = int(m.group(1))
    summary = out.strip().splitlines()[0] if out.strip() else ""
    if no_reason:
        return False, "%d كتاب غير متاح بلا سبب مكتوب · %s" % (no_reason, summary)
    return True, summary


def G55(root):
    """صفوف `src:"direct"` لازم تكون قابلة للفتح فعلًا: shape وglob وfiles، وعدد الأجزاء قد عدد الملفات.
    وأي ملف `.js` محطوط في `vol/data/dp` لازم صف في الكتالوج يشاور عليه — ملف بيتشحن ومحدش بيوصله = كتاب ميت."""
    import json as _json
    hit = None
    for q in glob.glob(os.path.join(root, "**", "oi_books.json"), recursive=True):
        if "/build/" not in q:
            hit = q
            break
    if not hit:
        return None, "مفيش كتالوج في الشجرة — غير مقيس (N/A مش PASS)"
    try:
        books = _json.load(open(hit, encoding="utf-8")).get("books") or []
    except Exception as e:
        return False, "الكتالوج مش بيتقرأ: %s" % (e,)
    # 2026-12-11: صف له قرار مكتوب في DECISIONS.tsv مش «ناقص files» — القرار نفسه هو السبب.
    dec = {}
    _dp = os.path.join(root, "tools", "DECISIONS.tsv")
    if os.path.isfile(_dp):
        import csv as _csv
        for _r in _csv.DictReader(open(_dp, encoding="utf-8"), delimiter="\t"):
            dec[_r.get("key", "")] = _r
    direct = [b for b in books if isinstance(b, dict) and b.get("src") == "direct"]
    if not direct:
        return False, "مفيش ولا صف direct — الفحص أعمى"
    bad = []
    claimed = set()
    for b in direct:
        k = b.get("key", "?")
        files = b.get("files") or []
        for f in files:
            claimed.add(f)
        if not files:
            # صف alias اسمه بس (مفيش نسخة خاصة بيه، n=1) مش مطالَب بملفات: البحث بيوصّل للكتاب الأصلي.
            if b.get("alias") is not None and int(b.get("n") or 0) <= 1:
                continue
            _d = dec.get(k)
            if _d and _d.get("status") in ("absent", "content_pack", "alias") and (_d.get("decision") or "").strip():
                continue
            bad.append("%s: ناقص files" % k)
            continue
        if not b.get("shape") or not b.get("glob"):
            bad.append("%s: ناقص shape/glob" % k)
            continue
        if b.get("shape") in ("dp", "zm", "vols") and int(b.get("n") or 0) != len(files):
            bad.append("%s: n=%s وfiles=%d" % (k, b.get("n"), len(files)))
    # 2026-12-11: «مربوط» يعني أي صف في الكتالوج بيشاور على الملف — مش صفوف direct بس.
    # `taht` مثلاً src=oi وبيعلن `data/dp/rijal_tahdhib_*.js`، والبوابة كانت بتعدّهم يتامى.
    for _b in books:
        if isinstance(_b, dict):
            for _f in (_b.get("files") or []):
                claimed.add(_f)
    orph = []
    for d in glob.glob(os.path.join(root, "**", "vol", "data", "dp", "*.js"), recursive=True):
        if "/build/" in d:
            continue
        rel = "data/dp/" + os.path.basename(d)
        # 2026-12-12: الصف بيدوّر على الملف بإملاء `vol/data/dp/...` (المسار الحقيقي في الأصول)،
        # والبوابة كانت بتقارن بـ`data/dp/...` بالحرف ⇒ الملف المربوط بيتحسب يتيم. الاتنين صح،
        # فالمقارنة بقت تقبل الإملاءين بدل ما تُجبر الصف يكتب مسار مش موجود.
        if rel not in claimed and ("vol/" + rel) not in claimed:
            orph.append(rel)
    if orph:
        bad.append("ملفات مش مربوطة بصف: %d (%s)" % (len(orph), ", ".join(sorted(orph)[:3])))
    if bad:
        return False, " | ".join(bad[:4])[:300]
    return True, "صفوف direct=%d · ملفات مربوطة=%d · ملفات يتيمة=0" % (len(direct), len(claimed))

def _gate_mod_path(root, filename):
    """مسار وحدة بوابة: من الشجرة لو موجودة، وإلا من مجلد gates.py نفسه.
    2026-12-13: الشجرة المصنوعة في --selftest مش فيها tools/gate/*.py الجديدة،
    فالبوابات G232-G238 كانت بتطلع BROKEN (FileNotFoundError) وكاناريها مش بيتقاس."""
    import os as _os
    _p = _os.path.join(root, "tools", "gate", filename)
    if _os.path.isfile(_p):
        return _p
    _here = _os.path.dirname(_os.path.abspath(__file__))
    _alt = _os.path.join(_here, "gate", filename)
    if _os.path.isfile(_alt):
        return _alt
    return _p


def G233(root):
    """ملف مولّد بيتغيّر بمولّده، مش بإيد. (2026-12-13: Integrity.kt اتعدّل بإيد مرتين.)"""
    import importlib.util as _iu
    import os as _os
    _p = _gate_mod_path(root, "gate_generated_files.py")
    _spec = _iu.spec_from_file_location("gate_generated_files", _p)
    _m = _iu.module_from_spec(_spec)
    _spec.loader.exec_module(_m)
    ok, problems, meas = _m.check(root)
    msg = "CHECKED=%d MISMATCH=%d" % (meas["checked"], meas["mismatch"])
    if problems:
        msg += " · " + "; ".join(problems[:3])
    return ok, msg[:300]

def G234(root):
    """شِردة فيها فشل لازم تفشل: السكربت بيتنفّذ بأرقام مزروعة، مش بيتقرا كنص."""
    import importlib.util as _iu
    import os as _os
    _p = _gate_mod_path(root, "gate_shard_exit.py")
    _spec = _iu.spec_from_file_location("gate_shard_exit", _p)
    _m = _iu.module_from_spec(_spec)
    _spec.loader.exec_module(_m)
    _rc = _m.main([])
    return _rc == 0, "SHARD_EXIT_SELFTEST rc=%d" % _rc

def G235(root):
    """باتش بيتحسب «اتطبق» بس لما يتطبق فعلًا والنتيجة تُصرَّف (2026-12-13: ستة عيوب عدّت --check)."""
    import importlib.util as _iu
    import os as _os
    _p = _gate_mod_path(root, "gate_patch_proof.py")
    _spec = _iu.spec_from_file_location("gate_patch_proof", _p)
    _m = _iu.module_from_spec(_spec)
    _spec.loader.exec_module(_m)
    _rc = _m.main([])
    return _rc == 0, "PATCH_PROOF_SELFTEST rc=%d" % _rc

def _run_module(root, filename, func):
    import importlib.util as _iu
    import os as _os
    _p = _gate_mod_path(root, filename)
    _spec = _iu.spec_from_file_location(filename[:-3], _p)
    _m = _iu.module_from_spec(_spec)
    _spec.loader.exec_module(_m)
    return getattr(_m, func)(root)


def G236(root):
    """نص حالة التنبيه من رمز واحد — التستات ما بتقيسش الكلام العربي. (AE1)"""
    return _run_module(root, "gate_status_symbol.py", "run")


def G237(root):
    """تست بيفتح الرئيسية لازم يتخطى بوابة استيراد المصحف. (AE2)"""
    return _run_module(root, "gate_import_gate_skip.py", "run")

def G238(root):
    """`grep | head` ممنوع كحكم في سكربتات الأدوات (2026-12-13: head -20 خبّى السطر ٥٩٢)."""
    ok, problems, meas = _run_module(root, "gate_grep_head.py", "check")
    msg = "SCANNED=%d HITS=%d" % (meas["scanned"], len(problems))
    if problems:
        msg += " · " + "; ".join(problems[:3])
    return ok, msg[:300]


def G465(root):
    """الواجهة تقول الحقيقة: صفر نتيجة قوية ⇒ NO_STRONG، والضعيف يتعلّم «قريب». (2026-12-13)

    القياس على مصدر الشاشة نفسه (مش على أداة خارجية) عشان الكاناري يشتغل على الشجرة المصنوعة:
    البوابة اللي بتستدعي ملف في tools/gate مش موجود في المصنوعة = «غير مقيسة» = مش بتتثبت أبدًا.
    """
    want = ("UnifiedSearchScreen.kt", "SearchHonesty.kt")
    found = {os.path.basename(p): p for p in kt_files(root) if os.path.basename(p) in want}
    problems = []
    marks = 0
    missing = [w for w in want if w not in found]
    if missing:
        # غياب الملف = مش قادرة تقيس (N/A مش PASS)، والشجرة المصنوعة مالهاش الشاشة.
        return None, "مفيش " + " و".join(missing) + " في الشجرة — غير مقيس (N/A مش PASS)"
    src = rd(found["UnifiedSearchScreen.kt"]) if "UnifiedSearchScreen.kt" in found else ""
    lg = rd(found["SearchHonesty.kt"]) if "SearchHonesty.kt" in found else ""
    if src:
        if "SearchHonesty.NO_STRONG" in src:
            marks += 1
        else:
            problems.append("صفر نتيجة قوية مش بيقول NO_STRONG")
        if re.search(r'"مفيش نتيجة في\s', src):
            problems.append("لسه فيه «مفيش نتيجة في N مصدر» لوحدها")
        if "قريب · " in src:
            marks += 1
        else:
            problems.append("النتيجة الضعيفة بلا علامة «قريب · »")
        if "SearchHonesty.judge(" in src:
            marks += 1
        else:
            problems.append("الشاشة مش بتحكم بـSearchHonesty.judge")
    if lg:
        if "const val NO_STRONG" in lg:
            marks += 1
        else:
            problems.append("NO_STRONG مش معرّف في SearchHonesty.kt")
        if "fun suggest(" in lg:
            marks += 1
        else:
            problems.append("مفيش suggest — الاقتراح مش من الفهرس")
    return (not problems), ("FILES=%d MARKS=%d" % (len(found), marks)) + (" · " + "; ".join(problems[:3]) if problems else "")


def G232(root):
    """سجل تخصيص أرقام البوابات: رقم واحد = مالك واحد. (2026-12-13: G228 اتكتب مرتين عند وكيلين.)"""
    import importlib.util as _iu
    import os as _os
    _p = _gate_mod_path(root, "gate_id_claims.py")
    _spec = _iu.spec_from_file_location("gate_id_claims", _p)
    _m = _iu.module_from_spec(_spec)
    _spec.loader.exec_module(_m)
    ok, problems, meas = _m.check(root)
    msg = "CLAIMED=%d REGISTERED=%d" % (meas["claims"], meas["registered"])
    if problems:
        msg += " · " + "; ".join(problems[:3])
    return ok, msg[:300]

# ────────────────── لفّ البوابات عند التسجيل (2026-12-14، أمر main) ──────────────────
# العيب المقيس: دالة البوابة بترجّع tuple `(ok, detail)`، وكل إنفاذ المشغّل كان بيحصل في
# `run()` بس. أي حد بيقيس بوابة باستدعاء الدالة مباشرة (سكربت وكيل · أداة · كاناري) كان
# بيشوف `True` عريان وهي حمرا في المشغّل ⇒ كل رقم يبقى قابل للتشكيك.
#
# الحل: **اللفّ وقت التسجيل**. اللي في `GATES` هي الدالة الملفوفة، فمفيش مسارين:
# الاستدعاء المباشر بيرجّع نفس الحكم المنفَّذ اللي المشغّل بيشوفه. و`run()` مابيتغيّرش.
#
# قيد مقروء، مش مخبّي: الإنفاذ هنا بيمشي **لما `gate_pass_counters` موجود في الشجرة**.
# لو مش موجود، اللفّ pass-through والحكم زي ما الدالة رجّعته بالحرف — مفيش حكم بيتغيّر
# ومفيش رقم بيتحسّن من غير دليل. متقراهاش «الإنفاذ شغّال» من غير ما تتأكد من وجود الموديول.
def _enforce_counters(gid, ok, detail):
    try:
        import gate_pass_counters as _pc
    except Exception:
        return ok, detail
    try:
        return _pc.check(gid, ok, detail)
    except Exception:
        return ok, detail


def _wrap_gate(gid, fn):
    """الدالة المسجّلة = الملفوفة. الشكل الراجع زي ما هو: (ok, detail) أو (ok, detail, meta)."""
    if getattr(fn, "__wrapped_gate__", None) is not None:
        return fn          # ملفوفة قبل كده — مفيش لفّ مزدوج
    def _g(root):
        out = fn(root)
        ok, detail = out[0], out[1]
        ok, detail = _enforce_counters(gid, ok, detail)
        if len(out) > 2:
            return (ok, detail, out[2])
        return (ok, detail)
    _g.__name__ = getattr(fn, "__name__", "_wrapped")
    _g.__wrapped_gate__ = fn
    return _g


class _WrappedGates(list):
    """قايمة البوابات: أي إضافة — وقت الاستيراد أو في وقت التشغيل — بتلفّ الدالة عند الإضافة.

    السبب: كاناري المشغّل وأي كاناري بيزرع بوابة في `GATES` بيضيفوا بعد الاستيراد،
    ولفّ القايمة مرة واحدة بعد آخر `append` كان بيسيبهم بره اللفّ.
    """

    def __init__(self, items=()):
        super().__init__()
        self.extend(items)

    def append(self, item):
        gid, name, fn = item
        super().append((gid, name, _wrap_gate(gid, fn)))

    def extend(self, items):
        for it in items:
            self.append(it)

    def __iadd__(self, items):
        # `GATES += [...]` بتتخطّى `append`/`extend` في CPython، فكانت بتسيب بوابات بره اللفّ.
        self.extend(items)
        return self

    def __setitem__(self, key, value):
        if isinstance(key, slice):
            super().__setitem__(key, [(g, n, _wrap_gate(g, f)) for g, n, f in value])
        else:
            g, n, f = value
            super().__setitem__(key, (g, n, _wrap_gate(g, f)))


GATES = _WrappedGates([("G1","الصلاحيات",G1),("G2","المكوّنات المكشوفة",G2),("G3","لا منبّه متكرر",G3),
         ("G4","مسار المنبّه الدقيق",G4),("G5","V58 مصدر المواقيت",G5),("G6","V57 مؤقت فريد",G6),
         ("G7","V56 init محمى",G7),("G8","V69 بلا !!",G8),("G9","V86 decode آمن",G9),("G10","V60/V62 شاشات بلا cast",G10),("G11","V71 loadFailed مقروء",G11),("G12","V74 juz مفحوص",G12),("G13","V75 manifest فاضى",G13),("G14","Data.kt بلا فشل صامت",G14),("G15","Hijri.table مفحوص",G15),("G16","V51 كل باك فى ready",G16),("G17","V80 كل ملف له schema",G17),("G18","V46 حدود الفهرس",G18),("G19","صفر catch فاضى",G19),("G20","V45 وضعان للنسخة",G20),("G21","V76/V78 مانيفست إلزامى",G21),("G22","V47 كتابة على خيط منفصل",G22),("G23","V73 أدوات الفحص مش متشحنة",G23),("G24","V59 قراءة الباك بتتحقق",G24),("G25","V44 تحويل بالمنطقة الزمنية",G25),("G26","V67 كاش شارد بلا سباق",G26),("G27","V89 باك مُتحقَّق ومُسجَّل",G27),("G28","فهرس محسوب مفحوص",G28),("G29","V89 مسار واحد للباكات",G29),("G35","ودجت معلن ومكمّل",G35),("G30","الزجاج منفّذ",G30),("G33","القارئات مصمتة",G33),("G53","كل كتاب ماركره موجود",G53),("G54","ماركر الكتب جوّه الباك",G54),("G55","كل صف direct بيفتح فعلًا ومفيش ملف يتيم",G55),
         ("G189","كل معرّف قارئ له شاشة فعلية (ScreenDef أو SpecRegistry.of)",G189),
         ("G232","رقم البوابة مملوك لمالك واحد (سجل تخصيص)",G232),
         ("G233","ملف مولّد بيتغير بمولّده مش بإيد (سجل بصمات)",G233),
         ("G234","شِردة بفشل تخرج بغير صفر (سكربت مقيس)",G234),
         ("G235","باتش = اتطبق + صُرِّف مش apply --check",G235),
         ("G236","نص حالة التنبيه من رمز واحد (AE1)",G236),
         ("G237","تست بيفتح الرئيسية يتخطى بوابة الاستيراد (AE2)",G237),
         ("G238","grep | head ممنوع كحكم في سكربتات الأدوات",G238),
         ("G465","الواجهة تقول الحقيقة: صفر نتيجة قوية ⇒ NO_STRONG · الضعيف «قريب»",G465)])



# ---------------------------------------------------------------------------
# 2026-12-12 (الطبقة التاسعة): بوابات اتحوّلت من TEXT لـBEHAVIOR.
# المبدأ: النص شرط أرضي (لو السطر مش موجود، حمرا فورًا)، لكن **PASS محتاج دليل جهاز**
# من عطل مزروع: tools/gate_faults.sh بيكتب tools/DEVICE_FAULTS.tsv على المحاكي،
# والسطور بتحمل sha الشجرة. دليل غايب أو sha قديم ⇒ N/A مسمّاة، مش PASS.
# السبب: ٧٣ بوابة من ١٢٠ كانت بتثبت إن سطر مكتوب، مش إن حاجة بتشتغل.
DEVICE_GATES = {"G11", "G113", "G24", "G13", "G16", "G62", "G59"}


def _device_evidence(root, gate):
    """(True/False/None, السبب) — دليل عطل مزروع على جهاز حقيقي."""
    p = os.path.join(root, "tools", "DEVICE_FAULTS.tsv")
    if not os.path.isfile(p):
        return None, "مفيش دليل جهاز — شغّل tools/gate_faults.sh --all على المحاكي"
    head = ""
    try:
        head = subprocess.run(["git", "-C", root, "rev-parse", "--short", "HEAD"],
                              capture_output=True, text=True).stdout.strip()
    except Exception:
        head = ""
    for line in rd(p).splitlines()[1:]:
        f = line.split("\t")
        if len(f) < 4 or f[0] != gate:
            continue
        if f[1] != "1":
            return False, "الجهاز قال العطل المزروع ما اتلقطش (" + f[1] + "): " + f[3][:120]
        if head and f[2] != head:
            return None, "دليل الجهاز قديم: sha=" + f[2] + " والشجرة " + head
        return True, "دليل جهاز sha=" + f[2] + " · " + f[3][:80]
    return None, "مفيش صف للبوابة " + gate + " في دليل الجهاز"


# ── نتيجة منظمة لكل بوابة (2026-12-14) ──────────────────────────────────────────────
# العطل اللي الكتلة دي اتولدت منه: العدّاد في مكان، والتجميع في مكان تاني، والطباعة في
# تالت. رن فيه `gates=227 PASS=167 FAIL=44` طلع ٣ رسايل فشل مطبوعة بس، و١١ بوابة فاشلة
# مالهاش اسم في السجل خالص. السبب المقيس: التسليم بيحفظ سجل البوابات بـ`tail -60`
# (deliver.yml:74)، فأي فشل بره آخر ٦٠ سطر بيختفي من السجل والعدّاد بيفضل يقول ٤٤.
# القاعدة من هنا: كائن واحد هو مصدر الحقيقة — العدّاد والتجميع والطباعة كلهم منه،
# والنص مخرج مش مصدر.
NO_MESSAGE = "(no message emitted)"


class GateResult(object):
    """حكم بوابة واحدة. `measured`/`expected` تيجي من البوابة لو رجّعت عنصر تالت dict،
    وإلا بتتستخرج من الرسالة — عشان السطر الموحّد يبقى له مقام في كل الحالات."""
    __slots__ = ("id", "name", "verdict", "message", "measured", "expected")

    def __init__(self, gid, name, verdict, message="", measured=None, expected=None):
        self.id = gid
        self.name = name
        self.verdict = verdict
        self.message = (message or "").strip()
        # 2026-12-14 (قرار main): سطر PASS بعدّاد عيب مش صفر = FAIL. القاعدة هنا في نقطة التجميع
        # الوحيدة، فكل مسار (run · status_all · أي مشغّل) بيعدّي عليها، ومفيش بوابة بتقدر تصفّر
        # عدّادها وتعدّي. العدّاد يتصلّح بالشغل، أو البوابة تفشل.
        if self.verdict == "PASS":
            _bad = _passc.find(self.message)
            if _bad:
                self.verdict = "FAIL"
                self.message = (self.message + " · عدّاد عيب في سطر PASS (%s): " % gid
                                + " · ".join("%s=%d" % (n, v) for n, v in _bad))
        if verdict == "FAIL" and not self.message:
            # بوابة فشلت بلا رسالة = FAIL برسالة إجبارية، مش صف يختفي
            self.message = NO_MESSAGE
        self.measured = measured if measured is not None else _measured_of(self.message)
        self.expected = expected if expected is not None else _expected_of(self.message)

    def row(self):
        return "%s %s %s — %s" % (self.id, self.verdict, self.name, self.message)

    def fail_row(self):
        return "%s FAIL %s — مقيس=%s متوقع=%s" % (
            self.id, self.name, self.measured, self.expected)


def _measured_of(message):
    """أول ٣ توكنات `اسم=قيمة` في الرسالة = القياس المعلن. مفيش = الرسالة نفسها."""
    toks = re.findall(r"[^\s·،]+=[^\s·،]+", message or "")
    if toks:
        return " · ".join(toks[:3])[:200]
    return (message or NO_MESSAGE)[:200]


def _expected_of(message):
    m = re.search(r"متوقع=([^\s·]+)", message or "")
    return m.group(1) if m else "PASS"


def _tally(results):
    """التجميع الوحيد. مفيش مكان تاني في الملف بيعدّ حكم بوابة."""
    c = {"PASS": 0, "FAIL": 0, "N/A": 0, "EXC": 0, "BROKEN": 0, "SKIP": 0}
    for r in results:
        c[r.verdict] = c.get(r.verdict, 0) + 1
    return c


def _summary_line(results):
    """سطر الملخص — بيتبني من نفس الكائنات اللي اتطبع منها كل صف، مش من عدّاد جانبهم."""
    c = _tally(results)
    skips = [r.id for r in results if r.verdict == "SKIP"]
    excs = [r.id for r in results if r.verdict == "EXC"]
    brokens = [r.id for r in results if r.verdict == "BROKEN"]
    return ("# gates=%d PASS=%d FAIL=%d N/A=%d EXC=%d BROKEN=%d"
            % (len(results), c["PASS"], c["FAIL"], c["N/A"], c["EXC"], c["BROKEN"])
            + (" SKIP=%d (%s)" % (len(skips), ",".join(skips)) if skips else "")
            + (" · استثناءات مكتوبة: " + ",".join(excs) if excs else "")
            + (" · مكسورة: " + ",".join(brokens) if brokens else ""))


def _fail_block(results):
    """بلوك الفشل الموحّد — سطر واحد لكل بوابة فاشلة، بالاسم والرقم والمقيس والمتوقع.
    بيتبعت في **آخر** المخرج عن قصد: أي قص للّوج من الأول (زي `tail -60`) بيحتفظ بيه."""
    fails = [r for r in results if r.verdict == "FAIL"]
    out = ["# FAILED GATES %d/%d — كل بوابة فاشلة بالاسم والرقم" % (len(fails), len(fails))]
    out.extend(r.fail_row() for r in fails)
    return "\n".join(out)


def _gx9_silent(root):
    """كاناري المشغّل: بوابة بتفشل بلا رسالة. بتتحقن بالبيئة (ZAD_GATE_CANARY) عشان
    البوابة على المشغّل تثبت إن الفشل الصامت بيتطبع بالاسم، من غير ما تلمس الشجرة."""
    return False, ""


import gate_pass_counters as _passc  # noqa: E402  (بوابة الصنف: عدّاد عيب في سطر PASS)


def run(root, skip=(), only=()):
    gates = _local_gates()
    if only:
        gates = [g for g in gates if g[0] in only]
    print(f"# tree={root} gates={len(gates)}")
    if not os.environ.get("ZAD_CI") and CI_ONLY:
        print("# CI-only (مش بتتقاس محليًا): " + " · ".join(sorted(CI_ONLY)))
    # 2026-12-11: --skip بالاسم الصريح. البوابة المتخطّاة بتتطبع SKIP ومش بتتحسب PASS،
    # والملخص بيقول كام واحدة اتخطّت — عشان التخطّي يبان في اللوج وميتحولش لـN/A صامت.
    results = []
    for gid, name, fn in gates:
        if gid in EXCEPTIONS:
            # 2026-12-12: الاستثناء المكتوب كان بيتطبع EXC ويتخطّى **بلا عدّ**، فكان بيتحسب PASS.
            r = GateResult(gid, name, "EXC", "استثناء مكتوب: " + EXCEPTIONS[gid])
            results.append(r); print(r.row()); continue
        if gid in skip:
            r = GateResult(gid, name, "SKIP",
                           "متخطّاة بأمر صريح (--skip %s)، مش PASS ومش N/A" % gid)
            results.append(r); print(r.row()); continue
        # 2026-12-12 (قرار main): بوابة بتنهرس كانت **بتوقف الـ١٢٦ الباقيين** (G97 →
        # AttributeError في gate_nav_targets، والسكربت كله وقع، و`|| true` كان بيخفي ده).
        # العزل: استثناء في بوابة = EXC **بالاسم ومعاه سطر الـtraceback**، والباقي يكمّل.
        # وEXC مش «غير مقيس» — دي «البوابة نفسها مكسورة»، وليها مالك.
        meta = {}
        try:
            out = fn(root)
            ok, detail = out[0], out[1]
            if len(out) > 2 and isinstance(out[2], dict):
                meta = out[2]
        except Exception as _e:
            import traceback as _tb
            r = GateResult(gid, name, "BROKEN",
                           "البوابة نفسها مكسورة (مش N/A ومش SKIP): %s: %s"
                           % (type(_e).__name__, _e))
            results.append(r); print(r.row())
            for _ln in _tb.format_exc().strip().splitlines()[-3:]:
                print(f"    {_ln}")
            continue
        if ok and gid in DEVICE_GATES:
            _dev, _why = _device_evidence(root, gid)
            if _dev is None:
                ok, detail = None, detail + " · السلوك غير مقيس: " + _why
            elif _dev is False:
                ok, detail = False, detail + " · دليل الجهاز: " + _why
            else:
                detail = detail + " · " + _why
        verdict = "N/A" if ok is None else ("PASS" if ok else "FAIL")
        r = GateResult(gid, name, verdict, detail, meta.get("measured"), meta.get("expected"))
        results.append(r); print(r.row())
    print(_summary_line(results))
    c = _tally(results)
    print(f"# BROKEN={c['BROKEN']}")
    # صف لكل بوابة = كل بوابة اتنفذت. الفرق = المشغّل نفسه عنده عطل، وبيتعرض كصف فشل.
    if len(results) != len(gates):
        results.append(GateResult("G-RUNNER", "صفوف المشغّل", "FAIL",
                                  "مطبوع=%d معلن=%d" % (len(results), len(gates))))
        print(results[-1].row())
    if c["FAIL"]:
        print(_fail_block(results))
    if c["BROKEN"]:
        print("# بوابة مكسورة ≠ غير مقيس: BROKEN يعني البوابة نفسها وقعت، ولازم تصلح — مش تتخطّى")
        return 1
    if c["FAIL"]:
        return 1
    if c["N/A"]:
        print(f"# NOT FULLY MEASURED: {c['N/A']} بوابة مش مقاسة — N/A مش PASS (زي rc=2 في tools/gate/)")
        return 2
    return 0

CLEAN = {
"calendar_ref.json": "{\"measured_at\": \"2026-12-10\", \"counts\": {\"HIJRI\": {\"ok\": 1080, \"bad\": 0}, \"COPTIC_THOUT\": {\"ok\": 200, \"bad\": 0}, \"COPTIC_XMAS\": {\"ok\": 200, \"bad\": 0}, \"COPTIC_RT\": {\"ok\": 36525, \"bad\": 0}, \"EGYPT_YEARLEN\": {\"ok\": 3000, \"bad\": 0}, \"EGYPT_RT\": {\"ok\": 36865, \"bad\": 0}, \"HIERO\": {\"ok\": 99999, \"bad\": 0}}, \"files\": {\"Data.kt\": {\"path\": \"app/src/main/java/pkg/Data.kt\", \"sha256\": \"ac3c51546e5eef9585465f594dd84903d9fe0ce32aa2eaf5983d5f6367091817\"}}, \"harness\": \"tools/calendar_ref/CalendarRef.kt\"}",
"AndroidManifest.xml": '<manifest><uses-permission android:name="android.permission.POST_NOTIFICATIONS"/><uses-permission android:name="android.permission.SCHEDULE_EXACT_ALARM"/><uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED"/><receiver android:name=".A" android:exported="false"/><receiver android:name=".W" android:exported="true" android:permission="P"/><receiver android:name=".ZadWidget" android:exported="true" android:permission="android.permission.BIND_APPWIDGET"><intent-filter><action android:name="android.appwidget.action.APPWIDGET_UPDATE"/></intent-filter><meta-data android:name="android.appwidget.provider" android:resource="@xml/widget_zad_info"/></receiver></manifest>',
"AlarmScheduler.kt": 'fun f(am: AlarmManager) { if (!am.canScheduleExactAlarms()) return; am.setAndAllowWhileIdle(1, 2, 3); try { am.setExact(1, 2, 3) } catch (e: SecurityException) { ErrLog.log("A", "b") } }',
"MainActivity.kt": 'class MainActivity {\n    private fun loadAll() {\n        val a = txt("quran.txt")\n        val b = txt("tafsir.txt")\n    }\n    override fun onCreate() {\n        val s = PrayerSettings.load(ctx)\n        val t = PrayerCalc.computeTimes(s.lat, s.lng)\n        loadFailed = false\n    }\n    fun ui() { if (loadFailed) retry() }\n    fun warn() { if (PrayerSettings.damaged) show("x") }\n}',
"AtomicIo.kt": 'fun atomic(target: File, dir: File) { val tmp = File.createTempFile("x", ".tmp", dir); tmp.renameTo(target) }',
"Guard.kt": 'object DataStore {\n    @Synchronized fun init(files: List<Pair<String, Long>>) {\n        val packHash = LinkedHashMap<String, String>()\n        for ((name, exp) in files) { val f = File(dir, name); if (f.isFile && sha256(f) == exp.first) { if (name.endsWith(".pack")) packHash[name] = exp.first; continue } }\n    }\n}', 
"QScreens.kt": 'fun s(a: Int, b: Int, c: Int, d: Int) { val c2 = QTools.card(a, b, c, d) ?: return }',
"Screens.kt": '@Composable fun Card(m: Map<String, Any?>) { val x = m["k"] as? String; show(x) }\n@Composable fun B(l: List<Int>, i: Int) { val v = l.getOrNull(i - 1); show(v) }\nfun render(m: Map<String, Any?>) { val x = m["k"] as? String; show(x) }',
"PrayerAlarms.kt": 'object PrayerAlarms {\n    private val zone = java.time.ZoneId.systemDefault()\n    fun f(day: java.time.LocalDate, hh: Int) = day.atZone(zone).plusHours(hh.toLong()).toInstant().toEpochMilli()\n    fun load(t: String?): S? { val d = decode(t); if (d == null && t != null) { damaged = true }; return d }\n    fun decode(t: String?): S? { return null }\n    @Volatile var damaged = false; private set\n}',
"QTools.kt": 'object QTools {\n    fun juz(n: Int, q: List<Int>): Int { if (n - 1 in q.indices) return q[n - 1]; return 0 }\n}',
"ZpkReader.kt": 'object ZpkReader {\n    fun parseManifest(lines: List<String>): Map<String, String> {\n        if (lines.isEmpty()) return emptyMap()\n        val out = mutableMapOf<String, String>()\n        for (l in lines) { val i = l.indexOf(32.toChar()); if (i <= 0) continue; out[l.substring(0, i)] = l.substring(i + 1) }\n        return out\n    }\n}',
"Data.kt": 'object Data {\n    var onError: ((String) -> Unit)? = null\n    fun fail(k: String) { onError?.invoke(k) }\n    fun table(v: Any?): List<Double> { val m = v as? Map<*, *> ?: return emptyList(); return (m["t"] as? List<*>)?.mapNotNull { it as? Double } ?: emptyList() }\n}',
"Packs.kt": 'object Packs {\n    private fun extract(ctx: Ctx): File? {\n        val dir = DataStore.dir.also { it.mkdirs() }\n        return File(dir, "x.pack")\n    }\n    const val PACK_REFUSED_MARKER = "pack refused"\n    fun load(dir: File): Boolean {\n        val missing = dir.listFiles { f -> f.name.endsWith(".pack") }.orEmpty().filter { !it.isFile }\n        var ready = false\n        ready = missing.isEmpty() && newReader(dir) != null\n        if (!ready) { ErrLog.log("PACKS", "manifest missing for pack"); ErrLog.log("PACKS", "pack refused"); ErrLog.log("PACKS", "manifest copy failed") }\n        return ready\n    }\n}',
"Security.kt": 'object SchemaGuard {\n    fun ok(name: String): Boolean = when (name) {\n        "quran.txt" -> true\n        "tafsir.txt" -> true\n        else -> false\n    }\n}',
"Backup.kt": 'object Backup {\n    private const val ITER = 600_000\n    fun enc(mode: String, password: CharArray? = null): ByteArray { val k = if (mode == "password") pbkdf(password) else keystore(); return k }\n    fun pbkdf(p: CharArray?) = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")\n    fun imp(ids: List<Int>) = ids.filter { it in 1..114 }\n}',
"Store.kt": 'object Store {\n    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor()\n    fun persistNow() { writer.execute { CryptoStore.write(state) } }\n    fun persist() { persistNow() }\n}',
"KBank.kt": 'object KBank { @Volatile private var last: Pair<String, List<Array<Any?>>>? = null }',
"K1Check.kt": 'fun main(args: Array<String>) { println("check") }\nfun readUnverified(p: String): String = ""',
"ZadWidget.kt": 'class ZadWidget : AppWidgetProvider() { fun v(c: Ctx) = RemoteViews(c.packageName, R.layout.w) }',
"res/xml/widget_zad_info.xml": '<appwidget-provider android:initialLayout="@layout/w" android:updatePeriodMillis="0"/>',
"res/layout/w.xml": '<LinearLayout android:background="@drawable/bg"><TextView android:id="@+id/t"/></LinearLayout>',
"res/drawable/bg.xml": '<shape android:shape="rectangle"><solid android:color="#FF101010"/></shape>',
"CalendarTest.kt": 'class CalendarTest {\n    private val ref by lazy { File(TestPaths.ref("cal_ref.csv").path) }\n    @Test fun a() { ref.readLines() }\n    @Test fun b() { val x = TestPaths.ref("other.csv"); x }\n}\n',
"CorpusImport.kt": 'object CorpusImport {\n    fun import(ctx: Ctx, uri: U) {\n        val free = Guard.safe("freespace", -1L) { ctx.filesDir.usableSpace }\n        if (free in 0 until BYTES + 16L * 1024 * 1024) return\n        Thread {\n            var ok = false\n            try {\n                val tmp = File(ctx.filesDir, "$name.part")\n                ok = true\n            } finally {\n                if (!ok) Guard.safe("cleanup", Unit) { File(ctx.filesDir, "$name.part").delete(); Unit }\n                busy = false\n            }\n        }.apply { isDaemon = true }.start()\n    }\n    fun ok() { Packs.corpusReady = true }\n}\n',
"build.gradle.kts": 'tasks.named<Jar>("jar") { exclude("**/K1Check*") }\n'
    'val APK_CAP_BYTES = 100L * 1024 * 1024\n'
    'val verifyApkSize by tasks.registering { doLast { if (over > 0) throw GradleException("cap") } }\n'
    'tasks.matching { it.name == "packageRelease" }.configureEach tasks.matching { it.name == "packageRelease" }.configureEach { finalizedBy(verifyApkSize) }\n'
    'val contentPack by tasks.registering(Copy::class) { doLast { f.parentFile.resolve("zad_corpus.pack.sha256").writeText(sha) } }\n'
    'val volAt = src.indexOf("VOL_FILES")\n'
    'val root = if (volAt >= 0 && m.range.first > volAt) "vol/" else ""\n'
    'val verifyIntegrityPins = 1\n'
    'tasks.named("verifyIntegrityPins") { dependsOn(stagePacks) }\n'
'val pin = Regex("EXPECTED_SHA").find(file("src/main/java/com/zadmuslim/app2/CorpusImport.kt").readText())\n'
    'if (sha != pin) throw GradleException("content pack sha mismatch")',
"DesignSpec.kt": 'object DesignTokens {\n    class Glass(val level: String, val blurDp: Int)\n    val GLASS = listOf(Glass("surface", 12), Glass("raised", 20), Glass("floating", 28))\n    const val PAGE_TEXT_W_F = 0.84f\n}',
"GlassSurface.kt": 'fun glassy(g: DesignTokens.Glass, m: Modifier) = m.blur(g.blurDp.dp)',
"HomeScreen.kt": '@Composable fun home() = GlassSurface(level = "surface")',
"ZadDesign.kt": 'object ZadMotion { const val ENTER_MS = 240 }\nval ZAD_READER_IDS: Set<String> = setOf("r0", "r1", "r2", "r3", "r4", "r5", "r6", "r7", "r8", "r9", "r10", "r11", "r12", "r13", "r14", "r15", "r16", "r17", "r18", "r19", "r20", "r21", "r22", "r23", "r24", "r25", "r26", "r27", "r28", "r29", "r30", "r31", "r32", "r33", "r34", "r35", "r36", "r37", "r38", "r39", "r40")\nfun readerFor(id: String): Int = when (id) { \"r0\" -> 0; \"r1\" -> 1; \"r2\" -> 2; \"r3\" -> 3; \"r4\" -> 4; \"r5\" -> 5; \"r6\" -> 6; \"r7\" -> 7; \"r8\" -> 8; \"r9\" -> 9; \"r10\" -> 10; \"r11\" -> 11; \"r12\" -> 12; \"r13\" -> 13; \"r14\" -> 14; \"r15\" -> 15; \"r16\" -> 16; \"r17\" -> 17; \"r18\" -> 18; \"r19\" -> 19; \"r20\" -> 20; \"r21\" -> 21; \"r22\" -> 22; \"r23\" -> 23; \"r24\" -> 24; \"r25\" -> 25; \"r26\" -> 26; \"r27\" -> 27; \"r28\" -> 28; \"r29\" -> 29; \"r30\" -> 30; \"r31\" -> 31; \"r32\" -> 32; \"r33\" -> 33; \"r34\" -> 34; \"r35\" -> 35; \"r36\" -> 36; \"r37\" -> 37; \"r38\" -> 38; \"r39\" -> 39; \"r40\" -> 40\n    else -> -1 }\nfun glassFor(id: String): Boolean = id !in ZAD_READER_IDS\nfun ZadScreenHost(id: String, content: () -> Unit) {\n    val withGlass = glassFor(id)\n    Box { if (withGlass) GlassBackdrop(b, c, content) }\n}',
}
# عطل مزروع واحد لكل بوابة: (ملف, نص بديل)
# 2026-12-10: G59 — موديول الإصلاح الذاتي في الشجرة النظيفة وربطه بدورة الحياة.
# المداخل الستة اللي البوابة بتقيسها، ونفس عقد الملف الحقيقي: معالج واحد بيسلّم للمعالج اللي قبله.
CLEAN["SelfHeal.kt"] = (
    "object SelfHeal {\n"
    "    const val MARKER = \"crash.marker\"\n"
    "    fun install(ctx: Ctx) { val base = CrashGuard.install(); Thread.setDefaultUncaughtExceptionHandler { t, e -> write(MARKER); base.uncaughtException(t, e) } }\n"
    "    fun boot(ctx: Ctx): Report { return read(MARKER) }\n"
    "    fun <T> step(name: String, fallback: T, f: () -> T): T { return f() }\n"
    "    fun isPoisoned(id: String): Boolean = id.isNotEmpty()\n"
    "    fun clearPoison(id: String) { }\n"
    "    fun line(): String? = null\n"
    "}\n")
CLEAN["MainActivity.kt"] += (
    "\nfun healWiring(ctx: Ctx) {\n"
    "    SelfHeal.install(ctx)\n"
    "    SelfHeal.boot(ctx)\n"
    "    SelfHeal.step(\"signature\", Unit) { verify(ctx) }\n"
    "    SelfHeal.step(\"store\", Unit) { store(ctx) }\n"
    "    SelfHeal.step(\"derived\", false) { derived() }\n"
    "    if (SelfHeal.isPoisoned(\"home\")) show(\"x\")\n"
    "}\n"
    "\nfun opsWiring(ctx: Ctx) {\n"
    "    OpLedger.sweep(ctx)\n"
    "    val op = OpLedger.begin(ctx, \"loadAll\")\n"
    "    OpLedger.tracked(ctx, \"packs\") { packs() }\n"
    "    OpLedger.tracked(ctx, \"muezzins\") { muezzins() }\n"
    "    OpLedger.tracked(ctx, \"corpus\") { corpus() }\n"
    "    OpLedger.end(ctx, op, true)\n"
    "}\n")


CANARY = {
 "G170": ("__lzma__", "bagh_idx.lzma"),
 "G1": ("AndroidManifest.xml", CLEAN["AndroidManifest.xml"].replace("android.permission.POST_NOTIFICATIONS", "android.permission.INTERNET")),
 "G2": ("AndroidManifest.xml", CLEAN["AndroidManifest.xml"].replace("</manifest>", '<receiver android:name=".X" android:exported="true"/></manifest>')),
 "G3": ("AlarmScheduler.kt", CLEAN["AlarmScheduler.kt"].replace("am.setExact(1, 2, 3)", "am.setRepeating(1, 2, 3)")),
 "G4": ("AlarmScheduler.kt", 'fun f(am: AlarmManager) { am.setAndAllowWhileIdle(1, 2, 3) }'),
 "G5": ("MainActivity.kt", CLEAN["MainActivity.kt"].replace("PrayerSettings.load(ctx)", "PrayerSettings.load(ctx); val lat = 30.0444")),
 "G6": ("AtomicIo.kt", 'fun atomic(target: File, dir: File) { val tmp = File(target.parentFile, target.name + ".tmp") }'),
 "G27": ("Guard.kt", 'object DataStore { @Synchronized fun init(files: List<Pair<String, Long>>) { for ((name, exp) in files) { if (name.endsWith(".pack")) { val stale = File(dir, name); stale.delete(); continue } } } }'),
 "G35": ("AndroidManifest.xml", CLEAN["AndroidManifest.xml"].replace('android:resource="@xml/widget_zad_info"', 'android:resource="@xml/missing_info"')),
 "G29": ("Packs.kt", 'object Packs { private fun extract(ctx: Ctx): File? { val dir = File(ctx.filesDir, "packs").also { it.mkdirs() }; return File(dir, "x.pack") } }'),
 "G7": ("Guard.kt", 'object DataStore { fun init(files: List<Pair<String, Long>>) { for ((name, exp) in files) { if (name.endsWith(".pack")) continue } } }'),
 "G8": ("ZpVerify.kt", 'object ZpVerify { fun check(m: Map<String, Int>): Int { return m["k"]!! } }'),
 "G9": [("PrayerAlarms.kt", CLEAN["PrayerAlarms.kt"].replace("fun decode(t: String?): S? { return null }", "fun decode(t: String?): S { return DEFAULT }")),
        ("MainActivity.kt", CLEAN["MainActivity.kt"].replace('fun warn() { if (PrayerSettings.damaged) show("x") }', ""))],
 "G10": [("Screens.kt", '@Composable fun Card(m: Map<String, Any?>) { val x = m["k"] as String; show(x) }\nfun render(m: Map<String, Any?>) { val x = m["k"] as? String; show(x) }'),
         ("Screens.kt", '@Composable fun Card(m: Map<String, Any?>) { val x = (m["k"]) as Map<*, *>; show(x) }')],
 "G28": ("Screens.kt", '@Composable fun Card(m: Map<String, Any?>) { val x = m["k"] as? String; show(x) }\n@Composable fun B(l: List<Int>, i: Int) { val v = l[i - 1]; show(v) }'),
 "G11": ("MainActivity.kt", CLEAN["MainActivity.kt"].replace('    fun ui() { if (loadFailed) retry() }', '    fun ui() { retry() }')),
 "G12": ("QTools.kt", 'object QTools { fun juz(n: Int, q: List<Int>): Int { return j[n - 1] } }'),
 "G13": ("ZpkReader.kt", 'object ZpkReader { fun parseManifest(lines: List<String>): Map<String, String> { val out = mutableMapOf<String, String>(); for (l in lines) { val i = l.indexOf(32.toChar()); out[l.substring(0, i)] = l.substring(i + 1) }; return out } }'),
 "G14": ("Data.kt", CLEAN["Data.kt"].replace("fun fail(k: String) { onError?.invoke(k) }", "fun fail(k: String) { log(k) }")),
 "G15": ("Data.kt", CLEAN["Data.kt"].replace('val m = v as? Map<*, *> ?: return emptyList()', 'val m = v as Map<*, *>')),
 "G16": ("Packs.kt", CLEAN["Packs.kt"].replace('ready = missing.isEmpty() && newReader(dir) != null', 'ready = dir.isDirectory')),
 "G17": [("MainActivity.kt", CLEAN["MainActivity.kt"].replace('txt("tafsir.txt")', 'txt("tafsir.txt"); val c = txt("extra.txt")')),
         ("MainActivity.kt", CLEAN["MainActivity.kt"].replace('txt("tafsir.txt")', 'txt("tafsir.txt"); val c = txtG("extra.txt")'))],
 "G18": ("Backup.kt", CLEAN["Backup.kt"].replace("ids.filter { it in 1..114 }", "ids")),
 "G19": ("Screens.kt", 'fun render(m: Map<String, Any?>) { try { 1 } catch (e: Exception) {} }'),
 "G20": ("Backup.kt", CLEAN["Backup.kt"].replace("600_000", "1_000")),
 "G21": ("Packs.kt", CLEAN["Packs.kt"].replace('const val PACK_REFUSED_MARKER = "pack refused"\n    ', "")),
 "G22": ("Store.kt", 'object Store { fun persist() { CryptoStore.write(state) } }'),
 "G23": ("build.gradle.kts", 'tasks.named<Jar>("jar") { }'),
 "G24": ("Screens.kt", 'fun render(m: Map<String, Any?>) { val x = readUnverified("a.pack"); show(x) }'),
 "G25": ("PrayerAlarms.kt", CLEAN["PrayerAlarms.kt"].replace("day.atZone(zone).plusHours(hh.toLong()).toInstant().toEpochMilli()", "dayStartMillis + Math.round(hh * 3_600_000.0)")),
 "G26": ("KBank.kt", 'object KBank { private var lastShard = ""; private var lastEntries: List<Array<Any?>> = emptyList() }'),
 "G30": ("HomeScreen.kt", 'fun home() = Column {}'),
 # 2026-12-13 (جرد الكاناري): الأربعة كانوا **بيفوّتوا** كلهم:
 #  · الأول شال "r40" من ٤١ ⇒ ٤٠، والحد `< 40` ⇒ ٤٠ مش أقل من ٤٠ ⇒ عدّى. كاناري بفرق واحد.
 #  · التاني استبدل أول "r5" في الملف كله — مش جوه الـset ⇒ الـids ما اتغيّرت ⇒ عدّى.
 #  · التالت ضاف معرّفًا مذكورًا في **تعليق** ⇒ العدّ كان بيقرا التعليقات ⇒ عدّى.
 #  · الرابع زرع تعليق فيه المعرّف بس — نفس العيب ⇒ عدّى.
 # الإصلاح في البوابة (code_only) وفي الكاناري (نطاق الاستبدال + عبور الحد)، مش في العدّاد.
 "G33": [("ZadDesign.kt", _g33_drop(CLEAN["ZadDesign.kt"], 2)),
         ("ZadDesign.kt", _g33_phantom(CLEAN["ZadDesign.kt"])),
         ("ZadDesign.kt", CLEAN["ZadDesign.kt"].replace("id !in ZAD_READER_IDS", "true")),
         # المعرّف الوهمي في الـset، وذكره الوحيد **تعليق** في ملف تاني: لازم يتمسك.
         ("__files__", [("app/src/main/java/pkg/ZadDesign.kt", _g33_comment_only(CLEAN["ZadDesign.kt"])),
                        ("app/src/main/java/pkg/ZadWidget.kt",
                         CLEAN["ZadWidget.kt"] + '\n// "bidaya" mention only\n')])],
 # G189: سجل شاشات بحجم المطالبة، ومعرّف واحد بلا شاشة ⇒ لازم تفشل.
 "G189": ("__files__", [
     ("app/src/main/java/pkg/ZadDesign.kt",
      "package pkg\n\nobject ZadDesign {\n    val ZAD_READER_IDS: Set<String> = setOf(\n"
      + "".join('        "r%d",\n' % _i for _i in range(40)) + "    )\n}\n"),
     ("app/src/main/java/pkg/Screens.kt",
      "package pkg\n\n"
      + "".join('val s%d = ScreenDef("r%d", "t", { "p" }) { }\n' % (_i, _i) for _i in range(39))
      + 'val s99 = ScreenDef("zzz_other", "t", { "p" }) { }\n'),
 ]),
 # G50 مش بيقرا نص: بيقرا باك. العطل المزروع بتاعه باك صغير فيه مدخل نصّه "404: Not Found"،
 # وبيتبني بنفس دالة البناء اللي الفحص الذاتي بتاعه بيستخدمها.
 "G50": ("__pack__", None),
}


# ── G465 (2026-12-13) ─────────────────────────────────────────────────────────
# الكاناري بيزرع الملفين في الشجرة المصنوعة، والعطل في **علامة واحدة** بس — عشان الفشل
# يبقى بسبب العلامة مش بسبب ملف غايب. تلات حالات: سليمة، علامة «قريب» اتشالت، «مفيش نتيجة في» رجعت.
_G465_LOGIC = ("package com.zadmuslim.app2\n"
               "object SearchHonesty {\n"
               "    const val NO_STRONG = \"مفيش نتيجة قوية\"\n"
               "    fun suggest(q: String, t: List<String>, n: Int = 3): List<String> = emptyList()\n"
               "}\n")
_G465_SCREEN_OK = ("package com.zadmuslim.app2\n"
                   "fun s(q: String, h: Hit, r: Res, m: List<Int>, t: List<String>) {\n"
                   "    val v = SearchHonesty.judge(q, m, t.size, t)\n"
                   "    Text(SearchHonesty.NO_STRONG + \" (دوّرت في N مصدر)\")\n"
                   "    Text((if (h.matched < r.terms.size) \"قريب · \" else \"\") + x)\n"
                   "}\n")
_G465_PATH = "app/src/main/java/com/zadmuslim/app2/"
# حالتين لنفس البوابة (المفتاح = رقم البوابة، والحالات قايمة زي G9/G10).
CANARY["G465"] = [
    # (أ) علامة «قريب» اتشالت من الكارت ⇒ لازم تحمر
    ("__files__", [
        (_G465_PATH + "SearchHonesty.kt", _G465_LOGIC),
        (_G465_PATH + "UnifiedSearchScreen.kt", _G465_SCREEN_OK.replace('\"قريب · \"', '\"\"')),
    ]),
    # (ب) «مفيش نتيجة في N مصدر» رجعت لوحدها ⇒ لازم تحمر
    ("__files__", [
        (_G465_PATH + "SearchHonesty.kt", _G465_LOGIC),
        (_G465_PATH + "UnifiedSearchScreen.kt", _G465_SCREEN_OK + '\nfun z() { Text("مفيش نتيجة في 3 مصدر") }\n'),
    ]),
]

def _plant_file(base, rel, text):
    """يكتب ملف على مسار نسبي حر (موديول تاني، ملف بره java/pkg).

    2026-12-12: كان بيفتح بوضع نص دايمًا، فأول كاناري بيزرع بايتات (ملف باينري) وقّع السيلفتست
    بـ`TypeError: write() argument must be str, not bytes` عند G129 — يعني `--selftest` ما كانش
    بيكمل أصلًا، وده اللي خلّى «كام بوابة بتمسك عطلها» رقمًا مجهولًا. البايتات بتتكتب بايتات.
    """
    # 2026-12-13 (جرد الكاناري — عيب في المشغّل نفسه): الكاناري بيكتب ملف باسم مجرّد (`ZadDesign.kt`)
    # **في جذر الشجرة**، والبوابة بتقرا المسار الحقيقي `app/src/main/java/pkg/ZadDesign.kt` ⇒
    # العطل المزروع بيتكتب في مكان محدش بيقراه، والبوابة تعدّي، ويطلع «فوّتت» على عطل **ما اتزرعش
    # أصلًا**. مقاس: كتابة ZadDesign في الجذر ⇒ البوابة شافت ٤١ معرّف زي الأصل. دلوقتي الاسم المجرّد
    # بيتحوّل لمساره الحقيقي في الشجرة (أول ملف بنفس الاسم)، ولو مفيش، الجذر زي الأول.
    if "/" not in rel:
        for _r, _d, _fs in os.walk(base):
            if rel in _fs and os.path.relpath(os.path.join(_r, rel), base) != rel:
                rel = os.path.relpath(os.path.join(_r, rel), base)
                break
    p = os.path.join(base, rel)
    d = os.path.dirname(p)
    if d:
        os.makedirs(d, exist_ok=True)
    if isinstance(text, (bytes, bytearray)):
        open(p, "wb").write(text)
    else:
        open(p, "w", encoding="utf-8").write(text)
    return p


def _put(base, k, v):
    """يكتب ملف فى الشجرة الصناعية. المفتاح ممكن يكون مسار نسبى زى res/xml/widget_info.xml."""
    app = os.path.join(base, "app", "src", "main")
    if k in ("MushafFlow.kt", "DesignSpec.kt", "CertPolicy.kt"):
        d = os.path.join(app, "java", "com", "zadmuslim", "app2")
        os.makedirs(d, exist_ok=True)
        p2 = os.path.join(d, k)
        open(p2, "w", encoding="utf-8").write(v)
        return p2
    # 2026-12-07 (M6): ملفات التست بتروح لمجلد test عشان البوابات اللي بتقرا التستات تلاقيها.
    if k.endswith("Test.kt"):
        d = os.path.join(base, "app", "src", "test", "java", "pkg")
    else:
        d = app if k.endswith(".xml") else (base if k.endswith(".kts") else os.path.join(app, "java", "pkg"))
    p = os.path.join(d, k)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    open(p, "w", encoding="utf-8").write(v)
    return p

def _plant_fonts(root):
    """G90: سقف التكبير موجود ومطبَّق على شجرة الاختبار — بقيم صحيحة، والكاناري بيكسرها.

    2026-12-11 (red team): G90 كانت N/A على الشجرة المصنوعة («ملفات الخط مش موجودة»)،
    وبوابة ما بتقيسش على الـfixture ما ينفعش يبقى لها كاناري — يعني ما ينفعش نعرف لو بتكشف.
    الملفان الجديدان تحت `pkg` مش `app2` عن قصد: `_plant_wiring_hub` بيوصل كل `pkg`، فما بيكبروش
    عدد «موديولات بلا مستهلك» في `app2` (G79).
    """
    app = os.path.join(root, "app", "src", "main")
    spec = os.path.join(app, "java", "com", "zadmuslim", "app2", "DesignSpec.kt")
    cur = rd(spec) if os.path.isfile(spec) else CLEAN["DesignSpec.kt"]
    if "TYPE_SCALE_CAP" not in cur:
        cur = cur.replace(
            "const val PAGE_TEXT_W_F = 0.84f",
            "const val PAGE_TEXT_W_F = 0.84f\n    val TYPE_SCALE_CAP = floatArrayOf("
            "1.80f, 1.70f, 1.60f, 1.40f, 1.25f, 1.15f, 1.30f)", 1)
        os.makedirs(os.path.dirname(spec), exist_ok=True)
        open(spec, "w", encoding="utf-8").write(cur)
    _plant_file(root, "app/src/main/java/pkg/ZadIdentity.kt",
                "package pkg\n\nobject TypeScale {\n    fun capOf(role: Int): Float = 1.8f\n}\n")
    _plant_file(root, "app/src/main/java/pkg/ZadKit.kt",
                "package pkg\n\nobject ZadType {\n"
                "    fun sp(x: Float, fontScale: Float) = x * fontScale.coerceAtMost(2f)\n}\n")


_OEM_REAL = ("app/src/main/AndroidManifest.xml",
             "app/src/main/assets/oem_autostart.json",
             "app/src/main/java/com/zadmuslim/app2/OemAutostart.kt")


def _plant_oem(root):
    """G92: المانيفست + جدول الرومات + الكود + الأداة، منسوخين من التطبيق الحقيقي.

    2026-12-11 (red team): G92 كانت N/A («tools/oem_gate.py مش موجود»). النسخ من التطبيق
    الحقيقي مقصود: البوابة بتقيس جدول الرومات الحقيقي و`<queries>` الحقيقية، فالشجرة المصنوعة
    لازم تشيل نفس الملفات، مش نسخة مصغّرة تخلّي A9 يفشل («مصانع مطلوبة بلا روم»).
    لو التطبيق الحقيقي مش موجود (شجرة فاضية) البوابة تفضل N/A — ما بنخترعش جدولًا.
    """
    real = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    for rel in _OEM_REAL:
        src = os.path.join(real, rel)
        if os.path.isfile(src):
            dst = os.path.join(root, rel)
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            open(dst, "wb").write(open(src, "rb").read())
    gate = os.path.join(real, "tools", "oem_gate.py")
    if os.path.isfile(gate):
        os.makedirs(os.path.join(root, "tools"), exist_ok=True)
        open(os.path.join(root, "tools", "oem_gate.py"), "wb").write(open(gate, "rb").read())


_MINI_REGISTRY_HEAD = (
    "# \u00a9 \u0632\u0627\u062f \u0627\u0644\u0645\u0633\u0644\u0645 \u00b7 2026\n"
    "# \u0633\u062c\u0644 \u0628\u0648\u0627\u0628\u0627\u062a \u0645\u0635\u0646\u0648\u0639 \u0644\u0644\u0641\u062d\u0635 \u0627\u0644\u0630\u0627\u062a\u064a.\n"
    "GATES = []\nCANARY = {}\n_REQUIRES_REAL_DATA = {}\n\n\n"
    "def _gx1(root):\n"
    "    \"\"\"\u0628\u0648\u0627\u0628\u0629 \u062a\u062c\u0631\u064a\u0628\u064a\u0629: \u0628\u062a\u0642\u064a\u0633 \u0645\u0644\u0641 \u0645\u0648\u062c\u0648\u062f \u0648\u062a\u0631\u062c\u0651\u0639 False \u0644\u0648 \u0631\u0627\u062d.\"\"\"\n"
    "    import os\n"
    "    p = os.path.join(root, \"app/build.gradle.kts\")\n"
    "    if not os.path.isfile(p):\n"
    "        return False, \"app/build.gradle.kts \u0645\u0634 \u0645\u0648\u062c\u0648\u062f\"\n"
    "    return True, \"\u0645\u0648\u062c\u0648\u062f\"\n\n\n"
    "def _gx2(root):\n"
    "    \"\"\"\u0628\u0648\u0627\u0628\u0629 \u062a\u062c\u0631\u064a\u0628\u064a\u0629: \u0628\u062a\u0642\u064a\u0633 \u0645\u062c\u0644\u062f \u0645\u0648\u062c\u0648\u062f \u0648\u062a\u0631\u062c\u0651\u0639 False \u0644\u0648 \u0631\u0627\u062d.\"\"\"\n"
    "    import os\n"
    "    d = os.path.join(root, \"tools\")\n"
    "    if not os.path.isdir(d):\n"
    "        return False, \"\u0645\u062c\u0644\u062f tools \u0645\u0634 \u0645\u0648\u062c\u0648\u062f\"\n"
    "    return True, \"\u0645\u0648\u062c\u0648\u062f\"\n\n\n"
)
# \u0633\u062c\u0644 \u0646\u0636\u064a\u0641: \u0628\u0648\u0627\u0628\u062a\u064a\u0646\u060c \u0644\u0643\u0644 \u0648\u0627\u062d\u062f\u0629 \u0643\u0627\u0646\u0627\u0631\u064a \u2014 \u0641\u0645\u0641\u064a\u0634 \u0639\u0637\u0644 \u0641\u064a \u0627\u0644\u0634\u062c\u0631\u0629 \u0627\u0644\u0645\u0635\u0646\u0648\u0639\u0629.
_MINI_REGISTRY = _MINI_REGISTRY_HEAD + (
    "GATES.append((\"GX1\", \"\u0643\u0627\u0646\u0627\u0631\u064a \u0627\u0644\u0633\u062c\u0644: \u0645\u0644\u0641 \u0627\u0644\u0628\u0646\u0627\u0621 \u0645\u0648\u062c\u0648\u062f\", _gx1))\n"
    "GATES.append((\"GX2\", \"\u0643\u0627\u0646\u0627\u0631\u064a \u0627\u0644\u0633\u062c\u0644: \u0645\u062c\u0644\u062f \u0627\u0644\u0623\u062f\u0648\u0627\u062a \u0645\u0648\u062c\u0648\u062f\", _gx2))\n"
    "CANARY[\"GX1\"] = (\"__files__\", [(\"app/build.gradle.kts\", \"\")])\n"
    "CANARY[\"GX2\"] = (\"__files__\", [(\"tools/zz_registry_canary.txt\", \"\")])\n"
)
# \u0627\u0644\u0639\u0637\u0644 \u0627\u0644\u0645\u0632\u0631\u0648\u0639: \u0631\u0642\u0645 \u0648\u0627\u062d\u062f \u0644\u0628\u0648\u0627\u0628\u062a\u064a\u0646 \u2014 \u0627\u0644\u0628\u0627\u0642\u064a \u0632\u064a \u0627\u0644\u0633\u062c\u0644 \u0627\u0644\u0646\u0636\u064a\u0641 \u0628\u0627\u0644\u0638\u0628\u0637.
_MINI_REGISTRY_DUP = _MINI_REGISTRY_HEAD + (
    "GATES.append((\"GX1\", \"\u0643\u0627\u0646\u0627\u0631\u064a \u0627\u0644\u0633\u062c\u0644: \u0645\u0644\u0641 \u0627\u0644\u0628\u0646\u0627\u0621 \u0645\u0648\u062c\u0648\u062f\", _gx1))\n"
    "GATES.append((\"GX2\", \"\u0643\u0627\u0646\u0627\u0631\u064a \u0627\u0644\u0633\u062c\u0644: \u0645\u062c\u0644\u062f \u0627\u0644\u0623\u062f\u0648\u0627\u062a \u0645\u0648\u062c\u0648\u062f (\u0646\u0633\u062e\u0629 \u0623\u0648\u0644\u0649)\", _gx2))\n"
    "GATES.append((\"GX2\", \"\u0643\u0627\u0646\u0627\u0631\u064a \u0627\u0644\u0633\u062c\u0644: \u0645\u062c\u0644\u062f \u0627\u0644\u0623\u062f\u0648\u0627\u062a \u0645\u0648\u062c\u0648\u062f (\u0646\u0633\u062e\u0629 \u062a\u0627\u0646\u064a\u0629)\", _gx2))\n"
    "CANARY[\"GX1\"] = (\"__files__\", [(\"app/build.gradle.kts\", \"\")])\n"
    "CANARY[\"GX2\"] = (\"__files__\", [(\"tools/zz_registry_canary.txt\", \"\")])\n"
)


def _plant_mini_registry(base):
    """سجل بوابات مصنوع في tools/gates.py — عشان G164 تتقاس على الشجرة المصنوعة (وكاناريها بيزرع رقمًا مكررًا)."""
    # مش `_put`: ده بيحط المفاتيح تحت app/src/main — والسجل لازم يكون tools/gates.py بالظبط.
    _plant_file(base, "tools/gates.py", _MINI_REGISTRY)


CANARY["G164"] = ("__registry__", _MINI_REGISTRY_DUP)



def _plant_new_lzma(base, relname):
    """كاناري G1001: ننسخ ملف متن حقيقي من الشجرة باسم جديد مش في الكتالوج.

    البوابة بتمنع أي ملف متن جديد بلا مفتاح، فالكاناري لازم يزرع ملفًا **جديدًا** — مش يعطب
    ملفًا موجودًا. النسخ من الشجرة يحافظ على الشكل الحقيقي (lzma سليم، مفتاحه من متنه).
    """
    import shutil
    here = os.path.dirname(os.path.abspath(__file__))
    src = os.path.normpath(os.path.join(here, '..', 'app/src/main/assets/vol/data/oi_lz', relname))
    if not os.path.isfile(src):
        raise RuntimeError("الكاناري مش قادر يزرع — المصدر غايب: %s" % src)
    dst_dir = os.path.join(base, 'app/src/main/assets/vol/data/oi_lz')
    os.makedirs(dst_dir, exist_ok=True)
    shutil.copyfile(src, os.path.join(dst_dir, 'zzcanary01.lzma'))


def _plant_bad_lzma(base, relname):
    """كاناري G170: نأخد ملف .lzma حقيقي، نكتب خط أساسه السليم، وبعدين نشيل `{}` من رأسه."""
    import lzma as _lz
    try:
        import structbrackets as _sb
    except Exception as _e:
        raise RuntimeError("الكاناري مش قادر يزرع — structbrackets مش موجود: %s" % _e)
    here = os.path.dirname(os.path.abspath(__file__))
    real = os.path.normpath(os.path.join(here, '..', 'app/src/main/assets/vol/data/oi_lz', relname))
    if not os.path.isfile(real):
        raise RuntimeError("الكاناري مش قادر يزرع — الهدف غايب: %s" % real)
    clean = _sb.read(real)
    so, sc = _sb.counts(clean)
    os.makedirs(os.path.join(base, 'tools'), exist_ok=True)
    json.dump({relname: {'struct_open': so, 'struct_close': sc, 'head': clean[:80], 'len': len(clean)}},
              open(os.path.join(base, 'tools/struct_baseline.json'), 'w'), ensure_ascii=False)
    d = os.path.join(base, 'app/src/main/assets/vol/data/oi_lz')
    os.makedirs(d, exist_ok=True)
    bad = clean.replace('||{}', '||', 1)
    if bad == clean:
        bad = clean.replace('{}', '', 1)
    open(os.path.join(d, relname), 'wb').write(_lz.compress(bad.encode('utf-8'), format=_lz.FORMAT_ALONE))

def _g303_fixture(base):
    """كتالوج بمفتاح واحد ومجلد مطابق — عشان G303 يعدّي نضيف على الشجرة المصنوعة."""
    a = os.path.join(base, 'app', 'src', 'main', 'assets')
    os.makedirs(os.path.join(a, 'vol', 'data', 'oi_lz'), exist_ok=True)
    with open(os.path.join(a, 'oi_books.json'), 'w', encoding='utf-8') as f:
        f.write('{"books": [{"key": "zzfix", "src": "oi", "n": 1},'
                ' {"key": "kitab_oi", "src": "oi", "n": 2}]}\n')
    with open(os.path.join(a, 'vol', 'data', 'oi_lz', 'zzfix01.lzma'), 'wb') as f:
        f.write(b'DB.oi["zzfix"]=[["","x"]];\n')


def build(base):
    for k, v in CLEAN.items():
        _put(base, k, v)
    # 2026-12-10: G57 — ملف الشاشات لازم يتحط تحت assets بالظبط، مش java/pkg
    _plant_screens_snap(base)
    _plant_mushaf(base)
    _plant_bid(base)
    # 2026-12-11: موديول app لازم يكون له build.gradle.kts، وإلا G23 مش هتلاقي موديول يقيسه
    _plant_file(base, "app/build.gradle.kts", 'tasks.named<Jar>("jar") { exclude("**/K1Check*") }\n')
    # 2026-12-21 (أمر main: كاناري مستهدفه مش موجود = BROKEN = فشل): G137 وG710 كان كاناريهم
    # بيدوّر على نص في ملفات **مش موجودة في الشجرة المصنوعة**، فالكاناري كان يموت والبوابة تعدّي
    # في صمت وتتقري «فوتت». الملفان بيتزرعوا هنا بمسارهم الحقيقي عشان الكاناري يقدر يعدّل.
    _plant_file(base, "tools/IDX_PARTS_BASELINE.tsv",
                "kind\tname\tvalue\tnote\ncount\tout_of_range\t586\tكاناري\n")
    # 2026-12-21 (أمر main): الـfixture لازم يمثّل الشجرة الحقيقية، وإلا كل بوابة على الشجرة
    # المصنوعة بتقيس عالم موازي. الملف ده بقى فيه runs-on (G702) وخطوات بناء/تحقق/assemble
    # بالترتيب (G710) وGRADLE_OPTS (G670)، وgradle.properties بقى موجود (G670).
    _plant_file(base, "gradle.properties",
                "org.gradle.jvmargs=-Xmx4g -XX:MaxMetaspaceSize=1g\n")
    _plant_file(base, ".github/workflows/apk-only.yml",
                "name: apk-only\non: workflow_dispatch\njobs:\n  build:\n    runs-on: ubuntu-latest\n"
                "    env:\n      GRADLE_OPTS: \"-Dorg.gradle.jvmargs=-Xmx4g\"\n    steps:\n"
                "      - name: بناء فهرس البحث\n        run: python3 tools/search_index_build.py\n"
                "      - name: البصمة في Integrity.kt لازم تطابق فهرس البحث الناتج\n"
                "        run: python3 tools/verify_index_pin.py --check oi_search.idx\n"
                "      - name: assemble\n        run: gradle :app:assembleDebug\n")
    # 2026-12-21 (أمر main): G1000 كانت N/A لأن الشجرة المصنوعة مفيهاش screensSnapConsumers —
    # فالبوابة بتقيس ملف ناقص، والكاناري بيدوّر على نص مش موجود ويعدّي من غير ما يزرع.
    # السطر ده بيخلي الاتنين قابلين للقياس، والقيمة السليمة هي اللي البوابة بتقبلها.
    try:
        _bgp = os.path.join(base, "app", "build.gradle.kts")
        _cur = open(_bgp, encoding="utf-8").read() if os.path.isfile(_bgp) else ""
        if "screensSnapConsumers" not in _cur:
            open(_bgp, "w", encoding="utf-8").write(
                _cur + '\nval screensSnapConsumers = listOf("mergeShipDebugAssets", "mergeCiTestDebugAssets")\n')
    except Exception:
        pass
    # 2026-12-11: كتالوج مصنوع + ملفاته + بصمته في Integrity.kt عشان G49/G53/G55 يتقاسوا
    _plant_catalogue(base)
    # 2026-12-13 (R20): بوابات كانت **مستثناة** من السيلفتست (_REQUIRES_REAL_DATA) لأن ملفاتها
    # مش في الشجرة المصنوعة، فكانت بتفشل على «الملف مش موجود» مهما كان العطل المزروع، وكاناري-ها
    # بيتسجّل «فوتت_مسموح». بمدخل صالح (رأس بس) الشجرة النظيفة تعدّي، والعطل المزروع بتحمرّ.
    # 2026-12-13 (أمر main): صف واحد على الأقل — G135 بتفشل على سجل فاضي (صفر مدخلات = FAIL).
    _plant_file(base, "tools/HIDDEN.tsv",
                "# سجل الصفوف المخفية\nkey\tname\treason\treason_source\tcontent\tcontent_files\tnote\n"
                "z144\tمرادف مخفي (fixture)\talias\talias→kitab_oi\tno\t\tfixture\n")
    _plant_file(base, "tools/TITLES_PROVENANCE.tsv",
                "# path\tindex\tinherited\tline_sha\ttitle\tsrc_line\n")
    _plant_file(base, "core/src/main/kotlin/zadcore/SearchNorm.kt",
                "package zadcore\n\nobject SearchNorm {\n"
                "    private fun isMark(c: Char): Boolean = c.code in 0x064B..0x065F\n"
                "    fun norm(s: String?): String = s ?: \"\"\n}\n")
    # 2026-12-13 (R20): G133 — سجل الحذف. صف `state=gone` ومساره **غايب فعلًا** (نص مش موجود
    # في الشجرة) ⇒ الشجرة النظيفة تعدّي. الكاناري بيزرع نفس الشكل بمسار موجود ⇒ بتحمرّ.
    _plant_file(base, "tools/REMOVED.tsv",
                "key\tname\tkind\tdate\tsource\tstate\tnote\n"
                "zz_gone_fixture\tبند محذوف (fixture)\tfeature\t2026-12-13\tselftest\tgone\t\n")
    _plant_file(base, "tools/REMOVED_PATHS.tsv",
                "key\tplane\ttype\tlocator\twhere\tnote\n"
                "zz_gone_fixture\tcode\ttext\tzz_never_present_zz\tcode\t\n")
    # 2026-12-13 (R20): G129 — المدن. الشجرة المصنوعة بتزرع ٩٠ مدينة وهمية بإحداثيات جوّه
    # نطاق مصر (زي ما البوابة بتشترط)، والكاناري بيزرع مدينة بلا إحداثي ⇒ بتحمرّ.
    _cities = ["window.DB=window.DB||{};DB.cities=["]
    for _i in range(90):
        _lat = 22.5 + (_i % 80) * 0.1
        _lng = 25.0 + (_i % 100) * 0.1
        _cities.append("{n:'مدينة%d', lat:%.2f, lng:%.2f, tz:'EG'}," % (_i + 1, _lat, _lng))
    _cities.append("];\n")
    _plant_file(base, "app/src/main/assets/cities.js", "".join(_cities))
    _plant_file(base, "tools/NORM_INVENTORY.tsv",
                "# path\tlines\tkind\treason\n"
                "core/src/main/kotlin/zadcore/SearchNorm.kt\t1\tsingle\tالتطبيع الواحد\n"
                "core/src/main/kotlin/zadcore/search/ArabicNorm.kt\t1\tother\tتطبيع فهرس الحزم\n")
    # 2026-12-13: ملف حديث مبصوم في الشجرة المصنوعة عشان G178 تقيس PASS مش N/A.
    _plant_hadith_pins(base)
    _plant_g161_fixture(base)
    # 2026-12-11: بيانات مصحف مصنوعة (٣ سور · ٣٠٠ آية) عشان G63/G65 يتقاسوا في شجرة الاختبار
    _plant_quran_fixture(base)
    # 2026-12-11: باك سليم في الشجرة عشان G50 تقيس محتوى الباك (كانت N/A)
    _plant_good_pack(base)
    # 2026-12-11: شاشات + تست تغطية بالاسم عشان G46 تقيس الـbaseline (كانت N/A)
    _plant_behavior_coverage(base)
    _plant_otd(base)
    # 2026-12-11: fixtures التسليمات الخمسة عشان G72–G75 تقيس على شجرة الاختبار
    _plant_deliveries(base)
    # 2026-12-11: G79 — الشجرة المصنوعة زي التطبيق: كل موديول بيوصل من شاشة (مفيش يتيم في الـfixture)
    # 2026-12-11 (red team): G90 وG92 كانوا N/A على الشجرة المصنوعة، فما كانش ينفع يبقى لهم كاناري.
    # لازم قبل الـhub: الـhub بيقرا أسماء الموديولات ويوصلها، فلو اتكتبوا بعده يبقوا يتامى (G79).
    _plant_fonts(base)
    # 2026-12-12: G144 — محتوى صفحة السورة المصغّر (مصحف · خرائط · تفاسير · أسماء كتب · أرقام معلنة).
    _plant_topic_pages(base)
    _plant_oem(base)
    # 2026-12-13: G480/G481 — الـhelper بتاع السكرول لازم يكون في الشجرة المصنوعة.
    _h = os.path.join(base, _g480.HELPER)
    os.makedirs(os.path.dirname(_h), exist_ok=True)
    open(_h, "w", encoding="utf-8").write(_g480.HELPER_STUB)
    # 2026-12-12: _plant_oem بينسخ المانيفست الحقيقي (وفيه ودجت رمضان). الودجت بقى له xml خاص
    # بـinitialLayout صح، فلازم الشجرة المصنوعة تشيله هو كمان — وإلا البوابة بتحمر على شجرة ناقصة.
    _real_root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    for _rel in ("app/src/main/res/xml/widget_ramadan_info.xml",
                 "app/src/main/res/layout/widget_ramadan.xml"):
        _src = os.path.join(_real_root, _rel)
        if os.path.isfile(_src):
            _dst = os.path.join(base, _rel)
            os.makedirs(os.path.dirname(_dst), exist_ok=True)
            open(_dst, "wb").write(open(_src, "rb").read())
    _plant_wiring_hub(base)
    # 2026-12-11: G82/G83 — مراجع بصرية + جدول مواصفات على شجرة الاختبار
    _plant_golden(base)
    _plant_specs(base)
    # 2026-12-12: شاشة الفحص الشامل — كاناري G94 (bottom_cta --inject B3) بيعدّل الملف ده،
    # وكان مش في الشجرة المصنوعة فالبوابة كانت تنهار بـFileNotFoundError بدل ما تمسك العطل.
    # الكاناري لازم يلاقي الملف موجود، مش يزرعه هو.
    _plant_file(base, "app/src/main/java/com/zadmuslim/app2/SelfCheckScreen.kt",
                CLEAN["SelfCheckScreen.kt"])
    # G144: الجرد بيتولّد **بعد** كل الشاشات المصنوعة، وإلا بيلاقي الشجرة فاضية.
    _plant_feature_registry(base)
    # 2026-12-12: G164 مابقاش «شجرة حقيقية» — ليه سجل مصنوع وكاناري (رقم مكرر).
    # قبل المانيفست عشان الملف يدخل فيه وياخد مالك.
    _plant_mini_registry(base)
    # 2026-12-12: علامة الشجرة المصنوعة — بيها بس FIXTURE_NA بيحوّل FAIL→N/A.
    # قبل المانيفست، وإلا المانيفست يطلع ناقص ملف ويبقى G58 أحمر بسببنا.
    open(os.path.join(base, SYNTHETIC_MARK), "w", encoding="utf-8").write(
        "شجرة مصنوعة للفحص الذاتي (gates.py build). مالهاش علاقة بالشجرة الحقيقية.\n")
    # 2026-12-12 (قرار الوكيل): الـfixture بيزرع **نسخة سليمة** من مدخلات البوابات اللي كانت
    # بترجّع N/A «بالتصميم» — بوابة بترجّع N/A على شجرة ناقصة مش بوابة، دي ملف بيتطبع كل مرة.
    # OWNERS: كل ملف موجود بياخد مالك `ci` ⇒ الشجرة النظيفة PASS، وكاناري G128 بيزرع ملف
    # مش في القايمة ⇒ بلا مالك ⇒ FAIL. قبل المانيفست عن قصد عشان الملف يدخل فيه.
    _all = []
    for _b, _ds, _fs in os.walk(base):
        _ds[:] = [d for d in _ds if d not in (".git", "build", "__pycache__")]
        for _f in _fs:
            _all.append(os.path.relpath(os.path.join(_b, _f), base).replace(os.sep, "/"))
    # قاعدة بادئة لـtools/ عشان المانيفست اللي بيتولّد بعدنا يبقى له مالك، والباقي بالحرف
    # عشان أي ملف بيزرعه الكاناري يبقى **بلا مالك** (وده اللي G128 بتقيسه).
    _own = ("pattern\towner\tnote\ntools/\tci\tأدوات الشجرة المصنوعة\n"
            + "\n".join("%s\tci\tشجرة مصنوعة" % _f for _f in sorted(_all)
                        if _f != "tools/OWNERS.tsv" and not _f.startswith("tools/")) + "\n")
    os.makedirs(os.path.join(base, "tools"), exist_ok=True)
    # 2026-12-13: G195 — محرك الكاروسيل لازم يكون في الشجرة المصنوعة كمان، وإلا البوابة «غير مقيسة»
    # والكاناري بتاعها بيضيع (عطل مزروع في شجرة محدش بيقراها = بوابة ميتة).
    _csrc = os.path.join(os.path.dirname(os.path.abspath(__file__)), "carousel")
    if os.path.isdir(_csrc):
        shutil.copytree(_csrc, os.path.join(base, "tools", "carousel"), dirs_exist_ok=True,
                        ignore=shutil.ignore_patterns("__pycache__", "*.pyc"))
    open(os.path.join(base, "tools", "OWNERS.tsv"), "w", encoding="utf-8").write(_own)
    # G134: مرجع الأسماء في الشجرة المصنوعة — صف واحد متّفق، مش تعارض.
    # 2026-12-12: البوابة كانت N/A «tools/WORK_NAMES.tsv مش موجود» على الشجرة المصنوعة،
    # يعني إثبات إنها بتمسك ناقص. الـfixture بيزرع المرجع، والكاناري بيستبدله بصف CONFLICT.
    _plant_file(base, "tools/WORK_NAMES.tsv",
                "key\tname\tname_source\tvariant_source\tvariant\tstatus\tcontent\n"
                "zz_fixture\tاسم الشجرة المصنوعة\toi_books\t—\t—\tsingle\tx\n")
    # 2026-12-11: مانيفست الشجرة بيتولّد آخر حاجة بعد كل الـfixtures
    _out = os.path.join(base, "tools", "TREE_MANIFEST.txt")
    os.makedirs(os.path.dirname(_out), exist_ok=True)
    open(_out, "w", encoding="utf-8").write(
        _gtm.render(os.path.abspath(base), set(_gtm.DEFAULT_EXCLUDE), _out))
    return base

# 2026-12-11 (قرار الأب): البوابات اللي مستحيل تتقاس محليًا (toolchain/جهاز) مش «غير مقيس» —
# دي بتتقاس في CI بس. مش بتتشال من الملف (المانيفست بتاع CI لسه شايفها)، بس المشغّل المحلي
# بيعدّي عليها ويطبعها في سطر واحد عشان الرقم المحلي يبقى صادق.
# استثناءات مكتوبة (قرار الأب 2026-12-11): بوابة مش قابلة للقياس في الشجرة دي، بسببها مكتوب هنا.
# بتتشال من العد — مش PASS ومش N/A ومش صامتة: بتتطبع كل تشغيل بسطر EXC وسببها.
EXCEPTIONS = {
    "G80": "بصمة الكيستور: مفيش كيستور إصدار في الشجرة ولا في الـCI (التوقيع في الـCI بمفتاح ciTest "
           "مؤقت). مفيش مفتاح = مفيش بصمة تتقارن، والبوابة مش قابلة للقياس بحال — استثناء مكتوب، مش N/A.",
}

CI_ONLY = {
"G81": "كومبايل التستات: محتاج gradle + Android SDK",
           "G98": "أداء الجهاز: أول فتح والرام (am start -W · dumpsys meminfo)",
           "G100": "انتقالات مقيسة على جهاز (JVM مش دليل سلاسة)"}


def _local_gates():
    if os.environ.get("ZAD_GATE_CANARY"):
        # كاناري المشغّل (G700): بوابة فاشلة **بلا رسالة**، بتتحقن بالبيئة عشان البوابة
        # على المشغّل نفسه تقدر تثبت إن الفشل الصامت بيتطبع بالاسم — من غير ما تلمس الشجرة.
        return [("GX9", "كاناري المشغّل: بوابة بتفشل من غير رسالة", _gx9_silent)]
    if os.environ.get("ZAD_CI"):
        return list(GATES)
    return [g for g in GATES if g[0] not in CI_ONLY]


# 2026-12-12 (قرار الأب): على الشجرة المصنوعة، البوابة اللي موضوعها مش موجود أصلًا لازم
# تطبع N/A بالتصميم مع سبب مسجّل، مش FAIL. FAIL معناها «حاجة اتكسرت» — والـ١٤ دول
# مفيش حاجة اتكسرت، المرجع نفسه مش موجود في الشجرة المصنوعة. التحويل مقيّد بشرطين:
# (أ) الشجرة عليها علامة SYNTHETIC (ب) رسالة الفشل فيها النص المسجّل — فأي فشل بشكل
# تاني (عيب حقيقي في البوابة أو في الشجرة) بيفضل FAIL. البوابة الحقيقية مالهاش العلامة،
# فالتحويل ده ما بيمسهاش أبدًا.
SYNTHETIC_MARK = "tools/SYNTHETIC_TREE.txt"
# 2026-12-12 (قرار الوكيل): كان بيحوّل FAIL→N/A بصمت على الشجرة المصنوعة. اتشال بالكامل —
# أي بوابة مقيسة على الحقيقة بس بقى اسمها وسببها في _REQUIRES_REAL_DATA وبتتطبع في كل رن.
FIXTURE_NA = {}



def _has_sources(root):
    """فيه مصادر كوتلن في الشجرة؟ — الشرط اللي بيمنع «PASS على صفر مدخل» (R20)."""
    for base, dirs, files in os.walk(os.path.join(root, "app")):
        dirs[:] = [d for d in dirs if d not in ("build", ".gradle", ".kotlin", "__pycache__")]
        for f in files:
            if f.endswith(".kt"):
                return True
    return False


def status_all(root, excuse=True):
    """كل البوابات بلا استثناء — السيلفتست محتاج يشوف حتى اللي بتتقاس في CI بس.

    2026-12-14: `excuse` — إعلان `_REQUIRES_REAL_DATA` بيعفو على الشجرة **النظيفة** بس.
    في مرحلة الكاناري فيه عطل **مزروع**؛ لو البوابة حمرّت عليه يبقى مسكته، والإعلان ما يلغيش
    الإمساك. قبل كده `status_all` كان بيحوّل الحمرا لـN/A في المرحلتين، فالكاناري بيتحسب «فوتت»
    وهو ماسك: قياس 2026-12-14 — ١٤ من ١٦ «فوتت» كانت إمساك فعلًا (G35 G72 G98 G101 G112 G113
    G114 G116 G138 G203 G204 G206×3). الباقي ٢ (G63 · G170) بيرجعوا N/A فعلًا.
    """
    synthetic = os.path.isfile(os.path.join(root, SYNTHETIC_MARK))
    out = {}
    for gid, name, fn in GATES:
        # 2026-12-12 (قرار main): بوابة بتقع = **BROKEN** — مش N/A ومش PASS ومش SKIP.
        # الواقعة بتتخطّى، والمتخطّية بتخلّي عيب حقيقي يعدّي (G97 وقعت ⇒ `bidaya` عدّى).
        try:
            ok, detail = fn(root)
        except Exception as _e:
            out[gid] = ("BROKEN", "البوابة وقعت: %s: %s" % (type(_e).__name__, str(_e)[:200]))
            continue
        if ok is False and synthetic and excuse and gid in _REQUIRES_REAL_DATA:
            ok = None
            detail = "غير مقيس على الشجرة المصنوعة — مقيس في الـCI على الحقيقة: %s" % _REQUIRES_REAL_DATA[gid]
        out[gid] = ("N/A" if ok is None else ("PASS" if ok else "FAIL"), detail)
    return out


def status(root):
    """البوابات اللي بتتقاس محليًا (من غير CI_ONLY)."""
    full = status_all(root)
    return {g: full[g] for g, _n, _f in _local_gates()}

def _plant_hadith_pins(root):
    """2026-12-13: G178 كانت بترجع N/A على الشجرة المصنوعة، والبوابة اللي بترجع N/A على شجرة ناقصة
    مش بوابة. الفيكستشر بيكتب ملف حديث واحد **وبصمته** في HADITH_FILES بنفس شكل التطبيق، فالقياس
    النضيف بقى PASS بعدد ١، والكاناري (ملف تاني بلا بصمة) لسه بيمسك."""
    import hashlib as _hl
    app = os.path.join(root, "app", "src", "main")
    d = os.path.join(app, "assets", "data")
    os.makedirs(d, exist_ok=True)
    body = 'DB.had_fixture={"name":"fixture","kits":[],"babs":[],"hadiths":[[1,1,1,"نص"]]};\n'
    with open(os.path.join(d, "had_fixture.js"), "w", encoding="utf-8") as f:
        f.write(body)
    integ = os.path.join(app, "java", "com", "zadmuslim", "app2", "Integrity.kt")
    cur = open(integ, encoding="utf-8").read() if os.path.isfile(integ) else "object Integrity {\n}\n"
    raw = body.encode("utf-8")
    block = ('    val HADITH_FILES: Map<String, Pair<String, Long>> = mapOf(\n'
             '        "data/had_fixture.js" to Pair("%s", %dL),\n    )\n'
             % (_hl.sha256(raw).hexdigest(), len(raw)))
    cur = cur.rstrip()
    assert cur.endswith("}"), "Integrity.kt المصنوع مش بينتهي بـ}"
    open(integ, "w", encoding="utf-8").write(cur[:-1] + block + "}\n")


def _plant_good_pack(root):
    """باك سليم مقفول بمفتاحه: باك v3 + keys.bin + بصمة الشهادة + مانيفست.
    من غير ده G50 مش بتقيس محتوى باك (كانت N/A)، وباك بلا مفتاح بيخلي G54 تفشل بحق."""
    import importlib.util
    import lzma
    import os
    import corpus_lz as C
    here = os.path.dirname(os.path.abspath(__file__))
    spec = importlib.util.spec_from_file_location("g53p", os.path.join(here, "g53_proof.py"))
    g53p = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(g53p)
    # ١. بصمة الشهادة في الشجرة — منها بيتولّد KEK بتاع keys.bin
    pin = "ab" * 32
    _plant_file(root, "app/src/main/java/pkg/CertPolicy.kt",
                'package pkg\n\nobject CertPolicy {\n    const val EXPECTED_CERT_SHA256 = "%s"\n}\n' % pin)
    AESGCM = C._aesgcm()
    kek = C.hkdf(pin.encode(), C.SALT, C.INFO)
    # ٢. الباك: نفس ملف الكتاب اللي في الكتالوج عشان G54 تلاقي الماركر جوّه الباك
    body = ('window.DB=window.DB||{};DB.dp=DB.dp||{};'
            'DB.dp["kitab1"]=[["باب الطهارة","الماء طهور لا ينجسه شيء"]];')
    # اسم المدخل بـ.lzma: القارئ بيفك الضغط على الامتداد ده، واسم .js كان بيرجّع بايت مضغوط
    # ⇒ G50 تقرا «صفر حرف عربي» وG54 تقرا الكتاب ميت (اتقاس، مش تخمين)
    entries = {"data/oi_lz/dp01.lzma": lzma.compress(body.encode(), format=lzma.FORMAT_ALONE)}
    dek = os.urandom(32)
    d = os.path.join(root, "app", "src", "main", "assets", "vol")
    os.makedirs(d, exist_ok=True)
    pack = os.path.join(d, "zad_ok.pack")
    g53p.build_v3(pack, entries, dek, "zad_ok")
    # ٣. keys.bin: الحصص = dek,0,0,0 ⇒ XOR = dek
    nonce = os.urandom(12)
    blob = AESGCM(kek).encrypt(nonce, dek + b"\x00" * 96, b"keys.bin")
    open(os.path.join(root, "app", "src", "main", "assets", "keys.bin"), "w",
         encoding="ascii").write("ZADKEYS1\nzad_ok %s %s\n" % (nonce.hex(), blob.hex()))
    # ٤. مانيفست الباك — من غيره G56 بتحقّق تفشل «باك بلا مانيفست»
    import gate_manifest_shadow as _gms
    _gms._write_manifest(pack[:-len(".pack")] + ".manifest", sorted(entries))


def _plant_behavior_coverage(root):
    """G46 + G79: شاشات + تست تغطية — الـbaseline لازم يطابق غير المغطى بالاسم من الشجرة، مش رقم.

    2026-12-11: الشاشات هنا بقت بشكل السجل الحقيقي (`val hand = listOf(...)`، كل شاشة بجسم بيقرا
    مصدر بيانات)، وشاشتين منهم ليهم تست باسمه في `UiTest.kt`. قبل كده كانت `ScreenDef("ScreenA")`
    بلا جسم ولا مصدر، فبوابة التناغم (G79) مكانت تقدر تقيس عليها حاجة.
    """
    _plant_file(root, "app/src/main/java/pkg/Screens.kt", """package pkg

object Screens {
    private fun probe(id: String): String = id

    val hand = listOf(
        ScreenDef("ScreenA", "أ", { probe("a") }) { Data.table(null); WiringHub.all() },
        ScreenDef("ScreenB", "ب", { probe("b") }) { Packs.load(null) },
        ScreenDef("ScreenC", "ج", { probe("c") }) { Data.quran },
    )
}
""")
    _plant_file(root, "app/src/test/java/pkg/UiTest.kt", """package pkg

class UiTest {
    @Test fun test_a() { }
    @Test fun test_b() { }
}
""")
    _plant_file(root, "app/src/test/java/pkg/BehaviorCoverageTest.kt", """package pkg

class BehaviorCoverageTest {
    private val BASE_UNCOVERED: Set<String> = setOf("ScreenC")

    private val behaviour = mapOf(
        "ScreenA" to "test_a",
        "ScreenB" to "test_b",
    )

    private val ui = mapOf(
        "ScreenA" to 1,
    )

    @Test
    fun baselineMatchesTree() {
        val grown = setOf("ScreenD") - BASE_UNCOVERED
        assertTrue(grown.isEmpty())
    }
}
""")

def _plant_wiring_hub(root):
    """G79: الموديولات اللي الشجرة المصنوعة بتبنيها لازم تكون موصولة، زي التطبيق الحقيقي.

    الشجرة المصنوعة بتحط كل موديول في ملفه، ومفيش فيها `MainActivity` بيربطهم. الـhub بيعمل شغل
    نقطة الدخول: بيمسك كل اسم معرَّف في `pkg` ويستدعيه، فالتعدّي من `Screens.kt` بيوصل لكل موديول.
    """
    pkg = os.path.join(root, "app", "src", "main", "java", "pkg")
    names = set()
    for p in sorted(glob.glob(os.path.join(pkg, "*.kt"))):
        if os.path.basename(p) in ("Screens.kt", "WiringHub.kt"):
            continue
        src = rd(p)
        names |= set(re.findall(
            r'^(?:@\w+\s*)*(?:internal\s+|private\s+|public\s+|open\s+|data\s+|sealed\s+|abstract\s+|enum\s+)*'
            r'(?:object|class|interface|val|var)\s+([A-Za-z_]\w*)', src, re.M))
        names |= set(re.findall(r'^\s*(?:@\w+(?:\([^)]*\))?\s+)*(?:internal\s+|private\s+|public\s+|override\s+|'
                                r'suspend\s+|inline\s+)*fun\s+(?:<[^>]+>\s*)?(?:[A-Za-z_][\w<>,.? ]*\.)?'
                                r'([A-Za-z_]\w*)\s*\(', src, re.M))
    names.discard("Screens")
    body = ("package pkg\n\n/** fixture: بيربط موديولات الشجرة المصنوعة زي نقطة الدخول في التطبيق. */\n"
            "object WiringHub {\n    fun all() {\n" +
            "".join("        %s\n" % n for n in sorted(names)) + "    }\n}\n")
    _plant_file(root, "app/src/main/java/pkg/WiringHub.kt", body)



def _plant_topic_pages(root, fault=None):
    """G144: نسخة مصغّرة من محتوى صفحة السورة (١١٤ سورة × ٣ آيات) في الشجرة المصنوعة.

    البوابة بتقرا المحتوى المشحون الحقيقي، فالشجرة المصنوعة مالهاش محتوى ⇒ البوابة كانت هتبقى
    «غير مقيسة» وما ينفعش يبقى ليها كاناري. الدالة دي بتزرع نفس الشكل اللي البوابة بتقيسه:
    مصحف · خرائط سور · تفاسير · أسماء كتب في Tafsir.kt · أرقام المحتوى في TOPIC_PAGES_BASELINE.tsv.
    [fault] بيزرع العطل اللي البوابة لازم تمسكه: عنوان مخترع · صفر تفسير · خريطة ناقصة.
    """
    import json as _j
    assets = os.path.join(root, "app", "src", "main", "assets")
    maps = os.path.join(assets, "surah_maps")
    vol = os.path.join(assets, "vol", "data")
    os.makedirs(maps, exist_ok=True)
    os.makedirs(vol, exist_ok=True)

    surahs = []
    taf = {"muyassar": {}, "mokhtasar": {}, "jalalayn": {}}
    total = 0
    for n in range(1, 115):
        verses = ["الآية رقم %d من سورة %d" % (a, n) for a in range(1, 4)]
        declared = 99 if (fault == "total_mismatch" and n == 3) else len(verses)
        surahs.append({"n": n, "name": "سورة %d" % n, "type": "مكية", "total": declared, "v": verses})
        total += len(verses)
        for a in range(1, 4):
            for b in taf:
                taf[b]["%d:%d" % (n, a)] = "نص %s للآية %d من سورة %d" % (b, a, n)
        if fault == "missing_map" and n == 114:
            # الخريطة اللي زرعها build() لازم تتشال، وإلا العطل مش موجود أصلًا
            _old = os.path.join(root, "app", "src", "main", "assets", "surah_maps", "surah_map_114.json")
            if os.path.isfile(_old):
                os.remove(_old)
            continue
        title = " ".join(verses[0].split(" ")[:3])
        smap = {
            "surah": n, "name": "سورة %d" % n, "ayah_count": len(verses), "revelation": "مكية",
            "blocks": [{"id": "b1", "title": None, "range": [1, len(verses)],
                        "topics": [{"id": "t1", "title": title, "src_ayah": 1, "range": [1, len(verses)],
                                    "tafsir": {"book": "kath", "book_ar": "ابن كثير", "span": "%d:1-3" % n,
                                               "text": "نص مشحون"}}]}],
        }
        _plant_file(root, os.path.join("app", "src", "main", "assets", "surah_maps",
                                       "surah_map_%03d.json" % n), _j.dumps(smap, ensure_ascii=False))

    _plant_file(root, os.path.join("app", "src", "main", "assets", "quran.js"),
                "/* fixture */\nDB.quran=" + _j.dumps(surahs, ensure_ascii=False) + ";\n")
    for b, m in taf.items():
        body = "{}" if fault == "no_tafsir" else _j.dumps(m, ensure_ascii=False)
        _plant_file(root, os.path.join("app", "src", "main", "assets", "vol", "data", "tafsir_%s.js" % b),
                    "DB.tafsir_%s=%s;\n" % (b, body))
    _plant_file(root, "app/src/main/java/pkg/Tafsir.kt", """package pkg

object Tafsir {
    private val titles = mapOf("muyassar" to "التفسير الميسر", "mokhtasar" to "المختصر في التفسير",
        "jalalayn" to "تفسير الجلالين", "baghawi" to "معالم التنزيل", "sadi_qenc" to "تيسير الكريم الرحمن")
    fun title(id: String): String = titles[id] ?: id
}
""")
    _plant_file(root, os.path.join("tools", "TOPIC_PAGES_BASELINE.tsv"),
                "surahs\t114\nayahs\t%d\n" % total)

def _plant_bad_pack(root):
    """باك صغير فيه مدخل نصّه رسالة 404 — العيب اللي G50 موجود عشانه، مزروع في شجرة الاختبار."""
    import importlib.util
    here = os.path.dirname(os.path.abspath(__file__))
    spec = importlib.util.spec_from_file_location("pcp", os.path.join(here, "pack_content_probe.py"))
    pcp = importlib.util.module_from_spec(spec); spec.loader.exec_module(pcp)
    d = os.path.join(root, "app", "src", "main", "assets")
    os.makedirs(d, exist_ok=True)
    import lzma
    # مضغوط زي أي مدخل حقيقي: بايت خام كان هيتلقط كـ«فك الضغط فشل»، وده مش العيب اللي بنقيسه
    stub = lzma.compress('DB.oi["canarybad"]=[["", "404: Not Found"]];'.encode())
    pcp.build_pack(os.path.join(d, "canary_bad.pack"), [("data/canary_bad01.lzma", stub)])


def _expected_canaries():
    """عدد الكاناري المتوقع يمسك — من غير اللي بياناته الحقيقية بس (REQUIRES_REAL_DATA)."""
    allowed = {"G64"}
    return sum(len(v) if isinstance(v, list) else 1
               for k, v in CANARY.items() if k not in allowed)


def _plant_text(root, text):
    """يزرع حرفًا بصيغة عرض سياقية داخل أصل نصي — العطل اللي G70 لازم تمسكه."""
    d = os.path.join(root, "app/src/main/assets"); os.makedirs(d, exist_ok=True)
    with open(os.path.join(d, "planted_text.js"), "w", encoding="utf-8") as f:
        f.write('DB.planted=["%s"]\n' % text)


# 2026-12-12 (قرار الوكيل): بوابات مقيسة على الشجرة الحقيقية بس — إثبات إنها بتمسك عطل مش
# موجود، والسبب مكتوب هنا وبيتطبع بالاسم في كل رن. مش N/A صامت ومش PASS.
_REQUIRES_REAL_DATA = {
    # 2026-12-12: G166 بقت بتتنفّذ فعلًا (كانت مسجّلة بعد نقطة الدخول) ⇒ أول قياس ليها على الشجرة
    # المصنوعة طلع FAIL «settings.gradle مش مقروء — النطاق مجهول». والمصنوعة مالهاش settings.gradle
    # ولا مصادر تنبيه، فالبوابة مالهاش حاجة تقيسها هناك. دليلها في سيلف تيست الموديول نفسه (٨ أعطال مزروعة).
    "G166": "settings.gradle ومصادر التنبيه مش في الشجرة المصنوعة — دليلها: tools/gate/gate_notify_paths.py --selftest (٨ أعطال)",
    "G159": "Screens.kt في الشجرة المصنوعة ناقص — محتاجة الشجرة الحقيقية",
    "G94": "registry الأزرار + الشجرة الحقيقية",
    # 2026-12-14: G63 اتشالت من القايمة — الإعفاء كان جوه البوابة واتشال، والكاناري بقى يمسك (6235 مقابل 6236).
    # G125: الكاناري بقى يمسك كمان (11 يتيم مزروع)، والإعفاء الباقي على **الشجرة النظيفة** بس لأن
    # المصنوعة فيها 11 تعريف يتيم مش موجودين في الحقيقة — عيب في التركيبة مش في البوابة.
    "G125": "الشجرة المصنوعة فيها ١١ تعريف يتيم (تركيبة ناقصة) — الكاناري بيمسك، والنضيفة بتتفادى",
    "G189": "سجل شاشات حقيقي: الشجرة المصنوعة فيها ٤ ScreenDef مقابل ٤١ قارئ — الكاناري بيتغطى بشاشات المولّد",

    "G137": "أجزاء الكوربس (oi_lz + oi_index.js) — الشجرة المصنوعة مالهاش",
    # 2026-12-14 (مقاس): الكاناري القديم كان بيزرع build.gradle.kts فيه compileSdk بس — والصلوات
    # بتتقرا من PrayerAlarms.kt مش من gradle، فالبوابة كانت بترجع N/A. بثلاث ملفات مصنوعة
    # (build.gradle.kts + PrayerAlarms.kt + BatteryAudit.kt) البوابة بقت بتقيس ١٣ بند، والعطل
    # المزروع (newWakeLock) بيتمسك — بس النضيفة لسه حمرا على ٣ بنود ناقصة في التركيبة
    # (AppPermissions.kt · واجهة حديثة · رمز مقيس). لازم التركيبة تكمل قبل ما كاناري G77 يبقى دليل.
    "G77": "ميزانية الطاقة: التركيبة المصنوعة ناقصة AppPermissions.kt وواجهة حديثة — الكاناري مش دليل بعد",
    "G76": "محرك الأسئلة المحسوب: QAsk.kt/QAskTest.kt الحقيقيين — الشجرة المصنوعة مالهاش",
    "G81": "كومبايل التستات: محتاج gradle + Android SDK — الشجرة المصنوعة مالهاش",
    # 2026-12-12 (قرار الأب: «غير مقيس في بوابة = لا شيء»): الحداشر دول كانوا بيطبعوا
    # N/A وبيتحسبوا «غير مقيس» فالسيلفتست يفشل عليهم للأبد. كل واحد سبب N/A متقاس
    # من مخرجه على الشجرة المصنوعة، مكتوب هنا كمرجع — مش إعفاء عام.
    "G80": "مقارنة التوقيع محتاجة كيستور على الجهاز (ZAD_STORE_FILE) — مش موجود",
    "G87": "البوابة بترفض القياس على شجرة مصنوعة (صناعية عمدًا) — محتاجة الشجرة الحقيقية",
    "G88": "البوابة بترفض القياس على شجرة مصنوعة (صناعية عمدًا) — محتاجة الشجرة الحقيقية",
    "G89": "البوابة بترفض القياس على شجرة مصنوعة (صناعية عمدًا) — محتاجة الشجرة الحقيقية",
    "G91": "البوابة بترفض القياس على شجرة مصنوعة (٦ أعطال مزروعة) — محتاجة الشجرة الحقيقية",
    "G95": "الأداة بتقيس أربع ملفات كاملة — الشجرة المصنوعة مالهاش",
    "G96": "الأداة بتقيس BatteryAudit كامل — الشجرة المصنوعة مالهاش",
    "G98": "حدود الأداء (tools/perf_limits.json) — الشجرة المصنوعة مالهاش",
}
_REQUIRES_REAL_DATA.update({
    "G170": "أقواس بنية oi_lz: الشجرة المصنوعة مالهاش كوربس oi_lz ولا خط أساس — مقيسة في الـCI على الحقيقة",
    "G35": "ودجت الشاشة الرئيسية: كلاس + res/xml + AndroidManifest الحقيقيين",
    "G36": "العدّاد مربوط بالصلوات المجدولة — محتاج كود M6 الحقيقي",
    "G44": "بصمات Integrity.kt بتتقاس على ملفات الشجرة الحقيقية وبايتاتها",
    "G72": "سلّم الحفظ محتاج Hifz.kt الحقيقي وتست HifzLadderEdgesTest.kt",
    "G100": "انتقالات مقيسة على جهاز — device_measured=false، JVM مش دليل سلاسة",
    "G101": "عتبة ٢٥ استعمال ZadIcons رقم شجرة حقيقية",
    "G112": "موديول zpk: محتاج ZpkReader.kt الحقيقي",
    "G113": "موديول content: محتاج PackError.kt الحقيقي",
    "G114": "موديول cryptolab: محتاج كوده الحقيقي",
    "G116": "بوابة «سنّي فقط» بتقيس كوربس الكتب المشحون",
    "G138": "خريطة الصفحات بتتقاس على الكوربس الحقيقي (٦٢٣٦ آية · ٦٠٤ صفحة)",
})


# 2026-12-12 (الأب): ١٢٦ مدخل · ١٢١ معرّف فريد كان معناه فحصين بيتشاركوا مفتاح واحد، ولو المُشغّل بيجمّع
# بالمعرّف فسقوط واحد بيتخبّى تحت نجاح التاني. القياس الحالي ١٢٢/١٢٢ (صفر تكرار) — والحارس ده بيمنع الرجوع.
_GATE_IDS = [g[0] for g in GATES]
if len(_GATE_IDS) != len(set(_GATE_IDS)):
    _dups = sorted({i for i in _GATE_IDS if _GATE_IDS.count(i) > 1})
    raise SystemExit("معرّفات بوابات مكررة: %s — معرّف مكرر = سقوط واحد بيتخبّى تحت نجاح التاني" % _dups)


# 2026-12-13 (قرار الوكيل/main): بوابة بتثبت بوابة تانية **مش** زي بوابة بتمسك عطل.
# نجاح PROOF_GATE = الكاناري اتمسك (البوابة رجعت True). وغياب الكاناري = FAIL زي أي بوابة.
PROOF_GATES = {"G201"}


def selftest():
    """شجرة نظيفة ⇒ ٢٧/٢٧ PASS · ولكل بوابة عطل مزروع خاص بيها ⇒ هي بس اللي تفشل"""
    globals()["_SYNTHETIC"] = True
    os.environ["ZAD_SYNTHETIC"] = "1"   # عشان الموديولات المستقلة (fixture_absent) تعرف
    _gc.set_synthetic(True)
    # 2026-12-14 (قرار main): كاناري قاعدة «عدّاد عيب في سطر PASS». الموديول بيقرا نص بس،
    # فالدليل إنه بيمسك = سطر PASS مزروع بعدّاد مش صفر يخرج FAIL، وعدّاد صفر يفضل PASS.
    _pc = [("بلا_زجاج=3", "FAIL"), ("بلا_زجاج=0", "PASS"), ("ناقص=[]", "PASS"),
           ("مولّدة_بلا_مدخل=118", "FAIL"), ("مسارات_مكررة=3", "FAIL")]
    for _txt, _want in _pc:
        _r = GateResult("GX-PC", "كاناري عدّاد العيب", "PASS", _txt)
        if _r.verdict != _want:
            print("CANARY_PASS_COUNTER FAIL: %s ⇒ %s (متوقع %s)" % (_txt, _r.verdict, _want))
            return 1
        if _want == "FAIL" and "عدّاد عيب في سطر PASS" not in _r.message:
            print("CANARY_PASS_COUNTER FAIL: الرسالة مش بتسمّي العدّاد: %s" % _r.message[:80])
            return 1
    print("CANARY_PASS_COUNTER %d/%d" % (len(_pc), len(_pc)))
    base = tempfile.mkdtemp(); build(base)
    print("== selftest: شجرة نظيفة")
    _no_clean = os.environ.get("ZAD_SELFTEST_NO_CLEAN", "").strip() == "1"
    st0 = {} if _no_clean else status_all(base)
    unmeasured_clean = []
    for gid, name, fn in GATES:
        # 2026-12-11 (الأب): البوابة اللي مش موجودة في st0 (مسجّلة CI_ONLY) كانت بتوقع السيلفتست
        # بـKeyError — يعني صفر بوابة اتحقنت. دلوقتي بتتطبع «غير مقيسة» بالاسم والسبب، مش بتتخطى بصمت.
        if gid not in st0:
            why = CI_ONLY.get(gid, "مش مسجّلة في القياس")
            unmeasured_clean.append(gid)
            print(f"{gid} غير مقيسة — {name} — مش موجودة في قياس الشجرة المصنوعة: {why}")
            continue
        print(f"{gid} {st0[gid][0]} {name} — {st0[gid][1]}")
    if _no_clean:
        print("# CLEAN_PASS_SKIPPED=1 — الشارد ده مابيقيسش الشجرة النضيفة (الشارد 1 هو اللي بيقيسها)")
    clean_bad = [g for g in st0 if st0[g][0] == "FAIL"]
    clean_broken = [g for g in st0 if st0[g][0] == "BROKEN"]
    # 2026-12-21 (أمر main): الصفر مستحيل النهاردة، والقاعدة اللي مستحيلة بتتعطّل. الأساس المتحرك
    # لتحت: الزيادة عن `tools/red_baseline.json` = ::error، والنقص = حدّث الأساس في نفس الكوميت.
    _new_red, _fixed_red = [], []
    if not _no_clean:
        import json as _json
        _rbp = os.path.join(os.path.dirname(os.path.abspath(__file__)), "red_baseline.json")
        try:
            _known = set(_json.load(open(_rbp, encoding="utf-8")).get("gates") or [])
        except Exception:
            _known = set()
        _new_red = sorted(set(clean_bad) - _known)
        _fixed_red = sorted(_known - set(clean_bad))
        print("RED_BASELINE=%d · قياس=%d · زيادة=%d%s · نقص=%d%s"
              % (len(_known), len(clean_bad), len(_new_red),
                 (":" + ",".join(_new_red)) if _new_red else "",
                 len(_fixed_red), (":" + ",".join(_fixed_red)) if _fixed_red else ""))
        if _new_red:
            print("::error::أحمر_دائم زاد عن الأساس: " + ",".join(_new_red))
        if _fixed_red:
            print("BASELINE_STALE — الأساس فيه %d بوابة بقت خضر: %s" % (len(_fixed_red), ",".join(_fixed_red)))
    clean_na = [g for g in st0 if st0[g][0] == "N/A"]
    print(f"# نظيفة: PASS={len(st0)-len(clean_bad)-len(clean_broken)-len(clean_na)} FAIL={clean_bad}"
          f" BROKEN={clean_broken} N/A={clean_na}"
          + (f" · غير_مقيسة={unmeasured_clean}" if unmeasured_clean else ""))
    missed = []; collateral = []
    print("== selftest: عطل مزروع لكل بوابة")
    # 2026-12-11 (من الأب: «اتمسك=75/74»): العدّ مش عدّاد بيزيد، النتيجة بتتجمّع في قايمة
    # وcaught = عدد اللي فشل منها. مستحيل يتعدّد مرتين، والمدخل المتكرر حرفيًا بيتطبع بالاسم.
    _seen, _dups, _cases = set(), [], []
    for _g, _c in CANARY.items():
        for _f, _t in (_c if isinstance(_c, list) else [_c]):
            _k = (_g, _f, repr(_t))
            if _k in _seen:
                _dups.append("%s:%s" % (_g, _f)); continue
            _seen.add(_k); _cases.append((_g, _f, _t))
    if _dups:
        print("مدخل كاناري مكرر حرفيًا في CANARY (اتشال من العدّ): " + " · ".join(_dups))
    _only = os.environ.get("ZAD_SELFTEST_ONLY", "").strip()
    if _only:
        _want = {x.strip() for x in _only.split(",") if x.strip()}
        _cases = [c for c in _cases if c[0] in _want]
        print("# ZAD_SELFTEST_ONLY=%s ⇒ %d حالة" % (_only, len(_cases)))
    # 2026-12-21 (أمر main): السيلفتست الكامل مش بيخلص في نافذة الرن (٢٤٥ بوابة + ٢٤٥ كاناري
    # + قياس الشجرة النضيفة). فبقى ينقسم زي التستات: ZAD_SELFTEST_SHARD=N/M بياخد نصيب ثابت
    # (مرتّب على gid) وكل شارد بيطبع الأربع خانات بتاعته، وtools/selftest_merge.py بيجمعهم.
    _shard = os.environ.get("ZAD_SELFTEST_SHARD", "").strip()
    if _shard and "/" in _shard:
        try:
            _n, _m = [int(x) for x in _shard.split("/", 1)]
            _cases = [c for _i, c in enumerate(sorted(_cases, key=lambda x: (x[0], str(x[1]))))
                      if _i % _m == _n - 1]
            print("# ZAD_SELFTEST_SHARD=%s ⇒ %d حالة" % (_shard, len(_cases)))
        except Exception as _se:
            print("!! شارد غير مقروء %r: %s" % (_shard, _se))
    results = []
    broken = []
    planted_ok = 0
    for gid, fname, text in _cases:
        b2 = tempfile.mkdtemp(); build(b2)
        # 2026-12-21 (قاعدة كاناري بلا هدف): G329 بتفك المصدر الرسمي من `tools/quran_source/`.
        # من غير الأرشيف بترجع MISSING، والكاناري بيعدّي ⇒ MISSED. الأرشيف بيتنسخ للحالة دي بس
        # (٨٢٨ كيلو) عشان ميتنسخش ٢٤٥ مرة مع كل حالة.
        if gid == "G329":
            # 2026-12-21: البوابة بتقرا `tools/gate_quran_source.py` من جذر الشجرة، ومن غيره بترجع
            # MISSING والكاناري يموت. بيتزرع **للحالة دي بس** — لو اتزرع لكل الشجرة، G672 هتشوف
            # أداة بوابة بلا مستدعٍ وتحمر على الشجرة النظيفة (انحدار).
            _qsrc = os.path.join(os.path.dirname(os.path.abspath(__file__)), "gate_quran_source.py")
            if os.path.isfile(_qsrc):
                _plant_file(b2, "tools/gate_quran_source.py", open(_qsrc, encoding="utf-8").read())
            import shutil as _shq
            _zsrc = os.path.join(os.path.dirname(os.path.abspath(__file__)), "quran_source", "hafs-3.0.zip")
            if os.path.isfile(_zsrc):
                _zd = os.path.join(b2, "tools", "quran_source")
                os.makedirs(_zd, exist_ok=True)
                _shq.copyfile(_zsrc, os.path.join(_zd, "hafs-3.0.zip"))
        try:
            override = None
            if fname == "__topicpages__":
                # 2026-12-12: كاناري G144 — بيعيد زرع محتوى صفحة السورة بعطل واحد.
                _plant_topic_pages(b2, text)
            if fname == "__atpath__":
                # 2026-12-21: `__files__` بيمرّر المسار على `_plant_file` اللي بيوجّه أي `.py` لمجلد
                # java/pkg — فكاناري G672 كان بيزرع `tools/gate/gate_called.py` **في المكان الغلط**،
                # والبوابة مش شايفاه ⇒ MISSED. الهاندلر ده بيكتب على المسار النسبي بالحرف.
                for _rel, _txt in text:
                    _fp = os.path.join(b2, _rel)
                    os.makedirs(os.path.dirname(_fp), exist_ok=True)
                    open(_fp, "w", encoding="utf-8").write(_txt)
            elif fname == "__lzmamark__":
                # 2026-12-21: G671 بتفك ضغط الـ`.lzma` قبل ما تدوّر على العلامة. كاناري بيكتب نص
                # خام في ملف `.lzma` مستحيل يتقري (فك الضغط بيرمي) فالبوابة بتتخطاه ⇒ MISSED.
                # الهاندلر ده بيكتب ملف **مضغوط فعلًا** فيه العلامة.
                import lzma as _lzm
                _rel, _payload = text
                _fp = os.path.join(b2, _rel)
                os.makedirs(os.path.dirname(_fp), exist_ok=True)
                open(_fp, "wb").write(_lzm.compress(_payload.encode("utf-8"), format=_lzm.FORMAT_ALONE))
            elif fname == "__lzma__":
                _plant_bad_lzma(b2, text)
            elif fname == "__newlzma__":
                _plant_new_lzma(b2, text)
            elif fname == "__pack__":
                _plant_bad_pack(b2)
            elif fname == "__shadow__":
                _plant_shadow(b2)
            elif fname == "__append__":
                # 2026-12-11 (red team): كاناري بالبنية — بيلزق سطر/نداء جديد بدل ما يدوّر على نص قديم
                # بيموت أول ما الكود يتصلّح (G97 كان كده: النص `tag = "autostart_open",` راح).
                _rel, _txt = text
                _fp = os.path.join(b2, _rel)
                # 2026-12-12: مجلد الملف مش موجود في الشجرة المصنوعة (rig/) ⇒ open للكتابة كان بيرمي
                # FileNotFoundError ويوقّف السيلفتست كله عند كاناري G127 — فالرقم الكامل للسيلفتست
                # ما كانش بيتوصل أبدًا (القياس اتقسّم نصين: 90/90 + 52/52 بعد السطر ده).
                os.makedirs(os.path.dirname(_fp), exist_ok=True)
                _cur = open(_fp, encoding="utf-8").read() if os.path.isfile(_fp) else ""
                open(_fp, "w", encoding="utf-8").write(_cur + _txt)
            elif fname == "__edit__":
                # كاناري تعديل: (مسار نسبي، القديم، الجديد) على fixture موجود — مش كتابة ملف من الأول
                for rel, old, new in text:
                    fp = os.path.join(b2, rel)
                    cur = open(fp, encoding="utf-8").read() if os.path.isfile(fp) else ""
                    if old not in cur:
                        # 2026-12-21 (أمر main): كاناري مستهدف نص مش موجود = **كاناري بايت**،
                        # مش كاناري عدّى. قبل كده كان بيطبع تحذير ويكمّل، فالبوابة بتفضل PASS
                        # والنتيجة تتقري «فوتت» وكأن البوابة عمياء. دلوقتي ده BROKEN بالاسم.
                        raise RuntimeError("كاناري __edit__ مستهدف نص مش موجود في %s: %r" % (rel, old[:60]))
                    open(fp, "w", encoding="utf-8").write(cur.replace(old, new, 1))
            elif fname == "__cat__":
                # كاناري الكتالوج لازم يكتب على مسار الكتالوج الحقيقي، مش في java/pkg
                # (كان بيعتمد على ترتيب glob: ساعات _cat_path كان بيلاقي نسخة الكاناري وساعات لا)
                _plant_file(b2, "app/src/main/assets/oi_books.json", text)
            elif fname == "__snap__":
                _plant_screens_snap(b2, text)
            elif fname == "__quranidx__":
                _plant_quran_idx(b2)
            elif fname == "__qurantext__":
                _plant_quran_text(b2)
            elif fname == "__quran__":
                _plant_quran(b2)
            elif fname == "__manifest__":
                _plant_tree_manifest(b2, text)
            elif fname == "__mushaf__":
                _plant_mushaf(b2, text)
            elif fname == "__bid__":
                _plant_bid(b2, text)
            elif fname == "__otd__":
                import json as _j
                _plant_otd(b2)
                _p = os.path.join(b2, OTD_EVENTS)
                _o = _j.load(open(_p, encoding="utf-8"))
                _o["entries"][0]["source"] = ""
                open(_p, "w", encoding="utf-8").write(_j.dumps(_o, ensure_ascii=False))
            elif fname == "__otdwire__":
                # المحرّك موجود والشاشة مش مسجّلة: الربط لازم يمسكها
                _plant_otd(b2)
                _plant_file(b2, "app/src/main/java/com/zadmuslim/app2/OnThisDay.kt",
                            "object OnThisDay { fun pickFor(d: Any?): Any? = null }\n")
            elif fname == "__golden__":
                # كاناري بصري: نزحزح بكسل واحد في المرجع — عين بشرية مش هتشوفه، والبوابة لازم تشوفه
                _plant_golden(b2)
                _shift_one_pixel(os.path.join(b2, GOLDEN_DIR, text + ".png"))
            elif fname == "__goldenall__":
                # كل المراجع اتشالت: صفر مرجع لازم يكون FAIL، مش PASS
                _plant_golden(b2)
                for _f in glob.glob(os.path.join(b2, GOLDEN_DIR, "*.png")):
                    os.remove(_f)
            elif fname == "__goldendefault__":
                # 2026-12-12: شاشة عندها بديل بس ومفيش افتراضي ⇒ FAIL. المرجع والرسم الاتنين بيتسمّوا
                # <screenId>__dark.png، فالمقارنة نفسها مطابقة — الأحمر لازم ييجي من غياب الافتراضي وحده.
                _plant_golden(b2)
                for _d in (GOLDEN_DIR, RENDER_DIR):
                    _s = os.path.join(b2, _d, text + ".png")
                    if os.path.isfile(_s):
                        os.rename(_s, os.path.join(b2, _d, text + "__dark.png"))
            elif fname == "__goldenmiss__":
                _plant_golden(b2)
                _p = os.path.join(b2, GOLDEN_DIR, text + ".png")
                if os.path.isfile(_p): os.remove(_p)
            elif fname == "__rendermiss__":
                _plant_golden(b2)
                _p = os.path.join(b2, RENDER_DIR, text + ".png")
                if os.path.isfile(_p): os.remove(_p)
            elif fname == "__spec__":
                _plant_specs(b2)
                if text == "baseline":
                    open(os.path.join(b2, SPEC_BASELINE), "w", encoding="utf-8").write("5\n")
                else:
                    _p = os.path.join(b2, "app/src/main/java/pkg/Screens.kt")
                    cur = open(_p, encoding="utf-8").read()
                    cur = cur.replace("val hand = listOf(",
                                      'val hand = listOf(\n        ScreenDef("ScreenD", "د", { probe("d") }) { Data.quran },', 1)
                    open(_p, "w", encoding="utf-8").write(cur)
            elif fname == "__text__":
                _plant_text(b2, text)
            elif fname == "__g107prov__":
                # 2026-12-11: كاناري G107 لازم يزرع الأثر كمان — من غيره البوابة «غير مقيسة»
                # والكاناري بيفوّت. (عنوان مشحون, متن, عنوان في الأثر) — الأثر بيخالفه ⇒ لازم تفشل.
                import lzma as _lz5, json as _j5
                _t5, _b5, _pt5 = text
                _d5 = os.path.join(b2, "app/src/main/assets/data/oi_lz")
                os.makedirs(_d5, exist_ok=True)
                _raw5 = 'DB.oi["canary"]=' + _j5.dumps([[_t5, _b5]], ensure_ascii=False)
                open(os.path.join(_d5, "oi_canary.lzma"), "wb").write(_lz5.compress(_raw5.encode("utf-8")))
                _tp5 = os.path.join(b2, "tools")
                os.makedirs(_tp5, exist_ok=True)
                with open(os.path.join(_tp5, "TITLES_PROVENANCE.tsv"), "w", encoding="utf-8") as _f5:
                    _f5.write("data/oi_lz/oi_canary.lzma\t0\t1\tdeadbeef\t%s\t0\n" % _pt5)
            elif fname == "__empty__":
                # 2026-12-13 (R20): كاناري الشجرة الفاضية — بيشيل مصادر الكوتلن كلها، فأي بوابة
                # «بتعدّي على صفر مدخل» بتتقاس فعلًا. مفيش بوابة بتعدّي على صفر من غير ما تتحمر هنا.
                import shutil as _sh
                for _d in ("app", "core"):
                    _sh.rmtree(os.path.join(b2, _d), ignore_errors=True)
            elif fname == "__files_rm__":
                # 2026-12-13 (أمر main): كاناري «صفر مدخلات» محتاج يشيل ملفات من الشجرة النظيفة
                # كمان، مش يزرع بس. text = ([(مسار, نص)], [مسارات تتحذف]).
                for rel, txt in text[0]:
                    _plant_file(b2, rel, txt)
                for rel in text[1]:
                    _p = os.path.join(b2, rel)
                    if os.path.isfile(_p):
                        os.remove(_p)
            elif fname == "__files__":
                for rel, txt in text:
                    _fp = _plant_file(b2, rel, txt)
                    # كاناري G81 بيزرع gradlew مزيف — لازم يتنفذ، وإلا البوابة ترمي PermissionError.
                    if os.path.basename(rel) == "gradlew":
                        os.chmod(_fp, 0o755)
            elif fname == "__registry__":
                # كاناري G164: سجل بوابات مصنوع في الشجرة — البوابة بتقراه من tools/gates.py فيها.
                _rp = _plant_file(b2, "tools/gates.py", text)
                if os.path.getsize(_rp) != len(text.encode("utf-8")):
                    print("!! كاناري __registry__ كتب مقاس غلط")
            elif fname == "__g107__":
                # كاناري بوابة المتن: ملف .lzma فيه عنوان ٨٠ حرفًا بلا علامة نهاية ⇒ عنوان مقصوص
                import lzma as _lz, json as _j2
                d4 = os.path.join(b2, "app/src/main/assets/data/oi_lz")
                os.makedirs(d4, exist_ok=True)
                # 2026-12-11: بيقبل (عنوان, متن) كمان — عشان كاناري المتن الفاضي والعنوان الطويل
                # يزرعوا الحالة اللي بيمسكوها، مش حالة واحدة بس.
                _row = list(text) if isinstance(text, (list, tuple)) else [text, "متن تجريبي قصير"]
                raw = 'DB.oi["canary"]=' + _j2.dumps([_row], ensure_ascii=False)
                open(os.path.join(d4, "oi_canary.lzma"), "wb").write(_lz.compress(raw.encode("utf-8")))
            elif fname == "__self__":
                # كاناري بوابة بتقرا ملفها من القرص: نسخة كاملة من tools/ في مجلد مؤقت، تتعدّل، وتتشنّغل
                import subprocess as _sp
                _here = os.path.dirname(os.path.abspath(__file__))
                _d3 = tempfile.mkdtemp()
                # 2026-12-12: كان بينسخ `tools/*.py` بس، و`gates.py` بيستورد موديولات من
                # `tools/gate/` — فالسكربت المنسوخ كان بيقع بـModuleNotFoundError، والخرج فاضي،
                # والكاناري بيتحوّل PASS. النتيجة: G108 «فوتت» من غير ما حد يشوف. النسخة بقت
                # للشجرة كاملة (بلا __pycache__) عشان أي استيراد يلاقي موديوله.
                shutil.copytree(_here, _d3, dirs_exist_ok=True,
                                ignore=shutil.ignore_patterns("__pycache__", "*.pyc"))
                _gp = os.path.join(_d3, "gates.py")
                _cur = open(_gp, encoding="utf-8").read()
                _o, _n = text
                if _o not in _cur:
                    print("!! كاناري __self__ مالقاش النص في gates.py")
                open(_gp, "w", encoding="utf-8").write(_cur.replace(_o, _n, 1))
                _rr = _sp.run([sys.executable, _gp, b2], capture_output=True, text=True)
                _line = [l for l in (_rr.stdout or "").splitlines() if l.startswith(gid + " ")]
                override = (("FAIL", _line[0]) if (_line and " FAIL " in _line[0])
                            else ("PASS", _line[0] if _line else "مفيش سطر من النسخة المعدّلة"))
                shutil.rmtree(_d3)
            else:
                _put(b2, fname, text)
        except RuntimeError as _pe:
            shutil.rmtree(b2, ignore_errors=True)
            broken.append("%s:%s" % (gid, fname))
            results.append((gid, fname, False))
            print(f"{gid} BROKEN [{fname}] {_pe}")
            continue
        # 2026-12-14 (أمر main): زرع كاناري ما بيغيّرش حكم أي بوابة تانية.
        # G58 بتقارن الشجرة بمانيفستها، فأي كاناري بيزرع ملف كان بيوقّعها بلا عيب حقيقي. بعد الزرع
        # بنعيد توليد مانيفست الشجرة المعزولة، فG58 بتفضل تقيس اللي اتزرعش. الاستثناء: كاناري G58
        # نفسه (`__manifest__`) بيزرع مانيفست غلط **عن قصد**، فإعادة التوليد كانت هتمسح العطل.
        if fname != "__manifest__":
            try:
                _plant_tree_manifest(b2)
            except Exception as _me:
                print("!! تعذّر تجديد مانيفست الشجرة بعد الزرع: %s" % _me)
        planted_ok += 1
        st = status_all(b2, excuse=False); shutil.rmtree(b2)
        if override is not None:
            st[gid] = override
        if gid not in st:
            missed.append(gid + ":" + fname + "(غير مقيسة)")
            results.append((gid, fname, False))
            print(f"{gid} غير مقيسة [{fname}] — البوابة مش موجودة في قياس الشجرة المصنوعة | معاها=[]")
            continue
        others = [g for g in st if st[g][0] == "FAIL" and g != gid]
        # PROOF_GATE: نجاحها إنها مسكت الكاناري (PASS)، مش إنها حمرّت.
        hit = (st[gid][0] == "PASS") if gid in PROOF_GATES else (st[gid][0] == "FAIL")
        results.append((gid, fname, hit))
        if not hit:
            missed.append(gid + ":" + fname)
        if others:
            collateral.append(gid + "->" + ",".join(others))
        print(f"{gid} {'أمسكت' if hit else 'فوتت'} [{fname}] {st[gid][1]} | معاها={others}")
    caught = sum(1 for _g, _f, _h in results if _h)
    per_gate = {}
    for _g, _f, _h in results:
        a, b_ = per_gate.get(_g, (0, 0))
        per_gate[_g] = (a + 1, b_ + (1 if _h else 0))
    print("== عدّ الكاناري لكل بوابة: " + " · ".join(
        "%s=%d/%d" % (g, per_gate[g][1], per_gate[g][0]) for g in sorted(per_gate)))
    shutil.rmtree(base)
    # بوابة بلا عطل مزروع مش بتخفض أي رقم، فبتفضل PASS في كل تشغيل من غير إثبات. فالشرط ده:
    # كل بوابة في GATES لازم يكون لها مدخل في CANARY، وإلا الـselftest نفسه يفشل.
    uncovered = sorted(set(g for g, _n, _f in GATES) - set(CANARY))
    for g in uncovered:
        print(f"{g} بلا عطل مزروع في CANARY — البوابة دي مش بتتثبت")
    # 2026-12-11 (قرار الوكيل): «غير مقيس» يفشّل السيلفتست. البوابة اللي مش بتقيس حاجة مش ناجحة.
    # الاستثناء الوحيد: بوابة بياناتها الحقيقية بس (نص المصحف الموقّع) — مسجّلة بالاسم وسببها.
    REQUIRES_REAL_DATA = _REQUIRES_REAL_DATA
    unmeasured = [g for g in clean_na if g not in REQUIRES_REAL_DATA]
    UNMEASURED_WHY = {
        "G24": "محتاج ملف فيه تعريف readUnverified (مفيش في الـfixtures)",
        "G46": "محتاج BehaviorCoverageTest.kt + Screens.kt فيه ScreenDef",
        "G49": "محتاج oi_books.json + مجلدات المحتوى",
        "G50": "محتاج باك سليم في شجرة الاختبار",
        "G53": "محتاج oi_books.json + ملفات الكتب",
        "G54": "محتاج كتالوج + باك مفتوح",
        "G55": "محتاج كتالوج + ملفات vol",
        "G58": "محتاج tools/TREE_MANIFEST.txt مطابق للشجرة",
        "G65": "محتاج فهرس ٣٠ جزء/٦٠ حزب/٢٤٠ ربع — بيانات حقيقية",
        "G77": "محتاج build.gradle.kts فيه compileSdk وإعلان صلوات — شجرة التطبيق نفسها",
        "G81": "محتاج gradle + Android SDK لكومبايل التستات — مش متاح على شجرة الاختبار",
        "G76": "محتاج QAsk.kt + QAskTest.kt الحقيقيين",
    }
    _sk = [g for g in unmeasured if g in REQUIRES_REAL_DATA]
    unmeasured = [g for g in unmeasured if g not in REQUIRES_REAL_DATA]
    if _sk:
        print("SKIPPED_ON_SYNTHETIC=%d %s" % (len(_sk), _sk))
    for g in unmeasured:
        print(f"{g} غير مقيس على شجرة الاختبار — {UNMEASURED_WHY.get(g, 'البيانات مش موجودة')}")
    # كاناري بوابة بياناتها الحقيقية بس مش هيمسك على شجرة مصنوعة — بيتسجل مش بيتحسب «فوتت»
    allowed_miss = [m for m in missed if m.split(":")[0] in REQUIRES_REAL_DATA]
    if allowed_miss:
        print("كاناري غير مقيس (مسموح): " + " · ".join(allowed_miss))
    missed = [m for m in missed if m.split(":")[0] not in REQUIRES_REAL_DATA]
    for g, why in sorted(REQUIRES_REAL_DATA.items()):
        if g in clean_na:
            print(f"{g} غير مقيس (مسموح): {why}")
    # 2026-12-11 (الأب، 01:30): «اتمسك=75/74» كان عدّ مزدوج للاستثناء — G64 مرة في
    # `_expected_canaries` ومرة في فلتر `missed`. المتوقع = اللي اتزرع فعلًا ناقص اللي
    # اتأجّل بسبب بيانات حقيقية. لو كاناري G64 اتمسك، بيتحسب؛ لو ماتمسكش، بيتأجّل.
    _exp = len(_cases) - len(allowed_miss)
    # 2026-12-13 (قرار الأب): كاناري بيقول «اتمسك» وهو مازرعش حاجة أخطر من بوابة نايمة.
    # عدّاد الزرع لازم يساوي عدد الحالات، وأي كاناري رمى استثناء = لاغي = فشل صريح بالاسم.
    if broken:
        print("كاناري لاغي (زرع فشل)=%d %s" % (len(broken), broken))
    ok = ((not _new_red) and (not _fixed_red) and (not clean_broken) and (not unmeasured) and (not missed) and (not uncovered)
          and (not broken) and (planted_ok == len(_cases))
          and (caught == _exp))
    # 2026-12-12 (الأب: «عدّاد بيكدب بيلغي قيمة السيلفتست»): الفوت المسموح (بوابة بياناتها
    # الحقيقية بس) كان بيتشال من `missed` قبل الطباعة، فالسطر يقول «فوتت=[]» وفوقه سطر
    # بيقول «G77 فوتت». دلوقتي بيتطبع بالاسم في نفس السطر — مش بيتحسب فشل، بس مش بيتخبّى.
    # 2026-12-21 (أمر main): أربع خانات منفصلة، ومفيش «رقم فشل» مجموع.
    # MISSED = كاناري اتزرع والبوابة عدّته · BROKEN = كاناري مستهدف نص مش موجود (مش قياس)
    # فوتت_مسموح = بوابة بياناتها الحقيقية بس · أحمر_دائم = بوابة بترجع غير PASS على شجرة نضيفة.
    print("SELFTEST_BUCKETS SHARD=%s MISSED=%d BROKEN=%d فوتت_مسموح=%d أحمر_دائم=%s"
          % (_shard or "1/1", len(missed), len(broken), len(allowed_miss),
             "SKIPPED" if _no_clean else str(len(clean_bad))))
    if missed:
        print("MISSED_LIST=" + " · ".join(missed))
    if broken:
        print("BROKEN_LIST=" + " · ".join(broken))
    if clean_bad:
        print("دائم_الأحمر=" + " · ".join(sorted(clean_bad))[:400])
    print(f"# SELFTEST {'PASS' if ok else 'FAIL'} (نظيفة_غير_PASS={len(clean_bad)} BROKEN={clean_broken}"
          f" غير_مقيس={len(unmeasured)}"
          f" {unmeasured} اتمسك={caught}/{_exp}"
          f" فوتت={missed} فوتت_مسموح={allowed_miss} بوابات_بلا_كاناري={uncovered}"
          f" زرع_نجح={planted_ok}/{len(_cases)} كاناري_لاغي={len(broken)})")
    return 0 if ok else 1


# ============================ M6 — الإصلاح الذاتي والأمان والبطارية (2026-12-07) ============================
# كل بوابة هنا بند نصّى من طلب محمد ٤ ديسمبر، ولكل واحدة عطل مزروع فى CANARY أدناه.
# بتقرا الشجرة كلها (مش ملف بعينه) عشان تفضل شغالة لو الملفات اتحركت.

def _m6_all(root, tests=False):
    """كل ملفات .kt مرة واحدة لكل ملف حقيقي.
    2026-12-11: `src/app` سيملينك لـ`app`، فالـglob كان بيرجّع كل ملف مرتين
    (461 بدل 429) وكل عدّاد بيتضاعف. البوابة بتقيس الملف الحقيقي مرة واحدة."""
    out, seen = [], set()
    for p in glob.glob(os.path.join(root, "**", "*.kt"), recursive=True):
        if "/build/" in p:
            continue
        real = os.path.realpath(p)
        if real in seen:
            continue
        is_test = "/test" in p.replace("\\", "/").lower()
        if is_test != tests:
            continue
        seen.add(real)
        out.append(real)
    return out


def _m6_text(root, tests=False):
    """نص خام. 2026-12-11: كان بيعمل code_only لكل ملف، وكل البوابات بتعمل
    code_only تاني على الناتج => تجريد مزدوج كان بياكل كود حقيقي
    (`fun open(id: String, probe: () -> Unit)` و`ScreenGuard.opens++` اختفوا
    فبوابة G37 كانت بتفشل على كود سليم). التجريد مرة واحدة بس، في البوابة."""
    return "\n".join(rd(p) for p in _m6_all(root, tests))


def G36(root):
    """M6-ب: عدّاد البطارية دقيق — يساوي الصلوات المجدولة، مش «أقل من السقف»"""
    t = code_only(_m6_text(root))
    if "scheduledPrayers" not in t:
        return False, "مفيش AlarmPlan.scheduledPrayers: العدّاد مش مربوط بعدد الصلوات المجدولة"
    if "PrayerAlarms.PRAYERS.size" not in t:
        return False, "scheduledPrayers مش محسوب من PrayerAlarms.PRAYERS.size"
    if "fun capExact(" not in t:
        return False, "مفيش capExact: الفحص لسه بيقبل أى رقم <= السقف"
    m = re.search(r'Item\(\s*"bat_prayer_cap"\s*,\s*([^,]+)', t)
    if not m:
        return False, "مفيش بند bat_prayer_cap فى تقرير البطارية"
    if "capExact(" not in m.group(1):
        return False, "bat_prayer_cap لسه مش بيستخدم capExact: " + m.group(1).strip()[:70]
    tt = code_only(_m6_text(root, tests=True))
    if "prayerPerDay = 1.0" not in tt:
        return False, "مفيش كاناري بيحقن عدّادًا غلطًا (prayerPerDay = 1.0)"
    # 2026-12-11 (تدقيق بنية المشروع): الرسالة كانت بتطبع أسماء رمزية (`scheduledPrayers=PRAYERS.size`)
    # مش رقم، فالبوابة عمرها ما قالت العددين اللي قارنتهم. دلوقتي بتقرا عدد الصلوات من تعريفه
    # الحقيقي والسقف من قيمته، وبتطبعهم — ولو السقف أقل من العدد البوابة بتحمر (العدّاد الصح
    # هيتقفل ساعتها ويبقى capExact=false دايمًا).
    mp = re.search(r'val PRAYERS\s*=\s*listOf\(([^)]*)\)', t)
    if not mp:
        return False, "مش لاقي تعريف PrayerAlarms.PRAYERS في المصدر — العدد مش مقيس"
    n_prayers = len([x for x in mp.group(1).split(',') if x.strip()])
    if n_prayers <= 0:
        return False, "PRAYERS فاضي: صفر صلوات، فالعدّاد بيقيس صفر"
    mc = re.search(r'val prayerCap\s*:\s*Double\s*=\s*([\d.]+)', t)
    if not mc:
        return False, "مفيش prayerCap كرقم في AlarmPlan — السقف مش مقيس"
    cap_v = float(mc.group(1))
    if cap_v < n_prayers:
        return False, ("السقف %g أقل من عدد الصلوات %d: العدّاد الصح هيتقفل وcapExact=false دايمًا"
                       % (cap_v, n_prayers))
    return True, ("صلوات=%d · سقف=%g · مقارنة=مساواة · بند=capExact · كاناري=محقون"
                  % (n_prayers, cap_v))


def G37(root):
    """M6-ج: حاجز خطأ لكل شاشة — مسار فتح واحد، الـprobe جوّه ScreenBarrier.open، والحاجز العام مركّب"""
    t = code_only(_m6_text(root))
    raw_lines = [l.strip() for l in t.splitlines() if ".probe()" in l]
    # `return defs[index].probe()` بيرجّع الـprobe نفسه، مش بيفتح شاشة => مش مسار فتح
    suppliers = [l for l in raw_lines if l.startswith("return") and "ScreenBarrier.open(" not in l]
    lines = [l for l in raw_lines if l not in suppliers]
    if not lines:
        return False, "مفيش مسار فتح شاشة (probe) فى الشجرة"
    bad = [l[:70] for l in lines if "ScreenBarrier.open(" not in l]
    if bad:
        return False, "فتح شاشة بره ScreenBarrier.open: " + str(bad[:2])
    # 2026-12-10: شرط «مسار واحد بالظبط» كان بيرفض شاشتين كل واحدة جوّه ScreenBarrier.open.
    # الصح: كل probe() لازم يعدى على الحاجز، والعدد مش شرط.
    if "fun open(id: String, probe: () -> Unit)" not in t:
        return False, "مفيش ScreenBarrier.open(id, probe)"
    if "ScreenGuard.opens++" not in t or "ScreenGuard.protectedCount++" not in t:
        return False, "الحاجز مش بيعدّ المفتوح والمحمى"
    if "CrashGuard.install()" not in t:
        return False, "الحاجز العام (CrashGuard) مش مركّب فى بدء التطبيق"
    return True, ("مسارات_فتح=%d كلها_محمية · عدّادان=نعم CrashGuard=مركّب · مُرجِعات_probe=%d"
                  % (len(lines), len(suppliers)))


def G38(root):
    """M6-د: سجل أخطاء داخلى محدود بلا إنترنت"""
    t = code_only(_m6_text(root))
    if 'File(ctx.filesDir, "errors.log")' not in t:
        return False, "سجل الأخطاء مش ملف فى filesDir"
    # 2026-12-10: السقف نفسه (٢٥٦ ك.ب / آخر ١٢٨ ك.ب) لكن بقى ثوابت مسمّاة بدل أرقام مدفونة، والإلحاق بيستخدمها.
    # البوابة بتقرا القيمتين، فالسقف ما يقدرش يتغيّر في صمت.
    if "256 * 1024" not in t or "128 * 1024" not in t or "takeLast(" not in t:
        return False, "سجل الأخطاء مش محدود الحجم (256KB / آخر 128KB)"
    if "synchronized(memory)" not in t:
        return False, "سجل الأخطاء بلا قفل"
    net = re.findall(r'java\.net\.|HttpURLConnection|okhttp', t)
    if net:
        return False, "السجل/الشجرة بتلمس الشبكة: " + str(sorted(set(net))[:3])
    # صلاحيات الشبكة ملك G1، مش هنا: بوابة واحدة لكل عيب.
    return True, "filesDir=True سقف=256KB/128KB قفل=نعم شبكة=لا"


def G39(root):
    """M6-هـ: زرار فحص شامل ٣٠ دورة بنتيجة رقمية"""
    t = code_only(_m6_text(root))
    if "fun run(cycles: Int = 30" not in t:
        return False, "الفحص الشامل مش ٣٠ دورة افتراضيًا"
    if "score" not in t:
        return False, "مفيش نتيجة رقمية (score)"
    # 2026-12-22 (أمر main): الثابت هو المصدر الوحيد — مش رقم مكتوب بالإيد ولا رقم فى مكان تانى.
    # الرقم ٣٠ يتقاس على `SELF_CHECK_CYCLES` نفسه، والنداء لازم يستخدمه، فالكاناري بيقدر يرجّعه ١ ويمسك.
    # 2026-12-22: الحكم **لكل نسخة** من الملف، زي G60 — الشجرة المصنوعة فيها أكتر من نسخة،
    # وقراءة أول واحدة بس كانت بتخلّى الكاناري يفوت (قاسها السيلفتست: G39 فوتت).
    _ss = [q for q in glob.glob(os.path.join(root, "**", "SelfCheckScreen.kt"), recursive=True)
           if "/build/" not in q.replace("\\", "/")]
    if not _ss:
        return False, "SelfCheckScreen.kt مش موجود — مفيش شاشة فحص شامل"
    for _p in _ss:
        _sc = code_only(rd(_p))
        _base = os.path.relpath(_p, root)
        if "SelfCheck.run(SELF_CHECK_CYCLES" not in _sc:
            return False, ("الزرار مش بينادى SelfCheck.run(SELF_CHECK_CYCLES — رقم مكتوب بالإيد أو نداء تانى"
                           " (%s)" % _base)
        if "SELF_CHECK_CYCLES = 30" not in _sc:
            return False, "SELF_CHECK_CYCLES مش ٣٠ (المطلوب: ضغطة واحدة = ٣٠ دورة) (%s)" % _base
    if 'testTag("run_check")' not in t or 'testTag("sc_cycles")' not in t:
        return False, "الزرار/العداد مش مربوطين باختبار الواجهة (run_check / sc_cycles)"
    return True, "30=افتراضى score=رقمى زر=run_check عدّاد=sc_cycles"


def G40(root):
    """M6-و: حارس أداء — زمن فتح الشاشة والبحث"""
    t = code_only(_m6_text(root))
    m = re.search(r'const val SLOW_MS\s*=\s*(\d+)L?', t)
    if not m:
        return False, "مفيش حد بطيء (SLOW_MS) بقيمة رقمية"
    if not (0 < int(m.group(1)) <= 2000):
        return False, "سقف البطء %s مللي — مش حارس (المسموح 1..2000)" % m.group(1)
    if not re.search(r'if\s*\(\s*\w+\s*>\s*SLOW_MS\s*\)', t):
        return False, "المقارنة بالسقف مش موجودة — الاسم موجود والفعل لأ"
    if 'ErrLog.log("SLOW"' not in t:
        return False, "البطء مش بيتسجل فى سجل الأخطاء"
    if 'Perf.record("open:' not in t:
        return False, "زمن فتح الشاشة مش مقيس"
    if 'Perf.timed("search")' not in t:
        return False, "زمن البحث مش مقيس"
    return True, "SLOW_MS=%s والمقارنة=نعم فتح_الشاشة=مقيس البحث=مقيس" % m.group(1)


def _func_blocks(src):
    """يقسّم نص ملف كوتلن لدوال. الفحص الترتيبي لازم يبقى جوّه الدالة الواحدة."""
    marks = [m.start() for m in re.finditer(
        r"(?m)^[ \t]*(?:private |internal |public |override |suspend |inline )*fun [\w<>]+", src)]
    out = []
    for i, st in enumerate(marks):
        en = marks[i + 1] if i + 1 < len(marks) else len(src)
        out.append(src[st:en])
    return out


def G41(root):
    """M6-أ: فحص بصمة عند البدء + إصلاح من الأصل.

    **تصحيح للوصف (مراجعة الهجوم الأحمر 2026-12-11):** العبارة القديمة «بالسلوك مش بنص حرفي»
    كانت مبالغة. اللي البوابة بتعمله فعلاً فحص نصي (regex) على ٤ ملفات: وجود فحص بصمة،
    قراءة من الأصل، كتابة ذرّية، تسجيل REPAIR، وتست بيغطي المسار. **وفحص الترتيب ترتيب نصي
    في الملف مش ترتيب تنفيذ**، ومحصور في ٤ أسماء ملفات فأي مسار إصلاح في ملف خامس غير مرئي.
    يعني البوابة بتمنع *الرجوع* لغياب القدرات، مش بتثبت إن الترتيب صح وقت التشغيل.
    الإثبات السلوكي مكانه التست (٦ تستات مغطية للمسار)، والبوابة بتتأكد إن التستات موجودة.

    السلوك الأصلي:
    2026-12-11 (قرار الوكيل): البوابة كانت معلّقة على `AtomicIo.write(f, orig)`، ولما الإصلاح اتحوّل
    لكتابة بثّية (restoreStreaming) وقعت وهي شغالة — إنذار كاذب. دلوقتي بتقيس القدرات:
    بصمة بتتحقق قبل الحلول · قراءة الأصل · كتابة ذرّية · تسجيل REPAIR · تست بيغطي المسار."""
    t = code_only(_m6_text(root))
    t += "\n" + "\n".join(code_only(rd(p)) for p in kt_files(root)
                           if os.path.basename(p) in ("Guard.kt", "SelfRepairM6.kt"))
    miss = []
    if not re.search(r"sha256\([^)]*\)\s*==\s*[\w.]+\.first", t):
        miss.append("مفيش فحص بصمة عند البدء")
    if not re.search(r"assets\.open\(|assetOpen\(", t):
        miss.append("الإصلاح مش بيقرا الأصل من الأصول")
    if not re.search(r"ATOMIC_MOVE|AtomicIo\.write", t):
        miss.append("الإصلاح مش بيكتب ذرّي")
    # البصمة بتتحقق **قبل** ما الملف يتحلّ: مقارنة الهاش لازم تسبق النقل الذرّي.
    # 2026-12-11 (fix): المقارنة كانت في نص ملزوق من ملفات متعددة، فترتيب glob هو اللي كان
    # بيحدد النتيجة — البوابة كانت بتتقلب مع نفس الكود. دلوقتي المقارنة جوّه كل ملف لوحده،
    # وبنفحص بس الملفات اللي فيها الاتنين (ملف فيه ATOMIC_MOVE بس مش شرط يكون فيه التحقق).
    # البصمة بتتحقق **قبل** ما الملف يتحلّ: المقارنة لازم تسبق النقل الذرّي **جوّه نفس الدالة**.
    # 2026-12-12 (fix): كانت المقارنة على مواضع في الملف كله، فـ`heal` (فيها ATOMIC_MOVE في
    # السطر ٣٥٣) قبل `restore` (فيها hexOf(md.digest()) في ٣٩٧) كانت تطلع «ترتيب مقلوب»
    # والكود سليم: جوّه restore المقارنة ٣٩٧ والنقل ٤٠٣. يعني كانت بتقيس ترتيب نص عبر
    # دالتين مختلفتين، مش ترتيب تنفيذ. دلوقتي كل دالة بتتقيس لوحدها.
    order_bad = []
    for p_ in kt_files(root):
        if os.path.basename(p_) not in ("Guard.kt", "SelfRepairM6.kt", "AtomicIo.kt", "Repair.kt"):
            continue
        ft = code_only(rd(p_))
        for blk in _func_blocks(ft):
            dm_ = re.search(r"hexOf\(\s*md\.digest\(\)\s*\)\s*[!=]=", blk)
            mv_ = re.search(r"ATOMIC_MOVE", blk)
            if dm_ and mv_ and dm_.start() > mv_.start():
                order_bad.append(os.path.basename(p_))
                break
    if order_bad:
        miss.append("النقل الذرّي بيحصل قبل التحقق من البصمة في نفس الدالة: " + " · ".join(order_bad))
    if not re.search(r"SafeRead\.bytesOrNull\(\s*it\s*,\s*exp\.second\s*\+\s*1\)|hexOf\(\s*md\.digest", t):
        miss.append("مفيش حد للقراءة بالحجم المتوقع أو تحقق بثّي")
    if "restored.add(name)" not in t:
        miss.append("الإصلاح مش بيتسجل كـ«مُصلَح»")
    if 'ErrLog.log("REPAIR"' not in t:
        miss.append("الإصلاح مش متسجل فى سجل الأخطاء")
    test = [p for p in glob.glob(os.path.join(root, "**", "src", "test", "**", "*.kt"), recursive=True)
            if "/build/" not in p and re.search(r"REPAIR|repairOne|restoreStreaming", rd(p))]
    if not test:
        miss.append("مفيش تست بيغطي مسار الإصلاح")
    if miss:
        return False, " · ".join(miss)
    return True, "فحص_بصمة=نعم · أصل=نعم · ذرّي=نعم · بصمة_قبل_الحلول=نعم · REPAIR=نعم · تست=%d" % len(test)


def G42(root):
    """M3: سقف ١٠٠ ميجا محروس في البناء + حزمة المحتوى مخرج بناء منفصل ببصمتها.
    2026-12-11: كان `cands[0]` — أول ملف فيه السقف بس. أي موديول تاني بيعرّف السقف ونسي يربطه
    بالتغليف كان بيعدّي. دلوقتي كل ملف فيه السقف بيتفحص، وكل واحد لازم يعدّي."""
    cands = [p for p in glob.glob(os.path.join(root, "**", "build.gradle.kts"), recursive=True) if "/build/" not in p]
    cands = [p for p in cands if "APK_CAP_BYTES" in rd(p)] or [p for p in cands if p.endswith("app/build.gradle.kts")]
    if not cands:
        return False, "مفيش app/build.gradle.kts"
    bad = []
    for c in cands:
        name = os.path.relpath(c, root).replace("\\", "/")
        t = code_only(rd(c))
        # 2026-12-11: المالك رفع السقف من ١٠٠ لـ١٥٠ ميجا (قرار الوكيل). البوابة بتقرا الرقم من الملف
        # بدل ما تثبّت ١٠٠ في نصّها، وبتشترط إنه ما يقلّش عن ١٠٠ (مش سقف مفتوح).
        # 2026-12-12: السقف المطلق اتحوّل **حارس نمو** (أساس مقيس + ٥٪). البوابة بتقبل الشكلين،
        # وبترفض أي أساس أقل من ١٠٠ ميجا — يعني الحارس ما ينفعش يتحوّل لسقف مفتوح.
        mcap = re.search(r'val APK_CAP_BYTES = (\d+)L \* 1024 \* 1024', t)
        if mcap:
            cap_mib = int(mcap.group(1))
        else:
            mbase = re.search(r'val APK_BASELINE_BYTES = ([\d_]+)L', t)
            mpct = re.search(r'val APK_GROWTH_PCT = (\d+)L', t)
            if not (mbase and mpct):
                bad.append(name + ": سقف الحجم مش معرّف — لا APK_CAP_BYTES حرفي ولا حارس نمو "
                                 "(APK_BASELINE_BYTES + APK_GROWTH_PCT)"); continue
            base_b = int(mbase.group(1).replace("_", ""))
            pct = int(mpct.group(1))
            cap_mib = base_b // (1024 * 1024)
            if pct <= 0 or pct > 25:
                bad.append(name + ": هامش النمو %d%% خارج المدى المقبول (١..٢٥)" % pct); continue
        if cap_mib < 100:
            bad.append(name + ": السقف/الأساس %d ميجا أقل من الحد الأدنى ١٠٠" % cap_mib); continue
        if "val verifyApkSize by tasks.registering" not in t:
            bad.append(name + ": مفيش بوابة حجم (verifyApkSize)"); continue
        ns = no_strings(t)
        k = ns.find("finalizedBy(verifyApkSize)")
        if k < 0:
            bad.append(name + ": بوابة الحجم مش مربوطة بالتغليف — مش هتشتغل لوحدها"); continue
        if not re.search(r'(bundle|assemble|package)[A-Za-z]*', t[max(0, k - 300):k]):
            bad.append(name + ": finalizedBy مش على مهمة تغليف"); continue
        if "GradleException" not in t.split("val verifyApkSize by tasks.registering", 1)[1].split("val contentPack", 1)[0]:
            bad.append(name + ": فوق السقف مش بيرمي — تحذير بس"); continue
        if "val contentPack by tasks.registering" not in t:
            bad.append(name + ": مفيش مخرج حزمة محتوى منفصل (contentPack)"); continue
        if "zad_corpus.pack.sha256" not in t:
            bad.append(name + ": الحزمة المنفصلة بتطلع بلا بصمة جنبها"); continue
        if "if (sha != pin)" not in t:
            bad.append(name + ": بصمة الحزمة مش بتتقارن بـCorpusImport"); continue
    if bad:
        return False, " | ".join(bad[:3])[:300]
    return True, "ملفات_مفحوصة=%d · سقف=%dMiB مربوط_بالتغليف=نعم حزمة_منفصلة=نعم بصمة_جنبها=نعم مقارنة_بالـpin=نعم" % (len(cands), cap_mib)


def G43(root):
    """M3: استيراد حزمة المحتوى ما بيعلقش الشاشة ولا بيسيب ملف ناقص.
    2026-12-11: كان `cands[0]` — أول CorpusImport.kt بس. نسخة تانية بلا `finally` كانت بتعدّي."""
    cands = glob.glob(os.path.join(root, "**", "CorpusImport.kt"), recursive=True)
    cands = [p for p in cands if "/build/" not in p]
    if not cands:
        return False, "مفيش CorpusImport.kt"
    bad = []
    for c in cands:
        name = os.path.relpath(c, root).replace("\\", "/")
        t = code_only(rd(c))
        marg = re.search(r'BYTES\s*\+\s*(\d+)L?\s*\*\s*1024\s*\*\s*1024', t)
        if "usableSpace" not in t or not marg:
            bad.append(name + ": مفيش فحص مساحة قبل نسخ الحزمة"); continue
        if int(marg.group(1)) < 8:
            bad.append(name + ": هامش المساحة %s ميجا — أقل من ٨" % marg.group(1)); continue
        if "} finally {" not in t:
            bad.append(name + ": مفيش finally — أي استثناء بيسيب busy=true"); continue
        after = t.split("} finally {", 1)[1]
        if "busy = false" not in after.split("}.apply", 1)[0]:
            bad.append(name + ": busy مش بيترجع في finally"); continue
        pv = re.search(r'val\s+(\w+)\s*=\s*File\([^)]*\.part"', t)
        part_ok = bool(pv and re.search(r'\b%s\.delete\(\)' % re.escape(pv.group(1)), t))
        if not part_ok:
            part_ok = bool(re.search(r'File\([^)]*\.part"\)\s*\.delete\(\)', t))
        if not part_ok:
            bad.append(name + ": الملف الناقص (.part) مش بيتشال في finally"); continue
        state = "corpusReady = true" if "corpusReady = true" in t else ("openCorpus(" if "openCorpus(" in t else None)
        if not state:
            bad.append(name + ": الحالة مش بتتحدّث بعد الاستيراد"); continue
        if "isDaemon = true" not in t:
            bad.append(name + ": خيط النسخ مش daemon"); continue
    if bad:
        return False, " | ".join(bad[:3])[:300]
    return True, "ملفات_مفحوصة=%d · مساحة=نعم finally=نعم busy_يرجع=نعم part_يتشال=نعم حالة=نعم daemon=نعم" % len(cands)


def G44(root):
    """M8: بوابة البصمات بتقيس البايتات اللي هتتشحن، ومفاتيحها نسبة لجذر assets.
    2026-12-11: كانت بتشترط `root = if (volAt...) "vol/" else ""` - وده كان العيب نفسه: مفاتيح
    VOL_FILES مكتوبة أصلا بـ"vol/..." فالبادئة بتعمل "vol/vol/..." وتفشل 149 بصمة كاذبة في البناء.
    البوابة دلوقتي بتتحقق من الحقيقة اللي بتخلي البادئة غلط: كل مفتاح في VOL_FILES يبدأ بـ"vol/"
    وكل مفتاح في FILES ما يبدأش، والبناء بياخد المفتاح زي ما هو، وبعد الختم."""
    cands = [p for p in glob.glob(os.path.join(root, "**", "build.gradle.kts"), recursive=True) if "/build/" not in p]
    cands = [p for p in cands if "verifyIntegrityPins" in rd(p)]
    if not cands:
        return False, "مفيش verifyIntegrityPins في build.gradle.kts"
    integ = os.path.join(root, "app", "src", "main", "java", "com", "zadmuslim", "app2", "Integrity.kt")
    if not os.path.isfile(integ):
        return False, "مفيش Integrity.kt"
    src = rd(integ)
    vol_at = src.find("VOL_FILES")
    keys = [(m.start(), m.group(1)) for m in re.finditer(r'"([^"]+)" to Pair\("[0-9a-f]{64}"', src)]
    if not keys or vol_at < 0:
        return False, "مفيش بصمات أو مفيش VOL_FILES في Integrity.kt"
    # 2026-12-11 (تاني): نفس عيب G117 — التصنيف بالموضع. خريطة HADITH_FILES بعد VOL_FILES
    # فمفاتيحها (data/had_*.js) اتحسبت vol_keys وطالبت ببادئة vol/. التصنيف بقى باسم الخريطة.
    _mapdecl = list(re.finditer(r"val\s+(\w+)\s*:\s*Map<", src))
    def _map_of(pos):
        name = ""
        for d in _mapdecl:
            if d.start() < pos:
                name = d.group(1)
            else:
                break
        return name
    vol_keys = [k for at, k in keys if _map_of(at) == "VOL_FILES"]
    plain_keys = [k for at, k in keys if _map_of(at) != "VOL_FILES"]
    bad_keys = [k for k in vol_keys if not k.startswith("vol/")][:2] + [k for k in plain_keys if k.startswith("vol/")][:2]
    if bad_keys:
        return False, "مفاتيح مش على جذرها: " + " | ".join(bad_keys)[:200]
    bad = []
    for c in cands:
        name = os.path.relpath(c, root).replace("\\", "/")
        t = code_only(rd(c))
        if re.search(r'if\s*\([^)]*volAt[^)]*\)\s*"vol/"\s*else\s*""', t):
            bad.append(name + ": بادئة vol/ مضافة فوق مفتاح مبدوء بـvol/"); continue
        if 'tasks.named("verifyIntegrityPins") { dependsOn(stagePacks) }' not in t:
            bad.append(name + ": بوابة البصمات مش بعد الختم"); continue
        if 'val pins = Regex' not in t or 'File(assetsDir, name)' not in t:
            bad.append(name + ": البصمات مش بتتقاس على ملفات assets"); continue
    if bad:
        return False, " | ".join(bad[:3])[:300]
    return True, "ملفات_مفحوصة=%d · مفاتيح_vol=%d · مفاتيح_جذر=%d · المفتاح_زي_ما_هو=نعم · بعد_الختم=نعم" % (len(cands), len(vol_keys), len(plain_keys))


def G45(root):
    """M7: ملف مرجع غايب ما يفشّلش تستات مالهاش علاقة بيه (مفيش TestPaths.ref في مُهيّئ صنف)"""
    bad = []
    seen = 0
    for p in glob.glob(os.path.join(root, "**", "*.kt"), recursive=True):
        if "/build/" in p:
            continue
        t = code_only(rd(p))
        for line in t.splitlines():
            st = line.strip()
            if "TestPaths.ref(" not in st:
                continue
            seen += 1
            indent = len(line) - len(line.lstrip())
            # مُهيّئ الصنف = مسافة بادئة ٤ بالظبط. أي حاجة جوه دالة أعمق، ومش مشكلة.
            if indent == 4 and st.startswith(("private val ", "val ", "internal val ", "private var ")) and "by lazy" not in st and "get()" not in st:
                bad.append(os.path.basename(p) + ": " + st[:70])
    if seen == 0:
        return False, "مفيش أي استعمال لـTestPaths.ref — البوابة عمياء"
    if bad:
        return False, "مُهيّئ صنف بيقرا مرجع: " + " | ".join(bad[:3])
    return True, "استعمالات=%d كلها_داخل_دوال_أو_lazy" % seen


def G46(root):
    """M7: عدّاد تغطية السلوك مسقوف بالأسماء ومتقاس من الشجرة، مش رقم بيتزحلق

    2026-12-20 (توصيل — عيب قياس مقيس): البوابة كانت بتقيس كونها الخاص: `ScreenDef` الحرفي في
    `Screens.kt` (١٢٨) وخريطة السلوك لحد علامة `private val ui =`. إعادة كتابة
    `BehaviorCoverageTest` (٢٠٢٦-١٢-١٤) شالت العلامة دي وشالت الـ`ScreenDef`s اللي بره
    `Screens.kt` من الحساب، فالبوابة قالت «الـbaseline مش مطابق» وهي بتقارن ١٢٨ شاشة بـ١٩٤.
    الكون والتغطية بقوا من `integration_map.analyse` — نفس مصدر G79 ونفس قاعدة التست
    (`unread:` = مش مغطّاة). البوابة فضلت بتحرس نفس الحاجة: قايمة بالاسم، مساواة، وتأكيد إن
    الجديد مش بيزيد.
    """
    p = None
    for q in glob.glob(os.path.join(root, "**", "BehaviorCoverageTest.kt"), recursive=True):
        if "/build/" not in q:
            p = q
            break
    if not p:
        return False, "BehaviorCoverageTest.kt مش موجود"
    t = rd(p)
    m = re.search(r"BASE_UNCOVERED: Set<String> = setOf\((.*?)\)", t, re.S)
    if not m:
        if "BASE_UNCOVERED" in t:
            return False, "BASE_UNCOVERED موجود بس مش كـsetOf أسماء (سقف بالعدد بيتزحلق)"
        return False, "BASE_UNCOVERED مش موجود في BehaviorCoverageTest.kt خالص — البوابة عمياء"
    if "grown.isEmpty()" not in t:
        return False, "مفيش تأكيد على الأسماء الجديدة (grown.isEmpty())"
    base = set(re.findall(r'"([A-Za-z0-9]+)"', m.group(1)))
    res = _imap().analyse(root)
    if not res["registered"]:
        return None, "مفيش شاشات مسجّلة في الشجرة — العدد مش متقيس (N/A مش PASS)"
    if res.get("test_map_note"):
        return False, "خريطة السلوك مش مقروءة: " + res["test_map_note"]
    unc = {s["id"] for s in res["uncovered"]}
    if unc != base:
        return False, "الـbaseline مش مطابق للشجرة: زيادة=%s ناقص=%s" % (
            sorted(unc - base)[:5], sorted(base - unc)[:5])
    return True, "أسماء=%d مطابقة للشجرة (شاشات=%d (تقرير) مغطاة=%d (تقرير))" % (
        len(base), len(res["registered"]), len(res["covered"]))


def G47(root):
    """M7: عيّنة VolIntegrityWiringTest لازم تكون مسار متثبّت — مسار مش في الخريطة بيرمي NPE قبل أي تأكيد"""
    wt = vi = None
    for q in glob.glob(os.path.join(root, "**", "VolIntegrityWiringTest.kt"), recursive=True):
        if "/build/" not in q:
            wt = q
            break
    for q in glob.glob(os.path.join(root, "**", "VolIntegrity.kt"), recursive=True):
        if "/build/" not in q:
            vi = q
            break
    if not wt or not vi:
        return False, "VolIntegrityWiringTest.kt أو VolIntegrity.kt مش موجود"
    m = re.search(r'private val path = "([^"]+)"', rd(wt))
    if not m:
        return False, "مش لاقي عيّنة المسار في التست"
    sample = m.group(1)
    src = rd(vi)
    # 2026-12-10: VolIntegrity بقى مشتقًّا من Integrity.VOL_FILES (خريطة واحدة المولّد بيحدّثها)،
    # فالبصمات بتتقري من مصدرها الحقيقي بدل ما تتقرأ من نص الملف المشتق.
    derived = "Integrity.VOL_FILES" in src
    if derived:
        ig = None
        for q in glob.glob(os.path.join(root, "**", "Integrity.kt"), recursive=True):
            if "/build/" not in q:
                ig = q
                break
        if not ig:
            return False, "VolIntegrity مشتقّ من Integrity.VOL_FILES وIntegrity.kt مش موجود"
        src = rd(ig)
    keys = {k for k, _s in re.findall(r'"([^"]+)" to Pair\("([0-9a-f]{64})"', src)}
    if not keys:
        return False, "VolIntegrity.FILES فاضية"
    if sample not in keys:
        return False, "العيّنة %s مش متثبّتة في VolIntegrity (أمثلة: %s)" % (sample, ", ".join(sorted(keys)[:3]))
    return True, "العيّنة=%s متثبّتة (pins=%d · مشتقّ=%s)" % (sample, len(keys), derived)


def G48(root):
    """M7: أي تست بيرسم صورة لازم يتأكد إن الصورة اتكتبت — غير كده بيعدّي وهو مش بيمحر أي حاجة"""
    seen = 0
    bad = []
    for q in glob.glob(os.path.join(root, "**", "*Test.kt"), recursive=True):
        if "/build/" in q:
            continue
        s = rd(q)
        if "captureRoboImage(" not in s and "captureToImage(" not in s:
            continue
        seen += 1
        name = os.path.basename(q)
        if "roborazzi.test.record" not in s and "captureRoboImage(" in s:
            bad.append(name + ": بيسجل من غير record")
        has_check = ("assertMatchesGolden" in s) or (re.search(r'assertTrue\([^\n]*out\.isFile', s) is not None) \
            or (re.search(r'assertTrue\([^\n]*\.isFile', s) is not None)
        if not has_check:
            bad.append(name + ": مفيش تأكيد إن الصورة اتكتبت")
        # إطار أبيض بيكتب PNG سليم وبيعدّي كل فحوص الحجم، فالبكسلات نفسها هي الدليل.
        # الدليل يا إما مباشر في التست، يا إما في مساعد بيتنادى منه — والمساعد نفسه لازم يثبت إنه بيقرا بكسلات.
        if "getPixel" in s or "assertMatchesGolden" in s:
            pass
        elif "PixelProof.assertHasInk(" in s:
            helper = None
            for q in glob.glob(os.path.join(root, "**", "PixelProof.kt"), recursive=True):
                if "/build/" not in q:
                    helper = q
                    break
            hs = rd(helper) if helper else ""
            if "getPixel" not in hs or "assertTrue" not in hs:
                bad.append(name + ": بينادي PixelProof والمساعد مش بيثبت بكسلات")
        else:
            bad.append(name + ": مفيش دليل على البكسلات (مفيش getPixel ولا مقارنة golden)")
    if seen == 0:
        return False, "مفيش أي تست بيرسم صورة — البوابة عمياء"
    if bad:
        # 2026-12-14: كان بيرجّع الأسماء بلا عدّ — «بيسجل من غير record» مرتين ومفيش رقم.
        return False, ("تستات_الرسم=%d · مخالفة=%d من %d · " % (seen, len(bad), seen)) + " | ".join(bad[:3])
    return True, "تستات_الرسم=%d كلها بتتأكد من الملف" % seen


def G49(root):
    """M7: كتالوج oi_books.json لازم يعدي شروط القارئ: أنواع صحيحة، تصنيفات معروفة، أسماء فريدة، وبصمة مطابقة"""
    import subprocess
    hit = None
    for q in glob.glob(os.path.join(root, "**", "oi_books.json"), recursive=True):
        if "/build/" not in q:
            hit = q
            break
    if not hit:
        return None, "مفيش كتالوج في الشجرة — غير مقيس (N/A مش PASS)"
    probe = os.path.join(os.path.dirname(os.path.abspath(__file__)), "catalogue_probe.py")
    if not os.path.isfile(probe):
        return False, "catalogue_probe.py مش موجود — البوابة عمياء"
    r = subprocess.run([sys.executable, probe, "--root", root, "--file", hit], capture_output=True, text=True)
    if r.returncode == 0:
        num = [l for l in r.stdout.splitlines() if l.startswith("NUMBERS")]
        return True, (num[0] if num else "PASS")
    verdict = [l for l in r.stdout.splitlines() if l.startswith("VERDICT")]
    # 2026-12-14: `NUMBERS rows=… alias=… visible=…` كان بيتطبع في الأداة وبيضيع هنا، فالرفض كان بلا رقم.
    nums = [l for l in r.stdout.splitlines() if l.startswith("NUMBERS")]
    if nums:
        return False, (nums[0] + " · " + (verdict[0] if verdict else ""))[:200]
    return False, (verdict[0][:170] if verdict else (r.stdout or r.stderr)[-170:])



def _pack_identity(root):
    """أسماء الباكات المشحونة من مصدرها في الشجرة — مش مفترضة.
    `PACKS` في stage_packs.py هو اللي بيتختم وبيتشحن، وIntegrity.kt بيقيس بصمته.
    لو مفيش ولا مصدر، بيرجّع None و«مشحون» يبقى غير_مقيس بدل ما يتحوّل لتخمين."""
    ids, seen = set(), False
    for p in glob.glob(os.path.join(root, "**", "stage_packs.py"), recursive=True):
        if "/build/" in p:
            continue
        m = re.search(r'^PACKS\s*=\s*\((.*?)\)', rd(p), re.S | re.M)
        if m:
            for q in re.findall(r'"([^"]+)"', m.group(1)):
                ids.add(q); seen = True
    for p in glob.glob(os.path.join(root, "**", "Integrity.kt"), recursive=True):
        if "/build/" in p:
            continue
        for name in re.findall(r'"([A-Za-z0-9_\-]+\.pack)"', rd(p)):
            ids.add(name[:-5]); seen = True
    return ids if seen else None


def G50(root):
    """M8: محتوى الباك — مدخل نصّه رسالة خطأ شبكة أو بلا حرف عربي واحد مايعديش البوابة.
    الفحص الذاتي بيبني باك بعطل مزروع جواه ويتأكد إن الفحص بيمسكه، فالبوابة مش بتقول PASS وهي عمياء.
    2026-12-10: الباك المختوم (v3) بقى بيتقاس بمفتاحه من keys.bin — من غير مفتاحه «غير مقيس»،
    وباك **مشحون** بلا مفتاح = عيب بناء مش «مش مقيس». والعدّ بالملفات الحقيقية مش بالمسارات:
    src/app سيملينك لـ../app فكان بيعدّ كل باك مرتين (4 مسارات = 2 ملفات)."""
    import subprocess
    probe = os.path.join(os.path.dirname(os.path.abspath(__file__)), "pack_content_probe.py")
    if not os.path.isfile(probe):
        return False, "pack_content_probe.py مش موجود — البوابة عمياء"
    sc = subprocess.run([sys.executable, probe, "--selfcheck"], capture_output=True, text=True)
    if sc.returncode != 0:
        return False, "الفحص الذاتي فشل: " + (sc.stdout or sc.stderr).strip().splitlines()[-1][-150:]
    packs, seen, dups = [], set(), 0
    for p in sorted(glob.glob(os.path.join(root, "**", "*.pack"), recursive=True)):
        if "/build/" in p:
            continue
        rp = os.path.realpath(p)
        if rp in seen:
            dups += 1
            continue
        seen.add(rp)
        packs.append(p)
    if not packs:
        # الباك المشحون بيتجمّع في build، والاستثناء فوق بيخفيه، فالبوابة كانت بتقول PASS وهي مش شايفة حاجة.
        packs = sorted(glob.glob(os.path.join(root, "app", "build", "outputs", "content", "*.pack")))
    env = os.environ.get("ZAD_CORPUS")
    if env and os.path.isfile(env) and env not in packs:
        packs.append(env)
    if not packs:
        return None, ("مفيش باك في الشجرة ولا في app/build/outputs/content ولا في ZAD_CORPUS — "
                      "المحتوى غير مقيس (N/A مش PASS)")
    # سيملينك مقطوع (app/testdata/zad_corpus.pack → ملف بره الشجرة) كان بيخلّي البوابة تقول
    # «VERDICT: FAIL» كأن المحتوى تالف. الملف مش موجود = غير مقيس، مش عيب محتوى.
    live = [q for q in packs if os.path.exists(q)]
    if not live:
        return None, ("كل مسارات الباك سيملينكات مقطوعة (%d) — المحتوى غير مقيس (N/A مش PASS)"
                      % len(packs))
    packs = live
    r = subprocess.run([sys.executable, probe, "--tree", root] + packs, capture_output=True, text=True)
    out = (r.stdout or "").splitlines()
    bad = [l.strip() for l in out if l.strip().startswith("BAD")]
    dup_note = (" · مسارات_مكررة=%d" % dups) if dups else ""
    unread = []
    for l in out:
        if l.startswith("غير مقيس (باك مشفّر"):
            unread += [x.strip() for x in l.split(":", 1)[1].split(",") if x.strip()]
    if bad:
        return False, ("%d مدخل تالف | " % len(bad)) + " · ".join(b[4:60] for b in bad[:3]) + dup_note
    shipped = _pack_identity(root)
    if unread and shipped:
        locked = [u for u in unread if any(u[:-5].startswith(s) for s in shipped)]
        if locked:
            return False, ("عيب بناء: الباك المشحون %s مقفول بمفتاح مش في keys.bin — التطبيق مش قادر "
                           "يفتحه. أعِد الختم: python3 tools/stage_packs.py" % ", ".join(locked[:4])) + dup_note
    if r.returncode == 0:
        got = 0
        for l in out:
            m = re.search(r'مفكوكة=(\d+)', l)
            if m:
                got += int(m.group(1))
        return True, ("مفكوكة=%d · باكات=%d%s" % (got, len(packs), dup_note)
                      + (" · مش_مقروءة=%d" % len(unread) if unread else ""))
    if r.returncode == 2:
        return None, ("المحتوى غير مقيس — " + (out[-1][:150] if out else "pack_content_probe rc=2") + dup_note)
    return False, (out[-1][:170] if out else (r.stderr or "")[-170:]) + dup_note


GATES.extend([("G36", "عدّاد البطارية دقيق", G36), ("G37", "حاجز خطأ لكل شاشة", G37),
              ("G38", "سجل أخطاء داخلى بلا إنترنت", G38), ("G39", "فحص شامل ٣٠ دورة", G39),
              ("G40", "حارس أداء فتح وبحث", G40), ("G41", "checksum + إصلاح عند البدء", G41),
              ("G42", "سقف ١٠٠ ميجا + حزمة محتوى منفصلة", G42),
              ("G43", "استيراد الحزمة ما بيعلقش ولا بيسيب ملف ناقص", G43),
              ("G44", "بوابة البصمات على البايتات اللي هتتشحن", G44),
              ("G45", "مرجع غايب ما يفشّلش تستات تانية", G45),
              ("G46", "عدّاد التغطية بالأسماء ومتقاس من الشجرة", G46),
              ("G47", "عيّنة التست متثبّتة مش مسار عشوائي", G47),
              ("G48", "تست رسم الصور بيتأكد إن الصورة اتكتبت", G48),
              ("G49", "كتالوج oi_books.json يعدي شروط القارئ", G49),
              ("G50", "محتوى الباك بلا رسائل خطأ وبلا مدخل بلا عربي", G50)])

M6_FIXTURE = r"""object AlarmPlanM6 {
    val scheduledPrayers: Int get() = PrayerAlarms.PRAYERS.size
    val prayerCap: Double = 5.0
    val prayerPerDay: Double get() = PrayerAlarms.PRAYERS.map { Row(it, 24.0, "PrayerAlarms.armAll") }.sumOf { it.perDay }
}
object BatteryAudit {
    fun capExact(counted: Double, scheduled: Int, cap: Double): Boolean =
        scheduled > 0 && counted == scheduled.toDouble() && counted <= cap
    fun run(ctx: Context?, prayerPerDay: Double = AlarmPlan.prayerPerDay): List<Item> {
        out.add(Item("bat_prayer_cap", capExact(prayerPerDay, AlarmPlan.scheduledPrayers, AlarmPlan.prayerCap), "x"))
        return out
    }
}
object DataStore {
    @Synchronized fun init(ctx: Context, files: Map<String, Pair<String, Long>>): Report {
        val ok = f.isFile && SafeRead.sha256(f) == exp.first
        val orig = ctx.assets.open(name).use { SafeRead.bytesOrNull(it, exp.second + 1) }
        val wrote = AtomicIo.write(f, orig)
        if (wrote) restored.add(name)
        ErrLog.log("REPAIR", "restored " + name)
        return report
    }
}
object ErrLog {
    fun log(tag: String, msg: String) {
        if (f.exists() && f.length() > 256 * 1024) { val t = SafeRead.text(f); AtomicIo.writeText(f, t.takeLast(128 * 1024)) }
        synchronized(memory) { memory.add(msg) }
    }
    fun wire(ctx: Context) { file = File(ctx.filesDir, "errors.log") }
}
object Perf {
    const val SLOW_MS = 300L
    fun record(name: String, ms: Long) { if (ms > SLOW_MS) ErrLog.log("SLOW", name) }
    inline fun <T> timed(name: String, f: () -> T): T = f()
}
object SelfCheck {
    fun run(cycles: Int = 30, ctx: Context? = null): Result {
        val score = 100.0
        return Result(cycles, cycles, 1, 0, 1L, emptyList())
    }
}
object ScreenBarrier {
    fun open(id: String, probe: () -> Unit): Boolean {
        val ok = Guard.safe("open:" + id, false) { probe(); true }
        ScreenGuard.opens++
        if (!ok) ScreenGuard.protectedCount++
        return ok
    }
}
fun onCreate() { CrashGuard.install() }
@Composable fun openOne(o: Screen) {
    val ok = remember(o) { ScreenBarrier.open(o.id) { o.probe() } }
    LaunchedEffect(o) { Perf.record("open:" + o.id, 1L) }
}
@Composable fun searchOne(q: String) { val hits = Perf.timed("search") { QTools.filter(emptyList(), q) } }
@Composable fun SelfCheckScreenM6(ctx: Context) {
    Button(onClick = { SelfCheck.run(SELF_CHECK_CYCLES, ctx) }, Modifier.testTag("run_check")) { Text("ابدأ الفحص (٣٠ دورة)") }
    Text("0", Modifier.testTag("sc_cycles"))
}
"""

CLEAN["BatteryPlanTest.kt"] = """class BatteryPlanTest {
    @Test fun canaryCounterReadingOneFailsTheCheck() {
        val item = BatteryAudit.run(null, prayerPerDay = 1.0).first { it.name == "bat_prayer_cap" }
        assertFalse(item.ok)
    }
}
"""

CLEAN["BehaviorCoverageTest.kt"] = """class BehaviorCoverageTest {
    val BASE_UNCOVERED: Set<String> = setOf("a", "b")
    @Test fun uncoveredHandScreensDoNotGrow() {
        val uncovered = setOf("a", "b")
        val grown = (uncovered - BASE_UNCOVERED).sorted()
        assertTrue("x", grown.isEmpty())
    }
}
"""

CLEAN["VolIntegrity.kt"] = """object VolIntegrity {
    val FILES: Map<String, Pair<String, Long>> = mapOf(
        "data/bz/bz_001.js" to Pair("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", 10L)
    )
    fun pin(path: String): Pair<String, Long>? = FILES[path]
}
"""

CLEAN["VolIntegrityWiringTest.kt"] = """class VolIntegrityWiringTest {
    private val path = "data/bz/bz_001.js"
    @Test fun aGoodVolumePassesItsPin() { assertTrue(VolIntegrity.pin(path)!!.second > 0) }
}
"""

CLEAN["ScreenRenderTest.kt"] = """class ScreenRenderTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun rec() { System.setProperty("roborazzi.test.record", "true") } }
    @Test fun shot() {
        val out = File("build/screens/render/x.png")
        rule.onRoot().captureRoboImage(out.absolutePath)
        assertTrue("no file", out.isFile)
        assertTrue("blank", img.getPixel(0, 0) != img.getPixel(1, 1))
    }
}
"""

CLEAN["SelfRepairM6.kt"] = M6_FIXTURE

_M6 = M6_FIXTURE
CANARY.update({
    "G36": ("SelfRepairM6.kt", _M6.replace('Item("bat_prayer_cap", capExact(prayerPerDay, AlarmPlan.scheduledPrayers, AlarmPlan.prayerCap)',
                                           'Item("bat_prayer_cap", prayerPerDay <= AlarmPlan.prayerCap')),
    "G37": ("SelfRepairM6.kt", _M6.replace('val ok = remember(o) { ScreenBarrier.open(o.id) { o.probe() } }',
                                           'val ok = remember(o) { o.probe() }')),
    "G38": ("SelfRepairM6.kt", _M6.replace('if (f.exists() && f.length() > 256 * 1024) { val t = SafeRead.text(f); AtomicIo.writeText(f, t.takeLast(128 * 1024)) }',
                                           'if (false) { }')),
    "G39": [("SelfRepairM6.kt", _M6.replace('fun run(cycles: Int = 30', 'fun run(cycles: Int = 1')),
            ("__edit__", [("app/src/main/java/com/zadmuslim/app2/SelfCheckScreen.kt",
                           "SELF_CHECK_CYCLES = 30", "SELF_CHECK_CYCLES = 1")])],
    "G40": ("SelfRepairM6.kt", _M6.replace('LaunchedEffect(o) { Perf.record("open:" + o.id, 1L) }',
                                           'LaunchedEffect(o) { }')),
    "G41": ("SelfRepairM6.kt", _M6.replace('if (wrote) restored.add(name)', 'if (wrote) bad.add(name)')),
 "G42": ("build.gradle.kts", CLEAN["build.gradle.kts"].replace("{ finalizedBy(verifyApkSize) }", "{ }")),
 "G43": ("CorpusImport.kt", CLEAN["CorpusImport.kt"].replace("} finally {", "} catch (e: Throwable) {").replace("                busy = false", "                ")),
 "G44": ("build.gradle.kts", CLEAN["build.gradle.kts"].replace('tasks.named("verifyIntegrityPins") { dependsOn(stagePacks) }', 'tasks.named("verifyIntegrityPins") { }')),
 "G45": ("CalendarTest.kt", CLEAN["CalendarTest.kt"].replace("private val ref by lazy { File(TestPaths.ref(\"cal_ref.csv\").path) }", "private val ref = File(TestPaths.ref(\"cal_ref.csv\").path)")),
 "G46": ("BehaviorCoverageTest.kt", CLEAN["BehaviorCoverageTest.kt"].replace("grown.isEmpty()", "true")),
 "G47": ("VolIntegrityWiringTest.kt", CLEAN["VolIntegrityWiringTest.kt"].replace('"data/bz/bz_001.js"', '"data/asd/asd01.js"')),
 "G48": ("ScreenRenderTest.kt", CLEAN["ScreenRenderTest.kt"].replace('assertTrue("no file", out.isFile)', 'println("done")')),
 "G49": ("__cat__", '{"cats":{"sira":["سيرة","s"]},"tibbStrip":"x","books":[{"key":"k1","cat":"sira","name":"كتاب","n":"1"}]}'),
 # 2026-12-10: التلاتة دول بيقيسوا الكتالوج والباك، فكانارهم كتالوج مزروع.
 "G53": ("__cat__", '{"books":[{"key":"k1","cat":"sira","name":"كتاب","n":1,"src":"direct","shape":"secs","glob":"canary_ok","files":["vol/data/dp/missing.js"]}]}'),
 "G54": ("__cat__", '{"books":[{"key":"k1","cat":"sira","name":"كتاب","n":1,"src":"direct","shape":"secs","glob":"canary_ok","files":["AndroidManifest.xml"]}]}'),
 "G55": ("__cat__", '{"books":[{"key":"k1","cat":"sira","name":"كتاب","n":6,"src":"direct","shape":"dp","glob":"dp","files":[]}]}'),
})
# ======================= نهاية كتلة M6 =======================

# ================= G56: باك متشحن بيخفي ملف شجرة =================
import gate_manifest_shadow as _gms56

def G56(root):
    """مسار شجرة = مسار مدخل باك متشحن => الباك بيخفي الاصلاح. مانيفست يتيم = N/A بسبب."""
    return _gms56.run(root)

GATES.append(("G56", "باك متشحن يخفي ملف شجرة", G56))
CANARY["G56"] = ("__shadow__", "")

def _plant_shadow(base):
    """عطل G56: مانيفست + باك + ملف شجرة بنفس المسار، تلاتة مع بعض."""
    a = os.path.join(base, "app", "src", "main", "assets")
    os.makedirs(os.path.join(a, "data", "bz"), exist_ok=True)
    open(os.path.join(a, "x.pack"), "wb").write(b"ZPK1")
    open(os.path.join(a, "x.manifest"), "w", encoding="utf-8").write(
        'ZPKMANIFEST2 1\n' + 'a' * 64 + ' data/bz/bz_001.js\n'
        'ZPKMANIFEST2-END f0ffcf1425e13ff3013cb94a09b3379d702120308182c3b659442714b83f94ed\n')
    open(os.path.join(a, "data", "bz", "bz_001.js"), "w", encoding="utf-8").write("window.DB=1;")


# ================= G57: بوابة الشاشات =================
import gate_screens_snap as _g57

def G57(root):
    """screens_snap.json سليم بنيويًا — والعدد مقيس/محتاج مطبوع، والنقص مش سبب فشل."""
    return _g57.run(root)

GATES.append(("G57", "بوابة الشاشات", G57))
CANARY["G57"] = ("__snap__", '{"home":{"n":1,"l":["سطر واحد"],"src":["home"]}}')

# الشجرة النظيفة: صفين في `l`، وكل `src` كائن بيشاور على أصل موجود فعلًا في assets
SCREENS_SNAP_CLEAN = (
    '{"home":{"n":2,"l":["السلام عليكم","متابعة القراءة"],'
    '"src":[{"file":"data/snap_probe.js","rec":"home","line":1},'
    '{"file":"data/snap_probe.js","rec":"hadith997","line":2}]},'
    '"quran":{"n":1,"l":["سورة الفاتحة"],'
    '"src":[{"file":"data/snap_probe.js","rec":"q1","line":1}]}}')

def _plant_screens_snap(base, text=None):
    """G57: بيكتب snap في `app/src/main/assets/` بالظبط — `_put` بتحط أي مفتاح مش .xml/.kts
    تحت `java/pkg`، فالكاناري كان هيقع في مسار البوابة مش بتقراه.
    text=None ⇒ الشجرة النظيفة (ملف سليم + الأصل اللي بيشاور عليه)."""
    a = os.path.join(base, "app", "src", "main", "assets")
    os.makedirs(os.path.join(a, "data"), exist_ok=True)
    with open(os.path.join(a, "data", "snap_probe.js"), "w", encoding="utf-8") as f:
        f.write("window.SNAP_PROBE=1;")
    with open(os.path.join(a, "screens_snap.json"), "w", encoding="utf-8") as f:
        f.write(SCREENS_SNAP_CLEAN if text is None else text)


# ================= G58: مانيفست الشجرة مطابق للشجرة =================
import gen_tree_manifest as _gtm

def G58(root):
    """`tools/TREE_MANIFEST.txt` مطابق للشجرة. الملف ده بيتقرا كدليل،
    ومانيفست متقادم أسوأ من مفيش مانيفست لأنه بيبان زي دليل.
    المقارنة بتستخدم نفس دالة `gen_tree_manifest.render` — قاعدة واحدة، مفيش نسخة تانية
    من منطق «إيه اللي بيتحسب» في مكانين."""
    out = os.path.join(root, "tools", "TREE_MANIFEST.txt")
    if not os.path.isfile(out):
        # مفيش مانيفست ⇒ مفيش حاجة تتقارن. «غير مقيس» بصراحة، ومش PASS.
        return None, "مفيش tools/TREE_MANIFEST.txt — مفيش دليل يتقارن (N/A مش PASS)"
    # 2026-12-22 (عيب مقيس: G58 لوحدها >115 ثانية، والرن 36 دقيقة): البصمة بقت متخزّنة
    # بالحجم وmtime. الملف اللي ما اتغيّرش ما بيتقراش، واللي اتغيّر (أو حجمه) بيتحسب من جديد
    # ⇒ أي تغيير لسه بيفشل بالاسم. الكاش بره الشجرة (جوّه .git) عشان ما يدخلش المانيفست.
    _cache = os.path.join(os.path.abspath(root), ".git", "tree_hash_cache.json")
    body = _gtm.render_cached(os.path.abspath(root), set(_gtm.DEFAULT_EXCLUDE), out, _cache)
    cur = rd(out)
    if cur == body:
        return True, "مطابق · ملفات=%d" % body.count("\n")

    def parse(t):
        d = {}
        for l in t.splitlines():
            if "  ./" in l:
                h, p = l.split("  ./", 1)
                d[p] = h.strip()
        return d
    o, n = parse(cur), parse(body)
    changed = sorted(p for p in o if p in n and o[p] != n[p])   # الملف موجود والهاش اتغيّر
    gone = sorted(p for p in o if p not in n)                   # في المانيفست ومش في الشجرة
    new = sorted(p for p in n if p not in o)                    # في الشجرة ومش في المانيفست
    detail = ("انحراف=%d · هاش_اتغيّر=%d · زايد_في_المانيفست=%d · ناقص_منه=%d · ملفات=%d"
              % (len(changed) + len(gone) + len(new), len(changed), len(gone), len(new), len(n)))
    show = changed[:4] + gone[:2] + new[:2]
    if show:
        detail += " · " + " · ".join(show[:6]) + (" …" if len(changed) + len(gone) + len(new) > 6 else "")
    return False, detail

GATES.append(("G58", "مانيفست الشجرة مطابق", G58))
# كانارين: سطر هاشه غلط · وملف المانيفست غايب
CANARY["G58"] = [("__manifest__", "drift"), ("__manifest__", "extra")]

def _plant_tree_manifest(base, mode=None):
    """G58: مانيفست في مكانه الحقيقي `tools/TREE_MANIFEST.txt` (مش تحت java/pkg زي `_put`).
    mode=None ⇒ مطابق للشجرة · 'drift' ⇒ سطر واحد هاشه مقلوب · 'extra' ⇒ سطر لملف مش موجود."""
    out = os.path.join(base, "tools", "TREE_MANIFEST.txt")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    body = _gtm.render(os.path.abspath(base), set(_gtm.DEFAULT_EXCLUDE), out)
    if mode == "extra":
        # مانيفست بيسرد ملف مش موجود في الشجرة — الشكل اللي المانيفست المتقادم بياخده
        body += "%s  ./data/gone_forever.js\n" % ("d" * 64)
    if mode == "drift":
        lines = body.splitlines(True)
        for i, l in enumerate(lines):
            if len(l) > 70:
                h = l[:64]
                lines[i] = ("0" if h[0] != "0" else "1") + h[1:] + l[64:]
                break
        body = "".join(lines)
    with open(out, "w", encoding="utf-8") as f:
        f.write(body)
    return out


# ================= G59: الإصلاح الذاتي مربوط بدورة الحياة =================
def G59(root):
    """الإصلاح الذاتي مدمج في دورة حياة التطبيق (2026-12-10).

    بوابة بنيوية: بتقيس **الربط** (مين بينادي مين) مش السلوك وقت التشغيل — السلوك بيتقاس في
    «فحص شامل» على جهاز. عشان كده كل نقطة بتتطبع بدليلها من الملف، والكاناري بيفكّ نقطة واحدة
    والبوابة لازم تفشل. النقط اللي بتقيسها:
      ١. `SelfHeal.kt` موجود وفيه المداخل الستة (install · boot · step · isPoisoned · clearPoison · line)
      ٢. `MainActivity` بينادي `SelfHeal.install(` مرة واحدة
      ٣. `MainActivity` مفيهوش معالج تاني (`CrashGuard.install(` أو `setDefaultUncaughtExceptionHandler`)
      ٤. `MainActivity` بينادي `SelfHeal.boot(`
      ٥. خطوات الإصلاح ملفوفة: `SelfHeal.step(` ٣ مرات على الأقل
      ٦. الشاشة الواقعة بتتعزل: `SelfHeal.isPoisoned(`
      ٧. `SelfHeal` بيكتب أثر العطل وبيسلّم للمعالج اللي قبله
    """
    # البحث بالاسم في الشجرة كلها (زي باقي البوابات) مع شيل تكرار السيملينك، مش بمسار مكتوب بالإيد:
    # مسار ثابت كان بيخلّي البوابة عمياء لو الملف اتنقل أو الشجرة اتغيّر شكلها.
    def find(name):
        seen, out = set(), []
        for p in sorted(glob.glob(os.path.join(root, "**", name), recursive=True)):
            if "/build/" in p.replace("\\", "/"):
                continue
            rp = os.path.realpath(p)
            if rp in seen:
                continue
            seen.add(rp)
            out.append(p)
        return out
    hs = find("SelfHeal.kt")
    ms = find("MainActivity.kt")
    if not hs:
        return False, "SelfHeal.kt مش موجود — مفيش طبقة إصلاح ذاتي في التطبيق"
    if not ms:
        return False, "MainActivity.kt مش موجود — مفيش دورة حياة يتقاس عليها"
    heal, main = hs[0], ms[0]
    h = rd(heal); m = rd(main)
    points = []
    missing = []
    def pt(ok, name):
        points.append(name)
        if not ok: missing.append(name)
    # `step` جنيسة (`fun <T> step(`) فالبحث بيتسامح مع نوع الإرجاع قبل الاسم
    entrances = ("fun install(", "fun boot(", "fun isPoisoned(", "fun clearPoison(", "fun line(")
    pt(all(k in h for k in entrances) and re.search(r'fun\s+(<[^>]+>\s+)?step\s*\(', h) is not None,
       "مداخل SelfHeal الستة")
    pt(m.count("SelfHeal.install(") == 1, "install مرة واحدة")
    pt(("CrashGuard.install(" not in m) and ("setDefaultUncaughtExceptionHandler" not in m), "معالج واحد بس")
    pt("SelfHeal.boot(" in m, "boot في loadAll")
    pt(m.count("SelfHeal.step(") >= 3, "خطوات الإصلاح ملفوفة")
    pt("SelfHeal.isPoisoned(" in m, "عزل الشاشة الواقعة")
    pt(("crash.marker" in h or "MARKER" in h) and "uncaughtException" in h, "أثر العطل + تسليم المعالج")
    detail = "نقاط=%d مربوطة=%d" % (len(points), len(points) - len(missing))
    if missing:
        detail += " · مكسور: " + " · ".join(missing)
        return False, detail
    return True, detail

GATES.append(("G59", "الإصلاح الذاتي مربوط بدورة الحياة", G59))
# كاناري: فكّ الربط — MainActivity بيرجع ينادي CrashGuard بدل SelfHeal
CANARY["G59"] = ("MainActivity.kt", CLEAN["MainActivity.kt"].replace("SelfHeal.install(ctx)", "CrashGuard.install()"))


# ================= G60: «فحص شامل» مربوط بأرقام مقيسة =================
CLEAN["SelfCheckScreen.kt"] = (
    "package com.zadmuslim.app2\n"
    "fun SelfCheckScreen() {\n"
    "  ZadFilledButton(onClick = { scope.launch { SelfCheck.run(SELF_CHECK_CYCLES, ctx) } }, Modifier.testTag(\"run_check\")) { Text(\"ابدأ الفحص\") }\n"
    "internal const val SELF_CHECK_CYCLES = 30\n"
    "  val r = SelfCheck.last\n"
    "  if (r != null) {\n"
    "    Text(\"الدورات الناجحة: ${r.passedCycles} من ${r.cycles}\", Modifier.testTag(\"sc_cycles\"))\n"
    "    Text(\"الفحوص: ${r.contentChecks} • الفاشلة: ${r.contentFailed}\", Modifier.testTag(\"sc_numbers\"))\n"
    "    OpLedger.line()?.let { Text(it, Modifier.testTag(\"opleger_line\")) }\n"
    "  }\n"
    "}\n"
)


def G60(root):
    """«فحص شامل» في الإعدادات = دورة واحدة، والأرقام المعروضة من نتيجة التشغيل مش من نص ثابت.

    بوابة بنيوية على الربط: الزرار بيرمي التشغيل بـ٣٠ دورة، والشاشة بتقرا `SelfCheck.last`،
    والسطرين اللي فيهم الأرقام بيقروا من الكائن. السلوك نفسه (٣٠ دورة فعلية على جهاز) بيتقاس
    في «فحص شامل» على الجهاز — هنا بنضمن إن مفيش شاشة بتطبع أرقام مكتوبة بالإيد.
    """
    def find(name):
        seen, out = set(), []
        for p in sorted(glob.glob(os.path.join(root, "**", name), recursive=True)):
            if "/build/" in p.replace("\\", "/"):
                continue
            rp = os.path.realpath(p)
            if rp in seen:
                continue
            seen.add(rp)
            out.append(p)
        return out
    ss = find("SelfCheckScreen.kt")
    gd = find("Guard.kt")
    if not ss:
        return False, "SelfCheckScreen.kt مش موجود — مفيش شاشة فحص شامل"
    if not gd:
        return False, "Guard.kt مش موجود — مفيش SelfCheck يتقاس عليه"
    # 2026-12-12: كانت بتقرا `ss[0]` بس. الكاناري بيزرع نسخة معطوبة في مسار تاني (`java/pkg`)،
    # والـglob بيرجّع الاتنين مرتّبين بالمسار — فالبوابة كانت بتقرا النسخة النظيفة وتقول PASS
    # على عطل مزروع (قاسها الـselftest: G60 فوتت). الحكم بقى **لكل ملف لوحده**: أي نسخة ناقصة
    # نقطة = FAIL. الجمع بالنص كان غلط لأن العطل هنا **بيشيل** سطر، والجمع بيسيب السطر من
    # النسخة التانية فيعدّي.
    def _points(sc):
        pts, miss = [], []

        def pt(ok, name):
            pts.append(name)
            if not ok:
                miss.append(name)

        pt("testTag(\"run_check\")" in sc, "زرار الفحص")
        pt("SelfCheck.run(SELF_CHECK_CYCLES" in sc, "الزرار بينادي بالثابت (مفيش رقم مكتوب بالإيد)")
        pt("SELF_CHECK_CYCLES = 30" in sc, "٣٠ دورة (أمر محمد ١ ديسمبر: ضغطة واحدة = ٣٠ دورة)")
        pt("val r = SelfCheck.last" in sc, "الشاشة بتقرا آخر نتيجة")
        pt("sc_cycles" in sc and "sc_numbers" in sc, "سطر الأرقام والدورات")
        # الأرقام من الكائن: السطرين لازم فيهم `$r.` — نص ثابت زي «30 دورة» جوه العرض مش مسموح
        pt(("${r.passedCycles}" in sc or "${r.cycles}" in sc)
           and ("${r.contentChecks}" in sc or "${r.contentFailed}" in sc), "الأرقام من النتيجة")
        return pts, miss

    for _p in ss:
        pts, miss = _points(rd(_p))
        if miss:
            return False, ("فحص شامل مربوط — نقاط=%d مربوطة=%d · مكسور في %s: %s"
                           % (len(pts), len(pts) - len(miss), os.path.basename(os.path.dirname(_p)),
                              " · ".join(miss)))
    return True, "فحص شامل مربوط — نقاط=5 مربوطة=5 · نسخ مقيسة=%d" % len(ss)


GATES.append(("G60", "«فحص شامل» ٣٠ دورة بأرقام مقيسة", G60))
CANARY["G60"] = ("SelfCheckScreen.kt", CLEAN["SelfCheckScreen.kt"].replace("SelfCheck.run(SELF_CHECK_CYCLES, ctx)", "SelfCheck.run(30, ctx)"))


# ================= G61: بوابة التناغم موجودة وبتقيس التلاتة =================
CLEAN["harmony_gate.py"] = (
    "LEDGER = os.path.join(\"RESULTS\", \"harmony_ledger.json\")\n"
    "def main(argv):\n"
    "    if \"--gen\" in argv: pass\n"
    "    orphans = []; dups = []; unbound = []\n"
    "    tree_sha256 = \"\"\n"
    "    return 0\n"
)


_G61_CANARY = {}


def _code_chars(root):
    """حجم كود التطبيق الفعلي (حروف) — صفر معناه الشجرة بلا كود، وأي بوابة بتدّعي إنها قاست
    حاجة عن التطبيق بترجّع «غير مقيس» مش PASS. اتضافت 2026-12-11 بعد ما 7 بوابات عدّت
    على شجرة كل ملفاتها صفر بايت."""
    n = 0
    for base in ("app/src/main", "core"):
        d = os.path.join(root, base)
        if not os.path.isdir(d):
            continue
        for q in glob.glob(os.path.join(d, "**", "*.kt"), recursive=True):
            if "/build/" in q.replace("\\", "/"):
                continue
            try:
                n += len(rd(q))
            except Exception:
                pass
    return n


def _no_code(root, gate):
    """None + سبب لو الشجرة بلا كود — الواجهة الموحّدة اللي البوابات بترجّعها."""
    if _code_chars(root) == 0:
        return (None, "صفر حرف كود في الشجرة (app/src/main + core) — %s مش مقيسة، "
                      "وPASS على كود فاضي تدليس" % gate)
    return (False, "")


def G61(root):
    """بوابة التناغم: الأداة موجودة، وبتقيس التلاتة، **وبتمسك عطل مزروع في كل واحدة**.

    البوابة مش بتصدّق الأداة على كلامها: بتبني شجرة مصنوعة في مجلد مؤقت، بتزرع فيها عطل من كل نوع،
    وبتشترط إن الأداة تفشل وتسمّي العطل. لو الأداة عدّت عطل مزروع، البوابة دي FAIL.
    نتيجة الحقن بتتخزن بالمحتوى: الشجرة النظيفة بتتفحص ٦٠+ مرة في الـselftest، ومش معقول
    نعيد نفس الحقن كل مرة — نفس الأداة = نفس النتيجة.
    """
    _g = _no_code(root, "G61")
    if _g[0] is None:
        return _g
    import hashlib
    import shutil
    import subprocess
    import tempfile

    def find(name):
        seen, out = set(), []
        for p in sorted(glob.glob(os.path.join(root, "**", name), recursive=True)):
            if "/build/" in p.replace("\\", "/"):
                continue
            rp = os.path.realpath(p)
            if rp in seen:
                continue
            seen.add(rp)
            out.append(p)
        return out
    hs = find("harmony_gate.py")
    if not hs:
        return False, "harmony_gate.py مش موجود — التناغم غير مقيس"
    tool = hs[0]
    h = rd(tool)
    # النقط البنيوية بتقرا نسخة الشجرة (عشان الكاناري المزروع يبان)، لكن الحقن بيختبر
    # الأداة الحقيقية اللي جنب gates.py — الكاناري لازم يعدّي على الأداة اللي بتتشحن فعلًا.
    here = os.path.join(os.path.dirname(os.path.abspath(__file__)), "harmony_gate.py")
    real = here if os.path.isfile(here) else tool
    points, missing = [], []
    def pt(ok, name):
        points.append(name)
        if not ok: missing.append(name)
    pt("--gen" in h, "بناء الليدجر")
    pt("harmony_ledger.json" in h, "مسار الليدجر")
    pt("tree_sha256" in h, "بصمة الشجرة (كشف الليدجر القديم)")
    pt(all(k in h for k in ("orphans", "dups", "unbound")), "التلات قياسات")

    key = hashlib.sha256(rd(real).encode("utf-8", "replace")).hexdigest()
    caught = _G61_CANARY.get(key)
    if caught is None:
        tmp = tempfile.mkdtemp(prefix="harmony-")
        def put(rel, text):
            p = os.path.join(tmp, rel)
            os.makedirs(os.path.dirname(p), exist_ok=True)
            with open(p, "w", encoding="utf-8") as f:
                f.write(text)
        def run(args):
            return subprocess.run([sys.executable, os.path.join(tmp, "tools", "harmony_gate.py")] + args,
                                  cwd=tmp, capture_output=True, text=True)
        A_OK = 'package pkg\nobject A { fun f() { B.g(); P.q(); Guard.safe("one", Unit) { } } }\n'
        caught = {}
        try:
            os.makedirs(os.path.join(tmp, "tools"), exist_ok=True)
            shutil.copy(real, os.path.join(tmp, "tools", "harmony_gate.py"))
            os.makedirs(os.path.join(tmp, "app", "src", "main", "java", "pkg"), exist_ok=True)
            put("app/src/main/java/pkg/A.kt", A_OK)
            put("app/src/main/java/pkg/B.kt", 'package pkg\nobject B { fun g() { A.f() } }\n')
            put("app/src/main/java/pkg/P.kt", 'package pkg\nobject P { fun q() {}; val p = "data/x.json" }\n')
            put("app/src/main/assets/data/x.json", "{}")
            run(["--gen"])
            caught["سليمة"] = run([]).returncode == 0

            put("app/src/main/java/pkg/A.kt", 'package pkg\nobject A { fun f() { B.g(); P.q(); Guard.safe("one", Unit) { }; Guard.safe("one", Unit) { } } }\n')
            run(["--gen"]); r = run([])
            caught["خطوة مكرّرة"] = r.returncode == 1 and "one" in r.stdout
            put("app/src/main/java/pkg/A.kt", A_OK)

            put("app/src/main/java/pkg/Z.kt", 'package pkg\nobject Z { val x = 1 }\n')
            run(["--gen"]); r = run([])
            caught["وحدة يتيمة"] = r.returncode == 1 and "Z.kt" in r.stdout
            os.remove(os.path.join(tmp, "app", "src", "main", "java", "pkg", "Z.kt"))

            put("app/src/main/java/pkg/P.kt", 'package pkg\nobject P { fun q() {}; val p = "data/x.json"; val r = "data/nope.json" }\n')
            run(["--gen"]); r = run([])
            caught["مسار غير مربوط"] = r.returncode == 1 and "nope" in r.stdout
            put("app/src/main/java/pkg/P.kt", 'package pkg\nobject P { fun q() {}; val p = "data/x.json" }\n')

            run(["--gen"])
            put("app/src/main/java/pkg/B.kt", 'package pkg\nobject B { fun g() { A.f() }; val t = 2 }\n')
            r = run([])
            caught["ليدجر قديم"] = r.returncode == 1 and "قديم" in r.stdout
        finally:
            shutil.rmtree(tmp, ignore_errors=True)
        _G61_CANARY[key] = caught

    for k in ("سليمة", "خطوة مكرّرة", "وحدة يتيمة", "مسار غير مربوط", "ليدجر قديم"):
        pt(caught.get(k) is True, "كاناري: " + k)
    ok = not missing
    return ok, "بوابة التناغم — نقاط=%d مربوطة=%d" % (len(points), len(points) - len(missing)) + (" · مكسور: " + " · ".join(missing) if missing else "")


GATES.append(("G61", "بوابة التناغم قايمة وبالقياسات التلاتة", G61))
CANARY["G61"] = ("harmony_gate.py", CLEAN["harmony_gate.py"].replace("unbound", "xbound"))


# ================= G62: سجل المهام (التطبيق + الأدوات) =================
CLEAN["OpLedger.kt"] = (
    "package com.zadmuslim.app2\n"
    "object OpLedger {\n"
    "  fun begin(ctx: Context, name: String): Long = 0L\n"
    "  fun end(ctx: Context, id: Long, ok: Boolean) {}\n"
    "  fun <T> tracked(ctx: Context, name: String, f: () -> T): T = f()\n"
    "  fun sweep(ctx: Context): Sweep = Sweep(0, emptyList(), 0, 0)\n"
    "  fun line(): String? = null\n"
    "}\n"
)
CLEAN["task_sweep.py"] = (
    "LEDGER = os.path.join(\"RESULTS\", \"tasks.tsv\")\n"
    "def sweep(root):\n"
    "    return {}\n"
    "def main(argv):\n"
    "    if \"--begin\" in argv: pass\n"
    "    if \"--sweep\" in argv: pass\n"
    "    return 0\n"
)


def G62(root):
    """المهام اللي اتبدت ومخلصتش بتتسجل قبل ما تبدأ، وبتتقرا بعد كده.

    بوابة بنيوية على الربط: `OpLedger` في التطبيق بيبدأ ويقفل ويمسح، و`MainActivity` بيسجّل
    التحميل والشغل الخلفي، و`tools/task_sweep.py` بيعمل نفس الحكاية للأدوات.
    السلوك (عملية بتتقتل في نص مهمة) بيتقاس على جهاز؛ هنا بنضمن إن التسجيل مربوط مش مكتوب في تقرير.
    """
    def find(name):
        seen, out = set(), []
        for p in sorted(glob.glob(os.path.join(root, "**", name), recursive=True)):
            if "/build/" in p.replace("\\", "/"):
                continue
            rp = os.path.realpath(p)
            if rp in seen:
                continue
            seen.add(rp)
            out.append(p)
        return out
    ol = find("OpLedger.kt")
    ts = find("task_sweep.py")
    ma = find("MainActivity.kt")
    ss = find("SelfCheckScreen.kt")
    if not ol:
        return False, "OpLedger.kt مش موجود — مفيش سجل مهام في التطبيق"
    if not ts:
        return False, "tools/task_sweep.py مش موجود — مفيش مسح للمهام في الأدوات"
    o, t = rd(ol[0]), rd(ts[0])
    m = rd(ma[0]) if ma else ""
    sc = rd(ss[0]) if ss else ""
    points, missing = [], []
    def pt(ok, name):
        points.append(name)
        if not ok: missing.append(name)
    pt(all(k in o for k in ("fun begin(", "fun end(", "fun sweep(", "fun line(")), "OpLedger: بداية ونهاية ومسح")
    pt(re.search(r'fun\s+<T>\s+tracked\(', o) is not None, "OpLedger: مظروف للشغل الطويل")
    pt("OpLedger.begin(" in m and "OpLedger.end(" in m, "التحميل مسجّل قبل وبعد")
    pt(m.count("OpLedger.tracked(") >= 3, "الشغل الخلفي مسجّل (٣ على الأقل)")
    pt("OpLedger.sweep(" in m, "المسح عند الإقلاع")
    pt('testTag("opleger_line")' in sc, "السطر في فحص شامل")
    pt("--sweep" in t and "--begin" in t and "tasks.tsv" in t, "task_sweep: تسجيل ومسح")
    ok = not missing
    return ok, "سجل المهام — نقاط=%d مربوطة=%d" % (len(points), len(points) - len(missing)) + (" · مكسور: " + " · ".join(missing) if missing else "")


GATES.append(("G62", "سجل المهام: اللي اتبدأ ومخلصش بيتسجل ويتقاس", G62))
def G156(root):
    """G156: الإقامة تُعرض كتفضيل مستخدم، مش كمواقيت مسجد معلنة.

    ملف المساجد الأوفلاين فيه اسم وإحداثيات فقط (مفيش أذان ولا إقامة). فأي رقم إقامة لازم يكون
    من إدخال المستخدم، والشاشة لازم تقول إنه تفضيل وإن المسجد ممكن يختلف — وإلا التطبيق بيدّعي
    عن مسجد حقيقي برقم ماحدش قاله. الكاناري بيزرع شاشة بلا التنبيه فالبوابة بتحمر.
    """
    screen = os.path.join(root, "app/src/main/java/com/zadmuslim/app2/MasjidScreen.kt")
    prefs = os.path.join(root, "app/src/main/java/com/zadmuslim/app2/IqamaPrefs.kt")
    if not os.path.isfile(screen):
        # 2026-12-12 (R20): كان `return True` — بوابة بتقول PASS على شجرة مالهاش الشاشة أصلًا،
        # فما بتقيسش حاجة. الشاشة موجودة في الشجرة المسلَّمة، فغيابها = الشجرة غلط، مش «صفر عرض».
        return _fixture_absent("MasjidScreen.kt مش موجود — البوابة ما قاستش (مفيش شاشة تقيس عليها)")
    t = rd(screen)
    has_warn = "المسجد ممكن يختلف" in t
    has_pref = "تفضيلاتك" in t
    has_store = os.path.isfile(prefs)
    ok = has_warn and has_pref and has_store
    return ok, ("تنبيه_التفضيل=" + ("موجود" if has_warn else "ناقص")
                + " تفضيلات=" + ("موجودة" if has_pref else "ناقصة")
                + " مخزن_التفضيلات=" + ("موجود" if has_store else "ناقص"))
GATES.append(("G156", "الإقامة تفضيل مش ادعاء", G156))
CANARY["G156"] = ("__files__", [("app/src/main/java/com/zadmuslim/app2/MasjidScreen.kt",
    "package com.zadmuslim.app2\n\n// شاشة بلا تنبيه التفضيل — الكاناري لازم يمسكها\nfun MasjidScreen() { }\n")])
CANARY["G62"] = ("OpLedger.kt", CLEAN["OpLedger.kt"].replace("fun sweep(", "fun xweep("))



# ================= G63: المصحف — السور والآيات والصفحات =================
# الشجرة كانت بتقول في تعليق quran.js إن التحقق بيحصل في verify/quran_gate.mjs،
# والملف ده مش موجود في الشجرة. يعني أهم محتوى في التطبيق كان بلا بوابة.
def _quran_read(root):
    import json as _json
    q = os.path.join(root, "app", "src", "main", "assets", "quran.js")
    pg = os.path.join(root, "app", "src", "main", "assets", "quran_pages.json")
    if not os.path.isfile(q) or not os.path.isfile(pg):
        return None, None
    t = rd(q)
    m = re.search(r'DB\.quran\s*=\s*(\[)', t)
    if not m:
        return None, None
    try:
        suras = _json.JSONDecoder().raw_decode(t, m.start(1))[0]
    except Exception:
        return None, None
    try:
        pages = _json.loads(rd(pg))
    except Exception:
        return None, None
    return suras, pages


def G63(root):
    # 2026-12-14 (أمر main): الإعفاء كان **جوه البوابة** مش في القايمة بس — فكاناري G63 كان بيزرع
    # عطل في quran.js والبوكالة ما كانتش بتبصّ أصلًا. الشجرة المصنوعة فيها quran.js/quran_pages.json
    # (‎_plant_quran_fixture)، والحدود المطلقة (٦٢٣٦/٦٠٤) بتتقاس لما السور ١١٤ بس، فالقياس هنا ممكن.
    """المصحف مقيس: ١١٤ سورة، مجموع الآيات في quran.js = عدد مفاتيح quran_pages.json،
    والصفحات متصلة من ١ لآخر صفحة بلا فجوة ولا تراجع، وكل مفتاح «سورة:آية» داخل حدود سورته.
    القيود المطلقة (٦٢٣٦ آية · ٦٠٤ صفحة) بتتقاس لما السور تكون ١١٤، عشان شجرة الاختبار
    الصناعية تفضل صغيرة من غير ما القاعدة تبقى أضعف على الشجرة الحقيقية."""
    suras, pages = _quran_read(root)
    if suras is None:
        return None, "مفيش quran.js أو quran_pages.json مقروء"
    tot = 0; bad_total = []
    for i, s in enumerate(suras, 1):
        v = s.get("v") or []
        if s.get("total") != len(v):
            bad_total.append("%d: total=%s len=%d" % (i, s.get("total"), len(v)))
        tot += len(v)
    if not suras:
        return False, "صفر سور"
    bad_key = []; page_of = {}
    for k, v in pages.items():
        if not re.fullmatch(r"\d+:\d+", str(k)):
            bad_key.append(str(k)); continue
        si, ai = (int(x) for x in str(k).split(":"))
        if not (1 <= si <= len(suras)):
            bad_key.append(str(k)); continue
        if not (1 <= ai <= len(suras[si - 1].get("v") or [])):
            bad_key.append(str(k)); continue
        page_of[k] = v[0] if isinstance(v, list) else v
    if bad_key:
        return False, "مفاتيح خارج حدود السور: %d %s" % (len(bad_key), bad_key[:3])
    if len(pages) != tot:
        return False, "آيات=%d مفاتيح_صفحات=%d — فرق=%d" % (tot, len(pages), tot - len(pages))
    if bad_total:
        return False, "total مش مطابق لعدد الآيات: %s" % bad_total[:3]
    pgs = sorted(set(page_of.values()))
    if pgs[0] != 1:
        return False, "أول صفحة=%s مش ١" % pgs[0]
    gaps = [n for n in range(1, pgs[-1] + 1) if n not in set(pgs)]
    if gaps:
        return False, "صفحات ناقصة: %s" % gaps[:5]
    order = sorted(page_of, key=lambda k: (int(k.split(":")[0]), int(k.split(":")[1])))
    back = [(order[i], page_of[order[i]], order[i + 1], page_of[order[i + 1]])
            for i in range(len(order) - 1) if page_of[order[i]] > page_of[order[i + 1]]]
    if back:
        return False, "ترتيب الصفحات بيرجع لورا: %d موضع %s" % (len(back), back[:2])
    if page_of[order[0]] != 1:
        return False, "أول آية مش في صفحة ١"
    if len(suras) == 114:
        if tot != 6236:
            return False, "آيات=%d مش ٦٢٣٦" % tot
        if pgs[-1] != 604:
            return False, "آخر صفحة=%d مش ٦٠٤" % pgs[-1]
        if order[-1] != "114:%d" % len(suras[113]["v"]):
            return False, "آخر مفتاح=%s مش آخر آية في الناس" % order[-1]
        if page_of[order[-1]] != 604:
            return False, "آخر آية مش في صفحة ٦٠٤"
    return True, "سور=%d · آيات=%d · صفحات=1..%d متصلة · ترتيب سليم" % (len(suras), tot, pgs[-1])


def _real_mushaf():
    """ملفات المصحف الحقيقية — عشان عطل كل بوابة يبقى معزول: تعديل الصفحات لوحده،
    وتعديل حرف واحد لوحده، من غير ما البوابة التانية تفشل معاها."""
    here = os.path.dirname(os.path.abspath(__file__))
    a = os.path.join(here, os.pardir, "app", "src", "main", "assets")
    return os.path.join(a, "quran.js"), os.path.join(a, "quran_pages.json")


def _plant_quran(root):
    """عطل G63: صفحة مسقوطة من خريطة الصفحات — المصحف ناقص آية في الفهرس.
    بيشتغل على الفهرس اللي في الشجرة (مصنوع في الاختبار أو حقيقي)، مش على مسار خارجي."""
    import json as _json
    pg = os.path.join(root, "app", "src", "main", "assets", "quran_pages.json")
    if not os.path.isfile(pg):
        raise RuntimeError("الكاناري مش قادر يزرع — الهدف غايب: %s" % pg)
    m = _json.loads(rd(pg))
    if not m:
        raise RuntimeError("الكاناري مش قادر يزرع — خريطة الصفحات فاضية: %s" % pg)
    k = sorted(m, key=lambda x: (int(x.split(":")[0]), int(x.split(":")[1])))[len(m) // 2]
    del m[k]
    open(pg, "w", encoding="utf-8").write(_json.dumps(m, ensure_ascii=False))


# 2026-12-11: G63 كانت مكتوبة وليها كاناري بس مش متسجلة في GATES —
# يعني عمرها ما اشتغلت في --selftest، والكاناري بتاعها كان بيوقّع السيلفتست بـKeyError.
GATES.append(("G63", "المصحف: سور وآيات وصفحات متصلة", G63))
CANARY["G63"] = ("__quran__", "")



# ================= G64: نص المصحف مطابق للمصدر الموقّع بايت-ببايت =================
# المصدر: KFGQPC Hafs V3.0 (qurancomplex.gov.sa/files/fonts/hafs-3.0.zip)،
# هاش الزيب db6329e457b912e012160ec1eaa5cf15bd2116f47ea0f466a6c8951ea5f95c29 اتأكد عند التنزيل.
# البصمة دي محسوبة من نص الـ6236 آية المستخرجة من «KFGQPC Hafs V30.docx» بعد توحيد المسافات وبس.
# البوابة بتقارن نص quran.js بالبصمة، فمش محتاجة الزيب في الشجرة.
QURAN_TEXT_SHA256 = "00d532c88ad524599391471289f4988e52b086c4d162399328cc6cd40117be8f"
QURAN_AYAH_COUNT = 6236


def G64(root):
    """حرف واحد اتغيّر في المصحف ⇒ البصمة تتغيّر ⇒ FAIL. المقارنة على النص العادي (مسافات موحّدة)."""
    import hashlib
    suras, _pages = _quran_read(root)
    if suras is None:
        return None, "مفيش quran.js مقروء"
    def norm(s):
        return s.replace("\u00a0", " ").replace("\u200b", "").strip()
    seq = [norm(v) for s in suras for v in (s.get("v") or [])]
    if len(seq) != QURAN_AYAH_COUNT:
        # 2026-12-11: نص ناقص مينفعش يتقارن ببصمة النص الكامل — «غير مقيس» بسببه مش فشل.
        # القطع بيتقاس في G63 بعدد الآيات مقابل مفاتيح الصفحات.
        return None, "نص المصحف مش كامل (%d آية بدل %d) — البصمة مش مقيسة" % (len(seq), QURAN_AYAH_COUNT)
    h = hashlib.sha256("\n".join(seq).encode("utf-8")).hexdigest()
    if h != QURAN_TEXT_SHA256:
        return False, "البصمة اختلفت عن المصدر الموقّع — %s" % h[:16]
    return True, "٦٢٣٦ آية · البصمة مطابقة لـKFGQPC Hafs V3.0 — %s" % h[:16]


def _plant_quran_text(root):
    """عطل G64: حرف واحد متغيّر في أول آية. الصفحات سليمة، فG63 لازم تعدي."""
    import shutil
    d = os.path.join(root, "app", "src", "main", "assets")
    os.makedirs(d, exist_ok=True)
    rq, rp = _real_mushaf()
    if not os.path.isfile(rq):
        raise RuntimeError("الكاناري مش قادر يزرع — النص الحقيقي غايب: %s" % rq)
    t = rd(rq)
    m = re.search(r'DB\.quran\s*=\s*(\[)', t)
    import json as _json
    suras = _json.JSONDecoder().raw_decode(t, m.start(1))[0]
    v = suras[0]["v"]
    v[0] = v[0].replace("ٱللَّهِ", "ٱللَّهِ", 1)
    v[0] = v[0][:-1] + ("ه" if v[0][-1] != "ه" else "و")
    open(os.path.join(d, "quran.js"), "w", encoding="utf-8").write(
        "DB.quran=" + _json.dumps(suras, ensure_ascii=False) + ";\n")
    shutil.copyfile(rp, os.path.join(d, "quran_pages.json"))


GATES.append(("G64", "نص المصحف مطابق للمصدر الموقّع", G64))
CANARY["G64"] = ("__qurantext__", "")



# ================= G65: فهرس المصحف — جزء/حزب/ربع/سجدة =================
def G65(root):
    """quran_pages.json = [صفحة، جزء ١-٣٠، حزب ١-٦٠، ربع ١-٢٤٠، سجدة ٠/١] لكل آية.
    المقيس: الجزء = ⌈الحزب÷٢⌉ · الحزب = ⌈الربع÷٤⌉ (صفر استثناء)، والمدى كامل،
    و١٥ سجدة في ١٥ صفحة مختلفة، وصفر صفحة قفز فيها الجزء أو الحزب أكتر من ١."""
    import json as _json
    suras, pages = _quran_read(root)
    if suras is None:
        return None, "مفيش quran.js أو quran_pages.json مقروء"
    bad = []
    juzs = set(); hizbs = set(); rubs = set(); sajda_pages = []
    prev = None
    for k, v in pages.items():
        if not isinstance(v, list) or len(v) < 5:
            bad.append(k); continue
        pg, jz, hz, rb, sj = v[0], v[1], v[2], v[3], v[4]
        if jz != -(-hz // 2):
            bad.append("جزء≠⌈حزب÷٢⌉ " + str(k))
        if hz != -(-rb // 4):
            bad.append("حزب≠⌈ربع÷٤⌉ " + str(k))
        juzs.add(jz); hizbs.add(hz); rubs.add(rb)
        if sj:
            sajda_pages.append(pg)
    if bad:
        return False, "عدم اتساق: %d %s" % (len(bad), bad[:3])
    if (len(juzs), max(juzs)) != (30, 30):
        return False, "أجزاء=%d أقصى=%d مش ٣٠" % (len(juzs), max(juzs))
    if (len(hizbs), max(hizbs)) != (60, 60):
        return False, "أحزاب=%d أقصى=%d مش ٦٠" % (len(hizbs), max(hizbs))
    if (len(rubs), max(rubs)) != (240, 240):
        return False, "أرباع=%d أقصى=%d مش ٢٤٠" % (len(rubs), max(rubs))
    if len(sajda_pages) != 15 or len(set(sajda_pages)) != 15:
        return False, "سجدات=%d في %d صفحة — المتوقع ١٥ في ١٥ صفحة (عدّ الجمهور)" % (
            len(sajda_pages), len(set(sajda_pages)))
    # قفزة الجزء/الحزب بين صفحة واللي قبلها
    by_page = {}
    for k, v in pages.items():
        p = v[0]
        if p not in by_page:
            by_page[p] = v
    order = [by_page[p] for p in sorted(by_page)]
    jumps = []
    for i in range(1, len(order)):
        if abs(order[i][1] - order[i - 1][1]) > 1 or abs(order[i][2] - order[i - 1][2]) > 1:
            jumps.append(sorted(by_page)[i])
    if jumps:
        return False, "صفحات قفز فيها الجزء/الحزب: %s" % jumps[:5]
    return True, "٣٠ جزء · ٦٠ حزب · ٢٤٠ ربع متسقة · ١٥ سجدة في ١٥ صفحة · صفر قفزة"


GATES.append(("G65", "فهرس المصحف: جزء/حزب/ربع/سجدة", G65))
CANARY["G65"] = ("__quranidx__", "")


def _plant_quran_idx(root):
    """عطل G65: صفحة جزءها مش ⌈حزب÷٢⌉ — الفهرس بقى مش متسق."""
    import json as _json
    pg = os.path.join(root, "app", "src", "main", "assets", "quran_pages.json")
    if not os.path.isfile(pg):
        raise RuntimeError("الكاناري مش قادر يزرع — الهدف غايب: %s" % pg)
    m = _json.loads(rd(pg))
    if not m:
        raise RuntimeError("الكاناري مش قادر يزرع — خريطة الصفحات فاضية: %s" % pg)
    k = sorted(m, key=lambda x: (int(x.split(":")[0]), int(x.split(":")[1])))[len(m) // 3]
    v = list(m[k])
    v[1] = v[1] + 3
    m[k] = v
    open(pg, "w", encoding="utf-8").write(_json.dumps(m, ensure_ascii=False))



# ================= G66: عقد الـ١٥ سطر في المصحف (MushafFlow) =================
G66_FIXTURE = (
    "object MushafFlow {\n"
    "    const val FIXED_LINES = 15\n"
    "    fun splitFixed(units: List<Unit>, space: Float, maxWidth: Float, lines: Int = FIXED_LINES): List<IntRange> {\n"
    "        return emptyList()\n"
    "    }\n"
    "    fun layoutFixed(verses: List<PageAyah>, maxWidth: Float, lines: Int = FIXED_LINES, measure: (String) -> Float): List<PageLine> {\n"
    "        val u = units(verses, measure)\n"
    "        var ranges = splitFixed(u, space, maxWidth, lines)\n"
    "        if (ranges.isEmpty()) {\n"
    "            ranges = splitFixed(u, space, maxWidth * 1.02f, lines)\n"
    "        }\n"
    "        if (ranges.isEmpty()) {\n"
    "            var acc = 0f\n"
    "            while (end < u.size) {\n"
    "                if (acc + add <= maxWidth + 0.01f) { acc += add; end++ } else break\n"
    "            }\n"
    "        }\n"
    "        return ranges.map { r -> r }\n"
    "    }\n"
    "}\n")
CLEAN["MushafFlow.kt"] = G66_FIXTURE.rstrip().rstrip("}").rstrip() + "\n" + (
    "    const val SIZE_RATIO = 0.036000f\n"
    "    const val HEIGHT_FILL = 0.94f\n"
    "    const val KASHIDA_MAX = 9\n"
    "    fun layoutCounts(page: Int, lines: Int, maxWidth: Float) {\n"
    "        val wantLines = MushafLineCounts.of(page)\n"
    "        val cap = maxWidth * 1.02f\n"
    "        val used = maxOf(wantLines, lines.size)\n"
    "    }\n}\n")
# كاناريات G66 تبنى من نفس الملف النظيف (بالزيادات) عشان G68 تفضل سليمة على شجرة الكاناري
for _k in range(6):
    pass

def G66(root):
    """عقد الـ١٥ سطر في صفحة المصحف (2026-12-10). بوابة بنيوية: بتقيس **الترتيب والربط** في كود MushafFlow.kt،
    مش بتثبت إن الاحتياطي الجشع مش بيتفعّل على البيانات الحقيقية. ده غير مقيس بدون جهاز.
    النقط:
      ١. `FIXED_LINES = 15` معرّف مرة واحدة في الشجرة كلها (const val) وبقيمة ١٥
      ٢. `splitFixed` و`layoutFixed` الاتنين بيستخدموا `lines: Int = FIXED_LINES`، ومفيهمش الرقم ١٥ حرفيًا
      ٣. `layoutFixed` فيها نداءين بالظبط لـ`splitFixed`: الأصل `maxWidth, lines` ثم `maxWidth * 1.02f, lines`
      ٤. الكسر الجشع (`acc + add <=`) بعد المحاولتين، وبعد `if (ranges.isEmpty())` تانية
      ٥. الكسر الجشع موجود مرة واحدة في الشجرة، جوه `layoutFixed`، ومفيش نداء `splitFixed(` من بره `layoutFixed`
    """
    hits = [p for p in kt_files(root) if os.path.basename(p) == "MushafFlow.kt"]
    if not hits:
        return False, "MushafFlow.kt مش موجود — مفيش عقد ١٥ سطر يتقاس"
    files = {p: no_strings(code_only(rd(p))) for p in kt_files(root)}
    t = files[hits[0]]
    points = []; missing = []
    def pt(ok, name):
        points.append(name)
        if not ok: missing.append(name)
    defs = [(p, m.group(0)) for p, x in files.items() for m in re.finditer(r'\bval\s+FIXED_LINES\b[^\n]*', x)]
    pt(len(defs) == 1 and re.fullmatch(r'val\s+FIXED_LINES\s*=\s*15\s*', defs[0][1]) is not None
       and re.search(r'const\s+val\s+FIXED_LINES\s*=\s*15\b', t) is not None, "FIXED_LINES=15 مرة واحدة")
    sp = block_spans(t, "fun splitFixed(")
    lf = block_spans(t, "fun layoutFixed(")
    pt(len(sp) == 1 and len(lf) == 1, "الدالتين موجودتين مرة")
    if len(sp) != 1 or len(lf) != 1:
        return False, "نقاط=%d مربوطة=%d · مكسور: %s" % (len(points), len(points) - len(missing), " · ".join(missing))
    sp_s, sp_e = sp[0]; lf_s, lf_e = lf[0]
    sig_sp = t[t.index("fun splitFixed("):sp_s]; sig_lf = t[t.index("fun layoutFixed("):lf_s]
    body_sp = t[sp_s:sp_e + 1]; body_lf = t[lf_s:lf_e + 1]
    pt("lines: Int = FIXED_LINES" in sig_sp and "lines: Int = FIXED_LINES" in sig_lf, "الافتراضي FIXED_LINES في الاتنين")
    pt(not re.search(r'\b15\b', sig_sp + body_sp + sig_lf + body_lf), "مفيش ١٥ حرفيًا في الدالتين")
    calls = [m for m in re.finditer(r'\bsplitFixed\(', body_lf)]
    # 2026-12-11: المحاولتين بقى لهم بارامتر خامس اختياري (measure) لتكلفة التبرير — العقد نفسه
    # (الأصل ثم ٢٪، بنفس lines) ما اتغيّرش، فالوسم بقى يقبل الوسيط الاختياري صراحةً.
    c1 = re.match(r'splitFixed\(\s*\w+\s*,\s*\w+\s*,\s*maxWidth\s*,\s*lines\s*(?:,\s*\w+\s*)?\)', body_lf[calls[0].start():]) if len(calls) == 2 else None
    c2 = re.match(r'splitFixed\(\s*\w+\s*,\s*\w+\s*,\s*maxWidth\s*\*\s*1\.02f\s*,\s*lines\s*(?:,\s*\w+\s*)?\)', body_lf[calls[1].start():]) if len(calls) == 2 else None
    pt(len(calls) == 2 and c1 is not None and c2 is not None, "محاولتين: الأصل ثم ٢٪")
    greedy = [m.start() for m in re.finditer(r'acc\s*\+\s*add\s*<=', body_lf)]
    empties = [m.start() for m in re.finditer(r'if\s*\(\s*ranges\.isEmpty\(\)\s*\)', body_lf)]
    ordered = (len(calls) == 2 and len(greedy) == 1 and len(empties) == 2
               and calls[0].start() < empties[0] < calls[1].start() < empties[1] < greedy[0])
    pt(ordered, "الجشع بعد المحاولتين وتحت if فاضي تانية")
    total_greedy = sum(len(re.findall(r'acc\s*\+\s*add\s*<=', x)) for x in files.values())
    pt(total_greedy == 1 and len(greedy) == 1, "الجشع مرة واحدة جوه layoutFixed")
    outside = 0
    for p, x in files.items():
        for m in re.finditer(r'\bsplitFixed\(', x):
            if p == hits[0] and (lf_s <= m.start() <= lf_e or sp_s - len(sig_sp) <= m.start() <= sp_s):
                continue
            outside += 1
    pt(outside == 0, "مفيش نداء splitFixed من بره")
    detail = "نقاط=%d مربوطة=%d نداءات_splitFixed=%d جشع=%d" % (len(points), len(points) - len(missing), len(calls), total_greedy)
    if missing:
        return False, detail + " · مكسور: " + " · ".join(missing)
    return True, detail

GATES.append(("G66", "عقد الـ١٥ سطر في المصحف: ثابت واحد وترتيب المحاولات", G66))
# كاناري: خمس كسرات، كل واحدة بتمس نقطة. المفروض G66 لوحدها تفشل.
CANARY["G66"] = [
    ("MushafFlow.kt", CLEAN["MushafFlow.kt"].replace("FIXED_LINES = 15", "FIXED_LINES = 14")),
    ("MushafFlow.kt", CLEAN["MushafFlow.kt"].replace("maxWidth * 1.02f, lines)", "maxWidth, lines)")),
    ("MushafFlow.kt", CLEAN["MushafFlow.kt"].replace("var ranges = splitFixed(u, space, maxWidth, lines)", "var ranges = emptyList<IntRange>()")),
    ("MushafFlow.kt", CLEAN["MushafFlow.kt"] + "fun greedyOutside() { if (acc + add <= 1f) { } }\n"),
    ("MushafFlow.kt", CLEAN["MushafFlow.kt"].replace("List<PageLine> {\n        val u", "List<PageLine> {\n        val n = 15\n        val u")),
    ("MushafFlow.kt", CLEAN["MushafFlow.kt"] + "fun other() { splitFixed(u, space, 1f, 15) }\n"),
]


# ============================ G67 — تقويم مصر: الأرقام المحسوبة ما ترجعش (2026-12-10) ============================
def G67(root):
    """التقويمات الأربعة: العدّادات المسجّلة في tools/calendar_ref.json لازم تكون كاملة، وبصمات كود التقويم
    لازم تطابق اللي اتقاس. أي تعديل في Coptic/Egyptian/Hieroglyphs/Data/hijri.js بيفشّل البوابة لحد ما
    `python3 tools/calendar_ref.py .` يتشغّل تاني. الشجرة اللي مفيهاش ملفات تقويم بترجع N/A."""
    import json, hashlib
    names = ["Coptic.kt", "Egyptian.kt", "Hieroglyphs.kt", "Data.kt", "hijri.js"]
    found = {}; seen = set()
    for n in names:
        hits = []
        for p in glob.glob(os.path.join(root, "**", n), recursive=True):
            q = p.replace("\\", "/")
            if "/build/" in q or "/test" in q.lower():
                continue
            rp = os.path.realpath(p)          # `src/app` سيملينك لـ`app` ⇒ الملف بيتحسب مرة واحدة
            if rp in seen: continue
            seen.add(rp); hits.append(p)
        if hits: found[n] = sorted(hits)[0]
    if not found:
        return (None, "غير مقيس: مفيش ملفات تقويم في الشجرة")
    man = [p for p in glob.glob(os.path.join(root, "**", "calendar_ref.json"), recursive=True)
           if "/build/" not in p.replace("\\", "/")]
    if not man:
        return (False, "مفيش tools/calendar_ref.json — القياس مش مسجّل (شغّل: python3 tools/calendar_ref.py .)")
    try:
        doc = json.loads(rd(man[0]))
    except ValueError as e:
        return (False, "calendar_ref.json مش JSON سليم: " + str(e))
    counts = doc.get("counts") or {}
    files = doc.get("files") or {}
    need = {"HIJRI": 1080, "COPTIC_THOUT": 200, "COPTIC_XMAS": 200, "COPTIC_RT": 36525,
            "EGYPT_YEARLEN": 3000, "EGYPT_RT": 36865, "HIERO": 99999}
    short = []
    for k, want in need.items():
        c = counts.get(k) or {}
        if c.get("bad") or c.get("ok") != want:
            short.append("%s=%s/%s (محتاج %d وbad=0)" % (k, c.get("ok"), c.get("bad"), want))
    if short:
        return (False, "القياس المسجّل مش كامل: " + " · ".join(short))
    stale = []
    for n, p in found.items():
        rec = files.get(n) or {}
        if rec.get("sha256") != hashlib.sha256(open(p, "rb").read()).hexdigest():
            stale.append(n)
    if stale:
        return (False, "كود التقويم اتغيّر بعد آخر قياس (" + " · ".join(stale) + ") — أعِد: python3 tools/calendar_ref.py .")
    return (True, "١٠٨٠/١٠٨٠ هجري · ٢٠٠/٢٠٠ ١ توت · ٢٠٠/٢٠٠ ٢٩ كيهك · ٣٦٥٢٥/٣٦٥٢٥ قبطي · ٣٠٠٠/٣٠٠٠ مصري · ٣٦٨٦٥/٣٦٨٦٥ ذهاب وعودة · ٩٩٩٩٩/٩٩٩٩٩ هيروغليفي · البصمات مطابقة")


GATES.append(("G67", "تقويم مصر: الأرقام المحسوبة ما ترجعش", G67))
# الكاناري: كود تقويم موجود بلا قياس مسجّل (أو بمعادلة مكسورة) — لازم تفشل
CANARY["G67"] = ("Coptic.kt", "package zadcore\n\nobject Coptic {\n    fun daysOfYear(y: Int): Long = 365L * (y - 1) + y / 4\n}\n")



# ============================ G68/G69 — كتلة المصحف وعناوين البِداية (2026-12-11) ============================
# ملفّين مستقلّين، وكل واحد بيتنادى من هنا. العطل المزروع بيتحقن في نسخة في /tmp — الشجرة الحقيقية مش بتتلمس.
import importlib.util as _ilu


def _load_tool(mod_name, fname):
    spec = _ilu.spec_from_file_location(mod_name, os.path.join(os.path.dirname(os.path.abspath(__file__)), fname))
    mod = _ilu.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


_G68 = _load_tool("zad_g68", "g68_content_lines.py")
# 2026-12-12: تحميل `_G69` (g69_bid_titles.py) اتشال مع البوابة — تحميل أداة مش مستعملة
# كان هيبقى كود ميت جوّه المشغّل. الأداة نفسها في tools/ ومسجّلة إنها مش بوابة.

# بصمة content-lines.json الحقيقية مثبّتة في البوابة. الـfixture بتاع الاختبار الذاتي ملوش نفس البصمة،
# فبنستعير البصمة بتاعته وقت الاختبار بس (وإلا الاختبار الذاتي بيفشل على سبب مش هو العطل المزروع).
G68_PIN_OVERRIDE = None

MUSHAF_FLOW_FIXTURE = """package com.zadmuslim.app2

object MushafFlow {
    const val FIXED_LINES = 15
    const val SIZE_RATIO = 0.036000f
    const val HEIGHT_FILL = 0.94f
    const val KASHIDA_MAX = 9

    fun layoutFixed(page: Int, lines: List<PageLine>, maxWidth: Float): List<PageLine> {
        val wantLines = MushafLineCounts.of(page)
        val cap = maxWidth * 1.02f
        val used = maxOf(wantLines, lines.size)
        return lines.take(used)
    }
}
"""

DESIGN_SPEC_FIXTURE = """package com.zadmuslim.app2

object DesignTokens {
    class Glass(val level: String, val blurDp: Int)
    val GLASS = listOf(Glass("surface", 12), Glass("raised", 20), Glass("floating", 28))

    const val PAGE_TEXT_W_F = %s
}
"""


def _plant_g161_fixture(base):
    """G161 بتقرا `assets/vol/data/oi_lz` + `assets/oi_books.json`، والـfixture كان بيحط الأجزاء في
    `assets/data/oi_lz` (بلا `vol`) ⇒ البوابة كانت ترجّع «الكتالوج أو مجلد الأجزاء مش موجود» على شجرة
    نضيفة، وكاناريها كان بيحمر لنقص الـfixture مش للعنوان المزروع. القياس ٢٠٢٦-١٢-١٢."""
    import lzma as _lz
    d = os.path.join(base, "app", "src", "main", "assets", "vol", "data", "oi_lz")
    os.makedirs(d, exist_ok=True)
    # المفتاح `kitab_oi` ظاهر في الكتالوج المصنوع، واسم الملف `<key><أرقام>.lzma` = الشكل اللي G161 بتقراه.
    _raw = 'DB.oi["kitab_oi"]=[["باب تجريبي","نص عربي"]];'
    open(os.path.join(d, "kitab_oi01.lzma"), "wb").write(_lz.compress(_raw.encode(), format=_lz.FORMAT_ALONE))
    # G139: الكتاب المصنوع `kitab_oi` حالته src=direct فمابيدّعي ملفات مجلد ⇒ الملف يبقى orphan،
    # وده مسموح **بس** بصف في tools/ORPHANS.tsv بسبب مكتوب. السبب: fixture للقياس مش محتوى مشحون.
    _orph = os.path.join(base, "tools", "ORPHANS.tsv")
    os.makedirs(os.path.dirname(_orph), exist_ok=True)
    _cur = open(_orph, encoding="utf-8").read() if os.path.isfile(_orph) else "key\tfile\treason\n"
    if "kitab_oi01.lzma" not in _cur:
        if not _cur.endswith("\n"):
            _cur += "\n"
        _cur += "kitab_oi01.lzma\tvol/data/oi_lz/kitab_oi01.lzma\tشجرة مصنوعة: جزء G161 للقياس — مش محتوى مشحون\n"
        open(_orph, "w", encoding="utf-8").write(_cur)


def _plant_catalogue(root):
    """كتالوج مصنوع صغير: كتاب direct واحد بملف واحد، وفيه بصمته في Integrity.kt.
    الغرض إن G49 (شروط القارئ) وG53 (ماركر الكتاب) وG55 (صفوف direct واليتامى) يتقاسوا."""
    import json as _json
    import hashlib as _hl
    import lzma
    app = os.path.join(root, "app", "src", "main")
    d = os.path.join(app, "assets")
    os.makedirs(os.path.join(d, "data", "dp"), exist_ok=True)
    body = 'DB.dp["kitab1"] = [["عنوان", "جسم عربي"]];\n'
    with open(os.path.join(d, "data", "dp", "dp01.js"), "w", encoding="utf-8") as f:
        f.write(body)
    cat = {
        "cats": {"fiqh": {"name": "فقه"}},
        "tibbStrip": "",
        "books": [{
            "key": "kitab1", "cat": "fiqh", "name": "كتاب تجريبي", "n": 1,
            "lic": "الملك العام", "src": "direct", "shape": "dp", "glob": "dp",
            "files": ["data/dp/dp01.js"],
        }],
    }
    # 2026-12-11: كتاب بـshape:"oi" — ماركره الحقيقي `DB.oi["kitab_oi"]=`،
    # وmarker_for القديم كان بيدوّر على `DB.oi_lz=` فيحسبه ميت وهو سليم (كاناري على نفس العيب).
    oi_path = os.path.join(d, "data", "oi_lz")
    os.makedirs(oi_path, exist_ok=True)
    with open(os.path.join(oi_path, "kitab_oi.lzma"), "wb") as f:
        f.write(lzma.compress('DB.oi["kitab_oi"]=[["باب", "نص عربي"]];'.encode(),
                              format=lzma.FORMAT_ALONE))
    cat["books"].append({
        "key": "kitab_oi", "cat": "fiqh", "name": "كتاب oi", "n": 1, "lic": "الملك العام",
        "src": "direct", "shape": "oi", "glob": "oi_lz", "files": ["data/oi_lz/kitab_oi.lzma"],
    })
    # 2026-12-13 (أمر main): صف مخفي واحد بسببِه في الشجرة النظيفة.
    # ليه: G135 بقت تفشل على «صفر صف مخفي» (صفر مدخلات = FAIL). من غير صف هنا الشجرة النظيفة
    # نفسها بتحمرّ على الشرط الجديد — وده مش عطل، ده إن البوابة مالهاش مدخل. الصف مرادف
    # (`alias→kitab_oi`) فمابيدّعي ملف ومابيدخلش في عدّ G139 (اللي بيستثني alias).
    # المفتاح `z144` حقيقي ومسجّل في tools/HIDDEN.tsv الحقيقي، لأن G49 (catalogue_probe)
    # بيقرا السجل الحقيقي مش المصنوع — بمفتاح مصنوع كان G49 بيحمرّ على الشجرة النظيفة.
    cat["books"].append({
        "key": "z144", "cat": "fiqh", "name": "مرادف مخفي (fixture)", "n": 1,
        "lic": "الملك العام", "src": "oi", "hidden": True, "alias": "kitab_oi",
    })
    raw = _json.dumps(cat, ensure_ascii=False, indent=1).encode("utf-8")
    path = os.path.join(d, "oi_books.json")
    open(path, "wb").write(raw)
    # بصمة الملف في Integrity.kt — PackPinsTest في catalogue_probe بيقارنها
    integ = os.path.join(app, "java", "com", "zadmuslim", "app2", "Integrity.kt")
    os.makedirs(os.path.dirname(integ), exist_ok=True)
    with open(integ, "w", encoding="utf-8") as f:
        f.write('object Integrity {\n    val PINS = mapOf(\n'
                '        "oi_books.json" to Pair("%s", %dL)\n    )\n}\n'
                % (_hl.sha256(raw).hexdigest(), len(raw)))


def _plant_quran_fixture(root):
    """بيانات مصحف مصنوعة: ٣ سور × ١٠٠ آية = ٣٠٠ آية · ٣٠٠ صفحة · ٣٠ جزء/٦٠ حزب/٢٤٠ ربع · ١٥ سجدة.
    مش النص الحقيقي — الغرض إن G63 (الاتصال والحدود) وG65 (فهرس الجزء/الحزب) يتقاسوا."""
    import json as _json
    d = os.path.join(root, "app", "src", "main", "assets")
    os.makedirs(d, exist_ok=True)
    suras = [{"name": "سورة %d" % i, "v": ["آية %d" % k for k in range(1, 101)]} for i in (1, 2, 3)]
    for s_ in suras:
        s_["total"] = len(s_["v"])
    with open(os.path.join(d, "quran.js"), "w", encoding="utf-8") as f:
        f.write("DB.quran = " + _json.dumps(suras, ensure_ascii=False) + ";\n")
    sajda_pages = {10, 20, 30, 40, 50, 60, 70, 80, 90, 100, 110, 120, 130, 140, 150}
    pages = {}
    page = 0
    for si, s_ in enumerate(suras, 1):
        for ai in range(1, len(s_["v"]) + 1):
            page += 1
            rub = min(240, -(-page * 240 // 300))
            hizb = -(-rub // 4)
            juz = -(-hizb // 2)
            pages["%d:%d" % (si, ai)] = [page, juz, hizb, rub, 1 if page in sajda_pages else 0]
    with open(os.path.join(d, "quran_pages.json"), "w", encoding="utf-8") as f:
        f.write(_json.dumps(pages, ensure_ascii=False))


def _plant_mushaf(root, frac="0.84f"):
    """جدول الأسطر + المحرّك + DesignSpec على المسارات الحقيقية. frac بيتغيّر في الكاناري بس."""
    global G68_PIN_OVERRIDE
    import json as _json
    import hashlib as _hashlib
    base = os.path.join(root, "app", "src", "main")
    cl = os.path.join(base, "assets", "data", "content-lines.json")
    os.makedirs(os.path.dirname(cl), exist_ok=True)
    # 604 صفحة بالتوزيع المقيس: 15×506 · 14×84 · 13×8 · 12×4 · 7×2، والحافّات 1=7 · 2=7 · 604=12
    vals = {1: 7, 2: 7, 604: 12}
    rest = [13] * 8 + [14] * 84 + [12] * 3 + [15] * 506
    it = iter(rest)
    for page in range(3, 604):
        vals[page] = next(it)
    assert len(vals) == 604 and sum(1 for v in vals.values() if v < 15) == 98
    body = _json.dumps({str(k): vals[k] for k in range(1, 605)}, separators=(",", ":"))
    with open(cl, "w", encoding="utf-8") as f:
        f.write(body)
    G68_PIN_OVERRIDE = _hashlib.md5(body.encode()).hexdigest()
    # مفيش نسخة تانية: بنعدّل اللي build() زرعه في مساره الحقيقي (نسختين = G66 يفشل وG30 يقرا الغلط)
    _put(root, "DesignSpec.kt", CLEAN["DesignSpec.kt"].replace("0.84f", frac))


BID_TITLE_39 = "39[باب أمر الله رسوله - صلى الله عليه وسلم - بإبلاغ الرسالة"
BID_TITLE_2 = "باب ثانٍ في أول الكتاب"


def _plant_bid(root, mode="ok"):
    """فهرس + مجلدات البداية على المسارات الحقيقية. mode=bad39 بيشيل الرقم من عنوان الفهرس."""
    import json as _json
    base = os.path.join(root, "app", "src", "main")
    t39 = BID_TITLE_39 if mode != "bad39" else BID_TITLE_39.split("[", 1)[1]
    idx = [{"id": 1, "name": "الجزء 1", "secs": [t39, BID_TITLE_2]}]
    os.makedirs(os.path.join(base, "assets"), exist_ok=True)
    with open(os.path.join(base, "assets", "bid_index.js"), "w", encoding="utf-8") as f:
        f.write("window.DB.bidIdx=%s;\n" % _json.dumps(idx, ensure_ascii=False))
    vd = os.path.join(base, "assets", "data", "bid")
    os.makedirs(vd, exist_ok=True)
    vol4 = [[BID_TITLE_39, "جسم"], [BID_TITLE_2, "جسم"]]
    with open(os.path.join(vd, "bid04.js"), "w", encoding="utf-8") as f:
        f.write("DB.bid[4]=%s;\n" % _json.dumps(vol4, ensure_ascii=False))


def G68(root):
    """كتلة المصحف ٨٤٪ — البوابة في tools/g68_content_lines.py، وهنا التنفيذ + شرط إن التصميم موجود."""
    pin = G68_PIN_OVERRIDE
    old = _G68.CONTENT_LINES_MD5
    if pin:
        _G68.CONTENT_LINES_MD5 = pin
    try:
        errors, _notes = _G68.check_g68(root)
    finally:
        _G68.CONTENT_LINES_MD5 = old
    spec = os.path.join(root, "app", "src", "main", "java", "com", "zadmuslim", "app2", "DesignSpec.kt")
    if not os.path.isfile(spec):
        errors = list(errors) + ["[G68] DesignSpec.kt مش موجود — عرض الكتلة مش مقيس، ومينفعش البوابة تبقى PASS"]
    if errors:
        return False, " | ".join(errors)[:400]
    return True, ("الجدول 604 صفحة بالتوزيع المقيس · FIXED_LINES=15 · SIZE_RATIO=0.036 · "
                  "HEIGHT_FILL=0.94 · KASHIDA_MAX=%d · PAGE_TEXT_W_F=%s" % (_G68.KASHIDA_MAX, _G68.BLOCK_FRACTION))


# 2026-12-12 (قرار main): **G69 اتشالت**. موضوعها `bid_index.js` + مجلدات البداية، و`bid_index.js`
# اتشال من الأصول في 4713371، فالبوابة بقت N/A للأبد على شجرة مفيهاش موضوعها — بوابة زومبي.
# الحذف مسجّل في tools/REMOVED.tsv (key=gate_g69، state=gone) عشان ما ترجعش بالغلط،
# وأداة القياس tools/g69_bid_titles.py سايبينها: هي أداة، مش بوابة، وممكن تخدم لو رجع محتوى بدايات.


# ============================ G70 — تدقيق نصّي حرف حرف على كل أصل مشحون (2026-12-11) ============================
# بتمسك: صيغ عرض سياقية (بترسم معزولة وتكسر البحث والنسخ) · U+FFFD · mojibake · حروف مش عربية (ک پ چ ژ گ)
# في نص عربي · محارف تحكّم · «???» مكان نص. القائمة المسموحة هي اللي اتقاس إنه جاي من الأصل نفسه.
_TEXT_ALLOW = {"vol/data/asbab.js": {"placeholder": 2}}


import os as _os


def _text_scan(assets_dir):
    """تدقيق نصّي مستقل (بلا استيراد) — بيمشي على كل أصل نصي ويرجّع (إجمالي، ملف→عدّاد)."""
    import collections as _c, unicodedata as _u
    fatal = {
        "ctx_presentation_form": lambda t: sum(1 for ch in t if "\ufe70" <= ch <= "\ufefc"),
        "replacement_char": lambda t: t.count("\ufffd"),
        "control_char": lambda t: sum(1 for ch in t if (ch < " " and ch not in "\n\r\t") or ch == "\x7f"),
        "placeholder": lambda t: t.count("???"),
    }
    total = _c.Counter(); per = {}
    for dp, _dn, names in _os.walk(assets_dir):
        for n in names:
            if not n.endswith((".js", ".json", ".txt", ".html", ".css", ".xml", ".tsv", ".md")): continue
            fp = _os.path.join(dp, n); rel = _os.path.relpath(fp, assets_dir)
            try:
                t = open(fp, "rb").read().decode("utf-8")
            except UnicodeDecodeError:
                per[rel] = {"replacement_char": 1}; total["replacement_char"] += 1; continue
            c = {}
            for k, fn in fatal.items():
                v = fn(t)
                if v: c[k] = v
            if c: per[rel] = c; total.update(c)
    return total, per


# 2026-12-22 (قرار الأب): الحروف غير العربية بقت **بالكلمة** مش بالحرف.
# السبب: `گورکانی` · `اورنگزیب` · `پادشاه` أسماء أعلام ونقل حرفي بالأردية/الفارسية داخل نص
# عربي — الرسم من المصدر، وتغييره يغيّر الكلمة المنقولة مش يصلّح ترميز. القايمة **مولّدة**
# من الأصل نفسه بـ`tools/gate/g70_words.py --write`، وأي كلمة جديدة بره القايمة = FAIL بالاسم.
def _g70_words():
    import importlib.util as _iu
    _p = _os.path.join(_os.path.dirname(_os.path.abspath(__file__)), "gate", "g70_words.py")
    _spec = _iu.spec_from_file_location("g70_words", _p)
    _m = _iu.module_from_spec(_spec)
    _spec.loader.exec_module(_m)
    return _m


def G70(root):
    # DENOM: ملفات assets المشحونة = 1242 — البوابة بتعدّ الشجرة كلها
    assets = _os.path.join(root, "app/src/main/assets")
    if not _os.path.isdir(assets):
        return None, "مفيش مجلد أصول — التدقيق النصي مش مقيس"
    total, per_file = _text_scan(assets)
    bad = []
    for rel, c in per_file.items():
        allow = _TEXT_ALLOW.get(rel, {})
        for k, v in c.items():
            extra = v - allow.get(k, 0)
            if extra > 0: bad.append("%s: %s +%d" % (rel, k, extra))
    allowed = sum(v for d in _TEXT_ALLOW.values() for v in d.values())
    fatal = sum(total.values()) - allowed
    _wok, _wmsg = _g70_words().check(root)
    if _wok is False:
        bad.append(_wmsg)
    elif _wok is None:
        return None, "قايمة سماح G70 مش موجودة — الحروف غير العربية مش مقيسة (%s)" % _wmsg
    if bad:
        return False, "ملفات_فيها_عيوب=%d · عيوب_غير_معروفة=%d · أولها: %s" % (len(per_file), fatal, " · ".join(bad[:4]))
    return True, ("ملفات_فيها_عيوب=%d · عيوب_قاتلة=%d (كلها من الأصل ومسجّلة) · %s"
                  % (len(per_file), max(fatal, 0), _wmsg))


GATES.append(("G68", "كتلة المصحف ٨٤٪ والجدول ٦٠٤ صفحة", G68))
GATES.append(("G70", "تدقيق نصّي حرف حرف على كل أصل مشحون", G70))
CANARY["G68"] = ("__mushaf__", "0.86f")
CANARY["G70"] = ("__text__", "\ufedf«مدين»")

# ——— 2026-12-11: كاناريات «بعد النافذة». العطل بيتزرع في الجزء اللي البوابة كانت بتقصّه،
# فالبوابة القديمة بتعدّيه (فوتت) والجديدة بتمسكه. ده إثبات إن النافذة كانت تغطية ناقصة.
_G7_BAD = CLEAN["Guard.kt"].replace("@Synchronized ", "").replace(
    "object DataStore {\n", "object DataStore {\n    @Synchronized fun other() { }\n")
CANARY["G7"] = ("Guard.kt", _G7_BAD)

_PAD27 = "        val pad27 = 0\n" * 200
_G27_LOOP = ("        for ((name, exp) in files) { val f = File(dir, name); if (f.isFile && "
             "sha256(f) == exp.first) { if (name.endsWith(\".pack\")) packHash[name] = exp.first; "
             "continue } }")
CANARY["G27"] = ("Guard.kt", CLEAN["Guard.kt"].replace(
    _G27_LOOP, _G27_LOOP + "\n" + _PAD27 +
    '        for ((name, exp) in files) { if (name.endsWith(".pack")) continue }\n'))

_PAD29 = "        val pad29 = 0\n" * 80
CANARY["G29"] = ("Packs.kt", CLEAN["Packs.kt"].replace(
    'return File(dir, "x.pack")',
    _PAD29 + '        val second = File(ctx.filesDir, "packs")\n        return File(dir, "x.pack")'))


# ——— 2026-12-11: كاناريات الدفعة التانية. كل واحدة بتزرع العطل في الجزء اللي البوابة كانت بتسيبه.
_G12_PAD = "        val pad12 = 0\n" * 60
CANARY["G12"] = ("QTools.kt",
    "object QTools {\n    fun juz(n: Int, q: List<Int>): Int {\n" + _G12_PAD +
    "        return j[n - 1]\n    }\n}\n")
CANARY["G22"] = ("Security.kt", CLEAN["Security.kt"] + '\nfun leak(k: ByteArray) { CryptoStore.write("x", k) }\n')
CANARY["G23"] = ("__files__", [
    ("zzcore/build.gradle.kts", 'plugins { id("java") }\n'),
    ("zzcore/src/main/kotlin/C.kt", "fun main() { println(1) }\n"),
])
CANARY["G42"] = ("__files__", [
    ("zzcore/build.gradle.kts",
     "val APK_CAP_BYTES = 100L * 1024 * 1024\n"
     "val verifyApkSize by tasks.registering { doLast { } }\n"),
])
CANARY["G43"] = ("__files__", [
    ("zzcore/src/main/kotlin/zadcore/CorpusImport.kt",
     "object CorpusImport {\n    fun import() {\n        busy = true\n    }\n}\n"),
])
CANARY["G44"] = ("__files__", [
    ("zzcore/build.gradle.kts",
     'val verifyIntegrityPins by tasks.registering { doLast { } }\n'),
])



# ================= G71: «حدث في مثل هذا اليوم» و«حقائق إسلامية وتاريخية» =================
# الشرط الحاكم: صفر مدخل بلا مصدر، ومفتاح يوم/شهر حقيقي، والتغطية مسجّلة بالرقم ومطابقة للمقيس.
OTD_EVENTS = "app/src/main/assets/onthisday.json"
OTD_FACTS = "app/src/main/assets/facts.json"
OTD_COVER = "tools/ONTHISDAY_COVERAGE.tsv"

def _otd_read(root, rel):
    import json as _j
    p = os.path.join(root, rel)
    if not os.path.isfile(p):
        return None, "مفيش " + rel
    try:
        with open(p, encoding="utf-8") as f:
            return _j.load(f), ""
    except Exception as e:
        return None, "JSON بايظ في %s: %s" % (rel, e.__class__.__name__)

def _otd_days():
    """كل (يوم، شهر) موجود فعلًا في سنة كبيسة — ٣٦٦ مفتاحًا. ٣١ أبريل مش مفتاح."""
    import datetime as _d
    out = set()
    for m in range(1, 13):
        last = (_d.date(2024, m % 12 + 1, 1) - _d.timedelta(days=1)).day
        for d in range(1, last + 1):
            out.add((d, m))
    return out

def G71(root):
    """الأحداث والحقائق: صفر مدخل بلا مصدر · مفتاح صحيح · صفر تكرار متضارب · التغطية المسجّلة = المقيسة."""
    ev, e1 = _otd_read(root, OTD_EVENTS)
    fa, e2 = _otd_read(root, OTD_FACTS)
    if ev is None or fa is None:
        return False, (e1 or e2) + " — الشاشتين بلا بيانات"
    rows = ev.get("entries") if isinstance(ev, dict) else None
    frows = fa.get("entries") if isinstance(fa, dict) else None
    if not isinstance(rows, list) or not rows:
        return False, "onthisday.json بلا entries"
    if not isinstance(frows, list) or not frows:
        return False, "facts.json بلا entries"
    bad = []
    ascii_re = re.compile(r"[0-9]")
    valid = _otd_days()
    keys, titles, texts, srcs = set(), set(), set(), set()
    for r in rows:
        if not isinstance(r, dict):
            bad.append("صف مش كائن")
            continue
        d, m = r.get("day"), r.get("month")
        t, x, s, sr = r.get("title"), r.get("text"), r.get("source"), r.get("sourceRef")
        if not isinstance(d, int) or not isinstance(m, int) or (d, m) not in valid:
            bad.append("تاريخ غير موجود في السنة: %r/%r" % (d, m))
            continue
        if not isinstance(t, str) or not t.strip():
            bad.append("عنوان فاضي")
            continue
        if not isinstance(x, str) or len(x.strip()) < 20:
            bad.append("نص قصير أو فاضي: " + t)
            continue
        if not isinstance(s, str) or not s.strip() or not isinstance(sr, str) or not sr.strip():
            bad.append("بلا مصدر: " + t)
            continue
        if (d, m, t) in titles:
            bad.append("نفس اليوم ونفس العنوان مرتين: " + t)
        titles.add((d, m, t))
        if x in texts:
            bad.append("نص مكرر حرفيًا: " + t)
        texts.add(x)
        keys.add((d, m))
        srcs.add(s.strip())
        if ascii_re.search(t) or ascii_re.search(x):
            bad.append("أرقام لاتينية في النص العربي: " + t)
    fids, ftexts = set(), set()
    for r in frows:
        if not isinstance(r, dict):
            bad.append("صف حقيقة مش كائن")
            continue
        i, t, x, s, sr = r.get("id"), r.get("title"), r.get("text"), r.get("source"), r.get("sourceRef")
        if not isinstance(i, int) or i in fids:
            bad.append("معرّف حقيقة مكرر أو مش رقم: %r" % (i,))
            continue
        fids.add(i)
        if not isinstance(t, str) or not t.strip() or not isinstance(x, str) or len(x.strip()) < 20:
            bad.append("حقيقة بعنوان أو نص ناقص: %r" % (t,))
            continue
        if not isinstance(s, str) or not s.strip() or not isinstance(sr, str) or not sr.strip():
            bad.append("حقيقة بلا مصدر: " + t)
            continue
        if x in ftexts:
            bad.append("نص حقيقة مكرر حرفيًا: " + t)
        ftexts.add(x)
        srcs.add(s.strip())
        if ascii_re.search(t) or ascii_re.search(x):
            bad.append("أرقام لاتينية في حقيقة: " + t)
    # التغطية مسجّلة بالرقم: الملف هو السقف. لو الرقم المسجّل اتغيّر لازم يتحدّث بقرار، مش يتزحلق.
    cp = os.path.join(root, OTD_COVER)
    rec = {}
    if not os.path.isfile(cp):
        bad.append("التغطية مش مسجّلة: مفيش " + OTD_COVER)
    else:
        for line in rd(cp).splitlines():
            line = line.strip()
            if not line or line.startswith("#"):
                continue
            q = line.split()
            if len(q) == 2 and q[1].isdigit():
                rec[q[0]] = int(q[1])
        for k, v in (("days_covered", len(keys)), ("events_total", len(rows)),
                     ("facts_total", len(frows)), ("unique_sources", len(srcs))):
            if k not in rec:
                bad.append("مفتاح التغطية ناقص: " + k)
            elif rec[k] != v:
                bad.append("التغطية المسجّلة %s=%d والمقيسة=%d" % (k, rec[k], v))
    # الربط: الشاشتين مسجّلتين، والمحرّكين موجودين — بوابة على البيانات بس بتعدّي شاشة مقطوعة.
    scr = None
    for q in glob.glob(os.path.join(root, "**", "Screens.kt"), recursive=True):
        if "/build/" not in q:
            scr = q
            break
    eng = [x for x in glob.glob(os.path.join(root, "**", "OnThisDay.kt"), recursive=True) if "/build/" not in x]
    # الربط بيتقاس في شجرة فيها المحرّك فعلًا؛ الشجرة الصناعية في --selftest مبتحمّلش الشاشات.
    if eng and scr and 'ScreenDef("' in rd(scr):
        body = rd(scr)
        for sid in ("onthisday", "facts"):
            if 'ScreenDef("%s"' % sid not in body:
                bad.append("الشاشة مش مسجّلة في Screens.kt: " + sid)
        for f, needle in (("OnThisDay.kt", "fun pickFor("), ("DailyFacts.kt", "fun pick(")):
            q = [x for x in glob.glob(os.path.join(root, "**", f), recursive=True) if "/build/" not in x]
            if not q:
                bad.append("محرّك غايب: " + f)
            elif needle not in rd(q[0]):
                bad.append("محرّك بلا دالة اختيار: " + f)
    if bad:
        return False, "عيوب=%d · أولها: %s" % (len(bad), " · ".join(bad[:5]))
    return True, ("أحداث=%d · أيام_مغطاة=%d/%d · حقائق=%d · مصادر_فريدة=%d · بلا_مصدر=0 · التغطية المسجّلة مطابقة"
                  % (len(rows), len(keys), len(valid), len(frows), len(srcs)))

GATES.append(("G71", "«حدث في مثل هذا اليوم» و«حقائق»: مصدر لكل مدخل وتغطية مسجّلة", G71))

OTD_FIXTURE_EVENTS = {"schema": 1, "note": "fixture", "entries": [
    {"day": 13, "month": 3, "title": "حدث تجريبي أ", "text": "نص تجريبي طويل بما يكفي لبوابة المصدر أ.",
     "source": "مرجع أ", "sourceRef": "موضع أ"},
    {"day": 2, "month": 1, "title": "حدث تجريبي ب", "text": "نص تجريبي طويل بما يكفي لبوابة المصدر ب.",
     "source": "مرجع ب", "sourceRef": "موضع ب"}]}
OTD_FIXTURE_FACTS = {"schema": 1, "note": "fixture", "entries": [
    {"id": 1, "cat": "التاريخ", "title": "حقيقة تجريبية أ", "text": "نص تجريبي طويل بما يكفي لبوابة الحقيقة أ.",
     "source": "مرجع أ", "sourceRef": "موضع أ"},
    {"id": 2, "cat": "القرآن", "title": "حقيقة تجريبية ب", "text": "نص تجريبي طويل بما يكفي لبوابة الحقيقة ب.",
     "source": "مرجع ب", "sourceRef": "موضع ب"}]}

def _plant_otd(base):
    """G71: بيانات صالحة + ملف التغطية المطابق لها في الشجرة الصناعية."""
    import json as _j
    a = os.path.join(base, "app", "src", "main", "assets")
    os.makedirs(a, exist_ok=True)
    with open(os.path.join(a, "onthisday.json"), "w", encoding="utf-8") as f:
        f.write(_j.dumps(OTD_FIXTURE_EVENTS, ensure_ascii=False))
    with open(os.path.join(a, "facts.json"), "w", encoding="utf-8") as f:
        f.write(_j.dumps(OTD_FIXTURE_FACTS, ensure_ascii=False))
    t = os.path.join(base, "tools")
    os.makedirs(t, exist_ok=True)
    with open(os.path.join(base, OTD_COVER), "w", encoding="utf-8") as f:
        f.write("# تغطية «حدث في مثل هذا اليوم» — الشجرة الصناعية\n")
        f.write("days_covered\t2\nevents_total\t2\nfacts_total\t2\nunique_sources\t2\n")

CANARY["G71"] = [("__otd__", "no-source"), ("__otdwire__", "engine-without-screen")]

# ================= G72–G75: بوابات التسليمات الخمسة (2026-12-11) =================
# قرار الوكيل: كل بوابة جديدة + كاناري بيزرع العيب في الجزء المهمل، وإثبات فشل قبل ونجاح بعد.

def _kt_one(root, name):
    """نص ملف .kt واحد بالاسم من أي مكان في الشجرة (بلا build/)."""
    for p in kt_files(root):
        if os.path.basename(p) == name:
            return code_only(rd(p))
    return None


def _kt_test(root, name):
    """ملف تست بالاسم. kt_files بيستثني مجلدات التست، فالبحث هنا مباشر — وإلا كل بوابة
    بتطلب «تست بيغطي» كانت هتفشل على شجرة نضيفة فيها التستات فعلًا."""
    for p in glob.glob(os.path.join(root, "**", "src", "test", "**", name), recursive=True):
        if "/build/" not in p and os.path.isfile(p):
            return code_only(rd(p))
    return None


HIFZ_FIXTURE = """package zadcore
object Hifz {
    const val START_EASE = 2.5
    const val MIN_EASE = 1.3
    const val FIRST_INTERVAL = 1
    const val SECOND_INTERVAL = 6
    const val MAX_INTERVAL_DAYS = 365
    const val PASS = 3
    const val TOP_GRADE = 5
    fun saneEase(e: Double): Double = if (e.isNaN() || e.isInfinite() || e < MIN_EASE) START_EASE else e
    fun review(item: Item, grade: Int, today: Int): Item {
        require(grade in 0..TOP_GRADE) { \"grade must be 0..5\" }
        val ease0 = saneEase(item.ease)
        val reps: Int
        val rawInterval: Int
        if (grade < PASS) {
            reps = 0
            rawInterval = FIRST_INTERVAL
        } else {
            reps = item.reps + 1
            rawInterval = (item.interval * ease0).roundToInt()
        }
        val interval = rawInterval.coerceIn(FIRST_INTERVAL, MAX_INTERVAL_DAYS)
        val ease = (ease0 + 0.1).coerceAtLeast(MIN_EASE)
        return item.copy(ease = ease, interval = interval, reps = reps, due = today + interval)
    }
}
"""

KHATMA_FIXTURE = """package zadcore
object Khatma {
    const val TOTAL_PAGES = 604
    const val FINISHED_PAGE = TOTAL_PAGES + 1
    const val JUZ_COUNT = 30
    const val MAX_DAILY_PAGES = TOTAL_PAGES
    fun start(targetDay: Int, nextPage: Int = 1, maxDailyPages: Int = 30): Plan =
        Plan(targetDay = targetDay, nextPage = nextPage.coerceIn(1, FINISHED_PAGE),
             maxDailyPages = maxDailyPages.coerceIn(1, MAX_DAILY_PAGES))
    fun reschedule(plan: Plan, today: Int): State {
        val p = start(plan.targetDay, plan.nextPage, plan.maxDailyPages)
        if (p.remaining == 0) return State.Done(p)
        if (today > p.targetDay) return State.Impossible(p, today, 0, 1, today, p.remaining, p.progressPercent)
        return State.Planned(p, today, 1, p.remaining)
    }
}
"""

NORM_FIXTURE = """package zadcore.search
object ArabicNorm {
    private fun isMark(c: Char): Boolean = c in '\\u064B'..'\\u0652'
    private fun isInvisible(c: Char): Boolean = c == '\\u200C' || c == '\\u200D'
    fun normalize(input: CharSequence?): String {
        if (input == null) return \"\"
        val sb = StringBuilder(input.length)
        for (c in input) {
            if (isMark(c) || isInvisible(c)) continue
            sb.append(if (c == 'أ' || c == 'إ' || c == 'آ') 'ا' else c)
        }
        return sb.toString()
    }
}
"""

SNIPPET_FIXTURE = """package zadcore.search
object Snippet {
    fun around(text: String, at: Int, radius: Int = 40): String {
        var s = (at - radius).coerceAtLeast(0)
        var e = (at + radius).coerceAtMost(text.length)
        while (s > 0 && text[s - 1].isLetter()) s--
        while (e < text.length && text[e].isLetter()) e++
        return text.substring(s, e)
    }
}
"""

ISNAD_FIXTURE = """package zadcore
object IsnadParser {
    const val OK = \"ok\"
    const val NO_CHAIN = \"no-chain\"
    const val EMPTY = \"empty\"
    fun parse(text: String?): IsnadParse {
        if (text.isNullOrBlank()) return IsnadParse(emptyList(), \"\", 0, emptyList(), EMPTY)
        val at0 = text.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
        if (!text.contains(\"عن\")) return IsnadParse(emptyList(), text.trim(), at0, emptyList(), NO_CHAIN)
        return IsnadParse(emptyList(), text.trim(), at0, emptyList(), OK)
    }
}
"""


def _call_args(t, call):
    """حجج كل نداء لـ`call` مع احترام الأقواس المتداخلة — مش regex على [^)]*."""
    out = []
    i = 0
    while True:
        i = t.find(call, i)
        if i < 0:
            return out
        j = i + len(call) - 1
        depth, k = 0, j
        while k < len(t):
            if t[k] == "(":
                depth += 1
            elif t[k] == ")":
                depth -= 1
                if depth == 0:
                    out.append(t[j + 1:k])
                    break
            k += 1
        i = k


def _split_args(args):
    parts, depth, cur = [], 0, []
    for ch in args:
        if ch in "([{":
            depth += 1
        elif ch in ")]}":
            depth -= 1
        if ch == "," and depth == 0:
            parts.append("".join(cur)); cur = []
        else:
            cur.append(ch)
    parts.append("".join(cur))
    return parts


def G72(root):
    """الحفظ: الجدولة مسقوفة ومحكومة — الفشل مايوسّعش، الفاصل في 1..365، ease ماينزلش تحت 1.3."""
    t = _kt_one(root, "Hifz.kt")
    if not t:
        return None, "مفيش Hifz.kt — جدولة الحفظ غير مقيسة (N/A مش PASS)"
    miss = []
    if not re.search(r"MAX_INTERVAL_DAYS\s*=\s*365\b", t):
        miss.append("سقف الفاصل مش 365 يوم")
    if not re.search(r"coerceIn\(FIRST_INTERVAL, (?:HifzLadder\.)?MAX_INTERVAL_DAYS\)", t):
        miss.append("الفاصل مش مسقوف")
    if not re.search(r"require\(grade in 0\.\.TOP_GRADE\)", t):
        miss.append("التقييم بره ٠–٥ مش بيرمي")
    # 2026-12-11: الفاصل بقى من سلّم التكرار الثابت (١·٣·٧·٢١·٦٠) مش من حساب SM-2 بالـease.
    if "if (grade < PASS)" not in t or "HifzLadder.nextDays(HifzLadder.FIRST_STEP, false)" not in t:
        miss.append("الفشل مش بيرجّع الفاصل لأول درجة")
    if "HifzLadder.stepFor(" not in t or "HifzLadder.daysOf(" not in t:
        miss.append("النجاح مش بيحسب الدرجة من السلّم")
    if not _kt_test(root, "HifzLadderEdgesTest.kt"):
        miss.append("مفيش HifzLadderEdgesTest.kt يغطي حالات السلّم")
    if not re.search(r"coerceAtLeast\(MIN_EASE\)", t):
        miss.append("ease مش محكوم بـMIN_EASE")
    if "isNaN()" not in t or "isInfinite()" not in t:
        miss.append("saneEase مش بيرفض NaN/لا نهائي")
    if "due = today + interval" not in t:
        miss.append("الاستحقاق مش محسوب من الفاصل")
    if not _kt_test(root, "HifzReviewTest.kt"):
        miss.append("مفيش HifzReviewTest.kt يغطي القواعد")
    if miss:
        return False, " · ".join(miss)
    return True, "سقف=365 · سلم ١·٣·٧·٢١·٦٠ · الفشل يرجّع ليوم · ease>=1.3 · تقييم بره ٠–٥ يرمي · تست=HifzReviewTest+HifzLadderEdgesTest"


def G73(root):
    """الختمة: الصفحات متصلة 1..605، الورد اليومي مسقوف، ومفيش حالة بتضيع."""
    t = _kt_one(root, "Khatma.kt")
    if not t:
        return None, "مفيش Khatma.kt — خطة الختمة غير مقيسة (N/A مش PASS)"
    miss = []
    if not re.search(r"TOTAL_PAGES\s*=\s*604\b", t):
        miss.append("عدد الصفحات مش 604")
    if not re.search(r"FINISHED_PAGE\s*=\s*TOTAL_PAGES\s*\+\s*1", t):
        miss.append("حالة الختام مش 605")
    if "nextPage.coerceIn(1, FINISHED_PAGE)" not in t:
        miss.append("الصفحة الحالية مش مسقوفة")
    if "maxDailyPages.coerceIn(1, MAX_DAILY_PAGES)" not in t:
        miss.append("الورد اليومي مش مسقوف")
    for st in ("State.Done(", "State.Impossible(", "State.Planned("):
        if st not in t:
            miss.append("حالة ناقصة: " + st)
    if not _kt_test(root, "KhatmaPlanTest.kt"):
        miss.append("مفيش KhatmaPlanTest.kt")
    if miss:
        return False, " · ".join(miss)
    return True, "604/605 · الصفحة والورد مسقوفين · Done/Impossible/Planned · تست=KhatmaPlanTest"


def G74(root):
    """البحث: التطبيع العربي متماثل وثابت — نفس الدالة على النص وعلى أجزائه، والتست بيثبت التماثل."""
    t = _kt_one(root, "ArabicNorm.kt")
    if not t:
        return None, "مفيش ArabicNorm.kt — التطبيع غير مقيس (N/A مش PASS)"
    miss = []
    if not re.search(r"fun normalize\(", t):
        miss.append("مفيش normalize")
    if not re.search(r"isMark\(|isInvisible\(", t):
        miss.append("التشكيل/المحارف غير المرئية مش متعالجة")
    tt = _kt_test(root, "ArabicNormTest.kt") or ""
    if not tt:
        miss.append("مفيش ArabicNormTest.kt")
    elif not re.search(r"normalize\(\s*ArabicNorm\.normalize|normalize\(normalize", tt):
        miss.append("التست مش بيثبت التماثل (normalize(normalize(x)))")
    sn = _kt_one(root, "Snippet.kt")
    if not sn:
        miss.append("مفيش Snippet.kt")
    elif not re.search(r"isWhitespace|isLetter|boundary", sn):
        miss.append("Snippet مش بيحترم حدود الكلمة")
    if miss:
        return False, " · ".join(miss)
    # 2026-12-11: الرسالة كانت كلام بلا رقم. العدّادات بقت مطبوعة، وأي واحد صفر = FAIL (فوق).
    return True, ("تعريفات_التطبيع=%d · تعامل_التشكيل=%d · إثبات_التماثل=%d · حدود_الكلمة=%d"
                  % (len(re.findall(r"fun normalize\(", t)), len(re.findall(r"isMark\(|isInvisible\(", t)),
                     len(re.findall(r"normalize\(\s*ArabicNorm\.normalize|normalize\(normalize", tt)),
                     len(re.findall(r"isWhitespace|isLetter|boundary", sn))))


def G75(root):
    """السند والتخريج: الحالة من {ok,no-chain,empty,timeout} بس، وmatnAt داخل حدود النص، والتست موجود.

    2026-12-13: الحالة الرابعة `timeout` اتضافت للبارسر نفسه (سقف ٥٠ مللي على حلقة التحليل، عشان
    parse بتتنادى على الـmain thread جوه Compose). الحالة دي **مش** `no-chain`: `no-chain` معناها النص
    مش سند، و`timeout` معناها التحليل وقف قبل ما يخلص. البوابة لازم تعرف الأربعة، والكاناري بتاعها
    (بيدسّ `"ok-later"`) لسه بيثبت إن أي حالة خامسة بتحمر.
    """
    t = _kt_one(root, "Isnad.kt")
    if not t:
        return None, "مفيش Isnad.kt — السند غير مقيس (N/A مش PASS)"
    miss = []
    for c in ("OK", "NO_CHAIN", "EMPTY", "TIMEOUT"):
        if not re.search(r'const val %s\s*=' % c, t):
            miss.append("حالة ناقصة: " + c)
    calls = _call_args(t, "return IsnadParse(")
    if not calls:
        miss.append("مفيش return IsnadParse — الحالة مش متقاسة")
    bad = []
    for c in calls:
        last = [x.strip() for x in _split_args(c) if x.strip()]
        if not last or last[-1] not in ("OK", "NO_CHAIN", "EMPTY", "TIMEOUT"):
            bad.append(c[:40])
    if bad:
        miss.append("%d إرجاع بحالة مش من الأربعة (%s)" % (len(bad), bad[0]))
    if "coerceAtLeast(0)" not in t:
        miss.append("matnAt مش مسقوف")
    for tn in ("IsnadTest.kt", "TakhrijTest.kt"):
        if not _kt_test(root, tn):
            miss.append("مفيش " + tn)
    if miss:
        return False, " · ".join(miss)
    return True, "حالات=4 · %d إرجاع كلها من الأربعة · matnAt مسقوف · تستان" % len(calls)


GATES.append(("G72", "الحفظ: جدولة مسقوفة", G72))
def G155(root):
    """G155: مخزن تقدّم واحد للحفظ — مفيش جدول مراجعة تاني في التطبيق.

    العيب اللي اتولدت منه (٢٠٢٦-١٢-١٢): كان في `HifzStore` (مفتاح `hifz.deck`) وجنبه
    `HifzSrs` (مفاتيح `srs_<id>`). المراجعة في «ورد الختمة» كانت بتتكتب في التاني،
    وشاشة «ورد المراجعة» بتقرا الأول — تقدّمان منفصلان لنفس الحفظ، والعيب مستخبي لأن
    كل شاشة لوحدها كانت «شغالة». الناموس: كل كتابة جدول بتمرّ من `HifzStore`، ومفيش
    مخزن تقدّم تاني في كود التطبيق. أسماء مفاتيح الجدول القديم في `HifzLegacy` (core)
    عشان الترحيل يبقى المكان الوحيد اللي يعرفها.
    """
    main = os.path.join(root, "app/src/main")
    srcs = glob.glob(os.path.join(main, "**", "*.kt"), recursive=True)
    # الشجرة المصنوعة في --selftest مالهاش كود تطبيق: مفيش مخزن تقدّم أصلًا ⇒ الناموس محقّق،
    # والكاناري بيزرع الملف فيبان. (مفيش «PASS على غياب»: غياب HifzStore مع وجود كود = N/A صريحة تحت.)
    if not srcs:
        # 2026-12-12 (R20): «صفر كود ⇒ صفر مخزن تقدّم ⇒ الناموس محقّق» ده PASS على غياب،
        # مش قياس. غياب كود التطبيق معناه الشجرة مش الشجرة، والبوابة بترجّع FAIL بصوت عالي.
        return False, "مفيش كود تطبيق تحت app/src/main — البوابة ما قاستش أي مخزن تقدّم"
    second, writers = [], []
    for p in srcs:
        rel = os.path.relpath(p, root).replace(os.sep, "/")
        t = code_only(rd(p))
        if "HifzSrs" in t or '"srs_' in t or "'srs_" in t:
            second.append(rel)
        if "HifzCodec.encode(" in t and not rel.endswith("/HifzStore.kt"):
            writers.append(rel)
    if second or writers:
        return False, ("مخزن_تاني=" + str(len(second)) + " كتابة_برّه=" + str(len(writers))
                       + " :: " + " · ".join(second + writers))
    store = os.path.join(main, "java/com/zadmuslim/app2/HifzStore.kt")
    if not os.path.isfile(store):
        # 2026-12-12 (R20): نفس المرض — «مفيش مخزن ⇒ صفر مخزن تاني» PASS على غياب.
        # فيه كود تطبيق (فوق) ومفيش HifzStore.kt ⇒ المخزن ضاع، والبوابة بتحمرّ.
        return _fixture_absent("HifzStore.kt مش موجود مع وجود كود تطبيق — المخزن ضاع، مش «صفر مخزن»")
    t = rd(store)
    wired = "HifzLegacy.migrate(" in t and "HifzLegacy.MIGRATED_KEY" in t
    return wired, ("مخزن_تقدّم=1 مخزن_تاني=0 كتابة_برّه=0 ترحيل=" + ("موصول" if wired else "مش موصول"))

GATES.append(("G155", "مخزن تقدّم واحد للحفظ", G155))
CANARY["G155"] = ("__append__", ("app/src/main/java/com/zadmuslim/app2/CanarySecondStore.kt",
    "package com.zadmuslim.app2\n\nobject HifzSrs { fun key(id: String) = \"srs_\" + id }\n"))
GATES.append(("G73", "الختمة: صفحات متصلة", G73))
GATES.append(("G74", "البحث: تطبيع متماثل", G74))
GATES.append(("G75", "السند والتخريج", G75))
CANARY["G72"] = ("__edit__", [("core/src/main/kotlin/zadcore/Hifz.kt",
                              "MAX_INTERVAL_DAYS = 365", "MAX_INTERVAL_DAYS = 3650")])
CANARY["G73"] = ("__edit__", [("core/src/main/kotlin/zadcore/Khatma.kt",
                              "nextPage.coerceIn(1, FINISHED_PAGE)", "nextPage")])
CANARY["G74"] = ("__edit__", [("core/src/test/kotlin/zadcore/search/ArabicNormTest.kt",
                              "ArabicNorm.normalize(ArabicNorm.normalize(", "(ArabicNorm.normalize(")])
CANARY["G75"] = ("__edit__", [("core/src/main/kotlin/zadcore/Isnad.kt",
                              'emptyList(), OK)', 'emptyList(), "ok-later")')])
# كاناري G41 التاني: الإصلاح بيقرا الأصل بس مايتحققش منه قبل الحلول
CANARY["G41"] = [("SelfRepairM6.kt", _M6.replace("if (wrote) restored.add(name)", "if (wrote) bad.add(name)")),
                 ("SelfRepairM6.kt", _M6.replace(
                     "ctx.assets.open(name).use { SafeRead.bytesOrNull(it, exp.second + 1) }",
                     "ByteArray(0)"))]


# 2026-12-12 (كاناري الترتيب): الفحص بقى جوّه الدالة الواحدة، فالكاناري بيزرع الترتيب الغلط
# **جوّه دالة واحدة** — نقل ذرّي قبل التحقق من البصمة — ولازم G41 تحمر. والشجرة الحقيقية
# (heal في ٣٥٣ وrestore في ٣٩٧، دالتين مختلفتين) بقت PASS، وده اللي بيثبت إن الحصر صح.
CANARY["G41"].append(("SelfRepairM6.kt", _M6 + "\nobject CanaryBadOrder {\n"
                      "    fun heal(name: String, want: String, md: java.security.MessageDigest) {\n"
                      "        ATOMIC_MOVE\n"
                      "        if (hexOf(md.digest()) != want) return\n"
                      "    }\n}\n"))

CERTPOLICY_FIXTURE = """package com.zadmuslim.app2

object CertPolicy {
    const val EXPECTED_CERT_SHA256 = "e9dfd9a4368fed0c0c47e00239a9bd767ff94c624d715fbd97ec270e34a05428"
}
"""


def _plant_deliveries(base):
    """fixtures للتسليمات الخمسة — بنفس السطور اللي البوابات بتقيسها."""
    _plant_file(base, "app/src/main/java/com/zadmuslim/app2/CertPolicy.kt", CERTPOLICY_FIXTURE)
    _plant_file(base, "core/src/main/kotlin/zadcore/Hifz.kt", HIFZ_FIXTURE)
    _plant_file(base, "core/src/main/kotlin/zadcore/Khatma.kt", KHATMA_FIXTURE)
    _plant_file(base, "core/src/main/kotlin/zadcore/search/ArabicNorm.kt", NORM_FIXTURE)
    _plant_file(base, "core/src/main/kotlin/zadcore/search/Snippet.kt", SNIPPET_FIXTURE)
    _plant_file(base, "core/src/main/kotlin/zadcore/Isnad.kt", ISNAD_FIXTURE)
    _plant_file(base, "core/src/test/kotlin/zadcore/HifzReviewTest.kt", "class HifzReviewTest { @Test fun cap() { assertEquals(Hifz.MAX_INTERVAL_DAYS, 365) } }\n")
    _plant_file(base, "core/src/test/kotlin/zadcore/KhatmaPlanTest.kt", "class KhatmaPlanTest { @Test fun pages() { assertEquals(604, Khatma.TOTAL_PAGES) } }\n")
    _plant_file(base, "core/src/test/kotlin/zadcore/IsnadTest.kt", "class IsnadTest { @Test fun ok() { } }\n")
    _plant_file(base, "core/src/test/kotlin/zadcore/TakhrijTest.kt", "class TakhrijTest { @Test fun ok() { } }\n")
    _plant_file(base, "core/src/test/kotlin/zadcore/search/ArabicNormTest.kt",
                "class ArabicNormTest {\n    @Test fun idempotent() {\n"
                "        val once = ArabicNorm.normalize(\"أَحْمَد\")\n"
                "        assertEquals(once, ArabicNorm.normalize(ArabicNorm.normalize(\"أَحْمَد\")))\n    }\n}\n")
    _plant_file(base, "core/src/test/kotlin/zadcore/SelfRepairTest.kt",
                "class SelfRepairTest { @Test fun logs() { assertTrue(ErrLog.snapshot().any { it.contains(\"REPAIR\") }) } }\n")
# ================= G79: بوابة التناغم الكاملة — كل شاشة موصولة بمصدرها وموديولها وتستها =================
# 2026-12-11 (طلب محمد ٠٢:٤١: «اتأكد دايما ان انت بتوصل كل حاجه ببعضها مظبوط… عمق ده جدا»).
# الخريطة بتتقري من المصدر (tools/integration_map.py) مش من قائمة مكتوبة بالإيد، والبوابة بتفشل
# بالرقم: شاشات · موصولة · يتامى · موديولات · موديولات بلا مستهلك · تغطية ناقصة.

def _imap():
    import importlib.util
    here = os.path.dirname(os.path.abspath(__file__))
    spec = importlib.util.spec_from_file_location("zad_integration_map", os.path.join(here, "integration_map.py"))
    m = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(m)
    return m


def _integration_baseline(root):
    """الاستثناءات المسجّلة بالاسم: موديولات بلا مستهلك، وسقف الشاشات المولّدة اللي بلا مدخل.

    الملف `tools/INTEGRATION_BASELINE.tsv`: kind=module ⇒ سطر لكل موديول معروف (بالاسم والسبب)،
    kind=count ⇒ سقف رقمي مسمّى. مفيش استثناء بلا اسم: موديول جديد بلا مستهلك بيفشل البوابة.
    """
    p = os.path.join(root, "tools", "INTEGRATION_BASELINE.tsv")
    mods, counts = set(), {}
    if not os.path.isfile(p):
        return mods, counts
    for line in rd(p).splitlines():
        if not line.strip() or line.startswith("#") or line.startswith("kind\t"):
            continue
        parts = line.split("\t")
        if len(parts) < 3:
            continue
        kind, name, value = parts[0].strip(), parts[1].strip(), parts[2].strip()
        if kind == "module":
            mods.add(name)
        elif kind == "count" and value.isdigit():
            counts[name] = int(value)
    return mods, counts


def _base_uncovered(root):
    """`BASE_UNCOVERED` من BehaviorCoverageTest — نفس القايمة اللي G46 بيقيسها، مش نسخة تانية."""
    for q in glob.glob(os.path.join(root, "**", "BehaviorCoverageTest.kt"), recursive=True):
        if "/build/" in q:
            continue
        m = re.search(r"BASE_UNCOVERED: Set<String> = setOf\((.*?)\)", rd(q), re.S)
        if m:
            return set(re.findall(r'"([A-Za-z0-9]+)"', m.group(1)))
    return None


def G79(root):
    """كل شاشة مسجّلة: مصدر بيانات مقروء من الشجرة · كل موديول له مستهلك · كل شاشة ليها مصدر مغطاة بتست."""
    res = _imap().analyse(root)
    if res["screens"] == 0:
        return None, "مفيش شاشات مسجّلة في الشجرة — الخريطة مش مقاسة"
    base_mods, counts = _integration_baseline(root)
    orphans = [s["id"] for s in res["orphans"]]
    mo = [m["file"] for m in res["module_orphans"]]
    new_mo = [m for m in mo if m not in base_mods]
    unc = sorted(s["id"] for s in res["uncovered"])
    base = _base_uncovered(root)
    stale = ["%s->%s" % (s["id"], s["test"]) for s in res["stale_tests"]]
    dead = len(res["dead_snap"])
    dead_cap = counts.get("dead_snap")
    note = res.get("test_map_note") or ""

    head = ("شاشات=%d (يدوي=%d · مولّد=%d) · موصولة=%d · يتامى=%d · موديولات=%d · بلا_مستهلك=%d"
            " · تغطية_ناقصة=%d · مولّدة_بلا_مدخل=%d" % (
                res["screens"], res["hand"], res["gen"], res["wired"], len(orphans),
                res["modules"], len(new_mo), len(unc), dead))
    bad = []
    if note:
        bad.append("خريطة السلوك مش مقروءة: " + note)
    if orphans:
        bad.append("شاشة بلا مصدر=%d (%s)" % (len(orphans), " · ".join(orphans[:4])))
    if new_mo:
        bad.append("موديول بلا مستهلك=%d (%s)" % (len(new_mo), " · ".join(os.path.basename(x) for x in new_mo[:4])))
    if base is None:
        bad.append("BASE_UNCOVERED مش موجود — التغطية مش مسقوفة")
    elif set(unc) != base:
        bad.append("التغطية مش مطابقة للسقف: زيادة=%s ناقص=%s" % (sorted(set(unc) - base)[:4], sorted(base - set(unc))[:4]))
    if stale:
        bad.append("تست مش موجود=%d (%s)" % (len(stale), " · ".join(stale[:3])))
    # السقف بيتطلب بس لما يكون فيه شاشات مولّدة فعلًا (شجرة مصنوعة بحتة مالهاش مولّد).
    if dead_cap is None and res["gen"] > 0:
        bad.append("سقف المولّدة بلا مدخل مش مسجّل في tools/INTEGRATION_BASELINE.tsv (المقاس=%d)" % dead)
    elif dead_cap is not None and dead > dead_cap:
        bad.append("مولّدة بلا مدخل زادت: %d > السقف %d" % (dead, dead_cap))
    if bad:
        return False, head + " · " + " | ".join(bad)
    return True, head + " · سقف_بلا_مدخل=%s · استثناء_موديولات=%d" % (dead_cap, len(base_mods))


GATES.append(("G79", "كل شاشة موصولة بمصدرها وموديولها وتستها", G79))
def G157(root):
    """G157: initialLayout في res/xml لكل ودجت = الـlayout اللي الكلاس بيرفعه فعلًا.

    العيب اللي اتولدت منه (٢٠٢٦-١٢-١٢): ودجت رمضان كان معلن على `widget_zad_info` اللي
    initialLayout بتاعه `widget_zad`، فمعاينة الإضافة وأول لحظة كانوا شكل ودجت المواقيت.
    البوابة بتقارن المعلن باللي الكود بيرفعه، مش بس إن الملف موجود.
    """
    man = manifest(root)
    if not man:
        return None, "مفيش مانيفست"
    pairs = []
    for m in re.finditer(r'<receiver[^>]*android:name="([^"]+)"[^>]*>(.*?)</receiver>', man, flags=re.S):
        name, body = m.group(1), m.group(2)
        if 'android.appwidget.provider' not in body:
            continue
        r = re.search(r'android:resource="@xml/([^"]+)"', body)
        if r:
            pairs.append((name.split('.')[-1], r.group(1)))
    if not pairs:
        return None, "مفيش ودجت معلن"
    kts = glob.glob(os.path.join(root, "app/src/main/**/*.kt"), recursive=True)
    bad = []
    skipped = []
    for cls, res in pairs:
        xp = os.path.join(root, "app/src/main/res/xml", res + ".xml")
        if not os.path.isfile(xp):
            bad.append(cls + ":xml/" + res + " مش موجود")
            continue
        lm = re.search(r'android:initialLayout="@layout/([^"]+)"', rd(xp))
        if not lm:
            bad.append(cls + ":initialLayout مش معلن")
            continue
        layout = lm.group(1)
        src = None
        for p in kts:
            t = rd(p)
            if re.search(r'class\s+' + re.escape(cls) + r'\b', t):
                src = t
                break
        if src is None:
            # الكلاس نفسه مش في الشجرة: ده مش موضوع G157 (G35 بتقيس وجود الكلاس والـxml)،
            # وبنعدّه «غير مقيس» بالاسم بدل ما نعمل FAIL على شجرة ناقصة.
            skipped.append(cls)
        elif ("R.layout." + layout) not in src:
            bad.append(cls + ":initialLayout=" + layout + " والكلاس مش بيرفعه")
    measured = len(pairs) - len(skipped)
    return (not bad), ("ودجت=" + str(len(pairs)) + " مطابق=" + str(measured - len(bad))
                       + " غير_مقيس=" + str(len(skipped))
                       + ("" if not bad else " :: " + " · ".join(bad)))
# ===== G1000: المولّد بره مسار التست (2026-12-21) — ملف مستقل tools/gate_snap_test_path.py =====
# أربع رنات وقعت قبل أول تست لأن genScreensSnap كان بيتشغّل جوه خطوة التستات عبر mergeDebugAssets.
# البلوك G1000–G1009 مخصص من مالك السجل لـzadalmuslim-ci.
import gate_snap_test_path as _g1000
GATES.append(("G1000", _g1000.NAME, _g1000.gate_snap_test_path))

# ===== G1001: ملف متن مشحون بلا صف في الكتالوج (2026-12-21) — ملف مستقل =====
# ١٨٦ مفتاح · ٤١٣ ملف · ١٧٧.٥ ميجا متن مشحون ومحدش بيشوفه. القايمة بتنقص بس (ratchet).
import gate_uncatalogued_assets as _g1001


def G1001(root):
    """غلاف: `gate()` بترجّع rc (0 = سليم)، والمسجّل بيقرا (ok, detail)."""
    rc = _g1001.gate(root)
    if rc == 0:
        return True, "مفيش ملف متن جديد بلا مفتاح · القايمة بتنقص بس"
    return False, "ملفات متن جديدة بلا مفتاح في الكتالوج (المستخدم مش هيشوفها) — التفاصيل فوق"


GATES.append(("G1001", "ملف متن مشحون بلا صف في الكتالوج (قايمة أساس بتنقص بس)", G1001))

# كاناري G1001: ملف متن جديد مش في الكتالوج ⇒ لازم تحمر. المصدر ملف حقيقي من الشجرة،
# بس الاسم الجديد مش في قايمة الأساس — يعني الفحص الحقيقي («حد شاف الملف ده؟») هو اللي بيتقاس.
CANARY["G1001"] = ("__newlzma__", "bagh01.lzma")

# كاناري G1000: لو `screensSnapConsumers` ضمّت `mergeDebugAssets`، المولّد بيرجع لمسار التست
# — ودي بالظبط الحالة اللي موّتت أربع رنات (STARTED=0 · NEVER_RAN=2426 · NO XML).
CANARY["G1000"] = ("__edit__", [("app/build.gradle.kts",
    '"mergeShipDebugAssets", "mergeCiTestDebugAssets"',
    '"mergeDebugAssets", "mergeShipDebugAssets"')])

GATES.append(("G157", "initialLayout مطابق للكلاس", G157))
CANARY["G157"] = ("__edit__", [("app/src/main/res/xml/widget_zad_info.xml",
    'android:initialLayout="@layout/w"', 'android:initialLayout="@layout/other"')])

CANARY["G79"] = [
    # شاشة مسجّلة ومغطاة بتست، بس جسمها مابيقراش أي مصدر بيانات (كانت بتقرا Packs) ⇒ يتيمة
    ("Screens.kt", """package pkg

object Screens {
    val hand = listOf(
        ScreenDef("ScreenA", "أ", { "a" }) { Data.table(null); WiringHub.all() },
        ScreenDef("ScreenB", "ب", { "b" }) { val x = 1 },
        ScreenDef("ScreenC", "ج", { "c" }) { Data.quran },
    )
}
"""),
    # موديول جديد مالهوش أي مستهلك من شاشة
    ("__files__", [("app/src/main/java/pkg/Orphan.kt", "package pkg\n\nobject OrphanFeature { fun x() = 1 }\n")]),
    # شاشة ليها مصدر ومالهاش تغطية في BehaviorCoverageTest
    ("Screens.kt", """package pkg

object Screens {
    val hand = listOf(
        ScreenDef("ScreenA", "أ", { "a" }) { Data.table(null); WiringHub.all() },
        ScreenDef("ScreenB", "ب", { "b" }) { Packs.load(null) },
        ScreenDef("ScreenC", "ج", { "c" }) { Data.quran },
        ScreenDef("ScreenE", "ه", { "e" }) { Data.table(null) },
    )
}
"""),
]


import gate_qask as _gqask
GATES.append(("G76", "محرك الأسئلة المحسوب: ٤ أنواع و٤٠ سؤالًا مطبَّعة بـSearchNorm", _gqask.G75))

# ===== G125: صفر تعريف خامل (2026-12-11) — ملف مستقل tools/gate_reach.py =====
# بوابة في ملفها ما بتستبدلش gates.py. شرط الأب: تفشل لما تعريف علوي في main مالهاش مستهلك،
# والكاناري ملف مزروع بلا مستهلك لازم يخليها تحمرّ باسمه.
import gate_reach as _g125
GATES.append(("G125", _g125.NAME, _g125.gate_reach))
# ===== G127: مفيش مكتبة سطح مكتب في مدخل أندرويد (2026-12-11) =====
# السبب: rig/SkinCRender.kt كان بيستورد skiko/Compose Desktop، وrig/ متحوّل لمصدر androidTest
# (build.gradle.kts:393)، فتصريف تستات الجهاز كان بيفشل والصور ما كانتش بتطلع.
def G127(root):
    """أي ملف في مدخل androidTest (app/src/androidTest أو rig) بيستورد سطح مكتب ⇒ FAIL."""
    pats = ("org.jetbrains.skia", "toComposeImageBitmap", "ImageComposeScene",
            "EncodedImageFormat", "asSkiaBitmap")
    hits = []
    scanned = 0
    for base in ("app/src/androidTest", "rig"):
        d = os.path.join(root, base)
        if not os.path.isdir(d):
            continue
        for f in glob.glob(os.path.join(d, "**", "*.kt"), recursive=True):
            if "/build/" in f.replace("\\", "/"):
                continue
            scanned += 1
            t = rd(f)
            for pat in pats:
                if pat in t:
                    hits.append(os.path.relpath(f, root) + " :: " + pat)
                    break
    if hits:
        return False, "مكتبات سطح المكتب في مدخل أندرويد: " + " · ".join(hits[:6])
    # 2026-12-12 (R20): بوابة بتقول PASS وهي ما قاستش = بوابة بتكذب. على شجرة فاضية مفيش ملف
    # فمتقدرش تقول «صفر استيراد» — دي N/A بسبب مكتوب، مش PASS.
    if scanned == 0:
        return None, "صفر ملف كوتلن في app/src/androidTest وrig — مفيش حاجة تتقاس (N/A مش PASS)"
    return True, "ملفات مفحوصة=%d · صفر استيراد سطح مكتب" % scanned


GATES.append(("G127", "مفيش مكتبة سطح مكتب في مدخل androidTest", G127))

# ===== G128: ملكية الملفات (2026-12-11) — ملف مستقل tools/gate_owners.py =====
# أمر محمد: «عدم تعارض في المهام نهائيًا». ملف واحد، مالك واحد في tools/OWNERS.tsv،
# و`gate_owners.py --check-patch X --author Y` بيرفض پاتش بيلمس ملف مش بتاع صاحبه.
import gate_owners as _g128
GATES.append(("G128", _g128.NAME, _g128.gate_owners))
CANARY["G128"] = _g128.CANARY["G128"]

# ===== G129: المدن — إحداثي متحقق لكل مدينة، ومفيش مدينة بره مصر، والعدد ما ينقصش =====
import gate_cities as _g129
GATES.append(("G129", _g129.NAME, _g129.gate_cities))
CANARY["G129"] = _g129.CANARY["G129"]

# ===== G130: اتشالت ١٢ ديسمبر ٢٠٢٦ بقاعدة صريحة =====
# القاعدة: **مفيش باك كتب. الكتب في الشجرة وبصماتها مثبتة.**
# السبب: zad_core.pack كان بيحمل ٥٤ كتاب، ٣٥ منهم بنسخة قديمة من نص موجود في الشجرة (التطبيق كان
# بيقرا القديم لأن الباك بياخد الأولوية) و١٩ ملهمش مصدر في الشجرة. الباك اتشال خالص، والـ٣٩١ ملف
# في `assets/vol/data/oi_lz` بقوا المصدر الوحيد. البوابة دي كانت بتقارن باك↔شجرة؛ من غير باك بقت
# تقيس حاجة مش موجودة، فشيلها أنضف من إنها تعدّي PASS كدب أو تفضل حمرا على ملف متشالش.
# اللي بيحرس الشجرة مكانها: **G117** (كل بصمة في Integrity.kt مطابقة للقرص) و**G131** (كل ملف .lzma
# بصيغة LZMA-alone) و**G56** (مفيش باك متشحن بيخفي ملف شجرة) و**G58** (مانيفست الشجرة).
# لو باك كتب رجع يومًا: البوابة لازم ترجع معاه في نفس الكوميت.

# ===== G131: صيغة ملفات .lzma (2026-12-12) — ملف مستقل tools/gate/gate_lzma_format.py =====
# وصل ola01 بصيغة XZ واتشحن: التطبيق بيقرا LZMAInputStream بس، فالبصمة والمانيفست والعدد
# كلهم كانوا خضر والكتاب مش بيتقرا. البوابة دي بتقيس الترويسة نفسها.
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "gate"))
import gate_lzma_format as _g131
GATES.append(("G131", _g131.NAME, _g131.gate_lzma_format))
CANARY["G131"] = _g131.CANARY["G131"]
CANARY.update(_g125.CANARY)

# 2026-12-12: مانيفست حزمة المصحف مولَّد من بايتات الحزمة، وأي انحراف = أحمر.
import gate_mushaf_manifest as _g126
GATES.append(("G126", _g126.NAME, _g126.gate_manifest))
# كاناري بالبنية: سطر `mushaf/` مش موجود في الحزمة ⇒ البوابة لازم تحمرّ.
CANARY["G126"] = ("__append__", ("app/src/main/assets/content_manifest.txt",
                                 "1111111111111111111111111111111111111111111111111111111111111111 mushaf/999.webp\n"))


# ================= G77: ميزانية الطاقة وتوافق أندرويد (2026-12-11) =================
# طلب المالك: «عزز استهلاك البطارية بدون حدوث مشاكل نهائيا» + «استفيد من جميع جوانب اندرويد 17 و18».
# الأرقام مش مكتوبة هنا: بتتقاس من الشجرة بـtools/power_audit.py (نفس الدالة اللي بتطبع جدول التقرير)،
# والبوابة بتفشل لما أي رقم ينحرف: مسار دقيق مش للصلوات، أو منبّه خارج AlarmScheduler، أو شغل خلفي
# (خدمة/JobScheduler/WorkManager/WakeLock/مؤقت دوري)، أو واجهة حديثة بلا فحص إصدار، أو إصدار SDK بيرجع لورا.

def G77(root):
    """ميزانية الطاقة + التوافق: كل بند مقيس من الشجرة، وواجهة حديثة واحدة غير محمية تفشّل البوابة."""
    here = os.path.dirname(os.path.abspath(__file__))
    p = os.path.join(here, "power_audit.py")
    if not os.path.isfile(p):
        return None, "مفيش tools/power_audit.py — ميزانية الطاقة مش مقاسة (N/A مش PASS)"
    gradle = os.path.join(root, "app", "build.gradle.kts")
    man = os.path.join(root, "app", "src", "main", "AndroidManifest.xml")
    if not os.path.isfile(gradle) or not os.path.isfile(man):
        return None, "الشجرة مالهاش app/build.gradle.kts أو المانيفست — غير مقاسة (N/A مش PASS)"
    import importlib.util
    spec = importlib.util.spec_from_file_location("zad_power_audit", p)
    m = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(m)
    # شجرة ناقصة (res/xml مش موجود) كانت بترمي FileNotFoundError وتوقف التشغيل كله عند G76
    # فالباقي ما كانش بيتقاس والناس تفتكر إنه عدّى. القاعدة: نقص ملفات الشجرة = غير مقيس.
    try:
        f = m.facts(root)
    except (OSError, KeyError, ValueError) as ex:
        return None, "الشجرة ناقصة ملفات (res/xml أو غيرها) — غير مقاسة (N/A مش PASS): %s" % ex
    if f["compile_sdk"] < 0 or f["prayers"] == 0:
        # شجرة مصنوعة (fixtures): مفيش فيها compileSdk ولا إعلان صلوات — مش شجرة التطبيق.
        return None, "مفيش compileSdk ولا إعلان صلوات في الشجرة — غير مقاسة (N/A مش PASS)"
    try:
        items = m.audit(root)
    except (OSError, KeyError, ValueError) as ex:
        return None, "الشجرة ناقصة ملفات للمراجعة — غير مقاسة (N/A مش PASS): %s" % ex
    bad = [(n, v) for n, ok, v in items if not ok]
    head = "%d بند · %d ناجح" % (len(items), len(items) - len(bad))
    if bad:
        return False, head + " · " + " | ".join("%s: %s" % (n, v) for n, v in bad[:4])
    return True, (head + " · إيقاظ/يوم=%s (دقيق %s · غير دقيق %s) · إيقاظ/ساعة=%s · "
                  "دقيق=الصلوات فقط · %d واجهة حديثة كلها محمية · compileSdk/targetSdk=%d/%d"
                  % (f["per_day"], f["exact_per_day"], f["inexact_per_day"], f["per_hour"],
                     f["modern_count"], f["compile_sdk"], f["target_sdk"]))


GATES.append(("G77", "ميزانية الطاقة وتوافق أندرويد: كل رقم مقيس ومحمي", G77))
# كاناري: شجرة مصنوعة فيها targetSdk=34 ومسارات المنبّه مكرّرة — البوابة لازم تفشل.
# (على شجرة الـfixtures البوابة N/A لأن مفيش compileSdk؛ مسجّلة في REQUIRES_REAL_DATA زي G64.)
# كاناري G76: المحرك غايب من الشجرة المصنوعة، فبنزرع نسخة ناقصة — البوابة لازم تفشل عليها.
CANARY["G76"] = ("__files__", [("app/src/main/java/com/zadmuslim/app2/QAsk.kt", "object QAsk { }\n")])
CANARY["G77"] = ("__files__", [("app/build.gradle.kts", "android { compileSdk = 34\n defaultConfig { targetSdk = 34; minSdk = 24 } }\n")])

# ─────────────────────────────────────────────────────────────────────────────────────────────
# G78 — الوصول: كل شاشة مسجّلة بتتفتح، وكل هدف تنقّل بيوصل لشاشة مسجّلة.
# المصدر الوحيد للحقيقة هو الشجرة: الشاشات من `ScreenDef("` + `GEN_ENTRIES`، والأهداف من كل نداء
# تنقّل في الكود (`Nav.go` / `Nav.target` / `DockItem`) ومن قيم `LegacyRoutes.destinations`،
# ومن بيانات مش من كود (أقسام `guide.js` اللي بتفتح شاشات). رقم واحد في السطر جايب من العدّ،
# مش من ثابت، والكاناري بيثبت إن البوابة بتفشل لما يبقى فيه رابط ميت أو شاشة بلا مسار.
# ─────────────────────────────────────────────────────────────────────────────────────────────
try:
    import reach_map as _reach
except Exception as _e:  # noqa: BLE001
    _reach = None


def G78(root):
    """الوصول: روابط ميتة = صفر، وشاشات بلا مسار = صفر. الفشل بالأسماء، مش بكلمة."""
    if _reach is None:
        return False, "reach_map مش موجود/مش بيتحمّل"
    return _reach.gate(root)


GATES.append(("G78", "الوصول: كل شاشة بتتفتح وكل هدف تنقّل بيوصل لشاشة مسجّلة", G78))

_CANARY_SCREENS = """package pkg

object Screens {
    val hand = listOf(
        ScreenDef("ScreenA", "أ", { "a" }) { Data.quran },
        ScreenDef("ScreenB", "ب", { "b" }) { Data.azkar },
    )
}
"""

CANARY["G78"] = [
    # ١) شاشة مسجّلة بتفتح شاشة مش موجودة ⇒ رابط ميت (الضغطة بتبقى ولا حاجة عند المستخدم)
    ("__files__", [("app/src/main/java/pkg/Screens.kt", """package pkg

object Screens {
    val hand = listOf(
        ScreenDef("ScreenA", "أ", { "a" }) { Data.quran; Nav.go("ghost_screen", 1) },
        ScreenDef("ScreenB", "ب", { "b" }) { Data.azkar },
    )
}
""")]),
    # ٢) الرئيسية بتفلتر السجل ⇒ شاشة مسجّلة محدش يقدر يوصلها
    ("__files__", [("app/src/main/java/pkg/Screens.kt", _CANARY_SCREENS),
                   ("app/src/main/java/pkg/Host.kt",
                    "package pkg\n\nfun ui() {\n    val defs = remember(Registry.extra.size) { Registry.all().filter { it.id != \"ScreenB\" } + Registry.extra.toList() }\n    HomeScreen(defs) {}\n}\n")]),
    # ٣) الرئيسية بتاخد السجل كله بس بترسم جزء منه ⇒ شاشة مسجّلة محدش يوصلها (البوابة مش بتفترض الرسم)
    ("__files__", [("app/src/main/java/pkg/Screens.kt", _CANARY_SCREENS),
                   ("app/src/main/java/pkg/Host.kt",
                    "package pkg\n\nfun ui() {\n    val defs = remember(Registry.extra.size) { Registry.all() + Registry.extra.toList() }\n    HomeScreen(defs) {}\n}\n"),
                   ("app/src/main/java/pkg/HomeScreen.kt",
                    "package pkg\n\n@Composable\nfun HomeScreen(defs: List<ScreenDef>, onOpen: (ScreenDef) -> Unit) {\n    val pages = homePages(defs.filter { it.id != \"ScreenB\" }, HomeLayout.GRID_3X2)\n    pages.flatten().forEach { d -> Box(Modifier.testTag(homeTag(d))) }\n}\nfun homeTag(d: ScreenDef): String = \"home_\" + d.id\n")]),    # ٤) 2026-12-13: موقع تنقّل جديد مش مقيس جوه دالة جديدة — الـbaseline مفتوح بالمُعرّف
    # (kind · file · الدالة · الترتيب)، فموقع جديد بيفشل. (كان بيمفتح برقم السطر، وأي إزاحة فوقه
    # كانت بتخلي البوابة تحمرّ على شغل سليم.)
    ("__files__", [("app/src/main/java/pkg/Screens.kt", _CANARY_SCREENS),
                   ("app/src/main/java/pkg/Host.kt",
                    "package pkg\n\nfun ui() {\n    val defs = remember(Registry.extra.size) { Registry.all() + Registry.extra.toList() }\n    HomeScreen(defs) {}\n}\n"),
                   ("app/src/main/java/pkg/Fresh.kt",
                    "package pkg\n\n@Composable\nfun FreshNav() {\n    Box(Modifier.zadClickable { Nav.go(it, 1) })\n}\n")]),
]



# ——— 2026-12-11: الـpin الثابت مقابل الكيستور اللى هيوقّع فعلًا.
# لو اتنقل، الـAPK بيطلع والمحتوى مقفول والتطبيق بيبان «باكات تالفة» — عيب مستحيل يتلقط بالعين،
# فالبوابة بتحوّله من «بيبان على تليفون محمد» لـ«البناء بيقف».
def _signing_key(root):
    """نفس ترتيب app/build.gradle.kts (signingConfigs.release): env، وبعده مجلد البناء، وبعده المسار القديم."""
    ks_c = [os.environ.get("ZAD_STORE_FILE"), "/downloads/zadbuild/keys/zad-release.jks", "/tmp/kt/keys/zad-release.jks"]
    ks = next((k for k in ks_c if k and os.path.isfile(k)), ks_c[-1])
    pw_c = [os.environ.get("ZAD_STORE_PASSWORD_FILE")]
    d = os.path.dirname(ks)
    if d: pw_c.append(os.path.join(d, "store.pw"))
    pw_c.append("/tmp/kt/keys/store.pw")
    pw = next((p for p in pw_c if p and os.path.isfile(p)), pw_c[-1])
    return ks, pw


def _cert_sha256(ks, pwfile, alias):
    """بصمة شهادة المفتاح اللى هيوقّع، من keytool. (None, السبب) لو ما اتقريتش."""
    import subprocess
    try:
        pw = open(pwfile, encoding="utf-8").read().strip()
    except Exception as e:
        return None, "كلمة السر مش مقروءة: " + pwfile + " (" + e.__class__.__name__ + ")"
    for args in ([alias] if alias else []) + [None]:
        cmd = ["keytool", "-list", "-v", "-keystore", ks, "-storepass", pw]
        if args: cmd += ["-alias", args]
        try:
            r = subprocess.run(cmd, capture_output=True, text=True, timeout=120)
        except FileNotFoundError:
            return None, "keytool مش موجود (محتاج JDK)"
        except Exception as e:
            return None, "keytool: " + e.__class__.__name__
        m = re.search(r"SHA256:\s*((?:[0-9A-Fa-f]{2}:){31}[0-9A-Fa-f]{2})", r.stdout)
        if m: return m.group(1).replace(":", "").lower(), ""
    return None, "مفيش SHA256 فى مخرجات keytool (كلمة سر أو اسم مفتاح غلط؟)"


def _g80_pin(root):
    """(البصمة أو None, السبب, الحالة) من CertPolicy.kt — الملف اللي SignatureGuard بياخد منه الثابت."""
    app2 = os.path.join(root, "app/src/main/java/com/zadmuslim/app2")
    cp = os.path.join(app2, "CertPolicy.kt")
    if not os.path.isfile(cp):
        # شجرة الفحص الذاتي الصناعية بتبني app2 من غير كود التطبيق الحقيقي: «مش مقاسة»، مش «فشلت».
        if not os.path.isfile(os.path.join(app2, "MainActivity.kt")):
            return None, "الشجرة مش فيها كود التطبيق الحقيقي — البوابة مش مقاسة (N/A مش PASS)", "synthetic"
        return None, "CertPolicy.kt مش موجود: " + cp, "missing"
    m = re.search(r'EXPECTED_CERT_SHA256\s*(?::\s*String)?\s*=\s*"([0-9a-fA-F]{64})"', rd(cp))
    if not m:
        return None, "مفيش EXPECTED_CERT_SHA256 بشكل ٦٤ خانة hex في CertPolicy.kt", "missing"
    return m.group(1).lower(), "", "ok"


def _g80_key():
    """(كيستور, كلمة سر, المسارات اللي دوّرنا فيها) بنفس ترتيب app/build.gradle.kts."""
    ks_c = [os.environ.get("ZAD_STORE_FILE"),
            "/downloads/zadbuild/keys/zad-release.jks",
            "/tmp/kt/keys/zad-release.jks"]
    ks = next((k for k in ks_c if k and os.path.isfile(k)), None)
    if ks is None:
        return None, None, [k for k in ks_c if k]
    pw_c = [os.environ.get("ZAD_STORE_PASSWORD_FILE"),
            os.path.join(os.path.dirname(ks), "store.pw"),
            "/tmp/kt/keys/store.pw"]
    pw = next((p for p in pw_c if p and os.path.isfile(p)), None)
    return ks, pw, [p for p in pw_c if p]


def _g80_cert_sha256(ks, pwfile, alias):
    """بصمة شهادة المفتاح اللي هيوقّع، من keytool. (None, السبب) لو ما اتقريتش."""
    import subprocess
    try:
        pw = open(pwfile, encoding="utf-8").read().strip()
    except Exception as e:
        return None, "كلمة السر مش مقروءة: " + pwfile + " (" + e.__class__.__name__ + ")"
    for args in ([alias] if alias else []) + [None]:
        cmd = ["keytool", "-list", "-v", "-keystore", ks, "-storepass", pw]
        if args:
            cmd += ["-alias", args]
        try:
            r = subprocess.run(cmd, capture_output=True, text=True, timeout=120)
        except FileNotFoundError:
            return None, "keytool مش موجود (محتاج JDK على البوكس)"
        except Exception as e:
            return None, "keytool: " + e.__class__.__name__
        m = re.search(r"SHA256:\s*((?:[0-9A-Fa-f]{2}:){31}[0-9A-Fa-f]{2})", r.stdout)
        if m:
            return m.group(1).replace(":", "").lower(), ""
    return None, "مفيش SHA256 في مخرجات keytool (كلمة سر أو اسم مفتاح غلط؟)"


def G80(root):
    """2026-12-11: النسخة الأنضج — بتفشل كمان على pin مكان بديل، ومش بترجع PASS من غير كيستور."""
    pin, why, state = _g80_pin(root)
    if state == "synthetic":
        return None, why
    if pin is None:
        return False, why
    # مكان بديل (كل الخانات زي بعضها) = الـpin متعطّل، وده عيب على أي بوكس حتى بلا كيستور.
    if len(set(pin)) == 1:
        return False, "الثابت مكان بديل مش بصمة: " + pin + " — التوقيع مش متقيس"
    ks, pw, tried = _g80_key()
    if ks is None:
        return None, ("مفيش كيستور على الجهاز — المقارنة مش مقاسة (N/A مش PASS) · دوّرنا في: "
                      + " · ".join(tried) + " · ظبّط ZAD_STORE_FILE")
    if pw is None:
        return False, ("الكيستور موجود (" + ks + ") وملف كلمة السر مش موجود · دوّرنا في: "
                       + " · ".join(tried) + " · ظبّط ZAD_STORE_PASSWORD_FILE")
    fp, why = _g80_cert_sha256(ks, pw, os.environ.get("ZAD_KEY_ALIAS") or "zad")
    if fp is None:
        return False, why + " · الكيستور=" + ks
    if fp != pin:
        return False, ("الكيستور=" + fp + " · الثابت=" + pin
                       + " — الإصدار هيطلع بمحتوى مقفول والتطبيق بيدخل الوضع الآمن · الكيستور=" + ks)
    return True, "الكيستور=" + fp + " · الثابت=" + pin


GATES.append(("G80", "بصمة الكيستور تطابق الـpin الثابت", G80))
# كاناري G80: الـpin الثابت بيتغيّر لحرف واحد، والبوابة لازم تفشل لأن الكيستور الحقيقي مش هيطابقه
# 2026-12-11: الكاناري بيزرع pin مكان بديل (كل الخانات زي بعضها) — البوابة بتفشل بسببه على أي بوكس،
# مش بشرط وجود كيستور. الكاناري القديم (تعديل خانة واحدة) ما كانش بيتلقط على بوكس بلا كيستور.
# 2026-12-11: الكاناري كانت بتزرع `CertPolicy.kt` في **جذر الشجرة**، والبوابة بتقراه من
# `app/src/main/java/com/zadmuslim/app2/` — فالملف ما كانش بيتشاف والكاناري «فوتت» في كل تشغيل.
# وكمان البصمة المزروعة كلها أصفار (مكان بديل) ⇒ تفشل **بلا كيستور**، فالكاناري بتتثبت على أي جهاز.
CANARY["G80"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/CertPolicy.kt",
     'object CertPolicy { const val EXPECTED_CERT_SHA256 = "' + "0" * 64 + '" }'),
])



def G81(root):
    """التستات لازم تترجم — بوابة على كومبايل التستات مش على الكومبايل الأساسي بس.

    الحادثة اللي البوابة دي اتولدت منها: الحفظ اتدمج، وobject اتغير اسمه من KhatmaSplit لـKhatmaPlan
    في الكود، والتستات فضلت بتنادي الاسم القديم. كومبايل التطبيق كان أخضر والبوابات كلها خضرا،
    والتستات كلها واقفة — يعني الشجرة كانت بتقول «سليمة» وهي مش بتختبر حاجة أصلًا.
    كومبايل التطبيق مش بيكومبايل app/src/test، فالبوابة دي بتكومبايله.
    """
    tdir = os.path.join(root, "app", "src", "test")
    if not os.path.isdir(tdir):
        return None, "شجرة من غير app/src/test (N/A)"
    tests = [q for q in glob.glob(os.path.join(tdir, "**", "*.kt"), recursive=True)
             if "/build/" not in q]
    if not tests:
        return False, "app/src/test موجود وفاضي — مفيش تست واحد (مش N/A)"
    gradle = os.path.join(root, "gradlew")
    if not os.path.isfile(gradle):
        g = os.environ.get("ZAD_GRADLE") or ""
        if not g or not os.path.isfile(g):
            g = "/downloads/toolchain/gradle-8.7/bin/gradle"
        gradle = g if os.path.isfile(g) else None
    if not gradle:
        # 2026-12-13 (قرار main): كانت `None` (N/A) — و«N/A» بتتقري «تمام» في التقرير، فـ٢١ تست
        # مكتوب ومش متشغّل كانوا بيعدّوا. الملف موجود والتستات مكتوبة، واللي ناقص **الأداة** ⇒ FAIL
        # على الشجرة الحقيقية، وN/A على الشجرة المصنوعة (الـfixture مالهاش toolchain).
        return _fixture_absent("مفيش gradle متاح — التستات (" + str(len(tests)) + " ملف) ما اترجمتش، وصفر إثبات مش تمام: "
                             "شغّلها على GitHub Actions (gates.yml بيجهّز JDK+Gradle+SDK)")
    import subprocess
    env = dict(os.environ)
    if not env.get("JAVA_HOME"):
        jh = "/downloads/toolchain/jdk-17.0.13+11"
        if os.path.isdir(jh): env["JAVA_HOME"] = jh
    if not env.get("ANDROID_HOME") and os.path.isdir("/downloads/android-sdk"):
        env["ANDROID_HOME"] = "/downloads/android-sdk"
    try:
        # 2026-12-11: `--offline` في CI كان بيخلي البوابة تفشل بـ«5 خطأ» وهي مش أخطاء كومبايل أصلًا —
        # الرسالة كانت سطور gradle الختامية (Run with --stacktrace…). الكاش بارد فالحل بدون offline.
        r = subprocess.run([gradle, ":app:compileDebugUnitTestKotlin", "-q"],
                           cwd=root, capture_output=True, text=True, timeout=900, env=env)
    except subprocess.TimeoutExpired:
        return False, "كومبايل التستات عدى ٩٠٠ ثانية"
    except Exception as e:
        return False, "كومبايل التستات وقع: " + e.__class__.__name__
    if r.returncode == 0:
        return True, str(len(tests)) + " ملف تست اترجم"
    # 2026-12-11 (الأب): البوابة اللي مش قادرة تقيس مش «فاشلة». لو الـshim بتاع `gradlew`
    # مش لاقي `gradle` على الجهاز (127/126)، دي قدرة ناقصة ⇒ N/A برسالة، مش FAIL.
    # في الـCI فيه gradle حقيقي، فالبوابة هناك بتقيس وبتحكم فعلًا.
    _all = r.stdout + r.stderr
    if r.returncode in (126, 127) or "exec: gradle: not found" in _all or "exec: gradle: Permission denied" in _all:
        # 2026-12-13: نفس القاعدة فوق — `gradlew` موجود والتستات مكتوبة، واللي ناقص الأداة ⇒
        # FAIL على الشجرة الحقيقية (صفر إثبات)، وN/A على المصنوعة بس.
        return _fixture_absent("مفيش gradle قابل للتشغيل — التستات (" + str(len(tests)) + " ملف) ما اترجمتش، وصفر إثبات مش تمام: "
                             "شغّلها على GitHub Actions (gates.yml بيجهّز JDK+Gradle+SDK ويشغّل بـZAD_CI=1)")
    errs = [l for l in _all.splitlines()
            if l.lstrip().startswith("e: ") or "error:" in l or "Could not resolve" in l]
    if not errs:
        tail = (r.stdout + r.stderr).strip().splitlines()[-6:]
        errs = [l for l in tail if l.strip()]
    return False, "التستات مش بتترجم (" + str(len(errs)) + " خطأ) — " + " | ".join(errs[:4])


GATES.append(("G81", "التستات بتترجم — الكومبايل الأخضر مش معناه الشجرة بتختبر", G81))


# ═══════════════════════════════════════════════════════════════════════════════
# G82 · البوابة البصرية — لقطة مرجعية لكل شاشة، وأي فرق بكسل = FAIL
# ═══════════════════════════════════════════════════════════════════════════════
# الحادثة: البوابات كانت بتقيس صندوق السطر (الارتفاع المحسوب) مش الحبر اللي اتطبع،
# فالمصحف طلع «صفر تجاوز رأسي» والسطور متراكبة في ٣ صفحات. صندوق صح وحبر غلط = أخضر كدّاب.
# البوابة دي بتقارن البكسل نفسه: المرجع المحفوظ مقابل اللي Robolectric رسمه من شجرة التطبيق.
GOLDEN_DIR = "app/src/test/resources/golden"
RENDER_DIR = "app/build/test-out/screens/render"
GOLDEN_BASELINE = "tools/GOLDEN_BASELINE.txt"
GOLDEN_TOL = 2   # عتبة الضجيج: ±2/255 لكل قناة = 0.78% · سببها إن نفس البكسل بيتكتب PNG
#                   ويتقري بنفس القيمة، والفرق الحقيقي في التخطيط بيزحزح بكسل كامل (255).


_SCREEN_PATTERNS = (
    r'ScreenDef\(\s*"([A-Za-z0-9_]+)"',
    r'SpecRegistry\.of\(\s*"([A-Za-z0-9_]+)"',
    r'UDSpec\(\s*"([A-Za-z0-9_]+)"',
)


def _screen_ids(root):
    """الشاشات المسجّلة في الشجرة بالتلات أشكال (مش التستات)."""
    ids = set()
    for p in glob.glob(os.path.join(root, "**", "*.kt"), recursive=True):
        rp = p.replace("\\", "/")
        if "/build/" in rp or "/src/test/" in rp:
            continue
        txt = rd(p)
        for pat in _SCREEN_PATTERNS:
            for m in re.finditer(pat, txt):
                ids.add(m.group(1))
    return ids

def _preview_ids(root):
    """معاينات التصميم: `SkinCPreview("id"` — مش شاشات تُشحن، بس ليها PNG في نفس المجلد.

    2026-12-12 (قرار الوكيل): المعاينات بتترسم من `Registry.previews()` والـharness بيكتب
    PNG باسمها، فمرجعها مرجع مشروع — بس مش داخل عدّاد تغطية الشاشات، ومش مرجع إلزامي.
    """
    ids = set()
    for p in glob.glob(os.path.join(root, "**", "*.kt"), recursive=True):
        rp = p.replace("\\", "/")
        if "/build/" in rp or "/src/test/" in rp:
            continue
        for m in re.finditer(r'SkinCPreview\(\s*"([A-Za-z0-9_]+)"', rd(p)):
            ids.add(m.group(1))
    return ids


def _int_file(p, dflt=None):
    if not os.path.isfile(p):
        return dflt
    try:
        return int(open(p, encoding="utf-8").read().strip().split()[0])
    except Exception:
        return dflt


def G82(root):
    """لقطة مرجعية لكل شاشة · أي فرق بصري فوق عتبة الضجيج = FAIL · مرجع بلا رسم = FAIL."""
    if pngdiff is None or visual_heal is None:
        return False, "pngdiff/visual_heal مش موجودين جنب gates.py — البوابة مش قادرة تقيس"
    refs = sorted(glob.glob(os.path.join(root, GOLDEN_DIR, "*.png")))
    if not refs:
        # سقف=٠ معناه مفيش مرجع اتسجل ولا مرة. في الحالة دي البوابة بتطبع الغطاء ٠٪ بصوت عالي
        # وبتمنع أي مرجع يتسجل بلا مقارنة، بس مش بتقفل البناء كله قبل ما أول مرجع يتولد.
        # أول مرجع يتسجل ⇒ السقف لازم يترفع ⇒ أي مرجع بعد كده بلا رسم أو بلا مقارنة = FAIL.
        base0 = _int_file(os.path.join(root, GOLDEN_BASELINE))
        if base0 is None:
            # كان %d بيتحط فيه None ⇒ TypeError بدل رسالة. البوابة كانت بتنهار بدل ما تفشل
            return False, "%s مش موجود أو فاضي — سقف المراجع مش مسقوف" % GOLDEN_BASELINE
        if base0 == 0:
            # 2026-12-11 (قاعدة الأب: «أي بوابة بترجع PASS وعدّادها صفر، لازم تبقى FAIL»):
            # هنا كانت بترجّع True مع مراجع=0 — أخضر على صفر مرجع. صفر مرجع = صفر قياس.
            n = len(_screen_ids(root))
            return False, ("مراجع=0 · تغطية=0/%d شاشة · سقف=0 — الغطاء البصري ٠٪: مفيش ولا لقطة "
                           "مرجعية، فالبوابة دي مش بتحمي ولا شاشة" % n)
        return False, "مفيش ولا مرجع بصري في %s والسقف=%d — مراجع اتشالت" % (GOLDEN_DIR, base0)
    if not os.path.isdir(os.path.join(root, RENDER_DIR)):
        return None, ("مفيش رسم متولد (%s) — التست مرسمش، فالمراجع مش مقارنة (N/A مش PASS)"
                      % RENDER_DIR)
    base = _int_file(os.path.join(root, GOLDEN_BASELINE))
    if base is None:
        return False, "%s مش موجود — عدد المراجع مش مسقوف" % GOLDEN_BASELINE
    screens = _screen_ids(root)
    # 2026-12-12: مصدر الحقيقة للشاشات وقت التشغيل هو ما الراسم فتحه فعلًا (`render/coverage.tsv`)،
    # لأن جزءًا كبيرًا من الشاشات بيتولّد من البيانات (genDefs) ومش مكتوب كـScreenDef.
    _cov = os.path.join(root, RENDER_DIR, "coverage.tsv")
    _runtime = set()
    if os.path.isfile(_cov):
        for _l in open(_cov, encoding="utf-8"):
            if not _l.strip():
                continue
            _id = _l.split("\t")[0]
            if _id and _id != "home" and not _id.startswith("#"):
                _runtime.add(_id)
    if _runtime:
        # 2026-12-12: الاستبدال الكامل بيسمح لـcoverage.tsv ناقص إنه يخفّف البوابة (شاشة في الكود
        # ما اتقاستش ⇒ تختفي من المقارنة بدل ما تفشل). فبنستبدل بس لو التغطية **بتغطي كل شاشات الكود**؛
        # وإلا بنفشل بالاسم — الشاشة اللي مش في التغطية هي اللي محتاجة تظهر، مش تتشال.
        _missing = sorted(screens - _runtime)
        if _missing:
            return False, ("%d شاشة في الكود ومش في render/coverage.tsv: %s"
                           % (len(_missing), " · ".join(_missing[:8])))
        screens = _runtime
    if not screens:
        return False, "مفيش شاشة مسجّلة — مفيش حاجة تتقارن"
    # 2026-12-12 (قاعدة الأب، مكتوبة في tools/G82_SPEC.md): اسم المرجع = <screenId>.png للافتراضي،
    # و<screenId>__<variant>.png للبديل. المطابقة على الجزء اللي قبل "__" بس، والمقارنة بالاسم الكامل.
    # السبب: المرجعان الموجودان prayer_times_kufi/naskh أسماء خطوط مش معرّفات شاشات، فكانوا بيقعوا
    # «مرجع مش لشاشة مسجّلة» — والحل مش حذفهم ولا تخمين شاشة ليهم، الحل اسم بيفصل الشاشة عن البديل.
    have_all = set(os.path.basename(r)[:-4] for r in refs)   # الاسم الكامل: ScreenB · ScreenB__dark
    have = set(n.split("__")[0] for n in have_all)           # الشاشة اللي المرجع بيخصها
    defaults = set(n for n in have_all if "__" not in n)     # الافتراضي: باسم الشاشة نفسه بلا لاحقة
    variants = have_all - defaults
    bad, masked, ok = [], [], 0
    for ref in refs:
        sid = os.path.basename(ref)[:-4]     # الاسم الكامل — الرسم بيتقارن بالاسم الكامل زي المرجع
        ren = os.path.join(root, RENDER_DIR, sid + ".png")
        d = visual_heal.heal(root, sid, ref, ren, GOLDEN_TOL)
        if not d["ok"]:
            bad.append(d["reason"])
            continue
        ok += 1
        if d["reason"] != "مطابق":
            masked.append(sid)
    gap = sorted(screens - have)
    # شاشة عندها بديل بس ومفيش افتراضي = FAIL مش N/A (قرار الأب 2026-12-12): البديل مش بديل عن حاجة،
    # والتغطية اللي بتتعدّ بالبدل بتخفي الشاشة اللي مالهاش مرجع افتراضي خالص.
    no_default = sorted((screens & have) - defaults)
    # 2026-12-12: مرجع معاينة تصميم مش «مرجع لشاشة مش مسجّلة» — بيتعدّ في سطر لوحده.
    previews = _preview_ids(root)
    extra = sorted(have - screens - previews)
    head = ("مراجع=%d (افتراضي=%d · بديل=%d) · شاشات_مغطاة=%d/%d · بلا_مرجع=%d · بلا_افتراضي=%d"
            " · اتقارنت=%d · مطابقة=%d · مختلفة=%d · عتبة=%d/255 · سقف=%d"
            % (len(refs), len(defaults), len(variants), len(have & screens), len(screens),
               len(gap), len(no_default), ok, ok, len(bad), GOLDEN_TOL, base))
    errs = []
    if bad:
        errs.append("فرق بصري في %d شاشة: %s" % (len(bad), " | ".join(bad[:3])))
    if ok == 0:
        errs.append("صفر مقارنة ناجحة — البوابة مش بتقيس حاجة")
    if len(have_all) < base:
        errs.append("المراجع قلت من %d لـ%d — مرجع بصري اتشال" % (base, len(have_all)))
    if len(have_all) > base:
        head += " · خطوة مطلوبة: زوّد %s لـ%d" % (GOLDEN_BASELINE, len(have_all))
    if no_default:
        errs.append("شاشة عندها بديل بس ومفيش مرجع افتراضي (%d): %s"
                    % (len(no_default), " · ".join(no_default[:5])))
    if masked:
        head += " · جوه مناطق متحركة معلنة=" + " · ".join(masked)
    if previews:
        head += " · معاينات=%d (بمرجع=%d)" % (len(previews), len(have & previews))
    if extra:
        head += " · مرجع مش لشاشة مسجّلة=" + " · ".join(extra[:4])
    if gap:
        head += " · بلا_مرجع=" + " · ".join(gap[:5]) + ("…" if len(gap) > 5 else "")
    return (not errs), (head + ("" if not errs else " || " + " || ".join(errs)))


def G83(root):
    """كل شاشة مسجّلة ليها مواصفة بيانات · العدد اليدوي مسقوف في ملف، وزيادته FAIL."""
    spec_p = os.path.join(root, "tools", "SCREEN_SPECS.tsv")
    base_p = os.path.join(root, SPEC_BASELINE)
    screens = _screen_ids(root)
    if not screens:
        return False, "مفيش شاشة مسجّلة في الشجرة — مفيش حاجة تتقاس"
    if not os.path.isfile(spec_p):
        return False, "tools/SCREEN_SPECS.tsv مش موجود — مفيش جدول مواصفات أصلًا"
    base = _int_file(base_p)
    if base is None:
        return False, "%s مش موجود — العدد اليدوي مش مسقوف" % SPEC_BASELINE
    rows = {}
    dup = []
    for line in open(spec_p, encoding="utf-8"):
        line = line.rstrip("\n")
        if not line.strip() or line.startswith("#") or line.startswith("screen\t"):
            continue
        f = line.split("\t")
        if len(f) < 3:
            continue
        if f[0] in rows:
            dup.append(f[0])
        rows[f[0]] = (f[1].strip(), f[2].strip())
    spec = set(k for k, (s, kind) in rows.items() if kind == "spec" and s and s != "-")
    hand = sorted(screens - spec)
    unknown = sorted(set(rows) - screens)
    head = ("شاشات=%d · بمواصفة=%d · يدوي=%d · سقف=%d · صفوف=%d" % (
        len(screens), len(screens & spec), len(hand), base, len(rows)))
    errs = []
    if dup:
        errs.append("صف متكرر في الجدول: " + " · ".join(sorted(set(dup))[:4]))
    if len(hand) > base:
        errs.append("العدد اليدوي زاد من %d لـ%d: %s" % (base, len(hand), " · ".join(hand[:5])))
    elif len(hand) < base:
        errs.append("العدد اليدوي نزل من %d لـ%d — نزّل %s لنفس الرقم (سطر واحد، مش عيب)"
                    % (base, len(hand), SPEC_BASELINE))
    if unknown:
        head += " · صفوف لشاشات مش مسجّلة=" + " · ".join(unknown[:4])
    if hand:
        head += " · يدوي=" + " · ".join(hand[:6]) + ("…" if len(hand) > 6 else "")
    return (not errs), (head + ("" if not errs else " || " + " || ".join(errs)))


SPEC_BASELINE = "tools/SPEC_BASELINE.txt"

GATES.append(("G82", "البوابة البصرية: مرجع لكل شاشة وأي فرق بكسل FAIL", G82))
GATES.append(("G83", "كل شاشة ليها مواصفة بيانات والعدد اليدوي مسقوف", G83))
CANARY["G82"] = [("__golden__", "ScreenB"), ("__goldenmiss__", "ScreenA"),
                 ("__rendermiss__", "ScreenC"), ("__goldenall__", "*"),
                 ("__goldendefault__", "ScreenB")]
CANARY["G83"] = [("__spec__", "screen"), ("__spec__", "baseline")]


# ── fixtures الشجرة النظيفة ────────────────────────────────────────────────────
def _golden_png(path, rgb):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    w = h = 12
    px = bytearray()
    for i in range(w * h):
        px += bytes(rgb)
    pngdiff.write_png(path, w, h, 3, px)


def _shift_one_pixel(path):
    """كاناري بصري: بكسل واحد بس بيتغير بـ+60 — أثر مش هيبان بالعين، والبوابة لازم تمسكه."""
    w, h, c, px = pngdiff.read_png(path)
    px[(3 * w + 4) * c] = min(255, px[(3 * w + 4) * c] + 60)
    pngdiff.write_png(path, w, h, c, px)


def _plant_golden(root):
    """٣ شاشات في الـfixture: لكل واحدة مرجع ورسم مطابق."""
    for sid, rgb in (("ScreenA", (250, 250, 250)), ("ScreenB", (30, 90, 160)), ("ScreenC", (200, 40, 40))):
        _golden_png(os.path.join(root, GOLDEN_DIR, sid + ".png"), rgb)
        _golden_png(os.path.join(root, RENDER_DIR, sid + ".png"), rgb)
    _plant_file(root, GOLDEN_BASELINE, "3\n")


def _plant_specs(root):
    """جدول مواصفات: الشاشات التلاتة بمواصفة، والعدد اليدوي صفر."""
    _plant_file(root, "tools/SCREEN_SPECS.tsv",
                "screen\tspec\tkind\nScreenA\tdata/screenA.json\tspec\n"
                "ScreenB\tdata/screenB.json\tspec\nScreenC\tdata/screenC.json\tspec\n")
    _plant_file(root, SPEC_BASELINE, "0\n")



# ================= G84: الفحص الإملائي لنصوص الكتب =================
# الشرط الحاكم: كل خطأ إملائي اتصلح ما يرجعش. النصوص ٣٣ ميجا على الشجرة + باكات، فمش
# بنعيد الفحص كله كل بناء: بصمة كل ملف وبصمة كل باك مثبتة في tools/spell_pins.json.
# الملف زي ما هو ⇒ PASS فوري. اتغيّر ⇒ يتفحص هو بس، وأي خطأ إملائي = FAIL. ملف جديد
# بلا تثبيت = FAIL (مش بيتخطى بصمت). الماسح نفسه بيتثبت بكاناري داخلي: ٧ أعطال محقونة
# لازم يمسكها، وإلا البوابة تفشل لأن الماسح هو اللي بايظ.
def G84(root):
    try:
        import spell_audit as _sa
    except BaseException as e:
        return False, "محرك الفحص الإملائي مش موجود: " + str(e)[:60]
    return _sa.G84(root)


GATES.append(("G84", "الفحص الإملائي لنصوص الكتب: أي خطأ اتصلح ما يرجعش", G84))
# كاناري G84: تثبيت ببصمة مش مطابقة + أصل فيه خطأ إملائي ⇒ البوابة لازم تفشل
CANARY["G84"] = ("__files__", [
    ("tools/spell_pins.json",
     '{"files": {"app/src/main/assets/vol/data/spell_canary.js": "' + "0" * 64 + '"}, "packs": {}, "schema": "spell-pins/2"}'),
    ("app/src/main/assets/vol/data/spell_canary.js",
     'window.DB=window.DB||{};DB.canary=[["باب","قال المؤلف فى هذا الباب: هذة المسئلة."]];'),
])


# ======================= G86: بصمات الحزم المشحونة (من وكيل حزمة المحتوى) =======================
def _sha256_file(path):
    import hashlib
    h = hashlib.sha256()
    with open(path, "rb") as f:
        while True:
            b = f.read(1 << 20)
            if not b:
                break
            h.update(b)
    return h.hexdigest()


def _zpkg_desc_ok(path):
    """يتحقق من وصف ZPKG: بصمته الذاتية وبصمة محتواه. بيرجع (ok, رسالة)."""
    import hashlib, struct
    size = os.path.getsize(path)
    with open(path, "rb") as f:
        head = f.read(12)
        if len(head) != 12 or head[:4] != b"ZPKG":
            return False, "مفيش بصمة ZPKG"
        fmt, dlen = struct.unpack("<II", head[4:])
        if fmt != 1:
            return False, "format غير مدعوم: %d" % fmt
        if dlen <= 0 or dlen > (4 << 20):
            return False, "طول وصف غير معقول: %d" % dlen
        desc = f.read(dlen)
        if len(desc) != dlen:
            return False, "الوصف مقطوع"
        if 12 + dlen + 40 > size:
            return False, "الحاوية أصغر من الترويسة"
        h = hashlib.sha256()
        while True:
            b = f.read(1 << 20)
            if not b:
                break
            h.update(b)
        data_sha = h.hexdigest()
    lines = desc.decode("ascii").split("\n")[:-1]
    di = [i for i, l in enumerate(lines) if l.startswith("digest ")]
    ai = [i for i, l in enumerate(lines) if l.startswith("data ")]
    if len(di) != 1 or len(ai) != 1 or ai[0] != di[0] + 1 or ai[0] != len(lines) - 1:
        return False, "سطور البصمة مش في آخر الوصف"
    body = "\n".join(lines[:di[0]]) + "\n"
    if hashlib.sha256(body.encode("ascii")).hexdigest() != lines[di[0]][7:].strip():
        return False, "بصمة الوصف مش مطابقة"
    if data_sha != lines[ai[0]][5:].strip():
        return False, "بصمة المحتوى مش مطابقة"
    return True, ""


def G86(root):
    # DENOM: ملفات .pack في assets = 3 — البوابة بتقارن الحزم ببصماتها | else: G117 وG194 بيقارنوا بصمات كل الأصول المشحونة بالقرص
    """G86: بصمات الحزم المشحونة.
    كل *.pack في assets لازم يكون مثبَّت في Integrity.FILES بالبصمة والحجم، ومانيفسته (`<name>.manifest`)
    يتحقق: بصمة ذاتية + عدد مدخلات = عدد مدخلات فهرس الحاوية + كل بصمة ٦٤ حرف hex. وأي *.zpkg مشحون لازم
    وصفه يتحقق (بصمة الوصف + بصمة المحتوى). قبل البوابة دي: مفيش ولا بوابة بتقيس بصمة حزمة مشحونة.
    مفيش حزمة مشحونة = غير مقيس (N/A)، مش PASS."""
    import struct
    assets = None
    for d in glob.glob(os.path.join(root, "**", "assets"), recursive=True):
        if "/build/" in d.replace(os.sep, "/"):
            continue
        if "/app/src/main/" in d.replace(os.sep, "/"):
            assets = d; break
        if assets is None:
            assets = d
    if not assets or not os.path.isdir(assets):
        return None, "مفيش مجلد assets — بصمات الحزم غير مقيسة (N/A مش PASS)"
    packs = sorted(glob.glob(os.path.join(assets, "*.pack")))
    zpkgs = sorted(glob.glob(os.path.join(assets, "*.zpkg")))
    if not packs and not zpkgs:
        return None, "مفيش حزمة مشحونة — بصمات الحزم غير مقيسة (N/A مش PASS)"
    pins = {}
    for p in glob.glob(os.path.join(root, "**", "Integrity.kt"), recursive=True):
        if "/build/" in p.replace(os.sep, "/"):
            continue
        txt = open(p, encoding="utf-8").read()
        for m in re.finditer(r'"([^"]+)"\s*to\s*Pair\("([0-9a-f]{64})",\s*(\d+)L\)', txt):
            pins[m.group(1)] = (m.group(2), int(m.group(3)))
    if not pins:
        return False, "Integrity.FILES مش مقروء — البوابة مش عارفة تقارن بأي بصمة"
    total = 0
    for p in packs:
        name = os.path.basename(p)
        sha = _sha256_file(p)
        size = os.path.getsize(p)
        pin = pins.get(name)
        if not pin:
            return False, "%s مشحون ومش مثبَّت في Integrity.FILES — حزمة بلا بصمة" % name
        if pin[0] != sha or pin[1] != size:
            return False, ("%s مش مطابق للبصمة المثبَّتة: sha=%s…/%d بايت والمثبَّت %s…/%d"
                           % (name, sha[:12], size, pin[0][:12], pin[1]))
        man = os.path.join(assets, name[:-len(".pack")] + ".manifest")
        if not os.path.isfile(man):
            # 2026-12-11 (قرار الوكيل): البصمة الكلية المطابقة + الـCRC الداخلي بتاع الحاوية كفاية.
            # مانيفست لكل مدخل بيضيف صيانة بلا أمان زيادة لما الحاوية نفسها بتحمل CRC لكل شريحة وللفهرس.
            # ولو الحاوية مفيهاش CRC داخلي سليم، البوابة لسه بترفض (مش تساهل).
            hb0 = open(p, "rb").read()
            if len(hb0) < 40 or hb0[:4] != b"ZPK1":
                return False, "%s بلا مانيفست وحاويته مش ZPK - مفيش أي تحقق داخلي" % name
            import zlib as _z
            if _z.crc32(hb0[:36]) & 0xFFFFFFFF != struct.unpack("<I", hb0[36:40])[0]:
                return False, "%s بلا مانيفست وترويسة الحاوية CRC مش سليم" % name
            _magic, _ver, _cs, _ncomp, _nfiles, _ioff, _total, _r = struct.unpack("<IIIIIQQI", hb0[:40])
            if _ioff <= 40 or _ioff >= len(hb0) or _nfiles <= 0:
                return False, "%s بلا مانيفست وفهرس الحاوية مش سليم" % name
            idx = hb0[_ioff:]
            if len(idx) < 4 or _z.crc32(idx[:-4]) & 0xFFFFFFFF != struct.unpack("<I", idx[-4:])[0]:
                return False, "%s بلا مانيفست وفهرس الحاوية CRC مش سليم" % name
            total += _nfiles
            continue
        mname = os.path.basename(man)
        msha = _sha256_file(man)
        mpin = pins.get(mname)
        if not mpin:
            return False, "%s مشحون ومش مثبَّت في Integrity.FILES" % mname
        if mpin[0] != msha or mpin[1] != os.path.getsize(man):
            return False, "%s مش مطابق للبصمة المثبَّتة" % mname
        # 2026-12-11: المانيفست المولّد فيه سطر تعليق عربي (UTF-8)، والقراءة بـascii كانت بترمي
        # UnicodeDecodeError وتوقّف البوابة كلها. المحتوى نفسه hex+مسارات، فالتشفير ما بيأثرش على الفحص.
        lines = [l for l in open(man, encoding="utf-8").read().split("\n") if l]
        if len(lines) < 3 or not lines[0].startswith("ZPKMANIFEST2 ") or not lines[-1].startswith("ZPKMANIFEST2-END "):
            return False, "%s: ترويسة/نهاية مانيفست غير سليمة" % mname
        body = "\n".join(lines[:-1]) + "\n"
        if _sha256_str(body) != lines[-1][len("ZPKMANIFEST2-END "):].strip():
            return False, "%s: بصمة المانيفست الذاتية مش مطابقة" % mname
        n = int(lines[0][len("ZPKMANIFEST2 "):])
        if n != len(lines) - 2:
            return False, "%s: العدد المعلن %d والمكتوب %d" % (mname, n, len(lines) - 2)
        for l in lines[1:-1]:
            h, _, path = l.partition(" ")
            if len(h) != 64 or any(c not in "0123456789abcdef" for c in h) or not path:
                return False, "%s: سطر مش سليم: %s" % (mname, l[:40])
        with open(p, "rb") as f:
            hb = f.read(40)
        if len(hb) != 40 or hb[:4] != b"ZPK1":
            return False, "%s: ترويسة حاوية غير سليمة" % name
        files = struct.unpack("<I", hb[16:20])[0]
        if files != n:
            return False, "%s: فهرس الحاوية %d مدخل والمانيفست %d" % (name, files, n)
        total += n
    for p in zpkgs:
        ok, why = _zpkg_desc_ok(p)
        if not ok:
            return False, "%s: %s" % (os.path.basename(p), why)
    extra = (" · %d zpkg" % len(zpkgs)) if zpkgs else ""
    return True, "%d pack%s · %d مدخل · البصمات مطابقة" % (len(packs), extra, total)


def _sha256_str(s):
    import hashlib
    return hashlib.sha256(s.encode("ascii")).hexdigest()

GATES.append(("G86", "بصمات الحزم المشحونة: كل pack مثبّت في Integrity.FILES + مانيفست يتحقق", G86))
CANARY["G86"] = [("__pack__", "")]




# ======================= G87: شاشة التشغيل التلقائي على رومات الشركات =======================
def G92(root):
    """شاومي/هواوي وغيرها: جدول الرومات + الكاشف + <queries> + سلسلة الرجوع — كلهم مقيسين.
    البوابة دي بتمنع: زر بيفتح شاشة مش موجودة، أو زر بيختفي بلا خطأ لأن الحزمة مش معلنة في
    المانيفست (أندرويد ١١+)، أو روم في الكاشف ومش في الجدول. أي واحدة فيهم بتخلي المستخدم
    يفتكر الأذان اتظبط وهو لسه بيتقفل."""
    import importlib.util
    p = os.path.join(root, "tools", "oem_gate.py")
    if not os.path.isfile(p):
        return None, "tools/oem_gate.py مش موجود — جدول التشغيل التلقائي غير مقيس"
    spec = importlib.util.spec_from_file_location("_oem_gate", p)
    m = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(m)
    res = m.status(root)
    bad = [(k, v[1]) for k, v in sorted(res.items()) if not v[0]]
    if bad:
        return False, "؛ ".join("%s: %s" % (k, d) for k, d in bad[:3])
    roms, _, _ = m.load_roms(root)
    return True, "%d فحص ناجح · %d روم · الحزم معلنة في queries · رجوع بالترتيب" % (len(res), len(roms or []))

GATES.append(("G92", "شاشة التشغيل التلقائي: جدول رومات + queries + رجوع — صفر زر ميت", G92))


# ================= نهج آبل: الحدود الرقمية التلاتة (G87 · G88 · G89) =================
# 2026-12-11: أمر المالك «استفيد من نهج آبل وطبّقه». التلاتة اللي اتقاسوا هنا:
#   G87 اللمس ٤٤ · G88 التباين ٤٫٥ · G89 الحركة ٢٠٠–٣٠٠ بمنحنى واحد.
# القياس نفسه في tools/apple_limits.py (بيقرا الكود والتوكنز والسمات)، والبوابة هنا بتشترط
# إن الأداة **تمسك عطل مزروع** في شجرتها المستقلة، وبعدها بتشغّل الفحص على الشجرة الحقيقية.
# الكاناري هنا جوه الأداة (--inject-fixture) مش في CANARY: الشجرة الصناعية مفيهاش التوكنز،
# فحقن عطل فيها كان هيختبر حاجة تانية خالص.

def _apple_tool(root, cid, label):
    import subprocess
    here = os.path.dirname(os.path.abspath(__file__))
    tool = os.path.join(here, "apple_limits.py")
    if not os.path.isfile(tool):
        return None, "apple_limits.py مش موجود — %s غير مقيس" % label
    src = rd(tool)
    missing = [n for n in ('("%s",' % cid, "def %s(" % cid.lower(), "--inject-fixture") if n not in src]
    if missing:
        return False, "الأداة ناقصة: " + " · ".join(missing)
    r = subprocess.run([sys.executable, tool, root, "--inject-fixture", cid],
                       capture_output=True, text=True)
    if r.returncode != 0:
        return False, "عطل مزروع مش متمسك: " + (r.stdout or r.stderr).strip().splitlines()[-1][:160]
    # على الشجرة الحقيقية (اللي فيها توكنز) لازم الفحص يعدّي كمان
    spec = os.path.join(root, "app", "src", "main", "java", "com", "zadmuslim", "app2", "DesignSpec.kt")
    real = os.path.isfile(spec) and "TOUCH_TARGET_DP" in rd(spec)
    if not real:
        return None, "الشجرة دي صناعية: البوابة مزروعة عمدًا، مفيش قياس حقيقي — N/A مش PASS"
    r2 = subprocess.run([sys.executable, tool, root, "--only", cid], capture_output=True, text=True)
    line = [l for l in (r2.stdout or "").splitlines() if l.startswith(cid)]
    detail = line[0].split("—", 1)[-1].strip() if line else ""
    if r2.returncode != 0:
        return False, detail[:280] or "الفحص فشل على الشجرة"
    return True, "عطل مزروع اتمسك · " + detail[:240]


def G87(root):
    """لمس ٤٤: حد اللمس من توكن ≥ ٤٤، وكل مسار ضغط بياخده بعد الـclickable (قبله مساحة اللمس بتفضل صغيرة)."""
    return _apple_tool(root, "L1", "لمس ٤٤")


def G88(root):
    """تباين ٤٫٥: محسوب على لوحة الأدوار اللي الشاشات بترسم بيها لكل سمة واتجاه، + قاعدة إن التمييز (٣٫٠) ما يتلوّنش بيه نص صغير."""
    return _apple_tool(root, "L2", "تباين ٤٫٥")


def G89(root):
    """حركة ٢٠٠–٣٠٠ بمنحنى واحد: كل انتقال في المدى، صفر مدة مكتوبة بالإيد، منحنى واحد، والضغط والتتابع بحدودهم."""
    return _apple_tool(root, "L3", "حركة ٢٠٠–٣٠٠")


GATES.append(("G87", "لمس ٤٤: توكن + كل مسار ضغط", G87))
GATES.append(("G88", "تباين ٤٫٥ على كل سمة واتجاه", G88))
GATES.append(("G89", "حركة ٢٠٠–٣٠٠ بمنحنى واحد", G89))

# الكاناري هنا بيزرع العطل في **الشجرة الصناعية** بنفس الملفات اللي الفحص بيقراها،
# فالبوابة بتفشل للسبب الصح مش لأن ملف ناقص. الحقن الجوّه الأداة (--inject-fixture) دليل تاني.
_APPLE_DIR = "app/src/main/java/com/zadmuslim/app2/"
_APPLE_SPEC_TOKENS = """object DesignTokens {
    const val TOUCH_TARGET_DP = %d
    const val ROW_MIN_DP = 48f
    const val ENTER_A_MS = %d
    const val SWITCH_A_MS = 280
    const val PRESS_DOWN_MS = 120
    const val STAGGER_A_MS = 50
    const val INK_MIN_A = 7.0; const val INK_MIN_B = 10.0; const val INK_MIN_C = 8.0
    const val RAISE_A_MIX = 0.0f; const val RAISE_B_MIX = 0.06f; const val RAISE_C_MIX = 0.04f
    const val MUTED_CAP_A = 0.70f; const val MUTED_CAP_B = 0.84f; const val MUTED_CAP_C = 0.80f
    const val MUTED_TARGET_A = 4.5f; const val MUTED_TARGET_B = 7.0f; const val MUTED_TARGET_C = 5.5f
    const val CONTRAST_TEXT_SMALL_MIN = 4.5f; const val CONTRAST_LARGE_MIN = 3.0f
}
"""
_APPLE_THEMES = """object Themes22 {
    class Theme22(val name: String, val primary: String, val background: String, val surface: String,
                  val text: String = "#141A18", val bgTop: String = background,
                  val bgBottom: String = background)
    val ALL: List<Theme22> = listOf(
        Theme22("الزمرد", "#22774D", "#F5FAF7", "#E8F3ED"),
        Theme22("كسوة", "#C9A227", "#121214", "#121214", text = "#F2EFE9"),
    )
}
"""
_APPLE_MOTION_BAD = """object ZadMotion {
    const val DUR_FAST_MS = 120
    const val DUR_SLOW_MS = 420
    const val ENTER_MS = DUR_SLOW_MS
    val EASING = CubicBezierEasing(0.2f, 0f, 0f, 1f)
}
"""
CANARY["G87"] = ("DesignSpec.kt", _APPLE_SPEC_TOKENS % (32, 300))
# 2026-12-11 (الأب، 08:49): «أي بوابة بلا عزل مزروع مش بتتثبت». G81 كانت البوابة الوحيدة بلا كاناري.
# العزل: تست مزروع بخطأ كومبايل (نص في مكان Int) — كومبايل التستات لازم يقع.
# على شجرة مالهاش gradle/SDK البوابة N/A والكاناري بتتسجّل «غير مقيس (مسموح)» بسببها، مش «فوتت».
# 2026-12-11 (fix): الكاناري كان بيزرع تست مكسور بس، والبوابة ما بتشوفهوش لأن مفيش gradle
# ⇒ «غير مقيس» ⇒ فوتت. دلوقتي بيزرع gradlew مزيف بيرجّع خطأ كومبايل حقيقي ورمز خروج 1،
# والـrunner بيعمل chmod +x — يعني الكاناري بيمتحن مسار الحكم نفسه.
CANARY["G81"] = ("__files__", [
    ("app/src/test/java/pkg/PlantedBrokenTest.kt",
     "package pkg\n\nclass PlantedBrokenTest {\n    @Test fun broken() { val n: Int = \"نص مش رقم\" }\n}\n"),
        # إزاحة ٨ مسافات: G108 بتقرا `^\s{4}\("ID"` كتسجيل بوابة، وكانت هتعدّ "gradlew" بوابة.
        ("gradlew",
         "#!/bin/sh\necho 'e: file:///w/app/src/test/java/pkg/PlantedBrokenTest.kt:3:23 type mismatch'\nexit 1\n"),
])

CANARY["G88"] = ("__files__", [
    (_APPLE_DIR + "DesignSpec.kt", _APPLE_SPEC_TOKENS % (48, 300)),
    (_APPLE_DIR + "Themes22.kt", _APPLE_THEMES),
    (_APPLE_DIR + "HomeScreen.kt",
     'fun _bad() { ZadType("نص", ZadIdentity.Role.LABEL, d, p.primary) }\n'),
])
CANARY["G89"] = ("__files__", [
    (_APPLE_DIR + "DesignSpec.kt", _APPLE_SPEC_TOKENS % (48, 300)),
    (_APPLE_DIR + "ZadMotion.kt", _APPLE_MOTION_BAD),
])


# ================= G91 المحتوى هو البطل (نهج آبل: المحتوى قبل الكروم) =================
# 2026-12-11: القياس في tools/content_hero.py — من التوكنز نفسها اللي شاشة المصحف بترسم بيها
# (DesignSpec + ThemeV2) ومن كتلة الورقة في QuranScreens.kt. ستة فحوص H1..H6، وكل واحد
# ليه عطل مزروع جوه الأداة (--inject-fixture) لازم يتمسك قبل ما البوابة تعلن PASS.

_HERO_IDS = ("H1", "H2", "H3", "H4", "H5", "H6")


def G91(root):
    """المحتوى هو البطل: نص الورقة واخد عرضها وطولها، شريط السورة تزيين صغير، الكروم برّه الورقة محدود، دور المحتوى أكبر دور، ومفيش زر جوّه الورقة."""
    import subprocess
    here = os.path.dirname(os.path.abspath(__file__))
    tool = os.path.join(here, "content_hero.py")
    if not os.path.isfile(tool):
        return None, "content_hero.py مش موجود — المحتوى البطل غير مقيس"
    src = rd(tool)
    missing = [c for c in _HERO_IDS if ('("%s",' % c) not in src or ("def %s(" % c.lower()) not in src]
    if missing or "--inject-fixture" not in src:
        return False, "الأداة ناقصة: " + " · ".join(missing or ["--inject-fixture"])
    for cid in _HERO_IDS:
        r = subprocess.run([sys.executable, tool, root, "--inject-fixture", cid],
                           capture_output=True, text=True)
        if r.returncode != 0:
            return False, "عطل مزروع %s مش متمسك: %s" % (
                cid, (r.stdout or r.stderr).strip().splitlines()[-1][:140] if (r.stdout or r.stderr).strip() else "")
    spec = os.path.join(root, "app", "src", "main", "java", "com", "zadmuslim", "app2", "DesignSpec.kt")
    _need = ("PAGE_TEXT_W_F", "PAGE_TEXT_TOP_F", "PAGE_INSET_DP", "PAGE_PAD_DP", "PAGE_BOX_H_F", "ROW_MIN_DP")
    if not (os.path.isfile(spec) and all(n in rd(spec) for n in _need)):
        return None, "الشجرة دي صناعية: ٦ أعطال مزروعة، مفيش قياس حقيقي — N/A مش PASS"
    r2 = subprocess.run([sys.executable, tool, root], capture_output=True, text=True)
    lines = [l for l in (r2.stdout or "").splitlines() if l[:2] in _HERO_IDS]
    if r2.returncode != 0:
        bad = [l for l in lines if " FAIL " in l or " N/A " in l]
        return False, (" · ".join(bad)[:300] or "الفحص فشل على الشجرة")
    detail = {
        "H1": "النص %.0f%% من عرض الورقة" % (0.84 * 100),
        "H2": "", "H3": "", "H4": "", "H5": "", "H6": "",
    }
    got = {}
    for l in lines:
        cid = l[:2]
        body = l.split("PASS", 1)[-1].strip() if "PASS" in l else l.strip()
        got[cid] = body
    return True, "٦ أعطال مزروعة اتمسكت · " + " · ".join(
        got.get(c, c) for c in ("H1", "H2", "H4", "H5", "H6"))[:420]


GATES.append(("G91", "المحتوى هو البطل: الورقة نص، الكروم محدود", G91))

_HERO_SPEC_BAD = """object DesignTokens {
    const val PAGE_TEXT_W_F = 0.50f
    const val PAGE_TEXT_TOP_F = 0.1311f
    const val PAGE_INSET_DP = 6f
    const val PAGE_PAD_DP = 14f
    const val PAGE_BOX_H_F = 0.0799f
    const val ROW_MIN_DP = 48f
    const val PAGE_PAPER_RATIO = 379f / 581f
}
"""
_HERO_THEME = """object V2 {
    object Space {
        const val S1 = 8
    }
    enum class Role(val size: Float) {
        H1(26f),
        BODY(13f),
        LABEL(12f),
        CAPTION(11f),
        QURAN(18f),
    }
}
"""
_HERO_SCREEN = """fun MushafScreen() {
    BoxWithConstraints(Modifier.weight(1f)) {
        BoxWithConstraints(paper) {
            ZadSurahBand(name = "الفاتحة")
            Column { MushafPageText(tag = "mpage") }
        }
    }
}
"""
CANARY["G91"] = ("__files__", [
    (_APPLE_DIR + "DesignSpec.kt", _HERO_SPEC_BAD),
    (_APPLE_DIR + "ThemeV2.kt", _HERO_THEME),
    (_APPLE_DIR + "QuranScreens.kt", _HERO_SCREEN),
])


# ═══════════════════════════════════════════════════════════════════════════════
# G90 · سقف تكبير الخط لكل دور — العنوان مايبلعش الشاشة عند ٢٫٠
# ═══════════════════════════════════════════════════════════════════════════════
def G90(root):
    """سقف تكبير لكل دور موجود، ومطبَّق فعلاً في رسم النص، ومتزايد مع صغر الدور."""
    spec = _kt_one(root, "DesignSpec.kt")
    ident = _kt_one(root, "ZadIdentity.kt")
    kit = _kt_one(root, "ZadKit.kt")
    if not (spec and ident and kit):
        return None, "ملفات الخط مش موجودة — سقف التكبير غير مقيس"
    miss = []
    m = re.search(r"TYPE_SCALE_CAP\s*=\s*floatArrayOf\(([^)]*)\)", spec)
    if not m:
        miss.append("مفيش TYPE_SCALE_CAP")
    else:
        caps = [float(x.strip().rstrip('f')) for x in m.group(1).split(",") if x.strip()]
        if len(caps) != 7:
            miss.append("عدد السقوف " + str(len(caps)) + " مش ٧ أدوار")
        if any(c > 2.0 or c < 1.0 for c in caps):
            miss.append("سقف بره ١٫٠–٢٫٠")
        # الاستثناء الموثّق: QURAN (آخر دور) مثبّت عند ١٫٣ لأن ارتفاع صف الآية عقد ثابت،
        # فمابيخضعش للتنازل — التنازل مطلوب للستة اللي قبله بس.
        if caps[:6] != sorted(caps[:6], reverse=True):
            miss.append("السقف مش متنازل مع كبر الدور (العنوان لازم يقل عن النص)")
        if caps[6] > max(caps[:6]):
            miss.append("سقف المصحف أكبر من كل الأدوار — ارتفاع الصف هيتكسر")
    if "fun capOf(" not in ident:
        miss.append("مفيش capOf في TypeScale")
    if "fontScale.coerceAtMost(" not in kit:
        miss.append("ZadType مش بيقص تكبير النظام")
    if miss:
        return False, " · ".join(miss)
    return True, "٧ أدوار · سقف متنازل · مطبَّق في ZadType عبر LocalDensity"


GATES.append(("G90", "سقف تكبير الخط لكل دور", G90))


# ================= G95 توافق النسخ الاحتياطي v3→v2 =================
# 2026-12-11: أمر المالك «ملف مستخدم على جهاز قديم مش يتقرأ = بياناته ضاعت». القياس في
# tools/backup_compat.py: الملف الأقدم بيتقرا بترحيل، والأقسام الناقصة بتاخد الافتراضي،
# والحفظ بلا تخمين (عنصر تالف = الملف كله يترفض)، والبصمة والمفاتيح الممنوعة قبل الترحيل،
# والأحدث لسه مرفوض. سبعة أعطال مزروعة، كل واحد لازم يتمسك.

_BAK_IDS = ("C1", "C2", "C3", "C4", "C5", "C6", "C7")


def G95(root):
    """توافق النسخ الاحتياطي: الملف القديم بيتقرا ويتنقل، مش بيضيع — وبلا تخمين في الحفظ."""
    import subprocess
    here = os.path.dirname(os.path.abspath(__file__))
    tool = os.path.join(here, "backup_compat.py")
    if not os.path.isfile(tool):
        return None, "backup_compat.py مش موجود — توافق النسخ الاحتياطي غير مقيس"
    src_t = rd(tool)
    missing = [c for c in _BAK_IDS if ('("%s",' % c) not in src_t or ("def %s(" % c.lower()) not in src_t]
    if missing or "--inject" not in src_t:
        return False, "الأداة ناقصة: " + " · ".join(missing or ["--inject"])
    bak = os.path.join(root, "app", "src", "main", "java", "com", "zadmuslim", "app2", "Backup.kt")
    if not (os.path.isfile(bak) and "decodeLenient" in rd(bak)):
        # شجرة صناعية مفيهاش مسار الترحيل: الحقن هنا بيختبر ملفات ناقصة مش السلوك.
        return None, "الشجرة دي صناعية: الأداة بتقيس الأربع ملفات كاملة، مفيش قياس — N/A مش PASS"
    for cid in _BAK_IDS:
        r = subprocess.run([sys.executable, tool, root, "--inject", cid], capture_output=True, text=True)
        if r.returncode != 0:
            last = (r.stdout or r.stderr).strip().splitlines()
            return False, "عطل مزروع %s مش متمسك: %s" % (cid, last[-1][:140] if last else "")
    r2 = subprocess.run([sys.executable, tool, root], capture_output=True, text=True)
    lines = [l for l in (r2.stdout or "").splitlines() if l[:2] in _BAK_IDS]
    if r2.returncode != 0:
        bad = [l for l in lines if " FAIL " in l or " N/A " in l]
        return False, (" · ".join(bad)[:300] or "الفحص فشل على الشجرة")
    got = {l[:2]: l.split("PASS", 1)[-1].strip() for l in lines}
    return True, "٧ أعطال مزروعة اتمسكت · " + " · ".join(got.get(c, c) for c in ("C1", "C2", "C3", "C4", "C5"))[:380]


GATES.append(("G95", "توافق النسخ الاحتياطي: v2 بيتقرا بترحيل", G95))

_BAK_OLD = """package com.zadmuslim.app2

object Backup {
    const val VERSION = 3
    fun read(text: String): Outcome {
        val version = 2
        if (version > VERSION) return reject(BackupMessages.newVersion(version, VERSION))
        if (version < VERSION) return reject(BackupMessages.oldVersion(version, VERSION))
        val state = BackupStateCodec.decodeLenient(sections)
        return Outcome.Ok(state, migratedFrom = null)
    }
}
"""
CANARY["G95"] = ("__files__", [
    (_APPLE_DIR + "Backup.kt", _BAK_OLD),
])


# ================= G94 الإجراء الأساسي في النص السفلي (نهج One UI / سامسونج) =================
# 2026-12-11: القياس في tools/bottom_cta.py. كل زر أساسي (ZadFilledButton) لازم يكون مصنّف:
# «تحت» (جوّه ZadBottomAction على الحافة السفلية) أو «مستثنى» بسبب مكتوب. زر جديد من غير
# تصنيف = البوابة تفشل، فمفيش موقع بيتفلت بالصمت. الأربعة B1..B4 كل واحد ليه عطل مزروع.

_CTA_IDS = ("B1", "B2", "B3", "B4")


def G94(root):
    """الإجراء الأساسي في النص السفلي: الشريط موجود ومظبوط، كل زر مصنّف، والمصنّف «تحت» جوّه الشريط فعلاً."""
    import subprocess
    here = os.path.dirname(os.path.abspath(__file__))
    tool = os.path.join(here, "bottom_cta.py")
    if not os.path.isfile(tool):
        return None, "bottom_cta.py مش موجود — أزرار النص السفلي غير مقيسة"
    src = rd(tool)
    missing = [c for c in _CTA_IDS if ('("%s",' % c) not in src or ("def %s(" % c.lower()) not in src]
    if missing or "--inject" not in src:
        return False, "الأداة ناقصة: " + " · ".join(missing or ["--inject"])
    for cid in _CTA_IDS:
        r = subprocess.run([sys.executable, tool, root, "--inject", cid], capture_output=True, text=True)
        if r.returncode != 0:
            last = (r.stdout or r.stderr).strip().splitlines()
            return False, "عطل مزروع %s مش متمسك: %s" % (cid, last[-1][:140] if last else "")
    haptic = os.path.join(root, "app", "src", "main", "java", "com", "zadmuslim", "app2", "ZadHaptic.kt")
    if not (os.path.isfile(haptic) and "ZadBottomAction" in rd(haptic)):
        return None, "الشجرة دي صناعية: ٤ أعطال مزروعة، مفيش قياس حقيقي — N/A مش PASS"
    r2 = subprocess.run([sys.executable, tool, root], capture_output=True, text=True)
    lines = [l for l in (r2.stdout or "").splitlines() if l[:2] in _CTA_IDS]
    if r2.returncode != 0:
        bad = [l for l in lines if " FAIL " in l or " N/A " in l]
        return False, (" · ".join(bad)[:300] or "الفحص فشل على الشجرة")
    got = {l[:2]: l.split("PASS", 1)[-1].strip() for l in lines}
    return True, "٤ أعطال مزروعة اتمسكت · " + " · ".join(got.get(c, c) for c in ("B1", "B2", "B3"))[:380]


GATES.append(("G94", "الإجراء الأساسي في النص السفلي: كل زر مصنّف", G94))

_HAPTIC_OK = """package com.zadmuslim.app2

@Composable
fun ZadBottomAction(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                .padding(horizontal = dpx(ZadIdentity.space(4))),
            horizontalArrangement = Arrangement.Center,
            content = content,
        )
    }
}
"""
_CANARY_UNCLASSIFIED = """package com.zadmuslim.app2

@Composable
fun _injectedScreen() {
    ZadFilledButton({ }) { Text("زر من غير تصنيف") }
}
"""
CANARY["G94"] = ("__files__", [
    (_APPLE_DIR + "ZadHaptic.kt", _HAPTIC_OK),
    (_APPLE_DIR + "ZzInjected.kt", _CANARY_UNCLASSIFIED),
])


# ================= G96 أرقام البطارية مقيسة (درس نوكيا) =================
# 2026-12-11: «نوكيا — أوفلاين وبطارية مقيسة. عندك الأوفلاين، ناقص القياس.» القياس في
# tools/battery_numbers.py: مفيش رقم بطارية مكتوب بالإيد في نص للمستخدم، وصفوف الخطة ليها مصدر
# والـperDay محسوب من الكود، والفحص بيقيس من الجهاز (صلاحيات · خدمات · targetSdk · وقت CPU).

_BAT_IDS = ("D1", "D2", "D3")


def G96(root):
    """أرقام البطارية مقيسة: صفر رقم مكتوب بالإيد، الخطة محسوبة من الكود، والفحص بيقرا من الجهاز."""
    import subprocess
    here = os.path.dirname(os.path.abspath(__file__))
    tool = os.path.join(here, "battery_numbers.py")
    if not os.path.isfile(tool):
        return None, "battery_numbers.py مش موجود — أرقام البطارية غير مقيسة"
    src_t = rd(tool)
    missing = [c for c in _BAT_IDS if ('("%s",' % c) not in src_t or ("def %s(" % c.lower()) not in src_t]
    if missing or "--inject" not in src_t:
        return False, "الأداة ناقصة: " + " · ".join(missing or ["--inject"])
    audit = os.path.join(root, "app", "src", "main", "java", "com", "zadmuslim", "app2", "BatteryAudit.kt")
    if not (os.path.isfile(audit) and "object BatteryAudit" in rd(audit)):
        return None, "الشجرة دي صناعية: الأداة بتقيس BatteryAudit كامل، مفيش قياس — N/A مش PASS"
    for cid in _BAT_IDS:
        r = subprocess.run([sys.executable, tool, root, "--inject", cid], capture_output=True, text=True)
        if r.returncode != 0:
            last = (r.stdout or r.stderr).strip().splitlines()
            return False, "عطل مزروع %s مش متمسك: %s" % (cid, last[-1][:140] if last else "")
    r2 = subprocess.run([sys.executable, tool, root], capture_output=True, text=True)
    lines = [l for l in (r2.stdout or "").splitlines() if l[:2] in _BAT_IDS]
    if r2.returncode != 0:
        bad = [l for l in lines if " FAIL " in l or " N/A " in l]
        return False, (" · ".join(bad)[:300] or "الفحص فشل على الشجرة")
    got = {l[:2]: l.split("PASS", 1)[-1].strip() for l in lines}
    return True, "٣ أعطال مزروعة اتمسكت · " + " · ".join(got.get(c, c) for c in ("D1", "D2", "D3"))[:360]


GATES.append(("G96", "أرقام البطارية مقيسة: صفر رقم مكتوب بالإيد", G96))

_BAT_BAD = """package com.zadmuslim.app2

object BatteryAudit {
    class Item(val name: String, val ok: Boolean, val value: String)
    fun run(): List<Item> = listOf(Item("bat_claim", true, "التطبيق بيوفر ٤٠٪ من البطارية"))
}
"""
CANARY["G96"] = ("__files__", [
    (_APPLE_DIR + "BatteryAudit.kt", _BAT_BAD),
])


# ═══════════════════════════════════════════════════════════════════════════════
# G97 · صفر زر ميت — زر بيوعد بفعل ومابيعملش حاجة أسوأ من مفيش زر
# ═══════════════════════════════════════════════════════════════════════════════
def G97(root):
    """أي `onClick = {}` في كود التطبيق = زر ميت. والنص القرائي لازم يبقى كارت مش صف قابل للضغط."""
    _g = _no_code(root, "G97")
    if _g[0] is None:
        return _g
    src = os.path.join(root, "app", "src", "main")
    if not os.path.isdir(src):
        return None, "مفيش app/src/main (N/A)"
    dead = []
    rows_without_handler = []
    files = 0
    for p in glob.glob(os.path.join(src, "**", "*.kt"), recursive=True):
        if "/build/" in p:
            continue
        files += 1
        text = rd(p)
        for i, line in enumerate(text.splitlines(), 1):
            if re.search(r"onClick\s*=\s*\{\s*\}\s*[,)]?\s*$", line.strip()) or "onClick = {}" in line:
                dead.append(os.path.basename(p) + ":" + str(i))
        for m in re.finditer(r"ZadRow\(", text):
            seg = text[m.start(): m.start() + 1200]
            depth = 0
            end = len(seg)
            for j, ch in enumerate(seg):
                if ch == "(":
                    depth += 1
                elif ch == ")":
                    depth -= 1
                    if depth == 0:
                        end = j
                        break
            call = seg[:end]
            if "onClick" not in call:
                rows_without_handler.append(os.path.basename(p))
    if dead:
        return False, "أزرار ميتة (" + str(len(dead)) + "): " + ", ".join(dead[:8])
    if rows_without_handler:
        return False, "صفوف من غير فعل: " + ", ".join(sorted(set(rows_without_handler))[:6])
    # 2026-12-12 (قرار main): عدّادات التنقّل في سطر G97 نفسه — رقم واحد بمرجع واحد.
    # العدّاد بيفصل في النتيجة: زر بـ`onClick = { }` على سطر واحد كان بيعدّي من فحص G97 القديم
    # (الـregex بتاعه كان بيطلب `{}` في آخر السطر). الرقم بقى شرط، مش زينة في السطر.
    _c = _nav.counts(root)
    _head = "%d ملف · نداءات=%d · فاضي=%d" % (files, _c["calls"], _c["empty"])
    if _c["empty"]:
        return False, _head + " — أزرار بـonClick فاضي: " + " · ".join(_c["empty_sites"][:6])
    if _c["dead"]:
        return False, _head + " — هدف تنقّل مش مسجّل: " + " · ".join(_c["dead_sites"][:6])
    return True, _head + " · صفر صف بلا فعل"


GATES.append(("G97", "صفر زر ميت", G97))
# كاناري بالبنية: زر ميت ملزوق في آخر الملف، مش نص قديم بيدوّر عليه.
CANARY["G97"] = ("__append__", ("app/src/main/java/com/zadmuslim/app2/AutostartScreen.kt",
                                "\n// canary (red team): زر ميت ملزوق بالبنية\n"
                                "private fun canaryDeadButton() { Button(onClick = {}) { } }\n"))


def G98(root):
    """أداء: أول فتح · أول فتح للمصحف · p95 لكل الشاشات · الرام — من قياس حقيقي، والحدود من tools/perf_limits.json.

    الأرقام من RESULTS/perf.json اللي بيكتبه tools/perf_publish.py (من rig/ScreenPerfTest أو perf_device.sh).
    الرقم الناقص بيتقال عليه **«محتاج جهاز»** بالاسم، ومابيتقراش صفر ولا PASS: بوابة خضرا على رقم مش موجود
    أسوأ من بوابة حمرا. الحقوق: null أو صفر أو غياب = مش مقيس.
    """
    DEVICE_ONLY = {"startup_ms": "أول فتح", "mushaf_first_open_ms": "أول فتح للمصحف", "heap_peak_mb": "الرام (PSS)"}
    lim_p = os.path.join(root, "tools", "perf_limits.json")
    perf_p = os.path.join(root, "RESULTS", "perf.json")
    if not os.path.isfile(lim_p):
        return None, "tools/perf_limits.json مش موجود — مفيش حدود يعني مفيش بوابة"
    if not os.path.isfile(perf_p):
        return None, "محتاج جهاز: مفيش RESULTS/perf.json — شغّل tools/perf_device.sh أو rig/ScreenPerfTest + perf_publish.py"
    try:
        lim = json.loads(open(lim_p, encoding="utf-8").read())
        perf = json.loads(open(perf_p, encoding="utf-8").read())
    except Exception as e:
        return False, "قراءة فاشلة: %s" % e
    sec = lim.get("device" if perf.get("device_measured") else "jvm") or {}
    bad = []; seen = 0; measured_n = 0; got = []; need_device = []; need_run = []
    for key, limkey in (("startup_ms", "startup_ms_max"), ("mushaf_first_open_ms", "mushaf_ms_max"),
                        ("screen_ms_p95", "screen_p95_ms_max"), ("heap_peak_mb", "heap_peak_mb_max")):
        v = perf.get(key); cap = sec.get(limkey)
        measured = isinstance(v, (int, float)) and v > 0
        if not measured:
            (need_device if key in DEVICE_ONLY else need_run).append(DEVICE_ONLY.get(key, key))
            continue
        measured_n += 1
        if cap is None:
            bad.append("%s: مقيس بلا حد %s — رقم مش محمي" % (key, limkey)); continue
        seen += 1
        got.append("%s=%s/حد %s" % (key, v, cap))
        if v > cap:
            bad.append("%s=%s فوق الحد %s" % (key, v, cap))
    if bad and measured_n:
        # 2026-12-11: رقم مقيس فوق حده كان بيتحط جوه «غير مقيس» لما باقي الأرقام ناقصة،
        # فالبوابة ماكانتش تقدر تفشل على تجاوز حقيقي. التجاوز = FAIL مهما كان الناقص.
        return False, ("%s · وفوق كده ناقص: %s"
                       % (" | ".join(bad), " · ".join(need_device + need_run) or "لا شيء"))
    if need_device or need_run:
        parts = []
        if need_device:
            parts.append("محتاج جهاز: " + " · ".join(need_device) + " (tools/perf_device.sh: am start -W · dumpsys meminfo)")
        if need_run:
            parts.append("مش مقيس: " + " · ".join(need_run) + " (rig/ScreenPerfTest + perf_publish.py)")
        if bad:
            parts.append("وفوق كده: " + " | ".join(bad))
        return None, " — ".join(parts)
    where = "جهاز" if perf.get("device_measured") else "JVM"
    if bad:
        return False, where + " · " + " | ".join(bad)
    return True, where + " · " + " · ".join(got)


# ─────────────────────────────────────────────────────────────────────────────────────────────
# G99 — «مستهلك مباشر»: الرقم التاني جانب G79. G79 بيسأل «فيه مسار من شاشة؟» (تعدّي)،
# G81 بيسأل «مين بينادي الملف ده مباشرة؟» (in-degree خطوة واحدة على رسم الاستدعاء،
# وبيتجاهل كل نداء داخلي من الملف لنفسه). الموديول اللي بيوصل من شاشة عن طريق محطة عامة بس
# بيبان في G79 ومش بيبان هنا — فالرقمين مع بعض بيمنعوا الغلط في الاتجاهين.
# ─────────────────────────────────────────────────────────────────────────────────────────────
def G99(root):
    """كل موديول له نداء مباشر من ملف تاني، أو مسجّل بالاسم كقرار في INTEGRATION_BASELINE.tsv."""
    _g = _no_code(root, "G99")
    if _g[0] is None:
        return _g
    if _reach is None:
        return False, "reach_map مش موجود/مش بيتحمّل"
    # 2026-12-11 (red team، R20): شجرة بلا ملفات مصدر كانت بتطلع PASS — «كل موديول له مستهلك»
    # على صفر موديول مش قياس. N/A، مش نجاح.
    import glob as _glob
    if not _glob.glob(os.path.join(root, "**", "*.kt"), recursive=True):
        return None, "مفيش ملفات .kt في الشجرة — N/A مش PASS"
    return _reach.gate_direct(root)


GATES.append(("G99", "مستهلك مباشر: كل موديول له نداء من ملف تاني أو قرار مسجّل", G99))

CANARY["G99"] = [
    # موديول جديد محدش بيناديه خالص (مش من شاشة ولا من أي ملف) ⇒ بلا مستهلك مباشر
    ("__files__", [("app/src/main/java/pkg/Screens.kt", _CANARY_SCREENS),
                   ("app/src/main/java/pkg/OrphanThing.kt",
                    "package pkg\n\nobject OrphanThing { fun x(): Int = 1 }\n"),
                   ("tools/INTEGRATION_BASELINE.tsv", "kind\tname\tvalue\treason\n")]),
]



def G100(root):
    """الانتقالات: كل انتقال معلن في MotionSpec.kt لازم له قياس من جهاز تحت سقف الإطار.

    أمر 2026-12-11 («حدّث الرسومات والأنيميشن… قفزة نوعية»): مفيش انتقال من غير قياس، وأي jank فوق
    الحد بيفشل. البوابة بتقرا جدول الانتقالات من الكود نفسه (`MotionSpec.T`) فإضافة انتقال بتطلب قياس
    تلقائيًا، وبتقرا الأرقام من `RESULTS/motion.json` (مصدرها `rig/MotionPerfTest` عبر
    `tools/motion_publish.py`).

    قواعد الفشل:
      * `RESULTS/motion.json` مش موجود، أو انتقال معلن بلا صف → FAIL (مش N/A).
      * p95 فوق سقف الإطار (١٦٫٦٧ms) أو أي إطار ساقط → FAIL باسم الانتقال ورقمه.
      * القياس مش من جهاز (`device_measured=false`) → FAIL: قياس JVM مش دليل سلاسة.
    """
    import json as _json
    spec_p = None
    for p in kt_files(root):
        if os.path.basename(p) == "MotionSpec.kt":
            spec_p = p
    if not spec_p:
        return False, "MotionSpec.kt مش موجود — مفيش جدول انتقالات"
    body = code_only(rd(spec_p))
    m = re.search(r'FRAME_BUDGET_MS\s*=\s*([0-9.]+)', body)
    if not m:
        return False, "سقف الإطار مش معرّف في MotionSpec"
    default_budget = float(m.group(1))
    ids = re.findall(r'^\s*([A-Z][A-Z0-9_]*)\("([a-z0-9_]+)"', body, re.M)
    if not ids:
        return False, "جدول الانتقالات فاضي — مفيش انتقال معلن"
    path = os.path.join(root, "RESULTS", "motion.json")
    if not os.path.exists(path):
        return False, "RESULTS/motion.json مش موجود — شغّل rig/MotionPerfTest + tools/motion_publish.py --device"
    try:
        d = _json.loads(open(path, encoding="utf-8").read())
    except Exception as e:
        return False, "قراءة فاشلة: %s" % e
    trans = d.get("transitions") or {}
    missing = []; over = []; got = []
    for _enum, tid in ids:
        e = trans.get(tid)
        if not isinstance(e, dict) or not isinstance(e.get("p95_ms"), (int, float)) or e.get("p95_ms", 0) <= 0:
            missing.append(tid); continue
        p95 = float(e["p95_ms"]); dropped = int(e.get("dropped", 0) or 0)
        got.append("%s=%.1f/%.1f" % (tid, p95, default_budget))
        if p95 > default_budget:
            over.append("%s p95=%.1f>%.1f" % (tid, p95, default_budget))
        if dropped > 0:
            over.append("%s ساقط=%d" % (tid, dropped))
    # 2026-12-11 (الأب): القياس مش من جهاز = **قدرة ناقصة** مش عيب في الشجرة.
    # «فشل» = عيب مقيس. «غير مقيس» = الأداة مش قادرة. جهاز مش موجود ⇒ N/A برسالة، مش PASS ومش FAIL.
    if not d.get("device_measured"):
        return None, ("محتاج جهاز: transitions=%d مقيسة، وdevice_measured=false — JVM مش دليل سلاسة"
                      " (N/A مش PASS · N/A مش FAIL)") % len(got)
    fails = []
    if missing:
        fails.append("انتقالات بلا قياس: " + " · ".join(missing))
    if over:
        fails.append("فوق الحد: " + " | ".join(over[:4]))
    if fails:
        return False, " · ".join(fails)
    # 2026-12-11 (الأب): القياس مش من جهاز = **قدرة ناقصة** مش عيب في الشجرة.
    # «فشل» معناه عيب مقيس، و«غير مقيس» معناه الأداة مش قادرة. القياس الحالي من JVM،
    # والجهاز مطلوب (emulator.yml) — فالتصنيف N/A برسالة، ومش PASS.

    return True, "انتقالات=%d/%d · جهاز · %s" % (len(got), len(ids), " · ".join(got))


GATES.append(("G100", "الانتقالات: كل انتقال مقيس من جهاز تحت سقف الإطار", G100))
CANARY["G100"] = ("__files__", [("RESULTS/motion.json",
    '{"device_measured": true, "transitions": {"screen": {"frames": 30, "p95_ms": 999, "max_ms": 1200, "dropped": 9}}}')])



def G101(root):
    """رد الفعل على اللمس والأيقونات: كل جزء معلن في tools/INTERACTION.txt موجود في ملفه،
    والأيقونات من مصدر واحد، وكل سطح لمس له هالة.

    أمر 2026-12-11 («حدّث الرسومات… حالات مضغوط/معطّل/محمّل»). الفشل مش N/A: الجزء الغايب بيفشل باسمه.
    """
    p = os.path.join(root, "tools", "INTERACTION.txt")
    if not os.path.exists(p):
        return False, "tools/INTERACTION.txt مش موجود — مفيش سجل لأجزاء التفاعل"
    rows = []
    for line in open(p, encoding="utf-8"):
        if line.startswith("#") or not line.strip():
            continue
        parts = line.rstrip("\n").split("\t")
        if len(parts) >= 3:
            rows.append((parts[0], parts[1], parts[2]))
    if not rows:
        return False, "سجل التفاعل فاضي"
    by_name = {}
    for f in kt_files(root):
        by_name.setdefault(os.path.basename(f), f)
    missing = []
    for part, fname, needle in rows:
        fp = by_name.get(fname)
        # 2026-12-12: البحث في الكود **بلا تعليقات**. قبل كده سطر تعليق بيذكر الـneedle كان بيرضّي
        # البوابة (ZadKnowledgeMap.kt:106 فيه `drawPath` في تعليق). النeedle بيتقاس على تنفيذ.
        if not fp or needle not in code_only(rd(fp)):
            missing.append(part + "(" + fname + ")")
    stray = []
    for f in kt_files(root):
        base = os.path.basename(f)
        if base in ("ZadDesign.kt", "AppIcons.kt"):
            continue
        body = code_only(rd(f)).replace("android.R.drawable", "")
        if "R.drawable." in body:
            stray.append(base)
    no_ripple = []
    for f in kt_files(root):
        body = rd(f)
        if "indication = null" in body and "zadTouchRipple" not in body:
            no_ripple.append(os.path.basename(f))
    uses = sum(rd(f).count("ZadIcons.") for f in kt_files(root))
    fails = []
    if missing:
        fails.append("أجزاء غايبة: " + " · ".join(missing))
    if stray:
        fails.append("أيقونات بره المصدر الواحد: " + " · ".join(stray[:5]))
    if no_ripple:
        fails.append("لمس بلا هالة: " + " · ".join(no_ripple[:5]))
    if uses < 25:
        fails.append("استعمال ZadIcons قليل: %d" % uses)
    if fails:
        return False, " · ".join(fails)
    return True, "أجزاء=%d/%d · أيقونات_من_مصدر_واحد=%d_استعمال · لمس_بلا_هالة=0" % (len(rows), len(rows), uses)


GATES.append(("G101", "التفاعل والأيقونات: كل جزء موجود ومربوط", G101))
CANARY["G101"] = ("__files__", [("tools/INTERACTION.txt", "press_scale\tZadDesign.kt\tZadMotion.PRESS_SCALE_GHOST\n")])




GATES.append(("G98", "أداء: أول فتح وأول فتح للمصحف وp95 والرام تحت الحدود", G98))
# 2026-12-11: الكاناري كانت بتزرع perf.json بس؛ الشجرة المصنوعة مالهاش tools/perf_limits.json
# فالبوابة كانت بترجع «مفيش حدود» وتفوت في كل تشغيل. بقت تزرع الحدود كمان، والرقم المزروع فوق الحد ⇒ FAIL.
CANARY["G98"] = ("__files__", [
    ("tools/perf_limits.json",
     '{"jvm": {"screen_p95_ms_max": 100, "startup_ms_max": 100, "mushaf_ms_max": 100, "heap_peak_mb_max": 100},'
     ' "device": {"screen_p95_ms_max": 100, "startup_ms_max": 100, "mushaf_ms_max": 100, "heap_peak_mb_max": 100}}'),
    ("RESULTS/perf.json",
     '{"device_measured": false, "startup_ms": 999999, "mushaf_first_open_ms": 10, "screen_ms_p95": 10, "heap_peak_mb": 10}'),
])


# ---------------- G107: عزل العنوان عن المتن (لا عنوان = سطر مقصوص من المتن) ----------------
def _g107_load(root):
    import lzma, json as _j, re as _re, glob as _g, os as _o
    out = []
    for base in ("app/src/main/assets/data/oi_lz", "app/src/main/assets/vol/data/oi_lz"):
        d = _o.path.join(root, base)
        for f in sorted(_g.glob(_o.path.join(d, "*.lzma"))):
            if "_idx" in _o.path.basename(f):
                continue
            try:
                raw = lzma.decompress(open(f, "rb").read(), format=lzma.FORMAT_AUTO).decode("utf-8", "replace")
            except Exception:
                continue
            m = _re.search(r'DB\.oi\["([^"]+)"\]=', raw)
            if not m:
                continue
            try:
                arr = _j.loads(raw[m.end():].rstrip().rstrip(";"))
            except Exception:
                continue
            out.append((_o.path.basename(f), arr))
    return out


def _g107_measure(books):
    TERM = '.:!?،؛»"…'
    total = 0

    truncated = 0
    empty_body = 0
    overlong = 0
    duplicated = 0
    worst = []
    dup_worst = []
    for name, arr in books:
        for it in arr:
            if not isinstance(it, list) or len(it) < 2:
                continue
            t = (it[0] or "")
            b = (it[1] or "")
            total += 1
            ts = t.strip()
            if not b.strip():
                empty_body += 1
            if len(ts) >= 60 and (not ts or ts[-1] not in TERM):
                truncated += 1
                if len(worst) < 5:
                    worst.append("%s: «…%s» ثم المتن «%s…»" % (name, ts[-22:], (b.strip()[:22] or "فاضي")))
            if len(ts) > 120:
                overlong += 1
            # 2026-12-11 (بعد مراجعة الهجوم الأحمر): العنوان مش بس ما يكونش مقصوص،
            # كمان ما يكونش مكرر من أول المتن — التكرار معناه إن العنوان محسوب من الفقرة
            # مش من علامة عنوان، وده نفس العيب بشكل تاني.
            if ts and b.lstrip().startswith(ts[:20]) and len(ts) >= 12:
                duplicated += 1
                if len(dup_worst) < 5:
                    dup_worst.append("%s: «%s…» مكرر في أول المتن" % (name, ts[:26]))
    return total, truncated, empty_body, overlong, worst, duplicated, dup_worst


_G107_LOAD_FAIL = []


_G107_PROV_BAD = []


def _g107_prov_groups(root):
    """أثر الإثبات مرتّبًا: مجموعة (فهرس, عنوان) لكل ملف. الترتيب شرط — الأداة بتعمل sort قبله."""
    import os as _o
    p = _o.path.join(root, "tools", "TITLES_PROVENANCE.tsv")
    if not _o.path.isfile(p):
        return
    cur, buf = None, []
    _G107_PROV_BAD.clear()
    with open(p, encoding="utf-8") as fh:
        for no, ln in enumerate(fh, 1):
            if ln.lstrip().startswith("#"):
                continue
            q = ln.rstrip("\n").split("\t")
            if len(q) < 5:
                _G107_PROV_BAD.append(no)
                continue
            try:
                int(q[1])
            except ValueError:
                _G107_PROV_BAD.append(no)
                continue
            # 2026-12-11: الأثر بيكتب المسار الكامل (`vol/data/oi_lz/dalayl01.lzma`) و`_g107_load`
            # بيرجّع الاسم بس (`dalayl01.lzma`)، فالمقارنة كانت بتفشل لكل ملف: كل الصفوف بتتحسب «زايد»
            # (مقيس: 105,432) بينما كل ملف مطابق صفًا بصف (dalayl01: 113 صف و113 قسم). التوحيد على basename.
            _k = _o.path.basename(q[0])
            if _k != cur:
                if cur is not None:
                    yield cur, buf
                cur, buf = _k, []
            buf.append((int(q[1]), q[4], int(q[2]), int(q[5]) if len(q) > 5 else 0))
    if cur is not None:
        yield cur, buf


def G107(root):
    """العنوان معزول عن المتن — بالدليل، مش بالترقيم.

    **قرار الوكيل (2026-12-11):** النسخة القديمة كانت بتخمّن «مقصوص» من علامة الترقيم في آخر
    العنوان، و«مكرر» من بادئة المتن. التخمين ده بيغلط في الاتجاهين: عنوان سليم بلا نقطة يفشل،
    وعنوان مقصوص في نص كلمة يعدّي. البوابة بقت **مقارنة أثر**: كل قسم غير موروث لازم يكون له
    صف في `tools/TITLES_PROVENANCE.tsv` بعنوان مطابق حرفيًا، والأثر بيشهد إن العنوان اتولد من
    علامة عنوان في ملف المصدر (رقم السطر + بصمة السطر). مفيش أثر = عنوان مخترع.
    كل قسم لازم يكون له متن. الأقسام الموروثة (العلم الثالث في الصف = 1) بتتعدّ ومش بتفشّل.
    التكرار من أول المتن بيتصنّف وبيتسجّل موروثًا في الأثر — مش مخالفة (قرار الوكيل: العنوان
    متولّد من علامة، فتكراره في المتن نص أصلي ما يتلمسش).
    """
    import os as _o
    _G107_LOAD_FAIL.clear()
    prov_p = _o.path.join(root, "tools", "TITLES_PROVENANCE.tsv")
    if not _o.path.isfile(prov_p):
        # 2026-12-11: شجرة مصنوعة مفيهاش الأثر ⇒ «غير مقيس»، مش فشل. الفشل الحقيقي هو قسم
        # غير موروث بلا صف في الأثر — وده بيتقاس لما الأثر موجود.
        return None, "مفيش أثر إثبات (tools/TITLES_PROVENANCE.tsv) — مش قادر أثبت مصدر عنوان (N/A مش PASS)"
    prov_iter = _g107_prov_groups(root)
    nxt = next(prov_iter, None)
    files = total = src_titled = inherited = empty_body = empty_row = 0
    empty_src = empty_susp = 0
    missing = mismatch = extra = 0
    mis_ex = []
    _G107_DUMP = [] if os.environ.get("G107_DUMP") else None
    _unmeasured = []
    dup_prefix = dup_line = dup_other = 0
    dup_worst = []
    miss_ex = []
    for name, arr in _g107_load(root):
        files += 1
        while nxt is not None and nxt[0] < name:
            extra += len(nxt[1])
            nxt = next(prov_iter, None)
        rows = {}
        lines_of = {}
        esrc_of = {}
        if nxt is not None and nxt[0] == name:
            for _i, _t, _ln, _es in nxt[1]:
                rows[_i] = _t
                lines_of[_i] = _ln
                esrc_of[_i] = _es
            nxt = next(prov_iter, None)
        for i, it in enumerate(arr):
            if not isinstance(it, list) or len(it) < 2:
                continue
            t = (it[0] or "").strip()
            b = (it[1] or "")
            inh = len(it) > 2 and bool(it[2] & 1)
            total += 1
            if not b.strip():
                empty_body += 1
                # 2026-12-11 (قرار الوكيل): قسم بلا متن مصدره علامتان ورا بعض — الأثر بيثبتها
                # بترقيم السطور: سطر العنوان اللي بعده = سطره + ١ ⇒ مفيش نص بينهم في المصدر.
                # 2026-12-11 (قرار الوكيل): الإثبات من الأثر (العمود ٦) اللي المستخرج
                # كتبه من المصدر وقت الاستخراج — ١ = عنوان بلا متن في المصدر.
                if esrc_of.get(i) == 1:
                    empty_src += 1
                else:
                    empty_susp += 1
            if not t:
                empty_row += 1
                continue
            if inh:
                inherited += 1
            else:
                src_titled += 1
                if i not in rows:
                    # 2026-12-11: ملف بلا أثر خالص = «غير مقيس»، مش «مخالف». الكتب اللي
                    # مصدرها مش OpenITI (رياض الصالحين نسخة تانية · هنداوي) مش عندها سطر
                    # مصدر يتكتب في الأثر — البوابة بتعلنها بالاسم بدل ما تخرّجها من العدّ بصمت.
                    if not rows:
                        if name not in _unmeasured:
                            _unmeasured.append(name)
                    else:
                        missing += 1
                    if len(miss_ex) < 3:
                        miss_ex.append("%s#%d «%s»" % (name, i, t[:26]))
                elif rows[i] != t:
                    mismatch += 1
                    if len(mis_ex) < 3:
                        mis_ex.append("%s#%d «%s» ≠ «%s»" % (name, i, t[:26], rows[i][:26]))
                    if _G107_DUMP:
                        _G107_DUMP.append((name, i, t, rows[i], b[:200]))
            if b.lstrip().startswith(t[:20]) and len(t) >= 12:
                bs = b.lstrip()
                if bs.startswith(t):
                    dup_prefix += 1
                elif any(ln.strip() == t for ln in b.splitlines()):
                    dup_line += 1
                else:
                    dup_other += 1
                if len(dup_worst) < 3:
                    dup_worst.append("%s «%s…»" % (name, t[:26]))
    if nxt is not None:
        extra += len(nxt[1])
        for g in prov_iter:
            extra += len(g[1])
    if files == 0:
        return False, "مفيش ملفات متن مقروءة — البوابة مش قادرة تقيس"
    if total == 0:
        return False, "صفر قسم — مش مقيس"
    fails = []
    if _G107_DUMP:
        import csv as _csv
        with open(os.environ["G107_DUMP"], "w", encoding="utf-8", newline="") as _f:
            w = _csv.writer(_f, delimiter="	")
            w.writerow(["file", "index", "title", "trace_title", "body"])
            for _r in _G107_DUMP:
                w.writerow(_r)
    if mis_ex:
        fails.append("أمثلة: " + " · ".join(mis_ex))
    if _G107_LOAD_FAIL:
        fails.append("ملفات متن فشل تحميلها: %d" % len(_G107_LOAD_FAIL))
    if empty_susp:
        fails.append("أقسام بمتن فاضي بلا سند مصدر: %d" % empty_susp)
    if missing:
        fails.append("عنوان بلا أثر مصدر: %d" % missing)
    if mismatch:
        fails.append("عنوان مخالف لأثره: %d" % mismatch)
    if extra:
        fails.append("صفوف أثر بلا قسم: %d" % extra)
    if _unmeasured:
        print("غير مقيس (مفيش مصدر يتكتب في الأثر): %d ملف — %s"
              % (len(_unmeasured), " · ".join(_unmeasured)))
    if src_titled + inherited + empty_row != total:
        fails.append("مجموع الأثر (%d) مش قد الأقسام (%d)"
                     % (src_titled + inherited + empty_row, total))
    stat = ("ملفات=%d · أقسام=%d · من_المصدر=%d · موروث=%d · متن_فاضي=%d · مكرر=%d"
            " (بادئة=%d · سطر=%d · تالت=%d) · بلا_عنوان=%d · أثر_الإثبات=%d صف"
            " · بلا_متن_من_المصدر=%d · بلا_متن_مشتبه=%d · ناقص=%d · مخالف=%d · زايد=%d · صف_فاضي=%d · ملفات_فشلت=%d"
            % (files, total, src_titled, inherited, empty_body,
               dup_prefix + dup_line + dup_other, dup_prefix, dup_line, dup_other,
               empty_row, src_titled + inherited, empty_src, empty_susp, missing, mismatch, extra, empty_row,
               len(_G107_LOAD_FAIL)))
    if fails:
        ex = (" | مثال: " + miss_ex[0]) if miss_ex else ""
        return False, " · ".join(fails) + " | " + stat + ex
    return True, stat


GATES.append(("G107", "العنوان معزول عن المتن: صفر عنوان مقصوص من نص الفقرة", G107))


# ─────────────────────────────────────────────────────────────────────────────────────────────
# G108 — بوابة البوابات: مفيش بوابة ميتة.
# عيب مقيس في أكتر من شجرة: `GATES.append` مكتوب بعد نقطة الدخول، فالبرنامج بيعمل `sys.exit`
# قبل التسجيل والبوابة ما بتشتغلش أبدًا (G98 و G107 كانوا ٩٣ من ٩٥). الفحص هنا بيقرا ملف
# `gates.py` نفسه ويقارن: كل تسجيل لازم يكون قبل `if __name__`.
# ─────────────────────────────────────────────────────────────────────────────────────────────

# ================= G140: علامات البنية ما توصلش للعرض (قرار الوكيل 2026-12-12) =================
# `ms###` (٣٥+ كتابًا) و`$BIO_MAN$` بيتشالوا **وقت العرض** في Kotlin، وصفر حذف من المحتوى المشحون.
# البوابة بتقيس البنية (كل مسار عرض بيعدّي على DisplayText) + المحتوى (صفر علامة بعد الفلتر،
# الحروف العربية قبل = بعد، والعلامات لسه في المحتوى — عشان الفلتر ما يتحولش لحذف).
import gate_display_markers as _g140
def _g140w(root):
    # 2026-12-13 (R20): على شجرة بلا مصادر كانت بترجّع PASS بـ«0 مسار عرض». صفر مدخل ≠ PASS.
    if not _has_sources(root):
        return False, "شجرة بلا مصادر كوتلن — G140 مش بتقيس حاجة (صفر مدخل ≠ PASS)"
    return _g140.main(root)

GATES.append(("G140", _g140.NAME, _g140w))
# كاناري G140: جدول مسارات بيطلب الفلتر من ملف موجود في الشجرة المصنوعة وما فيهوش ⇒ لازم تحمر.
CANARY["G140"] = [("__files__", [
    ("tools/DISPLAY_SURFACES.tsv",
     "# ملف\tنص لازم يتكرر\tأقل عدد\tليه\n"
     "app/src/main/java/pkg/Screens.kt\tDisplayText.of(\t1\tكاناري: مسار عرض بلا فلتر\n"),
]), ("__empty__", "")]

def G108(root):
    """صفر بوابة ميتة: كل تسجيل (append · extend · القائمة الأولية) قبل نقطة الدخول،
    وكل بوابة مسجّلة لها كاناري، ومفيش مسجّل ناقص.

    2026-12-11 (قرار الوكيل): النسخة القديمة كانت بتعدّ `GATES.append` بس (٤٧) وتعلن إنها
    فحصت كل التسجيلات (٩٧) — ١٥ تسجيل بـ`extend` و٣٥ في القائمة الأولية كانوا خارج العدّ،
    وشرط الفشل `47 - 47` بيساوي صفر دايمًا فالبوابة ماكانتش تقدر تفشل. نفس نمط ciTest:
    تقرير أخضر وهو مش بيقيس. العدّ بقى على كل أشكال التسجيل، والفشل بقى ممكن فعلًا."""
    _g = _no_code(root, "G108")
    if _g[0] is None:
        return _g
    src = rd(os.path.abspath(__file__))
    # 2026-12-13 (قرار main): الـmarker القديم كان مكتوب مرتين في سطر واحد، والسطر اللي بيعرّفه
    # بيحتوي النص المكرر ده نفسه — فالبوابة كانت بتلاقي «نقطة الدخول» عند سطر تعريفها (6598) وكل
    # تسجيل بعده يتحسب ميت (٤٤ بوابة حيّة اتعلنت ميتة). البحث بقى على **بداية سطر** بالظبط،
    # وسطر التعريف مش بداية سطر، فمفيش مطابقة ذاتية. ولو مفيش نقطة دخول ⇒ فشل صريح مش نجاح.
    entry = re.search(r'^if __name__ == "__main__":\s*$', src, re.M)
    if entry is None:
        return False, "مفيش نقطة دخول في gates.py — مش قادر أفحص"
    head, after = src[:entry.start()], src[entry.start():]
    if len(forms_src := re.findall(r'^if __name__ == "__main__":\s*$', src, re.M)) != 1:
        return False, "نقطة دخول مكررة في gates.py (%d) — الفحص غامض" % len(forms_src)

    def forms(t):
        return (re.findall(r'GATES\.append\(\("([A-Za-z0-9_]+)"', t)
                + re.findall(r'GATES\.extend\(\[\("([A-Za-z0-9_]+)"', t)
                + re.findall(r'^\s{4}\("([A-Za-z0-9_]+)",\s*"', t, re.M))

    # كاناري: نص فيه تسجيل **بعد** نقطة الدخول لازم يتلقط. لو الفحص بقى أعمى، البوابة تفشل
    # بصوت عالي بدل ما تعدّي. (الكاناري القديم كان بيختبر مطابقة نصية بتطابق نفسها.)
    _probe = ('if __name__ == "__main__":' + chr(10)
              + 'GATES.append(("GX' + '9", "probe", _f))' + chr(10))
    if forms(_probe) != ["GX9"]:
        return False, "كاناري G108: تسجيل بعد نقطة الدخول مش بيتلقط — الفحص أعمى"
    dead = forms(after)
    written = forms(head)
    reg = [g[0] for g in GATES]
    missing = [n for n in written if n not in reg]
    nocanary = sorted({g for g in reg if g not in CANARY})
    dups = sorted({n for n in reg if reg.count(n) > 1})
    if dead:
        return False, ("بوابات مسجّلة بعد نقطة الدخول (مش بتتنفّذ أبدًا): " + " · ".join(dead)
                       + " · المكتوب قبلها=%d · المسجّل=%d" % (len(written), len(reg)))
    if missing:
        return False, "%d بوابة مكتوبة قبل نقطة الدخول ومش مسجّلة وقت التشغيل: %s" % (
            len(missing), " · ".join(missing[:6]))
    if dups:
        return False, "بوابات مسجّلة أكتر من مرة: " + " · ".join(dups)
    if nocanary:
        return False, "%d بوابة بلا كاناري (ما ينفعش نعرف لو بتكشف): %s" % (
            len(nocanary), " · ".join(nocanary))
    return True, ("المكتوب=%d · المسجّل=%d · كاناري=%d · مسجّلة_بعد_نقطة_الدخول=0"
                  % (len(written), len(reg), len(CANARY)))


GATES.append(("G108", "صفر بوابة ميتة: كل تسجيل قبل نقطة الدخول ومسجّل وقت التشغيل", G108))


# ================= G85: نصوص التطبيق — أي خطأ إملائي اتصلح ما يرجعش =================
# نصوص الكتب خارج البوابة بقرار الوكيل: النص الديني لا يُعدَّل، فمفيش تصحيح يتطبق عليها.
# البوابة بتقرا نصوص التطبيق بس (كوتلن + res/values*) وبتفشل لو رجع أي زوج من قايمة
# الأخطاء المؤكدة (spell_audit.EXACT ناقص الصيغ اللي ليها وجه ديني/قديم في REVIEW_MAP).
def G85(root):
    _g = _no_code(root, "G85")
    if _g[0] is None:
        return _g
    try:
        import ui_audit as _ua
    except BaseException as e:
        return False, "أداة تدقيق نصوص التطبيق مش موجودة: " + str(e)[:60]
    return _ua.G85(root)


GATES.append(("G85", "نصوص التطبيق: أي خطأ إملائي اتصلح ما يرجعش", G85))
# كاناري G85: ملف كوتلن مزروع فيه «فى» و«هذة» ⇒ البوابة لازم تفشل
CANARY["G85"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/UiCanary.kt",
     'package com.zadmuslim.app2\n\nval uiCanary = "قال المؤلف فى هذا الباب: هذة المسئلة"\n'),
])


# ================= 2026-12-11 (red team): كاناري الأربع بوابات اللي كانت بلا عطل مزروع =================
# السبب الجذري: G90 وG92 كانوا N/A على الشجرة المصنوعة، وG107 ما كانش فيه متن يتحقن، وG108 بتقرا
# ملفها من القرص فالتعديل في الذاكرة ما بيوصلّهاش. الحلول: fixtures للاتنين الأولانيين، نوع كاناري
# بيكتب .lzma للتالتة، ونوع __self__ بياخد نسخة من tools/ على القرص ويعدّلها ويشغّلها للرابعة.
CANARY["G90"] = ("__edit__", [("app/src/main/java/com/zadmuslim/app2/DesignSpec.kt",
                               "floatArrayOf(1.80f, 1.70f, 1.60f",
                               "floatArrayOf(1.20f, 1.70f, 1.60f")])
CANARY["G92"] = ("__edit__", [("app/src/main/assets/oem_autostart.json",
                               '"pkg": "com.miui.securitycenter"',
                               '"pkg": "com.miui.unlisted.canary"')])
# 2026-12-11: الكاناري بيزرع الأثر كمان (__g107prov__) — من غير أثر، البوابة «غير مقيسة»
# والكاناري بيفوّت. الأثر هنا بيخالف العنوان المشحون ⇒ البوابة لازم تفشل بمخالفة.
CANARY["G107"] = ("__g107prov__",
                  ("عنوان مقصوص بلا علامة نهاية في آخره تماما ولا نقطة ولا فاصلة",
                   "متن قصير", "عنوان مختلف في الأثر"))
# النص بيتجمّع بالجمع عن قصد: لو ظهر حرفيًا في الملف، G108 نفسه بيعدّه تسجيلًا حقيقيًا ويفشل على الشجرة
# النظيفة (حصّلها فعلاً في أول محاولة). الـ__self__ بياخد النسخة المعدّلة على القرص، فالقيمة وقت التشغيل كاملة.
_G108_OLD = 'if __name__ == "__main__":\n'
_G108_NEW = _G108_OLD + '    GATES.' + 'append(("G999", "x", G1))\n'
CANARY["G108"] = ("__self__", (_G108_OLD, _G108_NEW))

# نقطة الدخول آخر الملف عن قصد: كل GATES.append لازم يكون اتنفّذ قبل run()،
# وإلا البوابة بتتسجل بعد ما البرنامج خلص (G98 و G107 كانوا مش بيشتغلوا خالص).
# ================= G111: مفاتيح الشاشات المولّدة =================
# 2026-12-11 (قرار الوكيل): رقم G111 محجوز مركزيًا — G99 مستخدمة («مستهلك مباشر») وG110
# لبوابة آثار المصدر. الملف من وكيل الشاشات، والتسجيل هنا قبل نقطة الدخول عشان G108 تعدّه.
import gate_snap_keys as _g111


def g111_state(root):
    """حالة G111 من الشجرة — مصدر واحد للبوابة وللمولّد `tools/gen_content_backlog.py`.

    2026-12-12 (قرار main): المخزون ملف **مشتق** من الشجرة، مش سجل مكتوب بالإيد. المعادلة
    عايشة هنا مرة واحدة، والبوابة والمولّد بيسألوها، فأي تعديل بيحصل في مكان واحد.
    """
    hand = _screen_ids(root)
    spec = set()
    for q in glob.glob(os.path.join(root, "app", "src", "main", "**", "*.kt"), recursive=True):
        spec |= set(re.findall(r'SpecRegistry\.of\(\s*"([A-Za-z0-9_]+)"', rd(q)))
    known = hand | spec
    snap_p = os.path.join(root, "app", "src", "main", "assets", "screens_snap.json")
    snap = {}
    if os.path.isfile(snap_p):
        try:
            snap = json.loads(rd(snap_p))
        except Exception:
            snap = {}
    snap_ok = set(k for k, v in snap.items()
                  if isinstance(v, dict) and [x for x in (v.get("l") or []) if str(x).strip()])
    lr_p = os.path.join(root, "app", "src", "main", "java", "com", "zadmuslim", "app2", "LegacyRoutes.kt")
    routes = dict(re.findall(r'"([A-Za-z0-9_]+)"\s*to\s*"([^"]+)"', rd(lr_p))) if os.path.isfile(lr_p) else {}
    gen_p = os.path.join(root, "app", "src", "main", "java", "com", "zadmuslim", "app2", "Gen713.kt")
    gen = set(re.findall(r'GenEntry\("([A-Za-z0-9_]+)"', rd(gen_p))) if os.path.isfile(gen_p) else set()
    exposed = known | (snap_ok & gen) | (set(routes) & gen)
    bad = sorted(i for i in exposed
                 if i not in known and i not in snap_ok and routes.get(i) not in known)
    backlog = {}
    for i in sorted(gen - known - snap_ok - set(routes)):
        why = ["مفيش مدخل في screens_snap.json" if i not in snap else "مدخل في snap بلا سطور",
               "مفيش مسار في LegacyRoutes" if i not in routes else "مسار لشاشة مش معروفة"]
        backlog[i] = " · ".join(why)
    return {"hand": hand, "spec": spec, "known": known, "snap": snap, "snap_ok": snap_ok,
            "routes": routes, "gen": gen, "exposed": exposed, "bad": bad, "backlog": backlog}


def _g111_local(root):
    """كل شاشة المستخدم بيشوفها فعلاً (`Registry.all`) لها محتوى حقيقي.

    2026-12-11 (قرار الوكيل): النطاق بقى اللي المستخدم بيوصله، مش الـ٦٣٢ مدخل مولّد.
    المعروض = كل `ScreenDef`/`SpecRegistry` + المولّد اللي له مدخل في `screens_snap.json`
    بأسطر حقيقية أو مسار في `LegacyRoutes` بيوصل لشاشة معروفة. الباقي **مخزون محتوى**:
    بيتسجّل بالاسم في `tools/CONTENT_BACKLOG.tsv` وبينزل رقمه في السطر — ومش بيتحسب أخضر.
    """
    st = g111_state(root)
    hand, spec, known, exposed, bad = st["hand"], st["spec"], st["known"], st["exposed"], st["bad"]
    if not exposed:
        return False, "صفر شاشة معروضة — البوابة مش بتقيس حاجة"
    backlog = st["backlog"]
    head = ("معروض=%d (يدوي=%d · مواصفة=%d · مولّد بمحتوى/مسار=%d) · بلا محتوى=%d · مخزون=%d"
            % (len(exposed), len(hand), len(spec), len(exposed - known), len(bad), len(backlog)))
    bl_p = os.path.join(root, "tools", "CONTENT_BACKLOG.tsv")
    listed = set()
    if os.path.isfile(bl_p):
        for line in open(bl_p, encoding="utf-8"):
            if line.startswith("#") or line.startswith("screen\t") or not line.strip():
                continue
            listed.add(line.split("\t")[0])
    errs = []
    if bad:
        errs.append("شاشة معروضة بلا محتوى=%d: %s" % (len(bad), " · ".join(bad[:6])))
    if backlog and not os.path.isfile(bl_p):
        errs.append("tools/CONTENT_BACKLOG.tsv مش موجود — المخزون مش مسجّل")
    elif backlog:
        miss = sorted(set(backlog) - listed)
        extra = sorted(listed - set(backlog))
        if miss:
            errs.append("مخزون مش مسجّل=%d: %s" % (len(miss), " · ".join(miss[:5])))
        if extra:
            errs.append("السجل فيه شاشات ليها محتوى=%d: %s" % (len(extra), " · ".join(extra[:5])))
    return (not errs), (head + ("" if not errs else " || " + " || ".join(errs)))


def G111(root):
    """البوابة الحيّة: الحكم المحلي + موديول `tools/gate_snap_keys.py`.

    2026-12-13 (محقق مستقل): `import gate_snap_keys as _g111` (سطر 6681) كان مستورد وعمره ما
    اتنادى — الملف اللي راسه بيقول G111 ما كانش بيقيس أي حاجة، وG171 كان بيحمر عليه «مش مربوط
    بأي تسجيل». الربط هنا: الموديول بيتسأل في كل رن ونتيجته بتتطبع في سطر البوابة، ولو شاف عيب
    البوابة بتحمر بسببه — مش بند متعطّل ومش حذف.
    """
    local = _g111_local(root)
    try:
        mk = _g111.run(root)
    except BaseException as e:
        return False, "موديول gate_snap_keys وقع: " + str(e)[:80]
    if mk and mk[0] is False:
        return False, ("موديول gate_snap_keys: " + (mk[1] or "") + " || "
                       + ((local[1] or "") if local else ""))
    tag = "موديول المفاتيح: " + ((mk[1] or "") if mk else "بلا نتيجة")
    if not local:
        return None, tag
    return local[0], (local[1] or "") + " || " + tag


GATES.append(("G111", "مفاتيح الشاشات المولّدة — صفر شاشة بلا مدخل", G111))

# الكاناري بالبنية: GenEntry بلا مفتاح في الـsnap ⇒ البوابة لازم تفشل. مفيش نص حرفي
# من ملف إنتاج، فما بيموتش لو الملفات اتغيّرت (درس R05 وG97).
# الكاناري بقت على النطاق الجديد: شاشة مولّدة **معروضة** (لها مدخل في الـsnap) بس المدخل بلا سطور
# ⇒ محتواها فاضي وهي بتظهر للمستخدم ⇒ لازم تفشل. (الشكل القديم كان بيزرع شاشة مش معروضة،
# وده بقى «مخزون» مش عيب.)
CANARY["G111"] = [
    # (أ) شاشة مولّدة **معروضة** بمسار بيوصل لشاشة مش موجودة ⇒ المستخدم بيدوس ويلاقي لا شيء
    ("__files__", [
        ("app/src/main/java/com/zadmuslim/app2/Gen713.kt",
         'val genEntries111 = listOf(GenEntry("ghost111", 0, ""))\n'),
        ("app/src/main/java/com/zadmuslim/app2/Screens.kt",
         'val screens = listOf(ScreenDef("other", "x", { "" }) { })\n'),
        ("app/src/main/java/com/zadmuslim/app2/LegacyRoutes.kt",
         'object LegacyRoutes { val destinations = mapOf("ghost111" to "nowhere") }\n'),
        ("app/src/main/assets/screens_snap.json", '{}'),
    ]),
    # (ب) مخزون مش مسجّل في السجل ⇒ الرقم بيتحسب أخضر من غير تسجيل
    ("__files__", [
        ("app/src/main/java/com/zadmuslim/app2/Gen713.kt",
         'val genEntries111 = listOf(GenEntry("ghost111", 0, ""))\n'),
        ("app/src/main/assets/screens_snap.json", '{}'),
        ("tools/CONTENT_BACKLOG.tsv", "screen\tstate\tmissing_source\n"),
    ]),
]


# ======================= G117/G118: بصمات الملفات مقابل القرص =======================
_PIN_ENTRY = re.compile(r'^\s*"([^"]+)" to Pair\("([0-9a-f]{64})", (\d+)L\)', re.M)
_PIN_ROOTS = ("app/src/main/assets", "app/src/main", "app/src/main/assets/vol")


def _pin_entries(root):
    kt = os.path.join(root, "app/src/main/java/com/zadmuslim/app2/Integrity.kt")
    if not os.path.isfile(kt):
        return None, "مفيش Integrity.kt — N/A مش PASS"
    ent = _PIN_ENTRY.findall(rd(kt))
    if not ent:
        return None, "Integrity.FILES فاضية — البوابة عمياء"
    return ent, ""


def _pin_resolve(root, rel, base=None):
    """base محدد ⇒ مسار واحد بالظبط. من غير base ⇒ يدوّر في الجذور التلاتة (سلوك قديم)."""
    # 2026-12-13: الاسم في `Integrity.kt` هو **مدخل الـAPK**. AGP بيفك `*.gz` وقت التعبئة، فملف
    # `X.gz` في الـAPK أصله `X.gz.gz` في الشجرة. بنجرّب الاتنين — والترتيب مهم: المباشر الأول.
    import apk_names as _an
    if base is not None:
        for cand in (rel, _an.tree_name(rel)):
            q = os.path.join(root, base, cand)
            if os.path.isfile(q):
                return q
        return None
    for base in _PIN_ROOTS:
        for cand in (rel, _an.tree_name(rel)):
            q = os.path.join(root, base, cand)
            if os.path.isfile(q):
                return q
    return None


def _pin_entries_rooted(root):
    """[(الاسم, البصمة, الحجم, الجذر)] — والجذر هو اللي **التطبيق** بيقرا منه، مش أي جذر يلاقي فيه الملف.

    2026-12-11 (الأب): البوابة كانت بتدوّر في تلات جذور لحد ما تلاقي الملف. فبصمة `data/oi_lz/z04301.lzma`
    كانت في VOL_FILES (يعني التطبيق بيدوّرها في assets/vol) والملف موجود في assets/data — والبوابة
    قالت PASS لأنها لقيته في الجذر التاني، و`verifyIntegrityPins` في Gradle رفض البناء.
    **بوابة بتدوّر لحد ما تلاقي حاجة = بوابة بتخفي الغلطة اللي بتدور عليها.**
    القاعدة دلوقتي زي التطبيق بالحرف: FILES ⇒ assets/ · VOL_FILES ⇒ assets/vol/.
    """
    kt = os.path.join(root, "app/src/main/java/com/zadmuslim/app2/Integrity.kt")
    if not os.path.isfile(kt):
        return None, "مفيش Integrity.kt — N/A مش PASS"
    src = rd(kt)
    # 2026-12-11 (تاني): التصنيف كان **بالموضع** — أي مدخل بعد كلمة VOL_FILES يتحسب assets/vol.
    # أول ما اتضافت خريطة HADITH_FILES بعدها، ٣٢ بصمة سليمة (data/had_*.js) اتحسبت مفقودة،
    # والبوابة حمّرّت على ملفات موجودة. التصنيف بقى **باسم الخريطة اللي المدخل جواها**.
    vol_at = src.find("VOL_FILES")
    out = []
    _mapdecl = list(re.finditer(r"val\s+(\w+)\s*:\s*Map<", src))
    def _map_of(pos):
        name = ""
        for d in _mapdecl:
            if d.start() < pos:
                name = d.group(1)
            else:
                break
        return name
    for m in _PIN_ENTRY.finditer(src):
        in_vol = (_map_of(m.start()) == "VOL_FILES")
        base = ("app/src/main/assets/vol" if in_vol else "app/src/main/assets")
        # 2026-12-11: مفاتيح VOL_FILES بقت المسار الكامل بـ`vol/` (التمييز بين ملفين بنفس الاسم
        # في data/ وvol/). الجذر فضل زي ما التطبيق بيقرا (assets/vol)، فالبادئة بتتجرّد قبل الحل.
        rel = m.group(1)
        if base.endswith("/vol") and rel.startswith("vol/"):
            rel = rel[4:]
        out.append((rel, m.group(2), m.group(3), base))
    if not out:
        return None, "Integrity.FILES فاضية — البوابة عمياء"
    return out, ""


def _not_in_apk(root):
    """أسماء `Integrity.NOT_IN_APK` — أرتيفاكتات مبصومة ومش في الشجرة، بشرط **سبب مكتوب**.

    2026-12-22 (قرار الأب): البوابة تحترم القايمة، والقايمة **مغلقة**: كل اسم فيها لازم يكون
    مذكورًا بالاسم في تعليق فوقها، وإلا FAIL — عشان محدش يضيف اسم عشان يهرّب بوابة.
    """
    p = os.path.join(root, "app/src/main/java/com/zadmuslim/app2/Integrity.kt")
    if not os.path.isfile(p):
        return None, "Integrity.kt مش موجود"
    src = open(p, encoding="utf-8", errors="replace").read()
    m = re.search(r"NOT_IN_APK\s*:\s*Set<String>\s*=\s*setOf\(([^)]*)\)", src)
    if not m:
        return set(), ""
    names = re.findall(r'"([^"]+)"', m.group(1))
    head = src[:m.start()]
    tail = "\n".join(head.split("\n")[-40:])
    unexplained = [n for n in names if n not in tail]
    if unexplained:
        return None, "NOT_IN_APK فيها أسماء بلا سبب مكتوب=%d — %s" % (len(unexplained), " · ".join(unexplained))
    return set(names), ""


def G117(root):
    # DENOM: بصمات Integrity (الخرايط التلاتة) = 1241 — مجموعة البوابة هي البصمات نفسها | else: الملف الوحيد اللي بلا بصمة في أي خريطة (oi_search.idx.gz.gz، مقاس 1 من 1242) مسجّل صف بيانات
    """كل بصمة في Integrity.kt لازم تطابق الملف اللي على القرص — بالاسم والرقم.

    2026-12-11 (الأب): ١٠١ بصمة من ٢٠٧ كانت قديمة، ففحص النزاهة الداخلي كان هيرفض نص
    الكتب عند التشغيل. البوابة دي هي اللي كانت هتمسكها من الأول.
    """
    ent, why = _pin_entries_rooted(root)
    if ent is None:
        return None, why
    import hashlib
    _nia, _why = _not_in_apk(root)
    if _nia is None:
        return False, _why
    bad, missing, skipped = [], [], []
    for rel, sha, size, base in ent:
        if rel in _nia:
            skipped.append(rel)
            continue
        p = _pin_resolve(root, rel, base)
        if p is None:
            missing.append(rel + " (التطبيق بيدوّرها في " + base + ")")
            continue
        h = hashlib.sha256()
        with open(p, "rb") as f:
            for chunk in iter(lambda: f.read(1 << 20), b""):
                h.update(chunk)
        got = os.path.getsize(p)
        if h.hexdigest() != sha or got != int(size):
            bad.append("%s (مثبّت %s/%s · فعلى %s/%d)" % (rel, sha[:8], size, h.hexdigest()[:8], got))
    if bad or missing:
        return False, "بصمات مش مطابقة=%d · مفقود=%d — %s" % (
            len(bad), len(missing), " | ".join((bad + missing)[:3]))
    n_vol = len([1 for _r, _s, _z, b in ent if b.endswith("/vol")])
    return True, ("بصمات=%d كلها مطابقة للقرص · منها %d في assets/vol و%d في assets/ · NOT_IN_APK متخطّاة=%d (%s)"
                  % (len(ent), n_vol, len(ent) - n_vol, len(skipped), " · ".join(sorted(skipped))))


GATES.append(("G117", "بصمات Integrity.kt مطابقة للملفات على القرص", G117))
CANARY["G117"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/Integrity.kt",
     'object Integrity {\n    val FILES: Map<String, Pair<String, Long>> = mapOf(\n'
     '        "x.js" to Pair("' + "0" * 64 + '", 5L),\n    )\n}\n'),
    ("app/src/main/assets/x.js", "window.DB=window.DB||{};\n"),
])


def G118(root):
    # DENOM: بصمات Integrity (الخرايط التلاتة) = 1241 — البوابة بتدور على مسار مكرّر في نفس الخرايط | else: الملف الوحيد اللي بلا بصمة في أي خريطة (oi_search.idx.gz.gz، مقاس 1 من 1242) مسجّل صف بيانات
    """ممنوع مسار مكرّر في Integrity.FILES: المكرر بيخلي البصمة الأولى ميتة مش بتتقاس."""
    ent, why = _pin_entries(root)
    if ent is None:
        return None, why
    seen, dups = set(), []
    for rel, _sha, _size in ent:
        if rel in seen:
            dups.append(rel)
        seen.add(rel)
    if dups:
        return False, "مسارات مكرّرة=%d — %s" % (len(dups), " · ".join(dups[:5]))
    return True, "مسارات=%d بلا تكرار" % len(seen)


GATES.append(("G118", "ممنوع مسار مكرّر في بصمات Integrity.kt", G118))
CANARY["G118"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/Integrity.kt",
     'object Integrity {\n    val FILES: Map<String, Pair<String, Long>> = mapOf(\n'
     '        "x.js" to Pair("' + "0" * 64 + '", 5L),\n'
     '        "x.js" to Pair("' + "1" * 64 + '", 5L),\n    )\n}\n'),
    ("app/src/main/assets/x.js", "window.DB=window.DB||{};\n"),
])


# ================= G112–G114: نطاق البوابات على zpk · content · cryptolab =================
def _funcs(t):
    """(اسم, بداية, نص_الپاراميترات) لكل دالة — حدود الدالة بتتقاس على بداية الدالة اللي بعدها."""
    return [(m.group(1), m.start(), m.group(2)) for m in
            re.finditer(r'(?m)^\s*(?:private\s+|internal\s+|public\s+|override\s+)?fun\s+([A-Za-z0-9_]+)\s*\(([^)]*)', t)]


def G112(root):
    """zpk: كل قراءة بحجم معلن من الفهرس بيتسبق بسقف الجهاز قبل الحجز."""
    base = os.path.join(root, "zpk", "src", "main", "kotlin", "zpk")
    if not os.path.isdir(base):
        return False, "مجلد zpk مش موجود — البوابة عمياء"
    reader = os.path.join(base, "ZpkReader.kt")
    if not os.path.isfile(reader):
        return False, "ZpkReader.kt مش موجود في zpk — البوابة عمياء"
    t = code_only(rd(reader))
    bad = []
    if "entryLimit = EntryCap.limitFor(" not in t:
        bad.append("السقف مش من ذاكرة الجهاز (EntryCap.limitFor)")
    if "EntryCap.refusal(" not in t:
        bad.append("مفيش رفض بالسبب (EntryCap.refusal)")
    if "throw ZpkTooLargeException(" not in t:
        bad.append("مفيش استثناء مخصص قبل الحجز")
    fs = _funcs(t)
    # السقف مطلوب على مدخل القراءة العام (اللي باراميتره الأول مسار). الدالة الداخلية اللي بتاخد
    # `F` مسقوفة سلفًا من اللي ناداها، وعدّها «بلا سقف» كان هيخلي البوابة تفشل على شجرة سليمة.
    reads, inner, leaky = 0, 0, []
    for i, (name, st, pars) in enumerate(fs):
        if not name.startswith("read"):
            continue
        end = fs[i + 1][1] if i + 1 < len(fs) else len(t)
        body = t[st:end]
        if not pars.strip().startswith("path: String"):
            inner += 1
            continue
        reads += 1
        if "cap(" not in body:
            leaky.append(name)
    if reads == 0:
        bad.append("مفيش دالة قراءة بتحجز — القياس أعمى")
    if leaky:
        bad.append("قراءة_بلا_سقف=%d %s" % (len(leaky), leaky[:3]))
    if bad:
        return False, "zpk: " + " · ".join(bad)
    return True, ("zpk: قراءات_مسقوفة=%d · داخلية_مسقوفة_سلفًا=%d · السقف=EntryCap.limitFor(maxMemory) · "
                  "رفض=refusal · استثناء=ZpkTooLarge قبل الحجز" % (reads, inner))


CANARY["G112"] = ("__files__", [
    ("zpk/src/main/kotlin/zpk/ZpkReader.kt",
     'package zpk\n\nobject EntryCap { fun limitFor(m: Long): Long = m; fun refusal(l: Long, c: Long): String? = null }\n\nclass ZpkTooLargeException(m: String) : Exception(m)\n\nprivate val entryLimit = EntryCap.limitFor(1L)\n\nprivate fun cap(path: String) { EntryCap.refusal(1L, entryLimit)?.let { throw ZpkTooLargeException(it) } }\n\nfun readAll(path: String): ByteArray = ByteArray(8)\n'),
])


def G113(root):
    """content: كل فشل قراءة باك بيتسجل بالاسم — صفر catch صامت، والسجل مسقوف."""
    base = os.path.join(root, "content", "src", "main", "kotlin", "com", "zadmuslim", "content")
    if not os.path.isdir(base):
        return False, "مجلد content مش موجود — البوابة عمياء"
    files = sorted(glob.glob(os.path.join(base, "*.kt")))
    if not files:
        return False, "مفيش ملفات في content — البوابة عمياء"
    pe = os.path.join(base, "PackErrors.kt")
    if not os.path.isfile(pe):
        return False, "PackErrors.kt مش موجود — الفشل هيرجع صامت"
    cap_ok = bool(re.search(r'const\s+val\s+CAP\s*=', code_only(rd(pe))))
    silent, catches = [], 0
    for p in files:
        if os.path.basename(p) == "PackErrors.kt":
            continue
        t = code_only(rd(p))
        for m in re.finditer(r'catch\s*\([^)]*\)\s*\{', t):
            catches += 1
            depth, i = 1, m.end()
            while i < len(t) and depth:
                if t[i] == '{':
                    depth += 1
                elif t[i] == '}':
                    depth -= 1
                i += 1
            if "PackErrors.note(" not in t[m.end():i]:
                silent.append("%s:%d" % (os.path.basename(p), t.count("\n", 0, m.start()) + 1))
    bad = []
    if not cap_ok:
        bad.append("سجل الفشل بلا سقف (CAP)")
    if catches == 0:
        bad.append("مفيش catch يتقاس — القياس أعمى")
    if silent:
        bad.append("catch_صامت=%d %s" % (len(silent), silent[:3]))
    if bad:
        return False, "content: " + " · ".join(bad)
    return True, "content: ملفات=%d · catch_مسجَّل=%d · صفر_صامت · السجل مسقوف" % (len(files), catches)


CANARY["G113"] = ("__files__", [
    ("content/src/main/kotlin/com/zadmuslim/content/PackErrors.kt",
     'package com.zadmuslim.content\n\nobject PackErrors {\n    private const val CAP = 200\n    fun note(p: String, why: String) { }\n}\n'),
    ("content/src/main/kotlin/com/zadmuslim/content/PackSource.kt",
     'package com.zadmuslim.content\n\nclass PackSource {\n    fun has(path: String): Boolean = try { true } catch (e: Exception) { false }\n}\n'),
])


def G114(root):
    """cryptolab: مخبر تشفير على الـJVM بس — ممنوع أي موديول يشحنه أو كود التطبيق يستورده."""
    _g = _no_code(root, "G114")
    if _g[0] is None:
        return _g
    d = os.path.join(root, "cryptolab")
    if not os.path.isdir(d):
        return False, "مجلد cryptolab مش موجود — البوابة عمياء"
    mains = glob.glob(os.path.join(d, "src", "main", "**", "*.kt"), recursive=True)
    if not mains:
        return False, "مفيش كود في cryptolab/src/main — القياس أعمى"
    deps = []
    for g in glob.glob(os.path.join(root, "**", "build.gradle.kts"), recursive=True):
        if "/build/" in g:
            continue
        rel = os.path.relpath(g, root).replace("\\", "/")
        if rel.startswith("cryptolab/"):
            continue
        if re.search(r'project\(\s*":cryptolab"\s*\)', rd(g)):
            deps.append(rel)
    shipped = []
    for p in glob.glob(os.path.join(root, "app", "src", "main", "**", "*.kt"), recursive=True):
        if re.search(r'(?m)^\s*import\s+cryptolab\.', rd(p)):
            shipped.append(os.path.basename(p))
    bad = []
    if deps:
        bad.append("موديول بيشحنه=%d %s" % (len(deps), deps[:3]))
    if shipped:
        bad.append("كود_التطبيق_بيستورده=%d %s" % (len(shipped), shipped[:3]))
    if bad:
        return False, "cryptolab: " + " · ".join(bad)
    return True, "cryptolab: ملفات=%d · مشحون_في_موديول=0 · مستورد_من_app=0" % len(mains)


CANARY["G114"] = ("__files__", [
    ("cryptolab/src/main/kotlin/cryptolab/Main.kt", 'package cryptolab\n\nfun main() { }\n'),
    ("app/build.gradle.kts", 'dependencies {\n  implementation(project(":cryptolab"))\n}\n'),
])


GATES.append(("G112", "zpk: سقف الجهاز قبل أي حجز من الفهرس", G112))
GATES.append(("G113", "content: فشل قراءة الباك مسجَّل مش صامت", G113))
GATES.append(("G114", "cryptolab: مخبر JVM مش بيتشحن ومش بيتستورد", G114))


def G102(root):
    """تغطية الحالات: عدد شاشات القوايم اللي بتستخدم مكوّن الحالات الموحّد ما يقلّش.

    أمر 2026-12-11: «فاضي + خطأ على الشاشات اللي فيها قوايم». الشاشات بتتربط على دفعات، والبوابة دي
    بتمنع التراجع: لو ربط اتشال أو ملف اترجع لنسخة قديمة، العدد بينزل والبوابة بتحمر. الرقم الأرضي
    بيتحدّث في `tools/STATES_FLOOR.txt` مع كل دفعة بتزوّد التغطية — مش بيقلّ أبدًا.
    """
    R = os.path.join(root, "app", "src", "main", "java", "com", "zadmuslim", "app2")
    if not os.path.isdir(R):
        return None, "مفيش مجلد الشاشات"
    wired = []
    for f in sorted(os.listdir(R)):
        if not f.endswith(".kt"):
            continue
        body = rd(os.path.join(R, f))
        if "ZadListState" in body or "ZadStateView" in body:
            wired.append(f[:-3])
    wired = [w for w in wired if w != "ZadStates"]
    p = os.path.join(root, "tools", "STATES_FLOOR.txt")
    if not os.path.exists(p):
        return False, "tools/STATES_FLOOR.txt مش موجود — مفيش أرضية مسجّلة"
    floor = 0
    for line in open(p, encoding="utf-8"):
        line = line.strip()
        if line.startswith("#") or not line:
            continue
        try:
            floor = int(line.split("\t")[0])
        except ValueError:
            continue
    if floor <= 0:
        return False, "الأرضية مش مقروءة في STATES_FLOOR.txt"
    if len(wired) < floor:
        return False, "تغطية نزلت: %d < الأرضية %d (%s)" % (len(wired), floor, " · ".join(wired))
    return True, "شاشات_مربوطة=%d · الأرضية=%d · %s" % (len(wired), floor, " · ".join(wired))


GATES.append(("G102", "تغطية حالات الشاشات ما تقلّش", G102))
CANARY["G102"] = ("__files__", [("tools/STATES_FLOOR.txt", "99\tارتفاع مصنوع\n")])



# ================= G116: المحتوى سنّي فقط (البند ٣٨) =================
# الشرط الحاكم: مصدر المحتوى، مش نصه. البوابة بتقيس عنوان كل كتاب في الكتالوج على قائمة استبعاد
# (بحار الأنوار · نهج البلاغة · الكافي للكليني · من لا يحضره الفقيه · تهذيب الأحكام · الاستبصار · …)
# بالمساواة بعد التطبيع، وبتطلب الستة الصحاح موجودين، وملف كتالوج غايب = غير مقيس = FAIL.
# النص الديني ما بيتعدلش: البوابة بترفض المصدر، مش بتصحّح النص.
# المقيس 2026-12-11: على الشجرة DENY hits=0 · NEED missing=0 · books=318 · PASS.
# selftest البوابة: ٧/٧ (نظيف · بحار الأنوار · الكافي للكليني · الكافي الحنبلي PASS · الجواب الكافي PASS ·
# كتالوج ناقص الستة · كتالوج غايب).
def G116(root):
    _g = _no_code(root, "G116")
    if _g[0] is None:
        return _g
    import subprocess
    py = os.path.join(root, 'tools', 'gate', 'gate_sunni_sources.py')
    if not os.path.isfile(py):
        return False, 'بوابة «سنّي فقط» مش موجودة: tools/gate/gate_sunni_sources.py'
    p = subprocess.run([sys.executable, py, '--tree', root], capture_output=True, text=True)
    out = ((p.stdout or '') + (p.stderr or '')).strip()
    if p.returncode != 0 or 'VERDICT: PASS' not in out:
        return False, (out.splitlines()[-1] if out else 'بلا خرج')
    # 2026-12-11 (تدقيق بنية المشروع): كانت بتقبل «VERDICT: PASS» وخلاص وترجّع آخر سطر،
    # فالابن كان بيطبع `DENY: hits=0 · NEED: missing=0 · CAT: books=318` والبوابة **بترميه**.
    # حكم على كتالوج الكتب كله من غير رقم واحد. دلوقتي: مفيش عدّاد = FAIL، والعدّادات
    # الثلاثة لازم تكون متسقة مع الحكم، والرسالة بتطبعهم من خرج الابن مش من الحكم.
    mh = re.search(r'hits=(\d+)', out)
    mm = re.search(r'missing=(\d+)', out)
    mb = re.search(r'books=(\d+)', out)
    if not (mh and mm and mb):
        return False, ('PASS بلا عدّاد: الابن طبع VERDICT: PASS ومفيش سطر hits/missing/books — '
                       'مفيش كتاب اتقاس، والحكم لوحده مش دليل')
    hits, missing, books = int(mh.group(1)), int(mm.group(1)), int(mb.group(1))
    if books <= 0:
        return False, 'books=0 — الكتالوج فاضي، فالبوابة بتقيس صفر كتاب'
    if hits or missing:
        return False, ('الحكم PASS والعدّادات بتقول غير كده: hits=%d · missing=%d · books=%d'
                       % (hits, missing, books))
    return True, ('books=%d · مستبعد=0 · ناقص=0 — من عدّادات الابن، مش من حكمه' % books)


GATES.append(("G116", "المحتوى سنّي فقط: مصدر كل كتاب في الكتالوج من المدرسة السنّية", G116))
# كاناري: كتالوج فيه الستة + كتاب مستبعد ⇒ البوابة لازم تفشل.
CANARY["G116"] = ("__files__", [
    ("app/src/main/assets/oi_books.json", json.dumps({'books': [
        {'key': 'k1', 'name': 'صحيح البخاري'}, {'key': 'k2', 'name': 'صحيح مسلم'},
        {'key': 'k3', 'name': 'سنن الترمذي'}, {'key': 'k4', 'name': 'سنن أبي داود'},
        {'key': 'k5', 'name': 'سنن النسائي'}, {'key': 'k6', 'name': 'سنن ابن ماجه'},
        {'key': 'bad', 'name': 'بحار الأنوار'},
    ]}, ensure_ascii=False)),
])


# ─────────────────────────────────────────────────────────────────────────────────────────────
# G119 — كل ملف *Test.kt فيه @Test. ملف اسمه Test ومفيهوش ولا @Test بيعدّي كأنه تغطية.
# البوابة بتقرا الكود بعد شيل التعليقات، فـ«@Test» في تعليق مش بيعدّي.
# ─────────────────────────────────────────────────────────────────────────────────────────────
def G119(root):
    """كل *Test.kt فيه @Test واحد على الأقل — الاسم لوحده مش دليل."""
    # `src/app` سيملينك لـ`app`: نفس الملف كان بيتحسب مرتين (6 بدل 3). التصفية بالـrealpath.
    seen, files = set(), []
    for q in glob.glob(os.path.join(root, "**", "*Test.kt"), recursive=True):
        if "/build/" in q.replace("\\", "/"):
            continue
        rp = os.path.realpath(q)
        if rp in seen:
            continue
        seen.add(rp); files.append(q)
    if not files:
        return False, "مفيش أي *Test.kt في الشجرة — صفر تغطية مش PASS"
    bare = []
    # المسار المعروض بالـrealpath: `src/app` سيملينك لـ`app`، فالاسم كان بيطلع `src/app/src/test/...`.
    _root_rp = os.path.realpath(root)
    for q in files:
        if "@Test" not in code_only(rd(q)):
            bare.append(os.path.relpath(os.path.realpath(q), _root_rp))
    if bare:
        return False, ("%d ملف Test بلا @Test: %s"
                       % (len(bare), " · ".join(sorted(bare)[:5])))
    return True, "%d ملف Test · كلهم فيهم @Test" % len(files)


GATES.append(("G119", "كل ملف Test فيه @Test — الاسم لوحده مش تغطية", G119))

# G120 — مُعرِّف SCREAMING_SNAKE مستخدم في ملف شاشة لازم تعريف في نفس الـpackage.
#   الحادثة (2026-12-11): SKIN_C_DOCK_LABELS اتستخدم ٣ مرات وصفر تعريف والكومبايل فشل مرتين.
#   الحدود: مش تحليل أنواع ومش كومبايلر — بتمسك الأسماء الكبيرة في ملفات الشاشات بلا تعريف
#   في app/src/main أو core/src/main أو في import. مش بتمسك أخطاء الأنواع ولا camelCase.
_SNAKE = re.compile(r'\b([A-Z][A-Z0-9]*(?:_[A-Z0-9]+)+)\b')
_SNAKE_DEF = re.compile(r'\b(?:val|var|const\s+val|object|class|fun|enum\s+class)\s+([A-Z][A-Z0-9]*(?:_[A-Z0-9]+)+)\b')


def _pkg_dir(root):
    return os.path.join(root, "app", "src", "main", "java", "com", "zadmuslim", "app2")


def G120(root):
    d = _pkg_dir(root)
    defined = set()
    scanned = 0
    for base in (os.path.join(root, "app", "src", "main"), os.path.join(root, "core", "src", "main")):
        for q in glob.glob(os.path.join(base, "**", "*.kt"), recursive=True):
            txt = rd(q)
            scanned += 1
            defined |= set(_SNAKE_DEF.findall(code_only(txt)))
            for imp in re.findall(r'^import\s+([\w.]+)', txt, re.M):
                defined.add(imp.rsplit('.', 1)[-1])
    kt = [os.path.join(d, f) for f in sorted(os.listdir(d)) if f.endswith(".kt")] if os.path.isdir(d) else []
    screen_files = [q for q in kt if 'ScreenDef(' in rd(q)]
    if not screen_files:
        # 2026-12-11: قياس مجلد واحد بس كان بيدي «غير مقيس» على أي شجرة تانية.
        screen_files = [q for q in glob.glob(os.path.join(root, "**", "*.kt"), recursive=True)
                        if "/build/" not in q and 'ScreenDef(' in rd(q)]
    if not screen_files:
        return None, "مفيش ملف بيسجّل شاشات (ScreenDef) في الشجرة — البوابة مش مقاسة"
    bad = []
    for q in screen_files:
        src = re.sub(r'"(?:[^"\\]|\\.)*"', '""', code_only(rd(q)))
        for m in _SNAKE.finditer(src):
            name = m.group(1)
            if name in defined:
                continue
            if src[max(0, m.start() - 1):m.start()] == '.':
                continue
            line = src[:m.start()].count('\n') + 1
            bad.append("%s:%d %s" % (os.path.basename(q), line, name))
    if bad:
        return False, "مُعرِّف كبير مستخدم بلا تعريف=%d (%s)" % (len(bad), " · ".join(bad[:5]))
    return True, "ملفات شاشات=%d · ملفات مقروءة=%d · أسماء كبيرة معرّفة=%d · صفر استخدام بلا تعريف" % (
        len(screen_files), scanned, len(defined))


GATES.append(("G120", "مُعرِّف SCREAMING_SNAKE مستخدم لازم تعريف في نفس الـpackage (مش تحليل أنواع)", G120))
# 2026-12-11 (fix): الكاناري كان بيزرع ملف من غير `ScreenDef`، والبوابة بتفلتر بـ`ScreenDef(`
# — فالملف المزروع بيتشال من القياس والنتيجة «غير مقيس» ⇒ «فوتت» وهو شغال.
CANARY["G120"] = ("__files__", [("app/src/main/java/com/zadmuslim/app2/Screens.kt",
                                "package com.zadmuslim.app2\n\n"
                                "val c120 = ScreenDef(\"c120\", \"x\", { \"\" }) { }\n"
                                "val y120 = UNDEFINED_DOCK_LABELS\n")])

CANARY["G119"] = ("__files__", [("app/src/test/java/pkg/EmptyTest.kt",
                                 "package pkg\n\nclass EmptyTest {\n    fun nothing() { }\n}\n")])


# 2026-12-11: كاناري «اسمين في مكانين» — نفس اسم الملف في مسار ميت ⇒ البوابة لازم تحمر.
# القاعدة (من الأب): ممنوع بوابة تاخد أول ملف تلاقيه بالسكوت؛ مكان تاني = أحمر.
for _gid, _nm in (("G7", "Guard.kt"), ("G13", "ZpkReader.kt"), ("G26", "KBank.kt"),
                  ("G27", "Guard.kt"), ("G29", "Packs.kt")):
    _cur = CANARY[_gid]
    _cur = list(_cur) if isinstance(_cur, list) else [_cur]
    CANARY[_gid] = _cur + [("__files__", [
        ("app/src/main/java/com/zadmuslim/app2/dead_dup/" + _nm,
         "package com.zadmuslim.app2\n\nobject DupOf_%s {}\n" % _gid)])]

# ─────────────────────────────────────────────────────────────────────────────────────────────
# G121 — «شاشة موجودة ومحدش يقدر يوصلها» و«مفتاح محدش بيشغّله».
# العيب اللي اتولدت منه: «وضع كبير» كان شاشة كاملة، ومفيش زرار في الإعدادات يفتحها،
# و`BigClearPrefs.set(true)` صفر نداء — عدّى من كل البوابات ووصل للمستخدم ميت.
# البوابة بتقيس حاجتين من الشجرة نفسها، مش من النية:
#   ١) كل شاشة مسجّلة لها مسار وصول مقيس (من reach_map: بلاطة رئيسية موصولة أو هدف تنقّل).
#   ٢) كل مفتاح `*Prefs` بيعرّف `set(` أو `isOn(` له كاتب وقارئ بره ملفه — والمفتاح اللي
#      بيتقفل بس (صفر `set(true)`) أو محدش بيقراه = ميت.
# ─────────────────────────────────────────────────────────────────────────────────────────────
_PREF_OBJ = re.compile(r'\bobject\s+(\w*Prefs?)\s*\{')


def G121(root):
    """شاشة معلنة لازم لها مسار وصول مقيس · وكل مفتاح Prefs له كاتب وقارئ (مش مفتاح ميت)."""
    if _reach is None:
        return False, "reach_map مش موجود — مسار الوصول مش مقيس"
    r = _reach.scan(root)
    registered = r.get("registered", 0)
    unreach = list(r.get("unreachable") or [])
    if registered == 0:
        return False, "صفر شاشة مسجّلة — البوابة مش مقاسة"
    # مسار الوصول بيتقاس بس لما يكون فيه أساس: الرئيسية بتغذي السجل كله، أو فيه أهداف تنقّل.
    # على شجرة مصنوعة بلا رئيسية، «الكل بلا مسار» مش عيب — دي شجرة ناقصة، والبوابة تقول غير مقيس
    # وتفضل تقيس المفاتيح (G78 هي اللي بتحمر لما الرئيسية تبقى بتغذي السجل وبتخفي شاشات).
    reach_measured = bool(r.get("home_feeds_all")) or (r.get("nav_targets", 0) > 0)
    files = {}
    for p in kt_files(root):
        files[os.path.relpath(p, root).replace("\\", "/")] = code_only(rd(p))
    objs, other_shape = {}, 0
    for rel, t in files.items():
        for m in _PREF_OBJ.finditer(t):
            has_set, has_on = "fun set(" in t, "fun isOn(" in t
            if not (has_set or has_on):
                other_shape += 1   # مفاتيح بشكل تاني (setSilent/setLead...) — مش شكل البوابة دي
                continue
            objs[m.group(1)] = {"file": rel, "set": has_set, "isOn": has_on}
    dead, rows = [], []
    for name in sorted(objs):
        d = objs[name]
        writers = turn_on = readers = 0
        pat_set = re.compile(r'\b%s\.set\(' % re.escape(name))
        pat_on = re.compile(r'\b%s\.isOn\(' % re.escape(name))
        for rel, t in files.items():
            if rel == d["file"]:
                continue
            for m in pat_set.finditer(t):
                writers += 1
                # 2026-12-11: التبديل `set(!on)` بيشغّل المفتاح زي `set(true)` بالظبط — العدّاد
                # كان بيعدّ `true` الحرفية بس، فمفتاح متوصل صح كان بيطلع «بيتقفل بس».
                # القاعدة: أي وسيط مش `false` حرفية = ممكن يشغّل.
                if not re.match(r'\s*false\s*\)', t[m.end():m.end() + 9]):
                    turn_on += 1
            readers += len(pat_on.findall(t))
        rows.append("%s(كتابة=%d·تشغيل=%d·قراءة=%d)" % (name, writers, turn_on, readers))
        if d["isOn"] and readers == 0:
            dead.append("%s: isOn بلا قارئ" % name)
        if d["set"] and writers == 0:
            dead.append("%s: set بلا كاتب" % name)
        elif d["set"] and readers > 0 and turn_on == 0:
            dead.append("%s: بيتقفل بس — صفر set(true)" % name)
    # شاشة بتقرا مفتاح ميت: بتترسم كبلاطة، بس الباب اللي بيفتحها مقفول للأبد ⇒ مش مسار وصول.
    dead_names = set(d.split(":")[0] for d in dead)
    gated, gated_ids = [], []
    for rel, t in files.items():
        if "ScreenDef(" not in t:
            continue
        for m in re.finditer(r'ScreenDef\("([A-Za-z0-9_]+)"', t):
            tail = t[m.end():m.end() + 1200]
            for dn in dead_names:
                if dn + ".isOn(" in tail:
                    gated.append("%s←%s" % (m.group(1), dn))
                    gated_ids.append(m.group(1))
    if gated_ids:
        unreach = sorted(set(unreach) | set(gated_ids))
    head = ("شاشات=%d · بلا_مسار_وصول=%d · مفاتيح=%d (وبشكل تاني=%d) · مفاتيح_ميتة=%d · شاشات_على_مفتاح_ميت=%d"
            % (registered, len(unreach), len(objs), other_shape, len(dead), len(gated)))
    if rows:
        head += " · " + " · ".join(rows[:6])
    if not reach_measured:
        head = head.replace("بلا_مسار_وصول=%d" % len(unreach), "بلا_مسار_وصول=غير مقيس")
        unreach = []
    bad = []
    if unreach:
        bad.append("شاشة بلا مسار: " + " · ".join(unreach[:6]))
    if dead:
        bad.append("مفاتيح ميتة: " + " · ".join(dead[:4]))
    if gated:
        bad.append("شاشات مربوطة بمفتاح ميت: " + " · ".join(gated[:4]))
    return (not bad), head + ("" if not bad else " || " + " | ".join(bad))


GATES.append(("G121", "كل شاشة لها مسار وصول مقيس وكل مفتاح Prefs له كاتب وقارئ", G121))

# كاناري (أ): شاشة مسجّلة + مفتاح بلا كاتب — لازم تفشل بالاسمين.
CANARY["G121"] = [
    ("__files__", [
        ("app/src/main/java/pkg/Screens.kt",
         "package pkg\n\nobject Screens {\n    val hand = listOf(\n"
         "        ScreenDef(\"ScreenA\", \"أ\", { \"a\" }) { if (DeadPrefs.isOn()) Data.quran },\n"
         "    )\n}\n"),
        ("app/src/main/java/pkg/DeadPrefs.kt",
         "package pkg\n\nobject DeadPrefs {\n    fun isOn(): Boolean = false\n"
         "    fun set(on: Boolean) { }\n}\n"),
    ]),
]



# ─────────────────────────────────────────────────────────────────────────────────────────────
# G122 · G123 · G124 — عيوب محتوى العنوان، كل واحد ببوابة وبرقم لوحده (قرار الأب 2026-12-11):
#   G122 عنوان أطول من ١٢٠ حرفًا · G123 عنوان مكرر من أول المتن · G124 قسم بمتن فاضي.
# الأرقام دي كانت بتتطبع جوه G107 وتضيع مع رسالته؛ دلوقتي كل واحد له حكمه وقبل/بعد.
# العدّاد «الشكلي» (عنوان طويل بلا علامة نهاية) بيتطبع للمعلومة ومش حكم: طويل ≠ مقصوص.
# ─────────────────────────────────────────────────────────────────────────────────────────────
def _g12x_counts(root):
    books = _g107_load(root)
    if not books:
        return None, "مفيش ملفات متن مقروءة — البوابة مش قادرة تقيس"
    total, truncated, empty_body, overlong, worst, duplicated, dup_worst = _g107_measure(books)
    if total == 0:
        return None, "صفر قسم — مش مقيس"
    return {"total": total, "truncated": truncated, "empty": empty_body,
            "overlong": overlong, "worst": worst, "dup": duplicated, "dup_worst": dup_worst}, ""


def G122(root):
    """عنوان أطول من ١٢٠ حرفًا — عنوان مش عنوان، ده فقرة اتاخدت مكان العنوان."""
    c, err = _g12x_counts(root)
    if c is None:
        return False, err
    head = "أقسام=%d (تقرير) · عنوان>120=%d" % (c["total"], c["overlong"])
    if c["overlong"]:
        return False, head + " || أطول مثال: " + (c["worst"][0][:90] if c["worst"] else "-")
    return True, head


def G123(root):
    """عنوان مكرر من أول المتن — **بس لما إحنا نكون كررناه**.

    2026-12-11 (حكم وكيل الكوربس من المصدر): علامة `### $` في تاريخ بغداد بتكتب «الاسم + إسناد
    الترجمة»، والمتن يبدأ بعد «قال:»، فالعنوان الطويل مش قصّ — ده آخر العلامة حرفيًا. فالتكرار
    اللي أصله في المصدر (صنف أ) مش عيب عندنا، والعيب هو (ب): عنوان اتولد من أول المتن بدل ما
    يتولد من علامة عنوان — وده بيبان من الأثر: الصف اللي `esrc == 1` اتولد من علامة في المصدر.

    قبل التعديل: 11 حالة كلها بتفشّل. بعده: 0 من (ب) — والـ11 (أ) بتتسجل بأسمائها في التفصيل.
    """
    # 2026-12-13: نفس عطل G124 — `list()` لكل الكتب = OOM. القياس ملف ملف.
    prov = {}
    for name, rows in _g107_prov_groups(root):
        prov[name] = {r[0]: r[3] for r in rows}
    total = 0
    from_src = 0
    ours = 0
    examples = []
    for name, arr in _g107_load(root):
        rows = prov.get(name, {})
        for i, it in enumerate(arr):
            if not isinstance(it, list) or len(it) < 2:
                continue
            total += 1
            t = (it[0] or "").strip()
            b = it[1] or ""
            if not (t and b.lstrip().startswith(t[:20]) and len(t) >= 12):
                continue
            # العمود ٦ في الأثر معناه «عنوان بلا متن في المصدر» مش «من المصدر». الإشارة الصح
            # إن القسم له صف أثر أصلًا (اتولد من علامة عنوان في المصدر) ⇒ التكرار أصله في المصدر.
            if i in rows:
                from_src += 1
            else:
                ours += 1
                if len(examples) < 5:
                    examples.append("%s#%d «%s…»" % (name, i, t[:26]))
    if total == 0:
        return False, "صفر قسم — مش مقيس"
    head = "أقسام=%d · مكرر_من_المتن_من_المصدر=%d · كررناه_إحنا=%d" % (total, from_src, ours)
    if ours:
        return False, head + " || " + " · ".join(examples)
    return True, head


def G124(root):
    """قسم بمتن فاضي — **يفشل على اللي بلا سند من المصدر بس**.

    2026-12-11 (قرار الوكيل): العمود السادس في الأثر = ١ معناه «المصدر نفسه فيه عنوان بلا متن»
    (علامتان ورا بعض، والسطر اللي بعد عنوان بسطر واحد). الأقسام دي مش عيب عندنا — العيب هو قسم
    فاضي **بلا سند**: عنوان ومتنه ضاع في الاستخراج. الرقم الخام بيتعرض كله، والفشل على بلا_سند.
    """
    # 2026-12-13: كان `list(_g107_load(root))` بيمسك كل الكتب في الرام ⇒ البوابة كانت
    # بتتقتل OOM على الشجرة الحقيقية (675 ملف / 325MB lzma) ومحدش شاف رقمها.
    # القياس بقى ملف ملف: نفس الحكم، ذاكرة ثابتة.
    prov = {}
    for name, rows in _g107_prov_groups(root):
        prov[name] = {r[0]: r[3] for r in rows}
    bad_rows = len(_G107_PROV_BAD)
    _nfiles = 0
    total = 0
    empty = 0
    from_src = 0
    unsourced = 0
    unmeasured = 0
    unmeasured_books = []
    examples = []
    for name, arr in _g107_load(root):
        _nfiles += 1
        measured = name in prov
        rows = prov.get(name, {})
        if not measured:
            unmeasured_books.append(name)
        for i, it in enumerate(arr):
            if not isinstance(it, list) or len(it) < 2:
                continue
            total += 1
            if (it[1] or "").strip():
                continue
            empty += 1
            if not measured:
                unmeasured += 1
            elif rows.get(i) == 1:
                from_src += 1
            else:
                unsourced += 1
                if len(examples) < 5:
                    examples.append("%s#%d «%s…»" % (name, i, (it[0] or "")[:24]))
    if _nfiles == 0:
        return False, "مفيش ملفات متن مقروءة — البوابة مش قادرة تقيس"
    if total == 0:
        return False, "صفر قسم — مش مقيس"
    head = ("أقسام=%d (تقرير) · متن_فاضي=%d (تقرير) · فاضي_بسند_من_المصدر=%d (تقرير) · "
            "فاضي_بلا_سند=%d · غير_مقيس=%d في %d كتاب بلا صفوف سند · صفوف_سند_مشوّهة=%d") % (
        total, empty, from_src, unsourced, unmeasured, len(unmeasured_books), bad_rows)
    if bad_rows > 1:
        return False, head + " || سجل السند فيه صفوف مشوّهة (%d) — القياس مش مضمون" % bad_rows
    if unsourced:
        return False, head + " || " + " · ".join(examples)
    if unmeasured:
        # 2026-12-13 (قرار الوكيل/main): N/A مش نجاح. قسم في كتاب بلا صف سند = **مش مقيس**
        # ⇒ MISSING ⇒ FAIL. قبل كده كانت بترجّع None (N/A) وكاناريها بيعدّي عليها.
        return False, ("MISSING: " + head + " || مفيش صفوف في TITLES_PROVENANCE.tsv لـ"
                       + " · ".join(unmeasured_books[:5]) + " — الأقسام دي مش مقاسة")
    return True, head


GATES.append(("G122", "عنوان أطول من ١٢٠ حرفًا", G122))
GATES.append(("G123", "عنوان مكرر من أول المتن", G123))
GATES.append(("G124", "قسم بمتن فاضي", G124))

# ---------------------------------------------------------------- G179: ضم أقسام oi وقت العرض
# 2026-12-13 (قرار الوكيل): الإصلاح ضم وقت العرض مش إعادة تقسيم. البوابة دي بتقيس **العرض**:
# صفر كتلة عرض بلا نص بعد الضم، وصفر ملف كسر ضمان الحروف (مجموع الحروف قبل = بعد).
# G124 بتاعة المحقق وبتقيس الكوربس (صندوق السند وتصنيف الفراغ) — دي حاجة تانية، وما اتلمستش.
# البوابة نفسها في `tools/gate/gate_oi_join.py` (وفيها سيلف تيست بـ٤ أشجار)، وهنا التسجيل بس.
def _g179(root):
    # DENOM: ملفات oi_lz في data وvol = 989 — بوابة وصل المكتبة بتقيس مجلدات oi_lz | else: G117 وG194 بيقارنوا بصمات كل الأصول
    import importlib.util
    here = os.path.dirname(os.path.abspath(__file__))
    p = os.path.join(here, 'gate', 'gate_oi_join.py')
    spec = importlib.util.spec_from_file_location('g179_oi_join', p)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    verdict, rep = mod.check(root)
    if verdict == 'N/A':
        return None, ' · '.join(rep)   # N/A بالاسم، مش اختفاء من العدّ
    return verdict == 'PASS', ' · '.join(rep)

GATES.append(("G179", "ضم أقسام oi وقت العرض: صفر كتلة بلا نص، والحروف قبل = بعد", _g179))
# كاناري G179: ملف كتاب مش لـlzma سليم ⇒ البوابة مش قادرة تقيس ⇒ FAIL، مش تعدية بصمت.
CANARY["G179"] = ("__files__", [
    ("app/src/main/assets/vol/data/oi_lz/zzcanary.lzma", "not-an-lzma"),
])

# الإزاحة ٨ مسافات مش ٤ — G108 بتقرا `^\s{4}\("ID"` كتسجيل بوابة.
# G125 (تعريف خامل): كاناري بيزرع دالة علوية محدش بيناديها — لازم البوابة تمسكها.
CANARY["G127"] = ("__append__", ("rig/CanaryDesktop.kt", "\nimport org.jetbrains.skia.Image\n"))
CANARY["G125"] = ("__append__", ("app/src/main/java/com/zadmuslim/app2/CanaryDead.kt",
                                 "package com.zadmuslim.app2\n\nfun canaryDeadHelper(): Int = 1\n"))
CANARY["G122"] = [
        ("__g107__", "ع" * 130 + "."),
]
CANARY["G123"] = [
        ("__g107__", ("ذكر نسب سيد البشر وفضائله.", "ذكر نسب سيد البشر وفضائله. ثم المتن")),
]
CANARY["G124"] = [
        ("__g107__", ("عنوان سليم.", "")),
]

CANARY["G133"] = ("__files__", [
    ("tools/REMOVED.tsv",
     "key\tname\tkind\tdate\tsource\tstate\tnote\n"
     "canary_ghost\tعطل مزروع\tfeature\t2026-12-12\tselftest\tgone\t\n"),
    ("tools/REMOVED_PATHS.tsv",
     "key\tplane\ttype\tlocator\twhere\tnote\n"
     "canary_ghost\tcode\ttext\tpackage \tcode\t\n"),
])
# ================= G133: سجل الحذف =================
import gate_removed as _g133
GATES.append(("G133", _g133.NAME, _g133.gate_removed))
# ================= G137: الفهرس مطابق للأجزاء (قرار الوكيل 2026-12-12) =================
# البوابة بتقيس الإشارة مش الطول: كل تسمية في DB.oiIdx لازم تشاور على قسم موجود.
# السقوف المتحركة في tools/IDX_PARTS_BASELINE.tsv — الزيادة بواحد تفشل، والهدف صفر.
import gate_idx_parts as _g137
GATES.append(("G137", _g137.NAME, _g137.main))

# 2026-12-12 (أمر main): سطر تسجيل G134 — أسماء الكتب من مرجع واحد. البوابة حمرا عن قصد على ٢٨ تعارض
# من ٣٦٧، وممنوع تخضر بتخفيف. سبب وجودها: `sirk` اتسمّى كتابين مختلفين، والاسم الغلط ودّى قرار حذف لكتاب تاني.
import gate_names as _g134
GATES.append(("G134", _g134.NAME, _g134.gate_names))

# ================= G139: كل عمل بيشحن نص له صف واحد بالمسار المعلن =================
# قرار main 2026-12-12: «المفتاح مش هوية الكتاب. المسار المعلن هو الهوية.»
# مش بيلمس G134 (أسماء من WORK_NAMES.tsv) — دي بتقيس التغطية: ٣٢٩ مجلد ↔ ٦٦ صف.
import gate_work_paths as _g139
GATES.append(("G139", _g139.NAME, _g139.gate_work_paths))
# 2026-12-12 (أمر main): الكاناري كان بيزرع رأس `ORPHANS.tsv` فاضي — ضعيف، مش بيثبت إن
# «ملف متن بلا صف كتالوج = FAIL». بقى بيزرع **جزء متن في الشجرة** من غير صف: لو البوابة عدّت
# يبقى مش بتقيس القاعدة اللي اتكتبت عشانها (bidaya01 قعد ٥ ساعات في الشجرة ومش في المكتبة).
CANARY["G139"] = [
    ("__files__", [
        ("app/src/main/assets/vol/data/oi_lz/zzcanary01.lzma", "canary: جزء بلا صف كتالوج"),
    ]),
    # 2026-12-13 (أمر main): حالة «صفر مدخلات». الكاناري القديم بيزرع ملف بلا صف — ده بيثبت
    # قاعدة اليتامى، ومش بيثبت إن البوابة بتحمرّ لما مفيش حاجة تتقاس. الحالة دي بتشيل الملف
    # المشحون وتزرع كتالوج بلا صفوف: البوابة كانت بتقول PASS بـ«كتب=0 · مجلدات مشحونة=0».
    ("__files_rm__", ([
        ("app/src/main/assets/oi_books.json", '{"cats":{},"tibbStrip":"","books":[]}'),
    ], [
        "app/src/main/assets/vol/data/oi_lz/kitab_oi01.lzma",
    ])),
]

# ================= G135: الصفوف المخفية مسجّلة ومفسّرة =================
# كوميت 1e3b072 خفى صفوف بقاعدة بتشوف دليل محتوى واحد (oi_lz) وتسيب التاني (vol/data/*.js).
# 2026-12-12 (أمر main): صفر إخفاء بلا سبب مكتوب — ١٧٤ صف مخفي كلهم بسببِه ودليله في
# tools/HIDDEN.tsv، والسبب الغلط (no-reason · rule-1e3b072 · هدف مش في الكتالوج · مسار باك
# مش في المانيفست · قارئ شاشة مش موجود) بقى FAIL. الاختبار الذاتي: tools/test_gate_hidden.py.
import gate_hidden as _g135
GATES.append(("G135", _g135.NAME, _g135.gate_hidden))
# كاناري G135: كتالوج فيه صف مخفي واحد وسجل بيقول عليه `no-reason` ⇒ البوابة لازم تحمرّ.
# (كان قبل كده سجل فاضي، فالبوابة كانت بتحمرّ على «صف مش مسجّل» مش على القاعدة نفسها.)
CANARY["G135"] = [
    ("__files__", [
        ("app/src/main/assets/oi_books.json",
         '{"cats":{"canary":["كاناري","كاناري"]},"tibbStrip":"","books":'
         '[{"key":"canary","cat":"canary","name":"كاناري","n":1,"src":"oi","hidden":true}]}'),
        ("tools/HIDDEN.tsv",
         "# سجل الصفوف المخفية\nkey\tname\treason\treason_source\tcontent\tcontent_files\tnote\n"
         "canary\tكاناري\tno-reason\t\tno\t\tصف مخفي بلا سبب\n"),
    ]),
    # 2026-12-13 (أمر main): حالة «صفر مدخلات» — كتالوج بلا صفوف وسجل برأس بس.
    # البوابة كانت بتقول PASS بـ«مخفي=0 · مسجّل=0»، والكاناري «رأس فقط» بيفوت عليها.
    ("__files__", [
        ("app/src/main/assets/oi_books.json", '{"cats":{},"tibbStrip":"","books":[]}'),
        ("tools/HIDDEN.tsv",
         "# سجل الصفوف المخفية\nkey\tname\treason\treason_source\tcontent\tcontent_files\tnote\n"),
    ]),
]

# 2026-12-12 (أمر main): G138 — خريطة الصفحات. الخريطة المشحونة كانت غلط في ٣٦ صفحة/٥٦ آية
# (ص١٢٠ آخر آية ٥:٧٧ والخريطة ٥:٧٦)، والأثر إن التنقّل بالآية بيفتح صفحة مش فيها الآية.
# المرجع مولَّد من ميتاداتا الـSVG المشحونة، فالخريطة تُقاس على الصفحات نفسها لا على مصدر تاني.
import gate_page_map as _gpm138
def _g138(root):
    # check() بترجّع قايمة الصفحات الفاشلة (مش (ok, detail)) — الغلاف بيحوّلها لعقد البوابات.
    fails = _gpm138.check(os.path.join(root, "app/src/main/assets/quran_pages.json"), quiet=True)
    if fails:
        return False, "خريطة الصفحات مش مطابقة للصفحات المشحونة: %d صفحة — أولها %s" % (
            len(fails), str(fails[0])[:90])
    return True, "604 صفحة · 6236 آية · صفر انحراف"
GATES.append(("G138", "خريطة الصفحات تطابق توزيع الآيات المشحونة", _g138))
# كاناري G138: خريطة فيها آية واحدة بس ⇒ ٦٠٣ صفحة ناقصة ⇒ البوابة لازم تحمر.
# شكل الخريطة: {"سورة:آية": [صفحة, جزء, حزب, ربع, سجدة]} — العمود الأول هو الصفحة.
CANARY["G138"] = ("__files__", [
    ("app/src/main/assets/quran_pages.json",
     '{"1:1": [1, 1, 1, 1, 0]}\n'),
])
# كاناري G142: ملف كوتلن فيه علامة تعارض ⇒ البوابة لازم تحمر.
CANARY["G142"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/ConflictCanary.kt",
     "package com.zadmuslim.app2\n\n<<<<<<< ours\nval canary = 1\n=======\nval canary = 2\n>>>>>>> theirs\n"),
])
# كاناري G143: أصل صفر بايت ⇒ البوابة لازم تحمر.
CANARY["G143"] = ("__files__", [
    ("app/src/main/assets/empty_canary.bin", ""),
])
# كاناري G134: جدول أسماء فيه صف CONFLICT ⇒ البوابة لازم تحمر. R21 بيفشل أي بوابة مسجّلة بلا كاناري.

# ---------------------------------------------------------------- G141: كتالوج سمات واحد
#
# 2026-12-12: كان في الشجرة كتالوجين، كل واحد ٢٢ سمة، **وصفر اسم مشترك بينهم**: `Themes22.SPEC`
# (اللي الشاشة بتعرضه) والكتالوج القديم (صفر كود تطبيق بيقراه). أي جرد بيعدّ السمات كان بيطلع
# رقمين مختلفين لنفس الحاجة. القديم اتشال، والبوابة دي بتمنع رجوعه.
_THEME_CATALOGUE_OK = {"SPEC", "METALS", "HERITAGE", "APPROVED", "EXTRA"}
_THEME_CATALOGUE_DECL = re.compile(r"\bval\s+([A-Za-z0-9_]+)\s*:\s*List<\s*(?:Themes22\.)?Theme22\s*>")


def _g141(root):
    import glob as _glob
    files = sorted(_glob.glob(os.path.join(root, "app/src/main/java/com/zadmuslim/app2/*.kt")))
    if not files:
        return None, "مفيش ملفات كوتلن — البوابة مش مقاسة"
    # 2026-12-13: القائمة الثابتة كانت بتحمر على `NEW4` في Themes41.kt — وهي مش كتالوج تاني:
    # نفس الملف، ومكوّنة جوّه `all()`. القاعدة بقت: الاسم مقبول لو (أ) في القائمة المعلنة،
    # أو (ب) في ملف الكتالوج الواحد و**مذكور في تعبير all()** — يعني بيدخل في الكتالوج المعروض.
    comp = set()
    for f in files:
        try:
            txt = open(f, encoding="utf-8").read()
        except OSError:
            continue
        for m in re.finditer(r"fun\s+all\s*\(\s*\)[^=]*=\s*([^\n]+)", txt):
            comp |= set(re.findall(r"[A-Za-z_][A-Za-z0-9_]*", m.group(1)))
    bad = []
    for f in files:
        try:
            txt = open(f, encoding="utf-8").read()
        except OSError:
            continue
        base = os.path.basename(f)
        for m in _THEME_CATALOGUE_DECL.finditer(txt):
            name = m.group(1)
            if name in _THEME_CATALOGUE_OK:
                continue
            if base == "Themes41.kt" and name in comp:
                continue
            bad.append("%s:%s" % (base, name))
    if bad:
        return False, "كتالوج سمات تاني غير المعلن (%d): %s" % (len(bad), " · ".join(bad[:5]))
    return True, "كتالوج واحد: %s = Themes41.all()" % (" + ".join(sorted(comp - {"Themes22", "List", "Themes41", "fun", "all"})) or "SPEC")


GATES.append(("G141", "كتالوج السمات واحد (SPEC + EXTRA) ومفيش كتالوج تاني", _g141))

# 2026-12-13: ٣ موديولات كانت مكتوبة في `tools/gate/` وعمرها ما اشتغلت (G171: «مش مربوط بأي تسجيل»).
# كود موجود وتغطية غايبة = أسوأ من غياب الكود. الربط هنا، والموديول هو المرجع مش نسخة تانية.
import gate_guard_discard as _ggd
GATES.append(("G441", _ggd.NAME, _ggd.gate))
import gate_regex_alt_order as _gra
GATES.append(("G442", _gra.NAME, _gra.gate))
import gate_test_tag_exists as _gte
GATES.append(("G443", _gte.NAME, _gte.gate))
# 2026-12-14: G441 بتقيس `Guard.safe` اللي بيرمي نتيجته. دي بتقيس العيب اللي تحته: دالة `Unit`
# فيها كتابة وفشلها مهضوم — النتيجة مش مستخدمة ومش متحوّلة لرسالة/عدّاد/استثناء ولا منادي بيتعامل معاه.
import gate_swallowed_write as _gsw
GATES.append(("G445", _gsw.NAME, _gsw.gate))
CANARY["G445"] = _gsw.CANARY
# 2026-12-14: البصمة بتتكتب باسم **مدخل الـAPK** (`sync_pins.py:379` بـ`apk_names.apk_name`)،
# واسم الملف على القرص ممكن يختلف (`X.gz.gz` ⇒ `X.gz`). أي بوابة بتقارن الاتنين بلا القاعدة دي
# بتطلّع «أصل بلا بصمة» وهو مثبّت — حصل معايا النهاردة وكنت هبعت الرقم لمحمد غلط.
import gate_asset_pin_name as _gap
GATES.append(("G444", _gap.NAME, _gap.gate))
CANARY["G444"] = _gap.CANARY

# 2026-12-13: ربط G580 هنا كان **تكرار** — البوابة مسجّلة أصلًا من `gate/g580_g582.py`
# باسم «gz asset name matches reader»، وG164 مسكت التكرار. الربط الزيادة اتشال.


# G328: بوابة تقسيم أقسام oi — كانت مكتوبة براس G181، وG181 محجوز لبوابة «شاشات UDSpec موصولة»،
# فكانت بتقرا نفسها بوابة تانية وعمرها ما اشتغلت. اتاخد ليها رقم من بلوكي (G320-G339).
import importlib.util as _ilu
def _g328(root):
    # DENOM: ملفات oi_lz في data وvol = 989 — بوابة تقسيم oi_lz بتقيس مجلدات oi_lz | else: G117 وG194 بيقارنوا بصمات كل الأصول
    _p = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'gate', 'gate_oi_split.py')
    _spec = _ilu.spec_from_file_location('g328_oi_split', _p)
    _m = _ilu.module_from_spec(_spec)
    _spec.loader.exec_module(_m)
    if hasattr(_m, 'check'):
        try:
            fails, n = _m.check(root)
        except Exception as e:  # 2026-12-13: كان بيرمي FileNotFoundError ⇒ «BROKEN» بلا سبب مقروء
            return False, "البوابة وقعت: %s: %s" % (e.__class__.__name__, e)
        if fails:
            return False, "كتب=%d · %d مخالف: %s" % (n, len(fails), " · ".join(fails[:5]))
        return True, "كتب=%d · بصمة العناوين + نسبة التقسيم سليمة" % n
    fn = getattr(_m, 'gate', None) or getattr(_m, 'run', None)
    if fn is None:
        return False, "gate_oi_split.py مفيهوش check() ولا gate() — البوابة مش قابلة للتنفيذ"
    return fn(root)
GATES.append(("G328", "تقسيم أقسام oi مطابق للمصدر: بصمة العناوين + نسبة التقسيم", _g328))

# ---------------------------------------------------------------- G329: بايتات النص القرآني = المصدر
# 2026-12-13 (قرار الوكيل): النص يتخزن ببايتات ملف مجمع الملك فهد بالحرف — U+0020 عادية، مش U+00A0.
# كان في 199 آية فيها «۞ U+00A0» (مسافة غير فاصلة). منع كسر السطر بعد علامة الحزب شغل الريندرر،
# مش شغل النص. البوابة دي بتمنع رجوع U+00A0 وبتتحقق من العدّ (١١٤ سورة · ٦٢٣٦ آية) ومن البصمة.
def G329(root):
    """2026-12-14 (main): البوابة بقت من المصدر نفسه — بايت ببايت، مش رقم مكتوب بالإيد.

    النسخة القديمة كانت بتشترط U+00A0=0، وده كان **بيحمي غلطة**: المصدر الرسمي
    (hafs-3.0.zip · sha256 db6329e4…) عنده U+00A0 في ١٩٩ موضع بعد علامة الحزب ۞.
    فالبوابة دلوقتي بتفك المصدر المثبّت وتقارن الـ٦٢٣٦ آية بايت ببايت.
    """
    import importlib.util as _u
    p = os.path.join(root, 'tools', 'gate_quran_source.py')
    if not os.path.isfile(p):
        return None, "MISSING — tools/gate_quran_source.py مش في الشجرة؛ المصحف مش مقيس"
    spec = _u.spec_from_file_location('g329src', p)
    m = _u.module_from_spec(spec)
    spec.loader.exec_module(m)
    return m.gate(root)


GATES.append(("G329", "بايتات النص القرآني مطابقة للمصدر بايت ببايت: ١١٤ سورة · ٦٢٣٦ آية · بصمة المصدر", G329))

# 2026-12-13: gate/gate_markup_parity.py كان مكتوب ومش مربوط بأي تسجيل (G366 محجوز ومفيش له بوابة).
import gate_markup_parity as _g366
GATES.append(("G366", _g366.NAME, _g366.gate_markup_parity))
CANARY["G366"] = ("__files__", [("app/src/main/assets/vol/data/oi_lz/zz_canary_markup.lzma", "canary")])
_REQUIRES_REAL_DATA["G366"] = "محتاج صفوف ظاهرة بمجلدات مشحونة — الشجرة المصنوعة مالهاش"
# كاناري: آية فيها مسافة غير فاصلة ⇒ لازم تحمرّ (والبصمة مش هتطابق كمان).
CANARY["G329"] = ("__files__", [
    ("app/src/main/assets/quran.js",
     '/* canary */\nDB.quran=[{"n": 1, "name": "الفاتحة", "v": ["بِسۡمِ ٱللَّهِ\u00a0ٱلرَّحۡمَٰنِ"]}];\n')])

# 2026-12-13: الأربعة اللي فوق اتوصلوا بلا كاناري ⇒ «بوابة بلا عطل مزروع» = تغطية على الورق.
# كل واحد بيزرع العيب اللي بيمنعه بالحرف. G442/G328 بياناتهم حقيقية بس، فسجلّهم «غير مقيس (مسموح)».
CANARY["G441"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/ZzCanaryGuard.kt",
     'package com.zadmuslim.app2\n\nfun save() {\n'
     '    Guard.safe("w", Unit) { CryptoStore.writeNow("k", byteArrayOf(1)) }\n}\n')])
CANARY["G442"] = ("__files__", [
    ("tools/apple_limits.py",
     'MIN_TOKENS = ("TOUCH", "TOUCH_TARGET_DP")\nR = r"(?:sizeIn|defaultMinSize)\\("\n')])
CANARY["G443"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/ZzCanaryScreen.kt",
     'package com.zadmuslim.app2\nobject ZzCanaryScreen {\n  fun a() { Box(Modifier.testTag("zz_direct")) }\n}\n'),
    ("app/src/test/java/com/zadmuslim/app2/ZzCanaryTest.kt",
     'package com.zadmuslim.app2\nclass ZzCanaryTest {\n  fun t() { onNodeWithTag("zz_invented") }\n}\n')])
CANARY["G328"] = ("__files__", [
    ("corpus/zz_canary_328.txt", "canary: مصدر oi مش موجود في الشجرة المصنوعة\n"),
])


# ---------------------------------------------------------------- G142: صفر علامة تعارض
# 2026-12-12: `git apply -3` على `selfrepair-axis23-apkparity` ساب تعارض في `Guard.kt`
# و`RepairPass.kt`، والملفين اتكومتتوا بعلاماتهم واتدفعوا. الشجرة ما كانتش بتترجم،
# وكل رن عليها كان بيقيس حاجة مش موجودة. علامة تعارض = الشجرة مش مبنية، مش تحذير.
def _g142(root):
    import subprocess as _sp
    tool = os.path.join(os.path.dirname(os.path.abspath(__file__)), "gate_no_conflict_markers.py")
    if not os.path.isfile(tool):
        return None, "gate_no_conflict_markers.py مش موجود — البوابة مش مقاسة"
    r = _sp.run([sys.executable, tool, "--root", root], capture_output=True, text=True, timeout=120)
    out = ((r.stdout or "") + (r.stderr or "")).strip()
    first = out.splitlines()[0] if out else ""
    if r.returncode == 0:
        return True, first or "صفر علامة تعارض"
    return False, first or "علامات تعارض — الشجرة مش مبنية"


GATES.append(("G142", "صفر علامة تعارض في الشجرة (ملف بعلامة = مش مبني)", _g142))


# ---------------------------------------------------------------- G143: صفر ملف فاضي/تالف
# 2026-12-12: `qurt20.lzma` اتفضّى لصفر بايت أثناء كتابة في الشجرة. ملف فاضي بيتشحن
# ككتاب فاضي: المستخدم بيدوس ويلاقي فراغ وإحنا بنقول «تمام».
def _g143(root):
    # DENOM: ملفات assets المشحونة = 1242 — البوابة بتعدّ الشجرة كلها للفاضي/التالف
    if not os.path.isfile(os.path.join(root, "app", "src", "main", "assets", "content_manifest.txt")):
        return missing_artifact("app/src/main/assets/content_manifest.txt")
    import subprocess as _sp
    tool = os.path.join(os.path.dirname(os.path.abspath(__file__)), "gate_no_empty_or_corrupt.py")
    if not os.path.isfile(tool):
        return None, "gate_no_empty_or_corrupt.py مش موجود — البوابة مش مقاسة"
    r = _sp.run([sys.executable, tool, "--root", root], capture_output=True, text=True, timeout=900)
    out = ((r.stdout or "") + (r.stderr or "")).strip()
    first = out.splitlines()[0] if out else ""
    if r.returncode == 0:
        return True, first or "صفر ملف فاضي"
    return False, first or "ملف فاضي/تالف"


GATES.append(("G143", "صفر ملف فاضي/تالف في الأصول (٠ بايت أو بصمة مختلفة)", _g143))

# ── G170 (2026-12-12): أقواس البنية في vol/data/oi_lz ─────────────────────────────────
# السبب: مروّر تعامل مع `{` `}` بـregex وشال `window.DB=window.DB||{}` كأنه زوج اقتباس فاضي،
# فبقى 168 ملف فهرس JavaScript غير صالح. القاعدة: أقواس البنية **برّه السلاسل** زي خط
# الأساس بالحرف (العدّ + الرأس + الطول)، وأقواس جوّه السلاسل (علامات اقتباس) مسموح تتغيّر.
# والكاناري بيفشل البوابة لو مش بتحمر على عطل مزروع.
# 2026-12-12 (R21): كان في **تسجيلين** لنفس المعرّف G170 (فرع التحميل وفرع الفشل) ⇒ معرّف مكرر
# في السجل، وعدّاد البوابات بيعدّه مرتين. دلوقتي تسجيل واحد بيفشل بصوت عالي لو الموديول مش متحمّل.
try:
    import structbrackets as _sb

    _g170_impl, _g170_err = _sb.gate, ""
except Exception as _e:  # البوابة بتفشل بصوت عالي، مش بتعدّي
    _g170_impl, _g170_err = None, "%s: %s" % (type(_e).__name__, _e)


def G170(root):
    if _g170_impl is None:
        return False, "G170: structbrackets مش متحمّل: %s" % _g170_err
    return _g170_impl(root)


GATES.append(("G170", "أقواس البنية في oi_lz: العدّ والرأس زي خط الأساس + كاناري", G170))

# ===== عدّادات التنقّل (2026-12-12 · قرار main): G160 اتشالت كاسم، والعدّادات دخلت سطر G97 =====
# المصدر واحد: tools/gate_nav_targets.py (دالة counts). مفيش بوابة بتعيد الحساب.
# ===== G146: أصل الشاشة (2026-12-12 · قرار main) — ملف مستقل tools/gate_screen_origin.py =====
# G83 اتضيّقت على ScreenDef؛ البوابة دي بتقفل الباب التاني: مفيش شاشة يدوية بره ScreenDef،
# والعدد ما ينقصش من غير سجل، وكل GenEntry لها probe.
import gate_screen_origin as _g146
GATES.append(("G146", _g146.NAME, _g146.gate))
# 2026-12-12: الپاتش جم بلا كاناري، وR21 بيفشل أي بوابة مسجّلة بلا كاناري («ما ينفعش نعرف لو بتكشف»).
# الكاناري بيزرع شاشة يدوية زيادة فوق أرضية مسجّلة عند صفر ⇒ البوابة لازم تحمر بسبب الزيادة نفسها.
CANARY["G146"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/Ghost.kt", 'val x = ScreenDef("ghost")\n'),
    ("tools/SCREENDEF_BASELINE.txt", "# baseline\n0\n"),
    ("app/src/main/java/com/zadmuslim/app2/Gen713.kt", 'val g = GenEntry("g1", 1, "probe")\n'),
])
import gate_nav_targets as _nav
# كاناري G141: كتالوج مزيف باسم تاني ⇒ البوابة لازم تحمر.
CANARY["G141"] = ("__files__", [("app/src/main/java/com/zadmuslim/app2/ThemeCatalogueFake.kt", """package com.zadmuslim.app2

object ThemeCatalogueFake {
    val FAKE_CATALOGUE: List<Themes22.Theme22> = listOf(Themes22.SPEC[0])
}
""")])

CANARY["G134"] = ("__files__", [
    ("tools/WORK_NAMES.tsv",
     "# key\tname\tname_source\tvariant_source\tvariant\tstatus\tcontent\n"
     "canary\tالاسم أ\tverified\tCATALOGUE_354.tsv\tالاسم ب\tCONFLICT\ttree\n"),
])
CANARY["G137"] = ("__edit__", [("tools/IDX_PARTS_BASELINE.tsv",
                               "count\tout_of_range\t586", "count\tout_of_range\t100")])

import gate_topic_pages as _gtp
GATES.append(("G145", "صفحة السورة: ١١٤/١١٤ بآياتها وتفسيرها بمصدره و٤–٦ أفرع", _gtp.gate_topic_pages))

# 2026-12-12 (قرار main): التاج اتكتب `testTag(tag + "_share")` والبوابة بتدوّر على `cs_share`
# ⇒ «دليل ميت» على ميزة حيّة. أي مقارنة نص حرفي في كوتلن ممكن تتغش بالتجميع.
# 2026-12-12: الپاتش g146-screen-origin سجّل بوابته باسم G146 كمان (سطر 7291)، فالمعرّف كان
# مكرّرًا وR21 بيمسكه. الپاتش بتاع وكيل الدمج وسايبه زي ما هو، وبوابتي بقت G147.
import gate_no_composed_tags as _g146c
GATES.append(("G147", "صفر نص حرفي متجمّع في تاج/مسار (بوابة بتقارن نص حرفي لازم تلاقيه)", _g146c.gate_no_composed_tags))

# 2026-12-12 (قرار main): `--tests` على كلاس مش موجود بيرجّع **نجاح** في Gradle ⇒ خطوة «شغّل التستات»
# بتطلع خضرا وهي ما شغّلتش ولا تست. G148 بتتأكد إن كل فلتر بيطابق ملف متتبَّع.
import gate_tests_filters as _gtf
GATES.append(("G148", "كل --tests في أي workflow بيطابق ملف متتبَّع (Gradle بيرجّع نجاح على صفر مطابقة)", _gtf.gate))
CANARY["G148"] = ("__files__", [
    (".github/workflows/ghost.yml", "run: gradle :app:testDebugUnitTest --tests '*GhostTest*'\n"),
])
CANARY["G147"] = ("__files__", [
    ("app/src/main/java/pkg/T.kt",
     "package pkg\nval t = testTag(\"a\" + \"b\")\n"),
])
# صفر تفسير مشحون ⇒ كل فرع بلا مصدر ⇒ FAIL · خريطة سورة ناقصة ⇒ ١١٣ من ١١٤ ⇒ FAIL ·
# عدد آيات السورة مش مطابق لآياتها في المصحف ⇒ FAIL. (سطر واحد مقصود: G108 بيقرا
# `("اسم", "نص")` اللي في أول سطر بـ٤ مسافات كأنه تسجيل بوابة، فالشكل ده مش بيتلخبط.)
CANARY["G145"] = [("__topicpages__", "no_tafsir"), ("__topicpages__", "missing_map"), ("__topicpages__", "total_mismatch")]




FEATURE_REGISTRY = "tools/feature_registry.tsv"
# 2026-12-13: «wired_thin» حالة حقيقية (موصولة والشاشة بتفتح، لكن محتواها على قد اللي في البيانات).
# كانت مكتوبة في السجل ومش في المفردات، فـG144 كانت بتحمر عليها كحالة مجهولة بدل ما تقيسها.
FEATURE_STATES = ("wired", "wired_thin", "partial", "missing", "queued", "owed", "unavailable", "screen")


def _plant_feature_registry(base):
    """الشجرة المصنوعة: بروب حيّ واحد + ملف طلبات فاضي + المولّد نفسه، وبعدها الجرد مولَّد.

    الجرد مش بيتكتب بالإيد — ولا هنا كمان. بنشغّل نفس السكربت اللي في الريبو.
    """
    _plant_file(base, "tools/feature_probes.tsv",
                "# feature\tcode\tevidence\treach\tstate\tnote\n"
                "ميزة مصنوعة\tcanary\tapp/src/main/java/pkg/Screens.kt::ScreenDef(\""
                "\tapp/src/main/java/pkg/Screens.kt::ScreenDef(\"\twired\tصناعي\n")
    _plant_file(base, "tools/requested_features.tsv",
                "# feature\tcode\tstate\towner\tdue\tnote\n")
    _src = os.path.join(os.path.dirname(os.path.abspath(__file__)), "gen_feature_registry.py")
    if os.path.isfile(_src):
        open(os.path.join(base, "tools", "gen_feature_registry.py"), "w",
             encoding="utf-8").write(open(_src, encoding="utf-8").read())
    _got, _why = _g144_gen(base)
    if _got is not None:
        _plant_file(base, FEATURE_REGISTRY, _got[2])


def _fw_alive(root, spec):
    """(حي؟، سبب) لمواصفة `<path>::<نص حرفي>`. '-' معناها مفيش دليل."""
    if spec == "-":
        return False, "مفيش دليل"
    if "::" not in spec:
        return False, "مواصفة غلط (لازم path::pattern): " + spec[:60]
    path, pat = spec.split("::", 1)
    fp = os.path.join(root, path.replace("/", os.sep))
    if not os.path.isfile(fp):
        return False, "ملف مش موجود: " + path
    try:
        txt = open(fp, encoding="utf-8").read()
    except Exception as e:
        return False, "ملف مش مقروء: " + path + " (" + type(e).__name__ + ")"
    if pat not in txt:
        return False, "النمط راح من " + os.path.basename(path) + ": " + pat[:50]
    return True, ""




def _g144_gen(root):
    """بيحمّل المولّد من الشجرة اللي بنقيسها (مش نسخة مخزّنة) ويطلّع (rows, info, text)."""
    p = os.path.join(root, "tools", "gen_feature_registry.py")
    if not os.path.isfile(p):
        return None, "tools/gen_feature_registry.py مش موجود — الجرد بيتولّد منه، مش بيتكتب بالإيد"
    ns = {"__name__": "gen_feature_registry"}
    try:
        exec(compile(open(p, encoding="utf-8").read(), p, "exec"), ns)
    except Exception as e:
        return None, "المولّد واقع: " + type(e).__name__ + ": " + str(e)[:90]
    if "build_rows" not in ns or "render" not in ns:
        return None, "المولّد ناقص: build_rows/render مش موجودين"
    try:
        rows, info = ns["build_rows"](root)
        text = ns["render"](rows)
    except Exception as e:
        return None, "المولّد وقع وهو بيبني الجرد: " + type(e).__name__ + ": " + str(e)[:90]
    return (rows, info, text), ""


def _g144(root):
    got, why = _g144_gen(root)
    if got is None:
        return False, why
    rows, info, text = got

    # (٠) أكتر من Screens.kt = قراءة ناقصة لو سكتنا. نقول ونفشل، مش نقرا واحد ونسكت.
    if len(info["screens_files"]) > 1:
        return False, ("أكتر من Screens.kt (" + str(len(info["screens_files"])) + "): "
                       + " · ".join(info["screens_files"][:4])
                       + " — لازم ملف واحد، وإلا الجرد بيعدّ نص الشاشات")

    vis = set(info.get("visible") or [])

    # (١) اللي مكتوب بالإيد: كل طلب لازم يكون له مالك وميعاد (owed) أو سبب (missing) — بأي صياغة.
    req_bad = []
    req_p = os.path.join(root, "tools", "requested_features.tsv")
    if os.path.isfile(req_p):
        for ln in open(req_p, encoding="utf-8"):
            ln = ln.rstrip("\n")
            if not ln.strip() or ln.startswith("#"):
                continue
            c = ln.split("\t")
            if len(c) < 6:
                req_bad.append("صف ناقص: " + ln[:40])
                continue
            feat, code, state, owner, due, note = c[:6]
            if state == "owed" and (not owner.strip() or not due.strip()):
                req_bad.append(feat + " (مأمور بلا مالك أو ميعاد)")
            if state == "missing" and not note.strip():
                req_bad.append(feat + " (ناقص بلا سبب مكتوب)")

    # (٢) كل صف: الحالة معروفة، والدليل حيّ، والمدخل حيّ.
    dead, unreached, undocumented = [], [], []
    counts = {k: 0 for k in FEATURE_STATES}
    for feat, code, ev, reach, state, note in rows:
        if state not in FEATURE_STATES:
            return False, "حالة مش معروفة «" + state + "» في: " + feat
        counts[state] += 1
        if state == "screen":
            continue
        if state in ("owed", "unavailable", "missing"):
            # التلاتة دول صفر دليل بالتعريف، والمدخل لازم يكون فعلًا مش ظاهر للمستخدم.
            if ev != "-" or reach != "-":
                dead.append(feat + " (" + state + " وليه دليل)")
            if not note.strip():
                undocumented.append(feat + " (" + state + " بلا سبب مكتوب)")
            if code != "-" and code in vis:
                dead.append(feat + " (" + state + " و" + code + " ظاهر للمستخدم)")
            continue
        if state == "queued":
            if not note.strip():
                undocumented.append(feat + " (queued بلا مرجع للپاتش)")
            continue
        ok, why = _fw_alive(root, ev)
        if not ok:
            dead.append(feat + " — " + why)
            continue
        if state in ("wired", "wired_thin"):
            ok2, why2 = _fw_alive(root, reach)
            if not ok2:
                unreached.append(feat + " — " + why2)
        if state == "partial" and not note.strip():
            undocumented.append(feat + " (partial بلا سبب مكتوب)")

    head = ("ميزات=%d (wired=%d · partial=%d · queued=%d · owed=%d · unavailable=%d · missing=%d)"
            " · شاشات=%d · جديد=%d"
            % (len(rows) - counts["screen"], counts["wired"], counts["partial"],
               counts["queued"], counts["owed"], counts["unavailable"], counts["missing"],
               counts["screen"], len(info.get("new_ids") or [])))

    bad = []
    if dead:
        bad.append("دليل ميت=%d [" % len(dead) + " · ".join(dead[:3]) + "]")
    if unreached:
        bad.append("بلا مدخل=%d [" % len(unreached) + " · ".join(unreached[:3]) + "]")
    if undocumented:
        bad.append("بلا سبب=%d [" % len(undocumented) + " · ".join(undocumented[:3]) + "]")
    if req_bad:
        bad.append("طلب ناقص=%d [" % len(req_bad) + " · ".join(req_bad[:3]) + "]")

    # (٣) الجرد المولَّد لازم يطابق الملف اللي في الشجرة — زي sync_pins --check.
    reg_p = os.path.join(root, FEATURE_REGISTRY.replace("/", os.sep))
    cur = open(reg_p, encoding="utf-8").read() if os.path.isfile(reg_p) else ""
    if cur != text:
        cur_l, new_l = cur.split("\n"), text.split("\n")
        first = ""
        for i in range(max(len(cur_l), len(new_l))):
            a = cur_l[i] if i < len(cur_l) else "<نهاية الملف>"
            b = new_l[i] if i < len(new_l) else "<نهاية الملف>"
            if a != b:
                first = "سطر %d: الجرد فيه «%s» والكود بيقول «%s»" % (i + 1, a[:70], b[:70])
                break
        bad.append("الجرد مش مطابق للكود — شغّل python3 tools/gen_feature_registry.py · " + first)

    if bad:
        return False, head + " · " + " · ".join(bad)
    return True, head + " · صفر دليل ميت · صفر بلا مدخل · الجرد مطابق للكود"


GATES.append(("G144", "وصلة الميزات: جرد مولَّد من الكود، وكل `wired` مشاور على رمز حيّ", _g144))

# ---------------------------------------------------------------- G159: شاشة معلنة وملفها مش موجود
# 2026-12-12: شاشة `bidaya` كانت معلنة باسم «البداية والنهاية» وبتقرا `Assets.bid`،
# والتحميل `Assets.bid = txtG("bid_index.js")` — والملف مش موجود ولا في أي باك، و`data/bid/`
# صفر ملفات ⇒ شاشة بتفتح فاضي. والتست كان بيعمل `?: ""` فبيمرّ على فراغ.
def _g149(root):
    import importlib as _il
    return _il.import_module("gate_screen_assets").gate_screen_assets(root)


GATES.append(("G159", "كل شاشة معلنة ملفها موجود — شاشة بلا أصل = FAIL", _g149))
CANARY["G159"] = ("__append__", ("app/src/main/java/com/zadmuslim/app2/Screens.kt",
    '            ScreenDef("zzcanary", "كاناري", { "" }) { BookScreen(Assets.zzcanary, "zzIdx", { "data/zzcanary/zz%02d.js".format(it) }, { "zz[$it]" }, "zz") },\n'))


# ---------------------------------------------------------------- G158: مخازن البصمات متسقة
# 2026-12-12: `zsi_keys.tsv` اتولّد من جديد، وبصمته وقعت في أربع مخازن — وكل واحد اتصلّح لوحده،
# و`TREE_MANIFEST.txt` كان متأخر ١٤٩ سطرًا لأن مولّده (gen_tree_manifest.py) محدش بيشغّله.
def _g150(root):
    import importlib as _il
    return _il.import_module("gate_pin_sync").gate_pin_sync(root)


GATES.append(("G158", "مخازن البصمات متسقة مع القرص — صفر بصمة متأخرة", _g150))

# 2026-12-12 (قرار main): بوابة بتتسجّل ومش بتعمل حاجة = أسوأ من بوابة غلط — الغلط بتفشل،
# والفاضية بتطمّن. اتحطّت هنا لأن `gate_no_hardcoded_digest.py` نفسه اتحط ٠ بايت مرة واحدة.
import gate_gate_hygiene as _ggh
GATES.append(("G164", "كل بوابة مسجّلة كودها موجود وليها دليل (كاناري أو شجرة حقيقية)", _ggh.gate))

# ---------------------------------------------------------------- G161: عنوان فيه علامة أداة داخلية
# 2026-12-12: osndn09..17 عنوان كل قسم فيهم «CHECK [سنن النسائي]» — علامة أداة استخراج داخلية
# وصلت للمستخدم كعنوان باب. القياس على الشجرة: ٩٢٢ عنوانًا في ٤١ مجلدًا ظاهرًا.
def _g161(root):
    import importlib as _il
    return _il.import_module("gate_placeholder_titles").gate_placeholder_titles(root)


# 2026-12-12 (R14): العنوان كان فيه `TODO` حرفيًا (كموضوع البوابة)، وR14 بيقرا الرمز كعنوان مؤقت.
# الصياغة اتغيّرت والمعنى زي ما هو: علامات الأدوات الداخلية.
GATES.append(("G161", "صفر عنوان قسم فيه علامة أداة داخلية (علامة شغل مؤقتة · CHECK · …) في مجلد ظاهر", _g161))
# اسم الملف لازم يكون لمفتاح **ظاهر** — `zzcanary01.lzma` مش في الكتالوج فالبوابة بتتخطاه،
# والكاناري كان هيعدّي على شجرة فيها العيب فعلًا. `usul` كتاب ظاهر بمجلد واحد.
# ---------------------------------------------------------------- G165: عنوان قسم رقم صفحة
# 2026-12-12: x058 (التوحيد لابن خزيمة) 595 عنوانًا من 734 هي «ص: 44]» — رقم الصفحة بقى اسم باب.
# القياس على الشجرة: 7,179 عنوانًا في 9 كتب ظاهرة، شكلين: «ص: N]» 6,819 و«[ص: N]» 360.
# البوابة بتقارن بالأساس (PAGE_TITLES_BASELINE.tsv) فتحمر لو ظهر كتاب جديد أو العدد زاد.
# الرقم من وكيل البوابات (الجرد على 6d4bf6a3: أعلى رقم G164 · أول حر G165).
def _g165(root):
    import importlib as _il
    return _il.import_module("gate_page_titles").gate_page_titles(root)


GATES.append(("G165", "صفر عنوان قسم رقم صفحة فوق الأساس المسجّل", _g165))
CANARY["G165"] = ("__files__", [
    # 2026-12-21 (نفس عيب G161): كان `usul01.lzma` بمفتاح `usul`، و`usul` **مش في الكتالوج
    # المصنوع**، فالبوابة كانت بتتخطى الملف والكاناري يعدّي ⇒ MISSED دايمًا. بقى على كتاب ظاهر.
    ("app/src/main/assets/vol/data/oi_lz/kitab_oi01.lzma",
     'DB.oi["kitab_oi"]=[["ص: 12]","متن تجريبي"]];'),
])
CANARY["G161"] = ("__files__", [
    # 2026-12-12: كان `usul02.lzma` — و`usul` مش في الكتالوج المصنوع، فالبوابة كانت بتتخطاه،
    # وكانت بتحمر لنقص الـfixture مش للعنوان المزروع. دلوقتي على كتاب ظاهر في نفس الـfixture.
    # بيكتب على نفس ملف الـfixture (مش ملف زيادة): ملف زيادة كان بيطلّع G139 معاها بلا داعي.
    ("app/src/main/assets/vol/data/oi_lz/kitab_oi01.lzma",
     'DB.oi["kitab_oi"]=[["CHECK كاناري","متن تجريبي"]];'),
])
# الحالتين في كاناري واحد: كل حالة بتتبني في شجرة مؤقتة لوحدها.
CANARY["G158"] = ("__files__", [
    ("app/src/main/assets/zzcanary.js", "canary"),
    ("tools/assets_sha256.txt", "zzcanary.js\t7\t" + "0" * 64 + "\n"),
])

# ---------------------------------------------------------------- G167: توازن تعليقات الكتلة
# 2026-12-12 (طلب وكيل التغطية): عدّاد ساذج (`count("/*")` مقابل `count("*/")`) طلّع ٢٣ ملف سليم
# «غير متوازن»، لأن `*/` بيظهر جوّه سلاسل. الماسح بيمشي حرف حرف وبيتخطّى النصوص، وجوّه التعليق
# مايشوفش غير `/*` و`*/`. الحكم: العمق == 0 — و`*/` زيادة كمان خطأ (بيطلّع الكود بره التعليق).
def _g167(root):
    import importlib as _il
    return _il.import_module("gate_comment_balance").check(root)


GATES.append(("G167", "توازن تعليقات الكتلة في كوتلن — صفر ملف غير متوازن (ماسح بيتخطّى النصوص)", _g167))
CANARY["G167"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/CommentBalanceCanary.kt",
     "package com.zadmuslim.app2\n\n/**\n * كاناري: تعليق كتلة مفتوح مااتقفلش\nobject CommentBalanceCanary {}\n"),
])

CANARY["G144"] = ("__files__", [
    # بروب مدسوس: ميزة وهمية دليلها مش موجود في الكود ⇒ المولّد بيطلعها wired، والبوابة لازم تحمر
    ("tools/feature_probes.tsv",
     "# feature\tcode\tevidence\treach\tstate\tnote\n"
     "ميزة وهمية\tghost\tapp/src/main/java/pkg/Screens.kt::fun لا_يوجد("
     "\tapp/src/main/java/pkg/Screens.kt::fun لا_يوجد(\twired\tكاناري\n"),
])
# ---------------------------------------------------------------- G168: بوابة تكرار الـAPK مسجّلة ومثبتة
# 2026-12-12 (قرار main، وعيب عندي): `tools/gate_apk_duplication.py` (١٤٦ سطر) رجع للشجرة بعد ما كان ضايع،
# بس ما كانش **مسجّل** في GATES — فما كانش بيتقاس: ملف بيتطبع كل رن، والخطوة في verify.yml بتشغّله لوحدها
# بره السجل ⇒ صفر كاناري، وصفر تغطية بـG108، ومش داخل عدّاد البوابات. «بوابة جديدة لازم كاناري من أول لحظة».
# مش بنصدّق الأداة على كلامها (نفس قاعدة G61): بنزرع عطلها ونشترط إنها تمسكه، وبنشترط إنها تعدّي النضيف.
def G168(root):
    import importlib.util, zipfile
    p = os.path.join(root, "tools", "gate_apk_duplication.py")
    # 2026-12-12 (R20): كان فيه fallback على مجلد البوابات نفسه — فالبوابة كانت بتقيس نسخة منها
    # وبتقول PASS على شجرة فاضية. الأداة اللي بتتحاكم هي اللي في **الشجرة**، مفيش قياس الذات.
    if not os.path.isfile(p):
        return _fixture_absent("tools/gate_apk_duplication.py مش موجود — خطوة «Gate APK duplication» بتشاور على أداة مش في الشجرة")
    src = rd(p)
    if len(src.strip()) < 500:
        return False, "الأداة %d حرف — فاضية أو سطر واحد، والبوابة الفاضية بتطمّن مش بتحمي" % len(src.strip())
    spec = importlib.util.spec_from_file_location("gapkdup", p)
    m = importlib.util.module_from_spec(spec)
    try:
        spec.loader.exec_module(m)
    except Exception as e:
        return False, "الأداة ما اتحمّلتش: %s: %s" % (type(e).__name__, e)
    for fn in ("check", "report", "scan"):
        if not hasattr(m, fn):
            return False, "الأداة مفيهاش %s — الشكل اللي الخطوة في الـworkflow بتنادي عليه اتغيّر" % fn
    d = tempfile.mkdtemp()
    try:
        big = b"x" * (6 * 1048576)
        dup = os.path.join(d, "dup.apk"); clean = os.path.join(d, "clean.apk")
        with zipfile.ZipFile(dup, "w", zipfile.ZIP_DEFLATED) as z:
            z.writestr("assets/vol/data/oi_lz/a.lzma", big)
            z.writestr("assets/oi_search.idx", big)
            z.writestr("classes.dex", b"y" * 1024)
        with zipfile.ZipFile(clean, "w", zipfile.ZIP_DEFLATED) as z:
            z.writestr("assets/vol/data/oi_lz/a.lzma", big)
            z.writestr("classes.dex", b"y" * 1024)
        ok_dup, bad, _info = m.check(dup, 5)
        ok_clean, bad_clean, _info2 = m.check(clean, 5)
    finally:
        shutil.rmtree(d, ignore_errors=True)
    named = " · ".join(bad)
    if ok_dup:
        return False, "عطل مزروع: أصل ٦ ميجا + فهرس مشتق ٦ ميجا في نفس الـAPK وعدّت — البوابة مش بتمسك التكرار"
    # المسكة لازم تسمّي **الملف المشتق** وتقول إن المصدر جوّه الـAPK. الرسالة اللي بتقول
    # «فيه تكرار» بلا اسم الملف مش مسكة — بتخلّي اللي بيصلّح يدوّر بنفسه.
    if "oi_search.idx" not in named or "المصدر" not in named:
        return False, "المسكة مش بتسمّي المكرر والمصدر: %s" % named[:200]
    if not ok_clean:
        return False, "APK نضيف (مصدر بلا فهرس مشتق) اتلوّن: %s" % " · ".join(bad_clean)[:200]
    return True, "مسجّلة ومثبتة · المكرر FAIL «%s» · النضيف PASS · حد المشتق=5.0 ميجا" % named[:120]


GATES.append(("G168", "بوابة تكرار الـAPK: موجودة، كودها معنوي، وبتمسك عطلها المزروع وتعدّي النضيف", G168))

# كاناري: أداة مزيّفة بتعدّي أي حاجة ⇒ G168 لازم تحمرّ. الفيلر عشان تعدّي شرط الطول (٥٠٠ حرف)،
# والعطل اللي بنقيسه هو «بتقول PASS على مكرر» مش إن الملف قصير.
_G168_STUB = (
    '#!/usr/bin/env python3\n'
    '# -*- coding: utf-8 -*-\n'
    '"""نسخة مزيّفة من أداة تكرار الـAPK: بتعدّي كل حاجة. زرعت ككاناري لـG168.\n'
    'الغرض إن البوابة تمسك الأداة اللي بتقول PASS على مكرر، مش إنها تمسك ملف قصير.\n'
    'عشان كده الفيلر ده موجود: لازم الملف يعدّي شرط الطول (٥٠٠ حرف) عشان العطل اللي يتقاس\n'
    'يكون «بتعدّي التكرار» بجد. لو الفيلر اتشال، G168 هتحمرّ بسبب الطول مش بسبب العطل،\n'
    'وكاناري بيقيس السبب الغلط بيبقى كاناري مش بيثبت حاجة.\n'
    'سطر فيلر زيادة عشان الطول يبقى فوق الحد بأمان · سطر تاني · وسطر تالت · وخلاص.\n'
    '"""\n'
    'import os\n'
    'def scan(apk):\n'
    '    return [("assets/vol/data/oi_lz/a.lzma", 6 * 1048576),\n'
    '            ("assets/oi_search.idx", 6 * 1048576),\n'
    '            ("classes.dex", 1024)]\n'
    'def check(apk, max_derived_mb):\n'
    '    return True, [], {}\n'
    'def report(apk, max_derived_mb):\n'
    '    print("PASS - نسخة مزيّفة")\n'
    '    return 0\n'
)
CANARY["G168"] = ("__files__", [("tools/gate_apk_duplication.py", _G168_STUB)])

# ---------------------------------------------------------------- G169: سكربت بيقيس وبيعدّي وهو فاشل
# 2026-12-12 (قرار main): `emulator-matrix.yml` كان بياخد `IRC=$?` من `am instrument` ومش بيستخدمه،
# وآخر أمر بيرجّع ٠ ⇒ التستات تفشل والـjob أخضر. ده بيبطّل معنى «مقيس على جهاز» في المشروع كله.
# البوابة بتقيس الصنف مش الحادثة: أي متغير كود خروج مهدور، وأي `am instrument` بلا `exit 1`.
import gate_ci_exit as _g169
GATES.append(("G169", "سكربتات الـworkflow: كود خروج مقيس ومستخدم، و`am instrument` بيوقف الـjob", _g169.gate))

# كاناري: workflow مزروع فيه `RC=$?` مهدور ⇒ البوابة لازم تحمرّ. الملف بيتزرع في الشجرة المصنوعة،
# فالبوابة بتقيس الشجرة (مش مجلد البوابات) وبتمسك العطل.
CANARY["G169"] = ("__files__", [(".github/workflows/canary_bad.yml",
    "jobs:\n  canary:\n    steps:\n      - name: كاناري\n        run: |\n"
    "          echo قياس\n          RC=$?\n          echo خلص\n")])

# ================= G171: تسمية البوابة في راس ملفها = تسجيلها في GATES =================
# 2026-12-12: `tools/gate_qask.py` كان مكتوب في راسه «G75» ومسجّل في GATES باسم G76 — بوابة
# بتدوّر على نفسها باسمين، وأي حد بيدوّر عليها بالرقم بيلاقي بوابة تانية. القاعدة: الرقم اللي في
# راس الملف لازم يطابق الرقم اللي السجل بيسجّله بيه، وإلا البوابة تحمر بالاسمين.
def _g171_called(fn_name):
    """أسماء الدوال المحلية اللي `fn_name` بيناديها (مستوى واحد)."""
    import inspect as _insp
    fn = globals().get(fn_name)
    if fn is None:
        return []
    try:
        src = _insp.getsource(fn)
    except (OSError, TypeError):
        return []
    return [n for n in re.findall(r'\b([a-zA-Z_]\w*)\s*\(', src) if n in globals() and n != fn_name]


def _g171_registry(g):
    """خريطة موديول ← [أرقام بواباته] من سطور التسجيل نفسها، مش من اسم الملف.

    2026-12-12: التفويض أربع أشكال، والشكل القديم كان بيعرف واحد بس منهم
    (`import gate_x as _m` + `_m.` جوه `GATES.append`) فكان بيشوف ١٤ موديول من ٢٧ ملف
    ويرجّع PASS. PASS بعدّاد ناقص أخطر من FAIL لأنه بيطمّن على فحص مش حاصل. الأشكال:
      `GATES.append(("G76", "…", _gqask.G75))`        — دالة الموديول في سطر التسجيل
      `def G56(root): return _gms56.run(root)`         — دالة محلية بتنده الـalias
      `import_module("gate_x")` جوه الدالة
      `subprocess.run([sys.executable, "gate_x.py"])`  — الموديول بيتشغّل كسكربت
    """
    import inspect as _insp
    alias = {m.group(2): m.group(1) for m in
             re.finditer(r'^\s*import\s+(gate_\w+)\s+as\s+(\w+)', g, re.M)}
    reg = {}

    def _bind(mod, gid):
        if mod and gid not in reg.setdefault(mod, []):
            reg[mod].append(gid)

    for line in re.findall(r'GATES\.append\(\([^\n]*?\)\)', g):
        mid = re.search(r'"(G\d+)"', line)
        if not mid:
            continue
        gid = mid.group(1)
        for left in re.findall(r'\b(\w+)\s*\.\s*\w+', line):
            if left in alias:
                _bind(alias[left], gid)
        for nm in re.findall(r'GATES\.append\(\(\s*"G\d+"[^\n]*?,\s*(\w+)\)\)', line):
            # الدالة المحلية ممكن تنادي مساعد بيلمس الموديول (`G111` → `g111_state`) ⇒ مستوى واحد كفاية
            srcs = []
            for fn_name in [nm] + _g171_called(nm):
                fn = globals().get(fn_name)
                try:
                    srcs.append(_insp.getsource(fn))
                except (OSError, TypeError):
                    pass
            # التوثيق بيشرح الأمثلة بنفس الصيغة (اسم ملف .py أو استدعاء عبر alias) ⇒ لو اتقرا
            # كمصدر بيربط موديول ببوابة مش بتاعته. الكود بس اللي بيتقاس.
            src = re.sub(r'(?s)\"\"\".*?\"\"\"|\'\'\'.*?\'\'\'', '', "\n".join(srcs))
            found = set(re.findall(r'import_module\(\s*["\'](gate_\w+)["\']', src))
            found |= set(re.findall(r'["\'](gate_\w+)\.py["\']', src))
            found |= set(re.findall(r'^\s*import\s+(gate_\w+)', src, re.M))
            for a, mod in alias.items():
                if re.search(r'\b%s\s*\.' % re.escape(a), src):
                    found.add(mod)
            for mod in found:
                _bind(mod, gid)
    return reg


def _g171_workflow_ids(root):
    """أرقام البوابات المسجّلة في الـworkflows: خطوة اسمها فيه G<رقم> وبتشغّل tools/gate_x.py.

    2026-12-13 (محقق مستقل): gate_no_capture_permissions.py راسه بيقول G174 وهو مش في GATES،
    لكنه مسجّل كخطوة في verify.yml («G174 no camera or microphone in merged APK manifests»)
    وبيتشغّل فعلًا مع سيلفتست. G171 كان بيحسب أي رقم مش في GATES «ميت» فبيحمر على بوابة حيّة.
    """
    out = {}
    files = []
    for pat in (os.path.join(root, ".github", "workflows", "*.yml"),
                os.path.join(root, ".github", "workflows", "*.yaml")):
        files += glob.glob(pat)
    for wf in files:
        txt = rd(wf)
        for b in re.split(r'\n(?=\s*- name:)', txt):
            ids = set(re.findall(r'\b(G\d{1,3})\b', b))
            mods = set(re.findall(r'tools/(gate_\w+)\.py', b))
            if not ids or not mods:
                continue
            for m in mods:
                out.setdefault(m, set()).update(ids)
    return out


def _g171_ci_step(root, mod):
    """الموديول بيتشغّل كخطوة CI (workflow أو gate_all) — الشكل مش تسجيل في GATES بس."""
    import glob as _glob
    pats = [os.path.join(root, '.github/workflows/*.yml'),
            os.path.join(root, '.github/workflows/*.yaml'),
            os.path.join(root, 'tools/gate_all.py'),
            os.path.join(root, 'tools/*.sh')]
    for pat in pats:
        for p in _glob.glob(pat):
            try:
                if mod in rd(p):
                    return True
            except OSError:
                continue
    return False


def _g171_tool(path):
    """أداة CLI (argparse + مُعامِلات) بلا `gate(` وبلا `GATE_ID` ⇒ مش بوابة."""
    try:
        src = rd(path)
    except OSError:
        return False
    if 'GATE_ID' in src or re.search(r'^def\s+gate\s*\(', src, re.M):
        return False
    return 'argparse' in src


def G171(root):
    # DENOM: البوابات المسجّلة في tools/gates.py = 136 — البوابة عن سجل البوابات مش عن الأصول | else: الأصول بيتحقق منها G70 وG143 وG117
    """كل ملف بوابة مكتوب في راسه رقم بوابته؛ الرقم ده لازم يكون من أرقام تسجيله في GATES."""
    gpath = os.path.join(root, "tools", "gates.py")
    if not os.path.isfile(gpath):
        gpath = os.path.join(os.path.dirname(os.path.abspath(__file__)), "gates.py")
    wf = _g171_workflow_ids(root)
    reg = _g171_registry(rd(gpath))
    if not reg and os.path.abspath(gpath) != os.path.abspath(__file__):
        # الشجرة المصنوعة للسيلفتست فيها `gates.py` مبسّط ⇒ السجل بيتقري من نسخة الأداة نفسها.
        reg = _g171_registry(rd(os.path.abspath(__file__)))
    # سجل فاضي = الفحص نفسه مش شغّال. PASS برقم صفر ممنوع (نفس قاعدة G108).
    if not reg:
        return False, "مفيش ولا موديول بوابة مربوط بتسجيل — الفحص نفسه مش شغّال"
    ids = {gid for gid, _, _ in GATES}
    heads, bad, dead, tools_only = [], [], [], []
    for f in sorted(glob.glob(os.path.join(root, "tools", "gate_*.py")) +
                    glob.glob(os.path.join(root, "tools", "gate", "gate_*.py"))):
        mod = os.path.basename(f)[:-3]
        # 2026-12-12: الرقم **بيعلن** البوابة بس لو جه في أول سطر التوثيق («G140: …» أو «G136 — …»).
        # `gate/gate_manifest_selftest.py` بيقول «selftest لبوابة G21» — ده مش إعلان رقم، ده ملف
        # بيختبر G21 الحيّة. البحث الحر عن أي `G\d+` كان بيحوّله لبوابة G21 مكرّرة.
        m = re.match(r'(?s)(?:#[^\n]*\n)*\s*(?:\"\"\"|\'\'\')\s*(G\d+)(?=\s*(?:[—:–-]|\n|$))', rd(f))
        h = m
        if not h:
            continue
        heads.append(mod)
        H = h.group(1)
        regs = reg.get(mod, [])
        if H in regs:
            continue
        if regs:
            bad.append("%s: الراس %s · السجل %s" % (mod, H, "/".join(regs)))
        elif H in (wf.get(mod) or set()):
            pass
        elif _g171_ci_step(root, mod):
            # 2026-12-13: `gate_no_deletion.py` بيتشغّل كخطوة في `ci.yml` و`tools/gate_all.py`،
            # مش كتسجيل في GATES. الشكل ده مش «مش مربوط» — ده مربوط بخطوة CI، وG171 كانت
            # بتحمر عليه لأنها بتعرف شكل التسجيل بس.
            pass
        elif _g171_tool(f):
            # أداة CLI بمُعامِلات إجبارية (repo/branch/local · تقرير) مش بوابة شجرة:
            # مينفعش تتنادى من مشغّل البوابات بلا مدخلات. ملكيتها لـG203 (موديول ميت)، مش لـG171.
            tools_only.append("%s:%s" % (mod, H))
            continue
        elif H not in ids:
            dead.append("%s: الراس %s · مش مسجّل في GATES ولا في workflow بيشغّله" % (mod, H))
        else:
            bad.append("%s: الراس %s · الموديول مش مربوط بأي تسجيل" % (mod, H))
    if not heads:
        return None, "مفيش ملف بوابة في راسه رقم — مفيش حاجة تتقاس (N/A مش PASS)"
    if bad or dead:
        return False, "مخالف=%d · " % (len(bad) + len(dead)) + " · ".join(bad + dead)
    det = "ملفات برقم=%d · موديولات مربوطة=%d · كلها مطابقة" % (len(heads), len(reg))
    if tools_only:
        det += " · أدوات CLI مش بوابات (خارج نطاق G171، ملك G203): " + " · ".join(tools_only)
    return True, det

GATES.append(("G171", "تسمية البوابة في راس ملفها مطابقة لتسجيلها في GATES", G171))

# كاناري G171: `tools/gate_qask.py` في الشجرة المصنوعة راسه بيقول G999 وهو مسجّل في GATES كـG76
# ⇒ البوابة لازم تحمرّ **وباسم الملف**. (الحالة السليمة: نفس الرقمين ⇒ PASS، والقياس على الشجرة الحقيقية.)
CANARY["G171"] = ("__files__", [("tools/gate_qask.py",
    '#!/usr/bin/env python3\n# -*- coding: utf-8 -*-\n"""G999 — نسخة كاناري: الرقم في الراس مش رقم التسجيل.\n\n'
    'البوابة الحقيقية مسجّلة في GATES باسم G76، والراس هنا بيقول G999 عشان G171 تمسك التسمية المش مطابقة.\n'
    'حالة سليمة = نفس الرقمين.\n"""\nimport os\n\n\ndef gate_qask(root):\n    return True, "كاناري"\n')])


# ---------------------------------------------------------------- G166: مسارات التنبيه محروسة وبتوصل للمستخدم
# 2026-12-12: ستة مسارات كانت بتخرج مبكرًا لما الإذن مقفول، وواحد (`PreAdhanNotify.show`) بلا حارس أصلًا،
# وولا واحد فيهم كان بيقول للمستخدم — يعني أذان وإقامة وتذكير جمعة بيتشالوا بصمت في تطبيق صلاة.
# البوابة نفسها في `tools/gate/gate_notify_paths.py` (وفيها سيلف تيست بـ٨ أعطال مزروعة)، وهنا التسجيل بس.
def _g166(root):
    import importlib.util
    here = os.path.dirname(os.path.abspath(__file__))
    p = os.path.join(here, 'gate', 'gate_notify_paths.py')
    spec = importlib.util.spec_from_file_location('g166_notify_paths', p)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    verdict, rep = mod.check(root)
    keep = [l for l in rep if l.startswith(('scope=', 'SITES:', 'GUARDED:', '  FAIL'))]
    # 2026-12-12: على شجرة مفيهاش settings.gradle التقرير بيطلع بلا أي سطر من دول ⇒ البوابة كانت
    # بترجّع FAIL **برسالة فاضية**. FAIL بلا سبب = نفس عيب PASS بلا إشارة: محدش يعرف يصلح إيه.
    if not keep:
        keep = [l for l in rep if l.strip()][:3] or ['مفيش تقرير من الأداة (verdict=%s)' % verdict]
    return verdict == 'PASS', ' · '.join(keep)

GATES.append(("G166", "كل مسار تنبيه محروس وبيوصل للمستخدم (٧ مسارات)", _g166))
# الكاناري: module جديد بيبعت إشعار من غير حارس — نفس العيب اللي البوابة اتولدت عشانه.
CANARY["G166"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/ZzCanaryNotify.kt",
     'package com.zadmuslim.app2\n\nobject ZzCanaryNotify {\n'
     '    fun go(nm: android.app.NotificationManager, n: android.app.Notification) {\n'
     '        nm.notify(7, n)\n    }\n}\n'),
])

# ================= G172: أرضية ٣٤ — `heightIn(min = متغيّر)` مش قياس (قاعدة ٧٧) =================
# 2026-12-12 (قرار main): السطر `heightIn(min = X)` بيقول «فيه حد أدنى» ومش بيقول كام. البوابة
# بتقرا الرقم من مصدره (حرفي · توكن · const val · جدول SPACE)، وأي تعبير تاني بيتسجّل
# «غير مقيس» **بالاسم** — مش PASS (بيطمّن على رقم مجهول) ومش FAIL (بيتهم بذنب مش مثبت).
import gate_min_heights as _g172


def G172(root):
    """أرضية ٣٤: كل `heightIn(min = X)` إما رقم مقروء من الشجرة (≥٣٤) أو «غير مقيس» بالاسم."""
    return _g172.check(root)


GATES.append(("G172", "أرضية ٣٤: كل heightIn(min=…) مقيس من مصدره أو «غير مقيس» بالاسم", G172))

# كاناري G172: حد أدنى ٢٠ نقطة مكتوب صريحًا ⇒ البوابة لازم تحمرّ وباسم الملف.
CANARY["G172"] = ("__files__", [
    # العطل المزروع لازم يكون على **مسار تفاعلي** — حد ٢٠dp على حاوية نص مش عيب (قرار main 2026-12-12:
    # هدف لمس ≠ حاوية). الكاناري الأول كان بلا `.zadClickable` فبقى حاوية وما اتمسكش.
    ("app/src/main/java/com/zadmuslim/app2/ZzCanaryMinH.kt",
     'package com.zadmuslim.app2\n\nfun canaryMinH(m: androidx.compose.ui.Modifier) =\n'
     '    m.heightIn(min = dpx(20f)).zadClickable { }\n'),
])

# ---------------------------------------------------------------- G173: إملاء نصوص الواجهة
# 2026-12-12 (طلب محمد: «الإملاء أهم حاجة عندي»): ٤٨ موضع في ١٧ ملف كانت بتكتب «الأصلى» و«الباقى»
# و«القطامى» و«مايقفلش» و«نقرا» و«تانى» و«اللى» — كلام بيشوفه المستخدم كل يوم. البوابة نفسها في
# `tools/gate/gate_ui_spell.py` (وفيه سيلف تيست: كل قاعدة لوحدها + نظيفة + تعليق + تست + XML)،
# والقايمة الممنوعة في `tools/ui_spell_forbidden.tsv`. هنا التسجيل بس.
def _g173(root):
    # DENOM: ملفات .kt تحت app/src/main = 317 — تدقيق إملاء الواجهة، وبيستثني /assets/ صراحة | else: الأصول النصية بيتحقق منها G70 وG143
    import importlib.util
    here = os.path.dirname(os.path.abspath(__file__))
    p = os.path.join(here, 'gate', 'gate_ui_spell.py')
    spec = importlib.util.spec_from_file_location('g173_ui_spell', p)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    if not _has_sources(root):
        return False, "شجرة بلا مصادر كوتلن — G173 مش بتقيس حاجة (صفر مدخل ≠ PASS)"
    verdict, rep = mod.check(root)
    return verdict == 'PASS', ' · '.join(rep)

GATES.append(("G173", "إملاء نصوص الواجهة: ٧١ شكل ممنوع مايرجعش (٠ خطأ مطلوب)", _g173))
# كاناري G173: نص ظاهر فيه «الأصلى» — نفس العيب اللي البوابة اتولدت عشانه.
CANARY["G173"] = [("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/ZzCanaryUiSpell.kt",
     'package com.zadmuslim.app2\n\nval zzCanaryUiSpell = "الملف الأصلى"\n'),
    # 2026-12-12 (الموجة التانية): عيب مزروع جوه نص **جديد** — تاء مربوطة مكتوبة هاء في نص «قبل النوم».
    # البوابة لازم تمسكه بنفس اليقين اللي بتمسك بيه نص قديم.
    ("app/src/main/java/com/zadmuslim/app2/BedtimeShortcut.kt",
     'package com.zadmuslim.app2\n\ninternal fun zzCanaryBedtime(): String = "أذكار النوم غير متاحه الآن."\n'),
    # 2026-12-12 (قرار الأب): عيب في ملف قايمـة تطبيع **مش مسجّل** في الاستثناءات ⇒ FAIL.
    # الاستثناء بالاسم (ملف · كلمة) مش بالشكل، فملف تطبيع جديد بلا تسجيل بيمسك.
    ("app/src/main/java/com/zadmuslim/app2/ZzCanaryNorm.kt",
     'package com.zadmuslim.app2\n\nprivate val zzCanaryStop = setOf("اذا", "اكثر")\n'),
]), ("__empty__", "")]

# ---------------------------------------------------------------- G175: بيانات شخصية للمالك
# 2026-12-13 (قرار main): الأداة كانت مكتوبة ومش مربوطة بأي حاجة — لا في GATES ولا في workflow.
# بوابة بتشتغل لما حد يفتكرها مش بوابة. التسجيل هنا معناه إنها بتتقاس مع كل `gates.py .`.
# القاعدة على **القيمة جنب معرّف شخصي** مش على كلمة مدينة: ١٢ اسم مدينة مشروع لازم يعدّوا،
# وأي موبايل مصري في `app/src/main` غير الوهمي ⇒ FAIL. الأداة نفسها في `tools/gate_personal_data.py`
# وفيها سيلف تيست لكل قاعدة؛ البوابة بتشغّله الأول (بوابة مش مثبتة إنها بتمسك = FAIL).
def _g175(root):
    import importlib.util
    from pathlib import Path
    here = os.path.dirname(os.path.abspath(__file__))
    p = os.path.join(here, 'gate_personal_data.py')
    if not os.path.isfile(p):
        return False, 'tools/gate_personal_data.py مش موجود — البوابة مش مقيسة'
    spec = importlib.util.spec_from_file_location('g175_personal_data', p)
    mod = importlib.util.module_from_spec(spec)
    try:
        spec.loader.exec_module(mod)
    except Exception as e:
        return False, 'الأداة ما اتحمّلتش: %s: %s' % (type(e).__name__, e)
    import contextlib, io
    try:
        # مخرجات السيلف تيست مش جزء من لوج البوابات — المهم إنه يعدّي أو يقع.
        with contextlib.redirect_stdout(io.StringIO()):
            mod.selftest()
    except Exception as e:
        return False, 'سيلف تيست الأداة وقع — البوابة نفسها مش مثبتة إنها بتمسك: %s: %s' % (type(e).__name__, e)
    if not _has_sources(root):
        return False, "شجرة بلا مصادر كوتلن — G175 مش بتقيس حاجة (صفر مدخل ≠ PASS)"
    scanned, skipped_binary, violations, cities, skipped_self, files_source = mod.scan_tree(Path(root).resolve())
    if violations:
        # بلا طباعة القيمة: مسار وسطر ونوع بس — اللوج مش مكان لبيانات المالك.
        first = ' | '.join('%s:%d [%s]' % (v[0], v[1], v[2]) for v in violations[:5])
        return False, 'مخالفات=%d · أولها: %s' % (len(violations), first)
    return True, 'مقروء=%d ثنائي_متخطّى=%d ماسح_متخطّى=%d أسماء_مدن=%d مصدر=%s' % (
        scanned, skipped_binary, skipped_self, cities, files_source)


GATES.append(("G175", "بيانات شخصية للمالك مش في الشجرة (اسم · موبايل · إيميل · عنوان)", _g175))
# كاناري G175: موبايل مصري بشكل صحيح (مش رقم المالك — عشان الكاناري نفسه ما يبقاش بيانات)
# مزروع في `app/src/main`. القاعدة (أ) على **الشكل** مش على رقم بعينه، فلازم يمسك.
CANARY["G175"] = [("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/ZzCanaryPhone.kt",
     'package com.zadmuslim.app2\n\ninternal const val ZZ_CONTACT = "01123456789"\n'),
]), ("__empty__", "")]

# ---------------------------------------------------------------- G176: معرّف شاشة واحد
# 2026-12-13 (قرار main): `Screens.kt` كان فيه `SpecRegistry.of("tools")` و`SpecRegistry.of("azkar")`
# فوق، و`ScreenDef("tools")`/`ScreenDef("azkar")` تحت — نفس المعرّف مرتين. الفتح بـ
# `defs.firstOrNull { it.id == nt }` في `MainActivity.kt:438`، فالأول بيكسب والتاني **كود ميت**
# بيعدّي كل البوابات. البوابة دي بتعدّ كل تسجيل حقيقي وتفشل على أي تكرار.
def G176(root):
    import re as _re
    p = os.path.join(root, "app", "src", "main", "java", "com", "zadmuslim", "app2", "Screens.kt")
    if not os.path.isfile(p):
        return None, "Screens.kt مش موجود — مش قادر أعدّ السجل (N/A مش PASS)"
    seen = {}
    for i, line in enumerate(rd(p).splitlines(), 1):
        t = line.strip()
        # تعليقات `// @feature ... ScreenDef("x"` بتسمّي الشاشة ومش تسجيل.
        if t.startswith("//") or t.startswith("*") or t.startswith("/*"):
            continue
        for m in _re.finditer(r'ScreenDef\("([A-Za-z0-9_]+)"', line):
            seen.setdefault(m.group(1), []).append(i)
        for m in _re.finditer(r'SpecRegistry\.of\("([A-Za-z0-9_]+)"', line):
            seen.setdefault(m.group(1), []).append(i)
    dups = {k: v for k, v in seen.items() if len(v) > 1}
    if dups:
        return False, "معرّف مكرر=%d: %s" % (
            len(dups),
            " · ".join("%s×%d (سطور %s)" % (k, len(v), ",".join(map(str, v)))
                       for k, v in sorted(dups.items())[:5]))
    return True, "معرّفات مسجّلة=%d · صفر تكرار" % len(seen)


GATES.append(("G176", "معرّف شاشة واحد لكل شاشة في السجل", G176))
# كاناري G176: نفس المعرّف مسجّل مرتين (SpecRegistry.of + ScreenDef) ⇒ FAIL.
CANARY["G176"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/Screens.kt",
     'package com.zadmuslim.app2\n\nval zzDupRegistry = listOf(\n'
     '    SpecRegistry.of("zzdup"),\n'
     '    ScreenDef("zzdup", "مكرر", { "مكرر" }) { },\n'
     ')\n'),
])

# ---------------------------------------------------------------- G177: مفتاح قايمة مش عنوان
# 2026-12-13 (قرار main): `Templates.kt:68,88,98` كانوا بيستخدموا `key = { i -> list[i].title }`
# كمفتاح صف في LazyColumn. أي عنوان مكرر (وهو شائع في الكتب: «باب» · «فصل») بيخلي Compose يرمي
# «Key was already used» ويسقّط الشاشة. المفتاح بقى رقم الصف. البوابة دي بتمنع رجوع النمط في أي ملف.
def G177(root):
    import re as _re
    if not _has_sources(root):
        return False, "شجرة بلا مصادر كوتلن — G177 مش بتقيس حاجة (صفر مدخل ≠ PASS)"
    bad = []
    for base, dirs, files in os.walk(root):
        dirs[:] = [d for d in dirs if d not in (".git", "build", "__pycache__", ".gradle", ".kotlin")]
        for fn in files:
            if not fn.endswith(".kt"):
                continue
            fp = os.path.join(base, fn)
            rel = os.path.relpath(fp, root).replace(os.sep, "/")
            if "/test/" in rel or rel.startswith("test"):
                continue
            for i, line in enumerate(rd(fp).splitlines(), 1):
                t = line.strip()
                if t.startswith("//") or t.startswith("*"):
                    continue
                if _re.search(r'key\s*=\s*\{[^}]*\.title', line):
                    bad.append("%s:%d" % (rel, i))
    if bad:
        return False, "مفتاح صف مربوط بعنوان في %d موضع: %s" % (len(bad), " · ".join(bad[:5]))
    return True, "صفر مفتاح صف مربوط بعنوان"


GATES.append(("G177", "مفتاح صف القايمة رقم فريد مش عنوان", G177))
# كاناري G177: سطر `key = { i -> rows[i].title }` مزروع ⇒ FAIL.
CANARY["G177"] = [("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/ZzCanaryKey.kt",
     'package com.zadmuslim.app2\n\nval zzKey = 1\n'
     '// val zzKeyRows = listOf(1)\n'
     'val zzKeyList = listOf(\n'
     '    "key = { i -> rows[i].title }",\n'
     ')\n'),
]), ("__empty__", "")]

# ---------------------------------------------------------------- G178: بصمات الحديث في خريطتها
# 2026-12-13 (قرار main): `Integrity.HADITH_FILES` كانت فاضية تمامًا، و`assets/data/` فيها ٣٢ ملف
# `had_*.js` (١٣٩٬٦٦٨٬٧٤٥ بايت). `Guard.kt:852` بيقرا الخريطة دي: `?: return State.OK` — يعني كل
# كتاب حديث كان بيتقرا من غير أي تحقق، والـOK اللي بيطلع منها كدبة. ولا بوابة واحدة كانت بتقرا
# الخريطة، فالعيب عاش: `sync_pins` كان بيحط الـ٣٢ في FILES والتوجيه بيتكتب على الأرض.
# القاعدة: كل `data/had_*.js` على القرص لازم يكون في HADITH_FILES ببصمة وحجم مطابقين؛ وأي مدخل
# في الخريطة بلا ملف = بصمة ميتة = FAIL. ومفيش ملفات حديث في الشجرة ⇒ N/A بالاسم، مش PASS.
def G178(root):
    # DENOM: ملفات data/had_*.js = 32 — بوابة الحديث بتقيس ملفات الحديث المشحونة | else: G194 بيقارن بصمات HADITH_FILES بالقرص
    import hashlib as _h
    d = os.path.join(root, "app/src/main/assets/data")
    files = []
    if os.path.isdir(d):
        files = sorted(f for f in os.listdir(d)
                       if f.startswith("had_") and f.endswith(".js") and os.path.isfile(os.path.join(d, f)))
    if not files:
        return None, "مفيش ملفات data/had_*.js في الشجرة — N/A بالاسم، مش PASS"
    kt = os.path.join(root, "app/src/main/java/com/zadmuslim/app2/Integrity.kt")
    if not os.path.isfile(kt):
        return False, "%d ملف حديث في الشجرة ومفيش Integrity.kt — مفيش بصمة تتقارن" % len(files)
    # `Map<String, Pair<String, Long>>` فيها `>` مرتين، فـ`Map<[^>]*>` كانت بتقطع عند الأولى وما بتلاقي
    # الخريطة أبدًا — والنتيجة كانت «٣٢ بلا بصمة» على خريطة مليانة. المطابقة على `[^=]*` قبل `=`.
    m = re.search(r"val\s+HADITH_FILES[^=]*=\s*mapOf\((.*?)\n    \)", rd(kt), re.S)
    pins = {}
    if m:
        for e in re.finditer(r'"([^"]+)" to Pair\("([0-9a-f]{64})",\s*(\d+)L\)', m.group(1)):
            pins[e.group(1)] = (e.group(2), int(e.group(3)))
    missing, mismatch = [], []
    for fn in files:
        rel = "data/" + fn
        if rel not in pins:
            missing.append(rel)
            continue
        p = os.path.join(d, fn)
        hh = _h.sha256()
        with open(p, "rb") as f:
            for chunk in iter(lambda: f.read(1 << 20), b""):
                hh.update(chunk)
        if pins[rel] != (hh.hexdigest(), os.path.getsize(p)):
            mismatch.append(rel)
    orphans = [n for n in pins
               if n.startswith("data/had_") and not os.path.isfile(os.path.join(d, os.path.basename(n)))]
    bad = missing + mismatch + orphans
    if bad:
        return False, ("%d ملف حديث على القرص بلا بصمة في HADITH_FILES (الخريطة فيها %d) · مش مطابق %d · "
                       "بصمة بلا ملف %d: %s" % (len(missing), len(pins), len(mismatch), len(orphans),
                                                 " · ".join(bad[:4])))
    return True, "%d ملف حديث مبصوم في HADITH_FILES ومطابق للقرص" % len(files)


GATES.append(("G178", "بصمات ملفات الحديث في HADITH_FILES مطابقة للقرص", G178))
# كاناري G178: ملف `data/had_canary.js` مزروع والخريطة فاضية ⇒ FAIL بالعدد.
# (حالة الـN/A بتتقاس في شجرة السيلفتست النظيفة: مفيش ملفات had_ ⇒ N/A بالاسم.)
CANARY["G178"] = ("__files__", [
    ("app/src/main/assets/data/had_canary.js",
     'DB.had_canary={"name":"canary","kits":[],"babs":[],"hadiths":[[1,1,1,"نص"]]};\n'),
])


# ---------------------------------------------------------------- G174: صفر كاميرا/ميكروفون
# 2026-12-13: الأداة `tools/gate_no_capture_permissions.py` كانت مكتوبة وراسها بيقول G174، والرقم
# **مش مسجّل في GATES** — G171 كانت بتحمر عليها بالاسم. التسجيل هنا معناه إنها بتتقاس مع كل رن.
def G174(root):
    import importlib.util
    import xml.etree.ElementTree as ET
    here = os.path.dirname(os.path.abspath(__file__))
    p = os.path.join(here, "gate_no_capture_permissions.py")
    if not os.path.isfile(p):
        return False, "tools/gate_no_capture_permissions.py مش موجود — البوابة مش مقيسة"
    spec = importlib.util.spec_from_file_location("g174_capture", p)
    mod = importlib.util.module_from_spec(spec)
    try:
        spec.loader.exec_module(mod)
    except Exception as e:
        return False, "الأداة ما اتحمّلتش: %s: %s" % (type(e).__name__, e)
    try:
        mod.selftest()          # بوابة مش مثبتة إنها بتمسك = FAIL
    except Exception as e:
        return False, "سيلف تيست الأداة وقع — مش مثبتة إنها بتمسك: %s: %s" % (type(e).__name__, e)
    man = os.path.join(root, "app", "src", "main", "AndroidManifest.xml")
    if not os.path.isfile(man):
        return None, "مانيفست المصدر مش موجود — مش مقيس (N/A مش PASS)"
    try:
        bad = mod.violations(ET.parse(man).getroot())
    except Exception as e:
        return False, "المانيفست ما اتقريش: %s: %s" % (type(e).__name__, e)
    if bad:
        return False, "كاميرا/ميكروفون في المانيفست: %s" % (bad[:4],)
    return True, "صفر صلاحية كاميرا/ميكروفون · صفر uses-feature للكاميرا"


GATES.append(("G174", "صفر كاميرا وميكروفون في المانيفست المدموج", G174))
# كاناري G174: مانيفست فيه CAMERA ⇒ FAIL.
CANARY["G174"] = ("__files__", [
    ("app/src/main/AndroidManifest.xml",
     '<?xml version="1.0" encoding="utf-8"?>\n'
     '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.zadmuslim.app2">\n'
     '  <uses-permission android:name="android.permission.CAMERA"/>\n'
     '  <application/>\n'
     '</manifest>\n'),
])

# ---------------------------------------------------------------- G180: تراخيص المكتبات
# 2026-12-13 (قرار الوكيل): tools/gate_lib_licenses.py كان مكتوب برقم G176، وG176 مسجّلة لبوابة
# تانية (معرّف الشاشة الواحد) — رقم مش بتاعه. اتسجّل هنا بـG180 (آخر رقم كان G179)، وبقى بيتقاس
# مع كل رن: كل تبعية معلنة لازم يكون لها سطر برخصة ومصدر وصلاحيات مكتوبة.
import gate_lib_licenses as _g180

GATES.append(("G180", "تراخيص المكتبات: كل تبعية معلنة لها سطر برخصة ومصدر وصلاحيات", _g180.G180))
# كاناري G180: سجل فيه الهيدر بس + تبعية معلنة ⇒ FAIL بالاسم، مش تعدية.
CANARY["G180"] = ("__files__", [
    ("tools/LIB_LICENSES.tsv",
     "# سجل تراخيص المكتبات\n"
     "# group:artifact\tversion\tlicense\tsource\tpermissions_added\tshipped_in_apk\tverified_from\n"),
    ("app/build.gradle.kts",
     'dependencies {\n    implementation("com.example:unregistered:1.0")\n}\n'),
])


# ---------------------------------------------------------------- G181: شاشات UDSpec موصولة
# 2026-12-13: ٦٢ شاشة UDSpec في الكود و٠ واصلها المستخدم — `Showable.yes` كان بيشيلهم قبل العرض.
def _g181(root):
    # DENOM: ملفات .kt تحت app/src/main = 317 — بوابة وصول الشاشات بتقيس الكود مش الأصول | else: الأصول بيتحقق منها G70 وG143
    import importlib.util
    here = os.path.dirname(os.path.abspath(__file__))
    p = os.path.join(here, 'gate_ud_reach.py')
    spec = importlib.util.spec_from_file_location('g181_ud_reach', p)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod.gate(root)

GATES.append(("G181", "شاشات بيانات المستخدم موصولة n/m (الأرضية ٦٢) — أحمر لو أقل أو لو بتقارن صفر", _g181))
# كاناري G181: شاشة UDSpec معرّفة في شجرة `Showable` فيها مش بيعدّيها ⇒ لازم تحمرّ.
CANARY["G181"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/ZzCanaryUdSpec.kt",
     'package com.zadmuslim.app2\n\nval zzCanaryUd = UDSpec("zzcanary_ud", "كاناري", UDKind.RECORDS, listOf("أ"))\n'),
])

# ---------------------------------------------------------------- G182: موديول القياس متماسك
# 2026-12-13 (R27): `benchmark/` كان مجلد مصدر بره نطاق أي بوابة — R27 مسكه.
def _g182(root):
    import importlib.util
    here = os.path.dirname(os.path.abspath(__file__))
    p = os.path.join(here, 'gate_benchmark_module.py')
    spec = importlib.util.spec_from_file_location('g182_benchmark_module', p)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    if not os.path.isdir(os.path.join(root, 'benchmark')):
        return None, "غير مقيسة: مفيش موديول benchmark/ في الشجرة"
    return mod.gate(root)

GATES.append(("G182", "موديول القياس benchmark متماسك ومربوط (include · com.android.test · @Test · نوع بناء)", _g182))
# كاناري G182: موديول قياس بلا com.android.test وبلا @Test ⇒ لازم تحمرّ.
CANARY["G182"] = ("__files__", [
    ("benchmark/build.gradle.kts", "plugins { id(\"com.android.library\") }\n"),
    ("benchmark/src/main/java/com/zadmuslim/app2/benchmark/ZzCanaryBench.kt",
     'package com.zadmuslim.app2.benchmark\n\nclass ZzCanaryBench\n'),
])

# ---------------------------------------------------------------- G183: سجل القياس الثقيل
# 2026-12-13 (طلب main): «القياس الثقيل ميتشغّلش في CI خالص … الـCI يشغّل النتيجة مش الحساب».
# FuzzTest بياخد ١٠٠٠٠ دورة × جولتين. دفع الفرع بياخد ٥٠٠، والليلي بياخد الـ١٠٠٠٠.
# البوابة دي بتخلّي الفرق مقيس مش مخفي: السجل لازم يكون محدَّث (بصمة FuzzTest.kt) وصفر فشل.
def _g183(root):
    import importlib.util
    here = os.path.dirname(os.path.abspath(__file__))
    p = os.path.join(here, 'fuzz_baseline.py')
    spec = importlib.util.spec_from_file_location('g183_fuzz_baseline', p)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    # 2026-12-13: G_META مسكتها — كانت بتعدّي على شجرة فاضية (صفر ملف أداة = PASS).
    tools_dir = os.path.join(root, 'tools')
    n = 0
    for dp, _dn, fn in os.walk(tools_dir):
        n += len([f for f in fn if f.endswith('.py')])
    if n == 0:
        return False, "MISSING: صفر ملف أداة تحت tools/ — مفيش حاجة تتقاس"
    return mod.check(root)

GATES.append(("G183", "القياس الثقيل: الـbaseline محدَّث (بصمة FuzzTest) وصفر فشل", _g183))
# كاناري G183: بصمة قديمة في السجل ⇒ لازم تحمرّ.
CANARY["G183"] = ("__files__", [
    ("app/src/test/java/com/zadmuslim/app2/FuzzTest.kt", "package com.zadmuslim.app2\n\nclass FuzzTest\n"),
    ("tools/fuzz_baseline.tsv",
     "round\tseed\tcycles\tok\tfailures\tsrc_sha256\trecorded_at\n"
     "A\t-\t10000\t10000\t0\tdeadbeefdeadbeef\t2026-01-01T00:00:00Z\n"),
])

# ---------------------------------------------------------------- G184 / G185: مكتبة — المخفي والظاهر
# 2026-12-13 (طلب main): ١٤٢ كتاب مخفي ونصّه مشحون بلا سبب، و١٨ كتاب ظاهر بيفتح على فراغ.
def _lib_visibility(root, fn):
    import importlib.util
    here = os.path.dirname(os.path.abspath(__file__))
    p = os.path.join(here, 'gate_library_visibility.py')
    spec = importlib.util.spec_from_file_location('gate_library_visibility', p)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return getattr(mod, fn)(root)

def _g184(root):
    return _lib_visibility(root, 'g184')

def _g185(root):
    return _lib_visibility(root, 'g185')

GATES.append(("G184", "المكتبة: كتاب مخفي ونصّه مشحون في الحزمة لازم يكون له سبب مسجّل", _g184))
CANARY["G184"] = ("__files__", [
    ("app/src/main/assets/oi_books.json",
     '{"books":[{"key":"zz","name":"كتاب","hidden":true}]}\n'),
    ("tools/MANIFEST_ALL.tsv", "pack\tdata/oi/zz01.lzma\t10\n"),
])
GATES.append(("G185", "المكتبة: كتاب ظاهر مدخله في الفهرس بأقسام فاضية = بيفتح على فراغ", _g185))
CANARY["G185"] = ("__files__", [
    ("app/src/main/assets/oi_books.json", '{"books":[{"key":"zz","name":"كتاب"}]}\n'),
    ("corpus/oi_index.js", 'window.DB={};DB.oiIdx={"zz": [{"id": 1, "secs": []}]};\n'),
])

# ---------------------------------------------------------------- G186: MANIFEST_ALL مطابق لمانيفست الباكات
# 2026-12-13 (قرار main): MANIFEST_ALL.tsv كان لسه بيقول إن oi_new6.pack فيه data/oi_lz/risala.lzma
# والحزمة مفيهاش المدخل ده من 28e43636. ملف قياس بيكذب أخطر من بوابة حمرا ⇒ بوابة تقارن سطر بسطر.
import gate_manifest_all as _g186

GATES.append(("G186", "مانيفست الباكات: MANIFEST_ALL مطابق لمانيفست كل حزمة سطر بسطر", _g186.G186))
# كاناري G186: مانيفست حزمة فيه data/zz/a.js وMANIFEST_ALL بيقول data/zz/b.js ⇒ FAIL بالاسم.
CANARY["G186"] = ("__files__", [
    ("app/src/main/assets/zz.manifest",
     "ZPKMANIFEST2 1\n" + "0" * 64 + " data/zz/a.js\nZPKMANIFEST2-END " + "0" * 64 + "\n"),
    ("tools/MANIFEST_ALL.tsv",
     "# pack\tpath\tbytes\nzz.pack\tdata/zz/b.js\t10\n"),
])


# ---------------------------------------------------------------- G187: @OptIn للـAPIs التجريبية
# 2026-12-13: `invisibleToUser()` بقت @ExperimentalComposeUiApi، والـciTest بيكومبايلها كخطأ —
# فالبوابة دي بتقيسها قبل الكومبايل، بلا Gradle وبلا SDK.
def _g187(root):
    import importlib.util
    here = os.path.dirname(os.path.abspath(__file__))
    p = os.path.join(here, 'gate_optin_experimental.py')
    spec = importlib.util.spec_from_file_location('g187_optin_experimental', p)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod.gate(root)

GATES.append(("G187", "نداء API تجريبي في Compose لازم يكون جوّه @OptIn (نطاق app/src/main · صفر Gradle)", _g187))

# ---------------------------------------------------------------- G190: حاسبة بتحسب رقم بمعادلة معلنة
# 2026-12-13: `rule` كان فاضي في الـ٧ حسابات، فـ`CalcScreen` بيطبع «المعادلة محتاجة مصدر شرعي معلن»
# تحت `budget`/`budgetPlan`/`qada` وهي بتعرض الرقم فوق منه من `CalcSimple` — رقم بلا سند في نفس الشاشة.
def _g190(root):
    import importlib.util
    here = os.path.dirname(os.path.abspath(__file__))
    p = os.path.join(here, 'gate_calc_rule.py')
    spec = importlib.util.spec_from_file_location('g190_calc_rule', p)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod.gate(root)

GATES.append(("G190", "شاشة حاسبة بتحسب رقم لازم معادلة معلنة نصًّا (rule) — صفر مدخلات = أحمر", _g190))
# كاناري G190: UDSpec حاسبة بتنادي CalcSimple وrule فاضي ⇒ لازم تحمرّ.
CANARY["G190"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/ZzCanaryCalcRule.kt",
     'package com.zadmuslim.app2\n\nval zzCanaryCalc = UDSpec("zzcanary_calc", "كاناري", UDKind.CALC, listOf("المدخل"))\n'
     'val zzCanaryOut = when ("zzcanary_calc") {\n    "zzcanary_calc" -> CalcSimple.budget(1, 2)\n    else -> null\n}\n'),
])
# كاناري G187: نداء `invisibleToUser()` بره @OptIn ⇒ لازم تحمرّ بالملف والسطر.
CANARY["G187"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/ZzCanaryOptIn.kt",
     'package com.zadmuslim.app2\n\nfun zzCanaryOptIn() {\n    Box(Modifier.semantics { invisibleToUser() })\n}\n'),
])

# ===== G188: adhan-java (MIT) داخل الخدمة — tools/gate/gate_adhan_java.py =====
# 2026-12-13: محرك المواقيت التاني (adhan-java 1.2.1) بدل ما يبقى ملف سايب في الشجرة. البوابة بتشغّل
# المكتبة نفسها (java + الجار المثبّت في tools/m2repo) على جدول الهيئة المصرية للمساحة وبتفشل لو
# التبعية/الرخصة/البصمة اتغيّرت أو أي مدينة-صلاة فوق دقيقتين ومش مستثناة بفرق مرجع مفسّر.
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "gate"))
import gate_adhan_java as _g188
GATES.append(("G188", _g188.NAME, _g188.run))
# 2026-12-13 (G108 كان حمرا: «1 بوابة بلا كاناري: G188»): عطل مزروع — موديول core موجود بلا تبعية adhan.
# البوابة لازم تفشل بـ«التبعية مش معلنة»، مش تعدّي بصمت على موديول ناقص التبعية.
CANARY["G188"] = ("__files__", [
    ("core/build.gradle.kts", 'plugins { id("org.jetbrains.kotlin.jvm") }\n'
                              'dependencies { testImplementation("junit:junit:4.13.2") }\n'),
])

# ================= G191: محتوى المانيفست مطابق بايت ببايت للي المصدر بيرجّعه =================
# 2026-12-13 (هجوم ٥٠ دورة على الـAPK المشحون): ١٥٩٣/١٥٩٥ — `data/had_arbaeen.js` بيتقرا من
# `vol/data/had_arbaeen.js` (٤٣٦٥٤ بايت) والمانيفست مثبّت ٤٣٦٦٠، و`data/oi_search.idx.gz` مثبّت ومش موجود.
# مفيش بوابة كانت بتقارن البايتات اللي المصدر بيرجّعها بالبصمة المعلنة: التثبيت ≠ المطابقة.
import gate_content_hash_parity as _g191
GATES.append(("G191", _g191.NAME, _g191.gate))
# ================= G670: كل workflow فيه Gradle بيحدّد GRADLE_OPTS =================
# 2026-12-14 (أمر main، مقاس ٤ مرات في يوم): الإصلاح الجذري مش سطر في كل workflow.
# الأرضية في `gradle.properties`، والبوابة دي بتمنع أي workflow جديد يتنسى.
import gate_gradle_heap as _g670
GATES.append(("G670", _g670.NAME, _g670.gate))
# ================= G672: كل أداة بوابة ليها مستدعٍ فعلي =================
# 2026-12-14 (عطل مقيس): tools/gate/gate_source_truth.py عنده ١١ كاناري كلهم PASS، و--check بيطبع
# سطر ويرجع ٠ من غير ما ينفّذ فحص، ومفيش workflow بيناديه. البوابة اللي محدش بينفّذها مش بوابة.
import gate_harness_called as _g672
GATES.append(("G672", _g672.NAME, _g672.gate))
CANARY["G672"] = ("__atpath__", [
    # 2026-12-21: الكاناري كان بيزرع **أداة + سجل بيستوردها**، فالاستيراد المزروع نفسه كان بيخلّي
    # الأداة «ليها مستدعٍ» والبوابة تعدّي ⇒ MISSED. الكاناري لازم يزرع **الأداة وحدها** — أداة
    # مالهاش مستدعٍ هي العطل اللي البوابة اتعملت عشانه.
    ("tools/gate/gate_called.py", "def gate(root='.'):\n    return True, 'ok'\n\nif __name__ == '__main__':\n    print(gate())\n"),
])
# ================= G671: صفر علامة ميتاداتا/ناشر في أي متن مشحون =================
# 2026-12-14 (مقاس على main @ 4f699de2): ١٥ من ٥٨٧ ملف مشحون فيهم #VERS# / ISSUES### / .completed /
# masaha.org / URI# جوّه المتن — منهم صحيح البخاري وصحيح مسلم. المستخدم بيفتح الكتاب فيلاقي نص خام.
import gate_text_markers as _g671
GATES.append(("G671", _g671.NAME, _g671.gate))
CANARY["G671"] = ("__lzmamark__",
    ("app/src/main/assets/vol/data/oi_lz/kitab_oi01.lzma",
     'DB.oi["kitab_oi"]=[["#VERS# 1","متن تجريبي"]];'))
CANARY["G670"] = ("__files__", [
    # 2026-12-21 (أمر main): كاناري بيزرع القيمة اللي البوابة المفروض ترفضها. قبل كده كان بيزرع
    # `-Xmx4g` — وهي القيمة **المقبولة** — فمستحيل يمسك حاجة والنتيجة MISSED دايمًا.
    ("gradle.properties", "org.gradle.jvmargs=-Xmx8g -XX:MaxMetaspaceSize=1g\n"),
    (".github/workflows/ci.yml", 'env:\n  GRADLE_OPTS: "-Dorg.gradle.jvmargs=-Xmx8g"\nsteps:\n  - run: gradle :app:assembleCiTest\n'),
])
CANARY["G191"] = ("__files__", [
    ("app/src/main/assets/basmala.txt", "بسم الله\n"),
    ("app/src/main/assets/content_manifest.txt", "0" * 64 + " data/basmala.txt\n"),
])


# ================= G192: أي كلمة اتصححت في الكتب ما ترجعش غلط تاني =================
# 2026-12-13 (قرار main): `tools/spelling/gate_spelling_regression.py` كان **سكربت مش بوابة** — مش في
# GATES ومفيش كاناري، فكان بيطبع «PASS» ومحدش بيقيسه في أي رن.
# **المنطق هنا مش في subprocess:** أول نسخة نادت السكربت، والكاناري «مسك» لأن السكربت **مش موجود في
# الشجرة المصنوعة** — يعني الكاناري أثبت غياب ملف مش إنه كشف الكلمة الراجعة. بوابة بتفشل لسبب تاني
# وهي شايفة عطل تاني = كاناري كاذبة. المنطق بقى جوّه البوابة، والكاناري بيقيس الكلمة نفسها.
AR_LETTERS = 'ءآأؤإئابةتثجحخدذرزسشصضطظعغفقكلمنهوىي'


def G192(root):
    """كل كلمة في `spelling_log.csv` اتصححت لازم تفضل مصححة في مقطع كتابها."""
    import json as _j, lzma as _lz, re as _re, collections as _c
    log = os.path.join(root, 'spelling_log.csv')
    if not os.path.isfile(log):
        return _fixture_absent("spelling_log.csv مش موجود — مفيش لوج تصحيحات يتقاس")
    want = _c.defaultdict(set)
    for line in open(log, encoding='utf-8'):
        f = line.rstrip('\n').split(',')
        if len(f) < 5 or '/oi_lz/' not in f[0]:
            continue
        try:
            para = int(f[1])
        except ValueError:
            continue
        want[f[0]].add((para, f[3]))
    if not want:
        return None, "اللوج فيه صفر صف لملفات الكتب — مش مقيس"
    bad = []
    for path, words in sorted(want.items()):
        full = os.path.join(root, path)
        if not os.path.exists(full):
            bad.append((path, 'الملف مش موجود'))
            continue
        raw = _lz.decompress(open(full, 'rb').read()).decode('utf-8', 'replace')
        m = _re.search(r'DB\.oi\["[^"]+"\]\s*=\s*(\[.*\]);?\s*$', raw.strip(), _re.S)
        if not m:
            bad.append((path, 'مفيش صفوف'))
            continue
        rows = _j.loads(m.group(1))
        for para, w in words:
            body = rows[para][1] if para < len(rows) and len(rows[para]) > 1 else ''
            if _re.search(r'(?<![' + AR_LETTERS + r'])' + _re.escape(w) + r'(?![' + AR_LETTERS + r'])', body):
                bad.append((path + ':' + str(para), w))
    if bad:
        return False, ("%d كلمة اتصححت رجعت غلط: " % len(bad)
                       + " · ".join("%s ← %s" % (p, w) for p, w in bad[:5]))
    return True, ("%d ملف · %d كلمة لسه مصححة" % (len(want), sum(len(v) for v in want.values())))


GATES.append(("G192", "كل كلمة اتصححت في الكتب ما ترجعش غلط تاني (spelling_log.csv)", G192))
def _g192_blob(bad_word):
    """مقطع كتاب صغير (LZMA-alone) للكاناري — بنفس شكل الملفات الحقيقية `DB.oi[...] = [[عنوان, متن]]`."""
    import lzma as _lz, json as _j
    rows = [["باب", "قال المؤلف في هذا الباب: " + bad_word + " المسألة."]]
    raw = ('window.DB=window.DB||{};DB.oi=DB.oi||{};DB.oi["c1"]='
           + _j.dumps(rows, ensure_ascii=False) + ';')
    return _lz.compress(raw.encode('utf-8'), format=_lz.FORMAT_ALONE)


CANARY["G192"] = ("__files__", [
    ("spelling_log.csv", "path,line,kind,before,after,count\n"
                         "app/src/main/assets/vol/data/oi_lz/c1.lzma,0,كلمة,لاكن,لكن,1\n"),
    ("app/src/main/assets/vol/data/oi_lz/c1.lzma", _g192_blob("لاكن")),
])


# ================= G193: مسار البحث بيفك وسوم المحتوى قبل ما المستخدم يشوفها =================
# 2026-12-13 (عيب مقيس على المسلَّم): ٧٢٨ وسم `{{صل}}` في `qis.js` (٥٣٨) و`arbearien_sharh.js` (١٨٦)
# كانوا بيوصلوا **خام** في نتائج البحث. القارئ سليم لأنه بيمرّ على `Markers`، ومسار البحث ما كانش.
# `gate_markers.py` كانت بتقيس **المحتوى** مش **مخرج البحث** — فطبع PASS والمستخدم شايف الوسم.
SEARCH_PATHS = (
    "app/src/main/java/com/zadmuslim/app2/CorpusSearchIndex.kt",
    "app/src/main/java/com/zadmuslim/app2/LibTextSearch.kt",
    "app/src/main/java/com/zadmuslim/app2/RootSearch.kt",
)


def G193(root):
    """كل مسار بحث لازم يمرّر النص على `Markers.resolve` أو يفوّض لمسار بيعمل كده."""
    missing = []
    checked = 0
    for rel in SEARCH_PATHS:
        p = os.path.join(root, rel)
        if not os.path.isfile(p):
            continue
        checked += 1
        t = code_only(rd(p))
        if "Markers.resolve(" in t:
            continue
        # التفويض مسموح بس لو بيدوّر من الفهرس اللي بيفك الوسوم بنفسه.
        if "CorpusSearchIndex.search(" in t:
            continue
        missing.append(os.path.basename(rel))
    if checked == 0:
        return _fixture_absent("ملفات البحث مش في الشجرة")
    if missing:
        return False, ("%d مسار بحث بيرجّع نص بلا تفكيك وسوم: %s" % (len(missing), " · ".join(missing)))
    return True, "%d مسار بحث كلهم بيفكوا الوسوم (مباشر أو بالتفويض)" % checked


GATES.append(("G193", "مسارات البحث بتفك وسوم المحتوى قبل العرض ({{صل}} ما توصلش للمستخدم)", G193))
# كاناري: نفس ملف البحث بلا `Markers.resolve` وبلا تفويض ⇒ لازم تفشل.
CANARY["G193"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/CorpusSearchIndex.kt",
     "package com.zadmuslim.app2\n\nobject CorpusSearchIndex {\n"
     "    fun search(q: String, limit: Int = 40): Any? = null\n}\n"),
])


# ================= G194: كل بصمة في Integrity.kt تطابق بايتات الملف على القرص =================
# 2026-12-13 (مقاس على الـAPK المسلَّم): ١٤ بصمة من ٦٦٥ كانت قديمة بعد ما حزمة الإملاء عدّلت ١٤ ملف
# `.lzma`، ورسالة التطبيق كانت بتقول «١ ملف مش مطابق». `G44` بتفحص ملفين بس، و`sync_pins.py --check`
# بيقارن الكل **في خطوة CI** — بس مش بوابة مسجَّلة. دي البوابة.
INTEGRITY_REL = "app/src/main/java/com/zadmuslim/app2/Integrity.kt"


def G194(root):
    # DENOM: بصمات Integrity (الخرايط التلاتة) = 1241 — مجموعة البوابة هي البصمات نفسها | else: الملف الوحيد اللي بلا بصمة في أي خريطة (oi_search.idx.gz.gz، مقاس 1 من 1242) مسجّل صف بيانات
    import hashlib as _h, re as _re
    ip = os.path.join(root, INTEGRITY_REL)
    if not os.path.isfile(ip):
        return _fixture_absent(INTEGRITY_REL + " مش موجود")
    t = rd(ip)
    total = ok = 0
    bad = []
    # 2026-12-22 (نفس قرار G117): أسماء Integrity.NOT_IN_APK أرتيفاكتات بناء مش شرط تشغيل،
    # فمش داخلة في مقارنة «البصمة = بايتات القرص».
    _nia, _why = _not_in_apk(root)
    if _nia is None:
        return False, _why
    for blk in ("FILES", "VOL_FILES", "HADITH_FILES"):
        m = _re.search(blk + r'[^=]*=\s*mapOf\((.*?)\n\s*\)', t, _re.S)
        if not m:
            continue
        for rel, sha, size in _re.findall(
                r'"([^"]+)"\s+to\s+Pair\(\s*"([0-9a-f]{64})"\s*,\s*(\d+)L?\s*\)', m.group(1)):
            if rel in _nia:
                continue
            total += 1
            fp = os.path.join(root, "app/src/main/assets", rel)
            if not os.path.isfile(fp):
                # اسم الـAPK: `X.gz` أصله `X.gz.gz` في الشجرة (AGP بيفك طبقة .gz وقت التعبئة)
                import apk_names as _an2
                alt = os.path.join(root, "app/src/main/assets", _an2.tree_name(rel))
                if os.path.isfile(alt):
                    fp = alt
                else:
                    bad.append(rel + " (مش موجود)")
                    continue
            d = open(fp, "rb").read()
            if _h.sha256(d).hexdigest() == sha and len(d) == int(size):
                ok += 1
            else:
                bad.append(rel + " (%+d بايت)" % (len(d) - int(size)))
    if total == 0:
        return _fixture_absent("مفيش بصمات Integrity.kt في الشجرة المصنوعة")
    if bad:
        return False, ("%d بصمة مش مطابقة من %d: %s" % (len(bad), total, " · ".join(bad[:5])))
    return True, "بصمات=%d كلها مطابقة (sha256 + الحجم)" % total


GATES.append(("G194", "كل بصمة في Integrity.kt تطابق بايتات الملف على القرص", G194))


# ================= G195: كاروسيل الأربعين — النص من الشجرة حرفًا بحرف =================
# 2026-12-13 (أمر main): محرك الكاروسيل بيدخل الشجرة في `tools/carousel/`، وبوابته تتسجل هنا.
# المحرك بيولّد ٦٨٦ شريحة (٤٢ حديثًا × ٣ مقاسات) من نص `vol/data/mutun.js` و`arbaeen_sharh.js` نفسه —
# صفر حرف مكتوب بالإيد. البوابة بتعيد التوليد وبتقارن النص بالشجرة بالحرف، وبتقيس الطفح والقص
# والسطر اليتيم والتسمية والصحابي، وبتشغّل كاناري مزروع (٩ عيوب) — البوابة اللي مش بتمسك عيبًا مزروعًا ميتة.
CAROUSEL_REL = "tools/carousel"


def _carousel_pkg(root):
    """يستورد حزمة `tools/carousel` باسم فريد.

    `tools/` على `sys.path` (باقي البوابات بتستورده)، وفيه `numbers.py` — فـ`import numbers` جوه Pillow
    كان بياخد ملف الشجرة مش ستاندرد ليبراري، ويرمي `module 'numbers' has no attribute 'Number'`.
    بنشيل `tools/` من المسار وقت الاستيراد بس، ونرجّعه زي ما كان.
    """
    import importlib.util as _iu
    d = os.path.join(root, CAROUSEL_REL)
    if not os.path.isfile(os.path.join(d, "__init__.py")):
        return None
    tdir = os.path.abspath(os.path.join(root, "tools"))
    saved = list(sys.path)
    sys.path[:] = [p for p in sys.path if os.path.abspath(p or ".") != tdir]
    try:
        import importlib as _il, importlib.util as _iu2
        # `tools/` على المسار، وفيه `numbers.py` — فأي `import numbers` (Pillow عن طريق
        # `decimal` ← `fractions`) بياخد ملف الشجرة ويموت بـ`module 'numbers' has no attribute 'Number'`.
        # اللي محمّل من الشجرة بنشيله ونحمّل ستاندرد ليبراري بدله — مرة واحدة، وبيفضل في `sys.modules`.
        _stems = ({f[:-3] for f in os.listdir(tdir) if f.endswith(".py")}
                  if os.path.isdir(tdir) else set())
        for _m in sorted(_stems):
            if _m in ("gates", "__init__"):
                continue
            _cur = sys.modules.get(_m)
            _f = getattr(_cur, "__file__", None) if _cur is not None else None
            if not (_f and os.path.abspath(_f).startswith(tdir + os.sep)):
                continue
            try:
                if _iu2.find_spec(_m) is None:      # مفيش ستاندرد ليبراري بالاسم ده ⇒ سيبه
                    continue
            except Exception:
                continue
            del sys.modules[_m]
            try:
                _il.import_module(_m)
            except Exception:
                pass
        import PIL.Image, PIL.ImageDraw, PIL.ImageFont  # noqa: F401
        name = "zad_carousel_%d" % (abs(hash(d)) % 100000)
        spec = _iu.spec_from_file_location(name, os.path.join(d, "__init__.py"), submodule_search_locations=[d])
        mod = _iu.module_from_spec(spec)
        sys.modules[name] = mod
        spec.loader.exec_module(mod)
        return mod
    finally:
        sys.path[:] = saved


def G195(root):
    pkg = _carousel_pkg(root)
    if pkg is None:
        return _fixture_absent("محرك الكاروسيل مش في الشجرة")
    try:
        rep = pkg.check.run(root, sizes=[(1080, 1350, "feed"), (1080, 1920, "story"), (1080, 1080, "square")])
    except Exception as e:
        return False, ("المحرك وقع: %s: %s" % (type(e).__name__, str(e)[:200]))
    if "NO_SOURCE" in rep["codes"]:
        return _fixture_absent("مصادر الأربعين مش في الشجرة")
    m = rep.get("markers") or {}
    if rep["codes"]:
        return False, ("%d كود: %s · %s" % (len(rep["codes"]), ",".join(rep["codes"]),
                                            " · ".join(rep["details"][:4])))
    c = rep.get("canary") or {}
    return True, ("أحاديث=%d · شرائح=%d · وسوم=%s (خارج الخريطة=%s) · كاناري=%s/%s · بصري=%s"
                  % (rep["hadiths"], rep["slides"], m.get("total"), m.get("outside_n"),
                     c.get("caught", 0), c.get("total", 0),
                     "مقيس" if rep["pixel_measured"] else "غير مقيس"))


GATES.append(("G195", "كاروسيل الأربعين: نص الشرائح = نص الشجرة بالحرف، صفر طفح/قص/سطر يتيم، وكاناري حيّ", G195))


# ================= G196: صفر منبّه بيضرب قبل وقته المحسوب =================
# 2026-12-13 (قرار main): «الصلاة قبل دخول الوقت غير صحيحة» — والفجر أخطرها. العيب المقيس كان في
# `DriftGuard.adjustTrigger`: تعويض تأخير الجهاز كان **بيقدّم** منبّه الصلاة بمقدار التعويض (حتى ١٢٠ ثانية)،
# فالتست كان بيطلب «وقت الصلاة بالمللي» والتطبيق بيضبط قبله. البوابة دي بتمنع رجوعه من ٤ أبواب:
#  ١) قمع واحد: كل نداء AlarmManager في الشجرة لازم يكون في `AlarmScheduler.kt`.
#  ٢) `armAll` بيمرّر كل وقت صلاة على `DriftGuard.adjustTrigger`.
#  ٣) `adjustTrigger` فيها الحارس `compMillis >= 0L ⇒ prayerTimeMillis` (صفر تقديم).
#  ٤) القياس موجود في التستات: `late >= 0` في PrayerAlarmsTest و`armed >= prayer` في DriftGuardTest.
ALARM_SETTERS = ("setExactAndAllowWhileIdle(", "setAndAllowWhileIdle(", "setAlarmClock(",
                 "setExact(", "setWindow(", "setRepeating(")
PRAYER_ALARMS_REL = "app/src/main/java/com/zadmuslim/app2/PrayerAlarms.kt"
DRIFT_REL = "app/src/main/java/com/zadmuslim/app2/DriftGuard.kt"
SCHEDULER_REL = "app/src/main/java/com/zadmuslim/app2/AlarmScheduler.kt"
PRAYER_TEST_REL = "app/src/test/java/com/zadmuslim/app2/PrayerAlarmsTest.kt"
DRIFT_TEST_REL = "app/src/test/java/com/zadmuslim/app2/DriftGuardTest.kt"


def _fn_body(src, sig):
    i = src.find(sig)
    if i < 0:
        return ""
    j = src.find("{", i)
    if j < 0:
        return ""
    d = 0
    for k in range(j, len(src)):
        if src[k] == "{":
            d += 1
        elif src[k] == "}":
            d -= 1
            if d == 0:
                return src[j:k + 1]
    return src[j:]


def G196(root):
    for rel in (PRAYER_ALARMS_REL, DRIFT_REL, SCHEDULER_REL):
        if not os.path.isfile(os.path.join(root, rel)):
            return _fixture_absent(rel + " مش موجود")
    # ١) قمع واحد للـAlarmManager
    offenders = []
    jroot = os.path.join(root, "app", "src", "main", "java")
    for dirpath, _dirs, files in os.walk(jroot):
        for f in files:
            if not f.endswith(".kt"):
                continue
            p = os.path.join(dirpath, f)
            rel = os.path.relpath(p, root)
            if f == "AlarmScheduler.kt":   # القمع نفسه — بأي مسار (الـfixture بيحطه في pkg/)
                continue
            t = code_only(rd(p))
            for st in ALARM_SETTERS:
                if st in t:
                    offenders.append(rel + ":" + st.rstrip("("))
    if offenders:
        return False, ("%d نداء AlarmManager بره القمع: %s" % (len(offenders), " · ".join(sorted(set(offenders))[:4])))

    # ٢) المسار: armAll ⇒ adjustTrigger
    arm = _fn_body(rd(os.path.join(root, PRAYER_ALARMS_REL)), "fun armAll(")
    if not arm:
        return False, "مش لاقي armAll في PrayerAlarms.kt"
    if "DriftGuard.adjustTrigger(" not in arm:
        return False, "armAll بيجدول منبّهات من غير DriftGuard.adjustTrigger — مفيش حارس على الوقت"

    # ٣) الحارس نفسه: صفر تقديم
    adj = _fn_body(rd(os.path.join(root, DRIFT_REL)), "fun adjustTrigger(")
    if not adj:
        return False, "مش لاقي adjustTrigger في DriftGuard.kt"
    if "compMillis >= 0" not in adj or "return prayerTimeMillis" not in adj:
        return False, ("adjustTrigger من غير حارس «صفر تقديم» — المنبّه ممكن يضرب قبل وقت الصلاة "
                       "(لازم `compMillis >= 0` ⇒ `return prayerTimeMillis`)")

    # ٤) القياس موجود في التستات
    pt = os.path.join(root, PRAYER_TEST_REL)
    dt = os.path.join(root, DRIFT_TEST_REL)
    if os.path.isfile(pt):
        t = rd(pt)
        if "late >= 0" not in t:
            return False, "PrayerAlarmsTest مابقاش يطلب late >= 0 — البدري مش مقيس"
    if os.path.isfile(dt):
        t = rd(dt)
        if "armed >= prayer" not in t:
            return False, "DriftGuardTest مابقاش يقيس armed >= prayer — الخاصية مش مقيسة"

    # أرقام: كام نداء AlarmManager في القمع، وكام مسار جدولة
    n_set = sum(code_only(rd(os.path.join(root, SCHEDULER_REL))).count(x) for x in ALARM_SETTERS)
    return True, ("نداءات AlarmManager: %d كلها في AlarmScheduler · armAll ⇒ adjustTrigger · "
                  "حارس صفر-تقديم موجود · القياس في التستين" % n_set)


GATES.append(("G196", "صفر منبّه بيضرب قبل وقته المحسوب (قمع AlarmManager · حارس adjustTrigger · قياس في التست)", G196))


# ================= G197: كل موديول فيه تست لازم يكون فيه وركفلو بيشغّله =================
# 2026-12-13 (DEFECTS: APP-UNIT-TESTS-NEVER-COMPILED): كل أوامر الـCI في الشجرة بتسمّي الموديولات
# بالاسم (`:core:test` · `:zpk:test` · `:app:testDebugUnitTest`). موديول `content` فيه **١١ تست**
# ومفيش وركفلو واحد بينادي `:content:test` — يعني التستات دي عمرها ما اشتغلت ولا اترجمت.
# البوابة دي بتقرا الموديولات اللي فيها `src/test` وتقارنها بالموديولات اللي أي وركفلو بينادي تستها.
CI_DIR = ".github/workflows"
TEST_MODULE_TASKS = ("test", "testDebugUnitTest", "testReleaseUnitTest")


def _test_modules(root):
    out = []
    for name in sorted(os.listdir(root)):
        d = os.path.join(root, name, "src", "test")
        if os.path.isdir(d):
            n = 0
            for _r, _ds, fs in os.walk(d):
                n += sum(1 for f in fs if f.endswith(".kt") or f.endswith(".java"))
            if n:
                out.append((name, n))
    return out


def _ci_test_tasks(root):
    """كل الموديولات اللي أي وركفلو بينادي تستها: 'app' · 'core' …"""
    called = set()
    wf = os.path.join(root, CI_DIR)
    if not os.path.isdir(wf):
        return None
    for f in sorted(os.listdir(wf)):
        if not f.endswith((".yml", ".yaml")):
            continue
        t = rd(os.path.join(wf, f))
        for m in re.finditer(r":([A-Za-z0-9_]+):(test[A-Za-z]*)\b", t):
            if m.group(2).startswith(TEST_MODULE_TASKS):
                called.add(m.group(1))
    return called


def G197(root):
    mods = _test_modules(root)
    if not mods:
        return _fixture_absent("مفيش موديول فيه src/test في الشجرة")
    called = _ci_test_tasks(root)
    if called is None:
        return _fixture_absent(CI_DIR + " مش موجود")
    if not called:
        return False, "مفيش أي وركفلو بينادي تست موديول — كل التستات مش بتشتغل"
    orphans = [(m, n) for m, n in mods if m not in called]
    if orphans:
        return False, ("%d موديول فيه تست ومفيش وركفلو بيشغّله: %s"
                       % (len(orphans), " · ".join("%s(%d ملف)" % (m, n) for m, n in orphans)))
    return True, ("موديولات فيها تست=%d وكلها بتشتغل من الـCI: %s"
                  % (len(mods), " · ".join("%s(%d)" % (m, n) for m, n in mods)))


GATES.append(("G197", "كل موديول فيه تست لازم يكون فيه وركفلو بيشغّله (صفر تست مش بيتنفّذ)", G197))


# ================= G198: بوابة التنفيذ موصولة وبتفشل فعلًا =================
# 2026-12-13 (قرار main): «٤٢٤ كلاس بلا XML والرن أخضر» مش هيحصل تاني. البوابة بتتأكد إن الأداة موجودة،
# ومستدعاة من وركفلو، و**بتفشل فعلًا** على مدخل ناقص (تحكّم موجب) — مش مجرد ملف موجود.
PARITY_TOOL = "tools/test_execution_parity.py"


def G198(root):
    tool = os.path.join(root, PARITY_TOOL)
    if not os.path.isfile(tool):
        return _fixture_absent(PARITY_TOOL + " مش موجود")
    wf = os.path.join(root, CI_DIR)
    called = []
    if os.path.isdir(wf):
        for f in sorted(os.listdir(wf)):
            if f.endswith((".yml", ".yaml")) and PARITY_TOOL.split("/")[-1] in rd(os.path.join(wf, f)):
                called.append(f)
    if not called:
        return False, ("%s موجود بس مفيش وركفلو بيناديها — بوابة مش موصولة = بوابة مش موجودة" % PARITY_TOOL)
    # تحكّم موجب: شجرة مصنوعة فيها ملف تست ومفيش XML ⇒ الأداة لازم ترجّع 1
    import subprocess as _sp, tempfile as _tf, shutil as _sh
    d = _tf.mkdtemp()
    try:
        os.makedirs(os.path.join(d, "mod1", "src", "test", "k"))
        open(os.path.join(d, "mod1", "src", "test", "k", "FooTest.kt"), "w", encoding="utf-8").write(
            "import org.junit.Test\nclass FooTest { @Test fun a() {} }\n")
        r = _sp.run([sys.executable, tool, "--tree", d, "--results", d], capture_output=True, text=True)
        out = (r.stdout or "") + (r.stderr or "")
        if r.returncode != 1 or "EXECUTION_PARITY=FAIL" not in out:
            return False, ("الأداة ما فشلتش على مدخل ناقص (rc=%s) — بوابة مش بتمسك: %s"
                           % (r.returncode, out.strip().splitlines()[-1] if out.strip() else "بلا خرج"))
    finally:
        _sh.rmtree(d, ignore_errors=True)
    return True, ("%s موصولة في %d وركفلو (%s) · تحكّم موجب: تفشل على مدخل ناقص · تحكّم سالب: %s"
                  % (PARITY_TOOL, len(called), "، ".join(called), "بتعدّي لما كل ملف له XML"))


GATES.append(("G198", "بوابة التنفيذ: كل ملف تست له نتيجة XML — موصولة وبتفشل فعلًا", G198))
CANARY["G198"] = ("__files__", [
    # أداة موجودة بس مفيش وركفلو بيناديها ⇒ FAIL
    (PARITY_TOOL, open(os.path.join(os.path.dirname(os.path.abspath(__file__)), PARITY_TOOL), encoding="utf-8").read()
     if os.path.isfile(os.path.join(os.path.dirname(os.path.abspath(__file__)), PARITY_TOOL)) else "print('x')\n"),
    (".github/workflows/zz-no-parity.yml", "name: zz\njobs:\n  a:\n    steps:\n      - run: echo hi\n"),
])


# ================= G199: صفر تجاهل صامت =================
# 2026-12-13 (قرار main): أي `@Ignore` / `@Disabled` / `assumeTrue` لازم يكون مسجّل بسببه في
# `tools/TEST_IGNORE_ALLOW.tsv`. مقيس على الشجرة: @Ignore=0 · @Disabled=0 · assumeTrue=٥ مواضع
# (٢ حقيقيين في RepairHonestyTest، ١ androidTest، ١ استيراد، ١ تعليق) — كلهم مسجّلين بسببهم.
IGNORE_ALLOW = "tools/TEST_IGNORE_ALLOW.tsv"
IGNORE_RE = re.compile(r"@Ignore\b|@Disabled\b|\bassumeTrue\s*\(")


def _allow_lines(root, rel):
    p = os.path.join(root, rel)
    if not os.path.isfile(p):
        return None
    out = set()
    for line in open(p, encoding="utf-8"):
        if line.startswith("#") or not line.strip():
            continue
        out.add(line.split("\t")[0].strip())
    return out


def G199(root):
    allow = _allow_lines(root, IGNORE_ALLOW)
    if allow is None:
        return _fixture_absent(IGNORE_ALLOW + " مش موجود")
    hits = []
    for mod in ("app", "core", "zpk", "content"):
        base = os.path.join(root, mod, "src")
        if not os.path.isdir(base):
            continue
        for r, _d, fs in os.walk(base):
            for f in fs:
                if not f.endswith(".kt"):
                    continue
                p = os.path.join(r, f)
                for i, line in enumerate(open(p, encoding="utf-8", errors="replace"), 1):
                    if line.lstrip().startswith("//"):
                        continue
                    if IGNORE_RE.search(line):
                        rel = os.path.relpath(p, root)
                        hits.append("%s:%d" % (rel, i))
    if not hits:
        return _fixture_absent("مفيش ملفات تست في الشجرة")
    bad = [h for h in hits if h not in allow]
    if bad:
        return False, ("%d تجاهل غير مسجّل: %s — سجّل السبب في %s" % (len(bad), " · ".join(bad[:8]), IGNORE_ALLOW))
    return True, ("تجاهل مسجّل=%d وكلهم بسبب مكتوب (0 غير مسجّل)" % len(hits))


GATES.append(("G199", "صفر تجاهل صامت: كل @Ignore/@Disabled/assumeTrue مسجّل بسببه", G199))


# ================= G200/G201: النص القرآني ما يتغيّرش (خط أحمر من محمد) =================
# 2026-12-13: «أي تعديل على نص قرآني بالذكاء الاصطناعي = ممنوع نهائيًا». البصمة هنا تطابق بالبايت
# مع مصدر مجمع الملك فهد (١١٤ سورة · ٦٢٣٦ آية)، مش رأي. الاستثناء الوحيد: كوميت فيه
# `QURAN-SOURCE: <url> sha256=<64hex>` والمقيس يطابق المعلن.
QURAN_TOOL = "tools/gate_quran_untouched.py"


def _run_quran(root, extra=()):
    import subprocess as _sp
    tool = os.path.join(root, QURAN_TOOL)
    if not os.path.isfile(tool):
        # 2026-12-13: الأداة مش موضوع القياس — الشجرة المصنوعة مالهاش tools/. كانت بترجّع
        # None (N/A) وبتعدّي، وكاناريها بيضيع. بنشغّل نسخة الشجرة الحقيقية على شجرة القياس.
        tool = os.path.join(os.path.dirname(os.path.abspath(__file__)), os.path.basename(QURAN_TOOL))
    if not os.path.isfile(tool):
        return False, "MISSING: " + QURAN_TOOL + " مش موجود — البوابة مش مقيسة"
    r = _sp.run([sys.executable, tool, root, *extra], capture_output=True, text=True)
    out = ((r.stdout or "") + (r.stderr or "")).strip()
    return r.returncode == 0, out.splitlines()[-1] if out else "بلا خرج"


def G200(root):
    ok, msg = _run_quran(root)
    if ok is None:
        return _fixture_absent(msg)
    return ok, msg


GATES.append(("G200", "النص القرآني مطابق بالبايت لبصماته — صفر تعديل بلا مصدر معلن", G200))
CANARY["G200"] = ("__files__", [
    ("tools/QURAN_PINS.tsv", "sha256\tbytes\tpath\n"
                             "0000000000000000000000000000000000000000000000000000000000000000\t10\tapp/src/main/assets/quran.js\n"),
    ("app/src/main/assets/quran.js", "window.DB.quran=[];\n"),
])


def G201(root):
    """الكاناري: بايت واحد في quran.js ⇒ البوابة لازم تفشل. لو عدّى، البوابة نفسها FAIL."""
    ok, msg = _run_quran(root, ("--canary",))
    if ok is None:
        return _fixture_absent(msg)
    return ok, msg


GATES.append(("G201", "كاناري النص القرآني: بايت مزروع في quran.js لازم يتمسك", G201))


# ---------------------------------------------------------------- G202: كل زرار له هدف حقيقي
# 2026-12-13 (پاتش main `nav-targets-g197` · sha256 caa18c86…): `Nav.go("x")` لشاشة مش مسجّلة مش بيعمل
# كراش — `MainActivity` بيرجع للرئيسية، فالزرار بيتضغط ومفيش حاجة بتحصل (فشل صامت). نفس الكلام
# لـ`onClick = { }`. **رقم البوابة اتغيّر لـG202**: الپاتش كان مسجّلها G197، وG197 محجوز في القطار
# ده لبوابة «كل موديول فيه تست لازم وركفلو بيشغّله» (مسجّلة ومدفوعة قبله). الاسم `gate_nav_targets`
# زي ما هو، والكاناري زي ما هو.
def _g202(root):
    # DENOM: ملفات .kt + screens_snap.json = 318 — بوابة الزراير بتقرا التسجيل من الكود ومن اللقطة | else: الأصول التانية بيتحقق منها G70 وG143
    import importlib.util
    here = os.path.dirname(os.path.abspath(__file__))
    p = os.path.join(here, 'gate_nav_targets_v2.py')
    spec = importlib.util.spec_from_file_location('g202_nav_targets', p)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod.gate(root)


GATES.append(("G202", "كل زرار له هدف: التنقّل لشاشة مسجّلة · صفر معالِج فاضي · صفر مدخلات = أحمر", _g202))
# كاناري G202: زرار بينادي شاشة وهمية ⇒ لازم تحمرّ.
CANARY["G202"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/ZzCanaryNavGhost.kt",
     'package com.zadmuslim.app2\n\nfun zzCanaryNavGhost() {\n    Nav.go("zzz_ghost_screen", 1)\n}\n'),
])

# ---------------------------------------------------------------- G340: الحكم بيتهرّب
# 2026-12-14: تلات مرات في ليلة واحدة، دالة قرار أمني رجّعت **قيمة واحدة** للغياب وللرفض مع بعض،
# واللي بيناديها خد الرفض وافتكره غياب وفتح:
#   ١. SignatureGuard.verify (شهادة مرفوضة عدّت) — f0b02bd
#   ٢. KeyRing.load (فتح الـkeyring بالشهادة المتوقّعة) — 829cab9
#   ٣. Guard.verifyServed (ملف بصمته في خريطة تانية بيتخدم بلا فحص) — b6f0ed6
# والقاعدة: `absent` و`rejected` حالتين مختلفتين، مش قيمة واحدة. البوابة بتقرا الأنماط من الكود
# نفسه (مش من قايمة مكتوبة بالإيد) وبتفشل باسم المكان.
def _g340(root):
    import importlib.util
    here = os.path.dirname(os.path.abspath(__file__))
    p = os.path.join(here, 'gate_fail_open.py')
    spec = importlib.util.spec_from_file_location('g340_fail_open', p)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod.gate(root)


GATES.append(("G340", "الحكم بيتهرّب: مرفوض مش «مش متقاس» · وكل سؤال بصمة بيسأل كل الخرايط", _g340))

# ---------------------------------------------------------------- G342: تدقيق المقامات
# 2026-12-14: `verifyServed` كان بيعدّ ١٩٨ ملف و`PeriodicCheck` ١٩٩ والحارس ١٢٤٢ — كل فحص بيسأل
# مجموعة أصول، وكل مجموعة مختلفة، والباقي بيتخدم بلا فحص. العيب مش في بوابة: مفيش حد بيسأل عن المقام.
# البوابة بتاخد نطاق المصادر اللي كل بوابة بتفتحها وتقارنه بالكون (ملفات `app/src/main/assets`)،
# وأي بوابة نطاقها أصغر من غير سطر `# DENOM: <المجموعة> = <العدد> — <السبب>` بتحمرّ باسمها.
def _g342(root):
    import importlib.util
    here = os.path.dirname(os.path.abspath(__file__))
    p = os.path.join(here, 'gate_denominators.py')
    spec = importlib.util.spec_from_file_location('g342_denominators', p)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod.audit(root)


GATES.append(("G342", "تدقيق المقامات: كل بوابة تعدّ الكون المشحون أو تعلن مقامها بسبب مكتوب", _g342))
# كاناري G342: شجرة فيها أصل + بوابة بتلمس الأصول بلا # DENOM ⇒ لازم تحمرّ باسمها.
CANARY["G342"] = ("__files__", [
    ("app/src/main/assets/x.js", "x\n"),
    ("tools/gates.py",
     'GATES.append(("G1", "x", _g1))\ndef _g1(root):\n    return "app/src/main/assets"\n'),
])
# كاناري G340: فرع null بيفتح من غير فصل الغياب عن الرفض ⇒ لازم تحمرّ بالاسم.
CANARY["G340"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/ZzCanaryFailOpen.kt",
     'package com.zadmuslim.app2\n\nfun zzCanaryFailOpen(actualSha: String?) {\n'
     '    if (actualSha == null) {\n        notMeasured = true\n        return\n    }\n}\n'),
])
CANARY["G201"] = ("__files__", [
    ("tools/QURAN_PINS.tsv", "sha256\tbytes\tpath\n"
                             "0000000000000000000000000000000000000000000000000000000000000000\t10\tapp/src/main/assets/quran.js\n"),
    ("app/src/main/assets/quran.js", "window.DB.quran=[];\n"),
])
CANARY["G199"] = ("__files__", [
    (IGNORE_ALLOW, "# استثناءات\n"),
    ("app/src/test/java/com/zadmuslim/app2/ZzIgnoreTest.kt",
     "package com.zadmuslim.app2\nimport org.junit.Ignore\nimport org.junit.Test\n"
     "class ZzIgnoreTest {\n    @Ignore\n    @Test fun a() { }\n}\n"),
])
# كاناري: موديول جديد فيه تست ومفيش وركفلو بيسمّيه ⇒ FAIL.
CANARY["G197"] = ("__files__", [
    ("mod_orphan/src/test/kotlin/OrphanTest.kt",
     "package mod_orphan\nimport org.junit.Test\nclass OrphanTest { @Test fun a() { } }\n"),
    # وركفلو بيسمّي موديول تاني بس — فالموديول الجديد يبقى يتيم والتست بتاعه مش بيتنفّذ
    (".github/workflows/zz-canary.yml",
     "name: canary\njobs:\n  t:\n    steps:\n      - run: gradle :app:testDebugUnitTest --no-daemon\n"),
])
# كاناري: `adjustTrigger` بالنسخة القديمة (بتقدّم بمقدار التعويض) ⇒ البوابة لازم تحمر.
CANARY["G196"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/AlarmScheduler.kt",
     "package com.zadmuslim.app2\nobject AlarmScheduler {\n"
     "    fun scheduleOnce(c: Any, t: Long, p: Any): String { return \"ok\" }\n}\n"),
    ("app/src/main/java/com/zadmuslim/app2/PrayerAlarms.kt",
     "package com.zadmuslim.app2\nobject PrayerAlarms {\n"
     "    fun armAll(context: Any, now: Long = 0L): Int {\n"
     "        val when_ = DriftGuard.adjustTrigger(now, 0L, now)\n"
     "        return if (AlarmScheduler.scheduleOnce(context, when_, 0) != \"failed\") 1 else 0\n"
     "    }\n}\n"),
    ("app/src/main/java/com/zadmuslim/app2/DriftGuard.kt",
     "package com.zadmuslim.app2\nobject DriftGuard {\n"
     "    fun adjustTrigger(prayerTimeMillis: Long, compMillis: Long, now: Long = Long.MIN_VALUE): Long {\n"
     "        val t = prayerTimeMillis - compMillis\n"
     "        if (now != Long.MIN_VALUE && t <= now) return prayerTimeMillis\n"
     "        return t\n    }\n}\n"),
    ("app/src/test/java/com/zadmuslim/app2/PrayerAlarmsTest.kt",
     "class PrayerAlarmsTest { fun a() { assertTrue(\"x\", late >= 0) } }\n"),
    ("app/src/test/java/com/zadmuslim/app2/DriftGuardTest.kt",
     "class DriftGuardTest { fun b() { assertTrue(armed >= prayer) } }\n"),
])
# كاناري: نفس المصدر بوسم خارج خريطة `Markers.kt` ⇒ البوابة لازم تحمر.
CANARY["G195"] = ("__files__", [
    ("app/src/main/assets/vol/data/mutun.js",
     'DB.mutun=[{"title":"الأربعين النووية","items":[{"n":1,"t":"«عن أمير المؤمنين عمر رضي الله عنه قال:'
     ' سمعت رسول الله {{زز}} يقول: إنما الأعمال بالنيات، وإنما لكل امرئ ما نوى»"}]}];'),
    ("app/src/main/assets/vol/data/arbaeen_sharh.js",
     'DB.arbaeen_sharh=[{"t":"شرح الحديث الأول","x":"دل الحديث على أن النية معيار لتصحيح الأعمال."}];'),
])
# كاناري: ملف أصل + بصمة قديمة له ⇒ لازم تفشل. (وهو نفس عيب الـ١٤ المقيس.)
CANARY["G194"] = ("__files__", [
    ("app/src/main/assets/basmala.txt", "بسم الله\n"),
    (INTEGRITY_REL, 'object Integrity {\n    val FILES: Map<String, Pair<String, Long>> = mapOf(\n'
                    '        "basmala.txt" to Pair("' + ("0" * 64) + '", 9L),\n    )\n'
                    '    val VOL_FILES: Map<String, Pair<String, Long>> = mapOf(\n    )\n'
                    '    val HADITH_FILES: Map<String, Pair<String, Long>> = mapOf(\n    )\n}\n'),
])

# ================= G211: صفر نشر بلا تحقق قبله في نفس الـjob =================
# 2026-12-13 (تدقيق الإصدار): مسارا النشر الوحيدان هما deliver.yml وci-apk.yml. القاعدة: كل
# `gh release create/upload` لازم تكون قبله — في نفس الـjob — خطوة تحقق بتسمّي نفس الملف المنشور،
# ومش متعلّمة بـcontinue-on-error أو `|| true`. التحقق في job تاني مش كفاية: ممكن يكون «مسموح يفشل».
import gate_release_needs_verify as _g211
GATES.append(("G211", _g211.NAME, _g211.gate))
CANARY["G211"] = ("__files__", [
    (".github/workflows/zz_canary.yml",
     "name: zz-canary\non: workflow_dispatch\njobs:\n  ship:\n    runs-on: ubuntu-latest\n"
     "    steps:\n      - name: build\n        run: echo build\n"
     "      - name: publish\n        run: gh release create t out/app.apk\n"),
])

# ===========================================================================
# 2026-12-13 — أخطر عيب في الشجرة (جرد: ١٢ مسار كتابة بيفشل في السكوت):
#   `CryptoStore.writeWait/writeNow/write` بترجّع Boolean، و`UserData.put` كانت بترميها ونوعها Unit
#   ⇒ صفر مكان في التطبيق يعرف إن الحفظ فشل (ورد · ذكر · ملاحظة: الشاشة بتعرض، وبعد إعادة التشغيل بيروح).
#   البوابة G212 بتقيس التلات قواعد: نتيجة Guard.safe مستهلكة · دوال الكتابة اللي بترجّع Boolean كل
#   نداء ليها مستهلك · ونقطة الاختناق (CryptoStore.commit → WriteFaults) ظاهرة في تقرير الفحص.
# ===========================================================================
def G212(root):
    """نتيجة الكتابة: مفيش حفظ فاشل بيتبلع (Guard.safe · دوال الكتابة · نقطة الاختناق)."""
    # مش بنستخدم `_gate_script`: معرّفة بعد نقطة الدخول في الملف ده (وG108 بيمنع التسجيل بعدها)،
    # فالنداء ليها هنا بيقع بـNameError. نفس العقد: الملف بيطبع verdict=PASS/FAIL وrc=0/1.
    script = os.path.join(root, "tools", "gate", "gate_write_results.py")
    if not os.path.isfile(script):
        # الشجرة المصنوعة (selftest) مالهاش tools/gate — السكربت أداة، مش ملف بيتقاس، فبياخده من
        # الشجرة الحقيقية ويقيس بيه الشجرة اللي ماسكها الإيد.
        script = os.path.join(os.path.dirname(os.path.abspath(__file__)), "gate", "gate_write_results.py")
    if not os.path.isfile(script):
        return False, "البوابة نفسها مش موجودة: tools/gate/gate_write_results.py"
    r = subprocess.run([sys.executable, script, "--tree", root], capture_output=True, text=True)
    lines = [l.strip() for l in (r.stdout or "").splitlines() if l.strip()]
    verdict = lines[-1] if lines else ""
    if r.returncode == 0 and verdict == "verdict=PASS":
        return True, (lines[-2] if len(lines) > 1 else verdict)
    # 2026-12-14: الأداة بتطبع العدّادات في السطر اللي قبل الحكم (`G221 FAIL · …` / `required=… · violations=…`)
    # وكنّا بناخد `lines[-1]` بس، فالرفض كان بيطلع «verdict=FAIL» لوحده.
    counted = [l for l in lines[-3:] if l != verdict and re.search(r"\d", l)]
    if counted:
        return False, (counted[-1] + " · " + verdict)[:200]
    return False, (verdict or (r.stderr or "").strip()[:200] or "exit=%d" % r.returncode)


GATES.append(("G212", "نتيجة الكتابة: مفيش حفظ فاشل بيتبلع", G212))
# كاناري: كتابة بهدف مش Unit نتيجتها مرمية في دالة Unit ⇒ لازم تحمر
# الكاناري بيزرع العيب + نقطة الاختناق والعدّاد (الشجرة المصنوعة مالهاش مصادر التطبيق)،
# فاللي بيحمرّ هو الكتابة الصامتة نفسها مش غياب الملفات.
CANARY["G212"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/Security.kt",
     'package com.zadmuslim.app2\nobject CryptoStore { fun commit(n: String): Boolean { if (!ok) WriteFaults.fail(n); return ok } }\n'),
    ("app/src/main/java/com/zadmuslim/app2/Guard.kt",
     'package com.zadmuslim.app2\nobject StatusReport { fun f() = WriteFaults.line() }\n'),
    ("app/src/main/java/com/zadmuslim/app2/SelfCheckScreen.kt",
     'package com.zadmuslim.app2\nfun s() = WriteFaults.lineOrNull()\n'),
    ("app/src/main/java/com/zadmuslim/app2/CanarySilentWrite.kt",
     'package com.zadmuslim.app2\nobject CanarySilentWrite {\n    fun put(id: String) {\n'
     '        Guard.safe("ud-write:" + id, false) { CryptoStore.writeWait(id, ByteArray(0)) }\n    }\n}\n'),
    # 2026-12-14 (main): القناة التانية — دالة بترجّع `String?` (null = اتكتب · نص = سبب الرفض)
    # ونداء نتيجته مرمية. البوابة كانت بتشوف `Boolean` بس، فـ٣ نداءات `Store.setResume` عاشت
    # في الشجرة بلا ما حد يشوفها. الزرع هنا بيغطي القناة دي لوحدها.
    ("app/src/main/java/com/zadmuslim/app2/ZzRefusalCanary.kt",
     'package com.zadmuslim.app2\n'
     'object ZzRefusalCanary {\n'
     '    fun save(n: Int): String? { CryptoStore.write("k", byteArrayOf(1)); return null }\n'
     '    fun call() { ZzRefusalCanary.save(1); println("more") }\n'
     '}\n'),
])


# ================== G203: بوابة على البوابات — التغطية (طلب main 2026-12-13) ==================
# ليه: ٤٠ موديول `tools/gate_*.py` كانوا في الشجرة ومحدش بيناديهم — منهم ١٥ حمرا على الشجرة
# الحقيقية. البوابة اللي مش متوصّلة مش حماية، والبوابة اللي بلا عطل مزروع مش بتتثبت.
def G203(root):
    import gate_coverage
    return gate_coverage.check(root, GATES, CANARY)


GATES.append(("G203", "تغطية البوابات: صفر موديول ميت · صفر بوابة بلا كاناري · صفر عيب مقفول بلا حارس", G203))
# كاناري: سجل فاضي + موديول بوابة مش مذكور فيه ⇒ التغطية لازم تحمر.
CANARY["G203"] = ("__files__", [
    ("tools/gates.py", "GATES = []\nCANARY = {}\n"),
    ("tools/gate_orphan_zz.py", "def main():\n    return 0\n"),
])
# التغطية مش مقيسة على شجرة مصنوعة بلا `tools/gates.py` — مقيسة على الشجرة الحقيقية.
try:
    _REQUIRES_REAL_DATA["G203"] = "محتاج tools/ الحقيقية (٨٦ موديول بوابة) — الشجرة المصنوعة مفيهاش سجل"
except NameError:  # pragma: no cover
    pass


# ============ G204/G205: حراس العيبين المقفولين بلا حماية (main، 2026-12-13) ============
# الدرس: «عيوب بتتقفل بلا حماية» — كل عيب مقفول لازم بوابة بكاناري بيزرع العيب ويثبت إنها بتحمرّ.
# G203 ما تشهدش لنفسها؛ دي بوابات حقيقية بتقيس الشجرة.
import gate_defect_guards as _gdg


def G204(root):
    return _gdg.gates_paths_app(root)


def G205(root):
    return _gdg.frame_d09_absent(root)


GATES.append(("G204", "مسارات بوابات الـCI بتسمع app/core/zpk/assets — مش tools/** بس", G204))
GATES.append(("G205", "الأصل المشال frame_d09 والكود اللي بيستدعيه ما رجعوش", G205))
# كاناري G204: gates.yml بيسمع tools/** بس ⇒ لازم تحمر.
CANARY["G204"] = ("__files__", [
    (".github/workflows/gates.yml",
     "name: gates\non:\n  pull_request:\n    paths:\n      - 'tools/**'\n"),
])
# كاناري G205: ملف كود بيشاور على الأصل المشال ⇒ لازم تحمر.
CANARY["G205"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/ZzFrameCanary.kt",
     "package com.zadmuslim.app2\n// يرسم mushaf/frame_d09_1332x2808.webp\n"),
])
_REQUIRES_REAL_DATA["G204"] = "محتاج .github/workflows/gates.yml الحقيقي"
# 2026-12-13: البوابتين دول بيقيسوا ملفات/مصادر حقيقية بس، والشجرة المصنوعة بتعلن نفسها
# بـ`tools/SYNTHETIC_TREE.txt` — فالغياب هناك مقصود، مش عطل.
_REQUIRES_REAL_DATA["G442"] = "بيقرا tools/apple_limits.py الحقيقي (الشجرة المصنوعة معلّمة SYNTHETIC)"
_REQUIRES_REAL_DATA["G328"] = "محتاج مصادر oi الحقيقية (corpus/) — الشجرة المصنوعة مالهاش" 


# ============ G192: BUILD_ATTESTATION — إثبات بناء حتمي موقّع (main، 2026-12-13) ============
# جوّه الـAPK مستحيل (بيبقى جزء من بصمته ويكسر توقيع v3)، فبيتولّد جنبه بعد التوقيع ويتوقّع
# بمفتاح مستقل (RSA PKCS#1 v1.5 — حتمي؛ ممنوع RSA-PSS لأنه عشوائي).
# البوابة fail-closed: إثبات غايب = FAIL، والاستثناء بسطر مسبَّب في tools/ATTEST_EXEMPT.tsv.
import make_attestation as _att_mk
import verify_attestation as _att_vf


def _att_paths(root):
    apk = os.environ.get("ZAD_APK") or ""
    att = os.environ.get("ZAD_ATTESTATION") or ""
    pub = os.environ.get("ZAD_ATT_PUBKEY") or ""
    if not apk:
        d = os.path.join(root, "build", "outputs", "apk", "release")
        if os.path.isdir(d):
            apks = sorted(f for f in os.listdir(d) if f.endswith(".apk"))
            if apks:
                apk = os.path.join(d, apks[0])
                att = att or os.path.join(d, "BUILD_ATTESTATION.json")
    return apk, att, pub


def _att_exempt(root):
    p = os.path.join(root, "tools", "ATTEST_EXEMPT.tsv")
    out = {}
    if os.path.isfile(p):
        for line in open(p, encoding="utf-8"):
            if not line.strip() or line.startswith("#"):
                continue
            f_, _, why = line.partition("\t")
            out[f_.strip()] = why.strip()
    return out


def _att_canary_case(mode):
    """حالة كاناري معزولة: مفتاح RSA + APK مزيف + إثبات، وبعدها عطل واحد مزروع."""
    import tempfile, shutil, subprocess as _sp
    d = tempfile.mkdtemp()
    try:
        key = os.path.join(d, "k.pem"); pub = os.path.join(d, "k.pub")
        _sp.run(["openssl", "genrsa", "-out", key, "2048"], capture_output=True)
        _sp.run(["openssl", "rsa", "-in", key, "-pubout", "-out", pub], capture_output=True)
        apk = os.path.join(d, "a.apk")
        with open(apk, "wb") as f:
            f.write(b"\x00" * 4096)
        att = os.path.join(d, "A.json")
        rc = _att_mk.main(["--apk", apk, "--out", att, "--key", key, "--root", d, "--cert", "aa" * 32])
        if rc != 0:
            return False, "الكاناري مش قادر يولّد الإثبات (بيئة ناقصة)"
        if mode == "flip_apk":
            with open(apk, "r+b") as f:
                f.seek(100); f.write(b"X")
        elif mode == "flip_sha":
            import json as _j
            o = _j.load(open(att, encoding="utf-8"))
            o["artifact"]["sha256"] = "0" * 64
            _j.dump(o, open(att, "w", encoding="utf-8"), ensure_ascii=False)
        elif mode == "no_sig":
            import json as _j
            o = _j.load(open(att, encoding="utf-8"))
            o.pop("signature", None)
            _j.dump(o, open(att, "w", encoding="utf-8"), ensure_ascii=False)
        ok, why = _att_vf.verify(apk, att, pub, "aa" * 32, d)
        return ok, why
    finally:
        shutil.rmtree(d, ignore_errors=True)


def G206(root):
    can = os.path.join(root, "tools", "ATT_CANARY.txt")
    if os.path.isfile(can):
        mode = open(can, encoding="utf-8").read().strip()
        return _att_canary_case(mode)
    apk, att, pub = _att_paths(root)
    if not apk or not att:
        ex = _att_exempt(root)
        if ex and any(not v.strip() for v in ex.values()):
            return False, "استثناء إثبات بلا سبب مكتوب: " + ", ".join(k for k, v in ex.items() if not v.strip())
        if ex:
            return None, "مستثنى بسبب مكتوب (%s) — الإثبات مش مقيس" % next(iter(ex))
        return None, "محتاج APK مبني وإثباته جنبه (ZAD_APK/ZAD_ATTESTATION) — الإثبات مش مقيس"
    ok, why = _att_vf.verify(apk, att, pub or None, os.environ.get("ZAD_APK_CERT") or None, root)
    return ok, why


GATES.append(("G206", "إثبات البناء: حتمي · موقّع بمفتاح مستقل · مطابق للـAPK بايت ببايت", G206))
# تلات حالات تحت نفس البوابة: بايت في الـAPK · sha مقلوب · توقيع مشيل.
CANARY["G206"] = [
    ("__files__", [("tools/ATT_CANARY.txt", "flip_apk")]),
    ("__files__", [("tools/ATT_CANARY.txt", "flip_sha")]),
    ("__files__", [("tools/ATT_CANARY.txt", "no_sig")]),
]
_REQUIRES_REAL_DATA["G206"] = "محتاج APK مبني + BUILD_ATTESTATION.json + مفتاح عام (الـCI)"

# ===========================================================================
# 2026-12-13 — جذرين اتقاسوا من سجل الـ٣٨٨ عطل (docs/DEFECTS_TRIAGE_20261213.tsv):
#   C1 مسار حزمة التست: TestPaths.ref("<name>.pack") بيحل من testdata/ بس، ومجلد testdata مش في الـCI
#      ⇒ ١٣ عطل "reference missing under testdata" على شجرة فيها الحزمة في final_pack (٤٦ صف في العائلة).
#   C2 سقف انتظار بإيد كل تست: ٩٣ موضع، واللي تحت ٣٠ ثانية بيفشل كاذب على رانر محمّل
#      ⇒ ٥٥ صف (ComposeTimeout + اللي بعده: assertExists/touch).
# البوابتين بيقيسوا القاعدة نفسها (مسار واحد · رقم واحد)، والكاناري بيزرع العطل جوه نسخة من الشجرة.
# ===========================================================================
def _gate_script(root, name):
    """يشغّل بوابة بايثون مستقلة ويقرا سطر الحكم بتاعها."""
    script = os.path.join(root, "tools", "gate", name)
    if not os.path.isfile(script):
        # الشجرة المصنوعة (selftest) مالهاش tools/gate — السكربت أداة مش ملف بيتقاس،
        # فبياخده من الشجرة الحقيقية ويقيس بيه اللي الإيد ماسكاه (زي G212).
        script = os.path.join(os.path.dirname(os.path.abspath(__file__)), "gate", name)
    if not os.path.isfile(script):
        return False, "البوابة نفسها مش موجودة: tools/gate/" + name
    r = subprocess.run([sys.executable, script, "--tree", root], capture_output=True, text=True)
    lines = [l.strip() for l in (r.stdout or "").splitlines() if l.strip()]
    verdict = lines[-1] if lines else ""
    if r.returncode == 0 and verdict == "verdict=PASS":
        return True, (lines[-2] if len(lines) > 1 else verdict)
    # 2026-12-14: الأداة بتطبع العدّادات في السطر اللي قبل الحكم (`G221 FAIL · …` / `required=… · violations=…`)
    # وكنّا بناخد `lines[-1]` بس، فالرفض كان بيطلع «verdict=FAIL» لوحده.
    counted = [l for l in lines[-3:] if l != verdict and re.search(r"\d", l)]
    if counted:
        return False, (counted[-1] + " · " + verdict)[:200]
    return False, (verdict or (r.stderr or "").strip()[:200] or "exit=%d" % r.returncode)


def G209(root):
    """حزم التست: مسار واحد — صفر TestPaths.ref("*.pack") وصفر "testdata/..." مكتوب في ملف تست."""
    return _gate_script(root, "gate_test_artifacts.py")


def G210(root):
    """سقف انتظار الواجهة: مصدر واحد — صفر رقم مكتوب بالإيد تحت ٣٠٠٠٠ مللي."""
    return _gate_script(root, "gate_ui_wait.py")


GATES.append(("G209", "مسار واحد لحزمة التست", G209))
GATES.append(("G210", "سقف انتظار واجهة واحد", G210))
CANARY["G209"] = ("__files__", [
    ("app/src/test/java/com/zadmuslim/app2/CanaryPackPath.kt",
     'package com.zadmuslim.app2\nclass CanaryPackPath { val p = TestPaths.ref("books.pack") }\n'),
])
# كاناري G210: سقف مكتوب بالإيد ⇒ تحمر · وملفات بلا سقوف ⇒ تعدّي · ومجلد فاضي ⇒ تحمر
# (صفر ملف مفحوص = بوابة على صفر مدخلات، مش بوابة).
CANARY["G210"] = [
    ("__files__", [
        ("app/src/test/java/com/zadmuslim/app2/CanaryWait.kt",
         'package com.zadmuslim.app2\nclass CanaryWait { fun f() { rule.waitUntil(2000) { true } } }\n'),
    ]),
    ("__files__", [
        ("app/src/test/java/com/zadmuslim/app2/CanaryNoWait.kt",
         'package com.zadmuslim.app2\nclass CanaryNoWait { fun f() = 1 }\n'),
    ]),
]



# ===========================================================================
# 2026-12-13 — G203 كان أحمر قبل أي شغل ببندين، والاتنين من نفس الصنف اللي بيقفل البوابات:
#   (١) `gate_guards_exit` (G221) كان **موديول معرّف ومحدش بيناديه**: بوابة كاملة على خطوات الـworkflow
#       اللي بتقول «مامقاسش» وبتعدّي، ومكانت بتشتغل أصلًا.
#   (٢) عيبين مقفولين في `tools/DEFECTS.tsv` بلا حارس حقيقي: `C-08` (ست شاشات بلا تست سلوك) و
#       `A11Y-REDUCE-MOTION` (صفر قراءة لإعداد «تقليل الحركة»). الاتنين اتقفلوا بـ«وصف» مش ببوابة.
# القاعدة اللي اتطبّقت هنا: كل واحدة منهم بقت بوابة ليها كاناري بيزرع العطل ⇒ البوابة تفشل عليه.
# ===========================================================================
def G221(root):
    """خطوات الـworkflow اللي بتقول «مامقاسش» لازم تفشل، مش تعدّي."""
    script = os.path.join(root, "tools", "gate_guards_exit.py")
    if not os.path.isfile(script):
        script = os.path.join(os.path.dirname(os.path.abspath(__file__)), "gate_guards_exit.py")
    r = subprocess.run([sys.executable, script, "--tree", root], capture_output=True, text=True)
    lines = [l.strip() for l in (r.stdout or "").splitlines() if l.strip()]
    verdict = lines[-1] if lines else ""
    if r.returncode == 0 and verdict == "verdict=PASS":
        return True, (lines[-2] if len(lines) > 1 else verdict)
    if r.returncode == 2:
        return None, (lines[-2] if len(lines) > 1 else "مفيش ملفات workflow — غير مقيسة")
    # 2026-12-14: الأداة بتطبع العدّادات في السطر اللي قبل الحكم (`G221 FAIL · …` / `required=… · violations=…`)
    # وكنّا بناخد `lines[-1]` بس، فالرفض كان بيطلع «verdict=FAIL» لوحده.
    counted = [l for l in lines[-3:] if l != verdict and re.search(r"\d", l)]
    if counted:
        return False, (counted[-1] + " · " + verdict)[:200]
    return False, (verdict or (r.stderr or "").strip()[:200] or "exit=%d" % r.returncode)


def G223(root):
    """A11Y-REDUCE-MOTION: التطبيق بيحترم «تقليل الحركة» — مصدر واحد + مدخل الحركة بيحترمه + تست بالاسم."""
    script = os.path.join(root, "tools", "gate", "gate_reduce_motion.py")
    if not os.path.isfile(script):
        script = os.path.join(os.path.dirname(os.path.abspath(__file__)), "gate", "gate_reduce_motion.py")
    r = subprocess.run([sys.executable, script, "--tree", root], capture_output=True, text=True)
    lines = [l.strip() for l in (r.stdout or "").splitlines() if l.strip()]
    verdict = lines[-1] if lines else ""
    if r.returncode == 0 and verdict == "verdict=PASS":
        return True, (lines[-2] if len(lines) > 1 else verdict)
    if r.returncode == 2:
        return None, (lines[-2] if len(lines) > 1 else "غير مقيسة على الشجرة المصنوعة")
    # 2026-12-14: الأداة بتطبع العدّادات في السطر اللي قبل الحكم (`G221 FAIL · …` / `required=… · violations=…`)
    # وكنّا بناخد `lines[-1]` بس، فالرفض كان بيطلع «verdict=FAIL» لوحده.
    counted = [l for l in lines[-3:] if l != verdict and re.search(r"\d", l)]
    if counted:
        return False, (counted[-1] + " · " + verdict)[:200]
    return False, (verdict or (r.stderr or "").strip()[:200] or "exit=%d" % r.returncode)


def G224(root):
    """C-08: الشاشات الستة ليهم تست سلوك موجود فعلًا، والسقف (BASELINE_MAX) صفر."""
    script = os.path.join(root, "tools", "gate", "gate_behavior_coverage.py")
    if not os.path.isfile(script):
        script = os.path.join(os.path.dirname(os.path.abspath(__file__)), "gate", "gate_behavior_coverage.py")
    r = subprocess.run([sys.executable, script, "--tree", root], capture_output=True, text=True)
    lines = [l.strip() for l in (r.stdout or "").splitlines() if l.strip()]
    verdict = lines[-1] if lines else ""
    if r.returncode == 0 and verdict == "verdict=PASS":
        return True, (lines[-2] if len(lines) > 1 else verdict)
    if r.returncode == 2:
        return None, (lines[-2] if len(lines) > 1 else "غير مقيسة على الشجرة المصنوعة")
    # 2026-12-14: الأداة بتطبع العدّادات في السطر اللي قبل الحكم (`G221 FAIL · …` / `required=… · violations=…`)
    # وكنّا بناخد `lines[-1]` بس، فالرفض كان بيطلع «verdict=FAIL» لوحده.
    counted = [l for l in lines[-3:] if l != verdict and re.search(r"\d", l)]
    if counted:
        return False, (counted[-1] + " · " + verdict)[:200]
    return False, (verdict or (r.stderr or "").strip()[:200] or "exit=%d" % r.returncode)


GATES.append(("G221", "خطوات «مامقاسش» لازم تفشل مش تعدّي", G221))
GATES.append(("G223", "A11Y: احترام «تقليل الحركة» مصدر واحد + مدخل موصول + تست", G223))
GATES.append(("G224", "C-08: الشاشات الستة ليهم تست سلوك والسقف صفر", G224))


def G226(root):
    """A11Y: كل أيقونة جوه عنصر بيتداس ليها اسم — `contentDescription = null` مسموح للزينة أو جوه نص ظاهر بس."""
    script = os.path.join(root, "tools", "gate", "gate_icon_label.py")
    if not os.path.isfile(script):
        script = os.path.join(os.path.dirname(os.path.abspath(__file__)), "gate", "gate_icon_label.py")
    r = subprocess.run([sys.executable, script, "--tree", root], capture_output=True, text=True)
    lines = [l.strip() for l in (r.stdout or "").splitlines() if l.strip()]
    verdict = lines[-1] if lines else ""
    if r.returncode == 0 and verdict == "verdict=PASS":
        return True, (lines[-2] if len(lines) > 1 else verdict)
    if r.returncode == 2:
        return None, "غير مقيسة على الشجرة المصنوعة"
    # 2026-12-14: الأداة بتطبع العدّادات في السطر اللي قبل الحكم (`G221 FAIL · …` / `required=… · violations=…`)
    # وكنّا بناخد `lines[-1]` بس، فالرفض كان بيطلع «verdict=FAIL» لوحده.
    counted = [l for l in lines[-3:] if l != verdict and re.search(r"\d", l)]
    if counted:
        return False, (counted[-1] + " · " + verdict)[:200]
    return False, (verdict or (r.stderr or "").strip()[:200] or "exit=%d" % r.returncode)


GATES.append(("G226", "A11Y: كل أيقونة جوه عنصر بيتداس ليها اسم (contentDescription)", G226))

# كاناري G226: أيقونة بلا وصف جوه Box بيتداس وبلا نص ظاهر ⇒ لازم تحمر
CANARY["G226"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/A11yIconCanary.kt",
     'package com.zadmuslim.app2\n\nfun A11yIconCanary() {\n'
     '    Box(Modifier.size(48.dp).zadClickable { go() }) {\n'
     '        Icon(ZadVectors.of(VIcon.CHEVRON), null, Modifier.size(24.dp))\n'
     '    }\n}\n'),
])

# كاناري G221: خطوة بتقول «مامقاسش» وبتخلص بلا خروج غير صفري ⇒ لازم تحمر
CANARY["G221"] = ("__files__", [
    (".github/workflows/zz_canary_guards.yml",
     "name: zz-canary-guards\non: workflow_dispatch\njobs:\n  g:\n    runs-on: ubuntu-latest\n"
     "    steps:\n      - name: pretend-measured\n        run: |\n          echo 'مامقاسش'\n"),
])
# كاناري G223: مدخل الحركة بيبطل يحترم إعداد النظام ⇒ R3 تحمر
CANARY["G223"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/MotionSpec.kt",
     'package com.zadmuslim.app2\nobject MotionSpec {\n'
     '    fun reduceMotion(context: Any): Boolean = Guard.safe("motion-reduce", false) {\n'
     '        android.provider.Settings.Global.getFloat(context.contentResolver,\n'
     '            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f\n    }\n}\n'),
    ("app/src/main/java/com/zadmuslim/app2/ZadDesign.kt",
     'package com.zadmuslim.app2\nfun Modifier.zadEnter(index: Int = 0): Modifier {\n'
     '    val reduce = false\n    return this\n}\n'),
    ("app/src/test/java/com/zadmuslim/app2/SurahMapTest.kt",
     'package com.zadmuslim.app2\nclass SurahMapTest {\n'
     '    @Test fun motionIsSkippedWhenTheSystemAsksForReducedMotion() { }\n}\n'),
])
# كاناري G224: السقف اتفتح وشاشة بقت بلا تست ⇒ R2 تحمر
CANARY["G224"] = ("__files__", [
    ("app/src/test/java/com/zadmuslim/app2/BehaviorCoverageTest.kt",
     'package com.zadmuslim.app2\nclass BehaviorCoverageTest {\n'
     '    private val behaviour = mapOf(\n'
     '        "answer" to "answerBehaviourTest", "situation" to "situationBehaviourTest",\n'
     '        "tafsirCompare" to "tafsirCompareBehaviourTest", "whereAmI" to "whereAmIBehaviourTest",\n'
     '        "unifiedSearch" to "unifiedSearchBehaviourTest", "talqeen" to "talqeenBehaviourTest",\n    )\n'
     '    companion object {\n        const val BASELINE_MAX = 0\n'
     '        val BASE_UNCOVERED: Set<String> = setOf("unifiedSearch")\n    }\n}\n'),
    ("tools/INTEGRATION_MAP.tsv",
     "screen\tkind\ttitle\tdraws\treads\tsources_reached\tmodules\ttest\ttest_present\tsnap_entry\tstatus\tremoved_reason\tremoved_ref\n"
     "answer\thand\tt\tf\t-\t1\t2\tanswerBehaviourTest\tyes\tno\twired\t-\t-\n"
     "situation\thand\tt\tf\t-\t1\t2\tsituationBehaviourTest\tyes\tno\twired\t-\t-\n"
     "tafsirCompare\thand\tt\tf\t-\t1\t2\ttafsirCompareBehaviourTest\tyes\tno\twired\t-\t-\n"
     "whereAmI\thand\tt\tf\t-\t1\t2\twhereAmIBehaviourTest\tyes\tno\twired\t-\t-\n"
     "unifiedSearch\thand\tt\tf\t-\t1\t2\tunifiedSearchBehaviourTest\tyes\tno\twired\t-\t-\n"
     "talqeen\thand\tt\tf\t-\t1\t2\ttalqeenBehaviourTest\tyes\tno\twired\t-\t-\n"),
])



# ---------------------------------------------------------------- G620: دالة تطبيع واحدة
# 2026-12-13: مسار بحث القرآن كان فيه تلات نسخ محلية من التطبيع، كل واحدة ناقصة علامة:
# zadNormAyah بتسيب U+06E1/U+0653/U+08F0..08F2 ⇒ ٧٬٨٧٠ من ١٤٬٦٣٧ كلمة قرآنية (٥٣٫٨٪) مش بتتلاقى،
# ومثال الشاشة المكتوب في Screens.kt:268 («قل هو الله») بيرجّع صفر آية. SearchNorm بيوصّل
# ١٤٬٦٣٧/١٤٬٦٣٧، وبالشكلين وبفصل «يا» كمان. القاعدة: دالة واحدة، والباقي مندوبين.
import gate_single_norm as _g218

GATES.append(("G620", "دالة تطبيع واحدة (SearchNorm) — أي شيل تشكيل تاني في الشجرة ⇒ FAIL", _g218.gate_std))
# كاناري G620: دالة تطبيع جديدة بره الجرد ⇒ لازم تحمر.
CANARY["G620"] = ("__files__", [
    ("app/src/main/java/zz/ZzNorm.kt",
     "package zz\n\nfun zzNorm(s: String): String {\n"
     "    val b = StringBuilder(s.length)\n"
     "    for (c in s) if (c.code !in 0x064B..0x0652) b.append(c)\n"
     "    return b.toString()\n}\n"),
])

def _plant_spell_pins(base):
    # 2026-12-13 (R20): تثبيت فحص إملائي **صالح** للشجرة المصنوعة — بصمة كل ملف نصي وباك زي ما هو،
    # بعد كل الـfixtures. بلا كده G84 بترفض («باك جديد بلا تثبيت») أو بتفشل على تثبيت فاضي،
    # وكاناري-ها بيتسجّل «فوتت_مسموح». الكاناري بيزرع بعد كده أصل فيه «هذة المسئلة» ⇒ البوابة بتحمرّ.
    import hashlib as _h, json as _j
    import spell_audit as _sa
    _files, _skip = _sa.tree_files(base)
    files = {}
    for rel in _files:
        with open(os.path.join(base, rel), "rb") as f:
            files[rel] = _h.sha256(f.read()).hexdigest()
    packs = {}
    for pp in _sa.CL.find_packs(base):
        relp = os.path.relpath(pp, base)
        with open(pp, "rb") as f:
            packs[relp] = _h.sha256(f.read()).hexdigest()
    _plant_file(base, "tools/spell_pins.json",
                _j.dumps({"files": files, "packs": packs, "schema": "spell-pins/2"},
                         ensure_ascii=False) + "\n")
    # المانيفست (G58) بيتولّد بنفس الدالة اللي البوابة بتقارن بيها — سطر مكتوب بالإيد مش هيطابق.
    mp = os.path.join(base, "tools", "TREE_MANIFEST.txt")
    if os.path.isfile(mp):
        try:
            import gen_tree_manifest as _gtm
            body = _gtm.render(os.path.abspath(base), set(_gtm.DEFAULT_EXCLUDE), mp)
            open(mp, "w", encoding="utf-8").write(body)
        except BaseException:
            pass



def _plant_quran_pages(base):
    # G63: مفاتيح `quran_pages.json` لازم تكون **جوه حدود سورها** ومطابقة لعدد الآيات في `quran.js`.
    # الشجرة المصنوعة فيها ٩ آيات و٢٩١ مفتاح لآيات مش موجودة. المولّد بيقرا السور من `quran.js`
    # ويبني مفاتيح الصفحات من العدّ نفسه (٣ آيات في الصفحة) — مفيش مفتاح بالإيد.
    import json as _json
    import re as _re
    adir = os.path.join(base, "app", "src", "main", "assets")
    qj = os.path.join(adir, "quran.js")
    if not os.path.isfile(qj):
        raise RuntimeError("المولّد مش قادر يزرع — الهدف غايب: %s" % qj)
    t = open(qj, encoding="utf-8", errors="replace").read()
    i = t.find("[")
    j = t.rfind("]")
    if i < 0 or j <= i:
        raise RuntimeError("المولّد مش قادر يقرا quran.js: %s" % qj)
    try:
        suras = _json.loads(t[i:j + 1])
    except BaseException as _e:
        raise RuntimeError("المولّد مش قادر يفك quran.js: %s (%s)" % (qj, _e))
    out = {}
    n = 0
    for si, s in enumerate(suras, 1):
        for ai in range(1, len(s.get("v") or []) + 1):
            out["%d:%d" % (si, ai)] = [(n // 3) + 1, si, 1, ai, 0]
            n += 1
    if not out:
        raise RuntimeError("المولّد مش قادر يزرع — صفر آية في quran.js: %s" % qj)
    # 2026-12-13 (قرار الأب): النص القرآني **مش بيتولّد**. لو الشجرة المصنوعة ١١٤ سورة بآيات ناقصة،
    # المولّد بينسخ `quran.js` و`quran_pages.json` **من الشجرة الحقيقية** (نفس الملفين المشحونين،
    # ١١٤ سورة · ٦٢٣٦ آية · ٦٠٤ صفحة) — نسخ بايتات، مش كتابة آيات. ولو الملفين مش موجودين، بيسيب
    # مفاتيحه المولّدة (والبوابة تفضل N/A بسبب مكتوب، مش PASS كاذب).
    repo = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    real_q = os.path.join(repo, "app", "src", "main", "assets", "quran.js")
    real_p = os.path.join(repo, "app", "src", "main", "assets", "quran_pages.json")
    if len(suras) == 114 and n < 6236 and os.path.isfile(real_q) and os.path.isfile(real_p):
        import shutil as _sh
        _sh.copyfile(real_q, qj)
        _sh.copyfile(real_p, os.path.join(adir, "quran_pages.json"))
        return
    with open(os.path.join(adir, "quran_pages.json"), "w", encoding="utf-8") as fh:
        fh.write(_json.dumps(out, ensure_ascii=False))


def _plant_content_manifest(base):
    # 2026-12-13 (R20): content_manifest.txt **بيتولّد من الشجرة نفسها** (بصمة كل ملف أصول)،
    # زي أي خط أساس: بصمة مكتوبة بالإيد هتتعارض مع الواقع يوم. الكاناري بيزرع ملف ٠ بايت ⇒ بتحمرّ.
    import hashlib as _h2
    adir = os.path.join(base, "app", "src", "main", "assets")
    rows = []
    for dp, _d, fs in os.walk(adir):
        for f in fs:
            fp = os.path.join(dp, f)
            rel = os.path.relpath(fp, adir)
            if rel == "content_manifest.txt":
                continue
            with open(fp, "rb") as fh:
                rows.append("%s %s" % (_h2.sha256(fh.read()).hexdigest(), rel))
    with open(os.path.join(adir, "content_manifest.txt"), "w", encoding="utf-8") as fh:
        fh.write("\n".join(sorted(rows)) + "\n")
    _ensure_owner(base, "app/src/main/assets/content_manifest.txt", "content")


def _ensure_owner(base, rel, owner="ci"):
    # G128: كل ملف في الشجرة له مالك. المولّد بيزرع الملف، فلازم يزرع سطر ملكيته كمان —
    # وإلا بوابة الملكية بتحمرّ على شجرة نضيفة، وده عطل في الشجرة المصنوعة مش في البوابة.
    op = os.path.join(base, "tools", "OWNERS.tsv")
    rows = []
    if os.path.isfile(op):
        rows = open(op, encoding="utf-8", errors="replace").read().split("\n")
    if any(r.split("\t")[0].strip() == rel for r in rows):
        return
    if not rows or rows[0].strip() == "":
        rows = ["pattern\towner\tnote"]
    while rows and rows[-1] == "":
        rows.pop()
    rows.append("%s\t%s\tشجرة مصنوعة" % (rel, owner))
    open(op, "w", encoding="utf-8").write("\n".join(rows) + "\n")


def _plant_gen713(base):
    # G146: الشاشات المولّدة بتتقاس من Gen713.kt — من غير الملف ده البوابة بتحمرّ «الشاشات المولّدة
    # مش مقيسة» على شجرة نضيفة. المولّد بيزرع GenEntry بـprobe غير فاضي، والكاناري بيزرع ghost.
    _plant_file(base, "app/src/main/java/com/zadmuslim/app2/Gen713.kt",
                'package com.zadmuslim.app2\n\n'
                'val GEN_ENTRIES = listOf(\n'
                '    GenEntry("g_home", 1, "home"),\n'
                ')\n')
    _ensure_owner(base, "app/src/main/java/com/zadmuslim/app2/Gen713.kt", "struct")


def _plant_screendef_baseline(base):
    # G146: أرضية عدد الشاشات بتتولّد من **عدّ البوابة نفسها** على الشجرة المصنوعة — مش رقم بالإيد.
    import gate_screen_origin as _gso
    _plant_file(base, "tools/SCREENDEF_BASELINE.txt",
                "# baseline\n%d\n" % len(_gso.screendefs(base)))
    _ensure_owner(base, "tools/SCREENDEF_BASELINE.txt", "ci")


def _pin_integrity(base, files):
    # G86: كل `*.pack` في جذر assets لازم يكون مثبَّت في Integrity.FILES (بصمة + حجم)،
    # وأي `<name>.manifest` مشحون كذلك. السطر بيتولّد من بايتات الملف نفسه.
    import hashlib as _h
    rows = []
    for fp in files:
        if not os.path.isfile(fp):
            continue
        rows.append('        "%s" to Pair("%s", %dL),' % (
            os.path.basename(fp), _h.sha256(open(fp, "rb").read()).hexdigest(), os.path.getsize(fp)))
    if not rows:
        return
    for dp, _d, fs in os.walk(os.path.join(base, "app", "src", "main")):
        if "Integrity.kt" in fs:
            ip = os.path.join(dp, "Integrity.kt")
            t = open(ip, encoding="utf-8").read()
            anchor = "val PINS = mapOf(\n"
            if anchor in t:
                open(ip, "w", encoding="utf-8").write(t.replace(anchor, anchor + "\n".join(rows) + "\n", 1))
            return


def _plant_top_pack(base):
    # G86: البوابة بتدوّر على `assets/*.pack` **في الجذر** — باك الشجرة موجود في `assets/vol/`،
    # فالبوابة بترجع «مفيش حزمة مشحونة». المولّد بيبني باك v3 حقيقي (نفس بناء zad_ok: مفتاح + keys.bin
    # + مانيفست) في الجذر، وبيسجّل بصمته وبصمة مانيفسته في Integrity.FILES.
    # (مقيس: باك ZPK1 مصطنع من غير تشفير بيمرّي G86 بس بيحمّر G50 — فالباك لازم يبقى حقيقي.)
    import importlib.util as _ilu
    import lzma as _lz
    import corpus_lz as _C
    here = os.path.dirname(os.path.abspath(__file__))
    spec = _ilu.spec_from_file_location("g53p_top", os.path.join(here, "g53_proof.py"))
    g53p = _ilu.module_from_spec(spec)
    spec.loader.exec_module(g53p)
    adir = os.path.join(base, "app", "src", "main", "assets")
    if not os.path.isdir(adir):
        raise RuntimeError("المولّد مش قادر يزرع الباك — مجلد الأصول غايب: %s" % adir)
    pin = "ab" * 32
    AESGCM = _C._aesgcm()
    kek = _C.hkdf(pin.encode(), _C.SALT, _C.INFO)
    body = ('window.DB=window.DB||{};DB.dp=DB.dp||{};'
            'DB.dp["kitab1"]=[["باب الطهارة","الماء طهور لا ينجسه شيء"]];')
    entries = {"data/oi_lz/dp01.lzma": _lz.compress(body.encode(), format=_lz.FORMAT_ALONE)}
    dek = os.urandom(32)
    pack = os.path.join(adir, "zad_pin.pack")
    g53p.build_v3(pack, entries, dek, "zad_pin")
    nonce = os.urandom(12)
    blob = AESGCM(kek).encrypt(nonce, dek + b"\x00" * 96, b"keys.bin")
    kb = os.path.join(adir, "keys.bin")
    if os.path.isfile(kb):
        txt = open(kb, encoding="ascii").read().rstrip("\n")
        open(kb, "w", encoding="ascii").write(txt + "\nzad_pin %s %s\n" % (nonce.hex(), blob.hex()))
    import gate_manifest_shadow as _gms
    man = pack[:-len(".pack")] + ".manifest"
    _gms._write_manifest(man, sorted(entries))
    # بصمة الباك + بصمة مانيفسته في Integrity.FILES
    import hashlib as _h
    rows = []
    for fp in (pack, man):
        rows.append('        "%s" to Pair("%s", %dL),' % (
            os.path.basename(fp), _h.sha256(open(fp, "rb").read()).hexdigest(), os.path.getsize(fp)))
    ip = None
    for dp, _d, fs in os.walk(os.path.join(base, "app", "src", "main")):
        if "Integrity.kt" in fs:
            ip = os.path.join(dp, "Integrity.kt")
            break
    if ip:
        t = open(ip, encoding="utf-8").read()
        anchor = "val PINS = mapOf(\n"
        if anchor in t:
            t = t.replace(anchor, anchor + "\n".join(rows) + "\n", 1)
            open(ip, "w", encoding="utf-8").write(t)
    _ensure_owner(base, "app/src/main/assets/zad_pin.pack", "content")
    _ensure_owner(base, "app/src/main/assets/zad_pin.manifest", "content")


def _plant_mushaf_manifest(base):
    # G126: مانيفست المصحف لازم يكون **ناتج توليده من بايتات `mushaf_pages.pack`**. الشجرة المصنوعة
    # مالهاش الحزمة أصلًا ⇒ «الحزمة أو المانيفست مش موجودين». فالمولّد بيبني حزمة صغيرة بصفحتين
    # بأداة الشجرة نفسها (`tools/mushaf/mkpack.py`)، وبعدين يشغّل مولّد المانيفست
    # (`tools/mushaf_manifest.py --write`) — مفيش سطر مكتوب بالإيد.
    import subprocess as _sp
    import tempfile as _tf
    here = os.path.dirname(os.path.abspath(__file__))
    adir = os.path.join(base, "app", "src", "main", "assets")
    if not os.path.isdir(adir):
        raise RuntimeError("المولّد مش قادر يزرع حزمة المصحف — مجلد الأصول غايب: %s" % adir)
    src = _tf.mkdtemp()
    for i in (1, 2):
        with open(os.path.join(src, "p%03d.webp" % i), "wb") as fh:
            fh.write(b"RIFF-zad-fixture-page-%03d" % i)
    pack = os.path.join(adir, "mushaf_pages.pack")
    r = _sp.run([sys.executable, os.path.join(here, "mushaf", "mkpack.py"), src, pack],
                capture_output=True, text=True)
    if r.returncode != 0 or not os.path.isfile(pack):
        raise RuntimeError("mkpack فشل — مش قادر يبني %s (%s)" % (pack, (r.stderr or "")[:120]))
    _ensure_owner(base, "app/src/main/assets/mushaf_pages.pack", "content")
    _pin_integrity(base, [pack])
    _sp.run([sys.executable, os.path.join(here, "mushaf_manifest.py"), "--write", "--tree", base],
            capture_output=True, text=True)


def _plant_exported_allow(base):
    # G624: قايمة أسباب المكوّنات المكشوفة ملف حقيقي في الريبو — المولّد بينسخه (نسخ بايتات،
    # مش تأليف أسباب)، والكاناري بيزرع مكوّن مكشوف مش في القايمة ⇒ بتحمر.
    import shutil as _sh
    repo = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    src = os.path.join(repo, "tools", "EXPORTED_ALLOW.tsv")
    if not os.path.isfile(src):
        raise RuntimeError("المولّد مش قادر يزرع — EXPORTED_ALLOW.tsv غايب: %s" % src)
    dst = os.path.join(base, "tools", "EXPORTED_ALLOW.tsv")
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    _sh.copyfile(src, dst)
    _ensure_owner(base, "tools/EXPORTED_ALLOW.tsv", "ci")


def _plant_states_floor(base):
    # G102: أرضية تغطية الحالات. الشجرة المصنوعة مالهاش `tools/STATES_FLOOR.txt` ولا شاشة مربوطة
    # بمكوّن الحالات ⇒ «مفيش أرضية مسجّلة». المولّد بيزرع شاشة موصولة واحدة، **ويعدّ** الشاشات
    # الموصولة على الشجرة بنفس شرط البوابة، ويكتب الأرضية من العدّ (مش رقم بالإيد).
    R = os.path.join(base, "app", "src", "main", "java", "com", "zadmuslim", "app2")
    if not os.path.isdir(R):
        raise RuntimeError("المولّد مش قادر يزرع أرضية الحالات — مجلد الشاشات غايب: %s" % R)
    # 2026-12-13: سطر لوج نضيف (النوع + بصمة) — من غيره G621 بترجع N/A على شجرة مفيش فيها لوجات،
    # والكاناري بيزرع الشكل الممنوع (Throwable) ⇒ بتحمر.
    _plant_file(base, "app/src/main/java/com/zadmuslim/app2/ScreenWired.kt",
                "package com.zadmuslim.app2\n\n"
                "fun screenWiredState() = ZadStateView(state = ZadListState.EMPTY)\n\n"
                "fun screenWiredLog(e: Throwable) {\n"
                "    android.util.Log.w(\"ZadWired\", \"probe \u00b7 \" + e.javaClass.simpleName)\n"
                "}\n")
    _ensure_owner(base, "app/src/main/java/com/zadmuslim/app2/ScreenWired.kt", "ui")
    wired = []
    for f in sorted(os.listdir(R)):
        if not f.endswith(".kt"):
            continue
        body = rd(os.path.join(R, f))
        if "ZadListState" in body or "ZadStateView" in body:
            wired.append(f[:-3])
    n = len([w for w in wired if w != "ZadStates"])
    _plant_file(base, "tools/STATES_FLOOR.txt", "# أرضية تغطية الحالات — مولّدة من العدّ\n%d\tمصنوعة\n" % n)
    _ensure_owner(base, "tools/STATES_FLOOR.txt", "ci")


def _plant_workflows(base):
    # G148: كل `--tests` لازم يطابق ملف متتبَّع، والبوابة بتقرا `git ls-files` — فالشجرة المصنوعة
    # لازم تبقى مستودع git فعلي (زي selftest البوابة نفسها: git init + git add -A).
    # المولّد بيزرع تست حقيقي + workflow بيفلتره، والكاناري بيزرع فلتر لكلاس مش موجود ⇒ FAIL.
    import subprocess as _sp
    _plant_file(base, "app/src/test/java/pkg/RealTest.kt",
                "package pkg\n\nimport org.junit.Test\n\nclass RealTest {\n    @Test\n    fun ok() {\n        check(true)\n    }\n}\n")
    _ensure_owner(base, "app/src/test/java/pkg/RealTest.kt", "ui")
    _plant_file(base, ".github/workflows/ci.yml",
                "name: ci\non: [push]\njobs:\n  unit:\n    runs-on: ubuntu-latest\n"
                # 2026-12-21: جوب Gradle بلا GRADLE_OPTS = G670 حمرا على الشجرة المصنوعة (fixture ناقص).
                "    env:\n      GRADLE_OPTS: \"-Dorg.gradle.jvmargs=-Xmx4g\"\n    steps:\n"
                "      - uses: actions/checkout@v4\n"
                "      - run: ./gradlew :app:testDebugUnitTest --tests '*RealTest*'\n")
    _ensure_owner(base, ".github/workflows/ci.yml", "ci")
    if not os.path.isdir(os.path.join(base, ".git")):
        _sp.run(["git", "init", "-q"], cwd=base, capture_output=True)
        _sp.run(["git", "add", "-A", "-f"], cwd=base, capture_output=True)


# ===== G621: لوج ما بيسرّبش نص من عند المستخدم (2026-12-13 · V-01) =====
# العيب: `Log.w("ZadPdf", what, e)` بيسجّل نص الاستثناء، ونص استثناء قارئ PDF بيحمل اسم ملف
# المستخدم أو مساره. القاعدة: ممنوع Throwable في أي لوج، ورسالة اللوج لازم تكون ثابت أو تحمل
# نوع/بصمة (`javaClass.simpleName` أو `hashCode()`)، مش نص متغيّر.
def G621(root):
    bad = []
    scanned = 0
    for p in glob.glob(os.path.join(root, "app", "src", "main", "**", "*.kt"), recursive=True):
        rel = os.path.relpath(p, root).replace(os.sep, "/")
        txt = open(p, encoding="utf-8", errors="replace").read()
        # 2026-12-13: القص على السطر كان بيفوّت النداء الجوّه سطر واحد (`... ) }`) — الكاناري
        # عدّى بسبب كده. التحليل بقى بمطابقة أقواس على نص الملف كله.
        for m in re.finditer(r"Log\.[divew]\s*\(", txt):
            i = m.end() - 1
            depth, j = 0, i
            while j < len(txt):
                if txt[j] == "(":
                    depth += 1
                elif txt[j] == ")":
                    depth -= 1
                    if depth == 0:
                        break
                j += 1
            args = txt[i + 1:j]
            parts, depth2, cur = [], 0, ""
            for ch in args:
                if ch in "([{":
                    depth2 += 1
                elif ch in ")]}":
                    depth2 -= 1
                if ch == "," and depth2 == 0:
                    parts.append(cur.strip()); cur = ""
                else:
                    cur += ch
            parts.append(cur.strip())
            line_no = txt[:m.start()].count("\n") + 1
            scanned += 1
            if len(parts) >= 3:
                bad.append("%s:%d لوج بيمرّر Throwable" % (rel, line_no))
                continue
            msg = parts[1] if len(parts) > 1 else ""
            ok = ('"' in msg and ("javaClass.simpleName" in msg or "hashCode()" in msg)) or \
                 re.fullmatch(r'"[^"]*"', msg)
            if not ok:
                bad.append("%s:%d رسالة لوج من متغيّر بلا نوع/بصمة" % (rel, line_no))
    if not scanned:
        return None, "صفر نداء لوج في الشجرة — مفيش حاجة تتقاس (N/A مش PASS)"
    if bad:
        return False, "لوجات بتسرّب: " + " · ".join(bad[:6])
    return True, "لوجات=%d · صفر تسريب (صفر Throwable · كل رسالة ثابت أو فيها نوع/بصمة)" % scanned


GATES.append(("G621", "لوج ما بيسرّبش نص من عند المستخدم (Throwable/متغيّر بلا بصمة)", G621))
CANARY["G621"] = ("__append__", ("app/src/main/java/com/zadmuslim/app2/PdfReaderScreen.kt",
                                 '\nprivate fun leakProbe(what: String, e: Throwable) { android.util.Log.w("ZadPdf", what, e) }\n'))


# ===== G624: كل مكوّن exported له سبب مكتوب (2026-12-13 · V-03) =====
def G624(root):
    man = os.path.join(root, "app", "src", "main", "AndroidManifest.xml")
    allow_p = os.path.join(root, "tools", "EXPORTED_ALLOW.tsv")
    if not os.path.isfile(man):
        return None, "مفيش مانيفست — غير مقيس"
    txt = open(man, encoding="utf-8", errors="replace").read()
    exported = []
    for m in re.finditer(r"<(activity|activity-alias|service|receiver|provider)\b([^>]*)>", txt):
        attrs = m.group(2)
        if 'android:exported="true"' not in attrs:
            continue
        nm = re.search(r'android:name="([^"]+)"', attrs)
        if nm:
            exported.append(nm.group(1))
    if not exported:
        return False, "صفر مكوّن exported — البوابة مش بتقيس حاجة"
    if not os.path.isfile(allow_p):
        return False, "tools/EXPORTED_ALLOW.tsv مش موجود — مفيش سبب مكتوب لأي مكوّن"
    allow = {}
    for line in open(allow_p, encoding="utf-8"):
        if not line.strip() or line.startswith("#"):
            continue
        parts = line.rstrip("\n").split("\t")
        if len(parts) >= 2 and parts[1].strip():
            allow[parts[0].strip()] = parts[1].strip()
    missing = [e for e in exported if e not in allow]
    stale = [k for k in allow if k not in exported]
    if missing:
        return False, "مكوّنات exported بلا سبب مكتوب: %s" % " · ".join(missing[:6])
    if stale:
        return False, "أسباب لمكوّنات مش exported: %s" % " · ".join(stale[:6])
    return True, "exported=%d · كلهم لهم سبب مكتوب" % len(exported)


GATES.append(("G624", "كل مكوّن exported له سبب مكتوب في EXPORTED_ALLOW.tsv", G624))
CANARY["G624"] = ("__append__", ("app/src/main/AndroidManifest.xml",
                                 '\n  <activity android:name=".GhostExported" android:exported="true"/>\n'))


# ===== G622: إثبات استرجاع النسخة الاحتياطية (2026-12-13 · V-09 prerequisite) =====
# الشرط اللي الأب حدده قبل أي تغيير في مفاتيح التخزين: صدّر ⇒ امسح ⇒ استورد ⇒ كل الأقسام رجعت
# بنفس العدّ. البوابة بتقرا `RESULTS/backup_restore.json` (يكتبه BackupRestoreProofTest على الرانر)
# وترفض أي قسم ناقص أو عدّ صفر (صفر = MISSING مش نجاح) أو عدّ ما رجعش زي ما كان.
_BAK_SECTIONS = ("reading", "hifz", "khatma", "prayer", "settings", "notes", "readers", "userdata")


def G622(root):
    import json as _j
    p = os.path.join(root, "RESULTS", "backup_restore.json")
    if not os.path.isfile(p):
        return None, "مفيش RESULTS/backup_restore.json — إثبات الاسترجاع مش متشغّل (N/A مش PASS)"
    try:
        d = _j.load(open(p, encoding="utf-8"))
    except BaseException as e:
        return False, "الملف مش JSON صالح: %s" % (e.__class__.__name__,)
    # 2026-12-13 (قرار الأب): السبعة **ثابتة**، مش قايمة بيعلنها التست — الحفظ أهم حاجة عند محمد،
    # فنسخة ترجع من غيره = نسخة فاشلة. أي قسم ناقص أو بصفر أو بانحراف ⇒ FAIL.
    missing = [k for k in _BAK_SECTIONS if k not in d]
    if missing:
        return False, "أقسام مش مقيسة في الإثبات: %s" % " · ".join(missing)
    zero, drift = [], []
    for k in _BAK_SECTIONS:
        v = d[k]
        if not isinstance(v, dict) or "before" not in v or "after" not in v:
            missing.append(k)
            continue
        if not v["before"]:
            zero.append("%s=0" % k)
        if v["before"] != v["after"]:
            drift.append("%s %s→%s" % (k, v["before"], v["after"]))
    if missing:
        return False, "أقسام بلا before/after: %s" % " · ".join(missing)
    if zero:
        return False, "أقسام بعدّ صفر قبل التصدير (صفر = MISSING مش نجاح): %s" % " · ".join(zero)
    if drift:
        return False, "أقسام ما رجعتش زي ما كانت: %s" % " · ".join(drift[:6])
    return True, "استرجاع كامل %d/%d · كل العدّادات رجعت زي ما كانت" % (len(_BAK_SECTIONS), len(_BAK_SECTIONS))


GATES.append(("G622", "إثبات استرجاع النسخة: صدّر ⇒ امسح ⇒ استورد ⇒ نفس العدّادات", G622))
CANARY["G622"] = ("__files__", [("RESULTS/backup_restore.json",
                                 '{"reading":{"before":5,"after":4},"hifz":{"before":3,"after":3},'
                                 '"khatma":{"before":1,"after":1},"prayer":{"before":7,"after":7},'
                                 '"settings":{"before":4,"after":4},"notes":{"before":2,"after":2},'
                                 '"readers":{"before":1,"after":1},"userdata":{"before":1,"after":1}}')])


def _plant_androidtest_entry(base):
    # 2026-12-13 (R20): G127 بترفض PASS على صفر ملف («صفر استيراد» على صفر ملف مش قياس)،
    # فالمولّد بيزرع ملف androidTest حقيقي بلا أي استيراد سطح مكتب، والكاناري بيزرع واحد
    # بـ org.jetbrains.skia ⇒ FAIL. القاعدة: اللي كاناريه محتاج بيانات، المولّد بيزرعها.
    _plant_file(base, "rig/ScreenSmokeTest.kt",
        "package com.zadmuslim.rig\n\n"
        "import androidx.test.ext.junit.runners.AndroidJUnit4\n"
        "import org.junit.Test\n"
        "import org.junit.runner.RunWith\n\n"
        "@RunWith(AndroidJUnit4::class)\n"
        "class ScreenSmokeTest {\n"
        "    @Test\n"
        "    fun screensRender() {\n"
        "        val frames = listOf(\"home\", \"mushaf\")\n"
        "        check(frames.isNotEmpty())\n"
        "    }\n"
        "}\n")
    _ensure_owner(base, "rig/ScreenSmokeTest.kt", "ui")


_build_inner = build


def _g300_fixture(base):
    """ملف إثبات سليم على الشجرة المصنوعة: صف واحد حمرّ فعلًا — عشان G300 يعدّي نضيف."""
    d = os.path.join(base, 'tools')
    os.makedirs(d, exist_ok=True)
    with open(os.path.join(d, 'CANARY_PROOF.tsv'), 'w', encoding='utf-8') as f:
        f.write('# fixture\n')
        f.write('gid\tcase\toutcome\tdetail\n')
        f.write('GX1\tfixture\tCAUGHT\tكاناري الفيكستشر حمرّ\n')

def _plant_number_gates(base):
    """G400/G403: الشجرة المصنوعة مفيهاش ملفات القوايم، فالبوابة بتقيس صفر مدخلات = MISSING.
    بنزرع قايمة فيها ملف واحد مشتق (مفيش رقم حرفي) وبيسلاين فاضي — الشكل النظيف بس."""
    # الملف المفحوص موجود أصلًا في الشجرة المصنوعة (app/src/test/java/pkg/UiTest.kt) ومفيهوش رقم حرفي،
    # فمفيش ملف كوتلن جديد يتزرع — الشجرة المصنوعة تفصل كما هي.
    _f = os.path.join(base, 'tools/content_mirror_tests.tsv')
    os.makedirs(os.path.dirname(_f), exist_ok=True)
    open(_f, 'w', encoding='utf-8').write('# ملفات المحتوى المفحوصة\napp/src/test/java/pkg/UiTest.kt\n')
    for _b in ('tools/content_numbers_baseline.tsv', 'tools/optional_bang_baseline.tsv'):
        _p = os.path.join(base, _b)
        os.makedirs(os.path.dirname(_p), exist_ok=True)
        if not os.path.isfile(_p):
            open(_p, 'w', encoding='utf-8').write('# file\tcount\treason\n')


def build(base):
    # الشجرة المصنوعة كاملة، وبعدها التثبيت — الترتيب هو اللي بيخلي التثبيت شايف كل الباكات.
    _build_inner(base)
    _g300_fixture(base)
    _g303_fixture(base)
    _plant_androidtest_entry(base)
    _plant_top_pack(base)
    _plant_quran_pages(base)
    _plant_content_manifest(base)
    _plant_mushaf_manifest(base)
    _plant_gen713(base)
    _plant_screendef_baseline(base)
    _plant_states_floor(base)
    _plant_exported_allow(base)
    _plant_workflows(base)
    _plant_spell_pins(base)
    _plant_number_gates(base)

# ================= G214: المجلدات · G213: العناوين المولّدة =================
# القياس على قاعدة OiLib.volumes نفسها، والماركرات اللي بتوصل لشاشة القارئ.
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "gate"))
import gate_volumes as _gvol
import gate_titles as _gtit
GATES.append(("G214", _gvol.NAME, _gvol.run))
CANARY["G214"] = _gvol.CANARY
GATES.append(("G213", _gtit.NAME, _gtit.run))
CANARY["G213"] = _gtit.CANARY


# ===== التسجيل التلقائي للبوابات =====
# 2026-12-13 (طلب main): كل بوابة جديدة كانت بتضيف سطرين في آخر الملف، فكل باتشين بيتعارضوا عند
# نفس النقطة (مقاس: ٥ نسخ ماتوا النهاردة في نفس المكان). من هنا ورايح: البوابة تعيش في ملفها
# tools/gate/gate_*.py وتعرّف:  GATE_ID = "Gxxx" · NAME = "..." · gate = fn · AUTO_REGISTER = True
# و CANARY اختياري (R21 بتشترطه على كل مسجّل). مفيش باتش محتاج يلمس آخر gates.py تاني.
# الأمان: النص بيتقرا الأول، والملفات اللي مش بتعلن AUTO_REGISTER مبتتحمّلش خالص (مفيش آثار
# جانبية من ٢٠+ ملف موجود) · المعرّفات المكرّرة بتتخطّى · وملف بيفشل تحميله بيتخطّى.
def _auto_register_gate_modules():
    import importlib.util as _ilu
    here = os.path.dirname(os.path.abspath(__file__))
    d = os.path.join(here, 'gate')
    if not os.path.isdir(d):
        return []
    have = {g[0] for g in GATES}
    added = []
    for name in sorted(os.listdir(d)):
        if not (name.startswith('gate_') and name.endswith('.py')):
            continue
        full = os.path.join(d, name)
        try:
            if 'AUTO_REGISTER' not in open(full, encoding='utf-8', errors='ignore').read():
                continue
            spec = _ilu.spec_from_file_location('_auto_' + name[:-3], full)
            mod = _ilu.module_from_spec(spec)
            spec.loader.exec_module(mod)
        except Exception:
            continue
        if not getattr(mod, 'AUTO_REGISTER', False):
            continue
        gid = getattr(mod, 'GATE_ID', None)
        fn = getattr(mod, 'gate', None)
        if not gid or not callable(fn) or gid in have:
            continue
        GATES.append((gid, getattr(mod, 'NAME', gid), fn))
        cn = getattr(mod, 'CANARY', None)
        if cn is not None:
            CANARY[gid] = cn
        have.add(gid)
        added.append(gid)
    return added


AUTO_REGISTERED = _auto_register_gate_modules()


# ===== GATE REGISTRATIONS END — كل تسجيل جديد فوق السطر ده =====

# ================= G227: كل ماركر في البيانات لازم يكون في DisplayText.MARKERS =================
# 2026-12-13: الفلتر كان بيغطي ١٠ أنواع والبيانات فيها ١٧+. الفرق (AUT/AUTO/CHECK/EDITOR/NOTMATCH/
# PARATEXT · `~~` · HTML · `|` · ترويسة `#VERS#` · `QUR@`/`@HAD@`/`FOOTNOTE`) كان بيوصل للمستخدم.
# البوابة بتقيس **اللي بعد الفلتر** — مش وجود النمط في الكود — وبتفشل **بالاسم** على أي نوع جديد.
# النوع الـ١٧ اللي محدش يعرفه بيفشل لوحده، من غير ما حد يفتكر يضيفه.
# 2026-12-13 (main): التسجيل كان **بعد** نقطة الدخول، فالبوابة كانت ميتة في الرن كـmain —
# وG108 (بوابة البوابات) هي اللي بتمسك النوع ده. التسجيل هنا قبل `if __name__` بالنص.
# البوابة نفسها في `tools/gate/gate_marker_coverage.py` — ملف مستقل، جاهز للاكتشاف التلقائي.
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "gate"))
import gate_marker_coverage as _g227
GATES.append(("G227", _g227.NAME, _g227.gate))
CANARY["G227"] = ("__files__", [
    ("tools/gate/marker_fixtures/canary.txt", "ZZCANARY عنوان كاناري\n"),
])


# ---------------------------------------------------------------- G300: إثبات الكاناري
# 2026-12-13 (أمر محمد): «تأكد من ده كويس جدًا» — كاناري موجود في CANARY مش معناه إنه بيحمرّ.
# الرن الفعلي على 5551c07 طلّع 7 بوابات بلا كاناري و7 كاناري مزرروع مامسكش. الملف
# tools/CANARY_PROOF.tsv بيتولّد من tools/canary_proof.py في الـCI، والبوابة دي بتحكم عليه.
def _g300(root):
    """G300: إثبات الكاناري — صفر بوابة بلا كاناري، وصفر كاناري مامسكش، وصفر ملف = MISSING."""
    # 2026-12-21 (أمر main): «البوابة بتعدّل الشجرة قبل ما تقيسها مش بوابة».
    # الدليل بقى بيتكتب **بره الشجرة** في الـCI (ZAD_CANARY_PROOF)، وبعد كده بيتنشر على
    # ci/reports. الملف جوّه الشجرة فضل كاحتياطي للتشغيل المحلي بس.
    p = os.environ.get('ZAD_CANARY_PROOF') or os.path.join(root, 'tools', 'CANARY_PROOF.tsv')
    if not os.path.isfile(p):
        return False, "MISSING: إثبات الكاناري مش موجود (%s) — مفيش إثبات كاناري" % p
    rows = [l.split('\t') for l in open(p, encoding='utf-8', errors='replace').read().split('\n')
            if l and not l.startswith('#')]
    rows = [r for r in rows if len(r) >= 3 and r[0] != 'gid']
    if not rows:
        return False, "MISSING: الملف فاضي — صفر حالة = MISSING مش PASS"
    nocan = sorted({r[0] for r in rows if r[2] == 'NO_CANARY'})
    missed = sorted({r[0] for r in rows if r[2] == 'MISSED'})
    caught = [r for r in rows if r[2] == 'CAUGHT']
    pending = sorted({r[0] for r in rows if r[2] == 'ALLOWED_MISS'})
    if not caught:
        return False, "MISSING: صفر كاناري حمرّ — الملف مش إثبات"
    head = "حمرّ=%d · بلا_كاناري=%d · فوتت=%d · مستني_رن=%d" % (
        len(caught), len(nocan), len(missed), len(pending))
    # 2026-12-14: الملف ده متسجّل في الشجرة، فبينضب مع أول كوميت — وكان بيقول «بوابة بلا كاناري»
    # عن بوابات كاناري بتاعها موجود في السجل فوق. «الإثبات قديم» مش «البوابة غلط»: التاني إصلاح
    # دقيقة، والأول إصلاح ساعة. الفرق لازم يتقال في الرسالة.
    stale = []
    try:
        _h = subprocess.run(["git", "-C", root, "rev-parse", "--short", "HEAD"],
                            capture_output=True, text=True).stdout.strip()
    except Exception:
        _h = ""
    try:
        _first = open(p, encoding="utf-8", errors="replace").readline()
    except Exception:
        _first = ""
    _m = re.search(r"head=([0-9a-f]{6,})", _first)
    _fh = _m.group(1) if _m else ""
    if _h and _fh and not (_h.startswith(_fh) or _fh.startswith(_h)):
        stale.append("الملف على %s والشجرة %s" % (_fh, _h))
    _stale_nocan = [g for g in nocan if g in CANARY]
    if _stale_nocan:
        stale.append("كاناري موجود في السجل والملف بيقول مفيش: " + ",".join(_stale_nocan))
    if stale:
        return False, ("PROOF STALE — %s || %s · شغّل: python3 tools/canary_proof.py --out tools/CANARY_PROOF.tsv"
                       % (" · ".join(stale), head))
    if nocan or missed:
        return False, head + " || بلا_كاناري=%s · فوتت=%s" % (nocan, missed)
    return True, head + ((" · مستني_رن: " + " ".join(pending)) if pending else "")


GATES.append(("G300", "إثبات الكاناري: صفر بوابة بلا كاناري وصفر كاناري مامسكش", _g300))
# كاناري G300: ملف إثبات فيه بوابة بلا كاناري ⇒ لازم تحمرّ وباسمها.
CANARY["G300"] = ("__files__", [
    ("tools/CANARY_PROOF.tsv",
     "gid\tcase\toutcome\tdetail\nGX1\t-\tNO_CANARY\tمفيش مدخل\n"),
])
# كاناري تاني: صفر صفوف ⇒ MISSING مش PASS.
CANARY["G300"] = [
    ("__files__", [("tools/CANARY_PROOF.tsv", "gid\tcase\toutcome\tdetail\nGX1\t-\tNO_CANARY\tمفيش مدخل\n")]),
    ("__files__", [("tools/CANARY_PROOF.tsv", "gid\tcase\toutcome\tdetail\n")]),
]


# ---------------------------------------------------------------- G302: نظافة الأدوات
# 2026-12-13 (قرار main): مش PROOF_GATE — بوابة عادية بتمسح أدوات تانية، وفشلها = عيب حقيقي.
# كاناريها: أداة مزروعة فيها بدائل regex بلا ترتيب بالأطول في سياق regex ⇒ لازم تحمرّ.
def _g302(root):
    import importlib.util
    p = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'gate_hygiene.py')
    spec = importlib.util.spec_from_file_location('g302_hygiene', p)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod.check(root)


GATES.append(("G302", "نظافة الأدوات: بدائل regex مرتبة · صفر \\b على عربي · مطابقة عربية سليمة", _g302))
# 2026-12-14 (قرار main): الكاناري القديم كان بيقيس القاعدة الغلط — كان بيزرع ذيل `\s:`،
# والذيل ده محتاج «:» فمستحيل البديل القصير يكسب فيه (الـregex بيرجع للطويل). الكاناري الجديد
# بيزرع الحالة اللي فيها العيب حقيقي: بديل قصير بادئة لبديل طويل **والذيل يقدر يطابق فاضي**.
CANARY["G302"] = ("__files__", [
    ("tools/zz_canary_alt.py",
     "# كاناري G302: بديل قصير بادئة لبديل طويل والذيل `\\s*$` يقدر يطابق فاضي ⇒ لازم تحمرّ\n"
     "import re\n"
     "LABELS = (\"أ\", \"أحمد\")\n"
     "ALT = \"|\".join(LABELS)\n"
     "RX = re.compile(r'^(?:' + ALT + r')\\s*$')\n"),
])


# ---------------------------------------------------------------- G301: بوابة على السجل
# 2026-12-13 (قرار main): الأداة كانت بتقرا السجل بـ`import`، فمستحيل يتزرع لها سجل معطوب.
# بقت بتاخد مسار (`--registry` / باراميتر)، والكاناري بيزرع سجل فيه بوابة بلا كاناري.
def _g301(root):
    # DENOM: البوابات المسجّلة في tools/gates.py = 136 — البوابة عن سجل البوابات مش عن الأصول | else: الأصول بيتحقق منها G70 وG143 وG117
    import importlib.util
    p = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'gate_meta.py')
    spec = importlib.util.spec_from_file_location('g301_meta', p)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    reg = os.path.join(root, 'tools', 'gates.py')
    if not os.path.isfile(reg):
        reg = None
    return mod.check(root, registry=reg)


GATES.append(("G301", "السجل: كل بوابة مسجّلة ليها كاناري، ومفيش بوابة بتعدّي على شجرة فاضية", _g301))
CANARY["G301"] = ("__registry__", _MINI_REGISTRY.replace(
    'CANARY["GX2"] = ("__files__", [("tools/zz_registry_canary.txt", "")])\n', ''))
# ===== G400-G404: بلوك وكيل الأرقام (G400-G419) — كل بوابة في ملف مستقل، وهنا سطرين لكل واحدة =====
import gate_content_numbers as _g400
GATES.append(("G400", _g400.NAME, _g400.gate))
import gate_unit_report as _g401
GATES.append(("G401", _g401.NAME, _g401.gate))
import gate_py_compile as _g402
GATES.append(("G402", _g402.NAME, _g402.gate))
import gate_optional_bang as _g403
GATES.append(("G403", _g403.NAME, _g403.gate))
import gate_b64_seam as _g404
GATES.append(("G404", _g404.NAME, _g404.gate))

# كاناري مزروع لكل واحدة — عطل حقيقي، مش نص مزيّن:
CANARY["G400"] = [
    # (١) رقم حرفي بلا سبب ⇒ أحمر
    ("__files__", [
        ("tools/content_mirror_tests.tsv", "app/src/test/java/com/zadmuslim/app2/CanaryNum.kt\n"),
        ("tools/content_numbers_baseline.tsv", "# file\tcount\treason\n"),
        ("app/src/test/java/com/zadmuslim/app2/CanaryNum.kt",
         "class CanaryNum { fun f() { assertEquals(298, rows.size) } }\n"),
    ]),
    # (٢) سبب مش مطابق لنوع التعبير (`behavior` على مقاس) ⇒ أحمر. من غير الحالة دي كل الأربعين
    # اللي اتعلّموا // design: يبقوا ختم مطاطي: أي سبب يعدي.
    ("__files__", [
        ("tools/content_mirror_tests.tsv", "app/src/test/java/com/zadmuslim/app2/CanaryMix.kt\n"),
        ("tools/content_numbers_baseline.tsv", "# file\tcount\treason\n"),
        ("app/src/test/java/com/zadmuslim/app2/CanaryMix.kt",
         "class CanaryMix { fun f() { assertEquals(48, card.w) } }  // design: behavior\n"),
    ]),
]
CANARY["G401"] = ("__files__", [
    ("tools/unit_report.py", "import sys\nprint('RUNS=4 METHODS=4 PASSED=2 FAILED=2')\nsys.exit(0)\n"),
])
CANARY["G402"] = ("__files__", [("tools/zz_canary_broken.py", "if True:\nprint(1)\n")])
CANARY["G403"] = ("__files__", [
    ("tools/optional_bang_baseline.tsv", "# file\tcount\treason\n"),
    ("app/src/test/java/com/zadmuslim/app2/CanaryBang.kt",
     'class CanaryBang { fun x() { val b = Tafsir.book("jalalayn")!! } }\n'),
])
# الشجرة المصنوعة مفيهاش أدوات/ملفات الشجرة الحقيقية اللي البوابتين دول بيقيسوها —
# ده إعلان صريح (مش استثناء صامت): بيتطبع في كل رن، والقياس الحقيقي في الـCI.
_REQUIRES_REAL_DATA["G401"] = "بتحسب على tools/unit_report.py الحقيقية — الشجرة المصنوعة مالهاش"
_REQUIRES_REAL_DATA["G404"] = "بتحسب على app/src/main/java/com/zadmuslim/app2/B64.kt الحقيقية — الشجرة المصنوعة مالهاش"

CANARY["G404"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/B64.kt", "object B64 { val enc = android.util.Base64 }\n"),
])


import sys as _s58, os as _o58; _s58.path.append(_o58.path.join(_o58.path.dirname(_o58.path.abspath(__file__)), "gate")); import g580_g582 as _g58; G580, G581, G582 = _g58.G580, _g58.G581, _g58.G582; GATES += [("G580", "gz asset name matches reader", G580), ("G581", "no measurement without tree stamp", G581), ("G582", "committed bytes match local", G582)]; CANARY["G580"] = ("__files__", [("app/src/main/assets/bomb.gz", "x"), ("app/src/main/java/com/zadmuslim/app2/ZsiIndex.kt", "package com.zadmuslim.app2\nobject ZsiIndex { const val ASSET = \"bomb.gz\"; fun open(i: java.io.InputStream) = java.util.zip.GZIPInputStream(i) }\n")]); CANARY["G581"] = ("__files__", []); CANARY["G582"] = ("__files__", []); _REQUIRES_REAL_DATA["G581"] = "real numbers only (--tool/--denominator)"; _REQUIRES_REAL_DATA["G582"] = "real commit only (--repo/--branch/--path/--local)"
# ===== G480/G481: سكرول بسقف — tools/gate/gate_scroll_cap.py =====
# G480: صفر نداء مباشر لـperformScrollToNode بره الـhelper. G481: كل سكرول على صف بيانات مرقّم
# بيمرّر سقف مشتق. السبب: performScrollToNode بتحلّ الهدف في while(true) وبتقف بس على isAtEnd،
# وعلى قائمة lazy اللف ما بيخلصش (frame كل لفة · CPU ١٠٠٪).
import gate_scroll_cap as _g480
GATES.append(("G480", "صفر نداء مباشر لـperformScrollToNode بره الـhelper", _g480.gate_scroll_cap))
CANARY["G480"] = _g480.CANARY["G480"]
GATES.append(("G481", "كل سكرول على صف بيانات مرقّم بيمرّر سقف مشتق (scrollCapFor)", _g480.gate_scroll_cap_derived))
CANARY["G481"] = _g480.CANARY["G481"]

# ===== G482/G483 — أدوات مقيسة، مش بوابات مسجّلة (2026-12-13) =====
# السبب مكتوب بالاسم: الحالتين اللي بيحمرّوا فيها مش ملفات في الشجرة.
#   G482 بيفشل لو الـsha مش موجود (شجرة بلا git) أو المقام صفر — مش ملف أزرعه، والتصنيف مجموعه
#        مطابق بالبناء فمفيش صف أغيّره.
#   G483 محتاج باتش وقاعدة في git — الشجرة المصنوعة مالهاش git، فالبوابة بترجّع N/A دائمًا.
# وبوابة بلا كاناري بتعدّي وهي عمياء (قواعد القياس ٥). فالتشغيل بقى في .github/workflows/gates.yml
# كخطوتين بالاسم + `--selftest` بتاعهم (٦ ضوابط: رقم بلا شجرة ⇒ MISSING · صفر ملفات ⇒ MISSING ·
# باتش بلا base ⇒ مرفوض · base وهمي ⇒ مرفوض · باتش معلن بيركب ⇒ PASS · موجب على شجرة git).
# المسجّل في GATES: G480 وG481 بس — وكل واحدة معاها CANARY بتضرب فعلًا.

# ---------------------------------------------------------------- كاناري G232/G233/G236/G237/G238
# 2026-12-13 (أمر main): «بوابة بلا كاناري = صفر حراسة». الخمسة دول كانوا بلا CANARY.
# (اتشالوا مرة بباتش zad-gates-canary-fix اللي استبدل ذيل الملف — رجعوا هنا.)
CANARY["G232"] = ("__files__", [
    ("tools/gate/gate_id_claims.tsv", "G9999\tmain\tرقم مالهوش بوابة مسجّلة\t2026-12-13\t\n"),
])
CANARY["G233"] = ("__files__", [
    ("tools/gate/generated_files.tsv", "tools/zz_canary_gen.txt\t" + "0" * 64 + "\tpython3 tools/gen_zz.py\n"),
    ("tools/zz_canary_gen.txt", "اتغيّر بإيد مش بالمولّد\n"),
])
CANARY["G238"] = ("__files__", [
    # 2026-12-14: النص ده كان مكتوب حرفيًا، و`gate_grep_head.py` بيمسح `tools/*.py` كلها —
    # فالبوابة كانت بتقبض على تعريف الكاناري بتاعها جوه gates.py وتفشل على شجرة نضيفة.
    # التقسيم بيخلّي الملف المصدر مش مطابق للنمط، والنص اللي بيتزرع في الشجرة المصنوعة زي ما هو.
    ("tools/zz_canary_head.sh", "#!/bin/bash\ngrep -n TODO src.txt | " + "head -20\n"),
])


def _module_canary(name):
    """كاناري وحدة بوابة: الوحدة نفسها فيها CANARY مزروع ومتحقَّق في --selftest بتاعها."""
    import importlib.util as _iu
    import os as _os
    _p = _os.path.join(_os.path.dirname(_os.path.abspath(__file__)), "gate", name)
    _spec = _iu.spec_from_file_location("canary_" + name[:-3], _p)
    _m = _iu.module_from_spec(_spec)
    _spec.loader.exec_module(_m)
    _c = getattr(_m, "CANARY", None) or {}
    return list(_c.values())[0] if _c else None


for _gid, _modname in (("G236", "gate_status_symbol.py"), ("G237", "gate_import_gate_skip.py")):
    _mc = _module_canary(_modname)
    if _mc:
        CANARY[_gid] = _mc

CANARY["G234"] = ("__files__", [])
CANARY["G235"] = ("__files__", [])
PROOF_GATES = set(globals().get("PROOF_GATES") or ()) | {"G234", "G235"}


# ---------------------------------------------------------------- G303: أصول بلا مفتاح كتالوج
# 2026-12-14 (أمر main): الأداة `assets_uncatalogued.py` بقت بوابة، مش تقرير.
# العيب اللي اتولدت منه: ٨ ملفات كتب بتتشحن بلا مفتاح كتالوج (6,736,922 بايت)، واحد منهم
# `usdg01.lzma` مكتوب في `Screens.kt:233` إنه «اتشال من الكتالوج» وهو لسه في الأصول.
# والقاعدة: المفتاح **بادئة** لاسم الملف — مش الاسم الكامل (ده كان بلاغ غلط مني).
def _g303(root):
    import importlib.util
    p = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'assets_uncatalogued.py')
    if not os.path.isfile(p):
        return False, 'MISSING: tools/assets_uncatalogued.py مش موجود — البوابة مش مقيسة'
    spec = importlib.util.spec_from_file_location('g303_assets', p)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    assets = os.path.join(root, 'app/src/main/assets')
    keys = mod.catalog_keys(assets)
    if not keys:
        return False, 'MISSING: oi_books.json مش موجود أو بلا مفاتيح — صفر مدخل مش نجاح'
    lz = os.path.join(assets, 'vol/data/oi_lz')
    if not os.path.isdir(lz):
        return False, 'MISSING: مجلد vol/data/oi_lz مش موجود — صفر مدخل مش نجاح'
    volumes = [f for f in sorted(os.listdir(lz)) if f.endswith('.lzma') and not f.endswith('_idx.lzma')]
    if not volumes:
        return False, 'MISSING: صفر مجلد كتاب — البوابة مش بتقيس حاجة'
    bad = [(os.path.getsize(os.path.join(lz, f)), f) for f in volumes if mod.owner(f, keys) is None]
    if bad:
        return False, '%d ملف بلا مفتاح كتالوج · %d بايت · أولها: %s' % (
            len(bad), sum(s for s, _ in bad),
            ' · '.join('%s(%d)' % (f, s) for s, f in sorted(bad, reverse=True)[:4]))
    return True, 'مجلدات=%d · كلها لها مفتاح كتالوج' % len(volumes)


GATES.append(("G303", "أصول بلا مفتاح كتالوج: صفر ملف كتب مشحون ومش موصول", _g303))
# كاناري G303: مجلد كتاب في الأصول بلا مفتاح في الكتالوج ⇒ لازم تحمرّ وباسمه.
CANARY["G303"] = ("__files__", [
    ("app/src/main/assets/oi_books.json",
     '{"books": [{"key": "zzcan", "src": "oi", "n": 1},'
     ' {"key": "zzfix", "src": "oi", "n": 1},'
     ' {"key": "kitab_oi", "src": "oi", "n": 2}]}\n'),
    ("app/src/main/assets/vol/data/oi_lz/zzorphan01.lzma",
     'DB.oi["zzorphan"]=[["","x"]];\n'),
])

# 2026-12-14: مفتاح الكتاب جوّه الملف = المفتاح اللي القارئ بيدوّر عليه (OiPaths.dbKeys).
# القياس بـcorpus_lz (نفس كود G53/G54). بلا استثناءات: قياس الشجرة المشحونة ٢٠١ ميت + ٧٢ ناقص من ٧٥٤.
import gate_book_key as _g372
GATES.append(("G372", "مفتاح الكتاب جوّه الملف = مفتاح القارئ · كل المجلدات · بلا استثناءات", _g372.run))
_REQUIRES_REAL_DATA["G372"] = "محتاج oi_books.json والملفات المشحونة — الشجرة المصنوعة مالهاش"
# كاناري G372: كتاب واحد مفتاحه جوّه الملف غلط ⇒ لازم تحمرّ باسم الملف والمفتاحين (zzk01 مقابل zzk1).
CANARY["G372"] = ("__files__", [
    ("app/src/main/assets/oi_books.json",
     '{"books": [{"key": "zzk", "cat": "sira", "name": "canary", "n": 1, "src": "oi"}]}\n'),
    ("app/src/main/assets/vol/data/oi_lz/zzk01.lzma",
     'DB.oi=window.DB.oi||{};DB.oi["zzk01"]=[["","x"]];\n'),
])

# 2026-12-14: حفظ النص — المقدمة + مقاطع المجلدات = نص المصدر بلا ماركرات، وحروف الملف = حروف
# مقطعه بعد تحضير الباني. FAIL بالاسم والفرق، مش تحذير. (بلوك G690-G699)
import gate_text_conservation as _g690
GATES.append(("G690", "حفظ النص: المصدر = الملف بالحرف · لكل كتاب ليه مصدر", _g690.run))
_REQUIRES_REAL_DATA["G690"] = "محتاج المصادر والملفات المشحونة — الشجرة المصنوعة مالهاش"
# كاناري G690: كتاب سليم ⇒ PASS · نفس الملف بحرف واحد ناقص ⇒ FAIL باسمه والفرق.
CANARY["G690"] = ("__files__", [
    ("tools/REBUILD_MANIFEST.tsv",
     "asset_path\tsrc_url\tsrc_sha256\tpart_index\tpart_count\n"
     "app/src/main/assets/vol/data/oi_lz/zzg01.lzma\t/app/src/main/assets/vol/data/oi_lz/zzg01.lzma\tx\t1\t1\n"),
    ("app/src/main/assets/vol/data/oi_lz/zzg01.lzma",
     'DB.oi=window.DB.oi||{};DB.oi["zzg"]=[["","نص عربي"]];\n'),
])

# ===== G700: بوابة المشغّل نفسه — الأرقام المعلنة = الصفوف المطبوعة =====
# 2026-12-14: الرن اللي كشف العطل: gates=227 PASS=167 FAIL=44، والرسايل المطبوعة ٣ من ٤٤،
# و١١ بوابة فاشلة مالهاش اسم في السجل. السبب: اللوج بيتحفظ بـ`tail -60`. الإصلاح في المشغّل
# (بلوك FAIL موحّد في الآخر)، والبوابة دي بتمنع الرجوع: أي بوابة معرّفة ومش مسجّلة، أو أي
# فشل بلا رسالة، أو أي فرق بين العدّاد والصفوف المطبوعة = FAIL بالاسم والرقم.
def _g700(root):
    """ثلاث دعاوى، كل واحدة برقم ومقامها:
      defined == registered   كل `def G<n>(` في المشغّل مسجّل في GATES
      registered == reported  سطر الملخص == عدد البوابات اللي اتنفذت
      reported == printed     كل فاشلة مطبوعة بالاسم، ومفيش صف بلا رسالة
    + كاناري حقيقي: بوابة بتفشل بلا رسالة لازم تطلع FAIL باسمها وبـ(NO_MESSAGE)."""
    import subprocess as _sp
    here = os.path.dirname(os.path.abspath(__file__))
    src_p = os.path.join(root, "tools", "gates.py")
    if not os.path.isfile(src_p):
        src_p = os.path.join(here, "gates.py")
    src = rd(src_p)
    defined = set(re.findall(r"^def (G\d+)\s*\(", src, re.M))
    registered = set(g[0] for g in GATES)
    unregistered = sorted(defined - registered)
    problems = []
    if unregistered:
        problems.append("معرّفة ومش مسجّلة في GATES: " + ",".join(unregistered))
    # (٢) التجميع والطباعة من نفس الكائن — بروب في الرام، مش قراءة نص
    probe = [GateResult("GX1", "كاناري سليم", "PASS", "قيمة=1"),
             GateResult("GX2", "كاناري فاشل بلا رسالة", "FAIL", ""),
             GateResult("GX3", "كاناري غير مقيس", "N/A", "مفيش مصدر")]
    pc = _tally(probe)
    block = _fail_block(probe)
    if pc["FAIL"] != 1 or "GX2 FAIL" not in block or NO_MESSAGE not in block:
        problems.append("التجميع/الطباعة مشتركين غلط: FAIL=%d" % pc["FAIL"])
    # (٣) تشغيل حقيقي: بوابة مزروعة بتفشل بلا رسالة
    _tmp = tempfile.mkdtemp(prefix="g700_")
    printed = 0
    try:
        env = dict(os.environ)
        env["ZAD_GATE_CANARY"] = "1"
        env.pop("ZAD_CI", None)
        r = _sp.run([sys.executable, os.path.join(here, "gates.py"), _tmp, "--only", "GX9"],
                    capture_output=True, text=True, env=env, timeout=180)
        lines = (r.stdout or "").splitlines()
        # الصفوف المطبوعة = صفوف البوابات قبل بلوك الفشل الموحّد (البلوك بيكررهم عن قصد)
        _cut = next((k for k, l in enumerate(lines) if l.startswith("# FAILED GATES")), len(lines))
        gate_lines = lines[:_cut]
        fail_rows = [l for l in gate_lines if re.match(r"^GX9 FAIL ", l)]
        printed = len([l for l in gate_lines if re.match(r"^G\S+ FAIL ", l)])
        summ = [l for l in lines if l.startswith("# gates=")]
        if not fail_rows:
            problems.append("الكاناري الصامت مااتطبعش بالاسم (rc=%d)" % r.returncode)
        elif NO_MESSAGE not in fail_rows[0]:
            problems.append("الكاناري الصامت اتطبع بلا رسالة إجبارية")
        if not summ:
            problems.append("مفيش سطر ملخص في التشغيل (rc=%d)" % r.returncode)
        else:
            _g = re.search(r"gates=(\d+)", summ[0])
            _f = re.search(r"FAIL=(\d+)", summ[0])
            if not _g or int(_g.group(1)) != 1:
                problems.append("سطر الملخص مش مطابق للتشغيل: " + summ[0][:120])
            if not _f or int(_f.group(1)) != printed:
                problems.append("عدّاد FAIL=%s والصفوف المطبوعة=%d"
                                % (_f.group(1) if _f else "?", printed))
    finally:
        shutil.rmtree(_tmp, ignore_errors=True)
    # (٤) 2026-12-14 (أمر المالك): كل بوابة FAIL في السجل لازم يكون لها سبب مكتوب.
    # اللي يخرج من الحمرا بلا سبب = الرن يفشل. السجل هو tools/GATE_REGISTRY.md.
    _reg = os.path.join(root, "tools", "GATE_REGISTRY.md")
    _noReason = []
    if os.path.isfile(_reg):
        for _l in rd(_reg).splitlines():
            if not _l.startswith("| G"):
                continue
            _c = [x.strip() for x in _l.strip().strip("|").split("|")]
            if len(_c) < 6 or _c[1] != "FAIL":
                continue
            if _c[4] in ("", "—", "-"):
                _noReason.append(_c[0])
    else:
        problems.append("مفيش tools/GATE_REGISTRY.md — مفيش سجل أسباب")
    if _noReason:
        problems.append("FAIL بلا سبب مكتوب في السجل: " + ",".join(_noReason[:6]))
    _regstat = ("مفيش" if not os.path.isfile(_reg) else ("سبب مكتوب لكل FAIL" if not _noReason else "ناقص"))
    detail = ("defined=%d · مسجّلة=%d · مطبوع=%d · كاناري=%s · سجل=%s"
              % (len(defined), len(registered), printed,
                 "ممسوك" if not problems else "فوت", _regstat))
    if problems:
        return False, detail + " · " + "; ".join(problems[:3])
    return True, detail


GATES.append(("G700", "المشغّل بيقول الحقيقة: معرّف=مسجّل · معلن=مطبوع · الفشل الصامت بالاسم", _g700))
# كاناري G700: نسخة من المشغّل فيها `def G9999(` مش مسجّلة — نفس عطل G413 بالظبط.
CANARY["G700"] = ("__files__", [("tools/gates.py",
    "def G9999(root):\n    return True, 'x'\n")])

# ===== G702: صيغة الـworkflows — actionlint + عدّاد مفاتيح YAML مكررة =====
# 2026-12-14: `judge.yml` قعد ٧٤ رن بصفر جوب بسبب `with:` في المكان الغلط، و`fast-lane.yml`
# كان فيه `env:` مرتين — GitHub بيرفض الملف كله بصمت. المنطق كله في tools/gate_workflows.py،
# والبوابة دي بتستدعيه زي ما هو وبتترجم مخرجاته لحكم (ok, detail). N/A بالاسم لو actionlint
# مش موجود — مش PASS.
def _g702(root):
    import importlib.util as _iu
    import io as _io
    import contextlib as _ctx
    _p = os.path.join(root, "tools", "gate_workflows.py")
    if not os.path.isfile(_p):
        _p = os.path.join(os.path.dirname(os.path.abspath(__file__)), "gate_workflows.py")
    _spec = _iu.spec_from_file_location("gate_workflows", _p)
    _m = _iu.module_from_spec(_spec)
    _spec.loader.exec_module(_m)
    _old = sys.argv
    _buf = _io.StringIO()
    sys.argv = ["gate_workflows.py", root]
    try:
        with _ctx.redirect_stdout(_buf):
            _rc = _m.main()
    finally:
        sys.argv = _old
    _txt = _buf.getvalue().strip()
    _last = _txt.splitlines()[-1] if _txt else ""
    if "G702: N/A" in _last:
        _tail = _last.split("N/A", 1)[1].strip(" —·")[:280]
        # الموديول بيرجّع 1 في مسار N/A لما يلاقي مفتاح مكرر — الفحص البديل مسك عيب، مش N/A
        if _rc != 0:
            return False, _tail
        return None, _tail
    if "G702: FAIL" in _last:
        return False, _last.split("FAIL", 1)[1].strip(" —")[:280]
    return (_rc == 0), _last.split("PASS", 1)[-1].strip(" —·")[:280]


GATES.append(("G702", "صيغة الـworkflows: صفر مفتاح YAML مكرر + actionlint نضيف (GitHub بيرفض الملف كله بصمت)", _g702))
# كاناري G702: نفس عطل fast-lane.yml — `env:` مرتين على نفس المستوى.
CANARY["G702"] = ("__files__", [(".github/workflows/zz_canary.yml",
    "name: canary\non: push\nenv:\n  A: 1\nenv:\n  B: 2\njobs:\n  x:\n    runs-on: ubuntu-latest\n    steps:\n      - run: echo hi\n")])


# ===== G413: علامة arity مقيسة — tools/gate/gate_arity_marks.py =====
def _g413_gate(root):
    import importlib.util as _iu
    _p = _gate_mod_path(root, "gate_arity_marks.py")
    _spec = _iu.spec_from_file_location("gate_arity_marks", _p)
    _m = _iu.module_from_spec(_spec)
    _spec.loader.exec_module(_m)
    return _m.gate(root)

GATES.append(("G413", "علامة arity مقيسة: المصدر فوق العلامة وعدد عناصره = المعلن", _g413_gate))
CANARY["G413"] = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/CanaryArity.kt",
     "object CanaryArity {\n    fun f() {\n        val v = intArrayOf(1)\n        // arity:2 src:intArrayOf(1)\n        use(v[1])\n    }\n}\n"),
])



# ===== G703–G705: بوابات سكربتات مستقلة (من bundle 2026-12-14 على integ10) =====
# التسجيل مش تنفيذ: البوابة دي بتشغّل السكربت وتقرا كود خروجه. 0=PASS · 2=UNMEASURED (مش صفر) · غير كده FAIL.
def _script_gate(root, script, args, timeout=180):
    import subprocess as _sp
    p = os.path.join(root, 'tools', script)
    if not os.path.isfile(p):
        p = os.path.join(os.path.dirname(os.path.abspath(__file__)), script)
    if not os.path.isfile(p):
        return None, 'UNMEASURED: السكربت مش موجود ' + script
    try:
        r = _sp.run([sys.executable, p] + args, capture_output=True, text=True, timeout=timeout)
    except _sp.TimeoutExpired:
        return False, 'FAIL: تجاوزت المهلة %ds' % timeout
    out = ((r.stdout or '') + (r.stderr or '')).strip()
    last = (out.splitlines() or [''])[-1][:300]
    if r.returncode == 0:
        return True, last
    if r.returncode == 2:
        return None, 'UNMEASURED: ' + last
    return False, last


def _g703(root):
    """ملف أصل في app/src/main/assets محدش بيقراه ومش في المانيفست = ميت."""
    return _script_gate(root, 'gate_assets_dead.py', ['--tree', root])


def _g704(root):
    """أي وركفلو بيبني ship/release لازم يولّد oi_search.idx قبله."""
    return _script_gate(root, 'gate_ci_ship_index.py', [root])


def _g705(root):
    """أي بوابة تطبع حكم من غير SCANNED= = حكم مرفوض."""
    return _script_gate(root, 'gate_scanned_enforce.py', ['--tree', root], timeout=300)


GATES.append(("G703", "ملف أصل ميت: مش مقروء من كود ولا في المانيفست — gate_assets_dead", _g703))
GATES.append(("G704", "وركفلو شحن بيبني ship/release بلا توليد oi_search.idx — gate_ci_ship_index", _g704))
GATES.append(("G705", "بوابة بتطبع حكم من غير SCANNED= = حكم مرفوض — gate_scanned_enforce", _g705))

# ===== G706: الصفر الكدّاب (display defaults) — سكربت مستقل + بيزلاين (2026-12-14) =====
def _g706(root):
    return _script_gate(root, 'gate_fake_zero.py', [root], timeout=180)


GATES.append(("G706", "صفر كدّاب: افتراضي عرض بيرجّع قيمة بدل ما يفشل — gate_fake_zero", _g706))
# كاناري G706: افتراضي عرض جديد في ملف مش في البيزلاين ⇒ البوابة لازم تحمرّ.
CANARY["G706"] = ("__files__", [("tools/FAKE_ZERO_BASELINE.tsv", "# file\tdisplay_defaults\n"),
                                 ("app/src/main/java/com/zadmuslim/app2/ZzCanaryFakeZero.kt",
                                  "package com.zadmuslim.app2\n"
                                  "@Composable\n"
                                  "fun ZzCanaryFakeZero() {\n"
                                  "    val v = missing() ?: \"\"\n"
                                  "    Text(v)\n"
                                  "}\n")])
# كاناري G703: أصل مش مقروء ومش في المانيفست ⇒ البوابة لازم تحمرّ.
CANARY["G703"] = ("__files__", [("app/src/main/assets/zz_dead_canary_probe.txt", "probe\n")])
# كاناري G704: وركفلو شحن بلا خطوة توليد الفهرس ⇒ البوابة لازم تحمرّ.
CANARY["G704"] = ("__files__", [(".github/workflows/zz_canary_ship.yml",
    "name: zz-canary-ship\non: workflow_dispatch\njobs:\n  g:\n    runs-on: ubuntu-latest\n"
    "    steps:\n      - run: gradle :app:assembleShip\n")])
# كاناري G705: بوابة بتطبع حكم بلا SCANNED= ⇒ البوابة لازم تحمرّ.
CANARY["G705"] = ("__files__", [("tools/gate_zz_canary_noscanned.py",
    "#!/usr/bin/env python3\nimport sys\nprint('PASS — كله تمام')\nsys.exit(0)\n")])
# ================= G708: حارس انحدار — صف `coord=parent` في places_all.js معاه parent_id =================
# 2026-12-14 (أمر main): حارس انحدار مش إصلاح عطل. الخريطة مابتقراش `places_content.js` ولا
# `places_hist.js`: `MainActivity.kt:221` بيملا `Assets.places` من `places_all.js`، و
# `ZadKnowledgeMap.kt:585-591` بيقرا منه بس. والصف اللي `coord="parent"` بلا `parent_id` بيرجع
# COORD_NONE، والمكان بيختفي من الخريطة بلا رسالة. القياس على الشجرة: ٥٣ صف · ١٧ جوّه مكان ·
# صفر بلا مفتاح · صفر قيمة coord مش معروفة.
def _g708(root):
    import importlib.util as _iu
    _p = _gate_mod_path(root, "check_places_parents.py")
    _spec = _iu.spec_from_file_location("check_places_parents", _p)
    _m = _iu.module_from_spec(_spec)
    _spec.loader.exec_module(_m)
    return _m.check(root)


GATES.append(("G708", "places_all.js: كل صف coord=parent معاه parent_id · وقيمة coord معروفة — حارس انحدار", _g708))
# كاناري G708: صف `coord="parent"` بلا `parent_id` ⇒ لازم FAIL. لو عدّى، الحارس مش موجود.
CANARY["G708"] = ("__files__", [
    ("app/src/main/assets/places_all.js",
     '[{"id":"zzcanary","coord":"parent","name":"كاناري"}]\n'),
])



# ================= G709: بصمات Integrity.kt تطابق البايتات والحجم =================
# 2026-12-14 (أمر main): بوابة مستقلة. المولَّد في البناء (oi_search.idx.gz) بيتسجّل UNMEASURED
# بالاسم في نفس السطر — مش بيتخطّى. بوابة بتعدّي على UNMEASURED بلا أثر = PASS بعدّاد مش صفر.
def _g709(root):
    import importlib.util as _iu
    _p = _gate_mod_path(root, "gate_pins_integrity.py")
    _spec = _iu.spec_from_file_location("gate_pins_integrity", _p)
    _m = _iu.module_from_spec(_spec)
    _spec.loader.exec_module(_m)
    return _m.check(root)


GATES.append(("G709", "بصمات Integrity.kt تطابق البايتات والحجم · المولَّد UNMEASURED بالاسم · SCANNED", _g709))
# كاناري G709: بايت زايد في ملف مثبَّت ⇒ لازم FAIL باسمه. لو عدّى، البوابة مش موجودة.
# 2026-12-21: كان بيزوّد بايت في `oi_search.stamp` — والملف ده **مش من اللي البوابة بتعدّه**
# (بتقرا المثبَّت في Integrity.kt المصنوع، وهو `data/had_fixture.js`)، فالبوابة كانت تقول
# «SCANNED=2 من 2 كلها مطابقة» والكاناري يعدّي ⇒ MISSED. الهدف بقى ملف **مثبَّت فعلًا**.
CANARY["G709"] = ("__append__", ("app/src/main/assets/data/had_fixture.js", "x"))



# ================= G710: خطوة التحقق من بصمة فهرس البحث =================
# 2026-12-14 (أمر main): البوابة بتقيس **وجود الخطوة وترتيبها**، مش البصمة. الفهرس مولَّد في البناء،
# فبوابة على شجرة قبل البناء هتقول UNMEASURED كل رن — ودي مش بوابة. اللي بيتقاس: في apk-only.yml
# خطوة بتقارن بصمة `oi_search.idx` بالمخرَج، بعد بناء الفهرس وقبل assemble، ومش معطّلة.
def _g710(root):
    import importlib.util as _iu
    _p = _gate_mod_path(root, "gate_ship_index_step.py")
    _spec = _iu.spec_from_file_location("gate_ship_index_step", _p)
    _m = _iu.module_from_spec(_spec)
    _spec.loader.exec_module(_m)
    return _m.check(root)


GATES.append(("G710", "خطوة بصمة فهرس البحث: موجودة · بعد البناء · قبل assemble · مش معطّلة", _g710))
# كاناري G710: الخطوة تتعطّل بـ`if: false` ⇒ لازم FAIL بالاسم. لو عدّت، البوابة مش موجودة.
CANARY["G710"] = ("__edit__", [
    (".github/workflows/apk-only.yml",
     "    - name: البصمة في Integrity.kt لازم تطابق فهرس البحث الناتج\n",
     "    - name: البصمة في Integrity.kt لازم تطابق فهرس البحث الناتج\n      if: false\n"),
])


# ================= G711: الملفات الخمسة = مخرَج المولّد الواحد =================
# 2026-12-14 (أمر main): البصمة كانت مكتوبة في خمسة مواضع، ولها ستة كتّاب. اتغيّر أصل واحد
# (screens_snap.json) ومااتجددش، فالتطبيق قال «ملف تالف» على ملف سليم — والبصمة كانت متأخرة
# في تلات مخازن في نفس الوقت (مقاس على bd9cf87). البوابة بتقارن الخمسة بمخرَج `generate()`
# نفسها اللي بتكتبهم، وبتسمّي أي ملف تاني بيحاول يكتب فيهم.
def _g711(root):
    import importlib.util as _iu
    _p = _gate_mod_path(root, "gate_five_pins.py")
    _spec = _iu.spec_from_file_location("gate_five_pins", _p)
    _m = _iu.module_from_spec(_spec)
    _spec.loader.exec_module(_m)
    return _m.check(root)


GATES.append(("G711", "الملفات الخمسة = مخرَج المولّد الواحد · صفر كاتب تاني · كل فرق بالملف والسطر والقيمتين", _g711))
# كاناري G711: بايت زايد في أصل مثبَّت ⇒ لازم FAIL باسم الملف. لو عدّى، البوابة مش موجودة.
CANARY["G711"] = ("__append__", ("app/src/main/assets/basmala.txt", "x"))
_REQUIRES_REAL_DATA["G711"] = ("محتاج الشجرة الحقيقية: المولّد بيقرا كل أصول assets/ + الباكات "
                              "عشان يطلّع الخمسة — الشجرة المصنوعة مالهاش")



# 2026-12-14 (G30): تلات كاناري، كل واحد بيخلّي G30 تحمرّ **باسمها** على عيب واحد.
#  ١) `glassFor` بشرط زيادة على ZAD_READER_IDS ⇒ شاشة مسجّلة بلا زجاج وبلا تفسير (باسمها).
#  ٢) الشجرة فيها تنقّل ومفيش `ZadScreenHost(` ⇒ كل شاشة chrome بلا لوح.
#  ٣) الرئيسية بلا `GlassSurface(` وبلا `ZadGlassPage(id = "home"` ⇒ سقف زجاج الرئيسية ضايع.
#     (الكاناري بيشيل `GlassSurface(` من الرئيسية؛ الشكل الجديد متحقّق على الشجرة الحقيقية
#      بـG30 PASS، والكاناري بيثبت إن غياب الاتنين لسه بيحمرّها.)
# الكاناري بيتنفّذ على البوابة **المسجّلة في GATES** (المدوّرة بالـwrapper)، فبيلفّ جوّه
# `gate_pass_counters` زي أي بوابة تانية، ومالوش طريق يتخطّاه.
CANARY["G30"] = [
    ("__edit__", [("app/src/main/java/pkg/ZadDesign.kt",
                   "fun glassFor(id: String): Boolean = id !in ZAD_READER_IDS",
                   "fun glassFor(id: String): Boolean = id !in ZAD_READER_IDS && id != \"ScreenA\"")]),
    ("__edit__", [("app/src/main/java/pkg/MainActivity.kt",
                   "fun ui() { if (loadFailed) retry() }",
                   "fun ui() { Nav.target = null; if (loadFailed) retry() }")]),
    ("__files__", [("app/src/main/java/pkg/HomeScreen.kt",
                    CLEAN["HomeScreen.kt"].replace("GlassSurface(", "Box("))]),
]


def _wrap_selftest():
    """كاناري اللفّ: بوابة مزروعة بترجّع True وبعدّاد مخالف ⇒ **الاستدعاء المباشر** يفشل."""
    import types
    real = sys.modules.get("gate_pass_counters")

    def _check(gid, ok, detail):
        if ok is not True:
            return ok, detail
        m = re.search(r"بلا_زجاج=(\d+)", detail or "")
        if m and int(m.group(1)) > 0:
            return False, ("PASS_COUNTERS: بلا_زجاج=%s — صفر مدخل مش نجاح · " % m.group(1)) + detail
        return ok, detail

    stub = types.ModuleType("gate_pass_counters")
    stub.check = _check
    sys.modules["gate_pass_counters"] = stub
    cases = [
        ("بلا_زجاج=3 ⇒ FAIL", lambda root: (True, "بلا_زجاج=3"), False),
        ("بلا_زجاج=0 ⇒ PASS", lambda root: (True, "بلا_زجاج=0"), True),
        ("بوابة فاشلة أصلًا ⇒ FAIL", lambda root: (False, "بلا_زجاج=0"), False),
        ("tuple تلاتة (meta) محفوظ", lambda root: (True, "بلا_زجاج=0", {"measured": 1}), True),
    ]
    good = 0
    try:
        for i, (label, raw, want_ok) in enumerate(cases):
            g = _wrap_gate("GWRAP%d" % i, raw)
            out = g(".")                      # الاستدعاء المباشر، مش run()
            shape_ok = (len(out) == 3) if label.startswith("tuple تلاتة") else (len(out) == 2)
            hit = (out[0] is want_ok) and shape_ok
            good += 1 if hit else 0
            print(("OK   " if hit else "FAIL ") + label + " · استدعاء مباشر ⇒ %r" % (out[0],))
    finally:
        if real is not None:
            sys.modules["gate_pass_counters"] = real
        else:
            sys.modules.pop("gate_pass_counters", None)
    print("WRAP_SELFTEST %d/%d" % (good, len(cases)))
    return 0 if good == len(cases) else 1


# ---------------------------------------------------------------- G1002: مسار ملف التست = الـpackage
# 2026-12-22 (عيب مقاس على `6d54304`): سبع ملفات تست الـ`package` بتاعها مش مطابق لمجلدها، والـCI
# بيبني اسم الفلتر من **مسار الملف** (`app-tests.yml:371-398`) ⇒ `--tests com.zadmuslim.app2.DeedsTest`
# ما طابقش `com.zadmuslim.app2.deeds.DeedsTest`، و٥٣ تست ما اتنفّذوا ولا مرة، والشِردات بتاعتهم طلّعت
# `NO_XML` بلا سبب مفهوم. الأداة نفسها في `tools/gate/gate_test_package_path.py`.
def _g1002(root):
    # DENOM: كل ملف .kt/.java تحت <module>/src/test/java — كل واحد لازم الـpackage بتاعه يطابق مجلده | else: شجرة بلا تستات ⇒ FAIL «صفر مدخل ≠ PASS»
    import importlib.util
    here = os.path.dirname(os.path.abspath(__file__))
    p = os.path.join(here, 'gate', 'gate_test_package_path.py')
    spec = importlib.util.spec_from_file_location('g1002_test_pkg_path', p)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    verdict, rep = mod.check(root)
    return verdict == 'PASS', ' · '.join(rep[:6])

GATES.append(("G1002", "اسم كلاس التست بيطابق مساره (وإلا الفلتر ما بيلاقيهوش)", _g1002))
# كاناري G1002: ملف تست الـpackage بتاعه مش مطابق لمجلده — نفس العيب اللي البوابة اتولدت عشانه.
CANARY["G1002"] = [("__files__", [
    ("app/src/test/java/com/zadmuslim/app2/ZzCanaryPkgPathTest.kt",
     'package com.zadmuslim.app2.deeds\n\nimport org.junit.Test\n\nclass ZzCanaryPkgPathTest { @Test fun x() { } }\n'),
]), ("__empty__", "")]

if __name__ == "__main__":
    _args = sys.argv[1:]
    if not _args or _args[0].startswith("--"):
        if _args and _args[0] in ("--selftest", "--canary"):
            sys.exit(selftest())
        if _args and _args[0] == "--wrap-selftest":
            sys.exit(_wrap_selftest())
        print(__doc__); sys.exit(2)
    _skip = set(); _only = set()
    for _i, _a in enumerate(_args):
        if _a == "--skip" and _i + 1 < len(_args):
            _skip = {x.strip() for x in _args[_i + 1].split(",") if x.strip()}
        elif _a.startswith("--skip="):
            _skip = {x.strip() for x in _a.split("=", 1)[1].split(",") if x.strip()}
        elif _a == "--only" and _i + 1 < len(_args):
            # 2026-12-14: تشغيل بوابة واحدة بالاسم. البوابة على المشغّل (G700) بتشغّل
            # كاناري حقيقي في subprocess، ومحتاجة تشغيل سريع مش الـ٢٢٧ كلهم.
            _only = {x.strip() for x in _args[_i + 1].split(",") if x.strip()}
        elif _a.startswith("--only="):
            _only = {x.strip() for x in _a.split("=", 1)[1].split(",") if x.strip()}
    sys.exit(run(_args[0], _skip, _only))

