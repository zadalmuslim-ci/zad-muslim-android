#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_content_reproducible — البناء حتمي: كل صف في البيان يتبني من مصدره ويطابق بالبايت.

ليه (main، 2026-12-13): «أي صف مش مطابق ⇒ FAIL — البناء مش حتمي، وده عيب في الباني يتصلح
قبل الدمج». القياس على البيان اللي وصّل (١٥٢ صف) طلّع حاجتين:
  · الكتب أحادية الجزء: المصدر مطابق ٤/٤، والناتج **±١ بايت** وsha مختلف —
    `lzma.compress(blob, format=FORMAT_ALONE)` بلا `preset` مكتوب ⇒ مش حتمي بين جهازين.
  · الكتب متعددة الأجزاء: نفس `src_url` متكرر على كل الأجزاء، والأجزاء **شرائح**،
    والبيان مالوش عمود رقم الجزء ⇒ مستحيل يتحقق.

الاستخدام:
  python3 tools/gate_content_reproducible.py --manifest tools/REBUILD_MANIFEST.tsv
  python3 tools/gate_content_reproducible.py --manifest X.tsv --row olr01 --verbose
  python3 tools/gate_content_reproducible.py --selftest        # كاناري بلا شبكة

كل صف بيطبع: مطابق/مختلف + **الفرق بالبايت** + فرق عدد الأقسام. الغياب = FAIL مش SKIP.
"""
import argparse
import csv
import hashlib
import os
import re
import shutil
import subprocess
import sys
import tempfile
import urllib.request

BUILDER = os.path.join(os.path.dirname(os.path.abspath(__file__)), "build_oi_part.py")


def sha256_file(p):
    h = hashlib.sha256()
    with open(p, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def fetch(url, dest, cache):
    if cache and os.path.isfile(os.path.join(cache, os.path.basename(dest))):
        shutil.copyfile(os.path.join(cache, os.path.basename(dest)), dest)
        return "cache"
    if url.startswith("file://"):
        shutil.copyfile(url[7:], dest)
        return "file"
    with urllib.request.urlopen(url, timeout=90) as r, open(dest, "wb") as f:
        shutil.copyfileobj(r, f)
    if cache:
        os.makedirs(cache, exist_ok=True)
        shutil.copyfile(dest, os.path.join(cache, os.path.basename(dest)))
    return "net"


def build(src, key, out):
    p = subprocess.run([sys.executable, BUILDER, "--source", src, "--key", key, "--out", out],
                       capture_output=True, text=True, timeout=900)
    return p.returncode, (p.stdout or "") + (p.stderr or "")


def reader_keys(stem, part_count=None):
    """المفاتيح اللي `OiPaths.dbKeys` بتقبلها، مرتّبة: المرقّم الأول وبعده المجرّد (للجزء الواحد).
    `bidayan02` ⇒ ['bidayan2'] · `bagh01` بجزء واحد ⇒ ['bagh1', 'bagh']."""
    m = re.match(r"^(.*?)(\d{2})$", stem)
    partkey, vol = (m.group(1), int(m.group(2))) if m else (stem, 1)
    numbered = "%s%d" % (partkey, vol)
    keys = [numbered]
    if part_count in (None, 1, "1") and partkey != numbered:
        keys.append(partkey)
    return keys


def embedded_key(path):
    """المفتاح المكتوب جوّه الملف المضغوط (أول ١٥٠ بايت بعد الفك)."""
    import lzma as _lz
    try:
        head = _lz.decompress(open(path, "rb").read(), format=_lz.FORMAT_ALONE)[:150].decode("utf-8", "replace")
    except Exception:
        return None
    m = re.search(r'DB\.oi\["([^"]*)"\]', head)
    return m.group(1) if m else None


def check_row(row, work, cache, builder=BUILDER, verbose=False):
    """بیرجع (ok, msg). الغياب والغموض FAIL — مش SKIP."""
    asset = (row.get("asset_path") or "").strip()
    url = (row.get("src_url") or "").strip()
    want_src = (row.get("src_sha256") or "").strip().lower()
    want_sha = (row.get("built_sha256") or "").strip().lower()
    want_b = (row.get("bytes") or "").strip()
    if not asset or not url or not want_sha:
        return False, "صف ناقص (asset_path/src_url/built_sha256)"
    name = os.path.basename(asset)
    src = os.path.join(work, name + ".src")
    out = os.path.join(work, name)
    try:
        how = fetch(url, src, cache)
    except Exception as e:
        return False, "تعذّر تحميل المصدر: %s: %s" % (type(e).__name__, str(e)[:120])
    got_src = sha256_file(src)
    if want_src and got_src != want_src:
        return False, "بصمة المصدر مختلفة: متوقع %s · موجود %s" % (want_src[:16], got_src[:16])
    # المفتاح = **اسم الملف كامل** بلا `.lzma` (`olr01`)، مش جذر الكتاب بلا أرقام (`olr`).
    # 2026-12-13: الفرق ده هو الـ٤٢ بايت اللي حيّرتنا — الـblob بيتغيّر في `DB.oi["<key>"]`،
    # والقارئ بيدوّر على المفتاح الصح. `--key olr01` ⇒ 31e8d5e6 · 5284694 · blob b89e3a81 (مطابق تمامًا).
    # مفتاح البناء: العمود `key` لو موجود، وإلا اسم الملف (اتفاق البيان الحالي — وده بيفشل فحص القراءة)
    stem = os.path.splitext(name)[0]
    key = (row.get(KEY_COL) or "").strip() or stem
    rc, log = build(src, key, out)
    if rc != 0 or not os.path.isfile(out):
        return False, "الباني فشل (rc=%d): %s" % (rc, log.strip().splitlines()[-1][:140] if log.strip() else "")
    got_b = os.path.getsize(out)
    got_sha = sha256_file(out)
    delta = got_b - int(want_b) if want_b.isdigit() else None
    secs = ""
    for tok in log.replace("·", " ").split():
        if tok.startswith("أقسام="):
            secs = tok
    # فحص القراءة: المفتاح اللي جوّه الملف لازم يكون من ضمن مفاتيح القارئ
    emb = embedded_key(out)
    rk = reader_keys(stem, row.get("part_count"))
    loadable = emb in rk
    keynote = "مفتاح=%s %s" % (emb, "مقبول" if loadable else "**مش من مفاتيح القارئ** (%s)" % "/".join(rk))
    if got_sha == want_sha and loadable:
        return True, "مطابق · %d بايت · %s · %s · مصدر=%s" % (got_b, secs, keynote, how)
    if got_sha == want_sha and not loadable:
        return False, ("مطابق بالبايت لكن **الكتاب مش هيتقرا**: %s · الملف في الشجرة والتطبيق مش هيلاقيه"
                       % keynote)
    return False, ("مختلف: bytes %s مقابل %s (فرق %s) · sha %s مقابل %s · %s · %s"
                   % (got_b, want_b, ("%+d" % delta) if delta is not None else "?",
                      got_sha[:16], want_sha[:16], secs, keynote))
    return False, ("مختلف: bytes %s مقابل %s (فرق %s) · sha %s مقابل %s · %s"
                   % (got_b, want_b, ("%+d" % delta) if delta is not None else "?", got_sha[:16], want_sha[:16], secs))


# أعمدة الشرائح اللي البيان لازم يحملها للكتب متعددة الأجزاء (main، 2026-12-13).
PART_COLS = ("part_index", "part_count", "section_start", "section_end")
KEY_COL = "key"   # المفتاح اللي الملف بيتكتب بيه — مش بيتخمّن من اسم الملف
PRESET_COL = "builder_preset"


def columns_audit(rows, builder=BUILDER):
    """البيان كفاية ولا لأ. النقص = FAIL مش SKIP، والسبب مكتوب بالعمود الناقص."""
    problems = []
    urls = {}
    for r in rows:
        urls.setdefault((r.get("src_url") or "").strip(), []).append(r)
    multi = {u: v for u, v in urls.items() if len(v) > 1}
    n_multi = sum(len(v) for v in multi.values())
    have = set(rows[0].keys())
    # 2026-12-13: المفتاح **مش** اسم الملف. `olr01.lzma` بيتقرا من `DB.oi["olr1"]`
    # (OiPaths.dbKey: partkey+volId بلا حشو، و`olr` مقبول كبديل للجزء الواحد).
    # بناء بمفتاح الحشو يخلي الملف في الشجرة والتطبيق مش لاقيه — فالمفتاح لازم يتكتب في البيان.
    if KEY_COL not in have:
        problems.append("البيان مالوش عمود `key` — المفتاح بيتخمّن من اسم الملف، والاسم مش المفتاح "
                        "(olr01.lzma ⇒ DB.oi[\"olr1\"])")
    if multi:
        have = set(rows[0].keys())
        missing = [c for c in PART_COLS if c not in have]
        if missing:
            problems.append("%d صف لكتب متعددة الأجزاء (%d مصدر) والبيان ناقص أعمدة: %s"
                            % (n_multi, len(multi), ", ".join(missing)))
        else:
            # الأعمدة موجودة: لازم الباني يدعم الشرائح، وإلا الرقم مش مقيس
            try:
                bsrc = open(builder, encoding="utf-8").read()
            except Exception:
                bsrc = ""
            if "--section-start" not in bsrc and "section_start" not in bsrc:
                problems.append("البيان فيه أعمدة شرائح والباني (%s) مش بيدعمها — الرقم مش مقيس"
                                % os.path.basename(builder))
    try:
        bsrc = open(builder, encoding="utf-8").read()
    except Exception:
        bsrc = ""
    if "preset=" not in bsrc and "preset =" not in bsrc:
        problems.append("الباني بيكتب lzma بلا `preset` مثبَّت — الناتج مش حتمي بين جهازين "
                        "(مقيس: arb4001 فرق بايت واحد ونفس ٧٠ قسم)")
    return problems


def run(manifest, row_filter="", limit=0, cache=None, verbose=False, audit_builder=None):
    rows = list(csv.DictReader(open(manifest, encoding="utf-8"), delimiter="\t"))
    if row_filter:
        rows = [r for r in rows if row_filter in (r.get("asset_path") or "")]
    if limit:
        rows = rows[:limit]
    if not rows:
        print("# صفر صف مقيس — بوابة على صفر مدخلات مش بوابة")
        return 1
    urls = {}
    for r in rows:
        urls.setdefault((r.get("src_url") or "").strip(), []).append(r)
    multi = {u: v for u, v in urls.items() if len(v) > 1}
    audit = columns_audit(rows, audit_builder or BUILDER)
    for prob in audit:
        print("FAIL [بيان] " + prob)
    work = tempfile.mkdtemp()
    ok_n = bad_n = 0
    bad = []
    try:
        for r in rows:
            ok, msg = check_row(r, work, cache, verbose=verbose)
            if ok:
                ok_n += 1
            else:
                bad_n += 1
                bad.append(os.path.basename(r.get("asset_path") or "?"))
            print(("PASS " if ok else "FAIL ") + os.path.basename(r.get("asset_path") or "?") + " — " + msg)
    finally:
        shutil.rmtree(work, ignore_errors=True)
    print("# صفوف=%d مطابق=%d مختلف=%d · مصادر متعددة الأجزاء=%d · مشاكل بيان=%d"
          % (len(rows), ok_n, bad_n, len(multi), len(audit)))
    if bad:
        print("# مختلف: " + ", ".join(bad))
    return 0 if (bad_n == 0 and not audit) else 1


def selftest():
    """كاناري بلا شبكة: مصدر صغير + صف ببصمة صح ⇒ PASS · وصف ببايت مقلوب ⇒ FAIL."""
    work = tempfile.mkdtemp()
    try:
        src = os.path.join(work, "canary.src")
        open(src, "w", encoding="utf-8").write(
            "#META#Header#End#\n### | باب أول\n# نص المتن الأول\n### | باب ثاني\n# نص المتن الثاني\n")
        out = os.path.join(work, "canary01.lzma")
        # المفتاح اللي القارئ بيطلبه لـ`canary01`: `canary1` (partkey + volId بلا حشو)
        rc, log = build(src, "canary1", out)
        if rc != 0:
            print("FAIL selftest: الباني مش موجود أو فشل: " + log[-200:])
            return 1
        good = sha256_file(out)
        size = os.path.getsize(out)
        man = os.path.join(work, "m.tsv")
        cols = ["asset_path", "src_url", "src_sha256", "built_sha256", "bytes", "sections", "key"]
        with open(man, "w", encoding="utf-8") as f:
            f.write("\t".join(cols) + "\n")
            f.write("\t".join(["x/canary01.lzma", "file://" + src, sha256_file(src), good,
                                str(size), "2", "canary1"]) + "\n")
        stub = os.path.join(work, "builder_stub.py")
        open(stub, "w").write("lzma.compress(blob, preset=6)\n")
        r = run(man, audit_builder=stub)
        print("== كاناري نظيف: %s" % ("PASS" if r == 0 else "FAIL"))
        with open(man, "w", encoding="utf-8") as f:
            f.write("\t".join(cols) + "\n")
            f.write("\t".join(["x/canary01.lzma", "file://" + src, sha256_file(src),
                               "0" * 64, str(size), "2", "canary1"]) + "\n")
        r2 = run(man, audit_builder=stub)
        print("== كاناري ببصمة مقلوبة: %s" % ("PASS (مسكت)" if r2 == 1 else "FAIL (فوّت)"))
        return 0 if (r == 0 and r2 == 1) else 1
    finally:
        shutil.rmtree(work, ignore_errors=True)


def main(argv):
    ap = argparse.ArgumentParser(description="البناء حتمي: كل صف يتبني ويطابق بالبايت")
    ap.add_argument("--manifest", default=os.path.join(os.path.dirname(BUILDER), "REBUILD_MANIFEST.tsv"))
    ap.add_argument("--row", default="")
    ap.add_argument("--limit", type=int, default=0)
    ap.add_argument("--cache", default=os.environ.get("ZAD_SRC_CACHE") or "")
    ap.add_argument("--verbose", action="store_true")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args(argv)
    if a.selftest:
        return selftest()
    return run(a.manifest, a.row, a.limit, a.cache or None, a.verbose)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
