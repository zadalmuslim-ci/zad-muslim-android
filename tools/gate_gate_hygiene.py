#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G164 — كل بوابة مسجّلة لازم تكون بوابة فعلية، مش اسم في عدّاد.

السبب (مقيس ٢٠٢٦-١٢-١٢): `tools/gate_no_hardcoded_digest.py` اتحط في الشجرة **٠ بايت** (git show
رجّع فراغ)، واتسجّل في `gates.py`. بوابة فاضية = بوابة بتعدّي كل حاجة، وعدّادها بيقول «موجودة».
ده أخطر من بوابة غلط: الغلط بتفشل، والفاضية بتطمّن.

الشروط لكل بوابة مسجّلة:
  ١) كودها موجود ومعنوي (مش ملف فاضي/سطر واحد).
  ٢) (تحذير مش فشل) كودها فيه مسار فشل حرفي — كتير من البوابات بترجّع مقارنة مباشرة
     (`return (a == b, "…")`) وده مسار فشل شرعي، فالتفتيش الحرفي بيدّي إيجابيات كاذبة.
  ٣) ليها كاناري في `CANARY`، أو مسجّلة في `_REQUIRES_REAL_DATA` بسبب مكتوب (بتتقاس على الشجرة
     الحقيقية بس) — وإلا مفيش دليل إنها بتمسك حاجة.

الاستخدام:
    python3 tools/gate_gate_hygiene.py --tree .
    python3 tools/gate_gate_hygiene.py --selftest
