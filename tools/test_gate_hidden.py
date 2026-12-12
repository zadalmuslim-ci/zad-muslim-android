#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""اختبار ذاتي لبوابة G135: كل عطل مزروع لازم البوابة تحمرّ عليه، والحالة السليمة تعدّي.

    python3 tools/test_gate_hidden.py

الحالات: صف مخفي مش مسجّل · سبب `no-reason` · سبب مسحوب `rule-1e3b072` · سبب مش من المفردات ·
هدف نسخة تانية مش في الكتالوج · سلسلة نسخ · مسار باك مش في المانيفست · قارئ شاشة مش موجود ·
سطر بايت لصف مش مخفي · سطر `shown` بلا تاريخ · `shown` على صف مخفي · سطر `shown` سليم · الحالة السليمة PASS.
"""
import json
import os
import shutil
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import gate_hidden as G  # noqa: E402

COLS = "key\tname\treason\treason_source\tcontent\tcontent_files\tnote"


def tree(catalog_books, ledger_rows, manifest=None, asset=None, reader=None):
    root = tempfile.mkdtemp()
    a = os.path.join(root, "app/src/main/assets")
    os.makedirs(a)
    os.makedirs(os.path.join(root, "tools"))
    json.dump({"cats": {}, "tibbStrip": "", "books": catalog_books},
              open(os.path.join(a, "oi_books.json"), "w", encoding="utf-8"), ensure_ascii=False)
    open(os.path.join(root, "tools/HIDDEN.tsv"), "w", encoding="utf-8").write(
        "\n".join([COLS] + ["\t".join(r) for r in ledger_rows]) + "\n")
    if manifest:
        open(os.path.join(root, "tools/MANIFEST_ALL.tsv"), "w", encoding="utf-8").write(
            "pack\tpath\tbytes\n" + "".join("zad_corpus.pack\t%s\t%d\n" % kv for kv in manifest))
    if asset:
        p = os.path.join(a, asset)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        open(p, "w").write("x")
    if reader:
        p = os.path.join(root, "app/src/main/java/com/zadmuslim/app2", reader)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        open(p, "w").write("object X\n")
    return root


def book(key, hidden=True, alias=None):
    b = {"key": key, "cat": "c", "name": "كتاب " + key, "n": 1, "src": "oi"}
    if hidden:
        b["hidden"] = True
    if alias:
        b["alias"] = alias
    return b


CASES = []


def case(name, expect_fail):
    def deco(fn):
        CASES.append((name, expect_fail, fn))
        return fn
    return deco


@case("صف مخفي مش مسجّل", True)
def _():
    return tree([book("a")], [])


@case("سبب no-reason", True)
def _():
    return tree([book("a")], [["a", "كتاب a", "no-reason", "", "no", "", ""]])


@case("سبب مسحوب rule-1e3b072", True)
def _():
    return tree([book("a")], [["a", "كتاب a", "rule-1e3b072", "", "no", "", ""]])


@case("سبب مش من المفردات", True)
def _():
    return tree([book("a")], [["a", "كتاب a", "whatever", "", "no", "", ""]])


@case("هدف النسخة التانية مش في الكتالوج", True)
def _():
    return tree([book("a")], [["a", "كتاب a", "second-copy", "dup→ghost", "no", "", ""]])


@case("سلسلة نسخ", True)
def _():
    return tree([book("a"), book("b")],
                [["a", "كتاب a", "second-copy", "dup→b", "no", "", ""],
                 ["b", "كتاب b", "second-copy", "dup→a", "no", "", ""]])


@case("أثر المانيفست مش موجود", True)
def _():
    return tree([book("a")], [["a", "كتاب a", "corpus-only", "manifest→data/oi_lz/a01.lzma (10 B)", "no", "", ""]])


@case("بايتات المانيفست مختلفة", True)
def _():
    return tree([book("a")], [["a", "كتاب a", "corpus-only", "manifest→data/oi_lz/a01.lzma (10 B)", "no", "", ""]],
                manifest=[("data/oi_lz/a01.lzma", 11)])


@case("قارئ الشاشة مش موجود", True)
def _():
    return tree([book("a")], [["a", "كتاب a", "screen", "screen→vol/data/x.js@Ghost.kt", "yes", "vol/data/x.js", ""]],
                asset="vol/data/x.js")


@case("سطر بايت لصف مش مخفي", True)
def _():
    return tree([book("a", hidden=False)], [["a", "كتاب a", "corpus-only", "manifest→data/oi_lz/a01.lzma (10 B)", "no", "", ""]],
                manifest=[("data/oi_lz/a01.lzma", 10)])


@case("سطر shown بلا تاريخ", True)
def _():
    return tree([book("a", hidden=False)], [["a", "كتاب a", "shown", "", "yes", "vol/data/a.js", ""]])


@case("shown على صف مخفي", True)
def _():
    return tree([book("a")], [["a", "كتاب a", "shown", "shown→2026-12-12", "yes", "vol/data/a.js", ""]])


@case("سطر shown سليم لصف معروض", False)
def _():
    return tree([book("a", hidden=False)], [["a", "كتاب a", "shown", "shown→2026-12-12", "yes", "vol/data/a.js", ""]])


@case("الحالة السليمة", False)
def _():
    return tree(
        [book("a"), book("b"), book("c"), book("d", hidden=False), book("e")],
        [["a", "كتاب a", "alias", "alias→d", "no", "", ""],
         ["b", "كتاب b", "second-copy", "dup→d", "no", "", ""],
         ["c", "كتاب c", "corpus-only", "manifest→data/oi_lz/c01.lzma (10 B)", "no", "", ""],
         ["e", "كتاب e", "screen", "screen→vol/data/e.js@Reader.kt", "yes", "vol/data/e.js", ""]],
        manifest=[("data/oi_lz/c01.lzma", 10)], asset="vol/data/e.js", reader="Reader.kt")


def main():
    bad = 0
    for name, expect_fail, fn in CASES:
        root = fn()
        ok, msg = G.gate_hidden(root)
        shutil.rmtree(root, ignore_errors=True)
        if ok == expect_fail:
            bad += 1
            print("FAIL %-34s متوقَّع %s · طلع %s — %s" % (name, "FAIL" if expect_fail else "PASS",
                                                         "PASS" if ok else "FAIL", msg[:120]))
        else:
            print("ok   %-34s %s" % (name, "FAIL" if expect_fail else "PASS"))
    print("G135 selftest: %d/%d" % (len(CASES) - bad, len(CASES)))
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
