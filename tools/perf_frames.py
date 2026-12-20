#!/usr/bin/env python3
"""يقرا dumpsys gfxinfo framestats ويطلّع أرقام التقطيع.

الاستخدام:
  tools/perf_frames.py <framestats.txt> [--json]

المدخل: خرج `adb shell dumpsys gfxinfo <pkg> framestats` زي ما هو.
الخرج: عدد الإطارات · نسبة التقطيع · p50/p90/p99 · أقصى إطار · عدّاد >16.7 و>32 مللي.

قواعد (tools/MEASUREMENT_RULES.md):
  * الإطار اللي لسه ما خلصش (FrameCompleted <= 0) بيتشال، مش بيتحسب صفر.
  * ملف مفيش فيه ولا إطار مكتمل = UnknownFormat، مش صفر ومش PASS.
  * كل رقم بيتطبع جنبه العدّاد اللي اتقاس عليه.
"""
import json
import sys

FRAME_BUDGET_MS = 1000.0 / 60.0  # 16.67
BAD_MS = 32.0


class UnknownFormat(Exception):
    pass


def parse(text):
    cols = None
    frames = []
    for line in text.splitlines():
        s = line.strip()
        if s.startswith("Flags,IntendedVsync"):
            cols = s.split(",")
            continue
        if cols is None or not s or not s[0].isdigit():
            continue
        parts = s.split(",")
        if len(parts) < len(cols):
            continue
        row = dict(zip(cols, parts))
        try:
            flags = int(row["Flags"])
            intended = int(row["IntendedVsync"])
            completed = int(row["FrameCompleted"])
            handle = int(row.get("HandleInputStart", "0"))
        except (KeyError, ValueError):
            continue
        # إطار لسه في الطريق: IntendedVsync سلبي أو FrameCompleted صفر/سلبي
        if intended <= 0 or completed <= 0 or completed < intended:
            continue
        frames.append({
            "flags": flags,
            "intended_ns": intended,
            "completed_ns": completed,
            "frame_ms": (completed - intended) / 1e6,
            "work_ms": (completed - handle) / 1e6 if handle > 0 else None,
            "missed_vsync": bool(flags & 1),
        })
    if cols is None:
        raise UnknownFormat("مفيش سطر أعمدة framestats في الملف")
    if not frames:
        raise UnknownFormat("مفيش إطار مكتمل واحد في الملف")
    return frames


def pct(vals, q):
    if not vals:
        return None
    s = sorted(vals)
    k = (len(s) - 1) * q
    lo = int(k)
    hi = min(lo + 1, len(s) - 1)
    return round(s[lo] + (s[hi] - s[lo]) * (k - lo), 2)


def summarize(frames):
    ms = [f["frame_ms"] for f in frames]
    n = len(ms)
    janky = sum(1 for m in ms if m > FRAME_BUDGET_MS)
    bad = sum(1 for m in ms if m > BAD_MS)
    missed = sum(1 for f in frames if f["missed_vsync"])
    return {
        "frames": n,
        "janky": janky,
        "jank_pct": round(100.0 * janky / n, 2),
        "over_32ms": bad,
        "over_32ms_pct": round(100.0 * bad / n, 2),
        "missed_vsync": missed,
        "p50_ms": pct(ms, 0.50),
        "p90_ms": pct(ms, 0.90),
        "p99_ms": pct(ms, 0.99),
        "max_ms": round(max(ms), 2),
        "budget_ms": round(FRAME_BUDGET_MS, 2),
    }


def first_frame_after(frames, after_ns):
    """زمن فتح الشاشة: من لحظة اللمس (بساعة الجهاز المونوتونية) لحد نهاية أول إطار بعدها.

    ده بديل حقيقي عن مؤقّت التطبيق: بيقيس نفس اللي المستخدم شايفه، من غير ما نلمس كود.
    بيرجّع None لو مفيش إطار بعد اللحظة دي — مش صفر.
    """
    cands = [f for f in frames if f["intended_ns"] >= after_ns]
    if not cands:
        return None
    first = min(cands, key=lambda f: f["intended_ns"])
    return round((first["completed_ns"] - after_ns) / 1e6, 2)


def main(argv):
    if len(argv) < 2:
        print(__doc__)
        return 2
    text = open(argv[1], encoding="utf-8", errors="replace").read()
    try:
        frames = parse(text)
    except UnknownFormat as e:
        print(f"FAIL: {argv[1]}: {e}")
        return 1
    s = summarize(frames)
    if "--after-ns" in argv:
        # زمن فتح الشاشة: لحظة اللمس (ساعة الجهاز) → أول إطار بعدها.
        ns = int(argv[argv.index("--after-ns") + 1])
        s["open_ms"] = first_frame_after(frames, ns)
        s["open_after_ns"] = ns
    if "--json" in argv:
        print(json.dumps(s, ensure_ascii=False))
    else:
        print(f"frames={s['frames']} janky={s['janky']} ({s['jank_pct']}%) "
              f">32ms={s['over_32ms']} ({s['over_32ms_pct']}%) missed_vsync={s['missed_vsync']}")
        if "open_ms" in s:
            print(f"open={s['open_ms']}ms (من لحظة اللمس {s['open_after_ns']}ns)")
        print(f"p50={s['p50_ms']}ms p90={s['p90_ms']}ms p99={s['p99_ms']}ms max={s['max_ms']}ms "
              f"(budget {s['budget_ms']}ms)")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
