#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""جرد الكاناري: كل مُعرِّف بوابة · عنده عطل مزروع ولا لأ · مالك ملفه · والبوابة أمسكت العطل ولا فوّتته.

ليه (طلب main 2026-12-13): «١٧٠ مُعرِّف بوابة بس ٥٣ ملف فيه canary» — الرقم الصح مش عدد ملفات،
هو **كل بوابة**: البوابة اللي مالهاش عطل مزروع مش متحقَّقة، واللي عطلها بيعدّي **ميتة**.
البوابة الميتة أخطر من غياب البوابة: بتطبع PASS فتبني ثقة كاذبة.

المصدر الوحيد للحقيقة هو `tools/gates.py --selftest`: بيزرع عطل لكل بوابة في `CANARY` ويطبع
`{gid} أمسكت/فوتت [fname]`. الملف ده بيقرا المخرَج ده وبيحوّله جدول، مش بيعدّ من الذاكرة.

الاستخدام:
    python3 tools/gate_canary_ledger.py [root] [--out tools/GATE_CANARY_LEDGER.tsv] [--log FILE]
كود الخروج: ٠ = كل بوابة متحقَّقة وأمسكت · ١ = فيه ميتة أو بلا عطل · ٢ = السيلفتست نفسه ما اشتغلش
"""
import importlib.util
import os
import re
import subprocess
import sys

def load_gates(root):
    path = os.path.join(root, "tools", "gates.py")
    spec = importlib.util.spec_from_file_location("gates_for_ledger", path)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod

def owner_files(root):
    """كل بوابة ⇒ الملف اللي بيعرّفها. `GID = "Gxxx"` في ملف مستقل بيكسب، وإلا gates.py."""
    own = {}
    tdir = os.path.join(root, "tools")
    for name in sorted(os.listdir(tdir)):
        if not name.endswith(".py"):
            continue
        try:
            t = open(os.path.join(tdir, name), encoding="utf-8", errors="replace").read()
        except OSError:
            continue
        for m in re.finditer(r'^GID\s*=\s*"(G\d+)"', t, re.M):
            own[m.group(1)] = "tools/" + name
    return own

# علامات إن جزءًا من البوابة **مش متقاس** وهي راجعة PASS. قرار main 2026-12-13:
# «أي بوابة جزء منها غير مقيس ترجع INCONCLUSIVE مش خضرا». البوابة اللي بتقول PASS وجوّاها «غير مقيس»
# بتكدب على القارئ: نجاح على جزء ما اتحسبش. الـledger بيفصلها في خانة لوحدها.
_UNMEASURED_MARKERS = ("غير مقيس", "غير متقاس", "مش مقيس", "مش متقاس", "غير محسوب")


def parse(log):
    """(caught, missed, unmeasured, nocanary, inconclusive) من مخرَج السيلفتست.

    `inconclusive` = بوابة راجعة PASS وتفصيلها بيقول إن جزءًا منها مش متقاس.
    """
    caught, missed, unmeasured, nocanary, inconclusive = set(), set(), set(), set(), set()
    for line in log.splitlines():
        m = re.match(r'^(G\d+) أمسكت ', line)
        if m:
            caught.add(m.group(1)); continue
        m = re.match(r'^(G\d+) فوتت ', line)
        if m:
            # «فوّتت» على شجرة مصنوعة لأن البوابة محتاجة بيانات حقيقية = غير مقيسة، مش ميتة.
            # الفرق مهم: الميتة عطلها عدّى، وغير المقيسة ما اتحقنتش أصلًا. خلطهم بيسقّط الأرقام.
            (unmeasured if any(k in line for k in _UNMEASURED_MARKERS) else missed).add(m.group(1))
            continue
        m = re.match(r'^(G\d+) غير مقيسة', line)
        if m:
            unmeasured.add(m.group(1)); continue
        m = re.match(r'^(G\d+) بلا عطل مزروع', line)
        if m:
            nocanary.add(m.group(1)); continue
        # سطر الشجرة النظيفة: `Gxx PASS الاسم — التفصيل`
        m = re.match(r'^(G\d+) PASS .*?— (.*)$', line)
        if m and any(k in m.group(2) for k in _UNMEASURED_MARKERS):
            inconclusive.add(m.group(1))
    return caught, missed, unmeasured, nocanary, inconclusive

def build(gates, canary_ids, log, own=None):
    """(rows, alive, dead, inconclusive, unknown) من سجل سيلفتست — بلا تشغيل.

    2026-12-21: اتفصلت عن `main()` عشان يبقى للـledger كاناري: الملف ده بيقول «البوابة اللي
    مالهاش كاناري أو فوّتت ميتة»، وكان هو نفسه بلا كاناري (أي عطب في القراءة كان بيعدّي).
    """
    own = own or {}
    caught, missed, unmeasured, nocanary, inconclusive = parse(log)
    rows, dead, alive, unknown = [], [], [], []
    for gid in gates:
        has = "yes" if gid in canary_ids else "no"
        owner = own.get(gid, "tools/gates.py")
        if gid in missed:
            verdict = "MISSED"
        elif gid in nocanary or gid not in canary_ids:
            verdict = "NO-CANARY"
        elif gid in caught and gid in inconclusive:
            verdict = "INCONCLUSIVE"
        elif gid in caught:
            verdict = "caught"
        else:
            verdict = "unmeasured"
        rows.append((gid, has, owner, verdict))
        if verdict == "caught":
            alive.append(gid)
        elif verdict in ("MISSED", "NO-CANARY"):
            dead.append(gid)
        else:
            unknown.append(gid)
    return rows, alive, dead, inconclusive, unknown


def canary():
    """سجلات مصنوعة: كل نوع حكم لازم يطلع زي ما هو مكتوب في نص الملف."""
    from canary_harness import run
    gates = ["G1", "G2", "G3", "G4"]
    canary_ids = {"G1", "G2", "G3", "G4"}
    clean = "G1 أمسكت a.kt\nG2 أمسكت b.kt\nG3 أمسكت c.kt\nG4 أمسكت d.kt\n"
    dead_log = clean + "G2 فوتت b.kt\n"
    unm_log = "G1 أمسكت a.kt\nG2 أمسكت b.kt\nG4 أمسكت d.kt\nG3 فوّتت c.kt — الشجرة المصنوعة غير مقيسة\n"

    def verdict(log):
        rows, alive, dead, incon, unknown = build(gates, canary_ids, log)
        return (not dead and not unknown), "dead=%s unknown=%s" % (dead, unknown)

    def dead_of(log):
        rows, alive, dead, incon, unknown = build(gates + ["G5"], canary_ids, log)
        return (dead == ["G5"]), "dead=%s" % (dead,)

    def unmeasured_of(log):
        rows, alive, dead, incon, unknown = build(gates, canary_ids, log)
        got = dict((r[0], r[3]) for r in rows)
        return (got.get("G3") == "unmeasured"), "G3=%s" % got.get("G3")

    return run("GATE_CANARY_LEDGER", [
        ("سجل كله أمسك ⇒ rc=0", True, lambda: verdict(clean)),
        ("بوابة فوّتت ⇒ ميتة وrc=1", False, lambda: verdict(dead_log)),
        ("بوابة بلا كاناري ⇒ ميتة بالاسم", True, lambda: dead_of(clean)),
        ("فوّتت لأن البيانات مش موجودة ⇒ unmeasured مش ميتة", True, lambda: unmeasured_of(unm_log)),
    ])


def main():
    args = [a for a in sys.argv[1:]]
    root = "."
    out = "tools/GATE_CANARY_LEDGER.tsv"
    logf = None
    if "--canary" in args or "--selftest" in args:
        print("== كاناري gate_canary_ledger")
        return canary()
    i = 0
    while i < len(args):
        if args[i] == "--out":
            out = args[i + 1]; i += 2
        elif args[i] == "--log":
            logf = args[i + 1]; i += 2
        else:
            root = args[i]; i += 1
    mod = load_gates(root)
    gates = [g[0] for g in mod.GATES]
    canary_ids = getattr(mod, "CANARY", {})
    if logf:
        log = open(logf, encoding="utf-8", errors="replace").read()
    else:
        p = subprocess.run([sys.executable, os.path.join(root, "tools", "gates.py"), "--selftest"],
                           capture_output=True, text=True, cwd=root)
        log = (p.stdout or "") + (p.stderr or "")
        if not log.strip():
            sys.stderr.write("السيلفتست ما طلعش أي مخرَج — مش مقيس\n")
            return 2
    own = owner_files(root)
    rows, alive, dead, inconclusive, unknown = build(gates, canary_ids, log, own)
    with open(os.path.join(root, out), "w", encoding="utf-8") as f:
        f.write("gate_id\tcanary\towner_file\tverdict\n")
        for r in rows:
            f.write("\t".join(r) + "\n")
    incon = [r[0] for r in rows if r[3] == "INCONCLUSIVE"]
    other = [g for g in unknown if g not in incon]
    print("بوابات=%d · حيّة(أمسكت)=%d · ميتة(فوّتت أو بلا عطل)=%d · INCONCLUSIVE=%d · غير مقيسة=%d"
          % (len(rows), len(alive), len(dead), len(incon), len(other)))
    if dead:
        print("ميتة بالاسم: " + " · ".join(dead))
    if incon:
        print("INCONCLUSIVE بالاسم (PASS وجزء منها غير مقيس): " + " · ".join(incon))
    if other:
        print("غير مقيسة بالاسم: " + " · ".join(other[:40]) + (" …" if len(other) > 40 else ""))
    print("الجدول: %s (%d صف)" % (out, len(rows)))
    return 0 if not dead and not unknown else 1

if __name__ == "__main__":
    sys.exit(main())
