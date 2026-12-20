#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""خريطة التناغم — كل شاشة مسجّلة: مين بيرسمها، بتقرا من فين، بتنادي إيه، ومين بيغطيها.

الخريطة بتتقري من المصدر نفسه (مش من قائمة مكتوبة بالإيد):

  · الشاشات: `ScreenDef(...)` في `Screens.kt` (المكتوبة بالإيد) + `GEN_ENTRIES` في `Gen713.kt`
    (المولّدة، اللي `genDefs` بيبنيها في `GenScreens.kt`).
  · الملف اللي بيرسم الشاشة: أول رمز في جسم الشاشة بيتحوّل لملف اللي معرّفه.
  · مصدر البيانات: الرموز اللي بتوصل من جسم الشاشة (بالتعدّي) لحد واحد من [PROVIDERS] — وهي
    الكائنات اللي بتقرا محتوى مشحون أو مخزّن (Data/Assets/Snaps/Store/Packs/...).
  · الموديولات: كل ملف في `app2` معرّف فيه كائن/دالة، والوصول ليه من الشاشة أو من `MainActivity`.
  · التستات: خريطة `behaviour` في `BehaviorCoverageTest.kt` (اسم تست لكل شاشة) + أي تست
    بيكتب معرّف الشاشة.

المخرجات: `tools/INTEGRATION_MAP.tsv` + ملخّص بالأرقام على الشاشة (أو `--json`).

    python3 tools/integration_map.py <tree> [--out FILE] [--json]

