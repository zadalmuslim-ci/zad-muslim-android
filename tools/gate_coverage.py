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

DEFECTS = os.path.join("tools", "DEFECTS.tsv")
CLOSED = {"fixed", "closed", "done"}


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
        uncov = [g for g in ids if g not in canary_map]
        stray = [k for k in canary_map if k not in ids]
        n_uncov = len(uncov)
        if uncov:
            problems.append("%d بوابة بلا عطل مزروع: %s" % (len(uncov), ",".join(uncov)))
        if stray:
            problems.append("كاناري لأرقام مش في السجل: %s" % ",".join(sorted(stray)))
    # كل عيب مقفول لازم بوابة
    df = os.path.join(root, DEFECTS)
    n_def, no_gate = 0, []
    if os.path.isfile(df):
        import csv
        with open(df, encoding="utf-8") as f:
            rows = list(csv.DictReader(f, delimiter="\t"))
        for r in rows:
            st = (r.get("status") or "").strip().lower()
            if st in CLOSED:
                n_def += 1
                ref = (r.get("canary") or r.get("gate_id") or "").strip()
                if not ref:
                    no_gate.append((r.get("id") or "?").strip())
        if no_gate:
            problems.append("%d عيب مقفول بلا بوابة: %s" % (len(no_gate), ",".join(no_gate[:12])))
    if problems:
        return False, "%d مشكلة: %s" % (len(problems), " · ".join(problems))
    return True, ("موديولات=%d (ميتة=0) · بوابات=%d (بلا كاناري=%d) · عيوب مقفولة=%d (بلا بوابة=0)"
                  % (len(mods), len(gates_list) if gates_list is not None else 0, n_uncov, n_def))
