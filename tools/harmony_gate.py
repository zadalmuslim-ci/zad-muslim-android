#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة التناغم (2026-12-10) — تقيس الشجرة وتطبع أرقامها، وكل رقم من عدّاد:

  ١. وحدة يتيمة: ملف `.kt` كل أسمائه المعرَّفة مش مذكورة في أي ملف تاني.
  ٢. خطوة مكرّرة: نفس الاسم في `SelfHeal.step("…")` أو `Guard.safe("…")` أكتر من مرة.
  ٣. مسار غير مربوط: نص شكله مسار **ومش بيتقرا من باك** ومش موجود في الشجرة.

النص المسار بيتقسم نوعين، وده الفرق المهم (2026-12-10، بعد ما ٧٥ مسار طلعوا «غير مربوط» وهما سليمين):
  · `packkey` — النص بيتعدّى لـ`BookPack.volumeJs(` / `volumeBytes(` / `.has(` / `.readAll(`
    ⇒ ده **مفتاح جوه باك**، بيتقارن بفهرس الباكات اللي في الشجرة وبمثبَّتات `Integrity.kt`،
    ومش عيب لو مش موجود: محتوى كبير بيوصل مع كوربس المستورد (`CorpusImport`) مش مع الـAPK.
    البوابة بتعدّه وتطبعه في سطر لوحده، ومش بتحسبه عيب مسار.
  · `asset` — أي نص مسار تاني ⇒ لازم يكون ملف في الشجرة (`assets/` · `res/` · `res/font/` · الجذر).
    اللي مش موجود عيب حقيقي وبيفشل البوابة.

**تصنيفان اتصلّحوا 2026-12-12** (البوابة كانت بتعدّ ٣ «غير مربوط» وكلهم كاذبين):
  ١. مسار مكتوب **جوه تعليق** (شرح كود قديم) ما بيتعدّش مسار أصل خالص — [code_only] بيمسح التعليقات
     وبيسيب السطور في مكانها فالـ`line` ما بيتغيّرش.
  ٢. مسار معرَّف في `val NAME = "data/…"` وبيتعدّى للقارئ بالاسم (`source(FILE)` · `volumeJs(FILE)`)
     مفتاح باك، زي ما لو كان مكتوب جوّه النداء — التعريف الوسيط ما يخلّيهوش «أصل ناقص».

الليدجر `RESULTS/harmony_ledger.json` هو الحقيقة المحفوظة (بصمة الشجرة + الملفات + الأسماء + الخطوات +
المسارات بنوعها). البوابة بتحسب منه، وبتفشل لو الليدجر قديم.

    python3 tools/harmony_gate.py --gen      # يبني الليدجر
    python3 tools/harmony_gate.py            # يقيس ويطبع؛ exit 1 لو فيه عيب أو الليدجر قديم
    python3 tools/harmony_gate.py --json

