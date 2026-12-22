#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""خريطة الوصول — مين بيوصل لمين، ومين مسجّل ومحدش يقدر يفتحه، ومين بيشاور على شاشة مش موجودة.

بيتقري من المصدر (زي integration_map.py)، مش من عدّاد مكتوب:

  · الشاشات المسجّلة: `ScreenDef(...)` في Screens.kt + `GEN_ENTRIES` في Gen713.kt ناقص اللي اليد ماسكاه.
  · الرئيسية: `homePages(defs, layout)` بتقطّع **كل** الـdefs لصفحات (مفيش فلتر) و`HomeScreen` بيرسم
    لكل واحدة تاج `home_<id>` — فالوصول من الرئيسية = كل المسجّل، وده بيتأكد من نص الدالة نفسها.
  · مسارات الوصول: كل هدف تنقّل في الكود — `Nav.go("X")` و`Nav.target = "X"` و`DockItem("X"` — ومعاه
    `LegacyRoutes.destinations` (قيمها لازم تكون شاشات مسجّلة، لأن `RoutedLegacyScreen` بيفتحها).
  · الهدف اللي مش شاشة مسجّلة = **رابط ميت**: الـhost بيدوّر على `defs.firstOrNull { it.id == nt }`
    فلو مش لاقيها الشاشة ما بتتفتحش، والضغطة بتبقى ولا حاجة. النداءات بالمتغيّر بتتطبع «غير مقيسة»
    بدل ما تتعدّى بصمت.

    python3 tools/reach_map.py <tree> [--json] [--fail]
