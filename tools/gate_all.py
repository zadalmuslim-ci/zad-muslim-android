#!/usr/bin/env python3
"""gate_all.py — نقطة واحدة: كل بوابة وكل كاناري في تقرير واحد.

ليه: `gate_search_index_apk` كانت صح، وكانت بتحمرّ، ومحدش شغّلها — لأن التشغيل كان
قايمة خطوات في وركفلو بتتنسى. من دلوقتي `deliver.yml` بينادي الملف ده وبس.

بيغطي التلات أنواع اللي في `tools/`:
1. بوابات السجل في `tools/gates.py` (GATES) — بتتنفّذ في العملية، بعدد عمّال.
2. موديولات `tools/gate_*.py` اللي مش في السجل — بتتنفّذ كعمليات مستقلة (rc: 0=PASS، غير كده FAIL).
3. الكاناري — بـ`gates.py --selftest` وقراءة سطر كل عطل مزروع (أمسكت/فوتت).

قواعد الإصدار (fail-closed):
· استثناء في بوابة = FAIL (مش SKIP) · بوابة بترجع صفر أرقام مقيسة = FAIL (بوابة بلا مدخلات مش بوابة)
· `--release`: أي SKIP أو N/A أو كاناري فوتت = فشل.
"""
import argparse
import json
import os
import re
import subprocess
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import gates          # noqa: E402
import gate_coverage  # noqa: E402

# موديولات مش في سجل gates.py: (الموديول، الوضع، مهلة، سبب التخطّي لو artifact)
# الوضع: "root" = بياخد مسار الشجرة · "artifact" = محتاج مدخل مش موجود إلا في الـCI (APK/TSV/مفتاح)
def wiring():
    """(يتوصل, artifact, external) من `tools/GATE_WIRING.tsv`.

    2026-12-21 (main): «بوابة مش موصولة = مش بوابة». فكل بوابة مش في `SUBPROC` ولا في سجل
    `gates.py` لازم يكون لها سطر: `wire` (بتتوصل بالمشغّل من هنا) أو `artifact-required` /
    `external` (مستحيل تتقاس على الشجرة، وبتظهر في التقرير «مش مقاسة» — مش ناجحة).
    """
    p = os.path.join(HERE, 'GATE_WIRING.tsv')
    wire, artifact, external = [], [], []
    if not os.path.isfile(p):
        return wire, artifact, external
    for line in open(p, encoding='utf-8'):
        if not line.strip() or line.startswith('#'):
            continue
        c = line.rstrip('\n').split('\t')
        if len(c) < 3 or c[0] == 'path':
            continue
        # المسار كامل من غير `tools/` ومن غير `.py` — البوابات مش كلها في tools/ (فيها tools/gate/ وtools/content_pipeline/)
        mod = c[0].strip()
        if mod.startswith('tools/'):
            mod = mod[len('tools/'):]
        if mod.endswith('.py'):
            mod = mod[:-3]
        if c[1] == 'wire':
            arg = c[3].strip() if len(c) > 3 else 'pos'
            # 2026-12-21: 'root-branch' = --root + --expected-branch بالفرع اللي الـCI شغّال عليه.
            # gate_governance بيفترض integration/fix-all، فمن غير الفرع الحقيقي كان هيحمرّ على
            # أي PR من فرع تاني — حمرا كاذبة على شجرة سليمة.
            mode = {'flag': 'tree', 'root': 'rootflag', 'root-branch': 'rootbranch'}.get(arg, 'root')
            to = 90
            if len(c) > 4 and c[4].strip().isdigit():
                to = int(c[4].strip())      # مهلتها من الجدول: البوابات التقيلة ليها وقتها
            wire.append((mod, mode, to, ''))
        elif c[1] == 'artifact-required':
            artifact.append((mod, c[2]))
        elif c[1] == 'external':
            external.append((mod, c[2]))
    return wire, artifact, external


