#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة مصدر العنوان: كل عنوان قسم لازم يكون موجودًا حرفيًا في ملف مصدره، وأي عنوان جديد بلا مصدر = فشل.

**ليه مش «العنوان موجود في متن قسمه»؟** مقيس ١٢ ديسمبر ٢٠٢٦: العنوان موجود كبادئة للمتن في **١٬٣٩٤**
قسمًا من ٢٤٢٬٨٤٩ (**٠٫٦٪**) — لأن الباني بيشيل سطر العنوان من المتن. فالشرط ده مستحيل يعدّي على الشجرة
السليمة، والبواية اللي مستحيل تعدّي مش بواية. البديل اللي بيثبت نفس الحاجة (إن العنوان مش مقتطع من الهوا):
**العنوان لازم يكون موجودًا في علامات عنوان ملف المصدر المذكور في `lic`** — نفس منطق
`gen_titles_provenance.py` بعد قرار ١٢ ديسمبر (تساوي بعد التطبيع، **بلا قاعدة البادئة**: ١٩ من ٢٨
عنوانًا مطابقًا بالبادئة كان في القسم الغلط).

**الطريقة (منع الرجوع، مش سدّ الدين):** خط أساس `tools/titles_source_baseline.tsv` فيه عدد العناوين
غير الموروثة لكل كتاب كما هي اليوم. البواية تفشل لو كتاب زاد عدده — يعني عنوان جديد دخل بلا مصدر، أو
عنوان سليم اتكسر. الدين القديم مسجّل، والجديد ممنوع.

  python3 tools/gate_title_source.py                 # بوابة البناء
  python3 tools/gate_title_source.py --write-base    # يكتب خط الأساس من الشجرة الحالية
  python3 tools/gate_title_source.py --canary        # كاناري: يزرع عنوانًا ملفقًا، ولازم يفشل
