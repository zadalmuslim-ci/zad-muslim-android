#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة «الفشل الصامت» — كل مسار قراءة فاشل في جدول `tools/SILENT_READ_SITES.tsv` لازم يكون
مسجَّل باسمه في الكود (أو معلَّم OK_SWALLOWED بسبب مقيس في نفس الموضع).

ليه بوابة: الإصلاح اللي بيتشال في دمج لاحق ما بيرجعش يبان — الحالة الشاشة بترجع «فاضية» بلا ضجّة.
البوابة بتقيس **وجود** الإصلاح في الملف، والكاناري بتثبت إن البوابة بتمسك غيابه.

الاستخدام:
    python3 tools/gate_silent_read.py [ROOT]            # ROOT الافتراضي .
    python3 tools/gate_silent_read.py [ROOT] --selftest  # كاناري: يمسح كل إبرة لوحدها ويتأكد إن البوابة سمّت موقعها
    python3 tools/gate_silent_read.py [ROOT] --tsv PATH  # جدول بديل (للكاناري على فيكستشر)

المخرج: صف لكل موقع (PRESENT/MISSING) + سطر حكم. الخروج 1 لو فيه MISSING.
"""
import io
import os
import sys

DEFAULT_TSV = "tools/SILENT_READ_SITES.tsv"


def read_text(path):
    with io.open(path, encoding="utf-8") as f:
        return f.read()


def load_sites(tsv_path):
    """الصفوف: id · file · line · verdict · needle. سطور `#` بتتخطى."""
    rows = []
    for raw in read_text(tsv_path).splitlines():
        if not raw.strip() or raw.lstrip().startswith("#"):
            continue
        parts = raw.split("\t")
        if len(parts) < 5:
            raise SystemExit("BAD ROW (need 5 tab-separated columns): " + raw[:80])
        sid, path, line, verdict, needle = [p.strip() for p in parts[:5]]
        rows.append({"id": sid, "path": path, "line": line, "verdict": verdict, "needle": needle})
    return rows


def check(rows, read):
    """read(path) -> نص الملف. بيرجّع (present, missing, absent_files)."""
    present, missing, absent = [], [], []
    cache = {}
    for r in rows:
        p = r["path"]
        if p not in cache:
            try:
                cache[p] = read(p)
            except (IOError, OSError):
                cache[p] = None
        text = cache[p]
        if text is None:
            absent.append(r)
            missing.append(r)
            continue
        if r["needle"] in text:
            present.append(r)
        else:
            missing.append(r)
    return present, missing, absent


def report(rows, present, missing, absent, out=sys.stdout):
    out.write("SILENT-READ SITES: %d total · %d present · %d missing\n" % (len(rows), len(present), len(missing)))
    for r in present:
        out.write("PRESENT\t%s\t%s:%s\t%s\n" % (r["id"], r["path"], r["line"], r["verdict"]))
    for r in missing:
        why = "FILE MISSING" if r in absent else "needle not found: " + r["needle"][:50]
        out.write("MISSING\t%s\t%s:%s\t%s\t%s\n" % (r["id"], r["path"], r["line"], r["verdict"], why))


def selftest(rows, root):
    """كاناري لكل موقع على حدة: نشيل الإبرة من نسخة في الذاكرة، والبوابة لازم تسمّي الموقع ده MISSING.

    مفيش كتابة على الشجرة: القراءة من دالة بترجّع نص معدَّل للملف المستهدف بس.
    """
    real = {}
    for r in rows:
        if r["path"] not in real:
            real[r["path"]] = read_text(os.path.join(root, r["path"]))

    def whole_tree(path):
        return real[path]

    # والعكس أولًا: الشجرة السليمة لازم تطلع صفر MISSING. بوابة بتفشل على السليمة مالهاش قيمة.
    _, missing0, _ = check(rows, whole_tree)
    bad = 0
    if missing0:
        print("FALSE POSITIVE on the unmodified tree: " + ", ".join(m["id"] for m in missing0))
        bad += 1

    for target in rows:
        def mutated(path, _target=target):
            text = real[path]
            if path == _target["path"]:
                text = text.replace(_target["needle"], "@@REMOVED@@")
            return text

        _, missing, _ = check(rows, mutated)
        ids = set(m["id"] for m in missing)
        ok = target["id"] in ids
        print("%s\tcanary %s\t%s:%s" % ("CAUGHT" if ok else "MISSED", target["id"], target["path"], target["line"]))
        if not ok:
            bad += 1
    print("SELFTEST: %d sites · %d canaries missed · %s" % (len(rows), bad, "PASS" if bad == 0 else "FAIL"))
    return 0 if bad == 0 else 1


def main(argv):
    args = [a for a in argv[1:]]
    do_selftest = "--selftest" in args
    tsv = None
    rest = []
    i = 0
    while i < len(args):
        a = args[i]
        if a == "--selftest":
            pass
        elif a == "--tsv":
            i += 1
            if i >= len(args):
                raise SystemExit("--tsv needs a path")
            tsv = args[i]
        elif a.startswith("--tsv="):
            tsv = a.split("=", 1)[1]
        elif not a.startswith("-"):
            rest.append(a)
        i += 1
    root = rest[0] if rest else "."
    tsv_path = tsv or os.path.join(root, DEFAULT_TSV)
    rows = load_sites(tsv_path)
    if do_selftest:
        return selftest(rows, root)
    present, missing, absent = check(rows, lambda p: read_text(os.path.join(root, p)))
    report(rows, present, missing, absent)
    return 0 if not missing else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
