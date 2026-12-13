#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_release_needs_verify.py — G211: صفر نشر بلا تحقق قبله في نفس الـjob.

**السبب المقيس (2026-12-13، تدقيق الإصدار):**
  · `.github/workflows/deliver.yml` بينشر في السطر **154** (`gh release create`)، وبعدها التحقق
    في **162** (تنزيل عكسي + sha256) و**187** (`gh attestation verify`). لو أي واحدة فشلت، الملف
    بقى منشور خلاص.
  · `.github/workflows/ci-apk.yml` بيرفع الـAPK في **271**، والهجمات الخمسين بتشتغل بعده.
  ⇒ مسارات نشر = ٢ · بينشروا قبل التحقق = ٢ · بيوقفوا النشر لو التحقق فشل = ٠.

**القاعدة:** لكل خطوة فيها `gh release create` / `gh release upload` / `action-gh-release`، لازم
تكون قبلها — **في نفس الـjob وبترتيب الملف** — خطوة تحقق حقيقية. و«تحقق حقيقي» يعني:
  · بتشغّل واحدًا من: `apksigner verify` · `tools/verify_attestation.py` · `gh attestation verify` ·
    `tools/gates.py` · `tools/gate_*.py` · `tools/attack50_any.py` · `sha256sum -c` · `cosign verify` ·
    مقارنة `test "$(sha256sum …)" = …` · `cmp` على الملف المنشور؛
  · **ومش متعلّمة**: `continue-on-error: true` · `|| true` · `if: false`.
الاستثناء بسطر مسبَّب في `tools/RELEASE_EXEMPT.tsv`: `<workflow>\t<job>\t<السبب>`.

**الترتيب مش كفاية لو التحقق في job تاني:** `needs:` بينجح بس لو الـjob التاني خلص، والـjob التاني
ممكن يكون «مسموح يفشل» أو ما اتشغّلش أصلًا. عشان كده القاعدة «نفس الـjob».

    python3 tools/gate_release_needs_verify.py <tree>
    python3 tools/gate_release_needs_verify.py --selftest      # كاناري: قبل ⇒ يحمرّ · بعد ⇒ يعدّي
"""
import glob
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gate_common import missing_artifact  # noqa: E402

GID = "G211"
NAME = "صفر نشر بلا تحقق قبله في نفس الـjob — كل release مسبوق بخطوة تحقق حقيقية"

WORKFLOWS = os.path.join(".github", "workflows")
EXEMPT = os.path.join("tools", "RELEASE_EXEMPT.tsv")

PUBLISH = re.compile(r"gh\s+release\s+(create|upload)|action-gh-release|softprops/action-gh-release")
VERIFY = [
    r"apksigner\s+verify",
    r"verify_attestation\.py",
    r"gh\s+attestation\s+verify",
    r"tools/gates\.py",
    r"tools/gate_[A-Za-z0-9_]+\.py",
    r"tools/attack50_any\.py",
    r"sha256sum\s+-c",
    r"cosign\s+verify",
    r'test\s+"?\$\(sha256sum',
    r"\bcmp\s+",
]
VERIFY_RE = re.compile("|".join(VERIFY))
HASH = re.compile(r"sha256sum")
COMPARE = re.compile(r"\btest\s+[\"']?\$|\[\s+[\"']?\$|\bcmp\s|-eq\s|\bif\s+\[")


def _is_verify(text):
    if VERIFY_RE.search(text):
        return True
    return bool(HASH.search(text) and COMPARE.search(text))
NEUTRAL = [re.compile(r"continue-on-error:\s*true"), re.compile(r"\|\|\s*true\b"), re.compile(r"^\s*if:\s*(false|0)\s*$")]


def _steps(path):
    """[(job, index, name, text)] بترتيب الملف — محلّل مسافة بادئة، بلا اعتماد على yaml."""
    out = []
    job = None
    in_jobs = in_steps = False
    cur = None
    for raw in open(path, encoding="utf-8"):
        line = raw.rstrip("\n")
        if not line.strip() or line.lstrip().startswith("#"):
            if cur is not None:
                cur[3].append(line)
            continue
        indent = len(line) - len(line.lstrip())
        if indent == 0:
            in_jobs = line.startswith("jobs:")
            in_steps = False
            cur = None
            continue
        if in_jobs and indent == 2 and line.rstrip().endswith(":") and not line.strip().startswith("-"):
            job = line.strip()[:-1].strip("'\"")
            in_steps = False
            cur = None
            continue
        if indent == 4 and line.strip().startswith("steps:"):
            in_steps = True
            cur = None
            continue
        if in_steps and indent >= 6:
            if line.lstrip().startswith("- "):
                cur = [job, len(out), "", [line]]
                out.append(cur)
            elif cur is not None:
                if not line.lstrip().startswith("#"):
                    cur[3].append(line)
                m = re.match(r"\s*-?\s*name:\s*(.+)$", line)
                if m and not cur[2]:
                    cur[2] = m.group(1).strip().strip("'\"")
    return [(j, i, n, "\n".join(t)) for j, i, n, t in out]


ART = re.compile(r"[\w./*${}-]+\.(?:apk|aab|pack|zip|tar\.gz|idsig)")


def _artifacts(text):
    """أسماء الملفات اللي الخطوة بتنشرها — من سطر `gh release` نفسه، مش من صدى أو تعليق."""
    out = []
    lines = [l for l in text.splitlines() if PUBLISH.search(l)]
    body = "\n".join(lines) if lines else text
    for m in ART.finditer(body):
        t = m.group(0).strip('"\'')
        if t and t not in out:
            out.append(t)
    return out


def _exempt(root):
    p = os.path.join(root, EXEMPT)
    out = {}
    if os.path.isfile(p):
        for line in open(p, encoding="utf-8"):
            if not line.strip() or line.startswith("#"):
                continue
            c = line.rstrip("\n").split("\t")
            if len(c) >= 3 and c[2].strip():
                out[(c[0].strip(), c[1].strip())] = c[2].strip()
    return out


def gate(root):
    files = sorted(glob.glob(os.path.join(root, WORKFLOWS, "*.yml")) +
                   glob.glob(os.path.join(root, WORKFLOWS, "*.yaml")))
    if not files:
        return missing_artifact(".github/workflows/*.yml")

    ex = _exempt(root)
    problems, ok_pairs, exempted = [], [], []
    publish_steps = 0
    for f in files:
        rel = os.path.relpath(f, root).replace(os.sep, "/")
        by_job = {}
        for job, idx, name, text in _steps(f):
            by_job.setdefault(job, []).append((idx, name, text))
        for job, items in by_job.items():
            for pos, (idx, name, text) in enumerate(items):
                if not PUBLISH.search(text):
                    continue
                publish_steps += 1
                label = "%s · %s · خطوة %d%s" % (rel, job, idx + 1, (" (" + name + ")") if name else "")
                if (rel, job) in ex:
                    exempted.append(label + " — استثناء: " + ex[(rel, job)])
                    continue
                arts = _artifacts(text)
                need = arts if arts else ["<الملف المنشور>"]
                unverified = []
                for a in need:
                    hit = False
                    for pidx, pname, ptext in items[:pos]:
                        if not _is_verify(ptext):
                            continue
                        if any(n.search(ptext) for n in NEUTRAL):
                            continue
                        if a == "<الملف المنشور>" or a in ptext or os.path.basename(a) in ptext:
                            hit = True
                            break
                    if not hit:
                        unverified.append(a)
                if unverified:
                    problems.append(label + " — مش متحقق قبل النشر: " + " · ".join(unverified[:3]))
                else:
                    ok_pairs.append(label)

    if publish_steps == 0:
        return True, "صفر خطوة نشر في %d workflow — مفيش مسار ينشر" % len(files)
    if problems:
        return False, ("%d خطوة نشر بلا تحقق قبلها في نفس الـjob: %s"
                       % (len(problems), " · ".join(problems[:6])))
    return True, ("مسارات نشر=%d · كلها مسبوقة بتحقق=%d · مستثنى=%d"
                  % (publish_steps, len(ok_pairs), len(exempted)))


def main(root="."):
    ok, msg = gate(root)
    print("%s %s %s — %s" % (GID, "PASS" if ok else ("N/A" if ok is None else "FAIL"), NAME, msg))
    return 0 if ok else 1


# ---------------------------------------------------------------- كاناري
BAD = """name: zz-canary
on: workflow_dispatch
jobs:
  ship:
    runs-on: ubuntu-latest
    steps:
      - name: build
        run: echo build
      - name: publish
        run: gh release create "t-$${GITHUB_SHA::7}" out/app.apk
      - name: verify after the fact
        run: apksigner verify out/app.apk
