#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G57: بوابة الشاشات — `screens_snap.json` سليم بنيويًا، والعدد مقيس ومطبوع.

الملف خريطة: `{ "<screenId>": { "n": <عدد>, "l": [<سطور>], "src": [<مصدر كل سطر>] } }`
(`SnapReader.lines` بيقرا `l`، و`SnapReader.total` بيقرا `n` — ContentScreen.kt:48-63).
كل عنصر في `src` كائن بشكل:
`{"file":"data/had_abudawud.js","rec":"hadith997","line":1}`

بتفشل لو:
  - الملف ناقص · أو مش JSON قابل للتحليل · أو الجذر مش كائن
  - صف مش كائن · أو `l` مش قائمة نصوص · أو `l` فاضي · أو `n` مش عدد أو `n` ≠ طول `l`
  - `src` مش قائمة · أو طولها ≠ طول `l`
  - عنصر في `src` مش كائن · أو `file` مش نص غير فاضي · أو `rec` مش نص غير فاضي
    · أو `line` مش عدد صحيح ≥ ١
  - `file` مسار مطلق أو فيه `..` (هروب من مجلد الأصول)
  - `file` مش موجود في `app/src/main/assets/` ولا في باك (مانيفست بجانبه `.pack`)
    ولا في `tools/MANIFEST_ALL.tsv` — أو موجود في مانيفست **بلا `.pack`** (باك متقاعد)

«محتاج» **مش** بيتحسب هنا: بيتاخد من برّه (`--need`)، لأن قياسه قرار محتوى
(٦٣٤ إجمالي − ٧٣ مكتوبة باليد − ٥٠ ليها مسار = ٥٥٦، قياس صاحب الشجرة على `61053f1`).
النقص **مش** سبب فشل: ده قرار محتوى، مش خطأ بناء. البوابة بتفشل بس لو الملف نفسه بايظ.