SUBPROC = [
    ("gate_apk_parity", "artifact", 60, "محتاج APK مبنى (--apk)"),
    ("gate_content_reproducible", "artifact", 900, "محتاج شبكة + البيان الكامل (NEEDS_CI_INPUT)"),
    ("gate_arabic_digits3", "artifact", 60, "NEEDS_CI_INPUT: محتاج شجرة سيمانتكس مولّدة (مش في الشجرة)"),
    ("gate_asset_pack_parity", "root", 90, ""),
    ("gate_asset_pins", "artifact", 60, "محتاج APK/مانيفست أصول"),
    ("gate_assets_tracked", "root", 90, ""),
    ("gate_basmala", "root", 60, ""),
    ("gate_book_has_file", "artifact", 60, "محتاج كتالوج + باك مفتوح"),
    ("gate_calibrate", "artifact", 60, "محتاج مدخلات معايرة"),
    ("gate_canary_ledger", "root", 150, ""),
    ("gate_cancelled", "artifact", 60, "NEEDS_CI_INPUT: محتاج --terms (CANCELLED_TERMS في أسرار الـCI)"),
    ("gate_compose_state", "root", 60, ""),
    ("gate_content_counts", "root", 60, ""),
    ("gate_content_pipeline", "root", 90, ""),
    ("gate_corpus_pin", "artifact", 60, "محتاج باك + pin كاملين"),
    ("gate_cover_distinct", "root", 60, ""),
    ("gate_digit_states", "artifact", 60, "NEEDS_CI_INPUT: محتاج شجرة سيمانتكس مولّدة (مش في الشجرة)"),
    ("gate_display_numbers", "root", 60, ""),
    ("gate_drawable_refs", "root", 60, ""),
    ("gate_footnote_asset", "root", 90, ""),
    ("gate_footnote_spans", "root", 150, ""),
    ("gate_icons", "root", 60, ""),
    ("gate_index_map", "root", 60, ""),
    ("gate_ktsrc_use", "root", 60, ""),
    ("gate_lic_shape", "root", 60, ""),
    ("gate_license", "root", 60, ""),
    ("gate_names_cover", "root", 60, ""),
    ("gate_no_deletion", "root", 60, ""),
    ("gate_no_empty", "root", 150, ""),
    ("gate_no_outside_paths", "root", 60, ""),
    ("gate_one_key", "artifact", 60, "محتاج --apk"),
    ("gate_pack_hash", "root", 90, ""),
    ("gate_pack_matches_tree", "root", 60, ""),
    ("gate_pins_match", "root", 60, ""),
    ("gate_provenance", "artifact", 60, "محتاج مدخلات أثر"),
    ("gate_search_index_apk", "artifact", 60, "محتاج APK مبنى"),
    ("gate_search_text", "artifact", 60, "محتاج APK مبنى"),
    ("gate_selftest_report", "root", 150, ""),
    ("gate_smoke_rows", "artifact", 60, "محتاج --tsv"),
    ("gate_source_ratio", "root", 150, ""),
    ("gate_theme_fields", "root", 60, ""),
    ("gate_title_tokens", "dir", 90, ""),
    ("gate_visible_books", "root", 60, ""),
]

SKIP = "SKIP"
# 2026-12-21 (main): تلات حالات — PASS / FAIL / NOT_MEASURED.
# المهلة والـSIGKILL و`rc=2` دول NOT_MEASURED: البوابة ما اشتغلتش، ما قاستش ولقت عيب.
# NOT_MEASURED **بيوقف التسليم** زي FAIL بالظبط، بس ما بيتحسبش معاه في العدّ.
NOT_MEASURED = "NOT_MEASURED"


def _last_line(text, n=160):
    for ln in reversed([x for x in text.splitlines() if x.strip()]):
        return ln.strip()[:n]
    return ""


def _gate_job(args):
    """عملية مستقلة: بوابة واحدة من السجل. بتتنفّذ في ProcessPool."""
    root, gid, name = args
    g = globals()
    try:
        import gates as _g
        fn = dict((i, f) for i, _n, f in _g.GATES)[gid]
    except Exception as e:  # pragma: no cover
        return gid, name, "FAIL", 0.0, "تعذّر تحميل البوابة: %s" % e
    t0 = time.time()
    try:
        ok, detail = fn(root)
    except Exception as e:
        return gid, name, "FAIL", time.time() - t0, "البوابة نفسها وقعت (fail-closed): %s: %s" % (type(e).__name__, str(e)[:200])
    dt = time.time() - t0
    if ok is None:
        return gid, name, "N/A", dt, str(detail)
    if not ok:
        return gid, name, "FAIL", dt, str(detail)
    # fail-closed: بوابة ناجحة بلا رقم مقيس = بوابة على صفر مدخلات
    if not re.search(r"\d", str(detail)):
        return gid, name, "FAIL", dt, "صفر أرقام مقيسة في نتيجة البوابة — بوابة بلا مدخلات مش بوابة: " + str(detail)[:120]
    return gid, name, "PASS", dt, str(detail)


