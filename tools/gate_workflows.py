#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G702 — كل workflow في .github/workflows يعدّي فحصين، والاتنين بيرفضوا الملف كله عند GitHub.

السبب المقيس: `judge.yml` قعد **٧٤ رن · صفر نجاح · ٧٢ بصفر جوب** بسبب سطر واحد —
`with:` متعلّق بخطوة `run:` بدل `actions/checkout`. و`fast-lane.yml` كان فيه `env:` مرتين
(كوميت `50071c41`) وGitHub بيرفض الملف كله على المفتاح المكرر. في الحالتين:
- `yaml.safe_load` بيقبل الملف (المفتاح المكرر: الأخير بيكسب؛ `with` زيادة: YAML سليم).
- GitHub بيرفض الـworkflow بصمت، والرن بيظهر بصفر جوب واسمه مسار الملف مش `name`.

الفحص الأول (بلا اعتماديات): مفاتيح مكررة على نفس مستوى الإزاحة، مع تتبّع الكتل.
الفحص التاني: `actionlint` لو موجود على الـPATH. لو مش موجود: `N/A` بالاسم، مش PASS.

الاستعمال: python3 tools/gate_workflows.py .
"""
import os
import re
import subprocess
import sys

BLOCK = re.compile(r"^\s*[A-Za-z_][A-Za-z0-9_.-]*:\s*[|>][-+0-9]*\s*$")
KEY = re.compile(r"^(\s*)([A-Za-z_][A-Za-z0-9_.-]*):(\s|$)")


def workflows(root):
    d = os.path.join(root, ".github", "workflows")
    if not os.path.isdir(d):
        return []
    return [os.path.join(d, f) for f in sorted(os.listdir(d)) if f.endswith((".yml", ".yaml"))]


def dup_keys(path):
    """مفاتيح مكررة على نفس الإزاحة داخل نفس الكتلة.

    مش محلّل YAML كامل، بس بيتعامل مع اللي بيفرق: عناصر القائمة (`- `) بتفتح كتلة جديدة،
    فـ`run:` في عشر خطوات مش مفتاح مكرر. اللي GitHub بيرفضه هو مفتاحين بنفس الاسم في نفس الكتلة.
    """
    bad = []
    stack = []  # [(indent, keys)]
    block = None  # إزاحة مفتاح الكتلة النصية (run: | · script: |) — محتواها مش YAML
    for n, line in enumerate(open(path, encoding="utf-8", errors="replace"), 1):
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        indent = len(line) - len(line.lstrip())
        if block is not None:
            if indent > block:
                continue
            block = None
        if BLOCK.search(line):
            block = indent
            continue
        body = line.lstrip()
        if body.startswith("- "):
            while stack and stack[-1][0] >= indent:
                stack.pop()
            stack.append((indent, set()))
            body = body[2:].lstrip()
            if not body:
                continue
            m = KEY.match(" " * (indent + 2) + body)
            if not m:
                continue
            indent += 2
            key = m.group(2)
            if not stack or stack[-1][0] < indent:
                stack.append((indent, set()))
            seen = stack[-1][1]
            if key in seen:
                bad.append("%s:%d مفتاح مكرر «%s» على إزاحة %d" % (path, n, key, indent))
            seen.add(key)
            continue
        m = KEY.match(line)
        if not m:
            continue
        key = m.group(2)
        while stack and stack[-1][0] > indent:
            stack.pop()
        if not stack or stack[-1][0] < indent:
            stack.append((indent, set()))
        seen = stack[-1][1]
        if key in seen:
            bad.append("%s:%d مفتاح مكرر «%s» على إزاحة %d" % (path, n, key, indent))
        seen.add(key)
    return bad


def actionlint(paths):
    exe = None
    for cand in ("actionlint", os.path.expanduser("~/.local/bin/actionlint")):
        try:
            subprocess.run([cand, "--version"], capture_output=True, check=True)
            exe = cand
            break
        except (OSError, subprocess.CalledProcessError):
            continue
    if exe is None:
        return None, []
    # `if: false` هو العُرف المتعارف عليه لخطوة معطّلة عن قصد مع تعليق مكتوب؛ actionlint بيعلّم عليه
    # كـ`if-cond`. بنستثني الرسالة دي بالحرف (مش القاعدة كلها) عشان خطوة معطّلة صراحةً تفضل مقروءة.
    r = subprocess.run([exe, "-ignore", 'constant expression "false" in condition'] + paths,
                       capture_output=True, text=True)
    out = [l for l in (r.stdout + r.stderr).splitlines() if l.strip()]
    return exe, out


def main():
    root = sys.argv[1] if len(sys.argv) > 1 else "."
    files = workflows(root)
    if not files:
        print("G702: N/A — مفيش .github/workflows في الشجرة")
        return 0
    bad = []
    for f in files:
        bad += dup_keys(f)
    exe, lint = actionlint(files)
    if exe is None:
        print("G702: N/A — actionlint مش على الـPATH · المفاتيح المكررة اتفحصت على %d ملف · bad=%d"
              % (len(files), len(bad)))
        return 1 if bad else 0
    bad += ["actionlint: " + l for l in lint[:10]]
    if bad:
        print("G702: FAIL %d — %s" % (len(bad), " · ".join(bad[:6])))
        return 1
    print("G702: PASS — %d workflow · صفر مفتاح مكرر · actionlint نضيف (%s)" % (len(files), exe))
    return 0


if __name__ == "__main__":
    sys.exit(main())
