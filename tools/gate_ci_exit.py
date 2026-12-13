#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G169 — سكربت في الـworkflow بيقيس حاجة وبيعدّي وهو فاشل.

العطل اللي ولّد البوابة (2026-12-12): `emulator-matrix.yml` كان بياخد `IRC=$?` من `am instrument`
**ومش بيستخدمه**، وآخر أمر في السكربت بيرجّع ٠ ⇒ التستات بتفشل والـjob بيطلع أخضر. النتيجة إن
«اتقاس على المحاكي» في المشروع كله بقت كلمة بلا سند.

القاعدتان:
  أ) متغير بياخد كود خروج (`X=$?` أو `X=${PIPESTATUS[0]}`) ومش مستخدم تاني في نفس البلوك ⇒ FAIL.
     ده بالظبط «خدت الإجابة ورميتها».
  ب) بلوك فيه `am instrument` ومفيهوش `exit 1` ⇒ FAIL. `am instrument` بيرجّع ٠ حتى لو التستات فشلت،
     فالحكم لازم يكون من الملخص + exit.

الاستخدام:
    python3 tools/gate_ci_exit.py <tree>
    python3 tools/gate_ci_exit.py --selftest
"""
import glob
import os
import re
import sys

GID = "G169"
NAME = "سكربتات الـworkflow: كود خروج مقيس ومستخدم، و`am instrument` بيوقف الـjob"
RC_VAR = re.compile(r'(?:^|[^\w$])([A-Za-z_]\w*)=\$\?|\{?([A-Za-z_]\w*)\}=\$\{PIPESTATUS\[')


def _blocks(path):
    """(اسم الملف، اسم الـjob، اسم الخطوة، نص السكربت) لكل خطوة فيها `run:`."""
    try:
        import yaml
    except ImportError:
        return None
    try:
        d = yaml.safe_load(open(path, encoding="utf-8"))
    except Exception:
        return None
    out = []
    for jn, j in ((d or {}).get("jobs") or {}).items():
        for st in (j.get("steps") or []):
            r = st.get("run")
            if isinstance(r, str) and r.strip():
                out.append((os.path.basename(path), jn, st.get("name") or st.get("uses") or "?", r))
    return out


def audit(root):
    """→ (bad[], files, blocks)"""
    d = os.path.join(root, ".github", "workflows")
    # 2026-12-12 (R20): كان فيه fallback على `.github/workflows` بتاع مجلد البوابات — فالبوابة كانت
    # بتقيس نسخة من نفسها وبتقول PASS على شجرة فاضية. الـworkflows اللي بتتحاكم هي اللي في الشجرة.
    files = sorted(glob.glob(os.path.join(d, "*.yml")) + glob.glob(os.path.join(d, "*.yaml")))
    bad = []
    blocks = 0
    for f in files:
        bs = _blocks(f)
        if bs is None:
            bad.append("%s: مش قادر أقرا الـYAML" % os.path.basename(f))
            continue
        for fn, jn, sn, r in bs:
            blocks += 1
            for m in RC_VAR.finditer(r):
                v = m.group(1) or m.group(2)
                if not re.search(r'\$\{?%s\b' % re.escape(v), r[m.end():]):
                    bad.append("%s · %s · «%s»: %s خد كود الخروج ومستخدمهوش تاني — الإجابة اتقاست واترمت"
                               % (fn, jn, sn[:40], v))
            if "am instrument" in r and "exit 1" not in r:
                bad.append("%s · %s · «%s»: `am instrument` بلا `exit 1` — بيرجّع ٠ حتى لو التستات فشلت"
                           % (fn, jn, sn[:40]))
    return bad, len(files), blocks


def gate(root):
    bad, nf, nb = audit(root)
    if nf == 0:
        # 2026-12-13 (قرار main): الشجرة المصنوعة (fixture) بلا .github/workflows ⇒ غير مقيس، مش أحمر.
        return (None if os.environ.get("ZAD_SYNTHETIC") == "1" else False), \
            "مفيش أي workflow في الشجرة ولا جنب البوابات — مفيش حاجة تتقاس"
    if bad:
        return False, ("%d بلوك بيقيس وبيعدّي: %s" % (len(bad), " · ".join(bad[:4])))
    return True, "ملفات=%d · بلوكات_سكربت=%d · كود_خروج_مهدور=0 · am_instrument_بلا_exit=0" % (nf, nb)


def selftest():
    ok = True

    def t(name, text, want_fail):
        nonlocal ok
        import tempfile
        d = tempfile.mkdtemp()
        os.makedirs(os.path.join(d, ".github", "workflows"))
        open(os.path.join(d, ".github", "workflows", "c.yml"), "w", encoding="utf-8").write(text)
        bad, _nf, _nb = audit(d)
        got = bool(bad)
        print(("PASS" if got == want_fail else "FAIL"), name, bad[:1])
        ok = ok and (got == want_fail)

    t("rc مهدور ⇒ لازم يفشل", "jobs:\n  a:\n    steps:\n      - name: x\n        run: |\n          cmd\n          RC=$?\n          echo done\n", True)
    t("rc مستخدم ⇒ يعدّي", "jobs:\n  a:\n    steps:\n      - name: x\n        run: |\n          cmd\n          RC=$?\n          exit $RC\n", False)
    t("am instrument بلا exit ⇒ يفشل", "jobs:\n  a:\n    steps:\n      - name: x\n        run: |\n          adb shell am instrument -w r\n          echo done\n", True)
    t("am instrument مع exit ⇒ يعدّي", "jobs:\n  a:\n    steps:\n      - name: x\n        run: |\n          adb shell am instrument -w r\n          exit 1\n", False)
    print("# selftest:", "PASS" if ok else "FAIL")
    return 0 if ok else 1


def main():
    a = sys.argv[1:]
    if a and a[0] == "--selftest":
        return selftest()
    if not a:
        print(__doc__)
        return 2
    got, why = gate(a[0])
    print(("PASS " if got else "FAIL ") + why)
    return 0 if got else 1


if __name__ == "__main__":
    sys.exit(main())
