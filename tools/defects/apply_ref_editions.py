#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يملأ نسخ المرجع في VOLUME_ADJUDICATED من TSV بأربعة أعمدة: book_id · ref_edition · ref_chars · ref_match_pct.

القاعدة (main 2026-12-12): الحسم يستند للنسخة المرجعية اللي طابقت 100%، مش للـid المعلن.
الصف بيتحول «مطابق-100%» لو pct == 100 بالظبط، و«جزئي» لو أقل، وبيفضل «مستني» لو مش في الملف.

الاستخدام:
    python3 tools/defects/apply_ref_editions.py SOURCE_OF_RECORD.tsv [--dry-run]
Exit: 0 = اتطبق · 1 = مفيش صف اتغيّر · 2 = الملف مش موجود (غير مقيس)
"""
import io
import os
import sys

P = "tools/defects/VOLUME_ADJUDICATED.tsv"
COLS = ["book_id", "ref_edition", "ref_chars", "ref_match_pct"]


def load_refs(path):
    rows = [l.rstrip("\n").split("\t") for l in io.open(path, encoding="utf-8")
            if l.strip() and not l.startswith("#")]
    head = [c.strip() for c in rows[0]]
    i = {c: n for n, c in enumerate(head)}
    missing = [c for c in COLS if c not in i]
    if missing:
        raise SystemExit("ملف النسخ المرجعية ناقص أعمدة: %s" % missing)
    out = {}
    for r in rows[1:]:
        if len(r) <= max(i.values()):
            continue
        out[r[i["book_id"]].strip()] = (r[i["ref_edition"]].strip(),
                                        r[i["ref_chars"]].strip(),
                                        r[i["ref_match_pct"]].strip())
    return out


def main(argv):
    if not argv or not os.path.isfile(argv[0]):
        print("N/A - ملف النسخ المرجعية مش موجود: %s" % (argv[0] if argv else "-"))
        return 2
    dry = "--dry-run" in argv
    refs = load_refs(argv[0])
    lines = [l.rstrip("\n") for l in io.open(P, encoding="utf-8")]
    head = [l for l in lines if l.startswith("#")]
    body = [l for l in lines if l and not l.startswith("#")]
    cols = body[0].split("\t")
    ix = {c: n for n, c in enumerate(cols)}
    changed = 0
    out = []
    for r in body[1:]:
        c = r.split("\t")
        while len(c) < len(cols):
            c.append("")
        key = c[ix["book_key"]].strip()
        fname = c[ix["file"]].strip()
        hit = refs.get(fname) or refs.get(key)
        if hit:
            ed, ch, pct = hit
            c[ix["ref_edition"]] = ed
            c[ix["ref_chars"]] = ch
            c[ix["ref_match_pct"]] = pct
            try:
                c[ix["ref_status"]] = "مطابق-100%" if float(pct) == 100.0 else "جزئي"
            except ValueError:
                c[ix["ref_status"]] = "جزئي"
            changed += 1
        out.append("\t".join(c))
    if not dry:
        with io.open(P, "w", encoding="utf-8") as w:
            for h in head:
                w.write(h + "\n")
            w.write("\t".join(cols) + "\n")
            for r in out:
                w.write(r + "\n")
    print("%s صفوف اتغيّرت=%d من %d صف محسوم"
          % ("[dry-run]" if dry else "[اتطبق]", changed, len(out)))
    return 0 if changed else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
