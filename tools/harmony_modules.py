#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تناغم الموديولات — كل موديول: مين بينادي عليه، وإيه اللي بيتكسر لو وقف.

القياس من المصدر نفسه، مش من قايمة مكتوبة بالإيد:

  · **الوحدة** = ملف `.kt` في `app2` معرّف فيه كائن/دالة/كلاس (ملف مافيهوش تعريف مش موديول).
  · **الموصول** = بيوصله مسار تعدّي من نقطة الدخول (`MainActivity.kt` · `Screens.kt` · `GenScreens.kt`
    · **مدخلات المانيفست** — الـreceiver/الـservice اللي النظام بينده عليهم).
  · **الخامل** = مفيش مسار تعدّي بيوصله. بيترجم وبيتشحن ومش بيشتغل.
  · **المكسور** = بيوصله مسار، لكن **كل اللي بينادي عليه ملفات خاملة** — يعني النداء موجود في كود ميت،
    والموديول بيبان موصول وهو مش بينفّذ. ده أخطر من الخامل لأنه بيعدّي من العدّ.
  · **إيه اللي بيتكسر** = الشاشات اللي ملف رسمها بيوصل للموديول ده. لو الموديول وقف، الشاشات دي هي اللي
    هتفقد مصدرها. الحساب بالتعدّي على رسم الشاشة، مش بالاسم.

النداءات بأرقام سطور من نص **محافظ على السطور** (التعليق بيتشال وبيتساب مكانه سطر): رقم السطر اللي
بيطلع هنا هو نفس رقم السطر في الملف على القرص.

    python3 tools/harmony_modules.py <tree> [--out FILE] [--json] [--fail]

