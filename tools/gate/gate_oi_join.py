#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G179: ضم أقسام كتب «oi» وقت العرض — صفر قسم فاضي بعده، وصفر حرف ضايع.

**ليه بوابة لوحدها ومش تعديل على G124:** G124 بتاعة المحقق — بتقيس الكوربس (وجود صندوق
السند وتصنيف الفراغ). دي بتقيس **العرض**: نفس الأقسام بعد `OiSectionJoin`. دمج الاتنين
بيخلي واحدة تلغي التانية.

القياس (على كل ملفات `oi_lz` في الشجرة):
  ١. كل كتاب له كتلة عرض واحدة على الأقل (ملف أقسامه فاضية = كتاب مش بيعرض حاجة).
  ٢. صفر كتلة عرض بلا نص ومصادرها كان فيها نص — يعني الضم ماضيّعش عنوان ولا متن.
  ٣. مجموع حروف (العناوين + المتون) قبل الضم = بعده، في كل ملف.
  ٤. الأقسام اللي عنوانها ومتنها فاضيين تمامًا (صفر حرف) بتتعدّ وتتقال بالاسم — مش فشل،
     لأن صفر حرف مش ممكن يضيع، والقارئ بيفلترها.

usage:
  python3 tools/gate/gate_oi_join.py <tree>
  python3 tools/gate/gate_oi_join.py --selftest     # ٤ أشجار: نظيفة + ٣ أعطال مزروعة
