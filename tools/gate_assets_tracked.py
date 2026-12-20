#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة: كل أصل مشحون في app/src/main/assets له أصل متتبَّع في الشجرة.

بتفشل لو:
  1. فيه ملف في assets مش متتبَّع في git (untracked/ignored) — يعني مش أصل، يعني هيضيع.
  2. فيه ملف على القرص مش في خريطة Integrity.kt (FILES) — يعني بيتشحن من غير بصمة.
  3. فيه مدخل في الخريطة مش على القرص — يعني بصمة لملف مش موجود.
  4. بصمة أو حجم ملف على القرص ≠ اللي في الخريطة.

الخريطة مولَّدة بـtools/sync_pins.py، وSelfRepairTest.integrityListMatchesAssets بيختبرها من جوه الكوتلن.
البوابة دي بتختبرها من بره قبل الترجمة، عشان الأحمر يطلع قبل أي gradle.

الاستخدام: python3 tools/gate_assets_tracked.py [tree] [--selftest]
"""
import hashlib
import apk_names
import os
import re
import subprocess
import sys

ASSETS = "app/src/main/assets"
KT = "app/src/main/java/com/zadmuslim/app2/Integrity.kt"
ENTRY = re.compile(r'"([^"]+)"\s+to\s+Pair\(\s*"([0-9a-f]{64})"\s*,\s*(\d+)L\s*\)')


def map_entries(kt_path):
    src = open(kt_path, encoding="utf-8").read()
    return {m.group(1): (m.group(2), int(m.group(3))) for m in ENTRY.finditer(src)}


def disk_files(tree):
    root = os.path.join(tree, ASSETS)
    out = {}
    for dp, _dn, fn in os.walk(root):
        for f in fn:
            p = os.path.join(dp, f)
            if os.path.isfile(p):
                out[os.path.relpath(p, root).replace(os.sep, "/")] = p
    return out


def git(tree, *args):
    r = subprocess.run(["git", "-C", tree] + list(args), capture_output=True, text=True)
    return r.returncode, r.stdout.strip(), r.stderr.strip()


def check(tree):
    bad = []
    rc, tracked_out, err = git(tree, "ls-files", ASSETS)
    if rc != 0:
        return ["git ls-files فشل: " + err]
    tracked = set(tracked_out.splitlines())
    rc, untracked_out, _ = git(tree, "ls-files", "--others", "--exclude-standard", ASSETS)
    untracked = [p for p in untracked_out.splitlines() if p.strip()]
    for p in untracked:
        bad.append("untracked: %s — مش أصل متتبَّع" % p)

    entries = map_entries(os.path.join(tree, KT))
    files = disk_files(tree)
    for rel, p in sorted(files.items()):
        # اسم المدخل في الـAPK مش اسم الملف في الشجرة (`X.gz.gz` بيشحن `X.gz`)
        apk = apk_names.apk_name(rel)
        if apk not in entries:
            bad.append("مش في Integrity.kt: %s" % rel)
            continue
        want_sha, want_size = entries[apk]
        size = os.path.getsize(p)
        if size != want_size:
            bad.append("حجم مختلف: %s — القرص %d · الخريطة %d" % (rel, size, want_size))
            continue
        h = hashlib.sha256()
        with open(p, "rb") as f:
            for b in iter(lambda: f.read(1 << 20), b""):
                h.update(b)
        if h.hexdigest() != want_sha:
            bad.append("بصمة مختلفة: %s" % rel)
    by_apk = {apk_names.apk_name(r): r for r in files}
    for rel in sorted(entries):
        if rel not in by_apk:
            bad.append("في Integrity.kt ومش على القرص: %s" % rel)
    return bad, len(files), len(tracked), len(entries)


def selftest():
    import tempfile
    d = tempfile.mkdtemp()
    tree = os.path.join(d, "t")
    os.makedirs(os.path.join(tree, ASSETS, "sub"))
    os.makedirs(os.path.dirname(os.path.join(tree, KT)))
    p = os.path.join(tree, ASSETS, "sub", "a.js")
    open(p, "wb").write(b"hello")
    sha = hashlib.sha256(b"hello").hexdigest()
    open(os.path.join(tree, KT), "w").write('object Integrity {\n    val FILES: Map<String, Pair<String, Long>> = mapOf(\n        "sub/a.js" to Pair("%s", 5L),\n    )\n}\n' % sha)
    for cmd in (["init", "-q"], ["add", "-A"], ["-c", "user.email=a@b", "-c", "user.name=a", "commit", "-qm", "x"]):
        rc, _o, e = git(tree, *cmd)
        if rc != 0:
            print("SELFTEST FAIL (git %s: %s)" % (cmd[0], e))
            return 1
    ok = True
    bad, nf, nt, ne = check(tree)
    print("  clean tree => %d مشاكل (متوقع 0) · files=%d tracked=%d map=%d" % (len(bad), nf, nt, ne))
    ok = ok and not bad and nf == 1 and ne == 1

    open(os.path.join(tree, ASSETS, "sub", "new.js"), "wb").write(b"x")
    bad, _nf, _nt, _ne = check(tree)
    hit = any("untracked" in b for b in bad)
    print("  +ملف غير متتبَّع => %s" % ("اتمسك" if hit else "مااتمسكش"))
    ok = ok and hit
    os.remove(os.path.join(tree, ASSETS, "sub", "new.js"))

    open(p, "wb").write(b"hellO")
    bad, _nf, _nt, _ne = check(tree)
    hit = any("بصمة مختلفة" in b for b in bad)
    print("  تغيير بايت => %s" % ("اتمسك" if hit else "مااتمسكش"))
    ok = ok and hit
    print("SELFTEST", "OK" if ok else "FAIL")
    return 0 if ok else 1


def main():
    args = [a for a in sys.argv[1:] if a != "--selftest"]
    if "--selftest" in sys.argv:
        return selftest()
    tree = args[0] if args else "."
    res = check(tree)
    if isinstance(res, list):
        print("FAIL " + res[0])
        return 1
    bad, nf, nt, ne = res
    print("== assets: %d ملف على القرص · %d متتبَّع في git · %d في Integrity.kt" % (nf, nt, ne))
    if bad:
        for b in bad[:40]:
            print("   " + b)
        if len(bad) > 40:
            print("   … و%d مشكلة كمان" % (len(bad) - 40))
        print("FAIL %d مشكلة" % len(bad))
        return 1
    print("PASS كل أصل مشحون متتبَّع، وبصمته وحجمه مطابقين لـIntegrity.kt")
    return 0


if __name__ == "__main__":
    sys.exit(main())
