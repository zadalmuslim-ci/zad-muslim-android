"""gate_coverage — بوابة على البوابات: اللي مش متوصّل مش حماية.

ثلاث قواعد، وكل واحدة FAIL صريح:
1. أي `tools/gate_*.py` مش مذكور في `tools/gates.py` ولا في `tools/gate_all.py` ⇒ بوابة ميتة.
   (`gate_search_index_apk` كانت صح وكانت بتحمرّ، ومحدش شغّلها — ده بالظبط اللي القاعدة دي بتمنعه.)
2. أي بوابة في السجل بلا عطل مزروع في CANARY ⇒ بوابة مش بتتثبت.
3. أي عيب في `tools/DEFECTS.tsv` مقفول (fixed) بلا بوابة مربوطة ⇒ إصلاح بلا حرس.

الغياب في الشجرة المصنوعة ≠ PASS: لو مفيش `tools/gates.py` بنرجع None (غير مقيس)،
ولو فيه gates.py وصفر موديولات بنفشل — بوابة على صفر مدخلات مش بوابة.
"""
import os
import re
from gate_scanned import scanned

DEFECTS = os.path.join("tools", "DEFECTS.tsv")
CLOSED = {"fixed", "closed", "done"}
SELF_GATE = "G203"   # البوابة ما تشهدش لنفسها (main، 2026-12-13)


def _mods(tools_dir):
    return sorted(p[:-3] for p in os.listdir(tools_dir)
                  if p.startswith("gate_") and p.endswith(".py") and p != "gate_coverage.py")


def _mentions(src, mod):
    return re.search(r"\b" + re.escape(mod) + r"\b", src) is not None


