#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""ci_failure_log.py — يكتب آخر سطور لوج الجوب في ملف صغير، عشان الفشل يتقري بلا توكن.

ليه (main، ٢١ ديسمبر ٢٠٢٦): كل مرة جوب يفشل كنا محتاجين توكن عشان نقرا الـlog،
والتوكن بيتعمل بالمتشعب وبيتمسح بعد كل دفة — اتضاع ٣ توكنات في يوم واحد على القراءة بس.
الملف ده بيتكتب من جوه الجوب اللي فشل، وبينتشر على فرع `ci/reports` زي باقي التقارير،
فأي حد بيعمل `git fetch origin ci/reports` بيقرا سبب الفشل بلا صلاحيات.

القاعدة: الأداة دي مايفشلش الجوب أبدًا. لو اللوج مش موجود بتكتب السطر ده صريح،
عشان الصمت مايبقاش شبه النجاح.
"""
import argparse
import os
import sys

TAIL_DEFAULT = 50


def tail_lines(path, n):
    try:
        with open(path, encoding="utf-8", errors="replace") as fh:
            lines = fh.read().splitlines()
    except FileNotFoundError:
        return None
    except Exception as e:
        return ["FAILURE_LOG_ERROR: اللوج مش مقروء (%s)" % e.__class__.__name__]
    return lines[-n:] if n > 0 else lines


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument("--log", default="build.log", help="مسار لوج الجوب (افتراضي build.log)")
    ap.add_argument("--out", default="ci/reports/failure.log")
    ap.add_argument("--tail", type=int, default=TAIL_DEFAULT)
    ap.add_argument("--label", default="", help="اسم الخطوة أو الجوب الفاشل")
    args = ap.parse_args(argv)

    env = os.environ
    head = [
        "# failure.log — آخر %d سطر من لوج جوب فشل" % args.tail,
        "sha: %s" % (env.get("GITHUB_SHA") or ""),
        "run_id: %s" % (env.get("GITHUB_RUN_ID") or ""),
        "workflow: %s" % (env.get("GITHUB_WORKFLOW") or ""),
        "job: %s" % (env.get("GITHUB_JOB") or ""),
        "step: %s" % (args.label or ""),
        "log: %s" % args.log,
        "",
    ]
    body = tail_lines(args.log, args.tail)
    if body is None or not body:
        # 2026-12-21 (أمر main): «مفيش لوج» مش تشخيص. الخطوة اللي بتفشل قبل ما تكتب لوجها
        # بتسيب الجوب أعمى. بنجرّب كل لوج معروف في مساحة العمل، وبنكتب أي ملفات
        # build/ci*.json موجودة، وبنسمّي كل مسار جرّبناه — عشان السبب يتقري بلا توكن.
        why = ("FAILURE_LOG_ERROR: مفيش لوج على المسار %s — الفشل حصل قبل ما اللوج يتكتب" % args.log
               if body is None else "FAILURE_LOG_ERROR: اللوج فاضي (%s) — صمت مش نجاح" % args.log)
        body = [why, "", "LOG_CANDIDATES:"]
        seen = 0
        for cand in ("compile-unittest.log", "build.log", "gradle.log", "app-tests-summary.txt"):
            got = tail_lines(cand, args.tail)
            body.append("  %-28s %s" % (cand, "موجود" if got else "مش موجود"))
            if got:
                seen += 1
                body.append("  --- %s ---" % cand)
                body.extend("  " + l for l in got)
        if not seen:
            body.append("  (مفيش أي لوج اتولد في مساحة العمل)")
        body += ["", "GATE_LINE: step=%s exit=%s sha=%s run=%s" % (
            args.label or "", env.get("FAILURE_EXIT", "?"),
            env.get("GITHUB_SHA") or "", env.get("GITHUB_RUN_ID") or "")]

    out = args.out
    d = os.path.dirname(out)
    if d:
        os.makedirs(d, exist_ok=True)
    try:
        with open(out, "w", encoding="utf-8") as fh:
            fh.write("\n".join(head + body) + "\n")
    except Exception as e:
        print("FAILURE_LOG_ERROR: مش قادر أكتب %s (%s)" % (out, e.__class__.__name__))
        return 0
    print("failure log written: %s (%d lines)" % (out, len(body)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
