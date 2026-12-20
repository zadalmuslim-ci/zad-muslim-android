#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G133 — سجل الحذف: كل بند اتقرر حذفه غايب من الكود والموارد والحزمة والشجرة، ومفيش بند بيرجع.

**ليه بوابة (قرار main 2026-12-12):** «الرسالة» و«الطحاوية» اتقرر حذفهم وفضلوا بيتشحنوا في الحزمة
والكتالوج والفهرس والرخص — الحذف كان بيدور على الكود بس، ومحدش كان بيسأل «البند ده فين لسه موجود؟».
السجل `tools/REMOVED.tsv` هو المصدر الواحد للقرار، و`tools/REMOVED_PATHS.tsv` هو المسارات اللي لازم تغيب.

**القاعدة (بيانات، مش قايمة أسماء في الكود):**
  · كل صف في REMOVED.tsv ليه `state`: `gone` = القرار منفَّذ (البوابة بتحمرّ لو أي مسار رجع) ·
    `pending` = القرار لسه مش منفَّذ (البوابة بتنبّه بالاسم ومش بتحمرّ) · `archived` = محفوظ بقرار، مش بقايا ·
    `superseded` = قرار تاريخي اتلغى بقرار أحدث: مقفول، ومش داخل في عدّاد ولا في قياس.
    `restore` = القرار اتراجع: **كل مسار لازم يبقى موجود** — الناقص = FAIL (عكس gone).
  · كل بند لازم له مسار واحد على الأقل في REMOVED_PATHS.tsv — بند بلا مسار = بند مش بيتقاس = FAIL.
  · سجلات القياس (INTEGRATION_MAP · SCREENS_BASELINE · SCREENS_REMOVED · TREE_MANIFEST) مش بقايا:
    التاريخ بيتعلّم (`REMOVED`)، مش بيتشال — أمر محمد «مفيش سطر بيتشال من سجل قياس».
  · `corpus/archive/**` مش بقايا: محفوظ بقرار (قاعدة main 2026-12-12).

    python3 tools/gate_removed.py <tree>            # البوابة
    python3 tools/gate_removed.py <tree> --probe    # كل مسار وحالته، للجرد
    python3 tools/gate_removed.py <tree> --json
