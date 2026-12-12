#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G128 — ملكية الملفات: ملف واحد، مالك واحد، وپاتش مش بيلبس حد ملف مش بتاعه.

**أمر محمد 2026-12-11: «عدم تعارض في المهام نهائيًا».** السبب المقيس للتعارضات التلاتة في يوم واحد
(`dead-code-remove` ضد `cleanup_4_symbols` على `v2space`/`v2Background` · `ZadButton` اتحذف مرتين ·
`DeedsBackup` اتعمل مرتين) مش سوء تنظيم: أكتر من وكيل بيكتب في نفس الملف.

**القاعدة:** `tools/OWNERS.tsv` بيحدد مالك كل مسار (مطابقة بالحرف بيكسب، وإلا أطول بادئة).
  · ملف بلا مالك ⇒ FAIL (ملف جديد لازم ياخد مالك قبل ما يدخل).
  · مالك مش في القايمة المسموحة ⇒ FAIL.
  · `--check-patch X --author Y`: أي ملف في الپاتش مالكه مش Y (ومش `main`) ⇒ FAIL بالاسم.

    python3 tools/gate_owners.py <tree>                     # البوابة
    python3 tools/gate_owners.py <tree> --check-patch p --author ui
    python3 tools/gate_owners.py <tree> --selftest          # إثبات إن الپاتش الغريب بيترفض