def _subproc_job(args):
    root, mod, mode, to, why = args
    if mode == "artifact":
        return mod, "SKIP", 0.0, "مش مقيسة محليًا: " + why
    t0 = time.time()
    # "dir": البوابة بتاخد `--dir` على مجلد أجزاء oi_lz مش جذر الشجرة
    argv = ([sys.executable, os.path.join(HERE, mod + ".py"), "--dir",
             os.path.join(root, "app/src/main/assets/vol/data/oi_lz")] if mode == "dir"
            else ([sys.executable, os.path.join(HERE, mod + ".py"), "--tree", root]
                  if mode == "tree"
                  else ([sys.executable, os.path.join(HERE, mod + ".py"), "--root", root,
                         "--expected-branch", os.environ.get("GITHUB_REF_NAME") or "integration/fix-all"]
                        if mode == "rootbranch"
                        else ([sys.executable, os.path.join(HERE, mod + ".py"), "--root", root]
                              if mode == "rootflag"
                              else [sys.executable, os.path.join(HERE, mod + ".py"), root]))))
    try:
        p = subprocess.run(argv, capture_output=True, text=True, timeout=to)
    except subprocess.TimeoutExpired:
        # 2026-12-21 (main): المهلة مش فشل — دي بوابة ما اشتغلتش. تلات حالات مش اتنين.
        return mod, NOT_MEASURED, time.time() - t0, "تجاوزت المهلة %ds — NOT_MEASURED (مش FAIL ومش PASS)" % to
    out = (p.stdout or "") + (p.stderr or "")
    dt = time.time() - t0
    if p.returncode < 0:
        # إشارة (SIGKILL/ذاكرة) = البوابة ما كملتش
        return mod, NOT_MEASURED, dt, "اتقتلت بإشارة %d — NOT_MEASURED" % (-p.returncode)
    if p.returncode == 0:
        return mod, "PASS", dt, _last_line(out)
    if p.returncode == 2:
        # اتفاقية الشجرة: ٢ = مش مقيس (N/A)، مش فشل
        return mod, NOT_MEASURED, dt, "rc=2 (مش مقيس): " + _last_line(out, 120)
    if re.search(r"unrecognized arguments|the following arguments are required|error:", out):
        return mod, "FAIL", dt, "طريقة النداء غلط (البوابة محتاجة وسائط): " + _last_line(out, 120)
    return mod, "FAIL", dt, "rc=%d · %s" % (p.returncode, _last_line(out))


def _canary_phase():
    """بيشغّل selftest مرة واحدة ويقرا سطر كل عطل مزروع: `<gid> أمسكت|فوتت [fname]`."""
    t0 = time.time()
    p = subprocess.run([sys.executable, os.path.join(HERE, "gates.py"), "--selftest"],
                       capture_output=True, text=True, timeout=1800)
    out = (p.stdout or "") + (p.stderr or "")
    dt = time.time() - t0
    per, counts = {}, {}
    for ln in out.splitlines():
        m = re.match(r"^(\S+) (أمسكت|فوتت) \[([^\]]*)\]", ln)
        if m:
            gid, hit, fname = m.group(1), m.group(2) == "أمسكت", m.group(3)
            per.setdefault(gid, {"cases": 0, "caught": 0, "missed": []})
            per[gid]["cases"] += 1
            if hit:
                per[gid]["caught"] += 1
            else:
                per[gid]["missed"].append(fname)
        m2 = re.match(r"^== عدّ الكاناري لكل بوابة: (.*)$", ln)
        if m2:
            for tok in m2.group(1).split("·"):
                tok = tok.strip()
                if "=" in tok:
                    k, v = tok.split("=", 1)
                    if "/" in v:
                        a, b = v.split("/", 1)
                        counts[k.strip()] = (int(a), int(b))
    summary = [ln for ln in out.splitlines() if ln.startswith("# SELFTEST")]
    return per, counts, dt, p.returncode, (summary[-1] if summary else "")


