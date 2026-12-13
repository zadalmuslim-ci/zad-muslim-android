#!/usr/bin/env python3
"""G582 — الملف اللي اتكومّت لازم يكون بنفس بايتات اللي كتبته.

الغلطة اللي البوابة دي بتمنعها (٢٠٢٦-١٢-١٣): `docs/SEARCH.md` اتكومّت ومحتواه مكرر
(20,309 بايت بدل 11,592) لأن محرّر الويب اتملا مرتين، وأنا اتأكدت إن **جزء** من النص
موجود بدل ما أقيس **الملف كله**. وملف تاني اتكتب في مسار متضاعف `docs/docs/docs/`.

القاعدة: بعد أي كوميت من محرّر/واجهة ويب، الملف على الفرع يتقارن بالملف المحلي:
الحجم + sha256، وأي اختلاف أو 404 ⇒ **FAIL**. صفر بايت مش نجاح: ملف فاضي = MISSING.

الاستخدام:
    python3 tools/gate_commit_bytes.py --repo owner/name --branch B --path P --local FILE
    python3 tools/gate_commit_bytes.py --selftest
"""
import argparse
import hashlib
import os
import sys
import tempfile
import urllib.request


def sha256_bytes(b):
    return hashlib.sha256(b).hexdigest()


def fetch(repo, branch, path):
    url = "https://raw.githubusercontent.com/%s/%s/%s" % (repo, branch, path)
    req = urllib.request.Request(url, headers={"Cache-Control": "no-cache", "User-Agent": "gate-commit-bytes"})
    with urllib.request.urlopen(req, timeout=30) as r:
        return r.status, r.read()


def compare(local_bytes, remote_bytes):
    """(ok, reason)."""
    if len(local_bytes) == 0:
        return False, "الملف المحلي فاضي — صفر بايت = MISSING مش نجاح"
    if remote_bytes is None:
        return False, "الملف مش موجود على الفرع (404)"
    if len(remote_bytes) == 0:
        return False, "الملف على الفرع فاضي — صفر بايت = MISSING"
    if len(local_bytes) != len(remote_bytes):
        return False, "الحجم مختلف: محلي=%d على الفرع=%d" % (len(local_bytes), len(remote_bytes))
    a, b = sha256_bytes(local_bytes), sha256_bytes(remote_bytes)
    if a != b:
        return False, "نفس الحجم وبصمة مختلفة: محلي=%s على الفرع=%s" % (a[:16], b[:16])
    return True, "مطابق: %d بايت · sha256=%s" % (len(local_bytes), a)


def check(repo, branch, path, local):
    if not os.path.isfile(local):
        print("G582 MISSING: الملف المحلي مش موجود: %s" % local)
        return False
    local_bytes = open(local, "rb").read()
    try:
        status, remote = fetch(repo, branch, path)
    except urllib.error.HTTPError as e:
        if e.code == 404:
            remote = None
            status = 404
        else:
            print("G582 MISSING: الشبكة رجّعت %s" % e.code)
            return False
    except Exception as e:
        print("G582 MISSING: مقدرتش أقرا من الفرع (%s)" % e.__class__.__name__)
        return False
    ok, reason = compare(local_bytes, remote)
    print("G582 %s  %s@%s:%s — %s" % ("PASS" if ok else "FAIL", repo, branch, path, reason))
    return ok


def selftest():
    cases = []
    a = b"hello world\n"
    cases.append(("بايتات متطابقة ⇒ PASS", compare(a, a)[0] is True))
    cases.append(("حجم مختلف ⇒ FAIL", compare(a, a + b"x")[0] is False))
    cases.append(("نفس الحجم وبصمة مختلفة ⇒ FAIL", compare(b"abc", b"abd")[0] is False))
    cases.append(("ملف محلي فاضي ⇒ FAIL (صفر = MISSING)", compare(b"", b"")[0] is False))
    cases.append(("ملف على الفرع فاضي ⇒ FAIL", compare(a, b"")[0] is False))
    cases.append(("مش موجود على الفرع ⇒ FAIL", compare(a, None)[0] is False))
    failed = 0
    for name, passed in cases:
        print(("PASS  " if passed else "FAIL  ") + name)
        if not passed:
            failed += 1
    print("G582-SELFTEST: %s (%d/%d)" % ("PASS" if failed == 0 else "FAIL", len(cases) - failed, len(cases)))
    return failed == 0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo")
    ap.add_argument("--branch")
    ap.add_argument("--path")
    ap.add_argument("--local")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    if a.selftest:
        sys.exit(0 if selftest() else 1)
    if not (a.repo and a.branch and a.path and a.local):
        print("لازم --repo --branch --path --local، أو --selftest")
        sys.exit(2)
    sys.exit(0 if check(a.repo, a.branch, a.path, a.local) else 1)


if __name__ == "__main__":
    main()