"""
import glob
import json
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import integration_map as im  # noqa: E402

NAV_GO = re.compile(r'Nav\.go\(\s*"([A-Za-z0-9_]+)"')
NAV_SET = re.compile(r'Nav\.target\s*=\s*"([A-Za-z0-9_]+)"')
DOCK = re.compile(r'DockItem\(\s*"([A-Za-z0-9_]+)"')
LEGACY = re.compile(r'"([A-Za-z0-9_]+)"\s*to\s*"([A-Za-z0-9_]+)"')
NAV_DYN = re.compile(r'Nav\.go\(\s*([A-Za-z_]\w*)\s*[,)]|Nav\.go\(\s*"[^"]*"\s*\+')
HOME_EMIT = re.compile(r'homePages\(')
ALL_SRC = re.compile(r'Registry\.all\(\)')


def strip_keep_lines(text):
    """زي strip_comments بس بيحافظ على عدد السطور — عشان `file:line` اللي بيتبعت يبقى صح."""
    text = re.sub(r'/\*.*?\*/', lambda m: '\n' * m.group(0).count('\n'), text, flags=re.S)
    return re.sub(r'//[^\n]*', '', text)


def kt_files(tree):
    """كل ملفات Kotlin تحت app/src (مش مجلد واحد مكتوب بالإيد، ومش بس اللي integration_map فهرسه)."""
    root = tree.root
    # كود التطبيق بس: تستات الوحدة بتنده Nav.go بمتغيّرات ومش مسارات وصول للمستخدم.
    return sorted(glob.glob(os.path.join(root, 'app', 'src', 'main', '**', '*.kt'), recursive=True))


def scan(root):
    tree = im.Tree(root)
    hand = [(sid, title) for sid, title, _b, _l in im.hand_screens(tree)]
    hand_ids = {sid for sid, _ in hand}
    gen_path = os.path.join(root, im.SRC, 'Gen713.kt')
    gen_ids = ([m.group(1) for m in im.GEN.finditer(im.strip_comments(im.read(gen_path)))]
               if os.path.isfile(gen_path) else [])
    generated = [g for g in gen_ids if g not in hand_ids]
    registered = hand_ids | set(generated)

    edges = []       # (target, file, line, kind)
    dynamic = []     # (file, line, text)
    # 2026-12-22 (قرار main): جدولان حرفيان في مكان واحد = مصدر حقيقة، مش تكرار:
    # `NavShape.TAB_DESTS` (تبويبات فوق) و`AboutApp.doors` (مداخل «عن التطبيق»). أهدافهم بتتحسب
    # أهداف معرّفة، وأي id فيهم **مش شاشة مسجّلة** = رابط ميت ⇒ البوابة تحمرّ بالاسم.
    def _table_ids(fname, decl, second=False):
        p = os.path.join(root, 'app', 'src', 'main', 'java', 'com', 'zadmuslim', 'app2', fname)
        if not os.path.isfile(p):
            return []
        t = strip_keep_lines(im.read(p))
        m = re.search(decl + r'(.*?)\n\s*\)', t, re.S)
        if not m:
            return []
        pat = r'"[^"]*"\s+to\s+"([A-Za-z0-9_]+)"' if second else r'"([A-Za-z0-9_]+)"\s+to\s+"'
        return re.findall(pat, m.group(1))
    tab_file = 'app/src/main/java/com/zadmuslim/app2/NavShapes.kt'
    doors_file = 'app/src/main/java/com/zadmuslim/app2/AboutApp.kt'
    tab_ids = _table_ids('NavShapes.kt', r'val\s+TAB_DESTS[^=]*=\s*listOf\(')
    door_ids = _table_ids('AboutApp.kt', r'val\s+doors[^=]*=\s*listOf\(')
    # 2026-12-22: `LegacyRoutes.destinations` = جدول مسارات (معرّف قديم to الوجهة). **الوجهة** هي الهدف.
    route_ids = _table_ids('LegacyRoutes.kt', r'val\s+destinations[^=]*=\s*mapOf\(', second=True)
    # 2026-12-22: `SpecRegistry` صفوفها فيها `go = "x"` — الهدف مكتوب في السجل، فبيتقرا منه.
    def _spec_go_ids():
        p = os.path.join(root, 'app', 'src', 'main', 'java', 'com', 'zadmuslim', 'app2', 'SpecRegistry.kt')
        if not os.path.isfile(p):
            return []
        return re.findall(r'go\s*=\s*"([A-Za-z0-9_]+)"', strip_keep_lines(im.read(p)))
    spec_ids = _spec_go_ids()
    edges.extend((x, 'app/src/main/java/com/zadmuslim/app2/SpecRegistry.kt', 0, 'spec') for x in spec_ids)
    edges.extend((x, doors_file.replace('AboutApp.kt', 'LegacyRoutes.kt'), 0, 'route') for x in route_ids)
    edges.extend((x, tab_file, 0, 'tab') for x in tab_ids)
    edges.extend((x, doors_file, 0, 'door') for x in door_ids)
    for path in kt_files(tree):
        raw = strip_keep_lines(im.read(path))
        rel = tree.rel.get(path, os.path.relpath(path, root))
        for i, line in enumerate(raw.split('\n'), 1):
            for rx, kind in ((NAV_GO, 'Nav.go'), (NAV_SET, 'Nav.target'), (DOCK, 'DockItem')):
                for m in rx.finditer(line):
                    edges.append((m.group(1), rel, i, kind))
            for m in NAV_DYN.finditer(line):
                # الهدف ممكن يكون متغيّر من جدول `when` فوقه في نفس الدالة: نلمّ القيم الحرفية
                table = []
                for back in raw.split('\n')[max(0, i - 25):i]:
                    table += re.findall(r'->\s*"([A-Za-z0-9_]+)"', back)
                if table:
                    edges.extend((x, rel, i, 'table') for x in table)
                else:
                    dynamic.append((rel, i, line.strip()[:120]))

    # أهداف تنقّل جاية من بيانات مش من كود: شاشة بتمرّر `Nav.go(it)` جوه callback وبتقرا `Assets.<x>`
    # (دليل الاستخدام). الأداة بتحل `<x>` لملف الأصل وبتقيس كل id جوّه ملف الأصل.
    data_nav = []
    for path in kt_files(tree):
        raw = strip_keep_lines(im.read(path))
        rel = tree.rel.get(path, os.path.relpath(path, root))
        _lines = raw.split('\n')
        for i, line in enumerate(_lines, 1):
            if 'Nav.go(' not in line:
                continue
            m = re.search(r'Assets\.([A-Za-z0-9_]+)', line)
            if not m:
                # 2026-12-22: الهدف المتغيّر جوّه شاشة بتاخد أصلها من `Assets.<x>` — الشاشة نفسها
                # (`ScreenDef("guide", …, Guide.sections(Assets.guide)…)`) هي اللي بتعرّف المعرّفات،
                # والـ`Nav.go(it)` جوّاها سطر لوحده. قبل كده الأداة كانت بتدور في نفس السطر بس،
                # فـ`guide` كان بيتسجّل «هدف متغيّر» وهو متولّد من أصل مشحون في الشجرة.
                for back in _lines[max(0, i - 4):i - 1]:
                    if 'ScreenDef(' in back:
                        m = re.search(r'Assets\.([A-Za-z0-9_]+)', back)
                        if m:
                            break
            if not m:
                continue
            field = m.group(1)
            hits = []
            for cand in (field + '.js', os.path.join('data', field + '.js')):
                f = os.path.join(root, 'app', 'src', 'main', 'assets', cand)
                if os.path.isfile(f):
                    hits.append(f)
            if not hits:
                data_nav.append({"screen_line": "%s:%d" % (rel, i), "asset": field,
                                 "file": None, "ids": [], "dead": None})
                continue
            raw_js = im.read(hits[0])
            ids = re.findall(r'"id"\s*:\s*"([A-Za-z0-9_]+)"', raw_js)
            data_nav.append({"screen_line": "%s:%d" % (rel, i), "asset": field,
                             "file": tree.rel.get(hits[0], os.path.relpath(hits[0], root)),
                             "ids": ids, "dead": [x for x in ids if x not in registered]})

    legacy = []
    lpath = os.path.join(root, im.SRC, 'LegacyRoutes.kt')
    if os.path.isfile(lpath):
        raw = im.strip_comments(im.read(lpath))
        for i, line in enumerate(raw.split('\n'), 1):
            for m in LEGACY.finditer(line):
                legacy.append((m.group(1), m.group(2), tree.rel.get(lpath, 'LegacyRoutes.kt'), i))

    # الرئيسية: هل الـdefs اللي بتوصل لـHomeScreen هي Registry.all() نفسها بلا فلتر؟
    # لو أيوه، كل شاشة مسجّلة ليها بلاطة `home_<id>` — والوصول مش استنتاج من عدّاد، ده نص الكود.
    home_src = []
    home_feeds_all = False
    home_defined = False
    registry_used = False
    for path in kt_files(tree):
        raw = strip_keep_lines(im.read(path))
        rel = tree.rel.get(path, os.path.relpath(path, root))
        for i, line in enumerate(raw.split('\n'), 1):
            if ALL_SRC.search(line):
                registry_used = True
            if HOME_EMIT.search(line) or ALL_SRC.search(line) or re.search(r'HomeScreen\(defs', line) \
                    or re.search(r'val defs\s*=', line):
                home_src.append((rel, i, line.strip()[:120]))
                if re.search(r'val defs\s*=.*Registry\.all\(\)', line):
                    home_feeds_all = not re.search(r'\.(filter|take|drop|sorted|distinct|minus)\b', line)
                    home_defined = True
    if not any('HomeScreen(defs' in h[2] for h in home_src):
        home_feeds_all = False

    # محور الرئيسية: مش كفاية إن `val defs = Registry.all()`؛ لازم HomeScreen ترسم بلاطة لكل def.
    # لو الملف موجود ومش مقدرين نأكد ده، البوابة بتفشل — مش بتفترض.
    home_tiles = None
    home_file = None
    for path in kt_files(tree):
        raw = strip_keep_lines(im.read(path))
        if re.search(r'fun HomeScreen\(\s*defs\s*:', raw):
            home_file = tree.rel.get(path, os.path.relpath(path, root))
            takes_all = bool(re.search(r'homePages\(\s*defs\b', raw))
            tags = bool(re.search(r'homeTag\(', raw) or re.search(r'"home_"\s*\+', raw))
            filters = re.search(r'\b(defs|pages)\s*\.\s*(filter|take|drop|distinct|minus|slice)\b', raw)
            home_tiles = {"file": home_file, "homePages_defs": takes_all,
                          "tile_tag": tags, "filters": filters.group(0) if filters else None}
            break

    targets = {}
    for t, f, ln, kind in edges:
        targets.setdefault(t, []).append((f, ln, kind))
    dead_nav = sorted(t for t in targets if t not in registered)
    dead_legacy = sorted({v for _k, v, _f, _l in legacy if v not in registered})

    # الوصول: بلاطات الرئيسية (لو الـdefs = Registry.all) ∪ كل هدف تنقّل موصول بشاشة مسجّلة.
    # لو الرئيسية مش بتاخد السجل كله، مفيش استنتاج — بنقول «غير مقيس» وبنسمّي كل المسجّل.
    reachable = set(registered) if home_feeds_all else set()
    reachable |= set(t for t in targets if t in registered)
    unreachable = sorted(registered - reachable)

    return {
        "registered": len(registered), "hand": len(hand_ids), "generated": len(generated),
        "edges": len(edges), "nav_targets": len(targets),
        "dead_nav": [{"target": t, "where": targets[t]} for t in dead_nav],
        "dead_legacy": [{"target": t, "from": [k for k, v, _f, _l in legacy if v == t]} for t in dead_legacy],
        "unreachable": unreachable,
        "dynamic": dynamic,
        "legacy_pairs": len(legacy),
        "data_nav": data_nav,
        "home_feeds_all": home_feeds_all,
        "home_defined": home_defined,
        "home_tiles": home_tiles,
        "registry_used": registry_used,
        "home_evidence": home_src,
    }


# ===== 2026-08-43 (قرار main): «غير مقيس» شرط، مش رقم في السطر =====
# G78 كانت بترجّع PASS وفي سطرها `غير_مقيس=13`. رقم في سطر مش بوابة: ١٣ هدف مش مقيس
# (١٢ نداء هدفه محسوب وقت التشغيل + ١ هدف أصله `oi` مش في الشجرة) كانوا بيمشّوا أخضر.
# القاعدة دلوقتي: كل موضع غير مقيس لازم يكون **مسجّل بالاسم في baseline** بسبب مكتوب.
# موضع جديد مش في الـbaseline ⇒ FAIL. موضع اتصلح واختفى ⇒ FAIL كمان (الـbaseline متأخر).
BASELINE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "REACH_DYNAMIC.tsv")


# 2026-12-13 (قرار main): المفتاح **مش رقم السطر**. الـbaseline كان بيمفتح على `file:line`، فأي
# تعديل فوق موضع في `MainActivity.kt`/`Screens.kt` بيزحزح ٩ سطور والبوابة بتحمرّ كذبًا (نفس عيب
# G108 بـ`index` بدل `rindex`، ونفس عيب P7 اللي بيلاقي الاسم في سطر الاستخدام).
# المفتاح دلوقتي: (kind · file · الدالة الحاوية · ترتيب الموضع جوه الدالة). السطر للعرض بس.
_DECL = re.compile(r'^\s*(?:@\w+\s*)*(?:private |internal |public |override |suspend )*fun\s+'
                   r'(?:<[^>]*>\s*)?(?:[\w.]+\.)?(\w+)\s*\(')


def _enclosing_fun(lines, idx):
    """اسم الدالة الحاوية للسطر `idx` (0-based) — أو `<top>` لو مفيش."""
    for i in range(idx, -1, -1):
        m = _DECL.match(lines[i])
        if m:
            return m.group(1)
    return "<top>"


def unmeasured_sites(root):
    """[(kind, file, line, reason, ident)] — كل هدف تنقّل مش مقيس ثابتًا.

    `ident` هو المفتاح الثابت: الدالة الحاوية + ترتيب الموضع جواها. مش بيتغيّر لما الكود فوقه يطول.
    """
    r = scan(root)
    out = []
    cache = {}

    def lines_of(f):
        if f not in cache:
            p = os.path.join(root, f)
            try:
                cache[f] = strip_keep_lines(im.read(p)).split('\n')
            except Exception:  # noqa: BLE001
                cache[f] = []
        return cache[f]

    def push(kind, f, ln, reason, base_ident):
        ls = lines_of(f)
        fn = _enclosing_fun(ls, max(0, (ln or 1) - 1)) if ls else "<top>"
        # ترتيب الموضع جوه نفس الدالة — ثابت ما دام عدد المواضع جواها ما اتغيرش.
        seen = sum(1 for o in out if o[0] == kind and o[1] == f and o[4].startswith(fn + "#"))
        out.append((kind, f, ln, reason, "%s#%d" % (fn, seen + 1)))

    for f, ln, snippet in r["dynamic"]:
        push("نداء_محسوب", f, ln, "هدف التنقّل متغيّر وقت التشغيل: " + snippet.strip()[:90], "")
    for d in r["data_nav"]:
        if d.get("dead") is None:
            push("هدف_من_بيانات", d.get("screen_line", "?"), 0,
                 "معرّفات الشاشة بتيجي من أصل `%s` مش في الشجرة" % d.get("asset", "?"),
                 "asset:" + str(d.get("asset", "?")))
    return sorted(out)


def write_baseline(root):
    rows = unmeasured_sites(root)
    with open(BASELINE, "w", encoding="utf-8") as f:
        f.write("# مواضع «غير مقيس» المسموحة في G78 — كل سطر: kind · file · ident · file:line (للعرض) · reason\n")
        f.write("# المفتاح هو (kind · file · ident). رقم السطر للعرض بس — مش بيكسر البوابة لما يتزحزح.\n")
        f.write("# يتولّد بـ: python3 tools/reach_map.py . --write-baseline — ممنوع يتعدّل بالإيد\n")
        for kind, fpath, ln, reason, ident in rows:
            f.write("%s\t%s\t%s\t%s:%d\t%s\n" % (kind, fpath, ident, fpath, ln, reason))
    return len(rows)


def _baseline_keys():
    """{(kind, file, ident)} — ولا رقم سطر واحد جوه المفتاح."""
    if not os.path.isfile(BASELINE):
        return None
    keys = set()
    for line in open(BASELINE, encoding="utf-8"):
        if line.startswith("#") or not line.strip():
            continue
        parts = line.rstrip("\n").split("\t")
        if len(parts) < 3:
            # صيغة قديمة (kind · file:line · reason) — مرفوضة: المفتاح كان رقم سطر.
            raise SystemExit("REACH_DYNAMIC.tsv بصيغة قديمة (مفتاح برقم سطر) — أعد توليده: "
                             "python3 tools/reach_map.py . --write-baseline")
        keys.add((parts[0], parts[1], parts[2]))
    return keys


def gate(root):
    """بوابة الوصول بنفس عقد gates.py: (ok, سطر). بتفشل بالأسماء والأرقام، مش بكلمة."""
    try:
        r = scan(root)
    except Exception as e:  # noqa: BLE001
        return False, "الفحص وقع: %s" % (e,)
    dead = r["dead_nav"] + [{"target": x["target"]} for x in r["dead_legacy"]]
    dead_data = [d for d in r["data_nav"] if d["dead"]]
    unmeasured = len(r["dynamic"]) + len([d for d in r["data_nav"] if d["dead"] is None])
    line = ("مسجّلة=%d · أهداف_تنقّل=%d · روابط_ميتة=%d · مسارات_قديمة_ميتة=%d · "
            "روابط_ميتة_من_بيانات=%d · بلا_مسار_وصول=%s · غير_مقيس=%d"
            % (r["registered"], r["nav_targets"], len(r["dead_nav"]), len(r["dead_legacy"]),
               len(dead_data), (len(r["unreachable"]) if r["home_feeds_all"] else "غير_مقيس"), unmeasured))
    if dead:
        line += " — " + "، ".join("ميت:" + d["target"] for d in dead[:12])
    for d in dead_data:
        line += " — من بيانات:%s(%s)" % (d["file"], "،".join(d["dead"][:6]))
    if r["registered"] == 0:
        return False, "صفر شاشة مسجّلة (Screens.kt بلا `val hand = listOf(...)`) — مفيش هدف تنقّل يتقاس"
    if not r["registry_used"]:
        # مفيش host ⇒ محور «الوصول من الرئيسية» مش مقيس، بس الروابط الميتة لسه بتتحاسب.
        dead_only = len(r["dead_nav"]) + len(r["dead_legacy"]) + len(dead_data)
        return dead_only == 0, ("غير مقيس: مفيش `Registry.all()` في الشجرة (مفيش host) — الوصول من الرئيسية مش مقيس · "
                                "روابط_ميتة=%d" % dead_only)
    ht = r["home_tiles"]
    if ht is not None and not (ht["homePages_defs"] and ht["tile_tag"]):
        return False, line + (" — %s مش بترسم بلاطة لكل def (homePages(defs)=%s · تاج home_<id>=%s): "
                              "الوصول من الرئيسية غير مقيس" % (ht["file"], ht["homePages_defs"], ht["tile_tag"]))
    if ht is not None and ht["filters"]:
        return False, line + (" — %s بتقص الـdefs (%s): شاشات مسجّلة محدش يوصلها" % (ht["file"], ht["filters"]))
    if not r["home_feeds_all"]:
        return False, line + " — الرئيسية بتفلتر السجل: الوصول غير مقيس (%d شاشة)" % len(r["unreachable"])
    if r["unreachable"]:
        line += " — بلا مسار:" + "،".join(r["unreachable"][:12])
    # 2026-12-12: «غير مقيس» بقى شرط — لازم يطابق الـbaseline بالاسم، مش رقم في السطر.
    sites = unmeasured_sites(root)
    have = {(k, f, ident) for k, f, ln, _, ident in sites}
    where = {(k, f, ident): "%s:%s" % (f, ln) for k, f, ln, _, ident in sites}
    base = _baseline_keys()
    if base is None:
        return False, line + " — غير مقيس بلا baseline (tools/REACH_DYNAMIC.tsv مش موجود): %d موضع مش مسجّل" % len(sites)
    new = sorted(have - base)
    gone = sorted(base - have)
    if new:
        line += " — غير مقيس جديد مش مسجّل=%d: %s" % (
            len(new), "، ".join("%s@%s(%s)" % (ident, f, where.get((k, f, ident), "?")) for k, f, ident in new[:8]))
    if gone:
        line += " — baseline فيه مواضع اتصلحت/اختفت=%d: %s" % (
            len(gone), "، ".join("%s@%s" % (ident, f) for k, f, ident in gone[:8]))
    return (not dead and not dead_data and not r["unreachable"] and not new and not gone), line


def main():
    args = [a for a in sys.argv[1:] if not a.startswith('-')]
    root = args[0] if args else '.'
    if '--write-baseline' in sys.argv:
        n = write_baseline(root)
        print("wrote %s (%d موضع)" % (BASELINE, n))
        return 0
    res = scan(root)
    if '--json' in sys.argv:
        print(json.dumps(res, ensure_ascii=False, indent=1))
        return 1 if (res["dead_nav"] or res["dead_legacy"] or res["unreachable"]) else 0
    print("شاشات_مسجّلة=%d (يدوي=%d · مولّد=%d) · حواف_تنقّل=%d · أهداف=%d · مسارات_قديمة=%d"
          % (res["registered"], res["hand"], res["generated"], res["edges"], res["nav_targets"], res["legacy_pairs"]))
    print("الرئيسية_بتقرا_السجل_كله=%s (دليل: %s)" % (
        "أيوه" if res["home_feeds_all"] else "لأ",
        " · ".join("%s:%d" % (h[0], h[1]) for h in res["home_evidence"][:4])))
    print("روابط_ميتة_في_التنقّل=%d · روابط_ميتة_في_المسارات_القديمة=%d · بلا_مسار_وصول=%d · نداءات_غير_مقيسة=%d"
          % (len(res["dead_nav"]), len(res["dead_legacy"]), len(res["unreachable"]), len(res["dynamic"])))
    for d in res["dead_nav"]:
        where = "، ".join("%s:%d(%s)" % (w[0], w[1], w[2]) for w in d["where"][:6])
        print("  رابط ميت: %s ← %s" % (d["target"], where))
    for d in res["dead_legacy"]:
        print("  مسار قديم لشاشة مش موجودة: %s ← %s" % (d["target"], "، ".join(d["from"][:8])))
    for sid in res["unreachable"][:60]:
        print("  بلا مسار وصول: %s" % sid)
    for d in res["data_nav"]:
        if d["dead"] is None:
            print("  غير مقيس: هدف تنقّل من أصل %s (%s) — ملف الأصل مش موجود" % (d["asset"], d["screen_line"]))
        elif d["dead"]:
            print("  رابط ميت من بيانات: %s → %s ← %s" % (d["file"], "، ".join(d["dead"]), d["screen_line"]))
        else:
            print("  هدف تنقّل من بيانات: %s · ids=%d · ميت=0" % (d["file"], len(d["ids"])))
    for f, ln, text in res["dynamic"]:
        print("  غير مقيس: %s:%d %s" % (f, ln, text))
    if '--fail' in sys.argv and (res["dead_nav"] or res["dead_legacy"] or res["unreachable"]):
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())

# ─────────────────────────────────────────────────────────────────────────────────────────────
# G81 — «مستهلك مباشر»: محور تاني جانب G79 مش بديل عنه.
# G79 بيسأل: «هل فيه مسار من شاشة للملف ده؟» (تعدّي) — بيمسك الموديول الميت.
# G81 بيسأل: «مين بينادي الملف ده مباشرة، ملف بملف؟» (in-degree على رسم الاستدعاء، خطوة واحدة)
# — بيمسك الموديول اللي بيوصل من شاشة عن طريق محطة عامة بس، ومحدش بيناديه هو نفسه.
# الرقمين مع بعض بيمنعوا الغلط في الاتجاهين: التعدّي بيفضل واسع (كل حاجة موصولة)،
# والمباشر بيفضل ضيق (كل ملف له نداء). ومين بيتنده من AndroidManifest بيتحسب مستهلك.
# ─────────────────────────────────────────────────────────────────────────────────────────────
def direct_consumers(root):
    tree = im.Tree(root)
    src = tree.src
    files = [f for f in tree.files if f.startswith(src)]
    refs = {}
    for f in files:
        names = set(im.IDENT.findall(im.code_only(tree.raw.get(f, ''))))
        out = set()
        for n in names:
            out.update(tree.by_name(n))
        out.discard(f)
        refs[f] = out
    indeg = {}
    for f, out in refs.items():
        for g in out:
            indeg[g] = indeg.get(g, 0) + 1
    man = ''
    mp = os.path.join(root, 'app', 'src', 'main', 'AndroidManifest.xml')
    if os.path.isfile(mp):
        man = im.read(mp)
    man_names = set(re.findall(r'android:name="\.?([A-Za-z0-9_.]+)"', man))
    zero = []
    for f in files:
        rel = tree.rel[f]
        if indeg.get(f, 0) > 0:
            continue
        decls = set(re.findall(r'(?:object|class|interface)\s+([A-Za-z_]\w*)', im.code_only(tree.raw.get(f, ''))))
        if decls & man_names:
            continue
        zero.append(rel)
    return {"modules": len(files), "zero": sorted(zero),
            "with_direct": len(files) - len(zero), "manifest_classes": len(man_names)}


def _baseline_modules(root):
    """استثناءات الموديولات المسجّلة بالاسم في tools/INTEGRATION_BASELINE.tsv."""
    p = os.path.join(root, 'tools', 'INTEGRATION_BASELINE.tsv')
    out = set()
    if os.path.isfile(p):
        for line in im.read(p).splitlines():
            if not line or line.startswith('#') or line.startswith('kind'):
                continue
            parts = line.split('\t')
            if len(parts) >= 2 and parts[0].strip() == 'module':
                out.add(parts[1].strip())
    return out


def _positive_control():
    """التحكّم الإيجابي: موديول مزروع **بمستهلك واضح** لازم البوابة تشوفه.

    2026-12-11: كاناري G99 بيثبت اتجاه واحد بس (عطل مزروع ⇒ FAIL). الاتجاه التاني (مستهلك موجود ⇒ PASS)
    ماكانش مقيس، وده اللي خلّى عيب `by_name` يعدّي: البوابة كانت بتقول عن موديول مستخدم إنه بلا مستهلك.
    التحكّم ده بيتنفّذ في كل تشغيل؛ لو فشل، الرسالة بتقول «عيب في البوابة» مش «عيب في الشجرة».
    """
    import tempfile as _tf, shutil as _sh
    d = _tf.mkdtemp()
    try:
        src = os.path.join(d, im.SRC)
        os.makedirs(src, exist_ok=True)
        with open(os.path.join(src, 'ZadControlUsed.kt'), 'w', encoding='utf-8') as f:
            f.write('package com.zadmuslim.app2\n\nobject ZadControlUsed { fun a(): Int = 1 }\n')
        with open(os.path.join(src, 'ZadControlCaller.kt'), 'w', encoding='utf-8') as f:
            f.write('package com.zadmuslim.app2\n\nobject ZadControlCaller { fun b(): Int = ZadControlUsed.a() }\n')
        r = direct_consumers(d)
        return not [z for z in r['zero'] if 'ZadControlUsed' in z], r
    except Exception as e:  # noqa: BLE001
        return False, str(e)
    finally:
        _sh.rmtree(d, ignore_errors=True)


def gate_direct(root):
    """بوابة G81: مفيش موديول بيقعد من غير أي نداء مباشر إلا لو مسجّل بالاسم كقرار."""
    _ctl, _ctl_r = _positive_control()
    if not _ctl:
        return False, ("عيب في البوابة نفسها: موديول مزروع بمستهلك واضح ما اتشافش كمستهلك (%s) — "
                       "البوابة مش مقاسة في الاتجاه الإيجابي، مش الشجرة هي الغلط" % (_ctl_r,))
    try:
        r = direct_consumers(root)
    except Exception as e:  # noqa: BLE001
        return False, "الفحص وقع: %s" % (e,)
    if r["modules"] == 0:
        return True, "غير مقيس: مفيش ملفات مصدر في الشجرة"
    # المحور ده بيقيس على تطبيق: لازم يكون فيه سجل شاشات وبازلاين مسجّل. شجرة مصنوعة بلا
    # INTEGRATION_BASELINE.tsv مش تطبيق — بتتقال «غير مقيس» بصراحة بدل ما تفشل أو تعدّي كدب.
    try:
        hand = im.hand_screens(im.Tree(root))
    except Exception:  # noqa: BLE001
        hand = []
    if not hand or not os.path.isfile(os.path.join(root, 'tools', 'INTEGRATION_BASELINE.tsv')):
        return True, ("غير مقيس: محتاج سجل شاشات + tools/INTEGRATION_BASELINE.tsv "
                      "(الموجود: شاشات=%d · بازلاين=%s)" % (
                          len(hand), os.path.isfile(os.path.join(root, 'tools', 'INTEGRATION_BASELINE.tsv'))))
    base = _baseline_modules(root)
    unexplained = [z for z in r["zero"] if z not in base]
    line = ("موديولات=%d · لها مستهلك مباشر=%d · بلا مستهلك مباشر=%d · استثناءات=%d · "
            "أسماء: %s" % (r["modules"], r["with_direct"], len(r["zero"]), len(base),
                           "، ".join(os.path.basename(z) for z in r["zero"]) or "مفيش"))
    # 2026-12-11: عدّاد الأسماء المعرّفة في أكتر من ملف — الرقم اللي كان بيخفّي المستهلك قبل الإصلاح.
    try:
        _t = im.Tree(root)
        line += " · أسماء_متكررة_التعريف=%d" % (len(_t.decl_multi) + len(_t.fun_multi))
    except Exception:  # noqa: BLE001
        pass
    if unexplained:
        line += " | بلا سبب مسجّل: " + "، ".join(unexplained[:8])
        return False, line
    return True, line