def judge(all_rows, can, release=False):
    """(rc, تفاصيل) — حكم المشغّل على تقريره. اتفصلت عن `main()` عشان يبقى ليها كاناري.

    2026-12-21: `--canary` كان معناه «شغّل الـselftest كله كمان» — تشغيل كامل مش كاناري:
    كان بياخد دقايق ومش بيثبت إن المشغّل بيمسك بوابة مكسورة أو كاناري فوّتت. الحكم بقى دالة
    ليها كاناري في أقل من ثانية، والتشغيل الكامل وراه `--canary-suite`.
    """
    bad = [r for r in all_rows if r["verdict"] in ("FAIL", "BROKEN")]
    skipped = [r["id"] for r in all_rows if r["verdict"] == SKIP]
    na = [r["id"] for r in all_rows if r["verdict"] == "N/A"]
    miss = [g for g, v in can.items() if v[0] != v[1]] if can else []
    na_noreason = [r["id"] for r in all_rows
                   if r["verdict"] == "N/A" and not str(r.get("detail") or "").strip()]
    nm = [r["id"] for r in all_rows if r["verdict"] == NOT_MEASURED]
    bad_ids = [r["id"] for r in bad] + na_noreason
    release_fail = bool(release and (bad_ids or skipped or na or miss or nm))
    if release_fail:
        rc = 1
    else:
        # كاناري فوّتت = بوابة ميتة، وNOT_MEASURED = بوابة ما اشتغلتش: الاتنين بيوقفوا التسليم.
        rc = 1 if (bad_ids or miss or nm) else (2 if (na or skipped) else 0)
    return rc, {"bad": bad_ids, "skipped": skipped, "na": na, "miss": miss,
                "not_measured": nm, "na_noreason": na_noreason, "release_fail": release_fail}


def canary():
    """كاناري المشغّل: تقرير مصنوع — لازم كل نوع حكم يطلع زي ما هو مكتوب."""
    from canary_harness import run

    def row(i, v, d="سبب مقيس"):
        return {"id": i, "verdict": v, "seconds": 0.0, "detail": d}

    ok = [row("G1", "PASS"), row("G2", "PASS")]
    can_ok = {"G1": [1, 1], "G2": [1, 1]}

    def v(rows, can=None, release=False):
        return judge(rows, can_ok if can is None else can, release)

    return run("GATE_ALL", [
        ("كل حاجة PASS ⇒ rc=0", True, lambda: (v(ok)[0] == 0, v(ok)[1])),
        ("بوابة FAIL ⇒ rc=1", True, lambda: (v(ok + [row("G3", "FAIL")])[0] == 1, "")),
        ("بوابة BROKEN ⇒ rc=1", True, lambda: (v(ok + [row("G4", "BROKEN")])[0] == 1, "")),
        ("SKIP ⇒ rc=2 (مش صفر)", True, lambda: (v(ok + [row("G5", SKIP, "CI-only")])[0] == 2, "")),
        ("كاناري فوّتت ⇒ rc=1", True,
         lambda: (v(ok, {"G1": [1, 1], "G2": [0, 1]})[0] == 1, "")),
        ("N/A بلا سبب مكتوب ⇒ rc=1", True,
         lambda: (v(ok + [row("G6", "N/A", "")])[0] == 1, "")),
        ("وضع الإصدار: SKIP ⇒ rc=1", True,
         lambda: (v(ok + [row("G7", SKIP, "CI-only")], release=True)[0] == 1, "")),
        ("وضع الإصدار: كل حاجة PASS ⇒ rc=0", True, lambda: (v(ok, release=True)[0] == 0, "")),
        ("NOT_MEASURED (مهلة/إشارة/rc=2) ⇒ rc=1 مش 0", True,
         lambda: (v(ok + [row("G8", NOT_MEASURED, "مهلة")])[0] == 1, "")),
        ("NOT_MEASURED بيوقف الإصدار", True,
         lambda: (v(ok + [row("G9", NOT_MEASURED, "مهلة")], release=True)[0] == 1, "")),
        ("NOT_MEASURED ما بيتحسبش FAIL", True,
         lambda: ("G10" not in v(ok + [row("G10", NOT_MEASURED, "مهلة")])[1]["bad"], "")),
    ])


