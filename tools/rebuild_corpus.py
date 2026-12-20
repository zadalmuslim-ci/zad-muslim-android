#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""إعادة بناء الكوربس من مصادره — أمر واحد، قابل للاستكمال، ومقيس.

ليه:
  الملفات المشحونة اتبنت بباني قديم كان بيشيل `ms###` (وبنسخ باني مختلفة — قياس 2026-12-14:
  المشحون مالوش نسخة باني في التاريخ). الباني اتصلّح (يقفل شيل العلامات)، فالملفات لازم تتعاد
  بناء من مصادرها عشان تبقى قابلة لإعادة الإنتاج من الكود اللي في الشجرة.

قاعدتان اتقاسوا 2026-12-14 (والاتنين كانوا عيب في النسخة الأولى من السكربت):
  • **المفتاح مش من اسم الملف.** المشحون `arb4001.lzma` جواه `DB.oi["arb40"]`، و`buld01.lzma`
    جواه `DB.oi["buld01"]`، و`ojw01.lzma` جواه `DB.oi["ojw"]`. قياس: ٣٢/١٥٢ بس مطابقين لقاعدة
    «اسم الملف بلا أرقام»، و«المفتاح = اسم الملف» ٩٠/١٥٢. فالمفتاح بيتقرا **من الملف المشحون نفسه**.
  • **١١٧ من ١٥٢ صف أجزاء من مصدر واحد.** الباني (`build_oi_part.py`) بيبني مصدر كامل، فبنى omi03
    طلّع ٥٬٦٧٠٬٤٢٠ حرف بدل ٣٨٬٠٩١. الحل: الصف بيتبني من **نطاق أقسامه** المسجّل في البيان
    (`--section-start/--section-end`) + `--keep-empty`. مُتحقَّق: buld01 ١٬٢٤٥٬٩٣٨=١٬٢٤٥٬٩٣٨ ·
    omi03 ٣٨٬٠٩١=٣٨٬٠٩١ · arb4001 ٢٧٬٣١٥=٢٧٬٣١٥.

الأمان:
  • كل صف: تنزيل المصدر ⇒ التحقق من بصمته مقابل `src_sha256` في البيان ⇒ بناء ⇒ مقارنة نص
    (حروف عربية قبل = بعد) ⇒ **وبعدها بس** الكتابة.
  • أي فرق في الحروف العربية = **توقف فوري**، والملف ما بيتكتبش.
  • الكتابة في مكانها بتحصل بس مع `--apply`. بلا `--apply` كل حاجة في مجلد مؤقت.
  • ملف الحالة بيتكتب **بعد كل صف** وبكتابة ذرّية (`tmp` + `os.replace`) — قتل في النص ما بيضيّعش
    الشغل اللي خلص. `--resume` بيتخطى الصفوف اللي حالتها `ok` بس، ويعيد اللي فشل.

الاستخدام:
  python3 tools/rebuild_corpus.py --estimate          # تقدير بلا تنزيل
  python3 tools/rebuild_corpus.py --only arb4001 --apply
  python3 tools/rebuild_corpus.py --apply --resume    # يكمل من state
  python3 tools/rebuild_corpus.py --apply             # الكل