`--fail` بيرجّع كود خروج ١ لو فيه موديول خامل أو مكسور بلا قرار — عشان ما يبقاش فيه موديول معلّق.
"""

import glob
import importlib.util
import json
import os
import re
import sys


def _imap():
    here = os.path.dirname(os.path.abspath(__file__))
    spec = importlib.util.spec_from_file_location("zad_integration_map", os.path.join(here, "integration_map.py"))
    m = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(m)
    return m


def keep_lines(text):
    """كود بلا تعليقات **وبنفس عدد السطور**: كل تعليق بيتشال وبيتساب مكانه سطر (أو سطوره)."""
    def block(m):
        return "\n" * m.group(0).count("\n")
    t = re.sub(r'/\*.*?\*/', block, text, flags=re.S)
    return re.sub(r'//[^\n]*', '', t)


WORD = re.compile(r'[A-Za-z_][A-Za-z0-9_]*')


def analyse(root):
    imap = _imap()
    tree = imap.Tree(root)

    entry = [os.path.join(tree.src, n) for n in ("Screens.kt", "MainActivity.kt", "GenScreens.kt")]
    entry = [r for r in entry if r in tree.edges]
    entry += [f for n in imap.manifest_entry_points(tree) for f in tree.by_name(n)]
    reached = tree.closure(entry)

    # نص محافظ على السطور لكل ملف + أسماء معرّفة فيه.
    by_rel = {v: k for k, v in tree.rel.items()}
    lines = {p: keep_lines(imap.read(p)).split("\n") for p in tree.files}
    declares = {}
    for p in tree.files:
        names = sorted({n for n, q in tree.decl.items() if q == p} |
                       {n for n, q in tree.fun.items() if q == p})
        for n in (tree.decl_multi or {}):
            if p in tree.decl_multi[n]:
                names.append(n)
        for n in (tree.fun_multi or {}):
            if p in tree.fun_multi[n]:
                names.append(n)
        declares[p] = sorted(set(names))

    # «إيه اللي بيتكسر»: الشاشة اللي جسمها بيوصل للموديول في خطوتين (نفس قراءة G79: رموز الجسم،
    # وبعدها رموز الملفات اللي بتعرّفها). التعدّي الكامل بيخلي كل شاشة تعتمد على كل حاجة، وده مش
    # «اللي بيتكسر» — ده «اللي ممكن يتأثر». الأضيق هو اللي بيقول الشاشة دي بالذات هتفقد إيه.
    screens_by_module = {}
    for sid, title, body, line in imap.hand_screens(tree):
        names = imap.IDENT.findall(body)
        roots = []
        for name in names:
            roots.extend(tree.by_name(name))
        front = set(roots)
        for f in list(roots):
            for name in imap.IDENT.findall(imap.code_only(tree.raw.get(f, ""))):
                front.update(tree.by_name(name))
        for f in front:
            screens_by_module.setdefault(f, []).append(sid)

    modules = []
    for p in tree.files:
        names = declares[p]
        if not names:
            continue
        pats = [(n, re.compile(r'(?<![A-Za-z0-9_])' + re.escape(n) + r'(?![A-Za-z0-9_])')) for n in names]
        callers, sites = [], []
        for q in tree.files:
            if q == p:
                continue
            for i, line in enumerate(lines[q], 1):
                hit = None
                for n, rx in pats:
                    if rx.search(line):
                        hit = n
                        break
                if hit:
                    if tree.rel[q] not in callers:
                        callers.append(tree.rel[q])
                    if len(sites) < 5:
                        sites.append("%s:%d (%s)" % (tree.rel[q], i, hit))
                    break
        # الشاشات اللي بتفقد حاجة لو الموديول وقف.
        affected = screens_by_module.get(p, [])
        live_callers = [c for c in callers if by_rel.get(c) in reached]
        is_entry = p in entry
        if p not in reached:
            status = "خامل"
        elif not callers and is_entry:
            # مدخل مانيفست: النظام هو اللي بينده عليه، فغياب نداء كود مش كسر.
            status = "موصول"
        elif not callers or not live_callers:
            # مسار تعدّي موجود لكن كل اللي بينادي عليه كود ميت (أو مفيش نداء خالص):
            # الموديول بيبان موصول وهو مش بينفّذ — ده اللي بيتقال عليه مكسور.
            status = "مكسور"
        else:
            status = "موصول"
        modules.append({
            "module": tree.rel[p],
            "status": status,
            "callers_count": len(callers),
            "live_callers_count": len(live_callers),
            "callers": callers[:5],
            "sites": sites,
            "screens_count": len(affected),
            "screens": affected[:8],
            "declares": names[:6],
            "via": "مانيفست" if is_entry else ("نداء كود" if callers else "مفيش"),
        })

    order = {"مكسور": 0, "خامل": 1, "موصول": 2}
    modules.sort(key=lambda m: (order.get(m["status"], 3), -m["screens_count"], m["module"]))
    counts = {"موصول": 0, "خامل": 0, "مكسور": 0}
    for m in modules:
        counts[m["status"]] = counts.get(m["status"], 0) + 1
    return {"modules": len(modules), "counts": counts, "rows": modules,
            "entry_points": [tree.rel.get(e, e) for e in entry]}


HEADER = ["module", "status", "via", "callers", "live_callers", "who_calls", "screens_lost", "screens", "declares"]


def write_tsv(res, path):
    out = ["\t".join(HEADER)]
    for m in res["rows"]:
        out.append("\t".join([
            m["module"], m["status"], m["via"], str(m["callers_count"]), str(m["live_callers_count"]),
            " · ".join(m["sites"]) or "-", str(m["screens_count"]),
            " · ".join(m["screens"]) or "-", " · ".join(m["declares"]) or "-",
        ]))
    with open(path, "w", encoding="utf-8") as f:
        f.write("\n".join(out) + "\n")


def main(argv):
    root, out, as_json, fail = ".", None, False, False
    args = argv[1:]
    i = 0
    while i < len(args):
        a = args[i]
        if a == "--out":
            out = args[i + 1]; i += 2
        elif a == "--json":
            as_json = True; i += 1
        elif a == "--fail":
            fail = True; i += 1
        else:
            root = a; i += 1
    res = analyse(root)
    if out:
        write_tsv(res, out)
    if as_json:
        print(json.dumps({"modules": res["modules"], "counts": res["counts"],
                          "entry_points": res["entry_points"]}, ensure_ascii=False, indent=1))
    else:
        print("موديولات=%d · موصول=%d · خامل=%d · مكسور=%d" % (
            res["modules"], res["counts"].get("موصول", 0), res["counts"].get("خامل", 0),
            res["counts"].get("مكسور", 0)))
        for m in res["rows"]:
            if m["status"] != "موصول":
                print("  %s · %s · شاشات=%d · بينادي عليه: %s" % (
                    m["status"], os.path.basename(m["module"]), m["screens_count"],
                    " · ".join(m["sites"]) or "محدش"))
    if fail and (res["counts"].get("خامل", 0) or res["counts"].get("مكسور", 0)):
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
