#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تراجع الخواص بند بند: اتبنت فين (ملف:سطر) · البوابة · الكاناري."""
import os, re, subprocess, sys

HERE = os.path.dirname(os.path.abspath(__file__))
TREE = os.path.dirname(HERE)

ANCHORS = {
 "P01": (".github/workflows/mutammim.yml", "*/15 * * * *"),
 "P02": ("tools/mutammim.py", "FAIL_OVERDUE_2"),
 "P03": ("tools/mutammim.py", "def measure("),
 "P04": ("tools/mutammim.py", "FAIL_NA_NO_REASON"),
 "P05": ("tools/mutammim.py", "RATE_INFLATION_BLOCKED"),
 "P06": ("tools/mutammim.py", "REGRESSION"),
 "P07": ("tools/mutammim.py", "def delivery_gate("),
 "P08": ("tools/mutammim.py", "def write_report("),
 "P09": ("tools/mutammim.py", "FAIL_OVERDUE_2"),
 "P10": ("tools/mutammim.py", "FAIL_STUCK_NUMBER"),
 "P11": ("tools/mutammim.py", "ROLLBACK_NO_EVIDENCE"),
 "P12": ("tools/mutammim.py", "def empty_inputs("),
 "P13": ("tools/mutammim.py", "FAIL_NA_REPEAT"),
 "P14": ("tools/mutammim.py", '"deliver": "YES"'),
 "P15": ("tools/mutammim.py", "ESCALATE_MOHAMED"),
 "P16": ("tools/mutammim.py", "def machine_line("),
 "P17": ("tools/mutammim.py", "def dispatch("),
 "P18": ("tools/mutammim.py", "ESCALATE_BLOCKED"),
 "P19": ("tools/mutammim.py", '"independent_ready"'),
 "P20": ("tools/mutammim.py", 'reason = "blocked_item"'),
 "P21": ("tools/mutammim_probes.py", "JANK_FREEZE_MS"),
 "P22": ("tools/mutammim.py", '"wasted_minutes"'),
 "P23": ("tools/mutammim_probes.py", "def p_provenance("),
 "P24": ("tools/mutammim_probes.py", "BID_EMPTY_SECTIONS"),
 "P25": ("tools/mutammim_probes.py", "def p_spelling("),
 "P26": ("tools/mutammim_probes.py", "def p_orphans("),
 "P27": ("tools/mutammim_probes.py", "def p_dupes("),
 "P28": ("tools/mutammim.py", "NO_ROOT_CAUSE"),
 "P29": ("tools/mutammim.py", "CANARY_NOT_CAUGHT"),
 "P30": ("tools/mutammim_probes.py", "def p_decisions("),
 "P31": ("tools/mutammim.py", "CYCLE_DELTA"),
 "P32": ("tools/mutammim.py", "def cmd_props("),
 "P33": ("tools/mutammim.py", "DAEMON_STALE"),
 "P34": ("tools/mutammim.py", "def cmd_can_push("),
 "P35": ("tools/mutammim.py", "def cmd_daily("),
 "P36": ("tools/mutammim.py", "PROPS_DRIFT"),
 "P37": ("tools/mutammim.py", "MEASURE_MISMATCH"),
 "P38": ("tools/mutammim.py", "REVIEW_NOT_INDEPENDENT"),
 "P39": ("tools/mutammim.py", '"active_owners"'),
 "P40": ("tools/mutammim.py", '"serial_forced"'),
 "P41": ("tools/mutammim.py", "METHOD_CHANGE_REQUIRED"),
 "P42": ("tools/mutammim.py", "ESCALATE_DEFER_TWICE"),
 "P43": ("tools/mutammim.py", "def raise_alert("),
 "P44": ("tools/mutammim.py", "GATE_RED"),
 "P45": ("tools/mutammim.py", "AGENT_STOPPED"),
 "P46": ("tools/mutammim.py", "SILENCE"),
 "P47": ("tools/mutammim.py", "INCOMPLETE"),
 "P48": ("tools/mutammim.py", "def cmd_alert_close("),
}


def find(rel, needle):
    path = os.path.join(TREE, rel)
    if not os.path.exists(path):
        return None
    for i, line in enumerate(open(path, encoding="utf-8", errors="ignore"), 1):
        if needle in line:
            return "%s:%d" % (rel, i)
    return None


def main():
    props = []
    reg = os.path.join(HERE, "PROPERTIES.tsv")
    for line in open(reg, encoding="utf-8").read().splitlines()[1:]:
        if line.strip():
            parts = line.split("\t") + ["", "", ""]
            props.append(parts[:4])
    p = subprocess.run([sys.executable, os.path.join(HERE, "test_mutammim.py")],
                       capture_output=True, text=True, timeout=1800)
    passed = set(re.findall(r"^PASS (\w+)", p.stdout, re.M))
    out = ["# تراجع الخواص بند بند", "",
           "PROPS total=%d gates_pass=%d tests_run=%d" % (len(props), len(passed), len(passed)), "",
           "id|الخاصية|اتبنت فين|البوابة|البوابة بتعدي|الكاناري بيمسك"]
    built = gated = canary = 0
    for pid, txt, gate, can in props:
        loc = None
        if pid in ANCHORS:
            loc = find(*ANCHORS[pid])
        g_ok = gate in passed
        c_ok = can in passed
        if loc:
            built += 1
        if loc and g_ok:
            gated += 1
        if loc and g_ok and c_ok:
            canary += 1
        out.append("%s|%s|%s|%s|%s|%s" % (
            pid, txt, loc or "مش مبني", gate or "-",
            "PASS" if g_ok else "FAIL", "PASS" if c_ok else "FAIL"))
    out.append("")
    out.append("TOTAL properties=%d built=%d gated=%d canary_caught=%d" % (
        len(props), built, gated, canary))
    path = os.path.join(HERE, "MUTAMMIM_AUDIT.md")
    open(path, "w", encoding="utf-8").write("\n".join(out) + "\n")
    print("\n".join(out[-1:]))
    print("AUDIT wrote=%s" % path)
    return 0 if built == len(props) and gated == len(props) else 1


if __name__ == "__main__":
    sys.exit(main())
