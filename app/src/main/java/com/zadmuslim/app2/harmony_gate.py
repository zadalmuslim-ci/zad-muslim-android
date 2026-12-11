#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة التناغم (2026-12-10) — تقيس تلات حاجات في شجرة الكوتلن، وكل رقم فيها من عدّاد:

  ١. وحدة يتيمة: ملف `.kt` بيعرّف اسم (object/class/fun/val على أول عمود) ومحدش بيذكره في أي ملف تاني.
     مش عطل بالضرورة — بس لازم يكون معروف ومُصرَّح بيه، مش مجهول.
  ٢. خطوة مكرّرة: نفس الاسم في `SelfHeal.step("…")` أو `Guard.safe("…")` متكرر — بيتلخبط في السجل
     وفي تقرير الإصلاح (اتنين بنفس الاسم = رقم واحد بيغطي اتنين).
  ٣. مسار غير مربوط: نص شكله مسار نسبي في الكود (فيه `/` وامتداد) ومش موجود في الشجرة.

الليدجر `RESULTS/harmony_ledger.json` هو الحقيقة المحفوظة: قايمة الملفات ببصماتها + الأسماء + المراجع +
الخطوات + المسارات. البوابة بتحسب منه، وبتفشل لو الليدجر قديم (بصمة الشجرة اتغيّرت).

    python3 tools/harmony_gate.py --gen      # يبني الليدجر من الشجرة
    python3 tools/harmony_gate.py            # يقيس ويطبع؛ exit 1 لو فيه عيب أو الليدجر قديم
    python3 tools/harmony_gate.py --json     # نفس القياس، JSON