"""
import fnmatch
import glob
import json
import os
import re
import sys
from gate_common import missing_artifact

GID = "G133"
NAME = "سجل الحذف — كل بند اتقرر حذفه غايب، ومفيش بند بيرجع"

REG = "tools/REMOVED.tsv"
PATHS = "tools/REMOVED_PATHS.tsv"
STATES = {"gone", "pending", "archived", "superseded", "restore"}
ARCHIVE = "corpus/archive/"
SKIP_DIRS = {".git", ".gradle", "build", "__pycache__", ".kotlin", "node_modules", "m2repo", ".packs", "archive"}
CODE_ROOTS = ("app/src/main/java", "core/src", "zpk/src", "content/src", "app/src/test",
              "app/src/androidTest", "rig", "src")
TEXT_EXT = {".kt", ".java", ".xml", ".json", ".js", ".tsv", ".txt", ".md", ".py", ".gradle", ".kts",
            ".sh", ".yml", ".yaml", ".pro", ".cfg", ".html", ".css", ".manifest", ""}
MAX_TEXT = 12 * 1024 * 1024


def _read(path):
    with open(path, encoding="utf-8", errors="replace") as fh:
        return fh.read()


def load_tsv(path, min_cols):
    rows = []
    if not os.path.isfile(path):
        return rows
    for ln, line in enumerate(_read(path).split("\n"), 1):
        if not line.strip() or line.startswith("#"):
            continue
        parts = line.split("\t")
        if len(parts) < min_cols:
            continue
        if parts[0] == "key":
            continue
        rows.append((ln, parts))
    return rows


def load_register(root):
    reg = []
    for ln, p in load_tsv(os.path.join(root, REG), 6):
        reg.append({"key": p[0].strip(), "name": p[1].strip(), "kind": p[2].strip(),
                    "date": p[3].strip(), "source": p[4].strip(), "state": p[5].strip(),
                    "note": p[6].strip() if len(p) > 6 else "", "line": ln})
    return reg


def load_paths(root):
    out = []
    for ln, p in load_tsv(os.path.join(root, PATHS), 4):
        out.append({"key": p[0].strip(), "plane": p[1].strip(), "type": p[2].strip(),
                    "locator": p[3].strip(), "where": p[4].strip() if len(p) > 4 else "",
                    "note": p[5].strip() if len(p) > 5 else "", "line": ln})
    return out


class Tree(object):
    """قياس واحد لكل الأنواع: نص الكود، ملفات الشجرة، مداخل الحزم."""

    def __init__(self, root):
        self.root = root
        self._code = None
        self._packs = None
        self._cache = {}

    def code_text(self):
        if self._code is None:
            chunks = []
            for r in CODE_ROOTS:
                base = os.path.join(self.root, r)
                if not os.path.isdir(base):
                    continue
                for b, dirs, fs in os.walk(base):
                    dirs[:] = [d for d in dirs if d not in SKIP_DIRS]
                    for f in fs:
                        if os.path.splitext(f)[1] not in (".kt", ".java", ".xml"):
                            continue
                        p = os.path.join(b, f)
                        rel = os.path.relpath(p, self.root).replace(os.sep, "/")
                        try:
                            if os.path.getsize(p) > MAX_TEXT:
                                continue
                            chunks.append((rel, _read(p)))
                        except OSError:
                            continue
            self._code = chunks
        return self._code

    def file_text(self, rel):
        if rel not in self._cache:
            p = os.path.join(self.root, rel)
            self._cache[rel] = _read(p) if os.path.isfile(p) else None
        return self._cache[rel]

    def pack_entries(self):
        if self._packs is None:
            names = {}
            sys.path.insert(0, os.path.join(self.root, "tools"))
            try:
                from zpk_unpack import Zpk
            except Exception:
                self._packs = {}
                return self._packs
            for b, dirs, fs in os.walk(self.root):
                dirs[:] = [d for d in dirs if d not in SKIP_DIRS]
                for f in fs:
                    if not f.endswith(".pack"):
                        continue
                    p = os.path.join(b, f)
                    rel = os.path.relpath(p, self.root).replace(os.sep, "/")
                    try:
                        for name in Zpk(p).files:
                            names.setdefault(name, []).append(rel)
                    except Exception:
                        continue
            self._packs = names
        return self._packs


COMMENT = ("//", "*", "/*", "#", "<!--", "--", ">")


def is_comment(line):
    """سطر تعليق أو فاضي: التعليق مش وعد للمستخدم ومش استعمال حقيقي (زي قاعدة التستات)."""
    t = line.strip()
    return not t or t.startswith(COMMENT)


def find_ident(tree, ident):
    pat = re.compile(r"(?<![A-Za-z0-9_])" + re.escape(ident) + r"(?![A-Za-z0-9_])")
    hits = []
    for rel, txt in tree.code_text():
        for i, line in enumerate(txt.split("\n"), 1):
            if is_comment(line):
                continue
            if pat.search(line):
                hits.append("%s:%d" % (rel, i))
    return hits


def find_text(tree, needle):
    hits = []
    for rel, txt in tree.code_text():
        for i, line in enumerate(txt.split("\n"), 1):
            if is_comment(line):
                continue
            if needle in line:
                hits.append("%s:%d" % (rel, i))
    return hits


def find_line(tree, rel, needle):
    txt = tree.file_text(rel)
    if txt is None:
        return []
    hits = []
    for i, line in enumerate(txt.split("\n"), 1):
        if needle in line:
            hits.append("%s:%d" % (rel, i))
    return hits


def find_tsv_key(tree, rel, value):
    txt = tree.file_text(rel)
    if txt is None:
        return []
    hits = []
    for i, line in enumerate(txt.split("\n"), 1):
        if line.startswith("#") or not line.strip():
            continue
        if line.split("\t")[0].strip() == value:
            hits.append("%s:%d" % (rel, i))
    return hits


def find_json_key(tree, rel, value):
    txt = tree.file_text(rel)
    if txt is None:
        return []
    pat = re.compile(r'"key"\s*:\s*"' + re.escape(value) + r'"')
    hits = []
    for i, line in enumerate(txt.split("\n"), 1):
        if pat.search(line):
            hits.append("%s:%d" % (rel, i))
    return hits


def find_file(tree, pattern):
    hits = []
    for p in glob.glob(os.path.join(tree.root, pattern), recursive=True):
        rel = os.path.relpath(p, tree.root).replace(os.sep, "/")
        if rel.startswith(ARCHIVE):
            continue
        if os.path.isfile(p):
            hits.append(rel)
    return hits


def find_pack_entry(tree, entry):
    hits = []
    for name, packs in tree.pack_entries().items():
        if name == entry or name.endswith("/" + entry):
            for pk in packs:
                hits.append("%s::%s" % (pk, name))
    return hits


def measure(tree, row):
    t, loc = row["type"], row["locator"]
    if t == "ident":
        return find_ident(tree, loc)
    if t == "text":
        return find_text(tree, loc)
    if t == "file":
        return find_file(tree, loc)
    if t == "pack_entry":
        return find_pack_entry(tree, loc)
    if t in ("identf", "line", "tsv_key", "json_key"):
        if "::" not in loc:
            return ["BAD_LOCATOR"]
        rel, value = loc.split("::", 1)
        if t == "identf":
            txt = tree.file_text(rel)
            if txt is None:
                return []
            pat = re.compile(r"(?<![A-Za-z0-9_])" + re.escape(value) + r"(?![A-Za-z0-9_])")
            return ["%s:%d" % (rel, i) for i, line in enumerate(txt.split("\n"), 1)
                    if pat.search(line) and not is_comment(line)]
        if t == "line":
            return find_line(tree, rel, value)
        if t == "tsv_key":
            return find_tsv_key(tree, rel, value)
        return find_json_key(tree, rel, value)
    return ["UNKNOWN_TYPE:" + t]


def audit(root):
    reg = load_register(root)
    paths = load_paths(root)
    tree = Tree(root)
    by_key = {}
    for r in paths:
        by_key.setdefault(r["key"], []).append(r)

    results = []
    for item in reg:
        rows = by_key.get(item["key"], [])
        found = {}
        for row in rows:
            hits = measure(tree, row)
            if hits:
                found[row["line"]] = hits
        results.append({"item": item, "rows": rows, "found": found})
    return results, reg, paths


def gate_removed(root):
    results, reg, paths = audit(root)
    if not reg:
        return missing_artifact("tools/REMOVED.tsv")
    if not paths:
        return False, "مفيش مسارات (%s) — البنود مش بتتقاس" % PATHS

    keys = [r["key"] for r in reg]
    dup = sorted({k for k in keys if keys.count(k) > 1})
    bad_state = [r["key"] for r in reg if r["state"] not in STATES]
    no_paths = [r["key"] for r in reg
                if r["state"] not in ("superseded", "archived")
                and not any(x["key"] == r["key"] for x in paths)]
    orphan = sorted({x["key"] for x in paths if x["key"] not in keys})

    hard, pending, archived, clean, superseded = [], [], [], 0, []
    restored, missing_restore = [], []
    for res in results:
        item = res["item"]
        if item["state"] == "restore":
            absent = [row for row in res["rows"] if row["line"] not in res["found"]]
            if absent:
                missing_restore.append((res, absent))
            else:
                restored.append(item["key"])
            continue
        if item["state"] == "archived":
            archived.append(item["key"])
            continue
        if item["state"] == "superseded":
            superseded.append(item["key"])
            continue
        if res["found"]:
            if item["state"] == "gone":
                hard.append(res)
            else:
                pending.append(res)
        else:
            clean += 1

    if dup:
        return False, "مفاتيح مكررة في السجل: %s" % ", ".join(dup)
    if bad_state:
        return False, "state مش معروف: %s" % ", ".join(bad_state)
    if orphan:
        return False, "مسارات لبند مش في السجل: %s" % ", ".join(orphan)
    if no_paths:
        return False, "بنود بلا مسار قياس: %s" % ", ".join(no_paths)

    if missing_restore:
        lines = []
        for res, absent in missing_restore:
            lines.append("%s: ناقص %d/%d — %s" % (
                res["item"]["key"], len(absent), len(res["rows"]),
                ", ".join(r["locator"][:36] for r in absent[:3])))
        return False, "بند مطلوب رجوعه ولسه ناقص: %d — %s" % (len(missing_restore), " | ".join(lines[:3]))

    if hard:
        lines = []
        for res in hard:
            ev = []
            for row, hits in res["found"].items():
                ev.append("%s" % (",".join(hits[:2])))
            lines.append("%s (%s): %s" % (res["item"]["key"], res["item"]["name"], " · ".join(ev)))
        return False, "بند اتقرر حذفه ورجع: %d — %s" % (len(hard), " | ".join(lines[:4]))

    msg = "بنود=%d · غايب=%d" % (len(reg), clean)
    if pending:
        msg += " · مستني تنفيذ=%d (%s)" % (len(pending), " · ".join(
            "%s: %s" % (r["item"]["key"], ", ".join(list(r["found"].values())[0][:2])) for r in pending))
    if archived:
        msg += " · محفوظ بقرار=%d" % len(archived)
    if superseded:
        msg += " · قرار تاريخي ملغي=%d" % len(superseded)
    if restored:
        msg += " · رجع=%d" % len(restored)
    msg += " · صفر بند رجع"
    return True, msg


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    root = args[0] if args else "."
    if "--probe" in sys.argv:
        results, reg, paths = audit(root)
        for res in results:
            item = res["item"]
            print("%-22s %-8s %s" % (item["key"], item["state"], item["name"]))
            for row in res["rows"]:
                h = res["found"].get(row["line"], [])
                print("    %-10s %-70s %s" % (
                    row["type"], row["locator"][:70], ("موجود: " + ",".join(h[:2])) if h else "غايب"))
        return 0
    ok, msg = gate_removed(root)
    if "--json" in sys.argv:
        print(json.dumps({"gate": GID, "ok": ok, "msg": msg}, ensure_ascii=False))
    else:
        print("%s %s %s — %s" % (GID, "PASS" if ok else "FAIL", NAME, msg))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
