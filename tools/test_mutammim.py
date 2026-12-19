#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""كاناري المتمم — كل خاصية ليها تست بيفشل قبل ويعدّي بعد.

تشغيل: python3 tools/test_mutammim.py
"""
import json
import os
import shutil
import subprocess
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
ENGINE = os.path.join(HERE, "mutammim.py")
COLS = ["id", "kind", "title", "owner", "deadline", "status", "severity", "probe",
        "expect", "before_ref", "evidence", "na_reason", "na_streak", "reassign",
        "opened_cycle", "closed_cycle", "source", "deps", "claimed",
        "blocked_since", "root_cause", "canary", "probe2", "reviewer",
        "na_prev_reason"]

PAST = "2026-01-01T00:00:00+00:00"
FUTURE = "2027-01-01T00:00:00+00:00"
NOW = "2026-06-01T00:00:00+00:00"

PASS_PROBE = 'python3 -c "print(\'INPUTS=1 X=0\')"'
FAIL_PROBE = 'python3 -c "print(\'INPUTS=1 X=5\')"'
ZERO_INPUT_PROBE = 'python3 -c "print(\'INPUTS=0 X=0\')"'


def row(**kw):
    r = {c: "" for c in COLS}
    r.update({"kind": "number", "title": "بند", "owner": "A", "deadline": FUTURE,
              "status": "OPEN", "severity": "P1", "reassign": "0", "na_streak": "0",
              "opened_cycle": "1", "source": "test",
              "root_cause": "سبب جذري مقيس: ترتيب الفحص",
              "probe2": PASS_PROBE, "reviewer": "R"})
    r.update(kw)
    return r


def mk_tree(rows=None, queue=None, delivery=None, state=None, screens=None):
    d = tempfile.mkdtemp(prefix="mutammim-test-")
    os.makedirs(os.path.join(d, "tools"))
    cfg = json.load(open(os.path.join(HERE, "mutammim.json"), encoding="utf-8"))
    if delivery is not None:
        cfg["delivery"] = delivery
    json.dump(cfg, open(os.path.join(d, "tools/mutammim.json"), "w", encoding="utf-8"),
              ensure_ascii=False)
    for name, rs in (("DEFECTS.tsv", rows or []), ("QUEUE.tsv", queue or [])):
        with open(os.path.join(d, "tools", name), "w", encoding="utf-8") as f:
            f.write("\t".join(COLS) + "\n")
            for r in rs:
                f.write("\t".join(str(r.get(c, "")) for c in COLS) + "\n")
    if state:
        json.dump(state, open(os.path.join(d, "tools/mutammim_state.json"), "w", encoding="utf-8"))
    if screens:
        with open(os.path.join(d, "tools/screens.tsv"), "w", encoding="utf-8") as f:
            f.write("screen\tsource_file\tcontent_glob\tmin_chars\n")
            for s in screens:
                f.write("\t".join(s) + "\n")
    return d


def run(tree, *args):
    p = subprocess.run([sys.executable, ENGINE, "--tree", tree] + list(args),
                       capture_output=True, text=True, cwd=tree)
    return p.returncode, (p.stdout or "") + (p.stderr or "")


def read_ledger(tree, name="DEFECTS.tsv"):
    with open(os.path.join(tree, "tools", name), encoding="utf-8") as f:
        lines = [l for l in f.read().splitlines() if l.strip()]
    head = lines[0].split("\t")
    return [dict(zip(head, l.split("\t"))) for l in lines[1:]]


def events(tree):
    p = os.path.join(tree, "tools/mutammim_log.tsv")
    if not os.path.exists(p):
        return []
    return open(p, encoding="utf-8").read().splitlines()[1:]


TESTS = []


def test(fn):
    TESTS.append(fn)
    return fn


# ---------------------------------------------------------------- ٣: الإقفال بدليل
@test
def t_close_refused_without_probe(tree_ok):
    d = mk_tree([row(id="D1", probe="", expect="X==0")])
    rc, out = run(d, "verify", "--id", "D1")
    assert "REFUSED" in out and "NO_PROBE" in out, out
    assert read_ledger(d)[0]["status"] == "OPEN"


@test
def t_close_refused_metric_mismatch(tree_ok):
    d = mk_tree([row(id="D1", probe=FAIL_PROBE, expect="X==0")])
    rc, out = run(d, "verify", "--id", "D1")
    assert rc == 1 and "METRIC_MISMATCH" in out, out
    assert read_ledger(d)[0]["status"] == "OPEN"


@test
def t_close_ok_with_measured_number(tree_ok):
    d = mk_tree([row(id="D1", probe=PASS_PROBE, expect="X==0")])
    rc, out = run(d, "verify", "--id", "D1")
    assert rc == 0 and "CLOSED" in out, out
    r = read_ledger(d)[0]
    assert r["status"] == "CLOSED" and "verified=1" in r["evidence"], r


@test
def t_claim_only_close_is_rolled_back(tree_ok):
    d = mk_tree([row(id="D1", status="CLOSED", evidence="تم يا فندم"),
                 row(id="D2", status="OPEN", probe=PASS_PROBE, expect="X==0")])
    rc, out = run(d, "cycle", "--now", NOW)
    rows = {r["id"]: r for r in read_ledger(d)}
    assert rows["D1"]["status"] == "FAIL", rows["D1"]
    assert rows["D2"]["status"] == "HOLD", rows["D2"]
    assert any("ROLLBACK_NO_EVIDENCE" in e for e in events(d))


# ---------------------------------------------------------------- ٣: تست يفشل قبل
@test
def t_test_kind_needs_before_ref(tree_ok):
    d = mk_tree([row(id="D1", kind="test", probe=PASS_PROBE, expect="X==0",
                     canary="python3 -c \"print('CANARY_CAUGHT=1')\"")])
    rc, out = run(d, "verify", "--id", "D1")
    assert "NO_BEFORE_REF" in out, out
    assert read_ledger(d)[0]["status"] == "OPEN"


@test
def t_test_kind_that_passes_before_is_refused(tree_ok):
    d = mk_tree([row(id="D1", kind="test", probe=PASS_PROBE, expect="X==0",
                     before_ref="HEAD~1",
                     canary="python3 -c \"print('CANARY_CAUGHT=1')\"")])
    subprocess.run(["git", "init", "-q"], cwd=d, check=True)
    open(os.path.join(d, "f"), "w").write("1")
    subprocess.run(["git", "add", "-A"], cwd=d, check=True)
    subprocess.run(["git", "-c", "user.email=t@t", "-c", "user.name=t",
                    "commit", "-qm", "one"], cwd=d, check=True)
    open(os.path.join(d, "f"), "w").write("2")
    subprocess.run(["git", "-c", "user.email=t@t", "-c", "user.name=t",
                    "commit", "-qam", "two"], cwd=d, check=True)
    rc, out = run(d, "verify", "--id", "D1")
    assert "PASSES_BEFORE" in out, out
    assert read_ledger(d)[0]["status"] == "OPEN"


@test
def t_test_kind_fails_before_passes_after(tree_ok):
    d = mk_tree([row(id="D1", kind="test", probe="python3 probe.py",
                     expect="FIXED==1", before_ref="HEAD~1", probe2="python3 probe.py",
                     canary="python3 -c \"print('CANARY_CAUGHT=1')\"")])
    open(os.path.join(d, "probe.py"), "w").write(
        "import os,sys\nok=os.path.exists('fixed')\nprint('INPUTS=1 FIXED=%d'%int(ok))\n")
    subprocess.run(["git", "init", "-q"], cwd=d, check=True)
    subprocess.run(["git", "add", "-A"], cwd=d, check=True)
    subprocess.run(["git", "-c", "user.email=t@t", "-c", "user.name=t",
                    "commit", "-qm", "one"], cwd=d, check=True)
    open(os.path.join(d, "fixed"), "w").write("1")
    subprocess.run(["git", "add", "-A"], cwd=d, check=True)
    subprocess.run(["git", "-c", "user.email=t@t", "-c", "user.name=t",
                    "commit", "-qm", "fix"], cwd=d, check=True)
    rc, out = run(d, "verify", "--id", "D1")
    assert rc == 0 and "CLOSED" in out, out
    r = read_ledger(d)[0]
    assert "before=FAIL" in r["evidence"] and "verified=1" in r["evidence"], r


# ---------------------------------------------------------------- ١٢: مدخلات صفر
@test
def t_zero_inputs_is_fail_not_pass(tree_ok):
    d = mk_tree([row(id="D1", probe=ZERO_INPUT_PROBE, expect="X==0")])
    rc, out = run(d, "verify", "--id", "D1")
    assert "EMPTY_INPUTS" in out, out
    assert read_ledger(d)[0]["status"] == "OPEN"


# ---------------------------------------------------------------- ٤ و١٣: N/A
@test
def t_na_without_reason_fails(tree_ok):
    d = mk_tree([row(id="D1", status="NA", na_reason="")])
    run(d, "cycle", "--now", NOW)
    assert read_ledger(d)[0]["status"] == "FAIL"
    assert any("FAIL_NA_NO_REASON" in e for e in events(d))


@test
def t_na_with_reason_survives_one_cycle_then_fails(tree_ok):
    d = mk_tree([row(id="D1", status="NA", na_reason="الأمر مش موجود في الشجرة")])
    run(d, "cycle", "--now", NOW)
    r = read_ledger(d)[0]
    assert r["status"] == "NA" and r["na_streak"] == "1", r
    run(d, "cycle", "--now", NOW)
    assert read_ledger(d)[0]["status"] == "FAIL"
    assert any("FAIL_NA_REPEAT" in e for e in events(d))


# ---------------------------------------------------------------- ٢ و٩: المهل
@test
def t_overdue_first_miss_reassigns_owner(tree_ok):
    d = mk_tree([row(id="D1", deadline=PAST, owner="A", probe=PASS_PROBE, expect="X==0")])
    run(d, "cycle", "--now", NOW)
    rows = read_ledger(d)
    assert rows[0]["status"] == "REASSIGNED", rows[0]
    new = [r for r in rows if r["id"] == "D1-r1"]
    assert new and new[0]["owner"] != "A" and new[0]["deadline"] > NOW, rows


@test
def t_overdue_second_miss_fails_no_third_extension(tree_ok):
    d = mk_tree([row(id="D1", deadline=PAST, owner="A", reassign="1",
                     probe=PASS_PROBE, expect="X==0")])
    run(d, "cycle", "--now", NOW)
    assert read_ledger(d)[0]["status"] == "FAIL"
    assert any("FAIL_OVERDUE_2" in e for e in events(d))


# ---------------------------------------------------------------- ٥ و١٠ و١٥: الرقم
@test
def t_rate_never_rises_without_new_evidence(tree_ok):
    st = {"cycle": 1, "history": [{"cycle": 1, "at": "2026-05-01T00:00:00+00:00",
                                   "rate": 50.0, "total": 2, "closed": 1, "verdict": "OK"}]}
    d = mk_tree([row(id="D1", status="CLOSED", probe=PASS_PROBE, expect="X==0",
                     evidence="verified=1;cycle=1", closed_cycle="1"),
                 row(id="D2", status="CLOSED", probe=PASS_PROBE, expect="X==0",
                     evidence="verified=1;cycle=1", closed_cycle="1")], state=st)
    rc, out = run(d, "cycle", "--now", NOW, "--json")
    assert "rate=50.00" in out, out
    assert any("RATE_INFLATION_BLOCKED" in e for e in events(d))


@test
def t_new_defect_drops_rate(tree_ok):
    d = mk_tree([row(id="D1", status="CLOSED", probe=PASS_PROBE, expect="X==0",
                     evidence="verified=1", closed_cycle="1")])
    rc, out = run(d, "cycle", "--now", NOW, "--json")
    assert "rate=100.00" in out, out
    rows = read_ledger(d)
    rows.append(row(id="D2", status="OPEN", probe=PASS_PROBE, expect="X==0"))
    with open(os.path.join(d, "tools/DEFECTS.tsv"), "w", encoding="utf-8") as f:
        f.write("\t".join(COLS) + "\n")
        for r in rows:
            f.write("\t".join(str(r.get(c, "")) for c in COLS) + "\n")
    rc, out = run(d, "cycle", "--now", NOW, "--json")
    assert "rate=50.00" in out, out


@test
def t_stuck_number_two_cycles_is_fail(tree_ok):
    d = mk_tree([row(id="D1", probe=PASS_PROBE, expect="X==0")])
    run(d, "cycle", "--now", NOW)
    rc, out = run(d, "cycle", "--now", NOW)
    assert "verdict=FAIL_STUCK_NUMBER" in out, out


@test
def t_three_stuck_cycles_escalate_to_mohamed(tree_ok):
    d = mk_tree([row(id="D1", probe=PASS_PROBE, expect="X==0")])
    run(d, "cycle", "--now", NOW)
    run(d, "cycle", "--now", NOW)
    rc, out = run(d, "cycle", "--now", NOW)
    assert "verdict=ESCALATE_MOHAMED" in out, out


# ---------------------------------------------------------------- ٦: بوابة الرجوع
@test
def t_regression_reopens_item_and_fails_gate(tree_ok):
    d = mk_tree([row(id="D1", probe="python3 probe.py", expect="FIXED==1",
                     probe2="python3 probe.py")])
    open(os.path.join(d, "probe.py"), "w").write(
        "import os\nprint('INPUTS=1 FIXED=%d'%int(os.path.exists('fixed')))\n")
    open(os.path.join(d, "fixed"), "w").write("1")
    assert run(d, "verify", "--id", "D1")[0] == 0
    os.remove(os.path.join(d, "fixed"))
    rc, out = run(d, "gate")
    assert rc == 1 and "GATE=FAIL" in out, out
    run(d, "cycle", "--now", NOW)
    assert read_ledger(d)[0]["status"] == "FAIL"
    assert any("REGRESSION" in e for e in events(d))


# ---------------------------------------------------------------- ٧ و١٤: التسليم
def five_probes(empty=0, dupes=0, failed=0, opened=3, registered=3, inputs=3):
    return [
        {"id": "build", "cmd": "python3 -c \"print('INPUTS=1 BUILD_EXIT=0 APK_BYTES=9')\"",
         "expect": "BUILD_EXIT==0; APK_BYTES>0", "min_inputs": 1},
        {"id": "screens_open", "cmd": "python3 -c \"print('INPUTS=%d SCREENS_OPENED=%d SCREENS_REGISTERED=%d SCREENS_NO_CONTENT=%d SCREENS_EMPTY=%d')\""
         % (inputs, opened, registered, empty, empty),
         "expect": "SCREENS_OPENED==SCREENS_REGISTERED; SCREENS_NO_CONTENT==0", "min_inputs": 1},
        {"id": "no_empty_screens", "cmd": "python3 -c \"print('INPUTS=%d SCREENS_EMPTY=%d')\"" % (inputs, empty),
         "expect": "SCREENS_EMPTY==0", "min_inputs": 1},
        {"id": "no_dupe_ids", "cmd": "python3 -c \"print('INPUTS=5 DUPES=%d')\"" % dupes,
         "expect": "DUPES==0", "min_inputs": 1},
        {"id": "main_tests_green", "cmd": "python3 -c \"print('INPUTS=40 TESTS_FAILED=%d')\"" % failed,
         "expect": "TESTS_FAILED==0", "min_inputs": 1},
        {"id": "no_open_na", "from_ledger": "no_open_na"},
        {"id": "no_overdue_fail", "from_ledger": "no_overdue_fail"},
    ]


@test
def t_delivery_yes_only_when_seven_yes(tree_ok):
    d = mk_tree([row(id="D1", status="CLOSED", probe=PASS_PROBE, expect="X==0",
                     evidence="verified=1", closed_cycle="1")], delivery=five_probes())
    rc, out = run(d, "deliver")
    assert rc == 0 and "DELIVER=YES yes=7/7" in out, out


@test
def t_delivery_no_on_one_empty_screen(tree_ok):
    d = mk_tree([], delivery=five_probes(empty=1))
    rc, out = run(d, "deliver")
    assert rc == 1 and "DELIVER=NO" in out and "yes=5/7" in out, out


@test
def t_delivery_no_on_duplicate_id(tree_ok):
    d = mk_tree([], delivery=five_probes(dupes=2))
    rc, out = run(d, "deliver")
    assert rc == 1 and "id=no_dupe_ids yes=NO" in out, out


@test
def t_delivery_no_on_failing_test(tree_ok):
    d = mk_tree([], delivery=five_probes(failed=1))
    rc, out = run(d, "deliver")
    assert rc == 1 and "id=main_tests_green yes=NO" in out, out


@test
def t_delivery_no_on_empty_inputs(tree_ok):
    conds = five_probes()
    conds[1]["cmd"] = "python3 -c \"print('INPUTS=0 SCREENS_OPENED=0 SCREENS_REGISTERED=0 SCREENS_NO_CONTENT=0 SCREENS_EMPTY=0')\""
    d = mk_tree([], delivery=conds)
    rc, out = run(d, "deliver")
    assert rc == 1 and "EMPTY_INPUTS" in out, out


@test
def t_delivery_no_with_open_na_or_overdue(tree_ok):
    d = mk_tree([row(id="D1", status="NA", na_reason="سبب", na_streak="0"),
                 row(id="D2", deadline=PAST, probe=PASS_PROBE, expect="X==0")],
                delivery=five_probes())
    rc, out = run(d, "deliver")
    assert rc == 1 and "id=no_open_na yes=NO" in out and "id=no_overdue_fail yes=NO" in out, out


# ---------------------------------------------------------------- سجل واحد
@test
def t_duplicate_ledger_id_is_fatal(tree_ok):
    d = mk_tree([row(id="D1", probe=PASS_PROBE, expect="X==0"),
                 row(id="D1", probe=PASS_PROBE, expect="X==0")])
    rc, out = run(d, "cycle", "--now", NOW)
    assert rc == 2 and any("LEDGER_DUP_ID" in e for e in events(d)), out


@test
def t_nothing_is_ever_deleted(tree_ok):
    d = mk_tree([row(id="D1", deadline=PAST, probe=PASS_PROBE, expect="X==0"),
                 row(id="D2", status="NA", na_reason="")])
    for _ in range(4):
        run(d, "cycle", "--now", NOW)
    ids = [r["id"] for r in read_ledger(d)]
    assert "D1" in ids and "D1-r1" in ids and "D2" in ids, ids
    assert len(events(d)) >= 2, events(d)
    hist = json.load(open(os.path.join(d, "tools/mutammim_state.json"), encoding="utf-8"))["history"]
    assert len(hist) == 4, hist


@test
def t_report_is_numbers_only(tree_ok):
    d = mk_tree([row(id="D1", probe=PASS_PROBE, expect="X==0")], delivery=five_probes())
    run(d, "cycle", "--now", NOW)
    rep = open(os.path.join(d, "tools/mutammim_report.md"), encoding="utf-8").read()
    for key in ("MUTAMMIM cycle=", "RATE ", "DELIVERY conditions=7", "COND id=", "COUNTS "):
        assert key in rep, key
    assert rep.count("\n") > 8


@test
def t_sync_todos_fills_queue_with_owner_and_deadline(tree_ok):
    d = mk_tree()
    js = os.path.join(d, "todos.json")
    json.dump({"todos": [{"id": "todo-1", "title": "بند مفتوح"}]}, open(js, "w"))
    rc, out = run(d, "sync-todos", "--from-json", js, "--default-owner", "A")
    assert "added=1" in out, out
    q = read_ledger(d, "QUEUE.tsv")
    assert q[0]["owner"] == "A" and q[0]["deadline"] and q[0]["status"] == "OPEN", q


@test
def t_cycle_interval_is_15_minutes_and_ci_runs_it(tree_ok):
    cfg = json.load(open(os.path.join(HERE, "mutammim.json"), encoding="utf-8"))
    assert cfg["cycle_interval_minutes"] == 15
    wf = os.path.join(HERE, "..", ".github/workflows/mutammim.yml")
    txt = open(wf, encoding="utf-8").read()
    import re
    entries = re.findall(r"(?m)^\s*- cron: '([0-9,]+) \* \* \* \*'\s*$", txt)
    assert len(entries) == 1 and "--tree . cycle" in txt, txt[:200]
    minutes = [int(m) for m in entries[0].split(",")]
    assert minutes == sorted(set(minutes)) and len(minutes) == 4
    assert all(0 < m < 60 for m in minutes), minutes
    assert [b - a for a, b in zip(minutes, minutes[1:] + [minutes[0]+60])] == [15]*4


# ---------------------------------------------------------------- ١٧: صفر وكيل خامل
@test
def t_owner_takes_next_item_in_same_cycle(tree_ok):
    d = mk_tree([row(id="D1", owner="A", probe=PASS_PROBE, expect="X==0"),
                 row(id="D2", owner="A", probe=PASS_PROBE, expect="X==0")])
    rc, out = run(d, "verify", "--id", "D1")
    assert "dispatch_next=1" in out, out
    rows = {r["id"]: r for r in read_ledger(d)}
    assert rows["D2"]["claimed"] != "", rows["D2"]
    assert any("DISPATCH" in e for e in events(d))


# ---------------------------------------------------------------- ١٨: العائق في نفس الدورة
@test
def t_blocker_escalates_same_cycle(tree_ok):
    d = mk_tree([row(id="D1", owner="A", probe=PASS_PROBE, expect="X==0"),
                 row(id="D2", owner="B", deps="D1", probe=PASS_PROBE, expect="X==0")])
    run(d, "cycle", "--now", NOW)
    rows = {r["id"]: r for r in read_ledger(d)}
    assert rows["D2"]["status"] == "BLOCKED", rows["D2"]
    rep = open(os.path.join(d, "tools/mutammim_report.md"), encoding="utf-8").read()
    assert "ESCALATE|D2|B|BLOCKED" in rep, rep[-800:]
    assert any("ESCALATE_BLOCKED" in e for e in events(d))


# ---------------------------------------------------------------- ١٩: التوازي
@test
def t_independent_items_run_in_parallel(tree_ok):
    rows = [row(id="D%d" % i, owner=o, probe=PASS_PROBE, expect="X==0")
            for i, o in enumerate(["A", "B", "C", "D"], 1)]
    rows.append(row(id="D9", owner="A", deps="D1", probe=PASS_PROBE, expect="X==0"))
    d = mk_tree(rows)
    run(d, "cycle", "--now", NOW)
    rep = open(os.path.join(d, "tools/mutammim_report.md"), encoding="utf-8").read()
    assert "DISPATCH assigned=4" in rep, rep[:600]
    assert "dependency_ordered=1" in rep, rep[:600]
    assert "active_owners=4" in rep, rep[:600]


# ---------------------------------------------------------------- ٢٠: مفيش انتظار
@test
def t_blocked_owner_works_another_item(tree_ok):
    d = mk_tree([row(id="D1", owner="B", probe=PASS_PROBE, expect="X==0"),
                 row(id="D2", owner="A", deps="D1", probe=PASS_PROBE, expect="X==0"),
                 row(id="D3", owner="A", probe=PASS_PROBE, expect="X==0")])
    run(d, "cycle", "--now", NOW)
    rows = {r["id"]: r for r in read_ledger(d)}
    assert rows["D2"]["status"] == "BLOCKED", rows["D2"]
    assert rows["D3"]["claimed"] != "", rows["D3"]


# ---------------------------------------------------------------- ٢٢: الوقت الضايع
@test
def t_waste_minutes_counted_with_reason(tree_ok):
    # مالكين من ملف الأدوار: واحد عليه شغل وواحد فاضي ⇒ الفاضي هو اللي بيتحسب وقت ضايع
    d = mk_tree([row(id="D1", owner="agent-A", probe=PASS_PROBE, expect="X==0")])
    with open(os.path.join(d, "tools/MUTAMMIM_OWNERS.tsv"), "w", encoding="utf-8") as f:
        f.write("role\tagent_id\tseen_at\nbuild\tagent-A\t2026-05-31T23:00:00+00:00\n"
                "content\tagent-B\t2026-05-31T23:00:00+00:00\n")
    run(d, "cycle", "--now", NOW)
    rep = open(os.path.join(d, "tools/mutammim_report.md"), encoding="utf-8").read()
    assert "WASTE minutes=" in rep and "reason=no_ready_item" in rep, rep[:900]


# ---------------------------------------------------------------- ٢١: النعومة شرط تسليم
def nine_probes(freeze=0, dead=0):
    conds = five_probes()
    conds.append({"id": "no_jank",
                  "cmd": "python3 -c \"print('INPUTS=120 JANK_FREEZE_MS=%d')\"" % freeze,
                  "expect": "JANK_FREEZE_MS==0", "min_inputs": 1})
    conds.append({"id": "no_dead_error",
                  "cmd": "python3 -c \"print('INPUTS=9 ERRORS_NO_NEXT_STEP=%d')\"" % dead,
                  "expect": "ERRORS_NO_NEXT_STEP==0", "min_inputs": 1})
    return conds


@test
def t_delivery_nine_yes_when_all_measured(tree_ok):
    d = mk_tree([], delivery=nine_probes())
    rc, out = run(d, "deliver")
    assert rc == 0 and "DELIVER=YES yes=9/9" in out, out


@test
def t_delivery_no_on_jank_or_dead_error(tree_ok):
    d = mk_tree([], delivery=nine_probes(freeze=250, dead=3))
    rc, out = run(d, "deliver")
    assert rc == 1 and "id=no_jank yes=NO" in out and "id=no_dead_error yes=NO" in out, out


# ---------------------------------------------------------------- ٢٨: سبب جذري
@test
def t_close_refused_without_root_cause(tree_ok):
    d = mk_tree([row(id="D1", probe=PASS_PROBE, expect="X==0", root_cause="")])
    rc, out = run(d, "verify", "--id", "D1")
    assert rc == 1 and "NO_ROOT_CAUSE" in out, out
    assert read_ledger(d)[0]["status"] == "OPEN"


@test
def t_closed_row_without_root_cause_is_rolled_back(tree_ok):
    d = mk_tree([row(id="D1", status="CLOSED", evidence="verified=1", closed_cycle="1",
                     root_cause="", probe=PASS_PROBE, expect="X==0")])
    run(d, "cycle", "--now", NOW)
    assert read_ledger(d)[0]["status"] == "FAIL"
    assert any("ROLLBACK_NO_ROOT_CAUSE" in e for e in events(d))


# ---------------------------------------------------------------- ٢٩: كاناري
@test
def t_close_refused_without_canary(tree_ok):
    d = mk_tree([row(id="D1", kind="test", probe=PASS_PROBE, expect="X==0",
                     before_ref="HEAD~1", canary="")])
    rc, out = run(d, "verify", "--id", "D1")
    assert "NO_CANARY" in out, out


@test
def t_canary_that_catches_nothing_is_refused(tree_ok):
    d = mk_tree([row(id="D1", kind="test", probe=PASS_PROBE, expect="X==0",
                     before_ref="HEAD~1",
                     canary="python3 -c \"print('CANARY_CAUGHT=0')\"")])
    rc, out = run(d, "verify", "--id", "D1")
    assert "CANARY_NOT_CAUGHT" in out, out


# ---------------------------------------------------------------- ٣١: تغيّر/اتكسر/اترجّع
@test
def t_report_records_changed_broke_reverted(tree_ok):
    d = mk_tree([row(id="D1", probe="python3 probe.py", expect="FIXED==1",
                     probe2="python3 probe.py")])
    open(os.path.join(d, "probe.py"), "w").write(
        "import os\nprint('INPUTS=1 FIXED=%d'%int(os.path.exists('fixed')))\n")
    open(os.path.join(d, "fixed"), "w").write("1")
    run(d, "verify", "--id", "D1")
    os.remove(os.path.join(d, "fixed"))
    run(d, "cycle", "--now", NOW)
    rep = open(os.path.join(d, "tools/mutammim_report.md"), encoding="utf-8").read()
    assert "CYCLE_DELTA changed=" in rep and "broke=1" in rep and "reverted=" in rep, rep[:700]


# ---------------------------------------------------------------- ٢٣ و٢٦ و٢٧: المحتوى
def fourteen_probes(texts_no_source=0, orphans=0, no_route=0, spell=0, decisions=0, dupes=0):
    conds = nine_probes()
    conds += [
        {"id": "text_sourced", "cmd": "python3 -c \"print('INPUTS=20 TEXTS_NO_SOURCE=%d')\"" % texts_no_source,
         "expect": "TEXTS_NO_SOURCE==0", "min_inputs": 1},
        {"id": "no_empty_sections", "cmd": "python3 -c \"print('INPUTS=20 BID_EMPTY_SECTIONS=0')\"",
         "expect": "BID_EMPTY_SECTIONS==0", "min_inputs": 1},
        {"id": "spelling_content", "cmd": "python3 -c \"print('INPUTS=900 SPELLING_ERRORS=%d')\"" % spell,
         "expect": "SPELLING_ERRORS==0", "min_inputs": 1},
        {"id": "no_orphans", "cmd": "python3 -c \"print('INPUTS=40 ORPHAN_FILES=%d SCREENS_NO_ROUTE=%d')\"" % (orphans, no_route),
         "expect": "ORPHAN_FILES==0; SCREENS_NO_ROUTE==0", "min_inputs": 1},
        {"id": "decisions_written", "cmd": "python3 -c \"print('INPUTS=6 DECISIONS_INCOMPLETE=%d')\"" % decisions,
         "expect": "DECISIONS_INCOMPLETE==0", "min_inputs": 1},
    ]
    return conds


@test
def t_delivery_fourteen_yes_when_all_measured(tree_ok):
    d = mk_tree([], delivery=fourteen_probes())
    rc, out = run(d, "deliver")
    assert rc == 0 and "DELIVER=YES yes=14/14" in out, out


@test
def t_delivery_no_on_unsourced_text_or_orphans(tree_ok):
    d = mk_tree([], delivery=fourteen_probes(texts_no_source=5, orphans=2, no_route=1))
    rc, out = run(d, "deliver")
    assert rc == 1 and "id=text_sourced yes=NO" in out and "id=no_orphans yes=NO" in out, out


@test
def t_delivery_no_on_spelling_or_undocumented_decision(tree_ok):
    d = mk_tree([], delivery=fourteen_probes(spell=7, decisions=1))
    rc, out = run(d, "deliver")
    assert rc == 1 and "id=spelling_content yes=NO" in out and "id=decisions_written yes=NO" in out, out


# ---------------------------------------------------------------- ٣٢: كل خاصية ببوابة
@test
def t_property_without_gate_is_named_missing(tree_ok):
    d = mk_tree()
    with open(os.path.join(d, "tools/PROPERTIES.tsv"), "w", encoding="utf-8") as f:
        f.write("id\tproperty\tgate\tcanary\n")
        f.write("P1\tخاصية بلا بوابة\t\t\n")
        f.write("P2\tخاصية ببوابة موجودة\tt_close_ok_with_measured_number\tt_close_ok_with_measured_number\n")
        f.write("P3\tبوابة بلا كاناري\tt_close_ok_with_measured_number\t\n")
    rc, out = run(d, "props")
    assert rc == 1 and "PROP_MISSING id=P1" in out, out
    assert "PROP_UNMEASURED id=P3" in out, out


# ---------------------------------------------------------------- ٣٤: سلطة الإيقاف
@test
def t_stop_flag_raised_when_delivery_fails(tree_ok):
    d = mk_tree([], delivery=fourteen_probes(orphans=3))
    rc, out = run(d, "deliver")
    assert rc == 1
    flag = os.path.join(d, "tools/mutammim_stop.flag")
    assert os.path.exists(flag), "لازم علم إيقاف"
    rc2, out2 = run(d, "can-push")
    assert rc2 == 1 and "PUSH=STOP" in out2, out2


@test
def t_stop_flag_cleared_when_all_conditions_yes(tree_ok):
    d = mk_tree([], delivery=fourteen_probes())
    assert run(d, "deliver")[0] == 0
    assert not os.path.exists(os.path.join(d, "tools/mutammim_stop.flag"))
    rc, out = run(d, "can-push")
    assert rc == 0 and "PUSH=ALLOW" in out, out


@test
def t_delivery_rejects_success_metrics_from_failed_probe(tree_ok):
    cmd = 'python3 -c "print(\'INPUTS=1 X=0\'); raise SystemExit(2)"'
    d = mk_tree(delivery=[{"id": "failed_probe", "cmd": cmd, "expect": "X==0"}])
    rc, out = run(d, "deliver")
    assert rc == 1 and "code=PROBE_ERROR" in out and "exit=2" in out, out
    assert "DELIVER=NO" in out, out


@test
def t_stop_flag_cannot_be_bypassed_by_open_alert(tree_ok):
    d = mk_tree(delivery=fourteen_probes())
    with open(os.path.join(d, "tools/ALERTS.tsv"), "w", encoding="utf-8") as f:
        f.write("id\tstate\nA-001\tOPEN\nA-002\tINCOMPLETE\n")
    assert run(d, "deliver")[0] == 0
    rc, out = run(d, "can-push")
    assert rc == 1 and "PUSH=STOP OPEN_ALERTS=2 ids=A-001,A-002" in out, out


@test
def t_measurement_workflow_never_compiles_apk(tree_ok):
    d = mk_tree()
    marker = os.path.join(d, "invoked-build")
    with open(os.path.join(d, "gradlew"), "w", encoding="utf-8") as f:
        f.write("touch invoked-build\n")
    p = subprocess.run([sys.executable, os.path.join(HERE, "mutammim_probes.py"),
                        "build", "--tree", d], cwd=d, capture_output=True, text=True,
                       env=dict(os.environ, GITHUB_ACTIONS="true"))
    assert p.returncode == 0 and "INPUTS=0" in p.stdout, p.stdout + p.stderr
    assert "APK_BUILD_NOT_AUTHORIZED" in p.stdout and not os.path.exists(marker), p.stdout


@test
def t_packed_bid_probe_measures_real_rows_and_checks_coverage(tree_ok):
    import lzma
    from pathlib import Path
    import mutammim_probes as probes
    from contextlib import redirect_stdout
    from io import StringIO

    root = Path(mk_tree())
    cfg = {"probes": {"bid": {"packed_dir": "vol", "book_key": "bidayan"}}}
    path = root / "vol"
    path.mkdir()
    (path / "bidayan_idx.lzma").write_bytes(lzma.compress(
        b'DB.oiIdx["bidayan"]=[{"id":1,"secs":["heading","section"]}];'))
    volume = path / "bidayan01.lzma"
    volume.write_bytes(lzma.compress(b'DB.oi["bidayan1"]=[["heading",""],["section","body"]];'))
    out = StringIO()
    with redirect_stdout(out):
        assert probes.p_bid(str(root), cfg) == 0
    assert "BID_EMPTY_SECTIONS=1" in out.getvalue() and "BID_SECTIONS=2" in out.getvalue()
    volume.unlink()
    out = StringIO()
    with redirect_stdout(out):
        assert probes.p_bid(str(root), cfg) == 1
    assert "INPUTS=0" in out.getvalue(), out.getvalue()


@test
def t_drawable_reservations_preserve_real_orphans(tree_ok):
    from pathlib import Path
    from gate_drawable_refs import audit
    root = Path(mk_tree())
    drawable = root / "app/src/main/res/drawable"
    drawable.mkdir(parents=True)
    (drawable / "reserved.xml").write_text('<shape/>', encoding="utf-8")
    (drawable / "orphan.xml").write_text('<shape/>', encoding="utf-8")
    path = root / "tools/DRAWABLE_RESERVED.txt"
    path.write_text("reserved\tKnown screen\t2099-12-31\tdesign\n", encoding="utf-8")
    data = audit(str(root))
    assert data["reserved"] == ["reserved"] and data["orphans"] == ["orphan"], data
    path.write_text("reserved\tKnown screen\t2000-12-31\tdesign\n", encoding="utf-8")
    data = audit(str(root))
    assert data["invalid"] and set(data["orphans"]) == {"orphan", "reserved"}, data


# ---------------------------------------------------------------- ٣٣: الدايمون
@test
def t_stale_daemon_escalates(tree_ok):
    d = mk_tree([row(id="D1", probe=PASS_PROBE, expect="X==0")])
    hb = os.path.join(d, "tools/mutammim_heartbeat.txt")
    open(hb, "w").write("2020-01-01T00:00:00+00:00")
    run(d, "cycle", "--now", NOW)
    rep = open(os.path.join(d, "tools/mutammim_report.md"), encoding="utf-8").read()
    assert "DAEMON_STALE" in rep or any("DAEMON_STALE" in e for e in events(d)), rep[:400]


# ---------------------------------------------------------------- ٣٥: تقرير واحد ٨ الصبح
@test
def t_daily_report_has_three_numbers_only(tree_ok):
    d = mk_tree([row(id="D1", owner="A", probe=PASS_PROBE, expect="X==0")])
    run(d, "cycle", "--now", NOW)
    rc, out = run(d, "daily")
    assert rc == 0 and "DAILY" in out, out
    txt = open(os.path.join(d, "tools/mutammim_daily.md"), encoding="utf-8").read()
    assert "RATE " in txt and "WASTE " in txt and "OPEN_BY_OWNER" in txt, txt[:400]


# ---------------------------------------------------------------- ٣٧: القياس مرتين
@test
def t_close_refused_without_second_measure(tree_ok):
    d = mk_tree([row(id="D1", probe=PASS_PROBE, expect="X==0", probe2="")])
    rc, out = run(d, "verify", "--id", "D1")
    assert "NO_SECOND_MEASURE" in out, out


@test
def t_close_refused_on_measure_mismatch(tree_ok):
    d = mk_tree([row(id="D1", probe=PASS_PROBE, expect="X==0",
                     probe2="python3 -c \"print('INPUTS=1 X=7')\"")])
    rc, out = run(d, "verify", "--id", "D1")
    assert "MEASURE_MISMATCH" in out, out
    assert read_ledger(d)[0]["status"] == "OPEN"


# ---------------------------------------------------------------- ٣٨: مراجع تاني
@test
def t_close_refused_without_independent_review(tree_ok):
    d = mk_tree([row(id="D1", owner="A", reviewer="A", probe=PASS_PROBE, expect="X==0")])
    rc, out = run(d, "verify", "--id", "D1")
    assert "REVIEW_NOT_INDEPENDENT" in out, out
    d2 = mk_tree([row(id="D2", reviewer="", probe=PASS_PROBE, expect="X==0")])
    rc2, out2 = run(d2, "verify", "--id", "D2")
    assert "NO_INDEPENDENT_REVIEW" in out2, out2


# ---------------------------------------------------------------- ٣٩ و٤٠: التوازي
@test
def t_report_has_parallel_and_serialization_numbers(tree_ok):
    d = mk_tree([row(id="D1", owner="A", probe=PASS_PROBE, expect="X==0"),
                 row(id="D2", owner="B", probe=PASS_PROBE, expect="X==0")])
    run(d, "cycle", "--now", NOW)
    rep = open(os.path.join(d, "tools/mutammim_report.md"), encoding="utf-8").read()
    assert "PARALLEL agents=" in rep and "serial_forced=" in rep and "waiting_on_agent=" in rep, rep[:800]


# ---------------------------------------------------------------- ٤١: الجهد مقابل الناتج
@test
def t_zero_output_two_cycles_requires_method_change(tree_ok):
    d = mk_tree([row(id="D1", probe=PASS_PROBE, expect="X==0")])
    run(d, "cycle", "--now", NOW)
    rc, out = run(d, "cycle", "--now", NOW)
    assert "FAIL_NO_OUTPUT" in out, out
    assert any("METHOD_CHANGE_REQUIRED" in e for e in events(d))
    rep = open(os.path.join(d, "tools/mutammim_report.md"), encoding="utf-8").read()
    assert "EFFORT probes=" in rep and "OUTPUT closed=" in rep, rep[:800]


# ---------------------------------------------------------------- ٤٢: تأجيل مرتين بنفس السبب
@test
def t_defer_twice_same_reason_escalates(tree_ok):
    d = mk_tree([row(id="D1", status="NA", na_reason="مستني مصدر من محمد", na_streak="0")])
    run(d, "cycle", "--now", NOW)
    run(d, "cycle", "--now", NOW)
    assert any("ESCALATE_DEFER_TWICE" in e for e in events(d)), events(d)


# ---------------------------------------------------------------- ٤٢ خاصية مقفولة
@test
def t_properties_are_frozen_at_42(tree_ok):
    d = mk_tree()
    with open(os.path.join(d, "tools/PROPERTIES.tsv"), "w", encoding="utf-8") as f:
        f.write("id\tproperty\tgate\tcanary\n")
        for i in range(1, 43):
            f.write("P%d\tخاصية %d\tt_close_ok_with_measured_number\tt_close_ok_with_measured_number\n" % (i, i))
        f.write("P43\tخاصية زيادة\tt_close_ok_with_measured_number\tt_close_ok_with_measured_number\n")
    rc, out = run(d, "props")
    assert rc == 1 and "PROPS_DRIFT" in out, out


# ---------------------------------------------------------------- ٤٣-٤٨: الإنذارات
def read_alerts(tree):
    p = os.path.join(tree, "tools/ALERTS.tsv")
    if not os.path.exists(p):
        return []
    lines = [l for l in open(p, encoding="utf-8").read().splitlines() if l.strip()]
    head = lines[0].split("\t")
    return [dict(zip(head, l.split("\t"))) for l in lines[1:]]


@test
def t_gate_red_alert_has_name_and_number(tree_ok):
    d = mk_tree([], delivery=fourteen_probes(orphans=2))
    run(d, "deliver")
    al = read_alerts(d)
    hit = [a for a in al if a["kind"] == "GATE_RED" and "no_orphans" in a["where"]]
    assert hit, al
    assert "ORPHAN_FILES=2" in hit[0]["what"], hit[0]
    assert hit[0]["next_step"], hit[0]


@test
def t_agent_stopped_raises_alert(tree_ok):
    """P45: «وكيل وقف» حدث عملية — الدور اللي وكيله اتغيّر أو اختفى من ملف الأدوار."""
    d = mk_tree([row(id="D1", owner="build", probe=PASS_PROBE, expect="X==0",
                     deadline="2026-06-02T00:00:00+00:00")])
    with open(os.path.join(d, "tools/MUTAMMIM_OWNERS.tsv"), "w", encoding="utf-8") as f:
        f.write("role\tagent_id\tseen_at\nbuild\tagent-AAA\t2026-05-31T23:00:00+00:00\n")
    run(d, "cycle", "--now", NOW)
    assert not [a for a in read_alerts(d) if a["kind"] == "AGENT_STOPPED"], read_alerts(d)
    with open(os.path.join(d, "tools/MUTAMMIM_OWNERS.tsv"), "w", encoding="utf-8") as f:
        f.write("role\tagent_id\tseen_at\nbuild\tagent-BBB\t2026-06-01T00:00:00+00:00\n")
    run(d, "cycle", "--now", "2026-06-01T00:15:00+00:00")
    al = [a for a in read_alerts(d) if a["kind"] == "AGENT_STOPPED"]
    assert al, read_alerts(d)
    assert "role=build" in al[0]["what"] and "agent-AAA" in al[0]["what"], al[0]


@test
def t_rollback_raises_rollback_alert_not_agent_stopped(tree_ok):
    """بند رجع = حدث دليل، مش وكيل وقف. النوع لازم يبقى السبب نفسه."""
    d = mk_tree([row(id="D1", status="CLOSED", evidence="تم", closed_cycle="1",
                     owner="A", deadline="2026-06-02T00:00:00+00:00")])
    run(d, "cycle", "--now", NOW)
    al = read_alerts(d)
    assert any(a["kind"] == "ROLLBACK_NO_EVIDENCE" for a in al), al
    assert not [a for a in al if a["kind"] == "AGENT_STOPPED"], al


@test
def t_silence_30min_raises_alert(tree_ok):
    st = {"cycle": 1, "history": [{"cycle": 1, "at": "2026-05-31T20:00:00+00:00",
                                   "rate": 0.0, "total": 1, "closed": 0, "verdict": "OK"}]}
    d = mk_tree([row(id="D1", probe=PASS_PROBE, expect="X==0")], state=st)
    run(d, "cycle", "--now", NOW)
    al = read_alerts(d)
    assert any(a["kind"] == "SILENCE" for a in al), al


@test
def t_alert_without_next_step_is_incomplete(tree_ok):
    d = mk_tree()
    with open(os.path.join(d, "tools/ALERTS.tsv"), "w", encoding="utf-8") as f:
        f.write("id\tts\tcycle\tkind\twhat\twhere\towner\tnext_step\tstate\tproof\n")
        f.write("A-001\t-\t1\tGATE_RED\tx\ty\tmain\t\tINCOMPLETE\t\n")
    rc, out = run(d, "alerts")
    assert rc == 1 and "incomplete=1" in out, out


@test
def t_alert_close_requires_measured_proof(tree_ok):
    d = mk_tree()
    with open(os.path.join(d, "tools/ALERTS.tsv"), "w", encoding="utf-8") as f:
        f.write("id\tts\tcycle\tkind\twhat\twhere\towner\tnext_step\tstate\tproof\n")
        f.write("A-001\t-\t1\tGATE_RED\tx\ty\tmain\tخطوة\tOPEN\t\n")
    assert run(d, "alert-close", "--id", "A-001", "--proof", "تم يا باشا", "--reason", "x")[0] == 1
    assert run(d, "alert-close", "--id", "A-001", "--proof", "G177_FAILS=0 verified")[0] == 1
    assert run(d, "alert-close", "--id", "A-001", "--proof", "G177_FAILS=0 verified",
               "--reason", "اتصلح")[0] == 0
    assert read_alerts(d)[0]["state"] == "HANDLED"


@test
def t_alerts_outbox_has_four_fields(tree_ok):
    d = mk_tree([], delivery=fourteen_probes(orphans=1))
    run(d, "deliver")
    out = open(os.path.join(d, "tools/mutammim_alerts_outbox.md"), encoding="utf-8").read()
    for key in ("what=", "where=", "owner=", "next="):
        assert key in out, key


@test
def t_rollback_alert_has_reason_and_real_owner(tree_ok):
    d = mk_tree([row(id="D1", status="CLOSED", evidence="تم", closed_cycle="1", owner="A")])
    run(d, "cycle", "--now", NOW)
    al = read_alerts(d)
    stop = [a for a in al if (a["kind"] or "").startswith("ROLLBACK_")]
    assert stop, al
    assert stop[0]["reason"] and stop[0]["reason"] != "غير مسبب بعد", stop[0]
    assert stop[0]["owner"] not in ("", "main", "-"), stop[0]
    assert stop[0]["next_step"], stop[0]


# ---------------------------------------------------------------- G169: صفر بلوك بيبلع الفشل
@test
def t_workflows_never_swallow_exit_codes(tree_ok):
    d = mk_tree()
    os.makedirs(os.path.join(d, ".github/workflows"), exist_ok=True)
    here = os.path.dirname(os.path.abspath(__file__))
    for rel in (".github/workflows/mutammim.yml", ".github/workflows/mutammim-daily.yml",
                "tools/mutammim_daemon.sh"):
        src = os.path.join(here, "..", rel)
        if os.path.exists(src):
            shutil.copy(src, os.path.join(d, rel))
    rc, out = run(d, "lint")
    assert rc == 0 and "violations=0" in out, out


@test
def t_lint_catches_a_swallowed_failure(tree_ok):
    d = mk_tree()
    os.makedirs(os.path.join(d, ".github/workflows"), exist_ok=True)
    with open(os.path.join(d, ".github/workflows/mutammim.yml"), "w", encoding="utf-8") as f:
        f.write("steps:\n  - run: python3 tools/x.py || true\n")
    rc, out = run(d, "lint")
    assert rc == 1 and "LINT_FAIL" in out and "|| true" in out, out


# ---------------------------------------------------------------- تثبيت بلا فقدان أعمدة (G54/G55)
@test
def t_installer_keeps_existing_decision_columns(tree_ok):
    d = mk_tree()
    with open(os.path.join(d, "tools/DECISIONS.tsv"), "w", encoding="utf-8") as f:
        f.write("key\tname\tstatus\treason\trejected\tevidence\n")
        f.write("K-1\tقرار قديم\tAPPROVED\tسبب\tبديل\tcommit=abc\n")
    here = os.path.dirname(os.path.abspath(__file__))
    p = subprocess.run([sys.executable, os.path.join(here, "mutammim_install.py"), d],
                       capture_output=True, text=True)
    assert p.returncode == 0, p.stdout + p.stderr
    head = open(os.path.join(d, "tools/DECISIONS.tsv"), encoding="utf-8").read().splitlines()[0].split("\t")
    assert "key" in head and "name" in head and "status" in head and "evidence" in head, head
    first = open(os.path.join(d, "tools/DECISIONS.tsv"), encoding="utf-8").read().splitlines()[1].split("\t")
    assert first[head.index("key")] == "K-1", first


def main():
    ok = bad = 0
    failures = []
    for fn in TESTS:
        tmp = tempfile.mkdtemp(prefix="mutammim-root-")
        try:
            fn(tmp)
            ok += 1
            print("PASS %s" % fn.__name__)
        except AssertionError as exc:
            bad += 1
            failures.append((fn.__name__, str(exc)[:400]))
            print("FAIL %s :: %s" % (fn.__name__, str(exc)[:400]))
        finally:
            shutil.rmtree(tmp, ignore_errors=True)
    print("MUTAMMIM_TESTS %d/%d · فشل %d" % (ok, ok + bad, bad))
    return 0 if bad == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