"""
GOOD = """name: zz-canary-good
on: workflow_dispatch
jobs:
  ship:
    runs-on: ubuntu-latest
    steps:
      - name: build
        run: echo build
      - name: verify first
        run: apksigner verify out/app.apk
      - name: publish
        run: gh release create "t-$${GITHUB_SHA::7}" out/app.apk
"""
WRONG_FILE = """name: zz-canary-wrongfile
on: workflow_dispatch
jobs:
  ship:
    runs-on: ubuntu-latest
    steps:
      - name: verify something else
        run: sha256sum -c out/other.pack.sha256
      - name: publish
        run: gh release create "t-$${GITHUB_SHA::7}" out/app.apk
"""
NEUTRALISED = """name: zz-canary-neutral
on: workflow_dispatch
jobs:
  ship:
    runs-on: ubuntu-latest
    steps:
      - name: verify but allowed to fail
        continue-on-error: true
        run: apksigner verify out/app.apk
      - name: publish
        run: gh release upload "t" out/app.apk --clobber
"""


def selftest():
    import tempfile
    cases = [("نشر قبل التحقق", BAD, False),
             ("تحقق قبل النشر", GOOD, True),
             ("تحقق متعلّم بـcontinue-on-error", NEUTRALISED, False),
             ("تحقق لملف تاني مش المنشور", WRONG_FILE, False)]
    for label, body, want in cases:
        root = tempfile.mkdtemp(prefix="g211-")
        d = os.path.join(root, WORKFLOWS)
        os.makedirs(d)
        open(os.path.join(d, "zz.yml"), "w", encoding="utf-8").write(body)
        ok, msg = gate(root)
        got = bool(ok)
        print("  %-34s -> %s | %s" % (label, "PASS" if got else "FAIL", msg[:90]))
        if got != want:
            print("SELFTEST FAIL: %s — متوقع %s" % (label, "PASS" if want else "FAIL"))
            return 1
    # غياب مجلد الـworkflows = غير مقيس، مش PASS
    empty = tempfile.mkdtemp(prefix="g211-")
    ok, msg = gate(empty)
    if ok is not False:
        print("SELFTEST FAIL: شجرة بلا workflows لازم ترفض (fail-closed) — رجعت %r" % (ok,))
        return 1
    print("  %-34s -> FAIL (fail-closed) | %s" % ("شجرة بلا workflows", msg[:70]))
    print("SELFTEST OK: قبل ⇒ FAIL · بعد ⇒ PASS · متعلّم ⇒ FAIL · بلا workflows ⇒ FAIL")
    return 0


if __name__ == "__main__":
    if "--selftest" in sys.argv:
        sys.exit(selftest())
    a = [x for x in sys.argv[1:] if not x.startswith("--")]
    sys.exit(main(a[0] if a else "."))