قاعدة الأب: PASS بعدّاد صفر مش PASS. البوابة دي بتقول «مقيس» وبتطبع العدّادات دايمًا،
ولو الليدجر مش موجود أو مقروء النتيجة FAIL «غير مقيس» — مش PASS.
"""
import hashlib
import json
import os
import re
import sys

LEDGER = os.path.join("RESULTS", "harmony_ledger.json")
SRC = os.path.join("app", "src", "main", "java")
DECL = re.compile(r'^(?:@\w+\s*)*(?:internal\s+|private\s+|public\s+|open\s+|data\s+|sealed\s+|abstract\s+|enum\s+)*'
                  r'(?:object|class|interface|fun|val|var)\s+([A-Za-z_][A-Za-z0-9_]*)', re.M)
STEP = re.compile(r'(?:SelfHeal\.step|Guard\.safe)\(\s*"([^"]+)"')
PATHSTR = re.compile(r'"([A-Za-z0-9_][A-Za-z0-9_./-]*/[A-Za-z0-9_./-]+\.[A-Za-z0-9]{1,6})"')


def kt_files(root):
    out, seen = [], set()
    for dirpath, dirnames, names in os.walk(root):
        dirnames[:] = [d for d in dirnames if d not in ("build", ".gradle", ".kotlin")]
        for n in sorted(names):
            if not n.endswith(".kt"):
                continue
            p = os.path.join(dirpath, n)
            rp = os.path.realpath(p)
            if rp in seen:
                continue
            seen.add(rp)
            out.append(p)
    return sorted(out)


def sha(p):
    h = hashlib.sha256()
    with open(p, "rb") as f:
        for b in iter(lambda: f.read(1 << 20), b""):
            h.update(b)
    return h.hexdigest()


def gen(root):
    files = kt_files(os.path.join(root, SRC))
    text = {}
    for p in files:
        with open(p, encoding="utf-8", errors="replace") as f:
            text[p] = f.read()
    modules, steps, paths = [], [], []
    for p in files:
        rel = os.path.relpath(p, root)
        decls = sorted(set(DECL.findall(text[p])))
        modules.append({"file": rel, "sha256": sha(p), "declares": decls})
        for name in STEP.findall(text[p]):
            steps.append({"file": rel, "name": name})
        for s in PATHSTR.findall(text[p]):
            paths.append({"file": rel, "path": s})
    ledger = {
        "generated_by": "tools/harmony_gate.py",
        "src": SRC.replace(os.sep, "/"),
        "file_count": len(files),
        "tree_sha256": hashlib.sha256("\n".join(m["file"] + " " + m["sha256"] for m in modules).encode()).hexdigest(),
        "modules": modules,
        "steps": steps,
        "paths": paths,
    }
    os.makedirs(os.path.join(root, "RESULTS"), exist_ok=True)
    with open(os.path.join(root, LEDGER), "w", encoding="utf-8") as f:
        json.dump(ledger, f, ensure_ascii=False, indent=1, sort_keys=True)
    return ledger


def measure(root, ledger):
    """كل العدّادات من الليدجر + الشجرة الحالية. مفيش رقم ثابت في الكود."""
    files = kt_files(os.path.join(root, SRC))
    live = {os.path.relpath(p, root): p for p in files}
    text = {}
    for rel, p in live.items():
        with open(p, encoding="utf-8", errors="replace") as f:
            text[rel] = f.read()
    tree_sha = hashlib.sha256("\n".join(rel + " " + sha(live[rel]) for rel in sorted(live)).encode()).hexdigest()
    stale = tree_sha != ledger.get("tree_sha256")

    # ١. وحدة يتيمة = ملف كل أسمائه المعرَّفة مش مذكورة في أي ملف تاني (مش كل اسم لوحده:
    #    دالة مساعدة جوه ملف مستخدم عادي مش عيب). الملفات اللي مفيهاش تعريف (package/import بس) بتتخطى.
    orphans = []
    for m in ledger.get("modules", []):
        rel = m["file"]
        decls = m.get("declares", [])
        if rel not in text or not decls:
            continue
        others = "\n".join(t for r, t in text.items() if r != rel)
        if not any(re.search(r'\b' + re.escape(n) + r'\b', others) for n in decls):
            orphans.append({"file": rel, "declares": decls})

    # ٢. خطوات مكرّرة: نفس الاسم أكتر من مرة في نفس الملف أو في ملفين
    seen, dups = {}, []
    for s in ledger.get("steps", []):
        key = s["name"]
        seen.setdefault(key, []).append(s["file"])
    for name, where in sorted(seen.items()):
        if len(where) > 1:
            dups.append({"name": name, "files": sorted(set(where)), "count": len(where)})

    # ٣. مسارات غير مربوطة: النص مش موجود في الشجرة (لا كملف ولا تحت assets)
    # ٣. مسارات غير مربوطة — بتتقاس بس لو مجلدات الموارد موجودة في الشجرة.
    #    شجرة من غير assets/res (زي تار المصدر لوحده) مكانش معاها الملفات اللي المسارات بتشاور عليها،
    #    فعدّ كل حاجة «غير مربوطة» هناك مش عيب في الكود — ده «غير مقيس» وسببه.
    assets = os.path.join(root, "app", "src", "main", "assets")
    res = os.path.join(root, "app", "src", "main", "res")
    unmeasured = []
    unbound = []
    missing_roots = {}
    for p in ledger.get("paths", []):
        s = p["path"]
        if s.startswith(("http://", "https://")) or p["file"] not in text:
            continue
        root_dir = s.split("/")[0]
        # جذر المسار لازم يكون موجود في الشجرة الأول. لو مجلد زي `fonts/` مش موجود خالص،
        # الغياب ده نقص في الشجرة مش مسار غلط في الكود — فبيتحسب «غير مقيس» بسبب، مش عيب.
        roots = [os.path.join(assets, root_dir), os.path.join(res, root_dir),
                 os.path.join(root, root_dir), os.path.join(res, "font")]
        if not any(os.path.isdir(c) for c in roots):
            missing_roots[root_dir] = missing_roots.get(root_dir, 0) + 1
            continue
        cand = [os.path.join(root, s), os.path.join(assets, s), os.path.join(res, s),
                os.path.join(res, "font", os.path.basename(s)),
                os.path.join(root, "app", "src", "main", "java", s)]
        if not any(os.path.exists(c) for c in cand):
            unbound.append(p)
    for r, n in sorted(missing_roots.items()):
        unmeasured.append("مجلد %s/ مش في الشجرة — %d مسار غير مقيس" % (r, n))

    allowp = os.path.join(root, "RESULTS", "harmony_allow.json")
    allow = {}
    if os.path.isfile(allowp):
        with open(allowp, encoding="utf-8") as f:
            allow = json.load(f)
    def split(items, key, bucket):
        kept, ok = [], []
        for it in items:
            k = it[key] if key else it.get("name")
            if k in allow.get(bucket, {}):
                ok.append(it)
            else:
                kept.append(it)
        return kept, ok
    orphans, a_orphans = split(orphans, None, "orphans")
    unbound, a_unbound = split(unbound, "path", "unbound")
    allowed_dups = allow.get("dups", {})
    dups = [d for d in dups if d["name"] not in allowed_dups]
    a_dups = [d for d in dups if False]
    return {
        "stale": stale,
        "unmeasured": unmeasured,
        "allowed": {"orphans": len(a_orphans), "dups": len(allowed_dups), "unbound": len(a_unbound)},
        "file_count": len(files),
        "ledger_files": ledger.get("file_count", 0),
        "orphans": orphans,
        "dups": dups,
        "unbound": unbound,
        "steps": len(ledger.get("steps", [])),
        "paths": len(ledger.get("paths", [])),
    }


def main(argv):
    root = os.path.abspath(argv[1] if len(argv) > 1 and not argv[1].startswith("-") else ".")
    as_json = "--json" in argv
    if "--gen" in argv:
        led = gen(root)
        if as_json:
            print(json.dumps({"generated": True, "file_count": led["file_count"], "tree_sha256": led["tree_sha256"]}, ensure_ascii=False))
        else:
            print("اتبنى الليدجر: ملفات=%d · بصمة=%s" % (led["file_count"], led["tree_sha256"][:16]))
        return 0
    lp = os.path.join(root, LEDGER)
    if not os.path.isfile(lp):
        msg = "الليدجر مش موجود (%s) — التناغم غير مقيس" % LEDGER
        if as_json:
            print(json.dumps({"ok": False, "reason": msg}, ensure_ascii=False))
        else:
            print("FAIL " + msg)
        return 1
    with open(lp, encoding="utf-8") as f:
        ledger = json.load(f)
    m = measure(root, ledger)
    ok = (not m["stale"]) and (not m["unmeasured"]) and not m["orphans"] and not m["dups"] and not m["unbound"]
    if as_json:
        m["ok"] = ok
        print(json.dumps(m, ensure_ascii=False, indent=1))
        return 0 if ok else 1
    print("%s تناغم الشجرة — ملفات=%d/%d · خطوات=%d · مسارات=%d · يتيمة=%d · خطوات_مكررة=%d · مسارات_غير_مربوطة=%d · مسموح=%s%s%s" % (
        "PASS" if ok else "FAIL", m["file_count"], m["ledger_files"], m["steps"], m["paths"],
        len(m["orphans"]), len(m["dups"]), len(m["unbound"]),
        "يتيمة=%d/مكررة=%d/مسارات=%d" % (m["allowed"]["orphans"], m["allowed"]["dups"], m["allowed"]["unbound"]),
        " · الليدجر قديم (بصمة الشجرة اتغيّرت)" if m["stale"] else "",
        " · غير مقيس: " + "; ".join(m["unmeasured"]) if m["unmeasured"] else ""))
    for o in m["orphans"][:12]:
        print("  يتيمة: %s" % o["file"])
    for d in m["dups"][:10]:
        print("  مكررة: %s ×%d في %s" % (d["name"], d["count"], ", ".join(d["files"])))
    for u in m["unbound"][:10]:
        print("  غير مربوط: %s في %s" % (u["path"], u["file"]))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
