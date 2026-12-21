#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""canary_harness.py — هيكل واحد لكل «كاناري بوابة».

**القاعدة (GATE_RULE.md، بند ٣):** رقم من بوابة ما اتحققتش من كاناري بيتعامل معاه كأنه مش موجود.
والكاناري الصح = عطل مزروع **لازم** البوابة تمسكه، وحالة نظيفة **لازم** تعدّي. البوابة اللي
بتزرع العطل بإيدها جوه قايمة الأخطاء وبتقول «شوف، حمرّت» مش متحقَّقة: هي بس بتطبع FAIL.

كود الخروج: ٠ = كل حالة طلعت زي المتوقع · ١ = فيه حالة فوّتت (البوابة مش بتقيس اللي بتقوله).

    from canary_harness import run
    sys.exit(run("G501", [
        ("قايمتان مختلفتان ⇒ FAIL", False, lambda: check(mismatched)),
        ("قايمتان متطابقتان ⇒ PASS", True, lambda: check(clean)),
    ]))

كل حالة بترجّع `(ok, msg)` زي بوابات الشجرة، أو `True/False`. `None` (يعني N/A) بيتعامل
عليه إنه **فوّت**: بوابة مش قادرة تقيس عطل مزروع مش بوابة.
"""
import sys


def run(gid, cases, out=None):
    out = out or (lambda s: sys.stdout.write(s + "\n"))
    missed = []
    for label, want_ok, fn in cases:
        try:
            r = fn()
        except Exception as e:                     # انهيار = فوّت، مش PASS
            r = (None, "%s: %s" % (type(e).__name__, e))
        if isinstance(r, tuple):
            ok = r[0]
            msg = r[1] if len(r) > 1 else ""
        else:
            ok, msg = r, ""
        hit = ok is want_ok
        out("  %-52s %s%s" % (label, "OK" if hit else "MISS",
                              "" if hit else " — %s" % (str(msg)[:160],)))
        if not hit:
            missed.append(label)
    out("CANARY %s %d/%d%s" % (gid, len(cases) - len(missed), len(cases),
                               "" if not missed else " — فوّتت: " + " · ".join(missed)))
    return 0 if not missed else 1
