#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G690 — حفظ النص: المقدمة + المقاطع = نص المصدر بلا ماركرات، لكل كتاب.

ليه: النص اللي بيوصل المستخدم لازم يكون **نص المصدر بالحرف**. أي حرف عربي بيضيع أو بيتكرر
بين المصدر والملف المشحون = عيب، والفرق مش «قريب من الصفر» — هو صفر أو مش صفر.

بيتحقق من حاجتين لكل صف في `tools/REBUILD_MANIFEST.tsv` ليه مصدر:
  ١. **التجزئة:** مقدمة الكتاب + مقاطع المجلدات = نص المصدر بعد `#META#Header#End#` وبلا
     ماركرات `PageV##P###` — بالحرف، مرة واحدة، صفر فجوة وصفر تكرار.
  ٢. **الملف:** حروف العربية في الملف المشحون = حروف العربية في أقسام مقطعه بعد تحضير الباني.

FAIL بالاسم والفرق. مفيش تحذير، ومفيش تخطّي صامت: صف ليه مصدر ومفيش ملف = FAIL كذلك.

    python3 tools/gate_text_conservation.py --tree .
    python3 tools/gate_text_conservation.py --selftest      # كاناري: حرف واحد يتغيّر ⇒ FAIL بالاسم
"""
import argparse
import csv
import json
import lzma
import os
import re
import sys

from gate_scanned import scanned

AR = re.compile(r"[^\u0621-\u063A\u0641-\u064A\u0671-\u06D3]")
ROWS_RX = re.compile(r'DB\.oi\["[^"]+"\]\s*=\s*(\[.*\]);?\s*$', re.S)
VOL_MARK = re.compile(r'PageV(\d+)P\d+')
META_END = '#META#Header#End#'


def _devnull():
    import io as _io
    return _io.StringIO()


def arabic(s):
    return len(AR.sub("", s or ""))


def asset_sections(path):
    raw = lzma.decompress(open(path, "rb").read()).decode("utf-8", "replace")
    m = ROWS_RX.search(raw.strip())
    if not m:
        return None
    try:
        return json.loads(m.group(1))
    except Exception:
        return None


def split_conservation(text):
    """(ok, detail) — مقدمة + مقاطع = النص بعد META بلا ماركرات."""
    marks = [(int(m.group(1)), m.start(), m.end()) for m in VOL_MARK.finditer(text)]
    i = text.find(META_END)
    start = text.find("\n", i) + 1 if i >= 0 else 0
    body = text[start:]
    if not marks:
        return True, "بلا علامات مجلد — النص كله مجلد واحد"
    front = body[:marks[0][1] - start]
    spans = []
    for k, (v, a, b) in enumerate(marks):
        nxt = marks[k + 1][1] if k + 1 < len(marks) else len(text)
        spans.append(text[b:nxt])
    joined = front + "".join(spans)
    stripped = VOL_MARK.sub("", body)
    return joined == stripped, "%d مقابل %d" % (len(joined), len(stripped))


def volume_of(text, vol):
    """نص مجلد واحد (المقدمة لمجلد البداية)."""
    marks = [(int(m.group(1)), m.start(), m.end()) for m in VOL_MARK.finditer(text)]
    if not marks:
        return text
    i = text.find(META_END)
    start = text.find("\n", i) + 1 if i >= 0 else 0
    front = text[start:marks[0][1]]
    out = []
    for k, (v, a, b) in enumerate(marks):
        nxt = marks[k + 1][1] if k + 1 < len(marks) else len(text)
        if v == vol:
            out.append(text[b:nxt])
    if not out:
        return None
    return (front + "".join(out)) if vol == marks[0][0] else "".join(out)


def run(root, rows_path=None):
    """(ok, msg) — بوابة."""
    man = rows_path or os.path.join(root, "tools", "REBUILD_MANIFEST.tsv")
    if not os.path.isfile(man):
        return False, "مفيش بيان إعادة البناء — غير مقيس (N/A مش PASS)"
    rows = list(csv.DictReader(open(man, encoding="utf-8"), delimiter="\t"))
    if not rows:
        return False, "البيان فاضي — بوابة على صفر مدخلات مش بوابة"
    sys.path.insert(0, os.path.join(root, "tools"))
    import build_oi_part as B
    cache = os.environ.get("ZAD_SRC_CACHE") or "/tmp/zad_src_cache"
    checked = 0
    bad = []
    skipped_nosrc = 0
    for r in rows:
        url = (r.get("src_url") or "").strip()
        asset = os.path.join(root, r["asset_path"])
        if not url:
            skipped_nosrc += 1
            continue
        if not os.path.isfile(asset):
            bad.append((os.path.basename(r["asset_path"]), "الملف مش موجود والصف ليه مصدر", 0))
            continue
        import hashlib
        src = os.path.join(cache, hashlib.sha1(url.encode()).hexdigest()[:16] + ".txt")
        if not os.path.isfile(src):
            skipped_nosrc += 1
            continue
        text = open(src, encoding="utf-8", errors="replace").read()
        ok_split, det = split_conservation(text)
        if not ok_split:
            bad.append((os.path.basename(r["asset_path"]), "تجزئة المجلدات مش تغطية كاملة: " + det, 0))
            continue
        pc = int(r.get("part_count") or 1)
        pi = int(r.get("part_index") or 1)
        # 2026-12-14: البوابة كانت بتعيد تنفيذ التحضير بيدها (parse + strip_bib_header وبس)، وده
        # بيسيب «لزق المقدمة بمتن أول قسم» وتنضيف الماركرات بره القياس — فبتقارن ملفًا مبنيًا بقاعدة
        # بقاعدة تانية وتقول +45 حرفًا وهي مش موجودة (buld03: 781,366 في الملف = 781,366 من prepare()).
        # مسار واحد للبناء وللفحص: prepare() نفسها.
        import contextlib
        with contextlib.redirect_stderr(_devnull()):
            secs, err = B.prepare(text, by_volume=pi) if pc > 1 else B.prepare(text)
        if err and pc > 1:
            # مصدر بلا علامات مجلد بيتقسّم بالنسبة (`--by-fraction`) — نفس الطريقة اللي الباني استعملها.
            secs, err = B.prepare(text, by_fraction="%d/%d" % (pi, pc))
        if err:
            bad.append((os.path.basename(r["asset_path"]), "تحضير المصدر اترفض: %s" % (err[1],), 0))
            continue
        want = sum(arabic(t) + arabic(b) for t, b in secs)
        got_secs = asset_sections(asset)
        if got_secs is None:
            bad.append((os.path.basename(r["asset_path"]), "الملف مش مقروء", 0))
            continue
        got = sum(arabic(x[0]) + arabic(x[1] if len(x) > 1 else "") for x in got_secs)
        checked += 1
        if got != want:
            bad.append((os.path.basename(r["asset_path"]), "حروف %d في الملف مقابل %d في المصدر" % (got, want), got - want))
    msg = ("صفوف=%d · مقيس=%d · بلا مصدر=%d · مخالف=%d" % (len(rows), checked, skipped_nosrc, len(bad)))
    # SCANNED في الأول مش في الآخر: الرسالة بتتقصّ على ٤٠٠ حرف، والرقم لازم يعيش.
    msg = scanned(checked, 'rows') + " · " + msg
    if checked == 0:
        return False, msg + " — صفر صف مقيس"
    if bad:
        b = bad[0]
        msg += " · أول مخالف %s: %s (%+d)" % b
        return False, msg[:400]
    return True, msg[:400]


def selftest():
    """كاناري: كتاب سليم ⇒ PASS · نفس الكتاب بحرف واحد ناقص ⇒ FAIL بالاسم."""
    import shutil
    import tempfile
    d = tempfile.mkdtemp()
    ok_all = True
    try:
        os.makedirs(os.path.join(d, "tools"))
        os.makedirs(os.path.join(d, "app/src/main/assets/vol/data/oi_lz"))
        here = os.path.dirname(os.path.abspath(__file__))
        shutil.copy(os.path.join(here, "build_oi_part.py"), os.path.join(d, "tools/build_oi_part.py"))
        src_txt = ("#META# 010.AuthorAKA\t:: فلان\n#META#Header#End#\n"
                   "# | الباب الأول\n# نص الباب الأول كلام عربي\n"
                   "# | الباب الثاني\n# نص الباب الثاني كلام عربي\n")
        srcp = os.path.join(d, "tools/_src.txt")
        open(srcp, "w", encoding="utf-8").write(src_txt)
        out = os.path.join(d, "app/src/main/assets/vol/data/oi_lz/zzz01.lzma")
        sys.path.insert(0, os.path.join(d, "tools"))
        import importlib
        B = importlib.import_module("build_oi_part")
        importlib.reload(B)
        B.main(["--source", srcp, "--key", "zzz", "--out", out])
        with open(os.path.join(d, "tools/REBUILD_MANIFEST.tsv"), "w", encoding="utf-8") as f:
            f.write("asset_path\tsrc_url\tsrc_sha256\tpart_index\tpart_count\n")
            f.write("app/src/main/assets/vol/data/oi_lz/zzz01.lzma\t%s\tx\t1\t1\n" % srcp)
        os.environ["ZAD_SRC_CACHE"] = os.path.dirname(srcp)
        # البوابة بتبص على الكاش بالـsha1؛ بنخلي الاسم يطابق
        import hashlib
        h = hashlib.sha1(srcp.encode()).hexdigest()[:16] + ".txt"
        shutil.copy(srcp, os.path.join(os.path.dirname(srcp), h))
        ok, msg = run(d)
        print("  كاناري سليم : %s — %s" % ("PASS" if ok else "FAIL", msg))
        ok_all = ok and ok_all
        # حرف واحد ناقص من الملف
        raw = lzma.decompress(open(out, "rb").read()).decode("utf-8")
        raw2 = raw.replace("كلام عربي", "كلام عرب", 1)
        open(out, "wb").write(lzma.compress(raw2.encode("utf-8"), format=lzma.FORMAT_ALONE))
        ok2, msg2 = run(d)
        named = ("zzz01.lzma" in msg2) and ("حروف" in msg2)
        print("  كاناري ناقص : %s — %s" % ("FAIL (المطلوب)" if not ok2 else "PASS (غلط!)", msg2))
        if not named:
            print("  ⛔ الرسالة مش سامّة الملف والفرق")
        ok_all = ok_all and (not ok2) and named
    finally:
        shutil.rmtree(d, ignore_errors=True)
    return ok_all


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    if a.selftest:
        r = selftest()
        print("CANARY %s" % ("PASS" if r else "FAIL"))
        sys.exit(0 if r else 1)
    ok, msg = run(a.tree)
    print("%s %s" % ("PASS" if ok else "FAIL", msg))
    sys.exit(0 if ok else 1)
