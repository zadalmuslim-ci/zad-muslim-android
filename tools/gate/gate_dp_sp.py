#!/usr/bin/env python3
"""بوابة handWrittenDpSpDoNotGrow — عدد مقاسات dp/sp المكتوبة بالإيد في واجهة التطبيق ما يزيدش.

القاعدة: أي مقاس فى الواجهة يجى من توكن (DesignTokens / Pad / Type / dpx / spx)، مش رقم مكتوب.
البوابة بتقارن العدد الحالى بـ**baseline متسجّل في المستودع** (tools/gate/dp_sp_baseline.txt)، مش بسقف ثابت:
سقف ٣٠ والعدد ٢٣ كان معناه إن ٧ أرقام مكتوبة بالإيد تقدروا تدخلوا والبواية تفضل PASS.
الـbaseline معناه «ما يزيدش عن اللي كان». لو العدد قل، الـbaseline الجديد بيتكتب **بكوميت متتبَّع** (مش بمفتاح).
ملف تعريف التوكنز نفسه (ui/Pad.kt) مستثنى: هو المكان الوحيد المسموح فيه الرقم.

usage: gate_dp_sp.py <tree> [--limit N] [--selftest]
exit:  0 = العدد ≤ الـbaseline · 1 = زاد · 2 = مفيش baseline (غير مقيس)
"""
import sys, os, re, glob, tempfile, shutil

BASELINE = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'dp_sp_baseline.txt')
TOKEN_FILES = ("app2/ui/Pad.kt",)
PAT = re.compile(r'(?<![\w.])(\d+(?:\.\d+)?)\s*\.(dp|sp)\b')

def strip_comments(t):
    t = re.sub(r'/\*.*?\*/', '', t, flags=re.S)
    return "\n".join(re.sub(r'//.*$', '', l) for l in t.splitlines())

def count(root):
    main = os.path.join(root, "app/src/main")
    per, total = {}, 0
    for p in glob.glob(os.path.join(main, "**/*.kt"), recursive=True):
        rel = os.path.relpath(p, main).replace(os.sep, "/")
        if any(rel.endswith(t) for t in TOKEN_FILES):
            continue
        n = len(PAT.findall(strip_comments(open(p, encoding="utf-8").read())))
        if n:
            per[rel] = n
            total += n
    return total, per

def read_baseline(path):
    """أول رقم مش تعليق في الملف. None = مفيش baseline."""
    if not os.path.isfile(path):
        return None
    for line in open(path, encoding="utf-8"):
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        try:
            return int(line)
        except ValueError:
            return None
    return None

def write_baseline(path, total, per):
    with open(path, "w", encoding="utf-8") as f:
        f.write("# baseline بوابة handWrittenDpSpDoNotGrow — العدد المقيس يوم ما الـbaseline اتكتب.\n")
        f.write("# البوابة بتفشل لو العدد زاد عنه. لو قل، الـbaseline الجديد بيتكتب بكوميت متتبَّع.\n")
        for k, v in sorted(per.items(), key=lambda kv: (-kv[1], kv[0])):
            f.write("#   %s = %d\n" % (k, v))
        f.write("%d\n" % total)
    return total

def main():
    args = [a for a in sys.argv[1:]]
    if "--selftest" in args:
        # عيب مزروع: نضيف ملف فيه مقاسين مكتوبين بالإيد ونشوف البوابة بتفشل
        root = tempfile.mkdtemp()
        try:
            os.makedirs(os.path.join(root, "app/src/main/java"))
            with open(os.path.join(root, "app/src/main/java/Planted.kt"), "w", encoding="utf-8") as f:
                f.write("package x\nval a = 16.dp\nval b = 14.sp\n")
            total, _ = count(root)
            ok = total == 2
            print(("SELFTEST PASS" if ok else "SELFTEST FAIL") + f" planted=2 counted={total}")
            return 0 if ok else 1
        finally:
            shutil.rmtree(root, ignore_errors=True)
    root = args[0] if args and not args[0].startswith("--") else "."
    total, per = count(root)
    top = sorted(per.items(), key=lambda kv: -kv[1])[:5]
    detail = " · ".join(f"{k}={v}" for k, v in top)
    # 2026-12-14 (أمر main): `--write-baseline` اتشال — خط أساس بتكتبه نفس الأداة اللي بتقيسه
    # هو بوابة بتقارن الرقم بنفسها. الملف متتبَّع في git وبيتغيّر بكوميت ومراجعة.
    base = read_baseline(BASELINE)
    if base is None:
        print(f"GATE handWrittenDpSpDoNotGrow NOT MEASURED — literals={total} but no baseline at {BASELINE}")
        print("  SETUP (غير مقيس): اكتب %s بكوميت متتبَّع (خط الأساس ملف في git، مش مفتاح)" % BASELINE)
        return 2
    cap = int(args[args.index("--limit") + 1]) if "--limit" in args else None
    grew = total > base
    verdict = "FAIL" if (grew or (cap is not None and total > cap)) else "PASS"
    cap_s = f" cap={cap}" if cap is not None else ""
    print(f"GATE handWrittenDpSpDoNotGrow {verdict} — literals={total} baseline={base}{cap_s} files={len(per)} [{detail}]")
    if grew:
        print(f"  +{total - base} over the baseline: a literal came in that should have been a token. [{detail}]")
    elif total < base:
        # 2026-12-14 (أمر main): الماركر بالاسم — الأساس القديم بيبان، مش بيعدّي بصمت.
        print(f"BASELINE_STALE={BASELINE} — القياس {total} والمتتبَّع {base} (−{base - total}) · شغّل الأداة واعمل كوميت")
    return 0 if verdict == "PASS" else 1

if __name__ == "__main__":
    sys.exit(main())