قاعدة الأب: PASS بعدّاد صفر مش PASS. البوابة دي بتطبع كل عدّاد دايمًا، ولو الليدجر مش موجود
أو الشجرة مفيهاش `assets/`/`res/` النتيجة FAIL «غير مقيس» بسببه — مش PASS.
"""
import hashlib
import json
import os
import re
import struct
import sys

LEDGER = os.path.join("RESULTS", "harmony_ledger.json")
SRC = os.path.join("app", "src", "main", "java")
DECL = re.compile(r'^(?:@\w+\s*)*(?:internal\s+|private\s+|public\s+|open\s+|data\s+|sealed\s+|abstract\s+|enum\s+)*'
                  r'(?:object|class|interface|fun|val|var)\s+([A-Za-z_][A-Za-z0-9_]*)', re.M)
STEP = re.compile(r'(?:SelfHeal\.step|Guard\.safe)\(\s*"([^"]+)"')
PATHSTR = re.compile(r'"([A-Za-z0-9_][A-Za-z0-9_./-]*/[A-Za-z0-9_./-]+\.[A-Za-z0-9]{1,6})"')
PACKCALL = re.compile(r'(?:volumeJs|volumeBytes|readAll|\.has)\(\s*$')
PACK_MAGIC = 0x314B505A
# مسار معرَّف في ثابت وبيتعدّى للقارئ بالاسم: `const val FILE = "data/gharib6.js"` … `source(FILE)`.
CONSTPATH = re.compile(r'\b(?:const\s+)?val\s+([A-Za-z_][A-Za-z0-9_]*)\s*(?::\s*String\s*)?=\s*"([^"]+)"')
READER_PACK = re.compile(r'(?:volumeJs|volumeBytes|readAll|volume)\s*\(\s*([A-Za-z_][A-Za-z0-9_]*)')
READER_SOURCE = re.compile(r'source\s*\(\s*([A-Za-z_][A-Za-z0-9_]*)')


def code_only(t):
    """نفس النص بس التعليقات بقت مسافات: مسار مكتوب في تعليق مش مسار أصل.
    السطور وعَدّها ما بيتغيّرش (كل حرف تعليق بيتحوّل لمسافة، و`\n` بتفضل)."""
    out = list(t)
    i, n, depth = 0, len(t), 0
    while i < n:
        if depth > 0:
            if t.startswith("/*", i):
                depth += 1; out[i] = out[i + 1] = " "; i += 2; continue
            if t.startswith("*/", i):
                depth -= 1; out[i] = out[i + 1] = " "; i += 2; continue
            if t[i] != "\n":
                out[i] = " "
            i += 1; continue
        if t.startswith("//", i):
            while i < n and t[i] != "\n":
                out[i] = " "; i += 1
            continue
        if t.startswith("/*", i):
            depth = 1; out[i] = out[i + 1] = " "; i += 2; continue
        if t[i] == '"':
            i += 1
            while i < n:
                if t[i] == "\\":
                    i += 2; continue
                if t[i] == '"':
                    i += 1; break
                i += 1
            continue
        i += 1
    return "".join(out)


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


def pack_keys(path):
    """مفاتيح باك من فهرسه. الفهرس غير مشفّر (الأسماء مقروءة) — الشفرة على الchunk بس."""
    try:
        with open(path, "rb") as f:
            hb = f.read(40)
            if len(hb) < 40:
                return set()
            magic, ver, chunk, cc, fc, io, total, hcrc = struct.unpack("<IIIIIQQI", hb)
            if magic != PACK_MAGIC:
                return set()
            size = os.fstat(f.fileno()).st_size
            f.seek(io)
            ia = f.read(size - io)
        pool = cc * 16 + fc * 32
        out, p = set(), cc * 16
        for _ in range(fc):
            po, pl = struct.unpack_from("<II", ia, p)[:2]
            out.add(ia[pool + po: pool + po + pl].decode("utf-8", "replace"))
            p += 32
        return out
    except Exception:
        return set()


def tree_packs(root):
    out = set()
    for dirpath, dirnames, names in os.walk(root):
        dirnames[:] = [d for d in dirnames if d not in ("build", ".gradle", ".kotlin")]
        for n in names:
            if n.endswith(".pack"):
                out |= pack_keys(os.path.join(dirpath, n))
    return out


def pinned_keys(root):
    """مثبَّتات `Integrity.kt` — الملفات اللي بتتشحن فعلًا (assets + مفاتيح باكات)."""
    out = set()
    for p in kt_files(os.path.join(root, SRC)):
        if os.path.basename(p) != "Integrity.kt":
            continue
        with open(p, encoding="utf-8", errors="replace") as f:
            out |= set(re.findall(r'"([^"]+)" to Pair\(', f.read()))
    return out


def gen(root):
    files = kt_files(os.path.join(root, SRC))
    text = {}
    for p in files:
        with open(p, encoding="utf-8", errors="replace") as f:
            text[p] = f.read()
    modules, steps, paths = [], [], []
    # نصوص معرَّفة في ثابت وبيتعدّى اسمها للقارئ — مفتاح باك مش أصل (2026-12-12).
    reader_literals = set()
    for p in files:
        code = code_only(text[p])
        pack_names = set(READER_PACK.findall(code))
        src_names = set(READER_SOURCE.findall(code))
        for name, lit in CONSTPATH.findall(code):
            if name in pack_names or (name in src_names and lit.startswith("data/")):
                reader_literals.add(lit)
    for p in files:
        rel = os.path.relpath(p, root)
        src = text[p]
        code = code_only(src)
        modules.append({"file": rel, "sha256": sha(p), "declares": sorted(set(DECL.findall(src)))})
        for name in STEP.findall(code):
            steps.append({"file": rel, "name": name})
        pack_file = "BookPack.volumeJs(" in src or "BookPack.volumeBytes(" in src
        for m in PATHSTR.finditer(code):
            before = code[max(0, m.start() - 60):m.start()]
            # مفتاح باك لو: النص وسيط مباشر لدالة باك، أو جزء من جدول مسارات (`"x" to "data/…"`)
            # في ملف بيقرا من باك — الجدول ده بيتعدّى للقارئ بعدين. أو معرَّف في ثابت وبيتعدّى بالاسم.
            key = (PACKCALL.search(before) is not None or (pack_file and before.rstrip().endswith("to"))
                   or m.group(1) in reader_literals)
            paths.append({
                "file": rel,
                "path": m.group(1),
                "kind": "packkey" if key else "asset",
                "line": src.count("\n", 0, m.start()) + 1,
            })
    # مسار واحد ممكن يتعدّى للباك من مكان ومعرَّف لواجهة من مكان تاني (`HadithScreen("…", "data/had_x.js", …)`
    # بيوصل في الآخر لـ`BookPack.volumeJs`). فلو النص ده مفتاح باك في أي مكان، كل ذكر ليه مفتاح باك.
    key_set = {x["path"] for x in paths if x["kind"] == "packkey"}
    for x in paths:
        if x["path"] in key_set:
            x["kind"] = "packkey"
    ledger = {
        "v": 3,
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
    # MISSING != صفر: ليدجر بلا مسارات كان بيطلّع «٠ غير مربوط» في تقرير أخضر.
    if not isinstance(ledger.get('paths'), list) or not ledger.get('paths'):
        raise SystemExit('FAIL — harmony_ledger.json بلا paths: صفر مسار مقيس. '
                         'شغّل: python3 tools/harmony_gate.py --write-ledger')
    files = kt_files(os.path.join(root, SRC))
    live = {os.path.relpath(p, root): p for p in files}
    text = {}
    for rel, p in live.items():
        with open(p, encoding="utf-8", errors="replace") as f:
            text[rel] = f.read()
    tree_sha = hashlib.sha256("\n".join(rel + " " + sha(live[rel]) for rel in sorted(live)).encode()).hexdigest()
    # ليدجر اتبنى بتصنيف قديم (v<3) مش قابل للمقارنة: التصنيف اتغيّر، فلازم يتولّد تاني.
    stale = tree_sha != ledger.get("tree_sha256") or ledger.get("v") != 3

    orphans = []
    for m in ledger.get("modules", []):
        rel, decls = m["file"], m.get("declares", [])
        if rel not in text or not decls:
            continue
        others = "\n".join(t for r, t in text.items() if r != rel)
        if not any(re.search(r'\b' + re.escape(n) + r'\b', others) for n in decls):
            orphans.append({"file": rel, "declares": decls})

    seen, dups = {}, []
    for s in ledger.get("steps", []):
        seen.setdefault(s["name"], []).append(s["file"])
    for name, where in sorted(seen.items()):
        if len(where) > 1:
            dups.append({"name": name, "files": sorted(set(where)), "count": len(where)})

    assets = os.path.join(root, "app", "src", "main", "assets")
    res = os.path.join(root, "app", "src", "main", "res")
    have_res = os.path.isdir(assets) or os.path.isdir(res)
    pinned = pinned_keys(root)
    pkeys = tree_packs(root)

    unbound, keys_missing, unmeasured = [], [], []
    seen_keys = set()
    asset_paths = 0
    for p in ledger.get("paths", []):
        s = p["path"]
        if s.startswith(("http://", "https://")) or p["file"] not in text:
            continue
        kind = p.get("kind", "asset")
        if kind == "packkey":
            if s in pkeys or s in pinned:
                continue
            # مفتاح مش في باكات الشجرة ومش مثبَّت: محتوى الكوربس المستورد — بيتعدّ ويُطبع، مش عيب مسار.
            if s not in seen_keys:
                seen_keys.add(s)
                keys_missing.append(p)
            continue
        asset_paths += 1
        if not have_res:
            continue
        cand = [os.path.join(root, s), os.path.join(assets, s), os.path.join(assets, "vol", s), os.path.join(res, s),
                os.path.join(res, "font", os.path.basename(s)),
                os.path.join(root, "app", "src", "main", "java", s)]
        if not any(os.path.exists(c) for c in cand):
            unbound.append(p)
    if asset_paths and not have_res:
        unmeasured.append("assets/res مش في الشجرة — %d مسار asset غير مقيس" % asset_paths)

    allowp = os.path.join(root, "RESULTS", "harmony_allow.json")
    allow = {}
    if os.path.isfile(allowp):
        with open(allowp, encoding="utf-8") as f:
            allow = json.load(f)
    unbound = [u for u in unbound if u["path"] not in allow.get("unbound", {})]
    orphans = [o for o in orphans if not set(o["declares"]) & set(allow.get("orphans", {}))]
    dups = [d for d in dups if d["name"] not in allow.get("dups", {})]

    return {
        "stale": stale,
        "unmeasured": unmeasured,
        "file_count": len(files),
        "ledger_files": ledger.get("file_count", "MISSING"),
        "orphans": orphans,
        "dups": dups,
        "unbound": unbound,
        "keys_missing": keys_missing,
        "pack_keys_in_tree": len(pkeys),
        "pinned": len(pinned),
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
        print(json.dumps({"ok": False, "reason": msg}, ensure_ascii=False) if as_json else "FAIL " + msg)
        return 1
    with open(lp, encoding="utf-8") as f:
        ledger = json.load(f)
    m = measure(root, ledger)
    ok = (not m["stale"]) and (not m["unmeasured"]) and not m["orphans"] and not m["dups"] and not m["unbound"]
    if as_json:
        m["ok"] = ok
        print(json.dumps(m, ensure_ascii=False, indent=1))
        return 0 if ok else 1
    print("%s تناغم الشجرة — ملفات=%d/%d · خطوات=%d · مسارات=%d · يتيمة=%d · خطوات_مكررة=%d · مسارات_غير_مربوطة=%d · مفاتيح_باك_بره_الباكات=%d (باكات الشجرة=%d · مثبَّت=%d)%s%s" % (
        "PASS" if ok else "FAIL", m["file_count"], m["ledger_files"], m["steps"], m["paths"],
        len(m["orphans"]), len(m["dups"]), len(m["unbound"]), len(m["keys_missing"]),
        m["pack_keys_in_tree"], m["pinned"],
        " · الليدجر قديم (بصمة الشجرة اتغيّرت)" if m["stale"] else "",
        " · غير مقيس: " + "; ".join(m["unmeasured"]) if m["unmeasured"] else ""))
    for o in m["orphans"][:12]:
        print("  يتيمة: %s" % o["file"])
    for d in m["dups"][:10]:
        print("  مكررة: %s ×%d في %s" % (d["name"], d["count"], ", ".join(d["files"])))
    for u in m["unbound"][:12]:
        print("  غير مربوط: %s في %s:%d" % (u["path"], u["file"], u.get("line", 0)))
    if m["keys_missing"]:
        print("  مفاتيح باك مش في باكات الشجرة (محتوى الكوربس المستورد — مش عيب مسار): %d" % len(m["keys_missing"]))
        for k in m["keys_missing"][:6]:
            print("     %s  (%s:%d)" % (k["path"], k["file"], k.get("line", 0)))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
