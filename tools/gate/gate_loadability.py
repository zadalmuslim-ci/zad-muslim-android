#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_loadability: every active entry in oi_books.json must resolve to something the app can actually load.

Resolution follows LOADABILITY_RULES.md, in this order, per entry:
  1. a non-empty `alias`        -> the entry is not in the library at all (OiLib.kt continues before books.add);
                                   it asks for nothing and is not counted as missing.
  2. a non-empty `files` list   -> every path in it must be in the manifest's path set, OR satisfy the root-asset
                                   rule below.
  3. `src == "oi"` and no files -> the key must resolve to `data/oi_lz/<key>...`.
  4. a non-empty `parts` list   -> each `<partkey>|<title>` must resolve to `data/oi_lz/<partkey>*.lzma`.
  5. none of the above          -> no resolution rule: counted as unloadable.

Root-asset rule (deliberately narrow, all three conditions must hold): a path `data/X` that is in no pack resolves
only when X exists at the assets root AND X is pinned in Integrity.kt. Books.kt:89 documents the root-assets loader
for exactly this case. A wider fallback would cover a missing pack file with a different file, so there is none.

WARNING, do not remove: `tools/MANIFEST_ALL.tsv` in this tree is a PLANNING manifest (2793 paths) and carries
paths the real build does not ship. Measuring against it reports zero unloadable entries, which is a reassuring
lie: those entries open an empty page for the user. The reference is the manifest extracted from the built packs'
own indexes (BUILD_MANIFEST_ALL.tsv). Use --packs to restrict the measurement to the canonical packs.

Usage:
  gate_loadability.py --books app/src/main/assets/oi_books.json \
      --packs-manifest BUILD_MANIFEST_ALL.tsv --packs zad_corpus.pack,gap252_plain.pack,... \
      --assets-root app/src/main/assets --pins app/src/main/java/com/zadmuslim/app2/Integrity.kt
  gate_loadability.py --selftest
