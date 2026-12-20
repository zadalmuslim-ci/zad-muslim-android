#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة الوسوم — بتقيس **خرج البحث** اللي المستخدم بيشوفه، مش المحتوى.

ليه اتغيّرت (١٣ ديسمبر ٢٠٢٦): النسخة القديمة كانت بتعدّ `{{صل}}` في ملفات الأصول وبتقول PASS،
والمستخدم كان لسه شايف `{{صل}}` خام في نتايج البحث. السبب إن المحتوى سليم بالتصميم (البيانات مطابقة
للمصدر بالحرف، والتفكيك بيحصل وقت العرض)، والعيب كان في مسار البحث اللي ما بيمرّش على `Markers`.
بوابة بتقيس حاجة غير اللي المستخدم بيشوفها = بوابة خضرا على عيب حقيقي.

اللي بتقيسه دلوقتي:
  أ) المحتوى: كل `{{...}}` في الأصول لازم يكون في خريطة `Markers` (زي الأول — شبكة أمان للمصدر).
  ب) خرج البحث: ملف لقطات من `tools/mk_search_dump.py`. أي `{{` فيه = FAIL، وكل موضع بيتطبع بسياقه.
  ج) قاعدة الأنبياء: `{{صل}}` بعد نبي غير محمد ﷺ لازم يطلع «عليه السلام». البوابة بتطبع كل موضع
     بسياقه، وبتحمر لو المواضع الغلط زادت عن ٣ (السقف المتفق عليه).

الاستخدام:
  python3 tools/gate_markers.py <root> [--search-out PATH] [--self-test]