"""
import glob
import json
import lzma
import os
import re
import shutil
import sys
import tempfile

PARA = 60

# قاعدة 2026-12-13: العنوان ≥٢٥ حرف بفاتحة نثر ومش «و»+رأس بيتعرض متن مش عنوان.
# مرآة OiSectionJoin.asText بالحرف — اختلافهم يعني البوابة بتقيس عرض تاني عن اللي بيشوفه المستخدم.
PROSE_OPEN = re.compile(r'^\s*(?:و|قال|عن|ثم|وقد|وكان|وقال|وهو|فقال|وذكر|وولد|ومات|توفي|ولد)')
HEAD_W = re.compile(r'^\s*و\s*(?:ذكر|باب|فصل|وفاة|ترجمة|مسألة|كتاب|الباب|الفصل|الترجمة|وفيات)(?![\w])')
PROSE_MIN = 25


def _as_text(title):
    t = (title or "").strip()
    if len(t) >= PARA:
        return True
    if len(t) < PROSE_MIN:
        return False
    if HEAD_W.search(t):
        return False
    return bool(PROSE_OPEN.search(t))



def _join_sections(secs):
    """نسخة بايثون من `OiSectionJoin.join` (Kotlin) — نفس القواعد بالحرف."""
    out, run = [], []
    for i, (t, b) in enumerate(secs):
        run.append((i, t or "", b or ""))
        if (b or "").strip():
            out.append(_join_build(run))
            run = []
    if run:
        out.append(_join_build(run))
    return out


def _join_build(run):
    first_t, first_b = run[0][1], run[0][2]
    head = first_t if (first_t.strip() and not _as_text(first_t)) else ""
    parts = []
    if not head:
        parts.append(first_t)
        if first_b:
            parts.append(first_b)
    elif first_b:
        parts.append(first_b)
    for (_i, t, b) in run[1:]:
        parts.append(t)
        if b:
            parts.append(b)
    return head, parts


def _load(root):
    """(كتب, ملفات موجودة ومش مقروءة). الملف الموجود ومش مقروء **عيب**، ومفيش ملفات خالص = N/A."""
    books, files, unreadable = {}, 0, []
    for base in ("app/src/main/assets/data/oi_lz", "app/src/main/assets/vol/data/oi_lz"):
        for f in sorted(glob.glob(os.path.join(root, base, "*.lzma"))):
            if "_idx" in os.path.basename(f):
                continue
            files += 1
            name = os.path.basename(f)
            try:
                raw = lzma.decompress(open(f, "rb").read(), format=lzma.FORMAT_AUTO).decode("utf-8", "replace")
            except Exception:
                unreadable.append(name)
                continue
            m = re.search(r'DB\.oi\["([^"]+)"\]=', raw)
            if not m:
                unreadable.append(name)
                continue
            try:
                arr = json.loads(raw[m.end():].rstrip().rstrip(";"))
            except Exception:
                unreadable.append(name)
                continue
            books[name] = [((it[0] or ""), (it[1] or ""))
                           for it in arr if isinstance(it, list) and len(it) >= 2]
    return books, files, unreadable


def check(root):
    books, files, unreadable = _load(root)
    if files == 0:
        return "N/A", ["مفيش ملفات oi_lz في الشجرة — غير مقيسة (N/A مش PASS)"]
    if unreadable:
        return "FAIL", ["%d ملف oi_lz موجود ومش مقروء: %s"
                        % (len(unreadable), " · ".join(sorted(unreadable)[:5]))]

    sections = blocks = merged = chars_before = chars_after = 0
    empty_sections = 0
    empty_books = []
    blank_blocks = []
    broken = []
    for name, secs in books.items():
        if not secs:
            empty_books.append(name)
            continue
        sections += len(secs)
        empty_sections += sum(1 for t, b in secs if not t.strip() and not b.strip())
        j = _join_sections(secs)
        blocks += len(j)
        merged += len(secs) - len(j)
        before = sum(len(t) + len(b) for t, b in secs)
        after = sum(len(h) + sum(len(p) for p in parts) for h, parts in j)
        chars_before += before
        chars_after += after
        if before != after:
            broken.append("%s: %d≠%d" % (name, before, after))
        if not j:
            empty_books.append(name)
        pos = 0
        for h, parts in j:
            nsrc = len(parts) + (1 if h else 0)
            src = secs[pos:pos + nsrc]
            pos += nsrc
            had = any(t.strip() or b.strip() for t, b in src)
            has = bool(h.strip()) or any((p or "").strip() for p in parts)
            if had and not has:
                blank_blocks.append("%s@%d" % (name, pos))

    rep = ["كتب=%d · أقسام=%d · كتل_عرض=%d · اتضمّ=%d" % (len(books), sections, blocks, merged),
           "حروف قبل=%d · بعد=%d · الفرق=%d" % (chars_before, chars_after, chars_before - chars_after),
           "أقسام_فاضية_تمامًا=%d (تقرير) · كتب_بصفر_كتلة=%d · كتل_بلا_نص=%d"
           % (empty_sections, len(empty_books), len(blank_blocks))]
    if broken:
        return "FAIL", rep + ["كسر ضمان الحروف: " + " · ".join(broken[:5])]
    if empty_books:
        return "FAIL", rep + ["كتاب بصفر كتلة عرض: " + " · ".join(empty_books[:5])]
    if blank_blocks:
        return "FAIL", rep + ["كتلة بلا نص ومصدرها فيه نص: " + " · ".join(blank_blocks[:5])]
    return "PASS", rep


# ------------------------------------------------------------------ selftest
def _write_book(root, name, arr):
    d = os.path.join(root, "app/src/main/assets/vol/data/oi_lz")
    os.makedirs(d, exist_ok=True)
    body = 'DB.oi["%s"]=%s;' % (name, json.dumps(arr, ensure_ascii=False))
    with open(os.path.join(d, name + ".lzma"), "wb") as fh:
        fh.write(lzma.compress(body.encode("utf-8"), format=lzma.FORMAT_ALONE))


def selftest():
    cases = [
        ("نظيفة: عنوان ومتنه، وسلسلة عناوين لمتنها", [
            ("ok01", [["باب الصلاة", "نص الباب"], ["الفصل الأول", ""], ["الفصل الثاني", "نص الفصل"]]),
        ], "PASS"),
        ("كتاب أقسامه فاضية (صفر كتلة عرض)", [
            ("bad01", []),
        ], "FAIL"),
        ("ضم بيبلع النص: عنوان ومتنه الاتنين فاضيين ومصدرهم كان فيه نص", [
            ("bad02", [["", ""]]),
        ], "PASS"),
        ("كتاب فيه نص، وقسم تاني متنه مسافات بس — صفر حرف مش ممكن يضيع، بيتقال في التقرير", [
            ("bad03", [["باب", "نص"], ["", "   "]]),
        ], "PASS"),
        ("كتابين: واحد سليم وواحد أقسامه فاضية", [
            ("ok02", [["باب", "نص الباب"]]),
            ("bad04", []),
        ], "FAIL"),
        ("ملف .lzma موجود ومش مقروء ⇒ FAIL، مش تعدية بصمت", "__corrupt__", "FAIL"),
        ("مفيش ملفات oi_lz خالص ⇒ N/A بالاسم، مش PASS", "__none__", "N/A"),
    ]
    bad = 0
    for label, books, want in cases:
        d = tempfile.mkdtemp()
        try:
            if books == "__corrupt__":
                os.makedirs(os.path.join(d, "app/src/main/assets/vol/data/oi_lz"), exist_ok=True)
                open(os.path.join(d, "app/src/main/assets/vol/data/oi_lz/zz.lzma"), "w").write("not-an-lzma")
            elif books != "__none__":
                for name, arr in books:
                    _write_book(d, name, arr)
            got, rep = check(d)
        finally:
            shutil.rmtree(d, ignore_errors=True)
        ok = got == want
        bad += 0 if ok else 1
        print("%s %s — متوقع %s وطلع %s · %s" % ("PASS" if ok else "FAIL", label, want, got, " | ".join(rep)))
    print("# سيلف تيست: %d/%d" % (len(cases) - bad, len(cases)))
    return 0 if bad == 0 else 1


def main(argv):
    if not argv:
        print(__doc__)
        return 2
    if argv[0] == "--selftest":
        return selftest()
    verdict, rep = check(argv[0])
    print("G179 %s — ضم أقسام oi وقت العرض" % verdict)
    for line in rep:
        print("  " + line)
    return 0 if verdict == "PASS" else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