"""
import json
import os
import re
import sys

GID = "G128"
NAME = "ملكية الملفات — ملف واحد مالك واحد، وپاتش مش بيلبس حد ملف مش بتاعه"
OWNERS = "tools/OWNERS.tsv"
ALLOWED = {"struct", "ui", "content", "core", "ci", "main"}
SKIP_DIRS = {".git", ".gradle", "build", "__pycache__", ".kotlin", ".packs", "node_modules"}


def load_rules(root):
    p = os.path.join(root, OWNERS)
    rules = []
    if not os.path.isfile(p):
        return rules
    for line in open(p, encoding="utf-8", errors="replace").read().split("\n"):
        if not line.strip() or line.startswith("#") or line.startswith("pattern\t"):
            continue
        parts = line.split("\t")
        if len(parts) < 2:
            continue
        pat, owner = parts[0].strip(), parts[1].strip()
        note = parts[2].strip() if len(parts) > 2 else ""
        rules.append((pat, owner, note))
    return rules


def owner_of(path, rules):
    """مطابقة بالحرف الأول، وإلا أطول بادئة."""
    best = None
    for pat, owner, _n in rules:
        if pat.endswith("/"):
            if path.startswith(pat):
                if best is None or len(pat) > len(best[0]):
                    best = (pat, owner)
        elif path == pat:
            return owner
    return best[1] if best else None


def tree_files(root):
    out = []
    for base, dirs, fs in os.walk(root):
        dirs[:] = [d for d in dirs if d not in SKIP_DIRS]
        for f in fs:
            if f == ".git":   # في worktree ‏.git ملف مش مجلد — مش مصدر
                continue
            out.append(os.path.relpath(os.path.join(base, f), root).replace(os.sep, "/"))
    return sorted(out)


def scan(root):
    rules = load_rules(root)
    if not rules:
        return None
    files = tree_files(root)
    unowned, bad_owner = [], []
    owners = {}
    for f in files:
        if f in (OWNERS,):
            continue
        o = owner_of(f, rules)
        if o is None:
            unowned.append(f)
            continue
        if o not in ALLOWED:
            bad_owner.append((f, o))
        owners[o] = owners.get(o, 0) + 1
    return {"files": len(files), "rules": len(rules), "unowned": unowned,
            "bad_owner": bad_owner, "by_owner": owners}


def gate_owners(root):
    r = scan(root)
    if r is None:
        return False, "%s مش موجود أو فاضي — مفيش خريطة ملكية تتقاس (FAIL مش PASS)" % OWNERS
    bad = []
    if r["unowned"]:
        # 2026-12-12 (قرار المالك): الملكية بتتشتق من بادئة المسار (مجلد → موديول → مالك)، مش بتتكتب ملف ملف.
        # فالتقرير بيقول **أنهي مجلدات** بلا تعيين — قايمة مجلدات تنفع تتعالج، و١٢٣ سطر ملفات لأ.
        import collections as _c
        folders = _c.Counter("/".join(f.split("/")[:2]) + "/" if "/" in f else f for f in r["unowned"])
        bad.append("بلا مالك=%d في %d مجلد بلا تعيين: %s" % (
            len(r["unowned"]), len(folders),
            " · ".join("%s(%d)" % (k, v) for k, v in folders.most_common(8))))
    if r["bad_owner"]:
        bad.append("مالك غير مسموح=%d (%s)" % (len(r["bad_owner"]),
                   " · ".join("%s→%s" % x for x in r["bad_owner"][:5])))
    if bad:
        return False, "ملفات=%d · " % r["files"] + " | ".join(bad)
    return True, ("ملفات=%d · كلها لها مالك · قواعد=%d · %s" %
                  (r["files"], r["rules"], " · ".join("%s=%d" % kv for kv in sorted(r["by_owner"].items()))))


def patch_paths(patch_text):
    """كل مسار بيلمسه الپاتش (a/ و b/ و deleted file)."""
    out = set()
    for m in re.finditer(r'^(?:diff --git a/(\S+) b/(\S+)|--- a/(\S+)|\\+\\+\\+ b/(\S+))', patch_text, re.M):
        for g in m.groups():
            if g and g != "/dev/null":
                out.add(g)
    return sorted(out)


def check_patch(root, patch_path, author):
    rules = load_rules(root)
    text = open(patch_path, encoding="utf-8", errors="replace").read()
    touched = patch_paths(text)
    if not touched:
        return False, "الپاتش مش بيلمس أي مسار معروف — مش مقيس"
    if author == "main":
        return True, "المالك main — مسموح يلمس أي ملف (مسارات=%d)" % len(touched)
    viol = []
    for p in touched:
        o = owner_of(p, rules)
        if o is None:
            viol.append((p, "بلا مالك"))
        elif o != author and o != "main":
            viol.append((p, o))
    if viol:
        return False, "پاتش من «%s» بيلمس %d ملف مش بتاعه: %s" % (
            author, len(viol), " · ".join("%s→%s" % v for v in viol[:8]))
    return True, "پاتش من «%s» · مسارات=%d · كلها بتاعته" % (author, len(touched))


def selftest(root):
    """إثبات إن الپاتش الغريب بيترفض: پاتش مصنوع بيلمس ملف بتاع struct، بيتقدم من ui."""
    import tempfile
    fake = ("diff --git a/app/src/main/java/com/zadmuslim/app2/Hadith.kt b/app/src/main/java/com/zadmuslim/app2/Hadith.kt\n"
            "--- a/app/src/main/java/com/zadmuslim/app2/Hadith.kt\n"
            "+++ b/app/src/main/java/com/zadmuslim/app2/Hadith.kt\n"
            "@@ -1 +1 @@\n-a\n+b\n")
    fd, p = tempfile.mkstemp(suffix=".patch")
    os.write(fd, fake.encode()); os.close(fd)
    try:
        ok_bad, msg_bad = check_patch(root, p, "ui")
        ok_own, msg_own = check_patch(root, p, "struct")
    finally:
        os.remove(p)
    print("پاتش من ui على ملف struct:", "مرفوض ✓" if not ok_bad else "عدّى ✗", "|", msg_bad[:110])
    print("نفس الپاتش من struct:", "عدّى ✓" if ok_own else "مرفوض ✗", "|", msg_own[:110])
    return 0 if (not ok_bad and ok_own) else 1


GATES = [(GID, NAME, gate_owners)]

CANARY = {
    GID: ("ZadPlantedUnowned128.kt", "package com.zadmuslim.app2\n\nobject ZadPlantedUnowned128 { fun x(): Int = 1 }\n"),
}


def main(argv):
    if len(argv) < 2:
        print(__doc__); return 2
    root = argv[1]
    if "--selftest" in argv:
        return selftest(root)
    if "--check-patch" in argv:
        p = argv[argv.index("--check-patch") + 1]
        a = argv[argv.index("--author") + 1] if "--author" in argv else "main"
        ok, msg = check_patch(root, p, a)
        print(("PASS " if ok else "FAIL ") + msg)
        return 0 if ok else 1
    ok, msg = gate_owners(root)
    print(("PASS " if ok else "FAIL ") + GID + " " + NAME + " — " + msg)
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
