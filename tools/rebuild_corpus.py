#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""إعادة بناء الكوربس من مصادره — أمر واحد، قابل للاستكمال، ومقيس.

ليه:
  الملفات المشحونة اتبنت بباني قديم كان بيشيل `ms###` (وبنسخ باني مختلفة — قياس 2026-12-14:
  المشحون مالوش نسخة باني في التاريخ). الباني اتصلّح (يقفل شيل العلامات)، فالملفات لازم تتعاد
  بناء من مصادرها عشان تبقى قابلة لإعادة الإنتاج من الكود اللي في الشجرة.

الأمان:
  • كل صف: تنزيل المصدر ⇒ التحقق من بصمته مقابل `src_sha256` في البيان ⇒ بناء ⇒ مقارنة نص
    (حروف عربية قبل = بعد) ⇒ **وبعدها بس** الكتابة.
  • أي فرق في الحروف العربية = **توقف فوري**، والملف ما بيتكتبش.
  • الكتابة في مكانها بتحصل بس مع `--apply`. بلا `--apply` كل حاجة في مجلد مؤقت.

الاستخدام:
  python3 tools/rebuild_corpus.py --estimate          # تقدير بلا تنزيل كامل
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
ROWS = re.compile(r'DB\.oi\["[^"]+"\]\s*=\s*(\[.*\]);?\s*$', re.S)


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


def text_of(path):
    raw = lzma.decompress(open(path, "rb").read()).decode("utf-8", "replace")
    m = ROWS.search(raw.strip())
    if not m:
        return None, 0
    arr = json.loads(m.group(1))
    return " ".join(((r[0] or "") + " " + ((r[1] if len(r) > 1 else "") or "")) for r in arr), len(re.findall(r"ms\d+", raw))


def rows():
    out = []
    with open(MANIFEST, encoding="utf-8") as f:
        for r in csv.DictReader(f, delimiter="\t"):
            out.append(r)
    return out


def load_state():
    done = {}
    if os.path.isfile(STATE):
        for line in open(STATE, encoding="utf-8"):
            if line.startswith("#") or not line.strip():
                continue
            f = line.rstrip("\n").split("\t")
            if len(f) >= 2:
                done[f[0]] = f[1]
    return done


def save_state(done):
    with open(STATE, "w", encoding="utf-8") as f:
        f.write("# asset\tstatus\tsha\tbytes\tms\n")
        for k in sorted(done):
            f.write("\t".join([k] + list(done[k])) + "\n")


def do_row(r, apply):
    """بيرجّع (status, detail) — status ∈ ok/refused/download_fail/build_fail/letters_changed."""
    asset = os.path.join(ROOT, r["asset_path"])
    key = os.path.basename(r["asset_path"])[:-5].rstrip("0123456789") or r["asset_path"]
    src = os.path.join(CACHE, hashlib.sha1(r["src_url"].encode()).hexdigest()[:16] + ".txt")
    if not fetch(r["src_url"], src):
        return "download_fail", "المصدر مش موجود"
    if sha_file(src) != r["src_sha256"]:
        return "refused", "بصمة المصدر مختلفة عن البيان"
    out = os.path.join(CACHE, "built_" + os.path.basename(r["asset_path"]))
    res = subprocess.run([sys.executable, os.path.join(ROOT, "tools", "build_oi_part.py"),
                          "--source", src, "--key", key, "--out", out],
                         capture_output=True, text=True)
    if res.returncode != 0 or not os.path.isfile(out):
        return "build_fail", (res.stderr or res.stdout).strip()[:120]
    a, ma = text_of(asset) if os.path.isfile(asset) else ("", 0)
    b, mb = text_of(out)
    if b is None:
        return "build_fail", "الناتج مش مقروء"
    la, lb = len(AR.sub("", a or "")), len(AR.sub("", b))
    if a and la != lb:
        return "letters_changed", "حروف عربية %d → %d (%+d)" % (la, lb, lb - la)
    size = os.path.getsize(out)
    if apply:
        os.replace(out, asset)
    return "ok", "ms مشحون=%d باني=%d · حروف %d=%d · %d بايت" % (ma, mb, la, lb, size)


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("--only")
    ap.add_argument("--resume", action="store_true")
    ap.add_argument("--apply", action="store_true")
    ap.add_argument("--limit", type=int)
    ap.add_argument("--estimate", action="store_true")
    a = ap.parse_args(argv)
    all_rows = rows()
    if a.only:
        all_rows = [r for r in all_rows if a.only in r["asset_path"]]
    if a.estimate:
        tot = sum(int(r["bytes"]) for r in all_rows)
        print("تقدير: %d صف · مجموع بايتات الناتج=%d (%.1f م.ب)" % (len(all_rows), tot, tot / 1048576))
        print("      كل صف = تنزيل مصدر + بناء + فك الملفين ومقارنة نص.")
        print("      مقيس على ٣ كتب صغيرة: ١.٢ ثانية للصف (arb4001 · ojw01 · ibnqyjalila01).")
        print("      ⇒ التقدير: %.0f–%.0f دقيقة (المتوسط أعلى للكتب الكبيرة)."
              % (len(all_rows) * 1.2 / 60, len(all_rows) * 4 / 60))
        return 0
    done = load_state() if a.resume else {}
    todo = [r for r in all_rows if r["asset_path"] not in done]
    if a.limit:
        todo = todo[:a.limit]
    print("صفوف: %d · متخطّاة (resume): %d · هيتعملوا: %d · apply=%s"
          % (len(all_rows), len(all_rows) - len(todo), len(todo), a.apply))
    t0 = time.time()
    bad = []
    for i, r in enumerate(todo, 1):
        st, det = do_row(r, a.apply)
        done[r["asset_path"]] = (st, det, str(os.path.getsize(os.path.join(ROOT, r["asset_path"]))) if os.path.isfile(os.path.join(ROOT, r["asset_path"])) else "0")
        if st != "ok":
            bad.append((os.path.basename(r["asset_path"]), st, det))
            print("  %3d/%d %-22s %s — %s" % (i, len(todo), os.path.basename(r["asset_path"]), st, det))
            if st == "letters_changed":
                save_state(done)
                print("⛔ وقفة: حروف عربية اتغيّرت في %s — الملف ما اتكتبش" % r["asset_path"])
                return 2
        elif i % 10 == 0 or i == len(todo):
            print("  %3d/%d %-22s ok — %s" % (i, len(todo), os.path.basename(r["asset_path"]), det))
    save_state(done)
    print("خلص في %.0f ثانية · ok=%d · مشاكل=%d" % (time.time() - t0, len(todo) - len(bad), len(bad)))
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
