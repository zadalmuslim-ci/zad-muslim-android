#!/usr/bin/env python3
"""مدقّق نصّي على كل أصل مشحون: بيمشي حرف حرف على كل ملف نصي في app/src/main/assets
ويطلّع عدّاد لكل نوع عيب مع أول موضع. مش رأي — أرقام.

الاستخدام: python3 tools/text_audit.py [--top N] [--file NAME]
"""
import argparse, collections, json, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app/src/main/assets")
TEXT_EXT = (".js", ".json", ".txt", ".html", ".css", ".xml", ".tsv", ".md")

MOJIBAKE = re.compile(r"Ã[\x80-\xbf]|Ø[\x80-\xbf]|Ù[\x80-\xbf]|â€|ï»¿")
CTRL = re.compile(r"[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]")
CTX_FORMS = re.compile(r"[\ufe70-\ufefc]")   # صيغ سياقية — بترسم معزولة وتكسر البحث
PRES_A = re.compile(r"[\ufb50-\ufdef]")      # صيغ عرض A (تاريخية، بتترسم)
LIGATURES = re.compile(r"[\ufdf0-\ufdff]")   # ﷺ وأمثالها — مش عيب
NONARABIC_ARABIC = re.compile(r"[پچژگکۋېۀ]")
PLACEHOLDER = re.compile(r"\?\?\?|\uFFFD")   # null/NaN قيم JS شرعية — مش عيب
DUP_SPACE = re.compile(r"[^\S\n]{2,}")
PAIRS = {"(": ")", "[": "]", "{": "}"}


def audit_text(t):
    out = collections.Counter()
    if "\uFFFD" in t: out["replacement_char"] += t.count("\uFFFD")
    if MOJIBAKE.search(t): out["mojibake"] += len(MOJIBAKE.findall(t))
    if CTRL.search(t): out["control_char"] += len(CTRL.findall(t))
    if CTX_FORMS.search(t): out["ctx_presentation_form"] += len(CTX_FORMS.findall(t))
    if NONARABIC_ARABIC.search(t): out["non_arabic_letter"] += len(NONARABIC_ARABIC.findall(t))
    if PLACEHOLDER.search(t): out["placeholder"] += len(PLACEHOLDER.findall(t))
    if DUP_SPACE.search(t): out["double_space"] += len(DUP_SPACE.findall(t))
    return out


def scan(assets_dir):
    """يرجع (عدّاد كلي، قاموس ملف→عدّاد) لكل أصل نصي تحت assets_dir."""
    total = collections.Counter(); per_file = {}
    for dirpath, _, names in os.walk(assets_dir):
        for n in names:
            if not n.endswith(TEXT_EXT): continue
            p = os.path.join(dirpath, n)
            rel = os.path.relpath(p, assets_dir)
            try:
                t = open(p, "rb").read().decode("utf-8")
            except UnicodeDecodeError:
                per_file[rel] = {"invalid_utf8": 1}; total["invalid_utf8"] += 1; continue
            c = audit_text(t)
            if c:
                per_file[rel] = dict(c); total.update(c)
    return total, per_file


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--top", type=int, default=12)
    ap.add_argument("--file", default=None)
    a = ap.parse_args()
    total = collections.Counter()
    per_file = []
    nfiles = 0
    nbytes = 0
    for dirpath, _, names in os.walk(ASSETS):
        for n in names:
            if not n.endswith(TEXT_EXT): continue
            p = os.path.join(dirpath, n)
            rel = os.path.relpath(p, ASSETS)
            if a.file and a.file not in rel: continue
            raw = open(p, "rb").read()
            nfiles += 1; nbytes += len(raw)
            try:
                t = raw.decode("utf-8")
            except UnicodeDecodeError as e:
                per_file.append((rel, {"invalid_utf8": 1})); total["invalid_utf8"] += 1; continue
            c = audit_text(t)
            if c:
                per_file.append((rel, dict(c))); total.update(c)
    print("FILES=%d BYTES=%d" % (nfiles, nbytes))
    for k, v in total.most_common():
        print("%-20s %d" % (k, v))
    print("--- أكثر %d ملف فيه ملاحظات ---" % a.top)
    for rel, c in sorted(per_file, key=lambda x: -sum(x[1].values()))[:a.top]:
        print("%-52s %s" % (rel[:52], json.dumps(c, ensure_ascii=False)))
    bad = sum(v for k, v in total.items() if k in ("invalid_utf8", "replacement_char", "mojibake",
                                                   "control_char", "ctx_presentation_form", "placeholder"))
    print("# TEXT_AUDIT %s (عيب_قاتل=%d)" % ("PASS" if bad == 0 else "FAIL", bad))
    return 0 if bad == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