التحليل نصّي (regex على كود بلا تعليقات) وبيعلن حدوده: التعدّي بيتبع الأسماء المعرّفة **مرة واحدة**
في الشجرة بس، فالاسم المتكرر مش بيفتح حرف. النتيجة بتقول «مفيش مصدر» لما مفيش مسار مقروء،
ومش بتدّعي العكس.
"""
import glob
import json
import os
import re
import sys

SRC = os.path.join("app", "src", "main", "java", "com", "zadmuslim", "app2")
SNAP = os.path.join("app", "src", "main", "assets", "screens_snap.json")
TESTDIR = os.path.join("app", "src", "test", "java", "com", "zadmuslim", "app2")

# الكائنات اللي بتقرا محتوى مشحون أو مخزّن. الشاشة «موصولة» لما يوصلها واحد منها بالتعدّي.
PROVIDERS = [
    "Data", "Assets", "Snaps", "Store", "Packs", "CryptoStore", "ZpkReader", "BookPack",
    "Oi", "Fatawa", "Hisn", "KBank", "Hadiths", "Books", "Licences", "Licenses", "Guide",
    "EmergencyCorner", "Dedication", "Changelog", "Muezzins", "Wd117", "Wiki118", "Wikt120",
    "Folk139", "Calendars", "CalSettings", "Coptic", "PrayerCalc", "Wisdom", "QTools",
    "Hijri", "Jumua", "Themes41", "RefTexts", "ContentSources", "SafeRead", "Direct",
    # 2026-12-20 (توصيل): شاشات بيانات المستخدم (`UDSpec`) مصدرها `UserData` — بيقرا ويكتب
    # `CryptoStore` (AES-GCM). من غير السطر ده الـ٦٢ شاشة كانت تطلع «شاشة بلا مصدر» وG79 يحمر كذبًا.
    "UserData",
]

DECL = re.compile(
    r'^(?:@\w+(?:\([^)]*\))?\s*)*(?:internal\s+|private\s+|public\s+|open\s+|data\s+|sealed\s+|'
    r'abstract\s+|enum\s+|annotation\s+|const\s+|inline\s+|suspend\s+)*'
    r'(object|class|interface|val|var)\s+([A-Za-z_]\w*)', re.M)
FUN = re.compile(
    r'^(?:@\w+(?:\([^)]*\))?\s*)*(?:internal\s+|private\s+|public\s+|override\s+|suspend\s+|inline\s+|'
    r'operator\s+|infix\s+|tailrec\s+)*fun\s+(?:<[^>]+>\s*)?(?:[A-Za-z_][\w<>,.? ]*\.)?([A-Za-z_]\w*)\s*\(',
    re.M)
IDENT = re.compile(r'[A-Za-z_]\w*')
HAND = re.compile(r'ScreenDef\(\s*"([A-Za-z0-9_]+)"')
GEN = re.compile(r'GenEntry\(\s*"([A-Za-z0-9_]+)"\s*,\s*(\d+)\s*,\s*"((?:[^"\\]|\\.)*)"')


def strip_comments(text):
    """كود بلا تعليقات، والنصوص الحرفية زي ما هي — البنية (ScreenDef/GenEntry) بتتقري منه."""
    t = re.sub(r'/\*.*?\*/', '', text, flags=re.S)
    return re.sub(r'//[^\n]*', '', t)


def code_only(text):
    """كود بلا تعليقات وبلا نصوص: أسماء الشاشات اللي في النصوص مش «مستهلك» لأي موديول."""
    return re.sub(r'"(?:[^"\\]|\\.)*"', '""', strip_comments(text))


def read(path):
    with open(path, encoding='utf-8', errors='replace') as f:
        return f.read()


def balanced(text, start):
    """جسم بلوك `{...}` من موضع القوس المفتوح، بأقواس متوازنة."""
    i = text.find('{', start)
    if i < 0:
        return ""
    depth, j = 0, i
    while j < len(text):
        if text[j] == '{':
            depth += 1
        elif text[j] == '}':
            depth -= 1
            if depth == 0:
                return text[i:j + 1]
        j += 1
    return text[i:]


def call_end(text, start):
    """نهاية نداء: أقواس مستديرة متوازنة من أول `(` بعد start."""
    i = text.find('(', start)
    if i < 0:
        return start
    depth, j = 0, i
    while j < len(text):
        if text[j] == '(':
            depth += 1
        elif text[j] == ')':
            depth -= 1
            if depth == 0:
                return j + 1
        j += 1
    return start


def src_dir(root):
    """مجلد مصدر التطبيق: اللي فيه `Screens.kt` — `app2` في الشجرة الحقيقية، و`pkg` في المصنوعة.

    الاختيار بـ`Screens.kt` مش بأول مجلد فيه `.kt`: الشجرة المصنوعة بتحط ملفين في `app2` كمان
    (`MushafFlow.kt`/`DesignSpec.kt`)، فاختيار «أول مجلد فيه كوتلن» كان بيقرا مجلدًا بلا سجل ويرجّع صفر شاشة.
    """
    base = os.path.join(root, 'app', 'src', 'main', 'java')
    cands = [os.path.join(root, SRC)] + sorted(glob.glob(os.path.join(base, '*')))
    for d in cands:
        if os.path.isdir(d) and os.path.isfile(os.path.join(d, 'Screens.kt')):
            return d
    for d in cands:
        if os.path.isdir(d) and glob.glob(os.path.join(d, '*.kt')):
            return d
    return os.path.join(root, SRC)


class Tree:
    def __init__(self, root):
        self.root = os.path.abspath(root)
        self.src = src_dir(self.root)
        self.files = sorted(glob.glob(os.path.join(self.src, '*.kt')))
        self.rel = {p: os.path.relpath(p, self.root).replace(os.sep, '/') for p in self.files}
        self.raw = {p: strip_comments(read(p)) for p in self.files}
        self.text = {p: code_only(read(p)) for p in self.files}
        self.ident = {p: set(IDENT.findall(self.text[p])) for p in self.files}
        decl, fun = {}, {}
        for p in self.files:
            for kind, name in DECL.findall(self.text[p]):
                decl.setdefault(name, set()).add(p)
            for name in FUN.findall(self.text[p]):
                fun.setdefault(name, set()).add(p)
        self.decl = {n: next(iter(s)) for n, s in decl.items() if len(s) == 1}
        self.decl_multi = {n: sorted(s) for n, s in decl.items() if len(s) > 1}
        self.fun = {n: next(iter(s)) for n, s in fun.items() if len(s) == 1}
        self.fun_multi = {n: sorted(s) for n, s in fun.items() if len(s) > 1}
        self.edges = {}
        for p in self.files:
            out = set()
            for name in self.ident[p]:
                q = self.decl.get(name) or self.fun.get(name)
                if q and q != p:
                    out.add(q)
            self.edges[p] = out

    def by_name(self, name):
        """كل الملفات اللي معرّفة الاسم.

        2026-12-11 (عيب مقيس في G99): قبل كده كان بيرجّع ملف واحد بس، والاسم اللي معرّف في أكتر من ملف
        (`decl_multi`) كان بيرجّع **قايمة فاضية** — يعني أي اسم متكرر مكانش بيعمل حرف واحد في رسم الاستدعاء،
        فموديول مستخدم بيبان «بلا مستهلك». بقى بيرجّع كلهم: التكرار بيزوّد مستهلكين مش بيشيلهم.
        """
        out = []
        if name in self.decl:
            out.append(self.decl[name])
        out.extend(self.decl_multi.get(name, []))
        if name in self.fun:
            out.append(self.fun[name])
        out.extend(self.fun_multi.get(name, []))
        return out

    def closure(self, roots, limit=None):
        seen, stack = set(), [r for r in roots if r in self.edges]
        while stack:
            f = stack.pop()
            if f in seen:
                continue
            seen.add(f)
            if limit and len(seen) > limit:
                break
            for q in self.edges.get(f, ()):
                if q not in seen:
                    stack.append(q)
        return seen

    def reach_symbols(self, roots):
        """كل الأسماء اللي بتظهر في الملفات الموصولة — عشان نعرف مين «مستهلك» لمين."""
        out = set()
        for f in self.closure(roots):
            out |= self.ident[f]
        return out


COMPOSE = re.compile(r'@Composable\s*(?:\n\s*)*(?:internal\s+|private\s+|public\s+)*fun\s+([A-Za-z_]\w*)')


def drawer(tree, names):
    """الملف اللي بيرسم الشاشة: أول رمز في جسمها ليه تعريف في الشجرة (والـcomposable مقدَّم)."""
    resolved = []
    for n in names:
        files = tree.by_name(n)
        if files:
            resolved.append(files[0])
    for f in resolved:
        if COMPOSE.search(tree.raw.get(f, "")):
            return tree.rel[f]
    if resolved:
        return tree.rel[resolved[0]]
    return "Screens.kt"


MANIFEST = os.path.join("app", "src", "main", "AndroidManifest.xml")


def manifest_entry_points(tree):
    """أسماء المكوّنات اللي النظام بينده عليها من المانيفست: activity · activity-alias · service · receiver · provider.

    2026-12-12: التعدّي كان بيبدأ من `Screens.kt`/`MainActivity.kt` بس، فـ`RamadanWidget` (receiver في
    المانيفست) و`RamadanCountdown` (بيتنده منه) طلعوا «بلا مستهلك» وهما شغالين على الجهاز. النظام هو
    اللي بينده عليهم، فمدخلهم المانيفست مش حافة كود. من غير السطر ده الأداة بتقول رقم كدب عن الشجرة.
    """
    p = os.path.join(tree.root, MANIFEST)
    if not os.path.isfile(p):
        return []
    text = read(p)
    out = []
    # 2026-12-20 (عيب قياس): `<application android:name=".ZadApp">` مكانش في النمط، فـZadApp طلع
    # «موديول بلا مستهلك» وهو نقطة دخول النظام. أي مكوّن النظام بينده عليه لازم يبقى مدخل.
    pat = r'<(?:\w+\.)*(?:application|activity|activity-alias|service|receiver|provider)\b[^>]*?android:name="\.?([A-Za-z0-9_.]+)"'
    for m in re.finditer(pat, text):
        name = m.group(1).split('.')[-1]
        if name and name not in out:
            out.append(name)
    return out


def hand_screens(tree):
    """(id, title, body, line) لكل شاشة مسجّلة بالإيد — بنفس كون BehaviorCoverageTest.discoverScreens.

    الشاشة بتتسجّل بتلات طرق، وكلها بتوصل للمستخدم:
      · `ScreenDef("id", …)` — في أي ملف، مش `Screens.kt` بس.
      · `SpecRegistry.of("id")` — شاشة مواصفة (العنوان والجسم في `SpecRegistry.kt`).
      · `UDSpec("id", …)` — شاشة بيانات مستخدم؛ `UserDataSpecs.defs()` بيبنيها `ScreenDef` حقيقي
        و`Screens.kt` بيحطها في `Registry.all()`.

    2026-12-20 (عيب قياس مقيس — سبب G79 الأحمر): الأداة كانت بتقرا `Screens.kt` بس، فتعدّ ١٣٢ شاشة
    بينما تست التغطية بيعدّ ١٩٤ (١٣٥ حرفي + ١٢ مواصفة + ٦٢ UDSpec، بعد التوحيد ١٩٤ معرّف فريد).
    مقارنة كونين مختلفين ما بتطابقش أبدًا، وكان الأحمر بيقول «تغطية ناقصة» وهو مش قياس.
    """
    out, seen = [], set()
    spec = os.path.join(tree.src, 'SpecRegistry.kt')
    spec_titles, spec_bodies = {}, {}
    if os.path.isfile(spec):
        scode = read(spec)
        for sm in re.finditer(r'ScreenSpec\(', scode):
            end = call_end(scode, sm.start())
            body = scode[sm.start():end]
            idm = re.search(r'id\s*=\s*"([A-Za-z0-9_]+)"', body)
            tm = re.search(r'title\s*=\s*"((?:[^"\\]|\\.)*)"', body)
            if idm:
                spec_titles[idm.group(1)] = tm.group(1) if tm else ""
                spec_bodies[idm.group(1)] = body
    ud = os.path.join(tree.src, 'UserData.kt')
    ud_specs = {}
    if os.path.isfile(ud):
        for m in re.finditer(r'UDSpec\(\s*"([A-Za-z0-9_]+)"\s*,\s*"((?:[^"\\]|\\.)*)"', tree.raw[ud]):
            ud_specs[m.group(1)] = m.group(2)
    for p in tree.files:
        code = tree.raw[p]
        for m in HAND.finditer(code):
            sid = m.group(1)
            if sid in seen:
                continue
            seen.add(sid)
            end = call_end(code, m.start())
            head = code[m.start():end]
            titles = re.findall(r'"((?:[^"\\]|\\.)*)"', head)
            out.append((sid, titles[1] if len(titles) > 1 else "", balanced(code, end),
                        code.count('\n', 0, m.start()) + 1))
        for m in re.finditer(r'SpecRegistry\.of\(\s*"([A-Za-z0-9_]+)"\s*\)', code):
            sid = m.group(1)
            if sid in seen:
                continue
            seen.add(sid)
            out.append((sid, spec_titles.get(sid, ""), spec_bodies.get(sid, ""),
                        code.count('\n', 0, m.start()) + 1))
    for sid, title in ud_specs.items():
        if sid in seen:
            continue
        seen.add(sid)
        out.append((sid, title, 'UserDataScreen(UserDataSpecs.BY_ID["%s"])' % sid, 0))
    out.sort(key=lambda x: (x[3], x[0]))
    return out


def gen_screens(tree):
    """(id, title) لكل GenEntry — الشاشات المولّدة."""
    p = os.path.join(tree.src, 'Gen713.kt')
    if not os.path.isfile(p):
        return []
    out = []
    for m in GEN.finditer(strip_comments(read(p))):
        out.append((m.group(1), m.group(3)))
    return out


def _find(root, name):
    for p in sorted(glob.glob(os.path.join(root, '**', name), recursive=True)):
        if '/build/' not in p.replace(os.sep, '/'):
            return p
    return None


def kotlin_map_block(text, marker):
    """نص خريطة Kotlin (`<marker> mapOf(...)`) — بالقطع على الأقواس المتوازنة، مش بعلامة نهاية.

    2026-12-20 (عيب قياس مقيس، وهو سبب G79 الأحمر): كان بياخد من `private val behaviour = mapOf(`
    لحد `private val ui =`. إعادة كتابة BehaviorCoverageTest (٢٠٢٦-١٢-١٤) شالت `private val ui =`،
    فـ`j` بقى -1 والشرط `j > i` رجّع **صفر** صفوف بلا أي صوت — وG79 قال «١٣٢ شاشة بلا تغطية»
    والشجرة مغطّاة فعلًا (٣٦). القطع بالقوس المتوازن ما بيعتمدش على اسم متغيّر جاي بعده.
    """
    i = text.find(marker)
    if i < 0:
        return None
    # `marker` بينتهي بالقوس المفتوح نفسه (`mapOf(`) — call_end بيدوّر على أول `(` من الموضع،
    # فبنبدأ من القوس الأخير في العلامة، مش من بعده.
    return text[i:call_end(text, i + len(marker) - 1)]


def tests_map(tree):
    """id → اسم التست من خريطة behaviour + إعلان المصدر من dataSource، واللي موجود فعلًا في ملفات التست."""
    p = _find(tree.root, 'BehaviorCoverageTest.kt') or os.path.join(tree.root, TESTDIR, 'BehaviorCoverageTest.kt')
    ui = _find(tree.root, 'UiTest.kt') or os.path.join(tree.root, TESTDIR, 'UiTest.kt')
    mapped, present, declared = {}, set(), {}
    tree.test_map_note = ''
    if os.path.isfile(p):
        t = read(p)
        seg = kotlin_map_block(t, 'private val behaviour = mapOf(')
        dseg = kotlin_map_block(t, 'private val dataSource = mapOf(')
        if seg is None:
            tree.test_map_note = 'خريطة behaviour مش موجودة في BehaviorCoverageTest.kt'
        else:
            for sid, fun in re.findall(r'"([A-Za-z0-9_]+)"\s+to\s+"([A-Za-z0-9_]+)"', seg):
                mapped[sid] = fun
            if not mapped:
                tree.test_map_note = 'خريطة behaviour مقروءة وصفر صف — القارئ مش فاهم شكلها (مش هعدّها تغطية)'
        if dseg is not None:
            for sid, d in re.findall(r'"([A-Za-z0-9_]+)"\s+to\s+"((?:[^"\\]|\\.)*)"', dseg):
                declared[sid] = d
    # 2026-12-13 (G79 أحمر كاذب): كان بيقرا UiTest.kt بس، وستة تستات سلوك اتنقلت لملفاتها
    # (MonthChallengeTest · RepairWiringTest · DeedsHonorsTest · SurahMapTapsTest · TafsirListScreenTest ·
    # MosquesScreenTest) ⇒ البوابة كانت بتقول «تست مش موجود» وهو موجود وشغّال. بقى بيقرا كل ملفات التست.
    if os.path.isfile(ui):
        present = set(re.findall(r'fun\s+([A-Za-z_]\w*)\s*\(', read(ui)))
    for base in (os.path.join(tree.root, 'app', 'src', 'test'), os.path.join(tree.root, 'core', 'src', 'test')):
        for dirpath, _dirs, files in os.walk(base):
            for f in files:
                if f.endswith('.kt'):
                    try:
                        present |= set(re.findall(r'fun\s+([A-Za-z_]\w*)\s*\(', read(os.path.join(dirpath, f))))
                    except OSError:
                        pass
    return mapped, present, declared


def gen_real_body(tree):
    """`GEN_REAL_BODY` من `GenScreens.kt`: معرّفات ليها جسم حقيقي، فالفلاتر بتمشيها ولو مالهاش لقطة."""
    p = os.path.join(tree.src, 'GenScreens.kt')
    if not os.path.isfile(p):
        return set()
    m = re.search(r'GEN_REAL_BODY:\s*Set<String>\s*=\s*setOf\(([^)]*)\)', read(p))
    return set(re.findall(r'"([A-Za-z0-9_]+)"', m.group(1))) if m else set()


def route_ids(root):
    """معرّفات الكتالوج اللي ليها مسار شغّال في `LegacyRoutes.kt` (مدخل حقيقي، مش لقطة نص)."""
    p = os.path.join(root, 'app', 'src', 'main', 'java', 'com', 'zadmuslim', 'app2', 'LegacyRoutes.kt')
    if not os.path.isfile(p):
        return set()
    return set(re.findall(r'"([A-Za-z0-9_]+)"\s*to\s*"', read(p)))


def snap_ids(tree):
    p = os.path.join(tree.root, SNAP)
    if not os.path.isfile(p):
        return None
    try:
        d = json.loads(read(p))
        return set(d.keys()) if isinstance(d, dict) else set()
    except Exception:
        return set()


def analyse(root):
    tree = Tree(root)
    snaps = snap_ids(tree)
    mapped, present, declared = tests_map(tree)
    routes = route_ids(tree.root)
    screens = []

    for sid, title, body, line in hand_screens(tree):
        # جذور الشاشة = الملفات اللي بتعرّف الرموز اللي في جسمها هي بس. `Screens.kt` نفسها مش جذر:
        # لو كانت جذر، كل شاشة كانت هتورّث مصادر كل الشاشات التانية وكل حاجة تبان «موصولة».
        names = IDENT.findall(body)
        roots = []
        for name in names:
            roots.extend(tree.by_name(name))
        # عمق ٢: رموز الجسم + الرموز اللي في جسم الملفات اللي بتعرّفها. أضيق من التعدّي الكامل
        # (اللي بيخلّي كل شاشة «موصولة» لأن `Store` محطة بتوصل لكل حاجة)، وأوسع من القراءة المباشرة
        # (اللي بترمي الشاشات اللي بتفوّض الرسم لملف تاني). الشاشة اللي جسمها بيوصل لملف ميت = يتيم.
        front = set(roots)
        for f in list(roots):
            for name in IDENT.findall(code_only(tree.raw.get(f, ""))):
                front.update(tree.by_name(name))
        providers = set(PROVIDERS) & set(names)
        for f in front:
            providers |= set(PROVIDERS) & set(IDENT.findall(code_only(tree.raw.get(f, ""))))
        providers = sorted(providers)
        direct = [n for n in names if n in PROVIDERS]
        direct = list(dict.fromkeys(direct))
        files = sorted(tree.rel[f] for f in tree.closure(roots) if f != os.path.join(tree.src, 'Screens.kt'))
        screens.append({
            "id": sid, "kind": "hand", "title": title, "line": line,
            "draws": drawer(tree, names),
            "reads": direct,
            "sources": providers,
            "modules": len(files),
            "test": mapped.get(sid, ""),
            # 2026-12-20: نفس قاعدة BehaviorCoverageTest.coveredIds — إعلان `unread:` معناه
            # «الشاشة بتقرا بيانات وجسم التست مابيسمّي النداء»، فمش مغطّاة. قبل كده الأداة كانت
            # بتعدّها مغطّاة وG79 يطابق رقمين بيقيسوا حاجتين مختلفتين.
            "test_counts": bool(mapped.get(sid)) and not declared.get(sid, "").startswith("unread:"),
            "test_present": bool(mapped.get(sid) and mapped[sid] in present),
            "snap_entry": (sid in snaps) if snaps is not None else None,
        })

    hand_ids = {s[0] for s in hand_screens(tree)}
    for sid, title in gen_screens(tree):
        if sid in hand_ids:
            continue  # genDefs بيسقط المولّدة اللي ليها شاشة يدوية (Registry.all: skip)
        roots = []
        for name in ("ContentScreen",):
            roots.extend(tree.by_name(name))
        reached = tree.reach_symbols(roots) if roots else set()
        providers = sorted(set(PROVIDERS) & reached)
        screens.append({
            "id": sid, "kind": "gen", "title": title, "line": 0,
            "draws": tree.rel[tree.by_name("ContentScreen")[0]] if tree.by_name("ContentScreen") else "GenScreens.kt",
            "reads": ["Snaps"],
            "sources": providers,
            "modules": len(tree.closure(roots)) if roots else 0,
            "test": mapped.get(sid, ""),
            "test_counts": bool(mapped.get(sid)) and not declared.get(sid, "").startswith("unread:"),
            "test_present": bool(mapped.get(sid) and mapped[sid] in present),
            "snap_entry": (sid in snaps) if snaps is not None else None,
        })

    # الموديولات: كل ملف معرّف فيه كائن/دالة، والوصول من السجل أو من نقطة الدخول.
    roots = [os.path.join(tree.src, n) for n in ('Screens.kt', 'MainActivity.kt', 'GenScreens.kt')]
    roots = [r for r in roots if r in tree.edges]
    # 2026-12-12: مدخلات المانيفست جزء من التعدّي. النظام بينده على الـreceiver/الـservice،
    # فغياب حافة كود مش دليل إن الموديول ميت (RamadanWidget كان بيتقال عليه يتيم وهو widget شغال).
    roots += [f for n in manifest_entry_points(tree) for f in tree.by_name(n)]
    reached = tree.closure(roots)
    modules = []
    for p in tree.files:
        names = sorted({n for n, q in tree.decl.items() if q == p} | {n for n, q in tree.fun.items() if q == p})
        if not names:
            continue
        modules.append({"file": tree.rel[p], "declares": names, "reached": p in reached})

    wired = [s for s in screens if s["sources"]]
    orphans = [s for s in screens if not s["sources"]]
    # 2026-12-20 (عيب قياس): «مولّدة بلا مدخل» كانت بتعدّ أي شاشة مولّدة مالهاش لقطة، ولو ليها
    # **مسار شغّال** في LegacyRoutes (١١٨ شاشة) أو **جسم حقيقي** في GEN_REAL_BODY. اللي بيفتح على
    # شاشة حقيقية له مدخل — مش ميت.
    real_body = gen_real_body(tree)
    dead_snap = [s for s in screens
                 if s["kind"] == "gen" and s["snap_entry"] is False
                 and s["id"] not in routes and s["id"] not in real_body]
    # 2026-12-20: «غير المغطّى» = كل شاشة مسجّلة بلا تست مقيس، **بغضّ النظر عن مصدرها** — نفس
    # تعريف `BehaviorCoverageTest` (`registered - coveredIds()`). قبل كده كان بيشترط `sources`،
    # فشاشة جديدة بلا مصدر مكانت بتظهر في عدّاد التغطية أبدًا (بتظهر في «يتامى» بس).
    uncovered = [s for s in screens if s["kind"] == "hand" and not s["test_counts"]]
    stale_tests = [s for s in screens if s["test"] and not s["test_present"]]
    module_orphans = [m for m in modules if not m["reached"]]
    return {
        "screens": len(screens),
        "hand": len([s for s in screens if s["kind"] == "hand"]),
        "gen": len([s for s in screens if s["kind"] == "gen"]),
        "wired": len(wired),
        "orphans": orphans,
        "modules": len(modules),
        "module_orphans": module_orphans,
        "uncovered": uncovered,
        "stale_tests": stale_tests,
        "dead_snap": dead_snap,
        "snap_known": snaps is not None,
        "test_map_note": getattr(tree, "test_map_note", ""),
        "registered": sorted(s["id"] for s in screens if s["kind"] == "hand"),
        "covered": sorted(s["id"] for s in screens if s["kind"] == "hand" and s["test_counts"]),
        "rows": screens,
    }


HEADER = ["screen", "kind", "title", "draws", "reads", "sources_reached", "modules", "test", "test_present", "snap_entry", "status",
          "removed_reason", "removed_ref"]

REMOVED = os.path.join("tools", "SCREENS_REMOVED.tsv")


def removed_rows(root, live):
    """سطور الشاشات المشالة: **مش بتتشال من الخريطة، بتتعلّم** (قرار الأب 2026-12-12).

    المصدر الوحيد للحقيقة هو `tools/SCREENS_REMOVED.tsv` (الاسم + السبب). أي id فيه ومش في الشجرة
    بيطلع سطرًا بحالة `REMOVED`، وسببه، ومرجع سطره في السجل — فحد يقرا الخريطة ما يفتكرش إنه شغال.
    """
    p = os.path.join(root, REMOVED)
    if not os.path.isfile(p):
        return []
    out = []
    for i, line in enumerate(open(p, encoding="utf-8").read().split("\n"), 1):
        if not line.strip() or line.startswith("#"):
            continue
        f = line.split("\t")
        sid = f[0].strip()
        if not sid or sid in live:
            continue
        out.append((sid, f[1].strip() if len(f) > 1 else "", "%s:%d" % (REMOVED.replace(os.sep, "/"), i)))
    return out


def write_tsv(res, path, root="."):
    lines = ["\t".join(HEADER)]
    live = set()
    for s in res["rows"]:
        live.add(s["id"])
        status = "wired" if s["sources"] else "orphan"
        if s["kind"] == "gen" and s["snap_entry"] is False:
            status += "+no_snap"
        if s["kind"] == "hand" and s["sources"] and not s["test"]:
            status += "+uncovered"
        lines.append("\t".join([
            s["id"], s["kind"], s["title"].replace("\t", " "), s["draws"],
            ",".join(s.get("reads") or []) or "-", str(len(s["sources"])), str(s["modules"]), s["test"] or "-",
            "yes" if s["test_present"] else ("-" if not s["test"] else "NO"),
            "-" if s["snap_entry"] is None else ("yes" if s["snap_entry"] else "no"),
            status, "-", "-",
        ]))
    for sid, reason, ref in removed_rows(root, live):
        lines.append("\t".join([sid, "removed", "-", "-", "-", "0", "0", "-", "-", "-",
                                "REMOVED", reason or "-", ref]))
    os.makedirs(os.path.dirname(path) or ".", exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    return len(lines) - 1


def summary(res):
    return ("شاشات=%(screens)d (يدوي=%(hand)d · مولّد=%(gen)d) · موصولة=%(wired)d · يتامى=%(orphans_n)d"
            " · موديولات=%(modules)d · موديولات_بلا_مستهلك=%(mo_n)d · تغطية_ناقصة=%(unc)d"
            " · تستات_مش_موجودة=%(stale)d · مولّدة_بلا_مدخل=%(dead)d%(snap)s") % {
        "screens": res["screens"], "hand": res["hand"], "gen": res["gen"], "wired": res["wired"],
        "orphans_n": len(res["orphans"]), "modules": res["modules"],
        "mo_n": len(res["module_orphans"]), "unc": len(res["uncovered"]),
        "stale": len(res["stale_tests"]), "dead": len(res["dead_snap"]),
        "snap": "" if res["snap_known"] else " · screens_snap.json مش في الشجرة",
    }


def main(argv):
    root = os.path.abspath(argv[1] if len(argv) > 1 and not argv[1].startswith("-") else ".")
    out = None
    if "--out" in argv:
        out = argv[argv.index("--out") + 1]
    res = analyse(root)
    if out:
        write_tsv(res, out if os.path.isabs(out) else os.path.join(root, out), root)
    if "--json" in argv:
        print(json.dumps({
            "screens": res["screens"], "hand": res["hand"], "gen": res["gen"], "wired": res["wired"],
            "orphans": [s["id"] for s in res["orphans"]],
            "modules": res["modules"],
            "module_orphans": [m["file"] for m in res["module_orphans"]],
            "uncovered": [s["id"] for s in res["uncovered"]],
            "stale_tests": [s["id"] for s in res["stale_tests"]],
            "dead_snap": len(res["dead_snap"]),
            "snap_known": res["snap_known"],
        }, ensure_ascii=False, indent=1))
        return 0
    print(summary(res))
    for s in res["orphans"][:12]:
        print("  يتيمة: %s (%s)" % (s["id"], s["kind"]))
    for m in res["module_orphans"][:12]:
        print("  موديول بلا مستهلك: %s — %s" % (m["file"], ", ".join(m["declares"][:3])))
    for s in res["uncovered"][:12]:
        print("  بلا تغطية: %s" % s["id"])
    for s in res["stale_tests"][:12]:
        print("  تست مش موجود: %s -> %s" % (s["id"], s["test"]))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