def main(argv):
    ap = argparse.ArgumentParser(description="كل البوابات والكاناري في تقرير واحد")
    ap.add_argument("tree", nargs="?", default=".")
    ap.add_argument("--out", default=os.path.join(HERE, "..", "gates_report.json"))
    ap.add_argument("--jobs", type=int, default=4)
    ap.add_argument("--release", action="store_true", help="أي SKIP/N/A/كاناري فوتت = فشل")
    ap.add_argument("--canary", action="store_true", help="كاناري المشغّل: تقرير مصنوع — كل حكم لازم يطلع صح")
    ap.add_argument("--canary-suite", action="store_true",
                    help="شغّل selftest البوابات كله كمان (بطيء: دقايق، مش كاناري)")
    ap.add_argument("--only", default="", help="أرقام بوابات مفصولة بفاصلة")
    ap.add_argument("--no-subproc", action="store_true")
    ap.add_argument("--resume", action="store_true", help="كمّل من تقرير سابق لنفس الشجرة")
    a = ap.parse_args(argv)
    root = os.path.abspath(a.tree)
    only = {x.strip() for x in a.only.split(",") if x.strip()}
    known = {g[0] for g in gates.GATES}
    if a.canary:                      # كاناري المشغّل: ثانية واحدة، وقبل أي تشغيل حقيقي
        print("== كاناري gate_all")
        return canary()
    if only and not (only & known):
        print("FAIL — --only %r: مفيش ولا بوابة بالمعرّف ده (المعروف %d)" % (a.only, len(known)))
        return 2
    if only:
        # --only معناه «ده بس»: كان لسه بيشغّل الـsubproc والتغطية والكاناري مع إن المستخدم طلب بوابة واحدة.
        a.no_subproc = True

    report = {"tree": root, "started_at": time.strftime("%Y-%m-%dT%H:%M:%S"),
              "gates": [], "subproc": [], "canary": {}, "summary": {}}
    if os.path.isfile(a.out):
        try:
            old = json.load(open(a.out, encoding="utf-8"))
            if old.get("tree") == root:
                report["canary"] = old.get("canary", {})
                if a.resume:
                    report["gates"] = old.get("gates", [])
                    report["subproc"] = old.get("subproc", [])
        except Exception:
            pass

    done = {r["id"] for r in report.get("gates", [])} if os.path.isfile(a.out) else set()
    jobs = []
    for gid, name, fn in gates.GATES:
        if only and gid not in only:
            continue
        if gid in done:            # --resume: اللي اتقاس في نداء سابق ما يتقاسش تاني
            continue
        if gid in gates.EXCEPTIONS:
            report["gates"].append({"id": gid, "title": name, "verdict": "FAIL", "seconds": 0.0,
                                    "detail": "استثناء مكتوب: " + gates.EXCEPTIONS[gid]})
            continue
        if gid in gates.CI_ONLY and not os.environ.get("ZAD_CI"):
            report["gates"].append({"id": gid, "title": name, "verdict": SKIP, "seconds": 0.0,
                                    "detail": "CI-only: " + gates.CI_ONLY[gid]})
            continue
        jobs.append((root, gid, name))

    t_all = time.time()
    from concurrent.futures import ProcessPoolExecutor
    try:
        with ProcessPoolExecutor(max_workers=max(1, a.jobs)) as ex:
            for gid, name, verdict, dt, detail in ex.map(_gate_job, jobs, chunksize=1):
                report["gates"].append({"id": gid, "title": name, "verdict": verdict,
                                        "seconds": round(dt, 2), "detail": detail})
    except Exception as e:
        # عامل اتقتل (ذاكرة/إشارة) — ما نفقدش اللي خلص: بنكمّل واحد واحد في العملية
        print("# pool وقع (%s: %s) — بنكمّل تسلسليًا" % (type(e).__name__, e))
        got = {r["id"] for r in report["gates"]}
        for job in jobs:
            if job[1] in got:
                continue
            gid, name, verdict, dt, detail = _gate_job(job)
            report["gates"].append({"id": gid, "title": name, "verdict": verdict,
                                    "seconds": round(dt, 2), "detail": detail})
    gates_seconds = time.time() - t_all

    if not a.no_subproc:
        t1 = time.time()
        sdone = {r["id"] for r in report.get("subproc", [])}
        extra, artifact, external = wiring()
        known = {m for m, _mo, _t, _w in SUBPROC}
        jobs_all = list(SUBPROC) + [w for w in extra if w[0] not in known]
        sjobs = [(root, m, mode, to, why) for m, mode, to, why in jobs_all if m not in sdone]
        with ProcessPoolExecutor(max_workers=max(1, a.jobs)) as ex:
            for mod, verdict, dt, detail in ex.map(_subproc_job, sjobs, chunksize=1):
                report["subproc"].append({"id": mod, "verdict": verdict,
                                          "seconds": round(dt, 2), "detail": detail})
        # اللي مش ممكن يتقاس على الشجرة: بيتسجل «مش مقاس» بسبب مكتوب، مش نجاح ومش سكوت
        for mod, why in artifact:
            report["subproc"].append({"id": mod, "verdict": "N/A", "seconds": 0.0,
                                      "detail": "artifact-required: " + why})
        for mod, why in external:
            report["subproc"].append({"id": mod, "verdict": "N/A", "seconds": 0.0,
                                      "detail": "external: " + why})
        gates_seconds += time.time() - t1

    if only:
        report["coverage"] = {"verdict": "N/A",
                              "detail": "--only %s: التغطية مش متقاسة في تشغيل محدود" % a.only}
    else:
        cov = gate_coverage.check(root, gates.GATES, gates.CANARY)
        report["coverage"] = {"verdict": "N/A" if cov[0] is None else ("PASS" if cov[0] else "FAIL"),
                              "detail": cov[1]}

    if a.canary_suite:
        per, counts, cdt, crc, csum = _canary_phase()
        report["canary"] = {"per_gate": per, "counts": counts, "seconds": round(cdt, 1),
                            "rc": crc, "summary": csum}
    report["summary"]["gates_seconds"] = round(gates_seconds, 1)

    all_rows = [{"id": r["id"], "verdict": r["verdict"], "seconds": r["seconds"], "detail": r["detail"]}
                for r in report["gates"]] + \
               [{"id": r["id"], "verdict": r["verdict"], "seconds": r["seconds"], "detail": r["detail"]}
                for r in report["subproc"]] + \
               [{"id": "gate_coverage", "verdict": report["coverage"]["verdict"], "seconds": 0.0,
                 "detail": report["coverage"]["detail"]}]
    tally = {}
    for r in all_rows:
        tally[r["verdict"]] = tally.get(r["verdict"], 0) + 1
    can = report["canary"].get("counts")
    can_missing = not isinstance(can, dict) or not can
    can = can if isinstance(can, dict) else {}
    report["summary"].update({
        "total": len(all_rows), "tally": tally,
        "gates_registry": len(report["gates"]), "subproc_modules": len(report["subproc"]),
        "canary_gates": len(can), "canary_failed": sorted([k for k, v in can.items() if v[0] != v[1]]),
        "canary_missing": can_missing,
    })
    os.makedirs(os.path.dirname(os.path.abspath(a.out)), exist_ok=True)
    json.dump(report, open(a.out, "w", encoding="utf-8"), ensure_ascii=False, indent=1)

    # الجدول
    w = max([len(r["id"]) for r in all_rows] + [6])
    for r in all_rows:
        print("%-*s %-5s %6.2fs  %s" % (w, r["id"], r["verdict"], r["seconds"], r["detail"][:120]))
    for gid in sorted(can):
        c, t = can[gid]
        print("%-*s %-5s %6s   كاناري %d/%d" % (w, gid, "PASS" if c == t else "FAIL", "", c, t))
    print("# gate_all: total=%d %s gates=%.1fs canary=%s" %
          (len(all_rows), tally, gates_seconds,
           "MISSING (مش اتشغّل — مش صفر)" if can_missing else "%ss" % report["canary"].get("seconds", "-")))
    if report["canary"].get("summary"):
        print("# " + report["canary"]["summary"])

    bad = [r for r in all_rows if r["verdict"] in ("FAIL", "BROKEN")]
    skipped = [r["id"] for r in all_rows if r["verdict"] == SKIP]
    na = [r["id"] for r in all_rows if r["verdict"] == "N/A"]
    miss = [g for g, v in can.items() if v[0] != v[1]] if can else []
    if bad:
        print("# FAIL: " + ", ".join(r["id"] for r in bad))
    if skipped:
        print("# SKIP(%d): %s" % (len(skipped), ",".join(skipped)))
    if na:
        print("# N/A(%d): %s" % (len(na), ",".join(na)))
    if miss:
        print("# كاناري فوتت: " + ",".join(miss))
    rc, v = judge(all_rows, can, a.release)
    if v["na_noreason"]:
        print("# N/A بلا سبب مكتوب (FAIL): " + ",".join(v["na_noreason"]))
    if v["release_fail"]:
        print("# RELEASE: فشل — SKIP/N-A/كاناري-فوتت ممنوعين في وضع الإصدار")
    return rc


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