"""
import argparse
import inspect
import re
import os
import sys
from gate_scanned import scanned

MIN_CODE_CHARS = 120
MIN_MODULE_CHARS = 500
FAIL_MARKERS = ("return False", "(False,", "raise ", "return (False")


def audit(registry, canary, requires_real):
    """registry: [(gid, name, fn)] · canary: dict · requires_real: dict → (bad, stats)"""
    bad = []
    warn = []
    checked = 0
    for gid, name, fn in registry:
        checked += 1
        mod = getattr(fn, "__module__", "") or ""
        if mod not in ("gates", "__main__", ""):
            # بوابة بتفوّض لموديول مستقل: الحكم على الموديول نفسه، مش على سطر التسجيل.
            try:
                mp = inspect.getsourcefile(fn) or ""
                src = open(mp, encoding="utf-8", errors="replace").read() if mp and os.path.isfile(mp) else ""
            except OSError:
                src = ""
        else:
            try:
                src = inspect.getsource(fn)
            except (OSError, TypeError):
                src = ""
            # تفويض ديناميكي: `import_module("gate_x").gate_x(root)` — الحكم على موديول الهدف.
            m = re.search(r'import_module\(\s*["\']([A-Za-z0-9_]+)["\']', src)
            if m:
                cand = os.path.join(os.path.dirname(inspect.getsourcefile(fn) or ""), m.group(1) + ".py")
                if os.path.isfile(cand):
                    src = open(cand, encoding="utf-8", errors="replace").read()
                    mod = m.group(1)
            if mod in ("gates", "__main__", ""):
                # 2026-12-13: تفويض بـalias — `def _g184(root): return _m184.gate(root)`.
                # القياس كان بيقف على سطر التسجيل (٥٧ حرف) ويقول «بوابة فاضية» على بوابة حقيقية
                # كودها في موديول. الحكم بقى على كود الموديول اللي الـalias بيشاور عليه.
                m2 = re.search(r'return\s+([A-Za-z_]\w*)\s*\.\s*\w+\s*\(', src)
                gfile = inspect.getsourcefile(fn) or ""
                if m2 and gfile and os.path.isfile(gfile):
                    alias = m2.group(1)
                    gtext = open(gfile, encoding="utf-8", errors="replace").read()
                    mm = re.search(r'^\s*(?:import\s+(gate_\w+)\s+as\s+' + alias +
                                   r'|from\s+(gate_\w+)\s+import)\b', gtext, re.M)
                    tgt = (mm.group(1) or mm.group(2)) if mm else ""
                    if tgt:
                        cand = os.path.join(os.path.dirname(gfile), tgt + ".py")
                        if not os.path.isfile(cand):
                            cand = os.path.join(os.path.dirname(gfile), "gate", tgt + ".py")
                        if os.path.isfile(cand):
                            src = open(cand, encoding="utf-8", errors="replace").read()
                            mod = tgt
        if mod in ("gates", "__main__", "") and len(src.strip()) < MIN_CODE_CHARS:
            # 2026-12-13: الغلاف الرقيق `def _g184(root): return _lib_visibility(root, 'g184')`
            # كان بيتقاس لوحده (٥٧ حرف) ويتقال عليه «بوابة فاضية» — والكود الحقيقي في الدالة
            # المحلية اللي بيناديها. الحكم بقى على الغلاف + الدوال المحلية اللي بيناديها.
            try:
                _m3 = __import__(fn.__module__)
                for _n in set(re.findall(r'\b([A-Za-z_]\w*)\s*\(', src)):
                    _f2 = getattr(_m3, _n, None)
                    if callable(_f2):
                        try:
                            src += inspect.getsource(_f2)
                        except (OSError, TypeError):
                            pass
            except Exception:
                pass
        need = MIN_MODULE_CHARS if mod not in ("gates", "__main__", "") else MIN_CODE_CHARS
        if len(src.strip()) < need:
            bad.append("%s (%s): الكود %d حرف (المطلوب %d) — بوابة فاضية أو سطر واحد"
                       % (gid, name[:30], len(src.strip()), need))
            continue
        if not any(m in src for m in FAIL_MARKERS):
            warn.append(gid)
        if gid not in canary and gid not in requires_real:
            bad.append("%s (%s): مفيش كاناري ولا سبب «شجرة حقيقية» — مفيش دليل إنها بتمسك حاجة" % (gid, name[:30]))
    stats = {"checked": checked, "canary": len(canary), "real_only": len(requires_real),
             "no_literal_fail": len(warn)}
    return bad, stats


def _dups(gates_list):
    """أرقام مكررة: رقم واحد لبوابتين = سجل مكسور، والتقرير بيبقى مش متقروء."""
    seen, out = {}, []
    for g in gates_list:
        gid = g[0]
        if gid in seen:
            out.append("%s مكرر: «%s» و«%s»" % (gid, seen[gid], g[1]))
        else:
            seen[gid] = g[1]
    return out


def gate(root, _mod=None):
    """(ok, msg) — الشكل اللي gates.py بيتوقعه."""
    sys.path.insert(0, os.path.join(root, "tools"))
    _prev = sys.modules.get("gates")
    # 2026-12-12: الكاش بيمنع الكاناري. لو `gates` متستورد قبل كده (سجل شجرة تانية أو سجل مصنوع)،
    # `import_module` بيرجّع الكاش بدل ملف `root/tools/gates.py` ⇒ البوابة بتقيس سجل غلط وبتقول PASS.
    sys.modules.pop("gates", None)
    try:
        if _mod is None:
            import importlib
            _mod = importlib.import_module("gates")
        _mf = os.path.abspath(getattr(_mod, "__file__", "") or "")
        _root = os.path.abspath(root)
        if not _mf.startswith(_root + os.sep):
            # fail-open مقيس ٢٠٢٦-١٢-١٢: الشجرة المصنوعة ماكانش فيها tools/gates.py، فـ`import_module`
            # كمّل في sys.path ولقى السجل الحقيقي ⇒ البوابة قاست سجل تاني وقالت PASS على شجرة مفيهاش سجل.
            return False, ("السجل اللي اتقرا مش من الشجرة: %s (المطلوب تحت %s) — مش هحكم على سجل تاني"
                           % (_mf or "بلا __file__", _root))
        bad, stats = audit(_mod.GATES, getattr(_mod, "CANARY", {}), getattr(_mod, "_REQUIRES_REAL_DATA", {}))
    finally:
        sys.path.pop(0)
        sys.modules.pop("gates", None)
        if _prev is not None:
            sys.modules["gates"] = _prev
    _d = _dups(_mod.GATES)
    if _d:
        return False, ("%d رقم بوابة مكرر — رقم واحد لبوابتين:\n  %s" % (len(_d), "\n  ".join(_d[:12])))
    if bad:
        return False, ("%d بوابة مسجّلة ومش بوابة فعلية — أول ١٢:\n  %s"
                       % (len(bad), "\n  ".join(bad[:12])))
    return True, ("%d بوابة مسجّلة · كودها موجود ولها دليل (كاناري=%d · شجرة حقيقية=%d) · "
                  "تحذير: %d بترجّع مقارنة مباشرة بلا كلمة False حرفية (مش عيب)"
                  % (stats["checked"], stats["canary"], stats["real_only"], stats["no_literal_fail"])
                  ) + " · " + scanned(stats["checked"], 'gates')


def _stub_ok(root):
    return True, ""


def _stub_bad(root):
    return False, ""


def selftest():
    ok = True

    def good(root):
        # بوابة حقيقية: بتقيس حاجة وبترجّع False لو مش مطابقة
        v = 1
        if v != 1:
            return False, "مش مطابق"
        return True, "مطابق"

    def empty(root):
        pass

    # ١) مسجّلة + كودها معنوي + فيها مسار فشل + ليها كاناري ⇒ PASS
    bad, st = audit([("GX1", "سليمة", good)], {"GX1": ("f", "x")}, {})
    print(("PASS" if not bad else "FAIL"), "سليمة ⇒ صفر مخالف", st)
    ok = ok and not bad

    # ٢) دالة فاضية ⇒ FAIL
    bad, _ = audit([("GX2", "فاضية", empty)], {"GX2": ("f", "x")}, {})
    print(("PASS" if bad else "FAIL"), "دالة فاضية ⇒ لازم FAIL")
    ok = ok and bool(bad)

    # ٣) سليمة بس بلا كاناري وبلا سبب شجرة حقيقية ⇒ FAIL
    bad, _ = audit([("GX3", "بلا دليل", good)], {}, {})
    print(("PASS" if bad else "FAIL"), "بلا كاناري ⇒ لازم FAIL")
    ok = ok and bool(bad)

    # ٤) مسجّلة بسبب «شجرة حقيقية» ⇒ مقبولة
    bad, _ = audit([("GX4", "حقيقية", good)], {}, {"GX4": "محتاجة الشجرة الحقيقية"})
    print(("PASS" if not bad else "FAIL"), "سبب شجرة حقيقية ⇒ PASS")
    ok = ok and not bad

    print("# selftest:", "PASS" if ok else "FAIL")
    return 0 if ok else 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    got, why = gate(a.tree)
    print(("PASS " if got else "FAIL ") + why)
    return 0 if got else 1


if __name__ == "__main__":
    sys.exit(main())