def check(root, gates_list=None, canary_map=None):
    tools = os.path.join(root, "tools")
    gp = os.path.join(tools, "gates.py")
    if not os.path.isfile(gp):
        return None, "مفيش tools/gates.py في الشجرة — تغطية البوابات مش مقيسة"
    src = open(gp, encoding="utf-8").read()
    ga = os.path.join(tools, "gate_all.py")
    asrc = open(ga, encoding="utf-8").read() if os.path.isfile(ga) else ""
    mods = _mods(tools)
    problems = []
    if not mods:
        # الغياب في الشجرة المصنوعة = غير مقيس (INCONCLUSIVE) مش FAIL — والغياب في الشجرة
        # الحقيقية = FAIL، لأنها بوابة على صفر مدخلات.
        if os.path.isfile(os.path.join(tools, "SYNTHETIC_TREE.txt")):
            return None, "شجرة مصنوعة بلا موديولات بوابة — التغطية مقيسة على الشجرة الحقيقية بس"
        problems.append("صفر موديول gate_*.py في tools/ — بوابة على صفر مدخلات")
    dead = [m for m in mods if not _mentions(src, m) and not _mentions(asrc, m)]
    if dead:
        problems.append("%d موديول بوابة مش متوصّل: %s" % (len(dead), ", ".join(dead)))
    n_uncov = 0
    if gates_list is not None and canary_map is not None:
        ids = [g[0] for g in gates_list]
        # 2026-12-13: رقم مكرر = بوابة بتمسح بوابة. `dict((id,fn))` بياخد الأخير، فالأولى
        # بتختفي من كل رن بلا أثر. (حصلت فعليًا: G192 لإثبات البناء مسحت G192 لسجل التصحيح.)
        dups = sorted({g for g in ids if ids.count(g) > 1})
        if dups:
            problems.append("%d رقم بوابة مكرر (بوابة بتمسح بوابة): %s" % (len(dups), ",".join(dups)))
        uncov = [g for g in ids if g not in canary_map]
        stray = [k for k in canary_map if k not in ids]
        n_uncov = len(uncov)
        if uncov:
            problems.append("%d بوابة بلا عطل مزروع: %s" % (len(uncov), ",".join(uncov)))
        if stray:
            problems.append("كاناري لأرقام مش في السجل: %s" % ",".join(sorted(stray)))
    # كل عيب مقفول لازم حارس حقيقي: بوابة موجودة في السجل ومعاها كاناري (ومش G203 نفسها)،
    # أو تست موجود فعلًا في الشجرة باسمه. «حقل مكتوب» مش حماية.
    df = os.path.join(root, DEFECTS)
    n_def, no_gate = 0, []
    if os.path.isfile(df):
        import csv
        with open(df, encoding="utf-8") as f:
            rows = list(csv.DictReader(f, delimiter="\t"))
        ids = {g[0] for g in gates_list} if gates_list is not None else set()
        for r in rows:
            st = (r.get("status") or "").strip().lower()
            if st not in CLOSED:
                continue
            n_def += 1
            ref = (r.get("canary") or r.get("gate_id") or "").strip()
            did = (r.get("id") or "?").strip()
            if not ref:
                no_gate.append(did + "(بلا مرجع)")
                continue
            gids = re.findall(r"G\d+", ref)
            if gids:
                bad = []
                for g in gids:
                    if g == SELF_GATE:
                        bad.append(g + "=البوابة نفسها")
                    elif gates_list is not None and g not in ids:
                        bad.append(g + "=مش في السجل")
                    elif canary_map is not None and g not in canary_map:
                        bad.append(g + "=بلا كاناري")
                if bad:
                    no_gate.append(did + "(" + ",".join(bad) + ")")
                continue
            # مرجع تست: لازم ملف التست موجود في الشجرة بالاسم
            found = False
            want = ref.split()[0].split(".")[0]
            for dirpath, dns, fns in os.walk(root):
                dns[:] = [d for d in dns if d not in (".git", "build", ".gradle", "__pycache__")]
                if "src/test" not in dirpath.replace(os.sep, "/") and \
                        "src/androidTest" not in dirpath.replace(os.sep, "/"):
                    continue
                for fn in fns:
                    if not fn.endswith(".kt"):
                        continue
                    try:
                        txt = open(os.path.join(dirpath, fn), encoding="utf-8").read()
                    except Exception:
                        continue
                    if want in fn or want in txt:
                        found = True
                        break
                if found:
                    break
            if not found:
                no_gate.append(did + "(مرجع مش موجود في الشجرة)")
        if no_gate:
            problems.append("%d عيب مقفول بلا حارس حقيقي: %s" % (len(no_gate), ",".join(no_gate[:14])))
    # 2026-12-13: نفس صنف «بوابة بتمسح بوابة» بس على مستوى التعريف — دالة معرّفة مرتين في
    # `gates.py` بتخلي الأولى تختفي بلا أثر، و`CANARY["X"] = ...` مكتوب مرتين بيمسح أول كاناري.
    try:
        import ast as _ast
        tree_ast = _ast.parse(src)
        fdefs = {}
        for node in tree_ast.body:
            if isinstance(node, (_ast.FunctionDef, _ast.AsyncFunctionDef)):
                fdefs.setdefault(node.name, []).append(node.lineno)
        dupf = {k: v for k, v in fdefs.items() if len(v) > 1}
        cass = {}
        for node in _ast.walk(tree_ast):
            if isinstance(node, _ast.Assign) and len(node.targets) == 1:
                tg = node.targets[0]
                if isinstance(tg, _ast.Subscript) and getattr(tg.value, "id", "") == "CANARY":
                    key = getattr(getattr(tg.slice, "value", None), "value", None)
                    if isinstance(key, str):
                        cass.setdefault(key, []).append(node.lineno)
        dupc = {k: v for k, v in cass.items() if len(v) > 1}
        # 2026-12-14: الاسم المتكرر مش دايمًا بيضيع. لو التعريف الأول اتعمله alias بين التعريفين
        # والتاني بينادي الـalias، يبقى الاتنين شغالين عن قصد: `_build_inner = build` (11103) و
        # `def build(): _build_inner(base)` (11130). ده مش عطل، ده تركيب. البوابة كانت بتقول
        # «الأولى بتختفي» وهو مش مختفي.
        real_dups = {}
        for _name, _lines in dupf.items():
            if len(_lines) == 2:
                _a, _b = _lines
                _alias = None
                for _n in tree_ast.body:
                    if isinstance(_n, _ast.Assign) and _a < _n.lineno < _b and len(_n.targets) == 1:
                        _tg = _n.targets[0]
                        if (isinstance(_tg, _ast.Name) and isinstance(_n.value, _ast.Name)
                                and _n.value.id == _name):
                            _alias = _tg.id
                if _alias:
                    _second = [n for n in tree_ast.body
                               if isinstance(n, _ast.FunctionDef) and n.name == _name and n.lineno == _b]
                    if _second and any(isinstance(x, _ast.Call) and isinstance(x.func, _ast.Name)
                                       and x.func.id == _alias for x in _ast.walk(_second[0])):
                        continue
            real_dups[_name] = _lines
        dupf = real_dups
        if dupf:
            problems.append("%d دالة معرّفة مرتين في gates.py (الأولى بتختفي): %s"
                            % (len(dupf), ", ".join("%s@%s" % (k, v) for k, v in list(dupf.items())[:6])))
        if dupc:
            problems.append("%d كاناري مكتوب مرتين بنفس المفتاح (التاني بيمسح الأول): %s"
                            % (len(dupc), ", ".join("%s@%s" % (k, v) for k, v in list(dupc.items())[:6])))
    except Exception as e:
        problems.append("تحليل gates.py فشل (%s) — فحص التكرار مش مقيس" % type(e).__name__)
    if problems:
        return False, ("%d مشكلة: %s" % (len(problems), " · ".join(problems))) + " · " + scanned(len(gates_list) if gates_list is not None else 0, 'gates')
    return True, ("موديولات=%d (ميتة=0) · بوابات=%d (بلا كاناري=%d) · عيوب مقفولة=%d (بلا بوابة=0)"
                  % (len(mods), len(gates_list) if gates_list is not None else 0, n_uncov, n_def)
                  ) + ' · ' + scanned(len(gates_list) if gates_list is not None else 0, 'gates')
