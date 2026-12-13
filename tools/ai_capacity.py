#!/usr/bin/env python3
"""ai_capacity.py — بند «سعة الذكاء الاصطناعي المجانية» لدورة المتمم.

يقرأ tools/AI_CAPACITY.tsv (٨ أعمدة إلزامية) + tools/DEFECTS.tsv (عدد الشغل
الميكانيكي المستني) + tools/AI_PROBES.tsv اختياري (نتائج نداءات حقيقية).

قاعدة: كل بند بيطلع ومعه رقم. أي صف ناقص عمود = خطأ خروج 2، مش تخمين.

الاستخدام:
  python3 tools/ai_capacity.py                    # تقرير نصي
  python3 tools/ai_capacity.py --json             # JSON للربط
  python3 tools/ai_capacity.py --now 2026-12-13T05:00:00
"""
import csv, json, os, re, sys, argparse
from datetime import datetime, timedelta

COLS = ["platform","status","email","key_location","daily_cap","last_verified","assigned_job","reason"]
WORKING = {"working"}
NEVER = ("—","-","")
NO_JOB = ("—","-","","none","N/A")

def load_tsv(path):
    if not os.path.exists(path):
        return None, f"MISSING_FILE {path}"
    with open(path, encoding="utf-8") as f:
        rows = list(csv.DictReader(f, delimiter="\t"))
    if not rows:
        return None, f"EMPTY_FILE {path}"
    head = list(rows[0].keys())
    missing = [c for c in COLS if c not in head]
    if missing:
        return None, f"BAD_SCHEMA missing={missing} found={head}"
    return rows, None

def parse_verified(s):
    s = (s or "").strip()
    for fmt in ("%Y-%m-%d %H:%M","%Y-%m-%dT%H:%M","%Y-%m-%d"):
        try:
            head = s.split("(")[0].strip()
            return datetime.strptime(head[:len(datetime.now().strftime(fmt))], fmt)
        except Exception:
            continue
    return None