rc=0 نضيف · rc=1 عيب · rc=2 مفيش مُدخل (بوابة على الفاضي = مرفوضة)
"""
import argparse, glob, json, lzma, os, re, subprocess, sys, tempfile

MAP = {"صل": "صلى الله عليه وسلم", "بسملة": "بسم الله الرحمن الرحيم", "نثر": ""}
PROPHETS = set("""موسى عيسى إبراهيم نوح يوسف داود داوود سليمان هارون يحيى زكريا يعقوب إسحاق اسحاق
إسماعيل اسماعيل أيوب ايوب يونس لوط صالح هود شعيب آدم ادم إلياس الياس اليسع ذو الكفل إدريس ادريس""".split())
KNOWN = {"{{%s}}" % k for k in MAP}
ANY = re.compile(r"\{\{[^{}]{0,80}\}\}")
MAX_WRONG = 3          # السقف المتفق عليه لمواضع قاعدة الأنبياء الغلط


def ctx(text, a, b, pad=45):
    s = max(0, a - pad); e = min(len(text), b + pad)
    return ("…" if s else "") + text[s:e].replace("\n", " ") + ("…" if e < len(text) else "")


# ---------- أ) المحتوى ----------
def content_texts(root):
    a = os.path.join(root, "app/src/main/assets")
    for pat in ("vol/data/**/*.js", "data/**/*.js"):
        for f in glob.glob(os.path.join(a, pat), recursive=True):
            yield f, open(f, encoding="utf-8", errors="replace").read()
    for f in glob.glob(os.path.join(a, "vol/data/oi_lz/*.lzma")):
        if f.endswith("_idx.lzma"):
            continue
        try:
            yield f, lzma.decompress(open(f, "rb").read(), format=lzma.FORMAT_AUTO).decode("utf-8", "replace")
        except Exception:
            continue


def check_content(root):
    files = 0; counts = {}; unknown = []
    for f, s in content_texts(root):
        files += 1
        for m in ANY.findall(s):
            counts[m] = counts.get(m, 0) + 1
            if m not in KNOWN and len(unknown) < 20:
                unknown.append((os.path.basename(f), m))
    print("[أ] المحتوى: files=%d markers=%d distinct=%d" % (files, sum(counts.values()), len(counts)))
    for m, n in sorted(counts.items(), key=lambda x: -x[1]):
        print("     %-12s %5d  %s" % (m, n, "known" if m in KNOWN else "UNKNOWN"))
    if files == 0:
        print("     MISSING: مفيش نص كتب تحت %s" % root); return 2
    if unknown:
        print("     FAIL: وسوم خارج الخريطة هتوصل للشاشة: %s" % unknown[:5]); return 1
    # خط الأساس اللي `Markers.kt` بيشير ليه: `tools/marker_baseline.txt`. لو موجود بنقارن، ولو ناقص بنحذّر
    # (المحتوى نفسه لسه بيتقاس فوق؛ الملف ده بس بيمسك الزيادة في العدّاد).
    base = os.path.join(root, "tools", "marker_baseline.txt")
    if os.path.exists(base):
        want = {}
        for line in open(base, encoding="utf8"):
            parts = line.split()
            if len(parts) >= 2:
                want[parts[0]] = int(parts[1])
        if want != counts:
            print("     FAIL: العدّاد اتغيّر عن خط الأساس %s (دلوقتي %s)" % (want, counts)); return 1
        print("     ok: العدّاد مطابق لخط الأساس")
    else:
        # 2026-12-14: كان WARN + return 0 — البوابة بتخضر وهي مش بتقارن عدّاد. النهارده:
        # عدّاد اتقاس ومفيش خط أساس ⇒ «صفر قياس» ⇒ غير صفر.
        print("     UNMEASURED: tools/marker_baseline.txt مش موجود (Markers.kt بيشير ليه) — "
              "العدّاد اتقاس ومفيش حاجة يتقارن بيها · صفر قياس. شغّل --write-baseline")
        return 2
    print("     ok: كل وسم في الخريطة"); return 0


# ---------- ب/ج) خرج البحث ----------
def load_dump(path):
    rows = []
    with open(path, encoding="utf8") as fh:
        head = json.loads(fh.readline())
        for line in fh:
            line = line.strip()
            if line:
                rows.append(json.loads(line))
    return head.get("provenance", {}), rows


def check_output(path, root, quiet=False):
    if not path or not os.path.exists(path):
        print("     MISSING: مفيش لقطات خرج بحث (%s) — بوابة بتقرا صفر = مرفوضة" % path); return 2
    prov, rows = load_dump(path)
    if not rows or not prov.get("questions"):
        print("     MISSING: اللقطات فاضية أو بلا provenance — مرفوضة"); return 2
    try:
        sha = subprocess.check_output(["git", "-C", root, "rev-parse", "HEAD"], text=True).strip()
        stale = prov.get("tree") not in (sha, "unknown")
    except Exception:
        stale = False
    if not quiet:
        print("     provenance: tool=%s tree=%s engine=%s mode=%s questions=%s k=%s%s" % (
            prov.get("tool"), prov.get("tree"), prov.get("engine"), prov.get("mode"),
            prov.get("questions"), prov.get("k"), "  STALE(HEAD=%s)" % sha if stale else ""))
    bad = 0
    for r in rows:
        for m in ANY.finditer(r["snippet"]):
            bad += 1
            print("     RAW %-12s %s/%s  %s" % (m.group(0), r["book"], r["section"], ctx(r["snippet"], m.start(), m.end())))
    print("[ب] خرج البحث: questions=%s hits=%d  وسوم خام=%d" % (prov.get("questions"), len(rows), bad))
    if bad:
        print("     FAIL: %d وسم خام في المخرَج (اللي المستخدم بيشوفه)" % bad)
        return 1
    # ج) قاعدة الأنبياء: مفيش نبي غير محمد ﷺ وراه «صلى الله عليه وسلم»
    wrong = []
    pat_w = re.compile(r"(%s)\s+(صلى الله عليه وسلم)" % "|".join(sorted(PROPHETS)))
    pat_g = re.compile(r"(%s)\s+(عليه السلام)" % "|".join(sorted(PROPHETS)))
    for r in rows:
        for m in pat_w.finditer(r["snippet"]):
            wrong.append((r, m))
    good = 0
    for r in rows:
        for m in pat_g.finditer(r["snippet"]):
            good += 1
            print("     نبي  %s/%s  %s" % (r["book"], r["section"], ctx(r["snippet"], m.start(), m.end())))
    print("[ج] قاعدة الأنبياء: «عليه السلام»=%d  غلط «صلى الله عليه وسلم»=%d" % (good, len(wrong)))
    for r, m in wrong:
        print("     WRONG %s/%s  %s" % (r["book"], r["section"], ctx(r["snippet"], m.start(), m.end())))
    if len(wrong) > MAX_WRONG:
        print("     FAIL: %d موضع غلط > %d" % (len(wrong), MAX_WRONG)); return 1
    if stale:
        # تحذير مش فشل: اللقطات أداة قياس، مش حقيقة. لو الشجرة اتغيّرت أعد توليدها.
        print("     WARN: اللقطات من شجرة قديمة (%s، HEAD=%s) — أعد توليدها بـ tools/mk_search_dump.py" % (prov.get("tree"), sha))
    print("     ok: صفر وسم خام في المخرَج"); return 0


def self_test(root, path):
    """كل بوابة لازم تحمر على عيب مزروع. الزرع هنا في نسخة من اللقطات، مش في الشجرة."""
    # كاناري ٠: محتوى موجود وخط أساس ناقص ⇒ UNMEASURED (rc=2).
    # السلوك القديم كان WARN + rc=0، والفحص ده بيثبت إن العيب كان موجود.
    t0 = tempfile.mkdtemp(prefix="markers-nobase-")
    os.makedirs(os.path.join(t0, "app/src/main/assets/data"))
    open(os.path.join(t0, "app/src/main/assets/data/x.js"), "w", encoding="utf8").write("نص بلا وسوم")
    rc0 = check_content(t0)
    print("SELF-TEST canary0 (خط الأساس ناقص): rc=%d %s" % (
        rc0, "RED ✓ (كان قبل كده PASS)" if rc0 == 2 else "GREEN ✗ — بوابة بلا خط أساس عدّت"))
    ok0 = rc0 == 2
    if not os.path.exists(path):
        print("SELF-TEST: مفيش لقطات (%s) — شغّل tools/mk_search_dump.py الأول" % path)
        return 0 if ok0 else 1
    prov, rows = load_dump(path)
    ok = ok0
    if rows:
        r0 = dict(rows[0]); i = r0["snippet"].find(" ")
        r0["snippet"] = r0["snippet"][:i] + " {{صل}} " + r0["snippet"][i:]
        with tempfile.NamedTemporaryFile("w", suffix=".jsonl", delete=False, encoding="utf8") as fh:
            fh.write(json.dumps({"provenance": prov}, ensure_ascii=False) + "\n")
            for r in [r0] + rows[1:]:
                fh.write(json.dumps(r, ensure_ascii=False) + "\n")
            tmp = fh.name
        rc = check_output(tmp, root, quiet=True)
        print("SELF-TEST canary1 (وسم مزروع): rc=%d %s" % (rc, "RED ✓" if rc == 1 else "GREEN ✗ — البوابة مش شايفة الوسم"))
        ok = ok and rc == 1
        os.unlink(tmp)
    if rows:
        rows2 = [dict(r) for r in rows]
        for r in rows2[:4]:
            r["snippet"] = "قال موسى صلى الله عليه وسلم " + r["snippet"]
        with tempfile.NamedTemporaryFile("w", suffix=".jsonl", delete=False, encoding="utf8") as fh:
            fh.write(json.dumps({"provenance": prov}, ensure_ascii=False) + "\n")
            for r in rows2:
                fh.write(json.dumps(r, ensure_ascii=False) + "\n")
            tmp = fh.name
        rc = check_output(tmp, root, quiet=True)
        print("SELF-TEST canary2 (٤ أنبياء غلط): rc=%d %s" % (rc, "RED ✓" if rc == 1 else "GREEN ✗ — البوابة مش شايفة القاعدة"))
        ok = ok and rc == 1
        os.unlink(tmp)
    rc = check_output("/tmp/__no_such_dump__.jsonl", root, quiet=True)
    print("SELF-TEST canary3 (ملف ناقص): rc=%d %s" % (rc, "RED ✓" if rc == 2 else "GREEN ✗ — بوابة بتعدّي على الفاضي"))
    ok = ok and rc == 2
    print("SELF-TEST: %s" % ("كل الزروع حمرت ✓" if ok else "فيه زرع عدّى أخضر ✗"))
    return 0 if ok else 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("root")
    ap.add_argument("--search-out", default=os.path.join("tools", "marker_search_out.jsonl"))
    ap.add_argument("--self-test", action="store_true")
    ap.add_argument("--write-baseline", action="store_true")
    a = ap.parse_args()
    path = a.search_out if os.path.isabs(a.search_out) else os.path.join(a.root, a.search_out)
    if a.write_baseline:
        files = 0; counts = {}
        for f, s2 in content_texts(a.root):
            files += 1
            for m in ANY.findall(s2):
                counts[m] = counts.get(m, 0) + 1
        with open(os.path.join(a.root, "tools", "marker_baseline.txt"), "w", encoding="utf8") as fh:
            for m, n in sorted(counts.items(), key=lambda x: -x[1]):
                fh.write("%s %d\n" % (m, n))
        print("كتبت tools/marker_baseline.txt: %s" % counts); return 0
    if a.self_test:
        return self_test(a.root, path)
    print("بوابة الوسوم — G657  root=%s  dump=%s" % (a.root, path))
    rc_a = check_content(a.root)
    rc_b = check_output(path, a.root)
    rc = 2 if 2 in (rc_a, rc_b) else (1 if 1 in (rc_a, rc_b) else 0)
    print("RESULT: %s (rc=%d)" % ({0: "PASS", 1: "FAIL", 2: "MISSING"}[rc], rc))
    return rc


if __name__ == "__main__":
    sys.exit(main())
