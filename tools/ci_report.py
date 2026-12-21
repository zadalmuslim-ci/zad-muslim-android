#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يكتب تقرير رن صغير (JSON) في ci/reports/ على فرع `ci/reports` — قراءة بلا توكن.

2026-12-21 (أمر main): كل رقم محتاج توكن عشان يتقري = غلط في التصميم. الـCI بيكتب نتيجته
في الشجرة على فرع مخصص، وأي حد بيعمل `git fetch origin ci/reports` بيقراها بلا صلاحيات.
الملفات كيلوبايتات: أرقام وحالات، مش لوجات ومش أسرار.

  python3 tools/ci_report.py --kind selftest --out /tmp/selftest_report.json
"""
import argparse
import json
import os
import re
import subprocess
import sys


def _git(*a):
    try:
        return subprocess.run(["git"] + list(a), capture_output=True, text=True, timeout=30).stdout.strip()
    except Exception:
        return ""


def _utc_now():
    """2026-12-21 (أمر main): written_at كان بيطلع فاضى، والبوابات بقت ترفض تقرير بلا وقت."""
    try:
        import datetime
        return datetime.datetime.now(datetime.timezone.utc).isoformat()
    except Exception:
        return ""


def collect(kind):
    sha = os.environ.get("GITHUB_SHA") or _git("rev-parse", "HEAD")
    run_id = os.environ.get("GITHUB_RUN_ID", "")
    d = {"kind": kind, "sha": sha, "run_id": run_id,
         "workflow": os.environ.get("GITHUB_WORKFLOW", ""),
         "job": os.environ.get("GITHUB_JOB", ""),
         "written_at": os.environ.get("REPORT_AT") or _utc_now()}
    for f in ("selftest-shard-1.log", "selftest-merge.log", "app-tests-summary.txt", "index.log"):
        p = os.path.join(os.environ.get("GITHUB_WORKSPACE", "."), f)
        if not os.path.isfile(p):
            continue
        try:
            txt = open(p, encoding="utf-8", errors="replace").read()
        except Exception:
            continue
        m = re.search(r"SELFTEST_BUCKETS SHARD=(\S+) MISSED=(\d+) BROKEN=(\d+) فوتت_مسموح=(\d+) أحمر_دائم=(\S+)", txt)
        if m:
            d["buckets"] = {"shard": m.group(1), "missed": int(m.group(2)), "broken": int(m.group(3)),
                            "allowed_miss": int(m.group(4)), "always_red": m.group(5)}
        m2 = re.search(r"SELFTEST_SHARDS_SEEN=(\d+)/(\S+)", txt)
        if m2:
            d["shards_seen"] = {"seen": int(m2.group(1)), "expected": m2.group(2)}
        m3 = re.search(r"INDEX_GZIP=(\d+)", txt)
        if m3:
            d["index_gzip_bytes"] = int(m3.group(1))
    return d


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("--kind", required=True)
    ap.add_argument("--out", required=True)
    a = ap.parse_args(argv)
    d = collect(a.kind)
    os.makedirs(os.path.dirname(a.out) or ".", exist_ok=True)
    json.dump(d, open(a.out, "w", encoding="utf-8"), ensure_ascii=False, indent=1, sort_keys=True)
    print("REPORT " + a.out + " " + json.dumps(d, ensure_ascii=False)[:200])
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