"""
import argparse
import json
import os
import re
import sys
import tempfile


def read_manifest(path):
    if not os.path.isfile(path):
        return None, "packs manifest not found: " + path
    by_pack = {}
    with open(path, encoding="utf-8", errors="replace") as fh:
        for line in fh:
            if not line.strip() or line.startswith("#"):
                continue
            parts = line.rstrip("\n").split("\t")
            if len(parts) < 2:
                continue
            by_pack.setdefault(parts[0], set()).add(parts[1])
    if not by_pack:
        return None, "packs manifest has zero entries: " + path
    return by_pack, None


def read_pins(path):
    """Names pinned in Integrity.FILES: `"name" to Pair(`."""
    if not path or not os.path.isfile(path):
        return None, "pins file not found: " + str(path)
    with open(path, encoding="utf-8", errors="replace") as fh:
        text = fh.read()
    names = set(re.findall(r'"([^"]+)"\s+to\s+Pair\(', text))
    if not names:
        return None, "no pins found in " + path
    return names, None


def root_asset(rel, assets_root, pins):
    """Two grounded asset routes, nothing wider.

    (a) `vol/<path>` under the assets root: this is literally what MainActivity sets as the asset loader
        (`BookPack.assetLoader = { p -> assetText(ctx, "vol/$p") }`), so a book file shipped there is read by the
        same `BookPack.volumeJs(path)` call the reader already makes. Subdirectories are allowed because the
        loader passes the path through unchanged.
    (b) `data/X` -> `X` at the assets root, but only when X is also pinned in Integrity.kt (Books.kt:89 documents
        the root loader for exactly this case). No pin, no route.
    """
    if os.path.isfile(os.path.join(assets_root, "vol", rel)):
        return True
    if not rel.startswith("data/"):
        return False
    name = rel[len("data/"):]
    if not name or "/" in name:
        return False
    if pins is None or name not in pins:
        return False
    return os.path.isfile(os.path.join(assets_root, name))


def resolve(entry, paths, assets_root, pins):
    """Returns (state, detail). state: 'ok' | 'missing'."""
    files = [f for f in (entry.get("files") or []) if isinstance(f, str)]
    if files:
        miss = []
        via_root = []
        for f in files:
            if f in paths:
                continue
            if root_asset(f, assets_root, pins):
                via_root.append(f)
                continue
            miss.append(f)
        if miss:
            return "missing", miss
        return "ok", via_root or files

    parts = [p for p in (entry.get("parts") or []) if isinstance(p, str)]
    if parts:
        miss = []
        for p in parts:
            pk = p.split("|")[0]
            prefix = "data/oi_lz/" + pk
            if not any(x.startswith(prefix) and x.endswith(".lzma") for x in paths):
                miss.append(p)
        return ("missing", miss) if miss else ("ok", parts)

    if entry.get("src") == "oi":
        key = entry.get("key")
        if isinstance(key, str) and key:
            prefix = "data/oi_lz/" + key
            hit = [x for x in paths if x.startswith(prefix)]
            return ("ok", hit) if hit else ("missing", [prefix])
        return "missing", ["src=oi with no key"]

    return "missing", ["no resolution rule"]


def evaluate(books_path, manifest_path, packs=None, assets_root="app/src/main/assets",
             pins_path=None, verbose=True):
    by_pack, err = read_manifest(manifest_path)
    if err:
        print("FAIL " + err)
        return 2
    if packs:
        absent = [p for p in packs if p not in by_pack]
        if absent:
            print("FAIL packs named but not in the manifest: " + ", ".join(absent))
            return 2
        paths = set()
        for p in packs:
            paths |= by_pack[p]
    else:
        paths = set()
        for s in by_pack.values():
            paths |= s
    if not paths:
        print("FAIL no paths in the selected packs")
        return 2

    pins, perr = read_pins(pins_path)
    if perr:
        print("FAIL " + perr)
        return 2

    try:
        with open(books_path, encoding="utf-8") as fh:
            doc = json.load(fh)
    except Exception as e:
        print("FAIL cannot read books file %s: %s" % (books_path, e))
        return 2
    books = doc.get("books") if isinstance(doc, dict) else doc
    if not isinstance(books, list):
        print("FAIL books file has no 'books' list: " + books_path)
        return 2

    active = alias = hidden = 0
    bad = []
    for b in books:
        if not isinstance(b, dict):
            continue
        if b.get("alias"):
            alias += 1
            continue
        if b.get("hidden") is True:
            hidden += 1
            continue
        active += 1
        state, detail = resolve(b, paths, assets_root, pins)
        if state == "missing":
            bad.append((b.get("key", "?"), detail))
            if verbose:
                print("UNLOADABLE %s missing=%d first=%s"
                      % (b.get("key", "?"), len(detail), detail[0]))

    print("SUMMARY packs=%d paths=%d active=%d alias=%d hidden=%d loadable=%d unloadable=%d"
          % (len(packs) if packs else len(by_pack), len(paths), active, alias, hidden,
             active - len(bad), len(bad)))
    return 1 if bad else 0


def selftest():
    ok = True
    tmp = tempfile.mkdtemp()
    man = os.path.join(tmp, "m.tsv")
    books = os.path.join(tmp, "b.json")
    assets = os.path.join(tmp, "assets")
    pins = os.path.join(tmp, "Integrity.kt")
    os.makedirs(assets)
    with open(man, "w", encoding="utf-8") as fh:
        fh.write("p.pack\tdata/here.js\t10\n")
        fh.write("p.pack\tdata/oi_lz/bk11001.lzma\t10\n")
        fh.write("q.pack\tdata/other.js\t10\n")
    with open(os.path.join(assets, "rootok.js"), "w", encoding="utf-8") as fh:
        fh.write("x")
    with open(os.path.join(assets, "unpinned.js"), "w", encoding="utf-8") as fh:
        fh.write("x")
    os.makedirs(os.path.join(assets, "vol", "data", "dp"))
    with open(os.path.join(assets, "vol", "data", "volok.js"), "w", encoding="utf-8") as fh:
        fh.write("x")
    with open(os.path.join(assets, "vol", "data", "dp", "deep.js"), "w", encoding="utf-8") as fh:
        fh.write("x")
    with open(pins, "w", encoding="utf-8") as fh:
        fh.write('"rootok.js" to Pair("aa", 1L),\n')

    def run(doc, packs=None, pins_path=pins):
        with open(books, "w", encoding="utf-8") as fh:
            json.dump({"books": doc}, fh)
        return evaluate(books, man, packs=packs, assets_root=assets,
                        pins_path=pins_path, verbose=False)

    cases = [
        ("ملف في الباك => يعدي", [{"key": "k1", "files": ["data/here.js"]}], None, 0),
        ("ملف ناقص => يمسكه", [{"key": "k1", "files": ["data/gone.js"]}], None, 1),
        ("alias => مايتحسبش", [{"key": "k1", "alias": "x1", "files": ["data/gone.js"]}], None, 0),
        ("hidden => مايتحسبش", [{"key": "k1", "hidden": True, "files": ["data/gone.js"]}], None, 0),
        ("src=oi بالمفتاح => يعدي", [{"key": "bk110", "src": "oi"}], None, 0),
        ("src=oi بمفتاح مش موجود => يمسكه", [{"key": "zz9", "src": "oi"}], None, 1),
        ("parts => يحل", [{"key": "f", "parts": ["bk110|ج1"]}], None, 0),
        ("parts مش موجود => يمسكه", [{"key": "f", "parts": ["nope|ج1"]}], None, 1),
        ("باك مش كانوني مستثنى => يمسكه", [{"key": "k1", "files": ["data/other.js"]}], ["p.pack"], 1),
        ("بلا قاعدة => يمسكه", [{"key": "k1"}], None, 1),
        ("data/X في الجذر ومثبت => يعدي", [{"key": "k1", "files": ["data/rootok.js"]}], None, 0),
        ("data/X مش في الجذر ومش في باك => يفشل", [{"key": "k1", "files": ["data/nowhere.js"]}], None, 1),
        ("data/X في الجذر بس مش مثبت => يفشل", [{"key": "k1", "files": ["data/unpinned.js"]}], None, 1),
        ("data/X موجود في vol/data => يعدي", [{"key": "k1", "files": ["data/volok.js"]}], None, 0),
        ("data/dp/X موجود في vol/data/dp => يعدي", [{"key": "k1", "files": ["data/dp/deep.js"]}], None, 0),
        ("data/X مش في vol ولا الجذر ولا باك => يفشل", [{"key": "k1", "files": ["data/volgone.js"]}], None, 1),
    ]
    for name, doc, packs, want in cases:
        rc = run(doc, packs)
        good = rc == want
        ok = ok and good
        print(("OK   " if good else "WRONG") + " %s (rc=%d, المتوقع %d)" % (name, rc, want))

    rc = evaluate(books, os.path.join(tmp, "nope.tsv"), verbose=False)
    good = rc == 2
    ok = ok and good
    print(("OK   " if good else "WRONG") + " مانيفست مش موجود => فشل (rc=%d, المتوقع 2)" % rc)

    empty = os.path.join(tmp, "e.tsv")
    open(empty, "w").close()
    rc = evaluate(books, empty, verbose=False)
    good = rc == 2
    ok = ok and good
    print(("OK   " if good else "WRONG") + " مانيفست فاضي => فشل (rc=%d, المتوقع 2)" % rc)

    with open(books, "w", encoding="utf-8") as fh:
        json.dump({"books": []}, fh)
    rc = evaluate(books, man, packs=["zz.pack"], verbose=False)
    good = rc == 2
    ok = ok and good
    print(("OK   " if good else "WRONG") + " باك مطلوب مش في المانيفست => فشل (rc=%d, المتوقع 2)" % rc)

    rc = evaluate(books, man, assets_root=assets, pins_path=os.path.join(tmp, "nopins.kt"), verbose=False)
    good = rc == 2
    ok = ok and good
    print(("OK   " if good else "WRONG") + " ملف pins مش موجود => فشل (rc=%d, المتوقع 2)" % rc)

    print("SELFTEST " + ("PASS" if ok else "FAIL"))
    return 0 if ok else 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--books", default="app/src/main/assets/oi_books.json")
    ap.add_argument("--packs-manifest")
    ap.add_argument("--packs", default="",
                    help="comma-separated pack names; empty means every pack in the manifest")
    ap.add_argument("--assets-root", default="app/src/main/assets")
    ap.add_argument("--pins", default="app/src/main/java/com/zadmuslim/app2/Integrity.kt")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    if not a.packs_manifest:
        print("FAIL --packs-manifest is required")
        return 2
    packs = [p.strip() for p in a.packs.split(",") if p.strip()]
    return evaluate(a.books, a.packs_manifest, packs=packs,
                    assets_root=a.assets_root, pins_path=a.pins)


if __name__ == "__main__":
    sys.exit(main())
