#!/usr/bin/env python3
"""يحوّل مخرجات القياس الخام لجدول التقرير: الهدف · المقيس · الحكم.

الاستخدام:
  python3 tools/perf_report.py <dir-before> [<dir-after>] [--md]

كل مجلد فيه `results.tsv` و/أو `startup.tsv` (من tools/perf_device.sh) و`BUILD_INFO.txt`
(من خطوة هوية البناء في الـworkflow).

القواعد:
  * الرقم بيتنسب للكوميت اللي في `BUILD_INFO.txt` جنبه. لو مفيش: `SHA_NOT_REPORTED` — مش تخمين.
  * التجميع بين التكرارات = **وسيط**، مش متوسط (تكرار واحد بطيء بيحرّف المتوسط).
  * سيناريو مش مقيس = `NOT_MEASURED`، ومش بيتحسب ناجح ولا فاشل.
  * الأهداف من perf_limits.json؛ والهدف اللي مفيش له رقم مقيس بيتكتب «مش مقيس».
"""
import json
import os
import statistics
import sys

TARGETS = [
    # (scenario, metric_key, target_default, direction, label, target_key_in_perf_limits)
    # ملاحظة مهمة: «فتح المصحف < ١ ثانية» **مش** زمن إطار. مفيش طريقة تطلعها من gfxinfo،
    # فالرقم بيجي من مؤقّت التطبيق نفسه (Perf.record("open:mushaf")) اللي بيتكتب في open.tsv.
    # لو الملف مش موجود، الهدف بيتكتب «مش مقيس» — وممنوع نستبدله بـp90 إطار يبان كأنه زمن فتح.
    ("cold_start", "startup_total_ms", 2000, "<=", "أول فتح للتطبيق < ٢ ثانية", "startup_ms_max"),
    ("mushaf_open", "open_ms", 1000, "<=", "فتح المصحف < ١ ثانية", "mushaf_ms_max"),
    ("library_scroll", "jank_pct", 0.0, "<=", "تمرين المكتبة: صفر تقطيع", None),
    ("library_scroll", "over_32ms", 0, "<=", "تمرين المكتبة: صفر إطار > ٣٢ مللي", "over_32ms_max"),
    ("book_open", "over_32ms", 0, "<=", "فتح كتاب: صفر إطار > ٣٢ مللي", "over_32ms_max"),
    ("search_open", "over_32ms", 0, "<=", "فتح البحث: صفر إطار > ٣٢ مللي", "over_32ms_max"),
    ("search_typing", "p99_ms", 16.7, "<=", "الكتابة في البحث: p99 في الميزانية", "frame_ms_max"),
    ("nav", "open_ms", 300, "<=", "الانتقال بين الشاشات < ٣٠٠ مللي", "transition_ms_max"),
]


def load_targets(limits_path):
    """أهداف من perf_limits.json — مصدر واحد للأرقام. اللي مش موجود بيرجع للافتراضي المعلن."""
    out = {}
    if not limits_path or not os.path.isfile(limits_path):
        return out
    try:
        data = json.load(open(limits_path, encoding="utf-8"))
    except (json.JSONDecodeError, OSError):
        return out
    t = data.get("targets") or {}
    for k, v in t.items():
        if k.startswith("_"):
            continue
        if isinstance(v, (int, float)):
            out[k] = float(v)
    return out


NUM = ("frames", "jank_pct", "over_32ms", "over_32ms_pct", "missed_vsync",
       "p50_ms", "p90_ms", "p99_ms", "max_ms", "open_ms")


def read_build_info(d):
    p = os.path.join(d, "BUILD_INFO.txt")
    if not os.path.isfile(p):
        return {"commit": "SHA_NOT_REPORTED", "patches": "UNKNOWN", "device": "UNKNOWN"}
    info = {}
    for line in open(p, encoding="utf-8", errors="replace"):
        if "=" in line:
            k, v = line.rstrip("\n").split("=", 1)
            info[k.strip()] = v.strip()
    return {"commit": info.get("commit", "SHA_NOT_REPORTED"),
            "patches": info.get("patches", "UNKNOWN"),
            "device": info.get("device", "UNKNOWN")}