"""
import json, lzma, os, re, shutil, subprocess, sys, tempfile

ROOT = os.environ.get("ZAD_ROOT") or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "tools"))
import gen_titles_provenance as G  # norm(), source_headings(), SID, sections()

A = os.path.join(ROOT, "app/src/main/assets")
VOL = os.path.join(A, "vol/data/oi_lz")
BASE = os.path.join(ROOT, "tools/titles_source_baseline.tsv")
MIRROR = "/downloads/oi"
CACHE = "/downloads/oi_cache"


def have_mirror():
    return os.path.isdir(CACHE) or os.path.isdir(os.path.join(MIRROR, ".git"))


def catalogue():
    return {b["key"]: b for b in json.load(open(os.path.join(A, "oi_books.json"), encoding="utf-8"))["books"]}


def src_path(book):
    lic = (book or {}).get("lic") or ""
    m = G.SID.search(lic)
    if not m:
        return ""
    sid = m.group(1)
    return "data/%s/%s/%s" % (sid.split(".")[0], ".".join(sid.split(".")[:2]), sid)


def volumes():
    return sorted(f for f in os.listdir(VOL) if f.endswith(".lzma") and "_idx" not in f)


def measure(vol_dir, cat, heads_cache):
    """{book: (untraced_titles_list, total_titled)}"""
    out = {}
    for f in sorted(os.listdir(vol_dir)):
        if not f.endswith(".lzma") or "_idx" in f:
            continue
        key = re.sub(r"\d{2}\.lzma$", "", f)
        sp = src_path(cat.get(key))
        if sp not in heads_cache:
            heads_cache[sp] = G.source_headings(sp) if sp else {}
        heads = heads_cache[sp]
        miss, total = out.get(key, ([], 0))
        for t, _b in G.sections(os.path.join(vol_dir, f)):
            nt = G.norm(t)
            if not nt:
                continue                      # العنوان الفاضي حسابه في `gate_empty_titles.py`
            total += 1
            if nt not in heads:
                miss.append(t)
        out[key] = (miss, total)
    return out


def load_base():
    base = {}
    if os.path.isfile(BASE):
        for ln in open(BASE, encoding="utf-8"):
            q = ln.rstrip("\n").split("\t")
            if len(q) >= 2 and q[0] and not q[0].startswith("#"):
                base[q[0]] = int(q[1])
    return base


def write_base(stats):
    with open(BASE, "w", encoding="utf-8") as fh:
        fh.write("# كتاب\tعناوين غير موروثة\tإجمالي العناوين — خط أساس منع الرجوع (١٢ ديسمبر ٢٠٢٦)\n")
        for k in sorted(stats):
            miss, total = stats[k]
            fh.write("%s\t%d\t%d\n" % (k, len(miss), total))
    print("خط الأساس اتكتب: %s (%d كتابًا · %d عنوانًا غير موروث)"
          % (BASE, len(stats), sum(len(m) for m, _t in stats.values())))


def report(stats, base, label, show=8):
    worse, improved, te, tt = [], [], 0, 0
    for k, (miss, total) in sorted(stats.items()):
        te += len(miss)
        tt += total
        b = base.get(k)
        if b is None:
            if miss:
                worse.append((k, len(miss), total, "كتاب جديد بلا خط أساس"))
            continue
        if len(miss) > b:
            worse.append((k, len(miss), total, "زيادة %d عن خط الأساس (%d)" % (len(miss) - b, b)))
        elif len(miss) < b:
            improved.append((k, b, len(miss)))
    print("بوابة مصدر العنوان — %s" % label)
    print("  عناوين: %s · غير موروثة: %s (%.1f%%) · كتب: %d"
          % (f"{tt:,}", f"{te:,}", 100.0 * te / max(1, tt), len(stats)))
    for k, n, total, why in worse:
        print("  OVER %-14s %6d/%6d غير موروث — %s" % (k, n, total, why))
        for t in stats[k][0][:show]:
            print("        · %s" % t[:90])
    if improved:
        print("  أحسن من خط الأساس (مسموح، سجّلوه في الخط بالكتابة التانية): %d كتابًا" % len(improved))
        for k, b, n in improved[:show]:
            print("        %-14s %d → %d" % (k, b, n))
    if worse:
        print("FAIL: %d كتابًا زادت عناوينها غير الموروثة — عنوان جديد بلا مصدر أو عنوان سليم اتكسر." % len(worse))
        return 1
    print("PASS: مفيش عنوان جديد بلا مصدر، ومفيش كتاب زاد عن خط أساسه.")
    return 0


def canary(cat):
    """يزرع عنوانًا ملفقًا في كتاب سليم (صفر غير موروث) ويتأكد إن البوابة بتفشل."""
    heads_cache = {}
    stats = measure(VOL, cat, heads_cache)
    clean = [k for k, (m, t) in stats.items() if t > 10 and not m and src_path(cat.get(k))]
    if not clean:
        print("CANARY: مفيش كتاب سليم بمصدر — غير مقيس")
        return 2
    target = sorted(clean)[0]
    f = next(x for x in volumes() if re.sub(r"\d{2}\.lzma$", "", x) == target)
    tmp = tempfile.mkdtemp(prefix="canary_title_")
    try:
        dst = os.path.join(tmp, f)
        shutil.copy2(os.path.join(VOL, f), dst)
        raw = lzma.open(dst, "rb").read().decode("utf-8")
        m = re.search(r'DB\.oi\["([^"]+)"\]=', raw)
        arr = json.loads(raw[m.end():].rstrip().rstrip(";"))
        i = next(j for j, it in enumerate(arr) if G.norm(it[0]))
        original = arr[i][0]
        arr[i][0] = "عنوان ملفق كاناري بلا مصدر في الملف"
        with lzma.open(dst, "wb") as fh:
            fh.write((raw[:m.end()] + json.dumps(arr, ensure_ascii=False)).encode("utf-8"))
        rc = report(measure(tmp, cat, {}), {target: 0}, "كاناري: عنوان ملفق مزروع في %s" % target)
        if rc == 0:
            print("CANARY FAIL: البوابة ما شافتش العنوان الملفق")
            return 1
        print("CANARY OK: البوابة فشلت على العنوان الملفق (المطلوب)")
        arr[i][0] = original
        with lzma.open(dst, "wb") as fh:
            fh.write((raw[:m.end()] + json.dumps(arr, ensure_ascii=False)).encode("utf-8"))
        rc2 = report(measure(tmp, cat, {}), {target: 0}, "كاناري بعد الإرجاع")
        if rc2 != 0:
            print("CANARY FAIL: البوابة لسه فاشلة بعد الإرجاع")
            return 1
        print("CANARY OK: رجع PASS بعد الإرجاع")
        return 0
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main():
    if not os.path.isdir(VOL):
        print("NOT MEASURED: مفيش ملفات .lzma")
        return 2
    if not have_mirror():
        print("NOT MEASURED: مرآة OpenITI مش موجودة (%s أو %s)" % (MIRROR, CACHE))
        return 2
    cat = catalogue()
    if "--write-base" in sys.argv:
        write_base(measure(VOL, cat, {}))
        return 0
    if "--canary" in sys.argv:
        return canary(cat)
    return report(measure(VOL, cat, {}), load_base(), "الشجرة")


if __name__ == "__main__":
    sys.exit(main())