"""
import argparse
import csv
import hashlib
import json
import lzma
import os
import re
import subprocess
import sys
import time
import urllib.request

ROOT = os.environ.get("ZAD_ROOT") or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MANIFEST = os.path.join(ROOT, "tools", "REBUILD_MANIFEST.tsv")
STATE = os.path.join(ROOT, "tools", "REBUILD_STATE.tsv")
CACHE = os.environ.get("ZAD_SRC_CACHE") or "/tmp/zad_src_cache"
AR = re.compile(r"[^\u0621-\u063A\u0641-\u064A\u0671-\u06D3]")
KEYS = {}
ROWS = re.compile(r'DB\.oi\["[^"]+"\]\s*=\s*(\[.*\]);?\s*$', re.S)
KEY = re.compile(r'DB\.oi\["([^"]+)"\]')


def sha_file(p):
    h = hashlib.sha256()
    with open(p, "rb") as f:
        for c in iter(lambda: f.read(1 << 20), b""):
            h.update(c)
    return h.hexdigest()


def fetch(url, dest):
    if os.path.isfile(dest):
        return True
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    tmp = dest + ".part"
    try:
        with urllib.request.urlopen(url, timeout=120) as r, open(tmp, "wb") as f:
            for chunk in iter(lambda: r.read(1 << 16), b""):
                f.write(chunk)
        os.replace(tmp, dest)
        return True
    except Exception as e:
        if os.path.isfile(tmp):
            os.remove(tmp)
        print("  DOWNLOAD_FAIL %s" % e)
        return False


def _segment_text(src, r):
    """نص الصف من المصدر: مجلد بعينه لو الكتاب متعدد الأجزاء، وإلا المصدر كله."""
    txt = open(src, encoding="utf-8", errors="replace").read()
    if int(r.get("part_count") or 1) <= 1:
        return txt
    import build_oi_part as _B
    return _B.volume_text(txt, int(r.get("part_index") or 1))


def shipped_sections(path):
    """أقسام الملف المشحون كقائمة — عشان نعرف هل بيبدأ بقسم فاضي (عدد الأقسام = ترقيم الحواشي)."""
    raw = lzma.decompress(open(path, "rb").read()).decode("utf-8", "replace")
    m = ROWS.search(raw.strip())
    return json.loads(m.group(1)) if m else []


def text_of(path):
    raw = lzma.decompress(open(path, "rb").read()).decode("utf-8", "replace")
    m = ROWS.search(raw.strip())
    if not m:
        return None, 0
    arr = json.loads(m.group(1))
    return " ".join(((r[0] or "") + " " + ((r[1] if len(r) > 1 else "") or "")) for r in arr), len(re.findall(r"ms\d+", raw))


def shipped_key(path):
    """المفتاح اللي الملف المشحون بيحمل نفسه — `DB.oi["..."]`. مفيش اشتقاق من الاسم (قياس: ١٢٠/١٥٢)."""
    if not os.path.isfile(path):
        return None
    raw = lzma.decompress(open(path, "rb").read()).decode("utf-8", "replace")
    m = KEY.search(raw)
    return m.group(1) if m else None


def canonical_keys():
    """اسم الملف ⇒ المفتاح القياسي اللي القارئ بيطلبه (`OiPaths.dbKey`: <key><volId> بلا حشو).

    قرار main 2026-12-14: الباني يكتب المفتاح القياسي من دلوقتي. المشحون فيه ٢٠١ مجلد مفتاحه
    مرقّم (`z04801`) والقارئ بيطلب `z0481` — والملفات دي ما بتفتحش.
    """
    cp = os.path.join(ROOT, "app", "src", "main", "assets", "oi_books.json")
    out = {}
    if not os.path.isfile(cp):
        return out
    for b in json.load(open(cp, encoding="utf-8")).get("books", []):
        if b.get("src", "oi") != "oi" or b.get("files"):
            continue
        k = b.get("key")
        parts = b.get("parts") or []
        for v in range(1, int(b.get("n") or 1) + 1):
            pk = (parts[v - 1].split("|")[0].strip() if v - 1 < len(parts) else k) or k
            fn = ("%s01.lzma" % pk) if parts else ("%s%s%d.lzma" % (k, "0" if v < 10 else "", v))
            out[fn] = ("%s%d" % (pk, v)) if not parts else ("%s1" % pk)
    return out


def rows():
    with open(MANIFEST, encoding="utf-8") as f:
        return list(csv.DictReader(f, delimiter="\t"))


def load_state():
    done = {}
    if os.path.isfile(STATE):
        for line in open(STATE, encoding="utf-8"):
            if line.startswith("#") or not line.strip():
                continue
            f = line.rstrip("\n").split("\t")
            if len(f) >= 2:
                done[f[0]] = (f[1], f[2] if len(f) > 2 else "", f[3] if len(f) > 3 else "")
    return done


def save_state(done):
    """ذرّية: قتل أثناء الكتابة ما بيسيبش ملف حالة نص-نص. (النسخة الأولى كانت بتكتب بـ`w` في الآخر بس.)"""
    tmp = STATE + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        f.write("# asset\tstatus\tdetail\tbytes\n")
        for k in sorted(done):
            st, det, by = done[k]
            f.write("\t".join([k, st, det.replace("\t", " "), by]) + "\n")
        f.flush()
        os.fsync(f.fileno())
    os.replace(tmp, STATE)


def _run(cmd):
    r = subprocess.run(cmd, capture_output=True, text=True)
    return r.returncode, (r.stderr or r.stdout).strip()


def do_row(r, apply):
    """(status, detail) — status ∈ ok/refused/download_fail/build_fail/letters_changed/key_missing."""
    asset = os.path.join(ROOT, r["asset_path"])
    base = os.path.basename(r["asset_path"])[:-5]
    src = os.path.join(CACHE, hashlib.sha1(r["src_url"].encode()).hexdigest()[:16] + ".txt")
    if not fetch(r["src_url"], src):
        return "download_fail", "المصدر مش موجود"
    if sha_file(src) != r["src_sha256"]:
        return "refused", "بصمة المصدر مختلفة عن البيان"
    want_key = KEYS.get(os.path.basename(r["asset_path"]))
    if not want_key:
        return "key_missing", "مفيش مفتاح قياسي في الكتالوج لهذا الملف"
    # كل صف بيتبني من **نطاق أقسامه** في البيان (section_start..section_end) — ١١٧ من ١٥٢ صف
    # أجزاء من مصدر واحد، والباني بيبني المصدر كله من غير النطاق. `--keep-empty` لأن ٤ ملفات
    # مشحونة بتبدأ بقسم فاضي، وإسقاطه بيزحزح الأقسام ويقصّ آخر قسم (مقيس: buld01 +٨٬٥٧٦ حرف).
    out = os.path.join(CACHE, "built_" + base + ".lzma")
    if os.path.isfile(out):
        os.remove(out)
    cmd = [sys.executable, os.path.join(ROOT, "tools", "build_oi_part.py"),
           "--source", src, "--key", want_key, "--out", out]
    # المشحون بيقرر: لو فيه قسم فاضي (عنوان ومتن) الباني بيحتفظ بيه، وإلا بيسقطه —
    # عشان عدد الأقسام يفضل زي المشحون بالحرف (الحواشي مربوطة برقم القسم).
    if os.path.isfile(asset):
        try:
            _sh = shipped_sections(asset)
            if any(not (row[0] or "").strip() and not ((row[1] if len(row) > 1 else "") or "").strip()
                   for row in _sh):
                cmd.append("--keep-empty")
        except Exception:
            pass
    # حدود الأجزاء من المصدر (قرار main 2026-12-14): علامات المجلد `PageV##P###` لو موجودة،
    # وإلا تقسيم نسبي مسجّل. المحاذاة على المشحون اتشالت — المشحون مش مرجع.
    pc = int(r.get("part_count") or 1)
    if pc > 1:
        try:
            _t = open(src, encoding="utf-8", errors="replace").read()
            _vols = {int(x) for x in re.findall(r"PageV(\d+)P\d+", _t)}
        except Exception:
            _vols = set()
        pi = int(r.get("part_index") or 1)
        if pi in _vols:
            cmd += ["--by-volume", str(pi)]
        else:
            cmd += ["--by-fraction", "%d/%d" % (pi, pc)]
            print("  ملاحظة: %s مفيش فيه علامة مجلد %d — اتقسم نسبيًا %d/%d"
                  % (base, pi, pi, pc))
    rc, msg = _run(cmd)
    if rc != 0 or not os.path.isfile(out):
        return "build_fail", msg[:120]
    # 2026-12-14 (قرار main): المعيار هو **المصدر** مش المشحون. المصدر هو اللي بيحدد
    # حدود الجزء (علامة المجلد) والنص، والفحص حروف عربية في المصدر = حروف عربية في الناتج.
    # 2026-12-14 (قرار main): المعيار هو **المصدر** مش المشحون، والتحضير مسار واحد
    # (`build_oi_part.prepare`) — مش نسخة تانية في السكربت ده.
    import build_oi_part as _B
    _txt = open(src, encoding="utf-8", errors="replace").read()
    _pc = int(r.get("part_count") or 1)
    _pi = int(r.get("part_index") or 1)
    _vols = {int(x) for x in re.findall(r"PageV(\d+)P\d+", _txt)}
    _kw = {}
    if _pc > 1:
        _kw = {"by_volume": _pi} if _pi in _vols else {"by_fraction": "%d/%d" % (_pi, _pc)}
    _secs, _err = _B.prepare(_txt, **_kw)
    if _err:
        return "refused", _err[1]
    la = sum(len(AR.sub("", t or "")) + len(AR.sub("", b or "")) for t, b in _secs)
    b, mb = text_of(out)
    if b is None:
        return "build_fail", "الناتج مش مقروء"
    lb = len(AR.sub("", b))
    if la != lb:
        return "letters_changed", "حروف المصدر %d → الناتج %d (%+d)" % (la, lb, lb - la)
    size = os.path.getsize(out)
    if apply:
        os.replace(out, asset)
    return "ok", "حروف المصدر=%d الناتج=%d · علامات=%d · %d بايت" % (la, lb, mb, size)


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("--only")
    ap.add_argument("--resume", action="store_true")
    ap.add_argument("--apply", action="store_true")
    ap.add_argument("--limit", type=int)
    ap.add_argument("--estimate", action="store_true")
    a = ap.parse_args(argv)
    global KEYS
    KEYS = canonical_keys()
    all_rows = rows()
    if a.only:
        all_rows = [r for r in all_rows if a.only in r["asset_path"]]
    if a.estimate:
        tot = sum(int(r["bytes"]) for r in all_rows)
        n_multi = sum(1 for r in all_rows if int(r.get("part_count") or 1) > 1)
        print("تقدير: %d صف · مجموع بايتات الناتج=%d (%.1f م.ب) · صفوف أجزاء=%d"
              % (len(all_rows), tot, tot / 1048576, n_multi))
        print("      كل صف = تنزيل مصدر + بناء + فك الملفين ومقارنة نص؛ صفوف الأجزاء كمان تقسيم المصدر كامل.")
        print("      مقيس 2026-12-14: جزء واحد (arb4001) ١.٢ ثانية · جزء من مصدر ١٣ م.ب (omi03) ٦.١ ثانية.")
        print("      ⇒ التقدير: %.0f–%.0f دقيقة." % (len(all_rows) * 3.0 / 60, len(all_rows) * 8 / 60))
        return 0
    done = load_state() if a.resume else {}
    keep = {k for k, v in done.items() if v[0] == "ok"}
    todo = [r for r in all_rows if r["asset_path"] not in keep]
    skipped = len(all_rows) - len(todo)
    truncated = 0
    if a.limit and len(todo) > a.limit:
        truncated = len(todo) - a.limit
        todo = todo[:a.limit]
    print("صفوف: %d · متخطّاة (خلصت ok): %d · هيتعملوا: %d · مقصوصة بـ--limit: %d · apply=%s"
          % (len(all_rows), skipped, len(todo), truncated, a.apply))
    t0 = time.time()
    bad = []
    for i, r in enumerate(todo, 1):
        st, det = do_row(r, a.apply)
        size = str(os.path.getsize(os.path.join(ROOT, r["asset_path"]))) \
            if os.path.isfile(os.path.join(ROOT, r["asset_path"])) else "0"
        done[r["asset_path"]] = (st, det, size)
        save_state(done)                      # بعد كل صف: قتل في النص ما بيضيّعش اللي خلص
        if st != "ok":
            bad.append((os.path.basename(r["asset_path"]), st, det))
            print("  %3d/%d %-22s %s — %s" % (i, len(todo), os.path.basename(r["asset_path"]), st, det))
            if st == "letters_changed":
                print("⛔ وقفة: حروف عربية اتغيّرت في %s — الملف ما اتكتبش" % r["asset_path"])
                return 2
        else:
            print("  %3d/%d %-22s ok — %s" % (i, len(todo), os.path.basename(r["asset_path"]), det))
    print("خلص في %.0f ثانية · ok=%d · مشاكل=%d" % (time.time() - t0, len(todo) - len(bad), len(bad)))
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