def read_results(d):
    """scenario -> {metric: [قيم لكل تكرار]}"""
    out = {}
    p = os.path.join(d, "results.tsv")
    if os.path.isfile(p):
        header = None
        for line in open(p, encoding="utf-8", errors="replace"):
            parts = line.rstrip("\n").split("\t")
            if not parts or not parts[0]:
                continue
            if header is None:
                header = parts
                continue
            row = dict(zip(header, parts))
            sc = row.get("scenario", "")
            if not sc:
                continue
            for k in NUM:
                v = row.get(k, "")
                try:
                    val = float(v)
                except ValueError:
                    continue
                out.setdefault(sc, {}).setdefault(k, []).append(val)
    p = os.path.join(d, "startup.tsv")
    if os.path.isfile(p):
        header = None
        for line in open(p, encoding="utf-8", errors="replace"):
            parts = line.rstrip("\n").split("\t")
            if not parts or not parts[0]:
                continue
            if header is None:
                header = parts
                continue
            row = dict(zip(header, parts))
            try:
                val = float(row.get("total_time_ms", ""))
            except ValueError:
                continue
            out.setdefault(row.get("scenario", "cold_start"), {}).setdefault("startup_total_ms", []).append(val)
    p = os.path.join(d, "open.tsv")
    if os.path.isfile(p):
        # من مؤقّت التطبيق: screen<TAB>open_ms — سطر لكل شاشة اتفتحت.
        header = None
        for line in open(p, encoding="utf-8", errors="replace"):
            parts = line.rstrip("\n").split("\t")
            if not parts or not parts[0]:
                continue
            if header is None:
                header = parts
                continue
            row = dict(zip(header, parts))
            try:
                ms = float(row.get("open_ms", ""))
            except ValueError:
                continue
            sc = "mushaf_open" if "mushaf" in row.get("screen", "") else "nav"
            out.setdefault(sc, {}).setdefault("open_ms", []).append(ms)
    return out


def med(vals):
    return statistics.median(vals) if vals else None


def verdict(measured, target, direction):
    if measured is None:
        return "مش مقيس"
    if direction == "<=":
        return "PASS" if measured <= target else "FAIL"
    return "PASS" if measured >= target else "FAIL"


def summarize(d, limits=None):
    data = read_results(d)
    info = read_build_info(d)
    rows = []
    for sc, metric, default_target, direction, label, tkey in TARGETS:
        target = (limits or {}).get(tkey, default_target) if tkey else default_target
        vals = data.get(sc, {}).get(metric, [])
        m = med(vals)
        rows.append({
            "label": label, "scenario": sc, "metric": metric,
            "target": target, "measured": None if m is None else round(m, 2),
            "n": len(vals), "verdict": verdict(m, target, direction),
        })
    return info, rows, data


def fmt(v):
    return "—" if v is None else f"{v:g}"


def main(argv):
    if len(argv) < 2:
        print(__doc__)
        return 2
    dirs = [a for a in argv[1:] if not a.startswith("--")]
    md = "--md" in argv
    limits_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "perf_limits.json")
    if "--limits" in argv:
        limits_path = argv[argv.index("--limits") + 1]
    limits = load_targets(limits_path)
    before = summarize(dirs[0], limits)
    after = summarize(dirs[1], limits) if len(dirs) > 1 else None

    if md:
        cols = ["الهدف", "المقيس قبل", "الحكم قبل", "المقيس بعد", "الحكم بعد", "الكوميت المبني"]
        print("| " + " | ".join(cols) + " |")
        print("|" + "|".join(["---"] * len(cols)) + "|")
        for i, row in enumerate(before[1]):
            a = after[1][i] if after else None
            print("| " + " | ".join([
                row["label"],
                fmt(row["measured"]) + f" (n={row['n']})",
                row["verdict"],
                fmt(a["measured"]) + f" (n={a['n']})" if a else "—",
                a["verdict"] if a else "—",
                before[0]["commit"] + ("" if not after else " → " + after[0]["commit"]),
            ]) + " |")
        print()
        for tag, res in (("قبل", before), ("بعد", after)):
            if res is None:
                continue
            info = res[0]
            print(f"- {tag}: commit={info['commit']} · patches={info['patches']} · device={info['device']}")
    else:
        for tag, res in (("BEFORE", before), ("AFTER", after)):
            if res is None:
                continue
            info, rows = res[0], res[1]
            print(f"== {tag}: commit={info['commit']} device={info['device']}")
            for r in rows:
                print(f"  {r['verdict']:12s} {r['label']}: {fmt(r['measured'])} (هدف {r['target']}, n={r['n']})")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
