#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""المتمم (Mutammim) — محرك إنجاز مقيس.

سجل واحد، مالك ومهلة لكل بند، إقفال بدليل مقيس فقط، صفر حذف، تقرير أرقام.

الأوامر:
  cycle    دورة كاملة: مسح + مهل + N/A + تراجع + بوابة رجوع + شروط التسليم + الرقم + تقرير
  verify   إقفال بند واحد بدليل مقيس (يرفض بدون دليل)
  gate     بوابة منع الرجوع: يعيد تشغيل دليل كل بند مقفول
  deliver  شروط التسليم السبعة فقط
  status   ملخص رقمي
  sync-todos  ضم قائمة مهام مفتوحة إلى الطابور
"""
import argparse
import datetime
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile

COLS = ["id", "kind", "title", "owner", "deadline", "status", "severity", "probe",
        "expect", "before_ref", "evidence", "na_reason", "na_streak", "reassign",
        "opened_cycle", "closed_cycle", "source", "deps", "claimed", "blocked_since",
        "root_cause", "canary", "probe2", "reviewer", "na_prev_reason",
        "deadline_set_from"]

OPEN_STATES = ("OPEN", "FAIL", "HOLD", "NEEDS_DECISION", "BLOCKED")
DONE_STATES = ("CLOSED",)


# ---------------------------------------------------------------- utilities
def _overdue_minutes(rows, now):
    """مجموع (الآن − المهلة) بالدقايق للبنود اللي عدّت مهلتها — وحدة: minutes."""
    tot = 0
    for r in rows:
        if (r.get("status") or "").strip().upper() in ("CLOSED", "REASSIGNED", "SUPERSEDED"):
            continue
        dl = parse_dt(r.get("deadline") or "")
        if dl and now > dl:
            tot += int((now - dl).total_seconds() // 60)
    return tot


def now_local():
    return datetime.datetime.now().astimezone().replace(microsecond=0)


def iso(dt):
    return dt.replace(microsecond=0).isoformat()


def parse_dt(s):
    if not s:
        return None
    try:
        return datetime.datetime.fromisoformat(s)
    except ValueError:
        return None


def tree_sha(tree):
    try:
        out = subprocess.run(["git", "-C", tree, "rev-parse", "--short=8", "HEAD"],
                             capture_output=True, text=True, timeout=60)
        return out.stdout.strip() if out.returncode == 0 else "nogit"
    except Exception:
        return "nogit"


def read_tsv(path):
    if not os.path.exists(path):
        return []
    lines = [l for l in open(path, encoding="utf-8").read().splitlines() if l.strip()]
    if not lines:
        return []
    head = lines[0].split("\t")
    return [dict(zip(head, l.split("\t"))) for l in lines[1:]]


def load_json(path, default=None):
    if not os.path.exists(path):
        return default
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def save_json(path, obj):
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, indent=1, sort_keys=True)
    os.replace(tmp, path)


class Ledger:
    """ملف TSV لا يُحذف منه صف. التعديل = تحديث حالة، والإضافة = صف جديد."""

    def __init__(self, path):
        self.path = path
        self.rows = []
        if os.path.exists(path):
            with open(path, encoding="utf-8") as f:
                lines = [l for l in f.read().splitlines() if l.strip()]
            if lines:
                head = lines[0].split("\t")
                idx = {c: i for i, c in enumerate(head)}
                for line in lines[1:]:
                    parts = line.split("\t")
                    row = {c: "" for c in COLS}
                    for c, i in idx.items():
                        if c in row and i < len(parts):
                            row[c] = parts[i]
                    self.rows.append(row)

    def save(self):
        os.makedirs(os.path.dirname(self.path) or ".", exist_ok=True)
        with open(self.path, "w", encoding="utf-8") as f:
            f.write("\t".join(COLS) + "\n")
            for r in self.rows:
                f.write("\t".join(str(r.get(c, "")).replace("\t", " ") for c in COLS) + "\n")

    def get(self, rid):
        for r in self.rows:
            if r["id"] == rid:
                return r
        return None

    def append(self, row):
        full = {c: "" for c in COLS}
        full.update({k: str(v) for k, v in row.items() if k in full})
        self.rows.append(full)
        return full

    def dup_ids(self):
        seen, dups = set(), []
        for r in self.rows:
            if r["id"] in seen:
                dups.append(r["id"])
            seen.add(r["id"])
        return sorted(set(dups))


# ---------------------------------------------------------------- probes
METRIC_RE = re.compile(r"([A-Z][A-Z0-9_]{0,40})=([^\s]+)")


EFFORT = {"probes": 0}


def run_probe(cmd, cwd, timeout=900):
    """يشغّل مسبارًا ويعيد (rc, stdout+stderr, metrics)."""
    try:
        p = subprocess.run(cmd, shell=True, cwd=cwd, capture_output=True,
                           text=True, timeout=timeout)
        out = (p.stdout or "") + (p.stderr or "")
        rc = p.returncode
    except subprocess.TimeoutExpired:
        out, rc = "PROBE_TIMEOUT", 124
    except Exception as exc:  # pragma: no cover
        out, rc = "PROBE_ERROR:%s" % exc.__class__.__name__, 125
    EFFORT["probes"] += 1
    metrics = {}
    for k, v in METRIC_RE.findall(out):
        try:
            metrics[k] = float(v)
        except ValueError:
            metrics[k] = v
    metrics["exit"] = rc
    return rc, out, metrics


OP_RE = re.compile(r"^\s*([A-Za-z_][A-Za-z0-9_]*)\s*(==|>=|<=|!=|>|<)\s*(-?\d+(?:\.\d+)?|[A-Za-z_][A-Za-z0-9_]*)\s*$")


def eval_expect(expr, metrics):
    """expr: 'A==B; C>=3'. يعيد (ok, [تفاصيل])."""
    details, ok = [], True
    for part in re.split(r"[;,]", expr or ""):
        if not part.strip():
            continue
        m = OP_RE.match(part)
        if not m:
            return False, ["BAD_EXPECT:%s" % part.strip()]
        left, op, right = m.group(1), m.group(2), m.group(3)
        if left not in metrics:
            return False, ["MISSING_METRIC:%s" % left]
        lv = metrics[left]
        if re.match(r"^-?\d", right):
            rv = float(right)
        else:
            if right not in metrics:
                return False, ["MISSING_METRIC:%s" % right]
            rv = metrics[right]
        if not isinstance(lv, (int, float)):
            return False, ["NON_NUMERIC:%s=%s" % (left, lv)]
        good = {"==": lv == rv, "!=": lv != rv, ">=": lv >= rv,
                "<=": lv <= rv, ">": lv > rv, "<": lv < rv}[op]
        details.append("%s=%s %s%s %s" % (left, lv, op, right, "OK" if good else "NO"))
        ok = ok and good
    return ok, details


def empty_inputs(metrics):
    """شرط ١٢: مسبار على صفر مدخلات = FAIL، مش PASS."""
    if "INPUTS" in metrics and isinstance(metrics["INPUTS"], (int, float)) and metrics["INPUTS"] == 0:
        return True
    return False


# ---------------------------------------------------------------- evidence
def worktree_at(tree, ref):
    """شجرة مؤقتة عند المرجع السابق لقياس «يفشل قبل»."""
    if not ref:
        return None
    tmp = tempfile.mkdtemp(prefix="mutammim-before-")
    dst = os.path.join(tmp, "wt")
    p = subprocess.run(["git", "-C", tree, "worktree", "add", "--detach", dst, ref],
                       capture_output=True, text=True)
    if p.returncode != 0:
        shutil.rmtree(tmp, ignore_errors=True)
        return None
    return dst


def drop_worktree(tree, dst):
    if not dst:
        return
    subprocess.run(["git", "-C", tree, "worktree", "remove", "--force", dst],
                   capture_output=True, text=True)
    shutil.rmtree(os.path.dirname(dst), ignore_errors=True)


def measure(row, cfg, tree, timeout=None):
    """يقيس بندًا. يعيد dict: ok, code, metrics, detail, evidence."""
    timeout = timeout or cfg.get("probe_timeout_seconds", 900)
    probe = (row.get("probe") or "").strip()
    if not probe:
        return {"ok": False, "code": "NO_PROBE", "metrics": {}, "detail": "لا مسبار = لا دليل"}
    # 2026-12-14: سطر قبل كل مسبار. الدورة على integ10 علّقت ١٥+ دقيقة في CI واللوج كان فاضي
    # (tee + buffer) فمحدش عرف مين علّق. السقف بقى ٦٠ ثانية والسطر بيقول اسم البند وأول ٩٠ حرف من المسبار.
    print("PROBE %s timeout=%ss :: %s" % (row.get("id"), timeout, probe[:90].replace("\n", " ")), flush=True)
    rc, out, metrics = run_probe(probe.replace("{tree}", tree), tree, timeout)
    if empty_inputs(metrics):
        return {"ok": False, "code": "EMPTY_INPUTS", "metrics": metrics,
                "detail": "مدخلات صفر = FAIL"}
    ok, det = eval_expect(row.get("expect") or "exit==0", metrics)
    res = {"ok": ok, "code": "OK" if ok else "METRIC_MISMATCH",
           "metrics": metrics, "detail": "; ".join(det), "out": out[-1200:]}

    kind = (row.get("kind") or "number").strip()
    if kind == "test":
        ref = (row.get("before_ref") or "").strip()
        if not ref:
            return {"ok": False, "code": "NO_BEFORE_REF", "metrics": metrics,
                    "detail": "تست بلا مرجع «قبل» = دليل ناقص"}
        wt = worktree_at(tree, ref)
        if not wt:
            return {"ok": False, "code": "BEFORE_TREE_FAILED", "metrics": metrics,
                    "detail": "مقدرتش أفتح شجرة %s" % ref}
        try:
            rc2, _o2, m2 = run_probe(probe.replace("{tree}", wt), wt, timeout)
            ok_before, _ = eval_expect(row.get("expect") or "exit==0", m2)
        finally:
            drop_worktree(tree, wt)
        if ok_before:
            return {"ok": False, "code": "PASSES_BEFORE", "metrics": metrics,
                    "detail": "المسبار بيعدّي قبل الإصلاح = مش بيثبت حاجة"}
        res["before"] = "FAIL"
    elif kind == "screen":
        art = metrics.get("ARTIFACT")
        if not art:
            return {"ok": False, "code": "NO_ARTIFACT", "metrics": metrics, "detail": "سكرين بلا أثر"}
        path = art if os.path.isabs(str(art)) else os.path.join(tree, str(art))
        if not os.path.exists(path):
            return {"ok": False, "code": "ARTIFACT_MISSING", "metrics": metrics,
                    "detail": "الأثر مش موجود: %s" % art}
        size = os.path.getsize(path)
        if size < int(cfg.get("screen_min_bytes", 2048)):
            return {"ok": False, "code": "ARTIFACT_TOO_SMALL", "metrics": metrics,
                    "detail": "الأثر %d بايت" % size}
        if metrics.get("ARTIFACT_SHA") and metrics["ARTIFACT_SHA"] == row.get("_last_artifact_sha"):
            return {"ok": False, "code": "ARTIFACT_STALE", "metrics": metrics,
                    "detail": "نفس بصمة السكرين في الدورة اللي فاتت"}
        res["artifact_sha"] = metrics.get("ARTIFACT_SHA", "")
    return res


def evidence_string(row, res, cycle):
    parts = ["kind=%s" % (row.get("kind") or "number"),
             "expect=%s" % (row.get("expect") or "exit==0"),
             "detail=%s" % res["detail"].replace("; ", " "),
             "verified=1",
             "cycle=%s" % cycle,
             "at=%s" % iso(now_local())]
    if res.get("before"):
        parts.append("before=%s" % res["before"])
        parts.append("before_ref=%s" % (row.get("before_ref") or ""))
    if res.get("artifact_sha"):
        parts.append("artifact_sha=%s" % res["artifact_sha"])
    return ";".join(parts)


# ---------------------------------------------------------------- state
def state_path(cfg, tree):
    return os.path.join(tree, cfg.get("state", "tools/mutammim_state.json"))


def load_state(cfg, tree):
    return load_json(state_path(cfg, tree), default={}) or {}


def log_event(cfg, tree, cycle, rid, event, owner="", detail=""):
    path = os.path.join(tree, cfg.get("log", "tools/mutammim_log.tsv"))
    os.makedirs(os.path.dirname(path) or ".", exist_ok=True)
    new = not os.path.exists(path)
    with open(path, "a", encoding="utf-8") as f:
        if new:
            f.write("ts\tcycle\tid\tevent\towner\tdetail\n")
        f.write("\t".join([iso(now_local()), str(cycle), rid, event, owner,
                           detail.replace("\t", " ")]) + "\n")


# ---------------------------------------------------------------- cycle
def load_ledgers(cfg, tree):
    out = []
    for rel in cfg.get("ledgers", ["tools/DEFECTS.tsv", "tools/QUEUE.tsv"]):
        led = Ledger(os.path.join(tree, rel))
        out.append(led)
    return out


SEV_ORDER = {"P0": 0, "P1": 1, "P2": 2, "P3": 3}


def deps_of(row):
    return [d.strip() for d in (row.get("deps") or "").split(",") if d.strip()]


def deps_ready(row, by_id):
    return all((by_id.get(d) or {}).get("status") == "CLOSED" for d in deps_of(row))


def dispatch(cfg, rows, cycle_no, now, roles=None):
    """١٧+١٨+١٩+٢٠+٢٢: كل مالك عليه بند شغال، اللي بيخلص بياخد اللي بعده فورًا،
    والعائق بيتصعّد في نفس الدورة، والمستقل بيتشغّل متوازي، والوقت الضايع بيتقاس."""
    by_id = {r["id"]: r for r in rows}
    events, blocked = [], []
    for r in rows:
        if r["status"] not in ("OPEN", "BLOCKED"):
            continue
        if deps_ready(r, by_id):
            if r["status"] == "BLOCKED":
                r["status"] = "OPEN"
                r["blocked_since"] = ""
        else:
            if r["status"] != "BLOCKED":
                r["status"] = "BLOCKED"
                r["blocked_since"] = iso(now)
                events.append((r["id"], "ESCALATE_BLOCKED", r["owner"],
                               "deps=%s" % (r.get("deps") or "")))
            blocked.append(r)

    owners = []
    for o in list(cfg.get("owners", [])) + list((roles or {}).values()) + [r["owner"] for r in rows]:
        if o and o not in owners:
            owners.append(o)

    def active(o):
        # البند الشغال = OPEN ومُسلَّم لمالكه في دورة (claimed)، مش أي بند مفتوح
        return [r for r in rows if r["owner"] == o and r["status"] == "OPEN"
                and (r.get("claimed") or "") != ""]

    assigned = 0
    for o in owners:
        if active(o):
            continue
        mine = [r for r in rows if r["owner"] == o and r["status"] == "OPEN"
                and r.get("claimed") != str(cycle_no)]
        mine.sort(key=lambda r: (SEV_ORDER.get(r.get("severity") or "P2", 2),
                                 r.get("deadline") or "9999"))
        if mine:
            mine[0]["claimed"] = str(cycle_no)
            assigned += 1
            events.append((mine[0]["id"], "DISPATCH", o,
                           "severity=%s" % mine[0].get("severity")))

    interval = int(cfg.get("cycle_interval_minutes", 15))
    idle = [o for o in owners if not active(o)]
    waste = []
    for o in idle:
        mine = [r for r in rows if r["owner"] == o]
        if any(r["status"] == "HOLD" for r in mine):
            reason = "blocked_owner_no_evidence"
        elif any(r["status"] == "BLOCKED" for r in mine):
            reason = "blocked_item"
        elif any(r["status"] == "NEEDS_DECISION" for r in mine):
            reason = "decision_needed"
        elif any(r["status"] == "FAIL" for r in mine):
            reason = "failed_item_needs_owner"
        elif any(r["status"] == "OPEN" for r in mine):
            reason = "ready_not_claimed"
        else:
            reason = "no_ready_item"
        waste.append((o, interval, reason))
    # 2026-12-14 (قرار main): الرقم لازم يبقى له مقام مكتوب.
    # الوحدة: owner_minutes — دقايق طاقة مالك مش مستغلة، = دورة الإيقاع × عدد الملاك اللي مالهمش بند جاهز.
    # مش «دقايق تأخير بنود»: دي محسوبة لوحدها في overdue_minutes.
    return {"assigned": assigned, "idle_owners": idle, "blocked": [r["id"] for r in blocked],
            "waste": waste, "waste_unit": "owner_minutes",
            "waste_definition": "cycle_interval_minutes × عدد الملاك اللي مالهمش بند جاهز",
            "wasted_minutes": interval * len(idle),
            "events": events,
            "active_owners": [o for o in owners if active(o)]}


def cycle(cfg, tree, now=None, verbose=True):
    now = now or now_local()
    cycle_no = int(load_state(cfg, tree).get("cycle", 0)) + 1
    st = load_state(cfg, tree)
    ledgers = load_ledgers(cfg, tree)
    all_rows = [r for led in ledgers for r in led.rows]
    dups = sorted({d for led in ledgers for d in led.dup_ids()})
    events = []          # (id, event, owner, detail)
    _owners_path, _roles, _owners_stale = load_owners(cfg, tree)
    # 2026-12-14 (قرار main): القياس مش التعديل. الصفوف بلا مهلة بتاخد مهلة افتراضية من
    # القرار DEC-054 وبتفضل محسوبة INVALID_NO_DEADLINE — مفيش تحويل FAIL (كان هيحوّل
    # ١٠٠ صف من ١١٢ في أول دورة = ١٠٠ إنذار و١٠٠ مالك متوقف = ضجيج مش إشارة).
    _policy = default_deadline_policy(cfg, tree)
    _default_dl = ""
    if _policy:
        _days, _base, _dec = _policy
        _default_dl = iso(_base + datetime.timedelta(days=_days))
        _missing = [r for r in all_rows
                    if r["status"] not in ("CLOSED", "REASSIGNED", "SUPERSEDED")
                    and not (r.get("deadline") or "").strip()]
        for r in _missing:
            r["deadline"] = _default_dl
            r["deadline_set_from"] = _dec
        if _missing:
            events.append(("-", "DEFAULT_DEADLINE_APPLIED", "", "n=%d deadline=%s decision=%s" % (
                len(_missing), _default_dl, _dec)))
    else:
        events.append(("-", "DEFAULT_DEADLINE_POLICY", "", "decision=deadline-default MISSING"))
    _invalid = [r["id"] for r in all_rows if _default_dl and (r.get("deadline") or "") == _default_dl]
    st["invalid_no_deadline"] = _invalid
    if _invalid:
        events.append(("-", "INVALID_NO_DEADLINE", "", "n=%d default_deadline=%s ids=%s" % (
            len(_invalid), _default_dl, ",".join(_invalid[:20]))))

    counts = {k: 0 for k in ("open", "closed", "fail", "na", "hold", "decision",
                             "overdue", "reassigned", "rollback", "blocked_owners",
                             "no_probe", "superseded", "blocked", "escalated",
                             "dispatched", "idle_owners", "wasted_minutes")}

    # ١) معرّف مكرر في السجل = خطأ فادح
    if dups:
        events.append(("-", "LEDGER_DUP_ID", "", ",".join(dups)))

    for row in all_rows:
        status = row["status"]
        dl = parse_dt(row.get("deadline"))
        # ٢) المهل: أول تعدٍّ = نزع الملكية وبند جديد بمالك جديد؛ التاني = FAIL نهائي
        if status in ("OPEN", "FAIL") and dl and now > dl:
            counts["overdue"] += 1
            strikes = int(row.get("reassign") or 0)
            if strikes >= 1:
                if row["status"] != "FAIL":
                    row["status"] = "FAIL"
                    row["closed_cycle"] = str(cycle_no)
                    events.append((row["id"], "FAIL_OVERDUE_2", row["owner"],
                                   "deadline=%s" % row["deadline"]))
            else:
                old_owner = row["owner"]
                row["status"] = "REASSIGNED"
                row["reassign"] = str(strikes + 1)
                row["closed_cycle"] = str(cycle_no)
                new_owner = next_owner(cfg, old_owner, [r["owner"] for r in all_rows], _roles)
                new_dl = iso(now + datetime.timedelta(
                    minutes=int(cfg.get("default_deadline_minutes", 180))))
                newrow = dict(row)
                newrow.update({"id": row["id"] + "-r1", "owner": new_owner,
                               "deadline": new_dl, "status": "OPEN", "reassign": "1",
                               "evidence": "", "na_reason": "", "na_streak": "0",
                               "opened_cycle": str(cycle_no), "closed_cycle": "",
                               "source": (row.get("source") or "") + "|reassigned_from=%s" % old_owner})
                led = next(l for l in ledgers if l.get(row["id"]) is row)
                led.append(newrow)
                all_rows.append(newrow)
                counts["reassigned"] += 1
                events.append((row["id"], "REASSIGN", old_owner, "new_owner=%s new_deadline=%s" % (new_owner, new_dl)))

        # ٣) N/A وSKIP: سبب مكتوب، ومراجعة كل دورة، والتكرار = FAIL
        if status in ("NA", "SKIP"):
            if not (row.get("na_reason") or "").strip():
                row["status"] = "FAIL"
                row["closed_cycle"] = str(cycle_no)
                events.append((row["id"], "FAIL_NA_NO_REASON", row["owner"], ""))
            else:
                streak = int(row.get("na_streak") or 0) + 1
                row["na_streak"] = str(streak)
                prev = (row.get("na_prev_reason") or "").strip()
                if streak >= 2 and prev and prev == (row["na_reason"] or "").strip():
                    events.append((row["id"], "ESCALATE_DEFER_TWICE", row["owner"],
                                   "reason=%s" % prev[:120]))
                row["na_prev_reason"] = row["na_reason"]
                if streak >= int(cfg.get("na_repeat_limit", 2)):
                    row["status"] = "FAIL"
                    row["closed_cycle"] = str(cycle_no)
                    events.append((row["id"], "FAIL_NA_REPEAT", row["owner"],
                                   "streak=%d reason=%s" % (streak, row["na_reason"][:120])))

        # ٤) إقفال بلا دليل مقيس = تراجع كامل + إيقاف المالك
        if row["status"] == "CLOSED" and "verified=1" not in (row.get("evidence") or ""):
            row["status"] = "FAIL"
            row["closed_cycle"] = str(cycle_no)
            events.append((row["id"], "ROLLBACK_NO_EVIDENCE", row["owner"], ""))
        elif row["status"] == "CLOSED" and not (row.get("root_cause") or "").strip():
            row["status"] = "FAIL"
            row["closed_cycle"] = str(cycle_no)
            events.append((row["id"], "ROLLBACK_NO_ROOT_CAUSE", row["owner"], ""))
        elif row["status"] == "CLOSED" and not (row.get("probe2") or "").strip():
            row["status"] = "FAIL"
            row["closed_cycle"] = str(cycle_no)
            events.append((row["id"], "ROLLBACK_NO_SECOND_MEASURE", row["owner"], ""))
        elif row["status"] == "CLOSED" and not (row.get("reviewer") or "").strip():
            row["status"] = "FAIL"
            row["closed_cycle"] = str(cycle_no)
            events.append((row["id"], "ROLLBACK_NO_REVIEW", row["owner"], ""))
        elif row["status"] == "CLOSED" and row.get("kind") == "test" and not (row.get("canary") or "").strip():
            row["status"] = "FAIL"
            row["closed_cycle"] = str(cycle_no)
            events.append((row["id"], "ROLLBACK_NO_CANARY", row["owner"], ""))

    # تجميد كل بنود المالك اللي اتراجع
    blocked = sorted({e[2] for e in events
                      if e[1].startswith("ROLLBACK_NO_") and e[2]})
    for row in all_rows:
        if row["owner"] in blocked and row["status"] == "OPEN":
            row["status"] = "HOLD"
            events.append((row["id"], "HOLD_OWNER_BLOCKED", row["owner"], ""))
    counts["blocked_owners"] = len(blocked)
    # 2026-12-14 (قرار main): HOLD مايبقاش لاصق. الصف المتجمّد بيفضل متجمّد للأبد لو المالك اللي
    # اتجمّد عليه ما رجعش — وده اللي خلّى ٤٥ صف على «وكيل» مش موجود. اللي مالكه مش موقوف النهاردة
    # يرجع OPEN ويتحسب في الشغل القابل للتنفيذ.
    _cleared = 0
    for row in all_rows:
        if row["status"] == "HOLD" and row["owner"] not in blocked:
            row["status"] = "OPEN"
            _cleared += 1
            events.append((row["id"], "HOLD_CLEARED", row["owner"], "owner_not_blocked"))
    if _cleared:
        events.append(("-", "HOLD_CLEARED_TOTAL", "", "n=%d" % _cleared))

    # ٤٦) صمت: مفيش دورة من ٣٠ دقيقة = إنذار «المتمم واقف»
    hist0 = st.get("history", [])
    if hist0:
        last_at = parse_dt(hist0[-1].get("at"))
        if last_at and (now - last_at).total_seconds() > 1800:
            raise_alert(cfg, tree, "SILENCE", "مفيش دورة من %d دقيقة" %
                        int((now - last_at).total_seconds() // 60), "cycle", "main",
                        "شغّل دورة يدويًا الآن من الرنر", cycle_no)

    # ٣٣) الدايمون: لو النبض أقدم من دورتين = تصعيد لمحمد
    hb_path = os.path.join(tree, cfg.get("heartbeat", "tools/mutammim_heartbeat.txt"))
    interval = int(cfg.get("cycle_interval_minutes", 15))
    if os.path.exists(hb_path):
        try:
            last = parse_dt(open(hb_path, encoding="utf-8").read().strip())
        except Exception:
            last = None
        if last and (now - last).total_seconds() > 2 * interval * 60:
            gap = int((now - last).total_seconds() // 60)
            events.append(("-", "DAEMON_STALE", "daemon", "gap_minutes=%d" % gap))
    with open(hb_path, "w", encoding="utf-8") as f:
        f.write(iso(now))

    # ٤ب) توزيع الشغل: صفر وكيل خامل، واللي خلص بياخد اللي بعده في نفس الدورة
    disp = dispatch(cfg, all_rows, cycle_no, now, _roles)
    events.extend(disp["events"])

    # ٥) بوابة منع الرجوع: كل دليل مقفول يعاد تشغيله
    regressions = []
    for row in all_rows:
        if row["status"] == "CLOSED":
            res = measure(row, cfg, tree)
            if not res["ok"]:
                row["status"] = "FAIL"
                row["closed_cycle"] = str(cycle_no)
                regressions.append((row["id"], res["code"], res["detail"]))
                events.append((row["id"], "REGRESSION", row["owner"], res["code"] + " " + res["detail"]))

    # ٥ب) إعادة توزيع بعد البوابة (اللي فشل بند بيرجع مالكه يستلم اللي بعده)
    disp2 = dispatch(cfg, all_rows, cycle_no, now, _roles)
    events.extend(disp2["events"])
    disp["assigned"] += disp2["assigned"]
    disp["idle_owners"] = disp2["idle_owners"]
    disp["waste"] = disp2["waste"]
    disp["wasted_minutes"] = disp2["wasted_minutes"]
    disp["active_owners"] = disp2["active_owners"]

    # ٤٣-٤٥) إنذارات فورية: بوابة حمرا، شرط تسليم فاشل، وكيل اتوقف
    for rid, code, det in regressions:
        raise_alert(cfg, tree, "GATE_RED", code, rid,
                    (next((r["owner"] for r in all_rows if r["id"] == rid), "-")),
                    "أعد قياس المسبار وأصلح السبب الجذري ثم verify", cycle_no)
    STOP_WHY = {
        "ROLLBACK_NO_EVIDENCE": "بند اتقفل بكلام بلا دليل مقيس",
        "ROLLBACK_NO_ROOT_CAUSE": "بند مقفول بلا سبب جذري مكتوب",
        "ROLLBACK_NO_SECOND_MEASURE": "رقم مقيس مرة واحدة بس — مطلوب قياس وكيل تاني",
        "ROLLBACK_NO_REVIEW": "اتقفل بلا مراجع مستقل",
        "ROLLBACK_NO_CANARY": "تست بلا كاناري — مش مثبت إنه بيمسك العيب",
        "HOLD_OWNER_BLOCKED": "المالك موقوف لحد ما يجيب دليل",
        "FAIL_OVERDUE_2": "البند عدّى مهله مرتين",
    }
    for e in events:
        if e[1].startswith("ROLLBACK_NO_") or e[1] in ("HOLD_OWNER_BLOCKED", "FAIL_OVERDUE_2"):
            owner = e[2] or ""
            if not owner or owner == "main":
                owner = next_owner(cfg, "main", [r["owner"] for r in all_rows], _roles)
            # 2026-12-14: «بند رجع» حدث دليل مش حدث عملية — النوع هو السبب نفسه.
            raise_alert(cfg, tree, e[1],
                        "%s · %s" % (e[1], e[0]), e[0], owner,
                        "المالك يقيس البند بالدليل المطلوب (%s) ويعيد verify" % e[1],
                        cycle_no, reason=STOP_WHY.get(e[1], e[1]))
    if any(e[1] == "DAEMON_STALE" for e in events):
        raise_alert(cfg, tree, "DAEMON_DOWN", "النبض أقدم من دورتين", "heartbeat", "main",
                    "أعد تشغيل الـworkflow أو شغّل tools/mutammim_daemon.sh", cycle_no)

    # ٥.٥) «وكيل وقف» = حدث عملية: مصدره ملف الأدوار. الدور اللي وكيله اتغيّر أو اختفى
    # بيفتح إنذار AGENT_STOPPED باسم الدور — ده اللي P45 بتقيسه، مش بند رجع.
    _prev_owners = st.get("owners") or {}
    if _roles:
        for _role in sorted(set(_prev_owners) | set(_roles)):
            _old_a = (_prev_owners.get(_role) or "").strip()
            _new_a = (_roles.get(_role) or "").strip()
            if _old_a and _old_a != _new_a:
                raise_alert(cfg, tree, "AGENT_STOPPED",
                            "role=%s %s -> %s" % (_role, _old_a, _new_a or "GONE"),
                            "owner:" + _role, _new_a or "main",
                            "حدّث tools/MUTAMMIM_OWNERS.tsv بالوكيل الحالي للدور %s" % _role,
                            cycle_no, reason="الوكيل المسجّل للدور مش هو الحالي")
        st["owners"] = _roles

    # ٦) شروط التسليم
    delivery = delivery_gate(cfg, tree, all_rows)
    for c in delivery["conditions"]:
        if not c["yes"]:
            raise_alert(cfg, tree, "GATE_RED",
                        "%s inputs=%s %s" % (c["id"], c["inputs"], c["detail"]),
                        "delivery:" + c["id"], "main",
                        "افتح البند المقابل في DEFECTS.tsv وقِيسه بمسبار", cycle_no,
                        reason="شرط تسليم فاشل: %s" % c["code"])

    # ٧) الرقم: مقفول بدليل ÷ الكل، وممنوع يطلع بلا دليل جديد
    # 2026-12-13 (عيب مقيس): العدّاد كان بيقارن `status == "CLOSED"` بحروف كبيرة والدفتر كله
    # مكتوب `closed` بحروف صغيرة (٩ صفوف) ⇒ التسعة المقفولين مستحيل يتحسبوا، والرقم عالق عند صفر.
    # وفصلنا رقمين مش رقم واحد: closed = حالة مقفولة، verified = منها اللي عليه دليل `verified=1`.
    # `evidence` فاضي في الـ٨٦ صف كلهم — ده **اكتشاف** (مفيش بند مقفول بدليل مكتوب) مش عيب عدّاد،
    # فممنوع نكتب دليل من عندنا؛ الرقم verified=0 لازم يفضل ظاهر.
    def _st(r):
        return (r.get("status") or "").strip().upper()
    # 2026-12-13: عدّاد بيقرا id/status/evidence بس وهو مش شايف tools/defects/library-audit.tsv —
    # مصدر حقيقة تاني محدش بيربطه. بنربطه هنا: أي صف ليه وصف هناك بيتحسب «described_in_file».
    _described = set()
    try:
        _dp = os.path.join(tree, "tools", "defects", "library-audit.tsv")
        if os.path.isfile(_dp):
            for _ln in open(_dp, encoding="utf-8"):
                _c = _ln.split("\t")
                if _c and _c[0].strip() and _c[0].strip() != "id":
                    _described.add(_c[0].strip())
    except BaseException:
        pass
    live_rows = [r for r in all_rows if _st(r) != "REASSIGNED"]
    total = len(live_rows)
    closed_all = [r for r in live_rows if _st(r) == "CLOSED"]
    closed_ok = [r for r in closed_all if "verified=1" in (r.get("evidence") or "")]
    rate = round(100.0 * len(closed_ok) / total, 2) if total else 0.0
    prev = st.get("history", [])
    prev_rate = prev[-1]["rate"] if prev else None
    # 2026-12-14: الإقفال بإيفيدنس اللي بيتكتب في الملف (زي D-01 · D-15 · D-20 · BID) كان بيتحسب
    # «مش دليل جديد» لأن closed_cycle بتاعه قديم أو فاضي، فالـrate يفضل ٠٫٠٠٪ للأبد و
    # FAIL_STUCK_NUMBER+ESCALATE_MOHAMED يفضلوا في الحكم — عقاب للصح. الدليل المقيس الجديد =
    # صف CLOSED وفيه verified=1 ولسه ما اتحسبش في دورة (closed_cycle != الدورة الحالية) ⇒ يتختم
    # بالدورة الحالية ويتحسب مرة واحدة. بعدها الرقم مستقر ومفيش تضخيم.
    for r in closed_ok:
        if not (r.get("closed_cycle") or "").strip():
            r["closed_cycle"] = str(cycle_no)
    new_evidence = [r["id"] for r in closed_ok if r.get("closed_cycle") == str(cycle_no)]
    inflated = False
    if prev_rate is not None and rate > prev_rate and not new_evidence:
        inflated = True
        rate = prev_rate
        events.append(("-", "RATE_INFLATION_BLOCKED", "", "claimed=%.2f prev=%.2f" % (
            round(100.0 * len(closed_ok) / total, 2) if total else 0.0, prev_rate)))

    # ٨) رقم متكرر دورتين بلا دليل جديد = FAIL؛ وثلاث دورات = تصعيد لمحمد
    same_as_prev = prev_rate is not None and rate == prev_rate and not new_evidence
    same3 = same_as_prev and len(prev) >= 2 and prev[-1]["rate"] == prev[-2]["rate"]
    no_output_streak = int(st.get("no_output_streak", 0))
    changed_now = len([r for r in all_rows if r["status"] == "CLOSED"
                       and r.get("closed_cycle") == str(cycle_no)])
    if EFFORT["probes"] > 0 and changed_now == 0:
        no_output_streak += 1
    else:
        no_output_streak = 0
    parts = []
    if same3:
        parts.append("ESCALATE_MOHAMED")
    if same_as_prev:
        parts.append("FAIL_STUCK_NUMBER")
    if no_output_streak >= 2:
        parts.append("FAIL_NO_OUTPUT")
        events.append(("-", "METHOD_CHANGE_REQUIRED", "main",
                       "effort_probes=%d output_closed=0 streak=%d" % (EFFORT["probes"], no_output_streak)))
    verdict = "+".join(parts) if parts else "OK"

    for row in all_rows:
        s = _st(row)
        if s == "OPEN":
            counts["open"] += 1
        elif s == "CLOSED":
            counts["closed"] += 1
        elif s == "FAIL":
            counts["fail"] += 1
        elif s in ("NA", "SKIP"):
            counts["na"] += 1
        elif s == "HOLD":
            counts["hold"] += 1
        elif s == "NEEDS_DECISION":
            counts["decision"] += 1
        elif s == "BLOCKED":
            counts["blocked"] += 1
        if s == "REASSIGNED":
            counts["superseded"] += 1
        if not (row.get("probe") or "").strip() and s not in ("CLOSED", "REASSIGNED"):
            counts["no_probe"] += 1

    for led in ledgers:
        led.save()
    for e in events:
        log_event(cfg, tree, cycle_no, e[0], e[1], e[2], e[3])

    st.setdefault("history", []).append({
        "cycle": cycle_no, "at": iso(now), "rate": rate, "total": total,
        "closed": len(closed_ok), "closed_status": len(closed_all),
        "verdict": verdict, "tree_sha": tree_sha(tree)})
    st["cycle"] = cycle_no
    st["rate"] = rate
    st["last_wasted_minutes"] = disp["wasted_minutes"]
    st["no_output_streak"] = no_output_streak
    st["blocked_owners"] = blocked
    for row in all_rows:
        if row.get("evidence") and "artifact_sha=" in row["evidence"]:
            st.setdefault("artifact_sha", {})[row["id"]] = row["evidence"].split("artifact_sha=")[-1].split(";")[0]
    save_json(state_path(cfg, tree), st)

    rep = {
        "cycle": cycle_no, "at": iso(now), "tree_sha": tree_sha(tree),
        "rate": rate, "prev_rate": prev_rate, "total": total,
        "closed_with_evidence": len(closed_ok), "closed_status": len(closed_all),
        "defects_line": "DEFECTS total=%d closed=%d verified=%d description_only=%d nothing=%d described_in_file=%d open=%d OPEN=%d HOLD=%d FAIL=%d N/A=%d accepted=%d" % (
            total, len(closed_all), len(closed_ok),
            len([r for r in closed_all if (r.get("evidence") or "").strip().startswith("description_only")]),
            len([r for r in closed_all if "verified=1" not in (r.get("evidence") or "")
                 and not (r.get("evidence") or "").strip().startswith("description_only")]),
            len([r for r in live_rows if r["id"] in _described]),
            
            len([r for r in live_rows if _st(r) == "OPEN" and (r.get("status") or "").strip() == "open"]),
            len([r for r in live_rows if (r.get("status") or "").strip() == "OPEN"]),
            len([r for r in live_rows if _st(r) == "HOLD"]),
            len([r for r in live_rows if _st(r) == "FAIL"]),
            len([r for r in live_rows if _st(r) == "N/A"]),
            len([r for r in live_rows if _st(r) == "ACCEPTED"])),
        "new_evidence": new_evidence,
        "rate_inflation_blocked": inflated, "verdict": verdict,
        "delivery": delivery, "counts": counts,
        "regressions": regressions, "events": events, "dup_ids": dups,
        "rows": all_rows, "dispatch": disp,
        "by": {r["id"]: r for r in all_rows},
        "delta": {
            "changed": len([r for r in all_rows if r["status"] == "CLOSED"
                            and r.get("closed_cycle") == str(cycle_no)]),
            "broke": len(regressions),
            "reverted": len([e for e in events if e[1].startswith("ROLLBACK_NO_")]),
            "dispatched": disp["assigned"],
            "escalated": len([r for r in all_rows if r["status"] in
                              ("BLOCKED", "NEEDS_DECISION", "FAIL", "HOLD")]),
        },
        "escalations": [(r["id"], r["owner"], r["status"],
                         (r.get("deps") or r.get("na_reason") or "")[:80])
                        for r in all_rows if r["status"] in ("BLOCKED", "NEEDS_DECISION", "FAIL", "HOLD")],
        "parallel": {"active_owners": len(disp["active_owners"]),
                     "independent_ready": sum(1 for r in all_rows if r["status"] == "OPEN"
                                              and not deps_of(r)),
                     "dependency_ordered": sum(1 for r in all_rows if deps_of(r)),
                     "waiting_on_agent": sum(1 for r in all_rows if r["status"] == "BLOCKED"),
                     "unclaimed_ready": sum(1 for r in all_rows if r["status"] == "OPEN"
                                            and not (r.get("claimed") or "")),
                     "serial_forced": (sum(1 for r in all_rows if r["status"] == "OPEN"
                                           and not (r.get("claimed") or ""))
                                       if disp["idle_owners"] else 0)},
    }
    write_report(cfg, tree, rep)
    _apath, _arows = load_alerts(cfg, tree)
    persist_alerts(cfg, tree, _arows)
    if verbose:
        print(machine_line(rep))
    return rep


# 2026-12-14 (قرار main): المالك بالدور مش بالـID. الملف tools/MUTAMMIM_OWNERS.tsv
# (role<TAB>agent_id<TAB>seen_at) بيكتبه main، والدور الغائب ⇒ main. ممنوع اختراع وكيل.
ROLE_ALIASES = {
    "وكيل البناء": "build", "task:build": "build",
    "وكيل المحتوى": "content", "محتوى": "content",
    "وكيل الأمان": "security",
    "وكيل الواجهة": "ui", "وكيل التصميم": "ui",
    "وكيل الشاشات": "screens",
    "وكيل الريبو": "repo",
    "وكيل المراجعة": "review",
    "وكيل الاستخراج": "extract",
    "وكيل الحزم": "packaging",
    "وكيل الإصلاح (شاشة) + وكيل المسحة (تلقائي)": "repair",
    "صاحب الشجرة": "tree",
}


def load_owners(cfg, tree):
    path = os.path.join(tree, cfg.get("owners_file", "tools/MUTAMMIM_OWNERS.tsv"))
    roles, stale = {}, 0
    limit = int(cfg.get("owners_stale_minutes", 120))
    now = now_local()
    for r in read_tsv(path):
        role = (r.get("role") or "").strip()
        aid = (r.get("agent_id") or "").strip()
        if not role or not aid:
            continue
        raw = (r.get("seen_at") or "").strip()
        seen = parse_dt(raw)
        if seen is not None and "T" in raw:
            if seen.tzinfo is None:
                seen = seen.replace(tzinfo=now.tzinfo)
            if (now - seen).total_seconds() > limit * 60:
                stale += 1
        roles[role] = aid
    return path, roles, stale


def resolve_owner(name, roles):
    n = (name or "").strip()
    if not n:
        return "main", False
    if n == "main":
        return "main", True
    if n in roles:
        return roles[n], True
    if n in ROLE_ALIASES and ROLE_ALIASES[n] in roles:
        return roles[ROLE_ALIASES[n]], True
    if n.startswith("agent-") and n in roles.values():
        return n, True
    return "main", False


def next_owner(cfg, old, owners_in_use, roles=None):
    """مالك بديل من الدفتر نفسه — ممنوع اختراع وكيل من قائمة ثابتة.
    القائمة الثابتة cfg["owners"] كانت لقطة وكلائها ماتوا، فـ١٢ إنذار اتحطّوا على وكيل مش موجود."""
    roles = roles or {}
    in_use = [o for o in dict.fromkeys(owners_in_use) if o and o != old and o != "main"]
    if in_use:
        pick = sorted(in_use, key=lambda o: (owners_in_use.count(o), in_use.index(o)))[0]
        aid, ok = resolve_owner(pick, roles)
        return aid if ok else pick
    return "main"


def default_deadline_policy(cfg, tree):
    """قرار واحد في DECISIONS.tsv (key=deadline-default): أي صف بلا مهلة ياخد مهلة افتراضية.
    القياس مش التعديل: الحالة الأصلية ما بتتغيرش، والصف يفضل محسوب INVALID_NO_DEADLINE
    لحد ما مالكه يكتب مهلة حقيقية."""
    rows = read_tsv(os.path.join(tree, cfg.get("decisions", "tools/DECISIONS.tsv")))
    for r in rows:
        if (r.get("key") or "").strip() != "deadline-default":
            continue
        ev = r.get("evidence") or ""
        m_at = re.search(r"decided_at=([^\s;]+)", ev)
        m_d = re.search(r"days=(\d+)", ev)
        at = parse_dt(m_at.group(1)) if m_at else None
        if at is None or not m_d:
            return None
        return int(m_d.group(1)), at, r.get("id") or "?"
    return None


def delivery_gate(cfg, tree, rows):
    """سبعة شروط، كلها نعم/لا، بمقيس. أي شرط على مدخلات صفر = لا."""
    conds = []
    for spec in cfg.get("delivery", []):
        cid = spec["id"]
        if spec.get("from_ledger"):
            conds.append(eval_ledger_condition(spec, rows))
            continue
        cmd = spec["cmd"].replace("{tree}", tree)
        rc, out, metrics = run_probe(cmd, tree, int(cfg.get("probe_timeout_seconds", 900)))
        min_inputs = int(spec.get("min_inputs", 1))
        inputs = metrics.get("INPUTS")
        if rc:
            conds.append({"id": cid, "yes": False,
                          "code": "PROBE_TIMEOUT" if rc == 124 else "PROBE_ERROR",
                          "inputs": inputs if inputs is not None else "MISSING",
                          "detail": "exit=%d; %s" % (rc, "; ".join(
                              "%s=%s" % (k, v) for k, v in sorted(metrics.items()) if k != "exit"))})
            continue
        if inputs is None or not isinstance(inputs, (int, float)) or inputs < min_inputs:
            conds.append({"id": cid, "yes": False, "code": "EMPTY_INPUTS",
                          "inputs": inputs if inputs is not None else "MISSING",
                          "detail": "; ".join("%s=%s" % (k, v) for k, v in sorted(metrics.items()))})
            continue
        ok, det = eval_expect(spec.get("expect", "exit==0"), metrics)
        conds.append({"id": cid, "yes": bool(ok), "code": "OK" if ok else "NO",
                      "inputs": inputs, "detail": "; ".join(det)})
    yes = sum(1 for c in conds if c["yes"])
    return {"conditions": conds, "yes": yes, "total": len(conds),
            "deliver": "YES" if conds and yes == len(conds) else "NO"}


def eval_ledger_condition(spec, rows):
    kind = spec["from_ledger"]
    if kind == "no_open_na":
        n = sum(1 for r in rows if r["status"] in ("NA", "SKIP"))
        return {"id": spec["id"], "yes": n == 0, "code": "OK" if n == 0 else "NO",
                "inputs": len(rows), "detail": "open_na=%d" % n}
    if kind == "no_overdue_fail":
        now = now_local()
        over = sum(1 for r in rows if r["status"] in ("OPEN", "FAIL") and parse_dt(r.get("deadline")) and now > parse_dt(r["deadline"]))
        fails = sum(1 for r in rows if r["status"] == "FAIL")
        yes = over == 0 and fails == 0
        return {"id": spec["id"], "yes": yes, "code": "OK" if yes else "NO",
                "inputs": len(rows), "detail": "overdue=%d fail=%d" % (over, fails)}
    return {"id": spec["id"], "yes": False, "code": "BAD_SPEC", "inputs": 0, "detail": kind}


def machine_line(rep):
    d = rep["delivery"]
    print(rep.get("defects_line", ""))
    return ("MUTAMMIM cycle=%d rate=%.2f%% closed=%d/%d open=%d fail=%d na=%d hold=%d "
            "overdue=%d reassigned=%d regressions=%d waste_min=%d owners_idle=%d "
            "waste_unit=owner_minutes overdue_min=%d delivery=%s(%d/%d) verdict=%s tree=%s") % (
        rep["cycle"], rep["rate"], rep["closed_with_evidence"], rep["total"],
        rep["counts"]["open"], rep["counts"]["fail"], rep["counts"]["na"],
        rep["counts"]["hold"], rep["counts"]["overdue"], rep["counts"]["reassigned"],
        len(rep["regressions"]), rep["dispatch"]["wasted_minutes"],
        len(rep["dispatch"]["waste"]),
        _overdue_minutes(rep["rows"], parse_dt(rep["at"]) if rep.get("at") else now_local()),
        d["deliver"], d["yes"], d["total"],
        rep["verdict"], rep["tree_sha"])


def write_report(cfg, tree, rep):
    path = os.path.join(tree, cfg.get("report", "tools/mutammim_report.md"))
    os.makedirs(os.path.dirname(path) or ".", exist_ok=True)
    L = []
    L.append("MUTAMMIM cycle=%d at=%s tree_sha=%s" % (rep["cycle"], rep["at"], rep["tree_sha"]))
    L.append("RATE closed_evidence=%d total=%d rate=%.2f prev=%s delta=%s new_evidence=%d inflation_blocked=%d verdict=%s" % (
        rep["closed_with_evidence"], rep["total"], rep["rate"],
        "NA" if rep["prev_rate"] is None else "%.2f" % rep["prev_rate"],
        "NA" if rep["prev_rate"] is None else "%+.2f" % (rep["rate"] - rep["prev_rate"]),
        len(rep["new_evidence"]), 1 if rep["rate_inflation_blocked"] else 0, rep["verdict"]))
    d = rep["delivery"]
    L.append("DELIVERY conditions=%d yes=%d no=%d deliver=%s" % (d["total"], d["yes"], d["total"] - d["yes"], d["deliver"]))
    for c in d["conditions"]:
        L.append("COND id=%s yes=%s code=%s inputs=%s %s" % (c["id"], "YES" if c["yes"] else "NO", c["code"], c["inputs"], c["detail"]))
    c = rep["counts"]
    L.append("COUNTS open=%d closed=%d fail=%d na=%d hold=%d decision=%d overdue=%d reassigned=%d rollback=%d blocked_owners=%d no_probe=%d dup_ids=%d" % (
        c["open"], c["closed"], c["fail"], c["na"], c["hold"], c["decision"], c["overdue"],
        c["reassigned"], c["rollback"], c["blocked_owners"], c["no_probe"], len(rep["dup_ids"])))
    dp = rep["dispatch"]
    L.append("DISPATCH assigned=%d idle_owners=%d active_owners=%d independent_ready=%d dependency_ordered=%d" % (
        dp["assigned"], len(dp["idle_owners"]), rep["parallel"]["active_owners"],
        rep["parallel"]["independent_ready"], rep["parallel"]["dependency_ordered"]))
    L.append("WASTE minutes=%d unit=owner_minutes definition=%s owners=%d target=0" % (
        dp["wasted_minutes"], dp.get("waste_definition", ""), len(dp["waste"])))
    for w in dp["waste"]:
        L.append("WASTE|owner=%s|minutes=%d|reason=%s" % w)
    L.append("ESCALATIONS n=%d" % len(rep["escalations"]))
    for e in rep["escalations"]:
        L.append("ESCALATE|%s|%s|%s|%s" % e)
    L.append("EFFORT probes=%d agents_active=%d dispatched=%d OUTPUT closed=%d rate=%.2f ratio=%s" % (
        EFFORT["probes"], rep["parallel"]["active_owners"], dp["assigned"],
        rep["delta"]["changed"], rep["rate"],
        ("%.2f" % (rep["delta"]["changed"] / float(EFFORT["probes"]))) if EFFORT["probes"] else "NA"))
    L.append("PARALLEL agents=%d independent=%d serial_forced=%d waiting_on_agent=%d unclaimed_ready=%d" % (
        rep["parallel"]["active_owners"], rep["parallel"]["independent_ready"],
        rep["parallel"]["serial_forced"], rep["parallel"]["waiting_on_agent"],
        rep["parallel"]["unclaimed_ready"]))
    L.append("CYCLE_DELTA changed=%d broke=%d reverted=%d dispatched=%d escalated=%d" % (
        rep["delta"]["changed"], rep["delta"]["broke"], rep["delta"]["reverted"],
        rep["delta"]["dispatched"], rep["delta"]["escalated"]))
    L.append("")
    L.append("OPEN|id|owner|deadline|status|severity|probe|source")
    for r in rep["rows"]:
        if r["status"] in ("OPEN", "FAIL", "HOLD", "NA", "SKIP", "NEEDS_DECISION", "REASSIGNED"):
            L.append("|".join([r["id"], r["owner"], r["deadline"], r["status"], r["severity"],
                               (r["probe"] or "-")[:60], (r["source"] or "-")[:60]]))
    L.append("")
    L.append("CLOSED|id|evidence")
    for r in rep["rows"]:
        if r["status"] == "CLOSED":
            L.append("|".join([r["id"], (r["evidence"] or "")[:200]]))
    L.append("")
    L.append("EVENTS|id|event|owner|detail")
    for e in rep["events"]:
        L.append("|".join([e[0], e[1], e[2] or "-", (e[3] or "-")[:160]]))
    with open(path, "w", encoding="utf-8") as f:
        f.write("\n".join(L) + "\n")


# ---------------------------------------------------------------- commands
def cmd_cycle(args, cfg):
    rep = cycle(cfg, args.tree, now=parse_dt(args.now) if args.now else None)
    if args.json:
        slim = {k: v for k, v in rep.items() if k != "rows"}
        slim["rows"] = [{k: r[k] for k in ("id", "status", "owner", "deadline", "evidence")} for r in rep["rows"]]
        print(json.dumps(slim, ensure_ascii=False, indent=1))
    if rep["dup_ids"]:
        return 2
    return 0


def cmd_verify(args, cfg):
    led = Ledger(os.path.join(args.tree, args.ledger))
    row = led.get(args.id)
    if not row:
        print("VERIFY id=%s result=NOT_FOUND" % args.id)
        return 2
    if row["status"] == "CLOSED":
        print("VERIFY id=%s result=ALREADY_CLOSED" % args.id)
        return 0
    if not (row.get("root_cause") or "").strip():
        print("VERIFY id=%s result=REFUSED code=NO_ROOT_CAUSE detail=مفيش سبب جذري مكتوب" % args.id)
        return 1
    if row.get("kind") == "test":
        canary = (row.get("canary") or "").strip()
        if not canary:
            print("VERIFY id=%s result=REFUSED code=NO_CANARY detail=تست بلا كاناري = مش مثبت إنه بيمسك" % args.id)
            return 1
        _rc, _out, cm = run_probe(canary.replace("{tree}", args.tree), args.tree,
                                  int(cfg.get("probe_timeout_seconds", 900)))
        if cm.get("CANARY_CAUGHT") != 1:
            print("VERIFY id=%s result=REFUSED code=CANARY_NOT_CAUGHT detail=CANARY_CAUGHT=%s" % (
                args.id, cm.get("CANARY_CAUGHT")))
            return 1
    reviewer = (row.get("reviewer") or "").strip()
    if not reviewer:
        print("VERIFY id=%s result=REFUSED code=NO_INDEPENDENT_REVIEW detail=مفيش مراجع تاني" % args.id)
        return 1
    if reviewer == (row.get("owner") or "").strip():
        print("VERIFY id=%s result=REFUSED code=REVIEW_NOT_INDEPENDENT detail=المراجع هو المالك" % args.id)
        return 1
    if not (row.get("probe2") or "").strip():
        print("VERIFY id=%s result=REFUSED code=NO_SECOND_MEASURE detail=رقم مقيس مرة واحدة بس" % args.id)
        return 1
    res = measure(row, cfg, args.tree)
    if not res["ok"]:
        print("VERIFY id=%s result=REFUSED code=%s detail=%s" % (args.id, res["code"], res["detail"]))
        log_event(cfg, args.tree, load_state(cfg, args.tree).get("cycle", 0), args.id,
                  "VERIFY_REFUSED", row["owner"], res["code"] + " " + res["detail"])
        return 1
    _rc2, _o2, m2 = run_probe(row["probe2"].replace("{tree}", args.tree), args.tree,
                              int(cfg.get("probe_timeout_seconds", 900)))
    keys = [m.group(1) for m in re.finditer(
        r"([A-Za-z_][A-Za-z0-9_]*)\s*(?:==|>=|<=|!=|>|<)", row.get("expect") or "")]
    mismatch = [k for k in keys if str(res["metrics"].get(k)) != str(m2.get(k))]
    if mismatch:
        print("VERIFY id=%s result=REFUSED code=MEASURE_MISMATCH detail=%s" % (
            args.id, ",".join(mismatch)))
        log_event(cfg, args.tree, load_state(cfg, args.tree).get("cycle", 0), args.id,
                  "VERIFY_REFUSED", row["owner"], "MEASURE_MISMATCH:" + ",".join(mismatch))
        return 1
    row["status"] = "CLOSED"
    row["evidence"] = evidence_string(row, res, load_state(cfg, args.tree).get("cycle", 0)) + ";reviewer=%s;measured_twice=1" % reviewer
    row["closed_cycle"] = str(load_state(cfg, args.tree).get("cycle", 0))
    led.save()
    log_event(cfg, args.tree, load_state(cfg, args.tree).get("cycle", 0), args.id,
              "CLOSED_WITH_EVIDENCE", row["owner"], res["detail"])
    ledgers = load_ledgers(cfg, args.tree)
    rows = [r for l in ledgers for r in l.rows]
    cno = int(load_state(cfg, args.tree).get("cycle", 0))
    d = dispatch(cfg, rows, cno, now_local())
    for e in d["events"]:
        log_event(cfg, args.tree, cno, e[0], e[1], e[2], e[3])
    for l in ledgers:
        l.save()
    print("VERIFY id=%s result=CLOSED evidence=%s dispatch_next=%d" % (
        args.id, row["evidence"], d["assigned"]))
    return 0


def cmd_gate(args, cfg):
    ledgers = load_ledgers(cfg, args.tree)
    rows = [r for l in ledgers for r in l.rows if r["status"] == "CLOSED"]
    bad = []
    for row in rows:
        res = measure(row, cfg, args.tree)
        if not res["ok"]:
            bad.append((row["id"], res["code"], res["detail"]))
    for rid, code, det in bad:
        print("GATE_FAIL id=%s code=%s detail=%s" % (rid, code, det))
    print("GATE=%s closed_probes=%d failed=%d" % ("PASS" if not bad else "FAIL", len(rows), len(bad)))
    return 0 if not bad else 1


def cmd_deliver(args, cfg):
    ledgers = load_ledgers(cfg, args.tree)
    rows = [r for l in ledgers for r in l.rows]
    d = delivery_gate(cfg, args.tree, rows)
    for c in d["conditions"]:
        if not c["yes"]:
            raise_alert(cfg, args.tree, "GATE_RED", "%s inputs=%s %s" % (c["id"], c["inputs"], c["detail"]),
                        "delivery:" + c["id"], "main",
                        "افتح البند المقابل في DEFECTS.tsv واقيسه بمسبار", 0)
    for c in d["conditions"]:
        print("COND id=%s yes=%s code=%s inputs=%s %s" % (c["id"], "YES" if c["yes"] else "NO", c["code"], c["inputs"], c["detail"]))
    print("DELIVER=%s yes=%d/%d" % (d["deliver"], d["yes"], d["total"]))
    flag = os.path.join(args.tree, cfg.get("stop_flag", "tools/mutammim_stop.flag"))
    if d["deliver"] == "YES":
        if os.path.exists(flag):
            os.remove(flag)
    else:
        bad = ",".join(c["id"] for c in d["conditions"] if not c["yes"])
        with open(flag, "w", encoding="utf-8") as f:
            f.write("STOP=%s at=%s failed=%s\n" % (d["deliver"], iso(now_local()), bad))
    if getattr(args, "report_only", False):
        return 0
    return 0 if d["deliver"] == "YES" else 1


def cmd_status(args, cfg):
    st = load_state(cfg, args.tree)
    hist = st.get("history", [])
    print("STATUS cycle=%s rate=%s total=%s history=%d blocked=%d" % (
        st.get("cycle", 0), st.get("rate", 0), hist[-1]["total"] if hist else 0,
        len(hist), len(st.get("blocked_owners", []))))
    for h in hist[-10:]:
        print("HIST cycle=%d at=%s rate=%.2f total=%d closed=%d verdict=%s" % (
            h["cycle"], h["at"], h["rate"], h["total"], h["closed"], h["verdict"]))
    # 2026-12-13: سطر واحد بالحرف يبان لكل اللي بيبص على الرن — العدّادين منفصلين.
    try:
        rows = [r for led in load_ledgers(cfg, args.tree) for r in led.rows]
        st_ = lambda r: (r.get("status") or "").strip().upper()
        live = [r for r in rows if st_(r) != "REASSIGNED"]
        _cl = [r for r in live if st_(r) == "CLOSED"]
        _ver = [r for r in _cl if "verified=1" in (r.get("evidence") or "")]
        _desc = [r for r in _cl if (r.get("evidence") or "").strip().startswith("description_only")]
        _none = [r for r in _cl if "verified=1" not in (r.get("evidence") or "")
                 and not (r.get("evidence") or "").strip().startswith("description_only")]
        _described = set()
        _dp = os.path.join(args.tree, "tools", "defects", "library-audit.tsv")
        if os.path.isfile(_dp):
            for _ln in open(_dp, encoding="utf-8"):
                _c = _ln.split("\t")
                if _c and _c[0].strip() and _c[0].strip() != "id":
                    _described.add(_c[0].strip())
        print("DEFECTS total=%d closed=%d verified=%d description_only=%d nothing=%d described_in_file=%d open=%d OPEN=%d HOLD=%d FAIL=%d N/A=%d accepted=%d" % (
            len(live), len(_cl), len(_ver), len(_desc), len(_none),
            len([r for r in live if r["id"] in _described]),
            len([r for r in live if (r.get("status") or "").strip() == "open"]),
            len([r for r in live if (r.get("status") or "").strip() == "OPEN"]),
            len([r for r in live if st_(r) == "HOLD"]),
            len([r for r in live if st_(r) == "FAIL"]),
            len([r for r in live if st_(r) == "N/A"]),
            len([r for r in live if st_(r) == "ACCEPTED"])))
    except BaseException as e:
        print("DEFECTS UNMEASURED: %s" % str(e)[:120])
    return 0


def cmd_sync_todos(args, cfg):
    """ضم قائمة مهام مفتوحة (tools todos list --json) إلى الطابور بمالك ومهلة."""
    data = load_json(args.from_json, default={}) or {}
    todos = data.get("todos", data if isinstance(data, list) else [])
    led = Ledger(os.path.join(args.tree, cfg.get("queue", "tools/QUEUE.tsv")))
    have = {r["id"] for r in led.rows}
    st = load_state(cfg, args.tree)
    cno = str(st.get("cycle", 0))
    now = now_local()
    added = 0
    for t in todos:
        tid = t.get("id") or ""
        if not tid or tid in have:
            continue
        led.append({"id": tid, "kind": "number", "title": (t.get("title") or "")[:200],
                    "owner": args.default_owner, "deadline": iso(now + datetime.timedelta(
                        minutes=int(cfg.get("default_deadline_minutes", 180)))),
                    "status": "OPEN", "severity": "P1", "probe": "", "expect": "",
                    "before_ref": "", "evidence": "", "na_reason": "", "na_streak": "0",
                    "reassign": "0", "opened_cycle": cno, "closed_cycle": "",
                    "source": "todos"})
        added += 1
    led.save()
    print("SYNC_TODOS added=%d total=%d" % (added, len(led.rows)))
    return 0


ALERT_COLS = ["id", "ts", "cycle", "kind", "what", "where", "owner", "next_step",
              "state", "proof", "deadline", "reason", "reopen"]


def load_alerts(cfg, tree):
    path = os.path.join(tree, cfg.get("alerts", "tools/ALERTS.tsv"))
    rows = read_tsv(path)
    return path, rows


def save_alerts(path, rows):
    with open(path, "w", encoding="utf-8") as f:
        f.write("\t".join(ALERT_COLS) + "\n")
        for r in rows:
            f.write("\t".join(str(r.get(c, "")).replace("\t", " ") for c in ALERT_COLS) + "\n")


# 2026-12-14: الـoutbox كان بيتكتب مرة واحدة جوه raise_alert وفرع الإنشاء بس، فكل إقفال/تعيين
# كان بيسيب لقطة قديمة: ٤٣ سطر بلا `status=`، وترويسة open= من صفوف مش من الأسطر المطبوعة.
# كاتب واحد (render_outbox) بينده عليه كل تعديل + نهاية كل دورة، والعدّاد = عدد الأسطر.
ALERT_REQUIRED_FIELDS = ("status", "owner", "deadline", "next")


def render_outbox(path, rows):
    """P47: كل سطر إنذار بأربعة حقول (حالة · مالك · مهلة · خطوة تالية)، والعدّاد = المطبوع."""
    open_rows = [r for r in rows if (r.get("state") or "") in ("OPEN", "INCOMPLETE")]
    lines = []
    for r in open_rows:
        status = (r.get("state") or "").strip() or "-"
        fields = {"status": status, "owner": (r.get("owner") or "").strip() or "-",
                  "deadline": (r.get("deadline") or "").strip() or "-",
                  "next": (r.get("next_step") or "").strip() or "-"}
        missing = [k for k in ALERT_REQUIRED_FIELDS
                   if fields[k] == "-" and not (k == "next" and status == "INCOMPLETE")]
        if missing:
            raise ValueError("OUTBOX_FIELD_MISSING id=%s missing=%s" % (
                r.get("id", "-"), ",".join(missing)))
        lines.append("ALERT|%s|%s|status=%s|owner=%s|deadline=%s|next=%s|what=%s|where=%s|reason=%s|cycle=%s" % (
            r.get("id", "-"), r.get("kind", "-"), fields["status"], fields["owner"],
            fields["deadline"], fields["next"], r.get("what", "-"), r.get("where", "-"),
            r.get("reason", "-"), r.get("cycle", "-")))
    header = "ALERTS outbox at=%s open=%d lines=%d" % (
        iso(now_local()), len(open_rows), len(lines))
    if len(open_rows) != len(lines):
        raise ValueError("OUTBOX_COUNT_MISMATCH open=%d lines=%d" % (len(open_rows), len(lines)))
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        f.write(header + "\n")
        for line in lines:
            f.write(line + "\n")
    os.replace(tmp, path)
    return len(lines)


def persist_alerts(cfg, tree, rows):
    path, _ = load_alerts(cfg, tree)
    save_alerts(path, rows)
    out = os.path.join(tree, cfg.get("alerts_outbox", "tools/mutammim_alerts_outbox.md"))
    return render_outbox(out, rows)


def raise_alert(cfg, tree, kind, what, where, owner, next_step, cycle, reason=""):
    """٤٣-٤٨: إنذار بأربعة حقول، بحالة ومالك، وبيتكرر تلقائيًا لو لسه مفتوح."""
    path, rows = load_alerts(cfg, tree)
    key = (kind, where)
    for r in rows:
        if (r.get("kind"), r.get("where")) == key:
            if r.get("state") in ("OPEN", "INCOMPLETE"):
                return r["id"]                  # مفتوح بالفعل
            # كان مقفول والبوابة حمرا تاني: يتفتح بنفس المعرّف مش صف جديد
            r.update({"state": "OPEN", "ts": iso(now_local()), "cycle": str(cycle),
                      "what": what, "reason": reason or r.get("reason", ""),
                      "next_step": next_step or r.get("next_step", ""), "proof": "",
                      "deadline": iso(now_local() + datetime.timedelta(
                          minutes=int(cfg.get("default_deadline_minutes", 180)))),
                      "reopen": str(int(r.get("reopen") or 0) + 1)})
            persist_alerts(cfg, tree, rows)
            return r["id"]
    nid = "A-%03d" % (len(rows) + 1)
    state = "OPEN" if (next_step or "").strip() else "INCOMPLETE"
    rows.append({"id": nid, "ts": iso(now_local()), "cycle": str(cycle), "kind": kind,
                 "what": what, "where": where, "owner": owner or "-",
                 "next_step": next_step or "", "state": state, "proof": "",
                 "deadline": iso(now_local() + datetime.timedelta(
                     minutes=int(cfg.get("default_deadline_minutes", 180)))),
                 "reason": reason or "غير مسبب بعد"})
    persist_alerts(cfg, tree, rows)
    return nid


def cmd_alerts(args, cfg):
    path, rows = load_alerts(cfg, args.tree)
    op = [r for r in rows if r["state"] == "OPEN"]
    inc = [r for r in rows if r["state"] == "INCOMPLETE"]
    done = [r for r in rows if r["state"] == "HANDLED"]
    print("ALERTS total=%d open=%d incomplete=%d handled=%d" % (len(rows), len(op), len(inc), len(done)))
    for r in op + inc:
        print("ALERT|%s|%s|where=%s|owner=%s|deadline=%s|reason=%s|next=%s|state=%s" % (
            r["id"], r["kind"], r["where"], r["owner"], r.get("deadline", "-"),
            r.get("reason", "-"), r["next_step"] or "-", r["state"]))
    print("ALERTS_OPEN=%d ALERTS_INCOMPLETE=%d" % (len(op), len(inc)))
    # الافتراضي زي ما هو (إنذار مفتوح = خروج غير صفر). --report-only للرنر: الإنذار المفتوح
    # إشارة على المشروع مش عطل في الآلة، ومينفعش يمنع الخطوات اللي بعده (علم الإيقاف).
    if getattr(args, "report_only", False):
        return 0
    return 1 if (op or inc) else 0


def cmd_alert_close(args, cfg):
    path, rows = load_alerts(cfg, args.tree)
    for r in rows:
        if r["id"] == args.id:
            proof = (args.proof or "").strip()
            reason = (getattr(args, "reason", "") or "").strip()
            if not reason:
                print("ALERT_CLOSE id=%s result=REFUSED code=NO_REASON" % args.id)
                return 1
            if not proof or ("=" not in proof and "verified" not in proof):
                print("ALERT_CLOSE id=%s result=REFUSED code=NO_MEASURED_PROOF" % args.id)
                return 1
            r["state"] = "HANDLED"
            r["proof"] = proof
            r["reason"] = reason
            persist_alerts(cfg, args.tree, rows)
            print("ALERT_CLOSE id=%s result=HANDLED proof=%s" % (args.id, proof))
            return 0
    print("ALERT_CLOSE id=%s result=NOT_FOUND" % args.id)
    return 2


def cmd_read_outbox(args, cfg):
    """قارئ الـoutbox — مش مُرسِل.

    2026-12-14 (قرار main): الأداة ممنوعة توصّل لمحمد بنفسها (صفر مسار إرسال، وده مقصود).
    فالـoutbox ملف **بيقراه وكيل** — هو اللي يقرر إيه يوصل. الأمر ده بيرجّع الإنذارات بحالتها
    (open/acked/handled) ومالكها ومهلتها وكام دقيقة فاتت، عشان اللي بيقرا يقدر يعمل حاجة.
    """
    path, rows = load_alerts(cfg, args.tree)
    now = now_local()
    out = []
    for r in rows:
        st = (r.get("state") or "").strip() or "OPEN"
        dl = parse_dt(r.get("deadline") or "")
        od = int((now - dl).total_seconds() // 60) if (dl and now > dl) else 0
        out.append({"id": r.get("id"), "kind": r.get("kind"), "state": st,
                    "owner": r.get("owner"), "deadline": r.get("deadline"),
                    "overdue_minutes": od, "what": r.get("what"),
                    "next_step": r.get("next_step"), "proof": r.get("proof")})
    live = [a for a in out if a["state"] in ("OPEN", "INCOMPLETE")]
    for a in out:                      # إقرار = حد شاف، مش إقفال: بيفضل في open
        pr = a.get("proof") or ""
        a["acked_by"] = pr.split("acked_by=")[1].split(" ")[0] if "acked_by=" in pr else None
    acked = [a for a in live if a.get("acked_by")]
    od_total = sum(a["overdue_minutes"] for a in live)
    if getattr(args, "json", False):
        print(json.dumps({"path": os.path.relpath(path, args.tree), "total": len(out),
                          "open": len(live), "acked": len(acked),
                          "overdue_minutes_total": od_total, "alerts": out},
                         ensure_ascii=False, indent=1))
    else:
        lines = ["ALERT id=%s kind=%s state=%s acked_by=%s owner=%s deadline=%s overdue_min=%d next=%s" % (
            a["id"], a["kind"], a["state"], a.get("acked_by") or "-", a["owner"],
            a["deadline"], a["overdue_minutes"], (a["next_step"] or "")[:80]) for a in live]
        print("OUTBOX total=%d open=%d acked=%d overdue_min=%d" % (
            len(out), len(lines), len(acked), od_total))
        for ln in lines:
            print(ln)
    return 0


def cmd_alert_ack(args, cfg):
    """إقرار إن وكيل شاف الإنذار — بيسجّل مين وامتى، ومش بيقلّل العدّاد.

    2026-12-14: قرار main «العدّاد يتصلّح بالشغل». فالإقرار مش بينزّل state ولا بيشيل
    الإنذار من قايمة open؛ بيكتب acked_by=<مين> في عمود proof، والإنذار بيفضل OPEN
    لحد ما يتقفل بدليل مقيس بـalert-close. عشان كده open_count عمره ما يقل بإقرار.
    """
    path, rows = load_alerts(cfg, args.tree)
    for r in rows:
        if r.get("id") == args.id:
            who = (args.by or "").strip()
            if not who:
                print("ALERT_ACK id=%s result=REFUSED code=NO_ACKER" % args.id)
                return 1
            prev = (r.get("proof") or "").strip()
            if "acked_by=" + who in prev:
                print("ALERT_ACK id=%s result=ALREADY_ACKED by=%s state=%s" % (
                    args.id, who, r.get("state")))
                return 0
            r["proof"] = (prev + "; " if prev else "") + "acked_by=%s at=%s" % (who, iso(now_local()))
            persist_alerts(cfg, args.tree, rows)
            print("ALERT_ACK id=%s result=ACKED by=%s state=%s open_unchanged=1" % (
                args.id, who, r.get("state")))
            return 0
    print("ALERT_ACK id=%s result=NOT_FOUND" % args.id)
    return 2


def cmd_alert_assign(args, cfg):
    path, rows = load_alerts(cfg, args.tree)
    for r in rows:
        if r["id"] == args.id:
            if args.owner:
                r["owner"] = args.owner
            if args.deadline:
                r["deadline"] = args.deadline
            if args.reason:
                r["reason"] = args.reason
            if args.next_step:
                r["next_step"] = args.next_step
            if not (r.get("next_step") or "").strip():
                r["state"] = "INCOMPLETE"
            persist_alerts(cfg, args.tree, rows)
            print("ALERT_ASSIGN id=%s owner=%s deadline=%s state=%s" % (
                r["id"], r["owner"], r.get("deadline", "-"), r["state"]))
            return 0
    print("ALERT_ASSIGN id=%s result=NOT_FOUND" % args.id)
    return 2


def cmd_can_push(args, cfg):
    """٣٤: سلطة الإيقاف — أي دفع/تسليم بيتوقف لو شرط فشل، بلا استئذان."""
    flag = os.path.join(args.tree, cfg.get("stop_flag", "tools/mutammim_stop.flag"))
    if os.path.exists(flag):
        reason = open(flag, encoding="utf-8").read().strip()
        print("PUSH=STOP %s" % reason)
        return 0 if getattr(args, "report_only", False) else 1
    _, alerts = load_alerts(cfg, args.tree)
    active = [r for r in alerts if r.get("state") in ("OPEN", "INCOMPLETE")]
    if active:
        print("PUSH=STOP OPEN_ALERTS=%d ids=%s" % (
            len(active), ",".join(r["id"] for r in active)))
        return 0 if getattr(args, "report_only", False) else 1
    print("PUSH=ALLOW")
    return 0


def cmd_heartbeat(args, cfg):
    path = os.path.join(args.tree, cfg.get("heartbeat", "tools/mutammim_heartbeat.txt"))
    with open(path, "w", encoding="utf-8") as f:
        f.write(iso(now_local()))
    print("HEARTBEAT at=%s" % iso(now_local()))
    return 0


SWALLOW_PATTERNS = [
    ("|| true", "بيبلع الفشل"),
    ("|| echo", "بيبلع الفشل ويكمّل"),
    ("set +e", "بيوقف -e فبيبلع كود الخروج"),
    ("continue-on-error", "بيحوّل الخطوة الحمرا لخضرا"),
    ("2>/dev/null", "بيخبي رسالة الفشل"),
]


def lint_swallow(paths):
    """G169: أي بلوك بيقيس ومش بيفشل = عيب. بيرجع قائمة (ملف:سطر, النمط, السبب)."""
    bad = []
    for path in paths:
        if not os.path.exists(path):
            continue
        for i, line in enumerate(open(path, encoding="utf-8", errors="ignore"), 1):
            if line.strip().startswith("#"):
                continue
            for pat, why in SWALLOW_PATTERNS:
                if pat in line:
                    bad.append(("%s:%d" % (path, i), pat, why))
    return bad


def cmd_lint(args, cfg):
    paths = [os.path.join(args.tree, p) for p in cfg.get("lint_paths", [
        ".github/workflows/mutammim.yml", ".github/workflows/mutammim-daily.yml",
        "tools/mutammim_daemon.sh"])]
    bad = lint_swallow(paths)
    print("LINT files=%d violations=%d" % (len(paths), len(bad)))
    for loc, pat, why in bad:
        print("LINT_FAIL at=%s pattern=%s why=%s" % (loc, pat, why))
    return 0 if not bad else 1


def cmd_decisions(args, cfg):
    """٣٠: كل قرار بسببه وبديله؛ الناقص بيتسمّى، ومفيش تعبئة بالتخمين."""
    rows = read_tsv(os.path.join(args.tree, cfg.get("decisions", "tools/DECISIONS.tsv")))
    def missing(r):
        return [c for c in ("reason", "rejected", "evidence")
                if not (r.get(c) or "").strip()]
    bad = [r for r in rows if missing(r)]
    print("DECISIONS total=%d complete=%d incomplete=%d" % (
        len(rows), len(rows) - len(bad), len(bad)))
    for r in bad:
        print("DECISION_INCOMPLETE id=%s missing=%s text=%s" % (
            r.get("id", "?"), ",".join(missing(r)), (r.get("decision") or "")[:70]))
    return 0 if not bad else 1


def cmd_decision_set(args, cfg):
    path = os.path.join(args.tree, cfg.get("decisions", "tools/DECISIONS.tsv"))
    rows = read_tsv(path)
    cols = ["id", "decision", "reason", "rejected", "owner", "cycle"]
    hit = [r for r in rows if r.get("id") == args.id]
    if not hit:
        print("DECISION_SET id=%s result=NOT_FOUND" % args.id)
        return 2
    hit[0]["reason"] = args.reason
    hit[0]["rejected"] = args.rejected
    if getattr(args, "evidence", ""):
        hit[0]["evidence"] = args.evidence
    with open(path, "w", encoding="utf-8") as f:
        f.write("\t".join(cols) + "\n")
        for r in rows:
            f.write("\t".join(str(r.get(c, "")).replace("\t", " ") for c in cols) + "\n")
    print("DECISION_SET id=%s result=OK" % args.id)
    return 0


def cmd_alerts_check(args, cfg):
    """بوابة الـoutbox: الترويسة والعدّاد والأربعة حقول لازم يطابقوا السجل.
    بوابة على الآلة — بتفشل لما الكاتب يسيب لقطة قديمة أو حقل ناقص، مش لما يبقى فيه إنذار مفتوح."""
    path, rows = load_alerts(cfg, args.tree)
    out = os.path.join(args.tree, cfg.get("alerts_outbox", "tools/mutammim_alerts_outbox.md"))
    bad = []
    open_rows = [r for r in rows if (r.get("state") or "") in ("OPEN", "INCOMPLETE")]
    for r in open_rows:
        for col in ("owner", "deadline"):
            if not (r.get(col) or "").strip():
                bad.append("FIELD_MISSING id=%s field=%s" % (r["id"], col))
        if not (r.get("next_step") or "").strip() and (r.get("state") or "") == "OPEN":
            bad.append("NEXT_STEP_MISSING id=%s" % r["id"])
    body = ""
    if not os.path.exists(out):
        bad.append("OUTBOX_MISSING path=%s" % out)
    else:
        body = open(out, encoding="utf-8").read()
    head = body.splitlines()[0] if body else ""
    alert_lines = [l for l in body.splitlines() if l.startswith("ALERT|")]
    m = re.search(r"\bopen=(\d+)", head)
    declared = int(m.group(1)) if m else None
    if declared is None:
        bad.append("OUTBOX_HEADER_NO_COUNT")
    elif declared != len(alert_lines):
        bad.append("OUTBOX_COUNT_MISMATCH declared=%d lines=%d" % (declared, len(alert_lines)))
    if len(open_rows) != len(alert_lines):
        bad.append("OUTBOX_STALE alerts_open=%d outbox_lines=%d" % (len(open_rows), len(alert_lines)))
    for line in alert_lines:
        for key in ("status=", "owner=", "deadline=", "next="):
            if key not in line:
                bad.append("OUTBOX_FIELD_MISSING line=%s field=%s" % (line.split("|")[1], key))
    print("ALERTS_CHECK open=%d outbox_lines=%d declared=%s violations=%d" % (
        len(open_rows), len(alert_lines), declared, len(bad)))
    for b in bad[:40]:
        print("ALERTS_CHECK_FAIL %s" % b)
    return 0 if not bad else 1


def cmd_owners(args, cfg):
    path, roles, stale = load_owners(cfg, args.tree)
    _, arows = load_alerts(cfg, args.tree)
    op = [r for r in arows if (r.get("state") or "") in ("OPEN", "INCOMPLETE")]

    def _live(r):
        aid, ok = resolve_owner(r.get("owner"), roles)
        return ok and (aid != "main" or "main" in roles)

    resolved = [r for r in op if _live(r)]
    state = "PRESENT" if os.path.exists(path) else "MISSING"
    print("OWNERS file=%s path=%s roles=%d stale=%d open_alerts=%d owners_resolved=%d/%d" % (
        state, os.path.relpath(path, args.tree), len(roles), stale, len(op),
        len(resolved), len(op)))
    for role, aid in sorted(roles.items()):
        print("OWNER role=%s agent_id=%s" % (role, aid))
    for name in sorted({(r.get("owner") or "-") for r in op if not _live(r)}):
        aid, ok = resolve_owner(name, roles)
        print("OWNER_UNRESOLVED name=%s -> %s%s" % (
            name, aid, "" if ok else " (مش في الملف ولا ملقّب بدور موجود)"))
    # 2026-12-14 (قرار main): المالك لازم يتحلّ لوكيل حقيقي في ملف الأدوار أو main.
    # عدّاد على البنود نفسها، مش على الإنذارات: resolved · to_main · unknown (لازم ٠).
    _rows = [r for led in load_ledgers(cfg, args.tree) for r in led.rows]
    _open = [r for r in _rows if (r.get("status") or "").strip().upper() in OPEN_STATES]
    _res = _main = _unk = 0
    for r in _open:
        aid, ok = resolve_owner(r.get("owner"), roles)
        if aid == "main":
            _main += 1
        elif ok and aid in roles.values():
            _res += 1
        else:
            _unk += 1
    print("OWNERS_RESOLVED=%d OWNERS_TO_MAIN=%d OWNERS_UNKNOWN=%d rows=%d" % (
        _res, _main, _unk, len(_open)))
    for name in sorted({(r.get("owner") or "-") for r in _open
                        if resolve_owner(r.get("owner"), roles)[0] not in roles.values()
                        and resolve_owner(r.get("owner"), roles)[0] != "main"}):
        print("OWNER_UNKNOWN name=%s" % name)
    return 0 if _unk == 0 else 1


def cmd_due(args, cfg):
    """P01 على الحقيقة: دورة واحدة كل cycle_interval_minutes على الأكثر.
    الكرون في هذا الريبو صفر تشغيل مجدول، فالمشغّل العملي push — والبوابة دي بتمنع العاصفة."""
    try:
        if getattr(args, "state_json", ""):
            st = load_json(args.state_json, default={}) or {}
        else:
            st = load_state(cfg, args.tree)
        hist = st.get("history") or []
    except BaseException as exc:
        print("DUE=1 reason=state_unreadable detail=%s" % exc.__class__.__name__)
        return 0
    interval = int(cfg.get("cycle_interval_minutes", 15))
    last = parse_dt(hist[-1].get("at")) if hist else None
    if last is None:
        print("DUE=1 reason=no_history interval=%d" % interval)
        return 0
    now = now_local()
    if last.tzinfo is None:
        last = last.replace(tzinfo=now.tzinfo)
    age = (now - last).total_seconds() / 60.0
    if age >= interval:
        print("DUE=1 age_min=%.1f interval=%d" % (age, interval))
        return 0
    print("DUE=0 age_min=%.1f interval=%d" % (age, interval))
    return 1


DATA_PROPS = ("P02", "P47")


def props_data(cfg, tree):
    """P02 وP47 على الملفات الحقيقية مش على الكود."""
    out = []
    rows = [r for l in load_ledgers(cfg, tree) for r in l.rows]
    no_owner = [r["id"] for r in rows if not (r.get("owner") or "").strip()]
    no_dl = [r["id"] for r in rows if not (r.get("deadline") or "").strip()]
    out.append(("P02", {"rows": len(rows), "missing_owner": len(no_owner),
                        "missing_deadline": len(no_dl)}, no_dl[:5] + no_owner[:5]))
    outbox = os.path.join(tree, cfg.get("alerts_outbox", "tools/mutammim_alerts_outbox.md"))
    body = open(outbox, encoding="utf-8").read() if os.path.exists(outbox) else ""
    lines = [l for l in body.splitlines() if l.startswith("ALERT|")]
    bad = []
    for l in lines:
        miss = [k for k in ("status=", "owner=", "deadline=", "next=") if k not in l]
        if miss:
            bad.append("%s:%s" % (l.split("|")[1], ",".join(miss)))
    out.append(("P47", {"outbox_lines": len(lines), "lines_missing_fields": len(bad)}, bad[:5]))
    return out


def cmd_props(args, cfg):
    """٣٢+٣٦: كل خاصية ببوابة مقيسة؛ خاصية بلا بوابة = مش موجودة وتتسمّى."""
    reg = read_tsv(os.path.join(args.tree, cfg.get("properties", "tools/PROPERTIES.tsv")))
    if not reg:
        print("PROPS total=0 gated=0 missing=0 unmeasured=0")
        print("PROP_MISSING id=ALL name=ملف الخواص مش موجود")
        return 1
    suite = os.path.join(args.tree, "tools/test_mutammim.py")
    passed = set()
    if os.path.exists(suite):
        p = subprocess.run([sys.executable, suite], capture_output=True, text=True, timeout=1800)
        passed = set(re.findall(r"^PASS (\w+)", p.stdout, re.M))
    missing, unmeasured = [], []
    for r in reg:
        g = (r.get("gate") or "").strip()
        cn = (r.get("canary") or "").strip()
        if not g:
            missing.append((r.get("id"), (r.get("property") or "")[:60]))
        elif not cn:
            unmeasured.append((r.get("id"), "NO_CANARY"))
        elif g not in passed or cn not in passed:
            unmeasured.append((r.get("id"), g if g not in passed else cn))
    frozen = int(cfg.get("properties_frozen", 0) or 0)
    drift = 0 if not frozen or len(reg) == frozen else len(reg) - frozen
    if drift:
        print("PROPS_DRIFT frozen=%d actual=%d" % (frozen, len(reg)))
    print("PROPS total=%d gated=%d missing=%d unmeasured=%d" % (
        len(reg), len(reg) - len(missing) - len(unmeasured), len(missing), len(unmeasured)))
    for i, n in missing:
        print("PROP_MISSING id=%s name=%s" % (i, n))
    for i, g in unmeasured:
        print("PROP_UNMEASURED id=%s gate=%s" % (i, g))
    data_fail = 0
    for pid, nums, sample in props_data(cfg, args.tree):
        bad = any(v for k, v in nums.items() if k.startswith("missing") or k.startswith("lines_missing"))
        print("PROP_DATA id=%s %s verdict=%s%s" % (
            pid, " ".join("%s=%s" % (k, v) for k, v in nums.items()),
            "FAIL" if bad else "PASS", (" sample=" + ",".join(sample)) if bad else ""))
        if bad:
            data_fail += 1
    return 0 if not missing and not unmeasured and not drift and not data_fail else 1


def cmd_daily(args, cfg):
    """٣٥: تقرير واحد في اليوم — رقم الإنجاز والوقت الضايع والبنود المفتوحة بمالكيها."""
    st = load_state(cfg, args.tree)
    ledgers = load_ledgers(cfg, args.tree)
    rows = [r for l in ledgers for r in l.rows]
    hist = st.get("history", [])
    last = hist[-1] if hist else {"rate": 0, "total": 0, "closed": 0, "at": "-", "verdict": "-"}
    dp = {"wasted_minutes": 0}
    open_rows = [r for r in rows if r["status"] in ("OPEN", "FAIL", "HOLD", "BLOCKED", "NEEDS_DECISION")]
    by_owner = {}
    for r in open_rows:
        by_owner.setdefault(r["owner"] or "-", []).append(r["id"])
    path = os.path.join(args.tree, cfg.get("daily", "tools/mutammim_daily.md"))
    with open(path, "w", encoding="utf-8") as f:
        f.write("DAILY at=%s\n" % iso(now_local()))
        f.write("RATE closed=%d total=%d rate=%.2f verdict=%s\n" % (
            last.get("closed", 0), last.get("total", 0), last.get("rate", 0), last.get("verdict", "-")))
        f.write("WASTE minutes=%s target=0 cycles=%d\n" % (
            st.get("last_wasted_minutes", 0), len(hist)))
        f.write("OPEN total=%d owners=%d\n" % (len(open_rows), len(by_owner)))
        for o, ids in sorted(by_owner.items()):
            f.write("OPEN_BY_OWNER owner=%s items=%d ids=%s\n" % (o, len(ids), ",".join(ids[:12])))
    print("DAILY wrote=%s open=%d owners=%d rate=%.2f" % (path, len(open_rows), len(by_owner), last.get("rate", 0)))
    return 0


def main(argv=None):
    ap = argparse.ArgumentParser(prog="mutammim")
    ap.add_argument("--tree", default=".")
    ap.add_argument("--config", default=None)
    sub = ap.add_subparsers(dest="cmd", required=True)

    subs = []
    p = sub.add_parser("cycle"); p.add_argument("--now", default=None); p.add_argument("--json", action="store_true")
    subs.append(p)
    p = sub.add_parser("verify"); p.add_argument("--id", required=True)
    p.add_argument("--ledger", default="tools/DEFECTS.tsv")
    subs.append(p)
    subs.append(sub.add_parser("gate"))
    p = sub.add_parser("deliver"); p.add_argument("--report-only", dest="report_only", action="store_true")
    subs.append(p)
    subs.append(sub.add_parser("status"))
    subs.append(sub.add_parser("props"))
    subs.append(sub.add_parser("decisions"))
    subs.append(sub.add_parser("lint"))
    p = sub.add_parser("decision-set"); p.add_argument("--id", required=True)
    p.add_argument("--reason", required=True); p.add_argument("--rejected", required=True)
    p.add_argument("--evidence", default="")
    subs.append(p)
    p = sub.add_parser("can-push"); p.add_argument("--report-only", dest="report_only", action="store_true")
    subs.append(p)
    subs.append(sub.add_parser("heartbeat"))
    subs.append(sub.add_parser("daily"))
    p = sub.add_parser("alerts"); p.add_argument("--report-only", dest="report_only", action="store_true")
    subs.append(p)
    subs.append(sub.add_parser("alerts-check"))
    subs.append(sub.add_parser("owners"))
    p = sub.add_parser("read-outbox"); p.add_argument("--json", action="store_true"); subs.append(p)
    p = sub.add_parser("alert-ack"); p.add_argument("--id", required=True)
    p.add_argument("--by", default=""); subs.append(p)
    p = sub.add_parser("due"); p.add_argument("--state-json", dest="state_json", default="")
    subs.append(p)
    p = sub.add_parser("alert-close"); p.add_argument("--id", required=True)
    p.add_argument("--proof", default=""); p.add_argument("--reason", default=""); subs.append(p)
    p = sub.add_parser("alert-assign"); p.add_argument("--id", required=True)
    p.add_argument("--owner", default=""); p.add_argument("--deadline", default="")
    p.add_argument("--reason", default=""); p.add_argument("--next-step", dest="next_step", default="")
    subs.append(p)
    p = sub.add_parser("sync-todos"); p.add_argument("--from-json", required=True)
    p.add_argument("--default-owner", default="main")
    subs.append(p)
    for sp in subs:                       # --tree مقبول قبل الأمر أو بعده
        sp.add_argument("--tree", dest="tree2", default=None)

    if argv is None:
        argv = sys.argv[1:]
    if "--read-outbox" in argv:      # 2026-12-14: الصيغة المطلوبة بالحرف `mutammim.py --read-outbox --json`
        argv = [a for a in argv if a != "--read-outbox"]
        i = argv.index("--json") if "--json" in argv else len(argv)
        argv = argv[:i] + ["read-outbox"] + argv[i:]
    args = ap.parse_args(argv)
    if getattr(args, "tree2", None):
        args.tree = args.tree2
    args.tree = os.path.abspath(args.tree)
    cfg_path = args.config or os.path.join(args.tree, "tools/mutammim.json")
    cfg = load_json(cfg_path, default=None)
    if cfg is None:
        print("MUTAMMIM config missing: %s" % cfg_path)
        return 3
    return {"cycle": cmd_cycle, "verify": cmd_verify, "gate": cmd_gate,
            "deliver": cmd_deliver, "status": cmd_status,
            "sync-todos": cmd_sync_todos, "props": cmd_props,
            "decisions": cmd_decisions, "decision-set": cmd_decision_set,
            "lint": cmd_lint,
            "can-push": cmd_can_push, "heartbeat": cmd_heartbeat,
            "daily": cmd_daily, "alerts": cmd_alerts,
            "alerts-check": cmd_alerts_check, "owners": cmd_owners, "due": cmd_due,
            "alert-close": cmd_alert_close,
            "read-outbox": cmd_read_outbox, "alert-ack": cmd_alert_ack,
            "alert-assign": cmd_alert_assign}[args.cmd](args, cfg)


if __name__ == "__main__":
    sys.exit(main())