الاستخدام: python3 tools/gate_screens_snap.py <tree> [--need N] | --selftest
الخروج: 0 PASS · 1 FAIL · 2 N/A
"""
import json
import re
import os
import shutil
import sys
import tempfile

SNAP = os.path.join("app", "src", "main", "assets", "screens_snap.json")
ASSETS = os.path.join("app", "src", "main", "assets")
MANIFEST_ALL = os.path.join("tools", "MANIFEST_ALL.tsv")

# 2026-12-11 (قرار الوكيل): المولّدة المسجّلة = اللي ليها نص في snap + اللي ليها مسار في LegacyRoutes.
# على 9e845a0: ٣٣٥ GenEntry − ٢٢ مملوكة لشاشة يدوية = ٣١٣، منها ٣٣ بنص (دي اللي البوابة بتقيسها)
# و٥٠ بمسار في LegacyRoutes ⇒ ٨٣ مولّدة مسجّلة. الـ٢٣٠ الباقية مش بتتسجّل أصلًا فمش داخلة الحساب.
# الـ٢٣٠ الباقية مش بتتسجّل أصلًا (genDefs) فمفيش «محتاج» بيتسأل عنها هنا.
# 2026-12-14 (DEC-2043): 33 → 30. المفاتيح التلاتة اللي اتشالوا (home · imam169 · mnq) كانوا
# بلا شاشة بمعرّفهم من DEC-083، يعني محتواهم مكان بيتعرضش. الباقي 30 كلهم شاشات مولّدة ليها صف.
NEED_DEFAULT = 30


def _hex64(s):
    return len(s) == 64 and all(c in "0123456789abcdefABCDEF" for c in s)


def asset_files(root):
    """كل ملف تحت assets، مسار نسبي بـ/ — المصدر الأول للتحقق."""
    base = os.path.join(root, ASSETS)
    out = set()
    for dirpath, _dirnames, filenames in os.walk(base):
        for fn in filenames:
            full = os.path.join(dirpath, fn)
            out.add(os.path.relpath(full, base).replace(os.sep, "/"))
    return out


def pack_files(root):
    """مسارات جوّه الباكات من مانيفستات ZPKMANIFEST2.
    بيرجّع (حاضر, متقاعد): الحاضر = مانيفست بجانبه `.pack` · المتقاعد = مانيفست لوحده."""
    base = os.path.join(root, ASSETS)
    live, orphan = set(), set()
    if not os.path.isdir(base):
        return live, orphan
    for fn in sorted(os.listdir(base)):
        if not fn.endswith(".manifest"):
            continue
        p = os.path.join(base, fn)
        target = orphan
        if os.path.isfile(os.path.join(base, fn[: -len(".manifest")] + ".pack")):
            target = live
        try:
            with open(p, encoding="utf-8", errors="replace") as f:
                for line in f:
                    parts = line.split(None, 1)
                    if len(parts) == 2 and _hex64(parts[0]):
                        target.add(parts[1].strip().lstrip("/"))
        except Exception:
            continue
    return live, orphan


def manifest_all_files(root):
    """عمود المسار في tools/MANIFEST_ALL.tsv (فهرس الشحن: كل باك ومسارات أصوله)."""
    out = set()
    p = os.path.join(root, MANIFEST_ALL)
    if not os.path.isfile(p):
        return out
    try:
        with open(p, encoding="utf-8", errors="replace") as f:
            for line in f:
                if line.startswith("#"):
                    continue
                cols = line.rstrip("\n").split("\t")
                if len(cols) >= 2 and cols[1].strip():
                    out.add(cols[1].strip().lstrip("/"))
    except Exception:
        pass
    return out


def _bad_file(name):
    """يرجّع سبب رفض المسار، أو None لو مقبول."""
    if not name or not name.strip():
        return "file فاضي"
    if name.startswith("/") or (len(name) > 1 and name[1] == ":"):
        return "file مسار مطلق: %s" % name
    norm = os.path.normpath(name).replace(os.sep, "/")
    if norm.startswith("../") or norm == ".." or "/../" in norm:
        return "file فيه هروب من الأصول: %s" % name
    return None


def gen_entry_ids(root):
    """ids الـGenEntry من Gen713.kt — عشان مفتاح في snap مش موجود فيهم يبقى ميت."""
    p = os.path.join(root, "app", "src", "main", "java", "com", "zadmuslim", "app2", "Gen713.kt")
    if not os.path.isfile(p):
        return None
    try:
        # 2026-12-12: بلا تعليقات — ماركر جوّه تعليق ما يتعدّش.
        import sys as _s, os as _o
        _s.path.insert(0, _o.path.dirname(_o.path.abspath(__file__)))
        import ktsrc
        return set(re.findall(r'GenEntry\("([^"]+)"', ktsrc.read(p)))
    except Exception:
        return None


def run(root, need=NEED_DEFAULT):
    disk = asset_files(root)
    live, orphan = pack_files(root)
    mall = manifest_all_files(root)

    def where(name):
        """(المصدر, موجود؟) — يرجّع سبب الفشل أو None."""
        if name in disk or os.path.isfile(os.path.join(root, ASSETS, name)):
            return "disk"
        if name in live:
            return "pack"
        if name in mall:
            return "index"
        if name in orphan:
            return "متقاعد"          # مانيفست بلا .pack: التطبيق مش قادر يقراه
        return None

    p = os.path.join(root, SNAP)
    need_s = "غير_مقيس" if need is None else str(need)
    if not os.path.isfile(p):
        return False, "ناقص: %s مش موجود · مقيس=0 · محتاج=%s" % (SNAP, need_s)
    try:
        with open(p, encoding="utf-8", errors="replace") as f:
            data = json.loads(f.read())
    except Exception as e:
        return False, "JSON مش قابل للتحليل: %s · محتاج=%s" % (str(e)[:60], need_s)
    if not isinstance(data, dict):
        return False, "الجذر مش كائن (نوعه %s) · محتاج=%s" % (type(data).__name__, need_s)

    bad = []
    hits = {"disk": 0, "pack": 0, "index": 0}
    for sid, row in data.items():
        if not isinstance(row, dict):
            bad.append("%s: صف مش كائن" % sid)
            continue
        l = row.get("l")
        if not isinstance(l, list) or not all(isinstance(x, str) for x in l):
            bad.append("%s: l مش قائمة نصوص" % sid)
            continue
        if not l:
            bad.append("%s: l فاضي" % sid)
            continue
        n = row.get("n")
        if not isinstance(n, int) or isinstance(n, bool):
            bad.append("%s: n مش عدد" % sid)
        elif n != len(l):
            bad.append("%s: n=%d وطول l=%d" % (sid, n, len(l)))
        src = row.get("src")
        if not isinstance(src, list):
            bad.append("%s: src مش قائمة" % sid)
            continue
        if len(src) != len(l):
            bad.append("%s: طول src=%d وطول l=%d" % (sid, len(src), len(l)))
        for i, e in enumerate(src):
            if not isinstance(e, dict):
                bad.append("%s: src[%d] مش كائن" % (sid, i))
                continue
            fv = e.get("file")
            if not isinstance(fv, str) or not fv.strip():
                bad.append("%s: src[%d] file مش نص غير فاضي" % (sid, i))
                continue
            rv = e.get("rec")
            if not isinstance(rv, str) or not rv.strip():
                bad.append("%s: src[%d] rec مش نص غير فاضي" % (sid, i))
            lv = e.get("line")
            if not isinstance(lv, int) or isinstance(lv, bool) or lv < 1:
                bad.append("%s: src[%d] line=%r مش عدد صحيح ≥١" % (sid, i, lv))
            why = _bad_file(fv)
            if why:
                bad.append("%s: src[%d] %s" % (sid, i, why))
                continue
            src_kind = where(os.path.normpath(fv).replace(os.sep, "/"))
            if src_kind is None:
                bad.append("%s: src[%d] file «%s» مش في الأصول ولا في باك" % (sid, i, fv))
            elif src_kind == "متقاعد":
                bad.append("%s: src[%d] file «%s» في مانيفست بلا باك (متقاعد)" % (sid, i, fv))
            else:
                hits[src_kind] += 1

    line = "مقيس=%d · محتاج=%s · صفوف_بايظة=%d · أصول(شجرة=%d باك=%d فهرس=%d)" % (
        len(data), need_s, len(bad), hits["disk"], hits["pack"], hits["index"])
    if bad:
        line += " · " + " · ".join(bad[:5])
        if len(bad) > 5:
            line += " · …+%d" % (len(bad) - 5)
        return False, line
    return True, line


def _tree(tmp, name, snap=None, assets=(), packs=(), mall=None):
    """شجرة صناعية: assets + مانيفستات باك + MANIFEST_ALL."""
    t = os.path.join(tmp, name)
    a = os.path.join(t, ASSETS)
    os.makedirs(a, exist_ok=True)
    for rel in assets:
        fp = os.path.join(a, rel)
        d = os.path.dirname(fp)
        if d:
            os.makedirs(d, exist_ok=True)
        with open(fp, "w", encoding="utf-8") as f:
            f.write("x")
    for pid, entries, sealed in packs:
        with open(os.path.join(a, pid + ".manifest"), "w", encoding="utf-8") as f:
            f.write("ZPKMANIFEST2 %d\n" % len(entries))
            for e in entries:
                f.write("%s %s\n" % ("a" * 64, e))
        if sealed:
            with open(os.path.join(a, pid + ".pack"), "wb") as f:
                f.write(b"ZPK1")
    if mall is not None:
        os.makedirs(os.path.join(t, "tools"), exist_ok=True)
        with open(os.path.join(t, MANIFEST_ALL), "w", encoding="utf-8") as f:
            f.write("# pack\tpath\tbytes\tsha256\n")
            for e in mall:
                f.write("x.pack\t%s\t1\t%s\n" % (e, "0" * 64))
    if snap is not None:
        with open(os.path.join(a, "screens_snap.json"), "w", encoding="utf-8") as f:
            f.write(snap)
    return t


def selftest():
    ok = True
    tmp = tempfile.mkdtemp(prefix="g57_")
    good = json.dumps({
        "home": {"n": 2,
                 "l": ["السلام عليكم", "متابعة القراءة"],
                 "src": [{"file": "guide.js", "rec": "home", "line": 1},
                         {"file": "data/from_pack.js", "rec": "hadith997", "line": 2}]},
        "quran": {"n": 1, "l": ["سورة الفاتحة"],
                  "src": [{"file": "data/from_index.js", "rec": "q1", "line": 1}]},
    }, ensure_ascii=False)
    common = dict(assets=("guide.js",),
                  packs=[("oi_new6", ["data/from_pack.js"], True),
                         ("zadlib_apk", ["data/retired_only.js"], False)],
                  mall=["data/from_index.js"])
    try:
        r, line = run(_tree(tmp, "clean", good, **common), need=3)
        print("١ سليم:", "PASS" if r is True else "FAIL", "—", line)
        ok &= (r is True)

        def row(**kw):
            d = {"file": "guide.js", "rec": "r1", "line": 1}
            d.update(kw)
            return {"home": {"n": 1, "l": ["س"], "src": [d]}}

        cases = [
            ("ناقص", None),
            ("JSON تالف", '{"home":'),
            ("n غلط", json.dumps({"home": {"n": 5, "l": ["س"],
                                           "src": [{"file": "guide.js", "rec": "r", "line": 1}]}})),
            ("l فاضي", json.dumps({"home": {"n": 0, "l": [], "src": []}})),
            ("src أقصر", json.dumps({"home": {"n": 2, "l": ["س", "ص"],
                                              "src": [{"file": "guide.js", "rec": "r", "line": 1}]}})),
            ("src نص مش كائن", json.dumps(row() | {}).replace(
                '"src": [{"file": "guide.js", "rec": "r1", "line": 1}]', '"src": ["home"]')),
            ("src مش قائمة", json.dumps(row()).replace(
                '"src": [{"file": "guide.js", "rec": "r1", "line": 1}]', '"src": "guide.js"')),
            ("file فاضي", json.dumps(row(file=""), ensure_ascii=False)),
            ("rec فاضي", json.dumps(row(rec=" "), ensure_ascii=False)),
            ("line صفر", json.dumps(row(line=0))),
            ("line نص", json.dumps(row(line="1"))),
            ("file مش موجود", json.dumps(row(file="data/ghost404.js"))),
            ("file متقاعد", json.dumps(row(file="data/retired_only.js"))),
            ("file هروب", json.dumps(row(file="../../etc/passwd"))),
        ]
        for i, (name, snap) in enumerate(cases, start=2):
            t = _tree(tmp, "bad%d" % i, snap, **common)
            r2, line2 = run(t, need=3)
            caught = r2 is False
            print("%d عطل «%s»:" % (i, name), "أمسكت" if caught else "فوتت", "—", line2)
            ok &= caught
        # الاحتياطي: نفس الملف السليم على شجرة بلا أي مصدر أصول ⇒ لازم يفشل
        r3, line3 = run(_tree(tmp, "noassets", good), need=3)
        print("مفيش مصادر أصول:", "أمسكت" if r3 is False else "فوتت", "—", line3)
        ok &= (r3 is False)
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    print("# SELFTEST " + ("PASS" if ok else "FAIL"))
    return 0 if ok else 1


def main():
    args = sys.argv[1:]
    if not args:
        print(__doc__)
        return 2
    if args[0] == "--selftest":
        return selftest()
    need = NEED_DEFAULT
    rest = []
    i = 0
    while i < len(args):
        if args[i] == "--need" and i + 1 < len(args):
            need = int(args[i + 1])
            i += 2
            continue
        if args[i] == "--need=none":
            need = None
            i += 1
            continue
        rest.append(args[i])
        i += 1
    if not rest:
        print(__doc__)
        return 2
    ok, line = run(rest[0], need=need)
    if ok is None:
        print("N/A " + line)
        return 2
    print(("PASS " if ok else "FAIL ") + line)
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