def real_call(s):
    """نداء حقيقي = تاريخ مقيس ومش (فحص إعدادات / لم يُجرّب)."""
    s = (s or "").strip()
    if s in NEVER:
        return False
    if any(s.startswith(x) for x in ("لم يُجرّب","لا يوجد نداء","مفيش نداء")):
        return False
    if "فحص الإعدادات" in s:
        return False
    return parse_verified(s) is not None

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--file", default="tools/AI_CAPACITY.tsv")
    ap.add_argument("--defects", default="tools/DEFECTS.tsv")
    ap.add_argument("--probes", default="tools/AI_PROBES.tsv")
    ap.add_argument("--now", default=None)
    ap.add_argument("--json", action="store_true")
    a = ap.parse_args()

    now = datetime.strptime(a.now, "%Y-%m-%dT%H:%M:%S") if a.now else datetime.now()
    rows, err = load_tsv(a.file)
    if err:
        out = {"error": err, "accounts_total": 0, "working": 0, "cap_used": 0,
               "lists": {"L1_stale_working": [], "L2_key_error": [], "L3_unused_cap": [], "L4_no_job": []},
               "verdict": "NO_DATA"}
        print(json.dumps(out, ensure_ascii=False, indent=1) if a.json else
              f"AI_CAPACITY total=0 working=0 cap_used=0 verdict=NO_DATA reason={err}")
        return 1

    probes = {}
    probes_missing = not os.path.exists(a.probes)
    if not probes_missing:
        with open(a.probes, encoding="utf-8") as f:
            for p in csv.DictReader(f, delimiter="\t"):
                probes[p.get("platform","").strip()] = p

    # شغل ميكانيكي مستني = independent_ready من تقرير المتمم (مقيس)،
    # ولو مش موجود: عدد العيوب المفتوحة اللي ليها مسبار معرّف.
    waiting_mech = 0
    rp = "tools/mutammim_report.md"
    if os.path.exists(rp):
        for line in open(rp, encoding="utf-8"):
            m = re.search(r"independent=(\d+)", line)
            if m:
                waiting_mech = int(m.group(1)); break
    if waiting_mech == 0 and os.path.exists(a.defects):
        with open(a.defects, encoding="utf-8") as f:
            for d in csv.DictReader(f, delimiter="\t"):
                st = (d.get("status") or "").strip().lower()
                if st in ("open","fail","hold") and (d.get("probe") or "").strip():
                    waiting_mech += 1

    total = len(rows)
    working = [r for r in rows if (r["status"] or "").strip().lower() in WORKING]
    # «سقف مستغل فعلًا» = نداء ناجح: حالة working وعليه نداء حقيقي، أو مسبار HTTP 200.
    cap_used = [r for r in rows
                if real_call(r["last_verified"])
                and ((r["status"] or "").strip().lower() in WORKING
                     or (probes.get(r["platform"].strip(), {}).get("http_status", "").strip() == "200"))]
    used_names = {r["platform"].strip() for r in cap_used}
    L1, L2, L3, L4 = [], [], [], []

    for r in rows:
        name = r["platform"].strip()
        st = (r["status"] or "").strip().lower()
        p = probes.get(name)
        if st in WORKING:
            v = parse_verified(r["last_verified"])
            age = None if v is None else round((now - v).total_seconds()/3600, 1)
            if age is None or age > 24:
                L1.append({"platform": name, "status": st,
                           "hours_since_real_call": age if age is not None else "NONE",
                           "last_verified": r["last_verified"]})
        if st in WORKING:
            hs = (p or {}).get("http_status", "").strip()
            if not p:
                L2.append({"platform": name, "http_status": "NONE", "claimed_status": st,
                           "at": "—", "kind": "UNPROBED"})
            elif hs not in ("", "200"):
                L2.append({"platform": name, "http_status": hs, "claimed_status": st,
                           "at": (p.get("ts") or "").strip(), "kind": "MISMATCH"})
        if name not in used_names and waiting_mech > 0:
            L3.append({"platform": name, "cap_used": 0, "daily_cap": r["daily_cap"].strip() or "—",
                       "waiting_mechanical_items": waiting_mech})
        if (r["assigned_job"] or "").strip() in NO_JOB:
            L4.append({"platform": name, "status": st, "reason": r["reason"].strip()})

    out = {"accounts_total": total, "working": len(working), "blocked": sum(1 for r in rows if r["status"].strip().lower()=="blocked"),
           "rejected": sum(1 for r in rows if r["status"].strip().lower()=="rejected"),
           "cap_used": len(cap_used), "job_assigned": total - len(L4),
           "waiting_mechanical_items": waiting_mech, "probes_recorded": len(probes),
           "lists": {"L1_stale_working": L1, "L2_key_error": L2, "L3_unused_cap": L3, "L4_no_job": L4},
           "verdict": ("NO_DATA" if probes_missing else
                       "OK" if working and len(cap_used) > 0 else "FAIL_NO_WORKING_CAPACITY"),
           "probes_file": a.probes, "probes_missing": probes_missing}

    if a.json:
        print(json.dumps(out, ensure_ascii=False, indent=1))
    else:
        if probes_missing:
            print(f"NO_DATA MISSING_FILE {a.probes} — مفيش قياس، مش صفر")
            return 2
        print(f"AI_CAPACITY total={total} working={len(working)} cap_used={len(cap_used)} "
              f"job_assigned={out['job_assigned']} waiting_mechanical={waiting_mech} probes={len(probes)} verdict={out['verdict']}")
        for tag, lst in (("L1_STALE_WORKING", L1), ("L2_KEY_ERROR", L2), ("L3_UNUSED_CAP", L3), ("L4_NO_JOB", L4)):
            print(f"{tag} n={len(lst)}")
            for it in lst:
                print("  " + " · ".join(f"{k}={v}" for k, v in it.items()))
        if L3 or L4:
            print(f"WARN CAPACITY_IDLE unused_cap={len(L3)}/{total} no_job={len(L4)}/{total} "
                  f"waiting_mechanical={waiting_mech}")
        if out["verdict"] != "OK":
            print(f"ALERT GATE_RED id=AI_CAPACITY verdict={out['verdict']} "
                  f"working={len(working)}/{total} cap_used={len(cap_used)}/{total} "
                  f"unused_cap={len(L3)} no_job={len(L4)}")
    return 0

if __name__ == "__main__":
    sys.exit(main())
