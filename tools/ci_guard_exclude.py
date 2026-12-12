#!/usr/bin/env python3
# © زاد المسلم · 2026
"""حارس: ممنوع أي شكل من أشكال تخطّي التستات في الـCI.

كل الحالات دي بتحوّل أحمر لأخضر من غير ما حد يشوف:

1. `-PexcludeTests='*FuzzTest'` — رن بيستثني نمط ويبان أخضر وهو مش قايسه (`app/build.gradle.kts` بيسمح بيه محليًا).
2. `--continue` على أمر gradle بيشغّل تستات — بيكمّل بعد فشل، والرن ممكن يقفل على نجاح جزئي.
3. `|| true` على خطوة تستات — نفس الحكاية بس أوضح.
4. `continue-on-error: true` على خطوة تستات — GitHub بيعدّيها وهي حمرا.

الاستخدام: python3 tools/ci_guard_exclude.py [.github/workflows]
بيرجع 1 لو لقى حاجة، وبيطبع الملف والـjob والخطوة.
"""
import glob
import os
import re
import sys

# أمر gradle بيعمل تستات فعلًا: توكن تاك بيعمل test (مش خاصية -P ولا assembleCiTest).
TASK_TOKEN = re.compile(r"^(:?[\w.:-]*:)?test[A-Z]\w*$|^(:?[\w.:-]*:)?test$|^:?[\w.:-]*:test[A-Z]\w*$")
GRADLE_INVOKE = re.compile(r"(^|[\s;&|(])gradle(w)?\s")


def test_lines(step):
    """سطور الخطوة اللي بتنادي gradle على تاك تست، مع نص الخطوة كله (للفحص العام)."""
    if not isinstance(step, dict):
        return []
    run = step.get("run")
    if not isinstance(run, str):
        return []
    out = []
    for line in run.splitlines():
        if not GRADLE_INVOKE.search(line):
            continue
        code = line.split("#")[0]
        for tok in code.replace("\\\n", " ").split():
            if tok.startswith("-") or "=" in tok and tok.startswith("-P"):
                continue
            if TASK_TOKEN.match(tok):
                out.append((line.strip(), run))
                break
    return out


def scan_yaml(path, text):
    hits = []
    try:
        import yaml
    except Exception:
        yaml = None
    if yaml is None:
        for no, line in enumerate(text.splitlines(), 1):
            if "excludeTests" in line:
                hits.append("%s:%d: excludeTests" % (path, no))
        return hits
    try:
        doc = yaml.safe_load(text) or {}
    except Exception as e:
        hits.append("%s: YAML does not parse (%s)" % (path, e))
        return hits
    for jname, job in (doc.get("jobs") or {}).items():
        # 2026-12-12 (قرار المالك): أي job بيعمل تستات لازم يترجم قبلها. بواباتنا Python، فبوابات خضرا
        # ≠ كود بيترجم — الشجرة قعدت ساعة مش بتترجم وكل التقارير كانت بتطبع أرقام تستات.
        steps = (job or {}).get("steps") or []
        test_at = None
        comp_at = None
        for i, st in enumerate(steps, 1):
            if not isinstance(st, dict):
                continue
            run = st.get("run") or ""
            # القاعدة على تستات :app بس — :core:test و:zpk:test بيترجموا موديولهم بنفسهم.
            if test_at is None and any(":app:test" in ln for ln, _w in test_lines(st)):
                test_at = i
            if comp_at is None and re.search(r":app:compileDebug(UnitTest)?Kotlin", run):
                comp_at = i
        if test_at is not None and (comp_at is None or comp_at > test_at):
            hits.append("%s job=%s: خطوة تستات (خطوة %d) بلا خطوة ترجمة قبلها — أضف :app:compileDebugKotlin أولاً"
                        % (path, jname, test_at))
        for i, step in enumerate(steps, 1):
            label = "%s job=%s step=%d (%s)" % (path, jname, i, str(step.get("name") or "?")[:40]) if isinstance(step, dict) else path
            if isinstance(step, dict) and step.get("continue-on-error") in (True, "true"):
                for _ in test_lines(step):
                    hits.append(label + ": continue-on-error: true on a test step")
            for line, whole in test_lines(step):
                if "excludeTests" in line:
                    hits.append(label + ": passes excludeTests")
                if "--continue" in line:
                    hits.append(label + ": passes --continue")
                if re.search(r"\|\|\s*true", line):
                    hits.append(label + ": '|| true' on the test command")
                # أنبوب بيسرق كود الخروج: gradle | tee أو gradle | tail من غير pipefail
                if re.search(r"(?<!\|)\|(?!\|)", line) and "pipefail" not in whole and "PIPESTATUS" not in whole:
                    hits.append(label + ": test command piped without 'set -o pipefail' - the exit code is lost")
                # `set +e` + rc متخزّن في GITHUB_ENV بلا بوابة بتقرأه = خطوة بتعدّي على طول.
                if "set +e" in whole:
                    # مقبول: الخطوة بتقفل بـexit على الـrc، أو بتصدّر الـrc وملف الـworkflow فيه بوابة بتقرأه.
                    exits_on_rc = re.search(r"exit\s+\"?\$\{?(rc|PIPESTATUS)", whole)
                    m = re.search(r"echo\s+\"?([A-Z_][A-Z0-9_]*)=", whole)
                    var = m.group(1) if m else None
                    gated = bool(var) and bool(re.search(
                        r"test\s+\"?\$\{" + var + r"|\$\{?" + var + r"\}?\"?\s*=", text))
                    if not exits_on_rc and not gated:
                        hits.append(label + (": captures rc into %s with 'set +e' but nothing gates on it - the step cannot fail" % var
                                             if var else ": 'set +e' with no exit on the captured rc - the step cannot fail"))
    return hits


def main() -> int:
    root = sys.argv[1] if len(sys.argv) > 1 else ".github/workflows"
    hits = []
    files = sorted(glob.glob(os.path.join(root, "**", "*.yml"), recursive=True) +
                   glob.glob(os.path.join(root, "**", "*.yaml"), recursive=True))
    for f in files:
        try:
            text = open(f, encoding="utf-8", errors="replace").read()
        except OSError:
            continue
        hits.extend(scan_yaml(f, text))
    if hits:
        print("FAIL: a test step in CI can skip or soften a result - that turns red into green:")
        for h in hits:
            print("  " + h)
        return 1
    print("OK: %d workflow files - no excluded tests, no --continue, no '|| true', no continue-on-error on a test step"
          % len(files))
    return 0


if __name__ == "__main__":
    sys.exit(main())
