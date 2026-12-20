#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""corpus-src-v1 — ينزّل أصول الكوربس من OpenITI **بالـSHA** مش من `master`.

ليه: `raw.githubusercontent.com/.../master/...` بيتغيّر من غير ما حد يعرف.
البصمة (sha256) في الـTSV كانت بتتحقق، لكن اللي بيتنزّل هو آخر `master` —
يعني نفس الاسم ممكن يبقى محتوى تاني. الحل: نحلّ `master` ⇒ commit SHA مرة واحدة،
وننزّل من الـSHA ده، ونكتب الـSHA في `SOURCES_PIN.txt` جوه الحزمة.

الاستخدام:
  python3 tools/corpus_src_v1.py \
      --tsv tools/SOURCES_URLS.tsv \
      --out-dir final_pack/sources \
      --pin final_pack/SOURCES_PIN.txt

  # إثبات إن الحارس حيّ: نقلب بايت في أول ملف، ولازم التحقق يفشل ويسمّي الملف.
  python3 tools/corpus_src_v1.py --tsv ... --out-dir ... --pin ... --canary

قواعد:
  * مفيش رقم مكتوب بالإيد. عدد الملفات = عدد صفوف الـTSV وقت التشغيل.
  * مفيش تنزيل من `master`. لو `git ls-remote` مش متاح، السكربت بيقف ويقول كده
    (مش بيرجع لـ`master` كخطة بديلة).
  * أي ملف مش مطابق لـsha256 ⇒ فشل، والرسالة بتسمّي الملف والرقمين.
"""
import argparse
import hashlib
import os
import re
import subprocess
import sys
import time
import urllib.request

RAW = "https://raw.githubusercontent.com"


def die(msg, rc=1):
    sys.stderr.write("FAIL: %s\n" % msg)
    sys.exit(rc)


def read_tsv(path):
    """يرجّع [(name, url, sha256)] — العناوين من صف الهيدر، مش مفترضة."""
    with open(path, "r", encoding="utf-8") as fh:
        lines = [ln.rstrip("\n") for ln in fh if ln.strip()]
    if not lines:
        die("الـTSV فاضي: %s" % path)
    header = [h.strip() for h in lines[0].split("\t")]
    if len(header) != 3:
        die("هيدر الـTSV مش 3 أعمدة (لقيته %d): %s" % (len(header), header))
    rows = []
    for i, ln in enumerate(lines[1:], start=2):
        parts = ln.split("\t")
        if len(parts) != 3:
            die("سطر %d في الـTSV مش 3 أعمدة: %r" % (i, ln[:120]))
        name, url, sha = (p.strip() for p in parts)
        if not re.fullmatch(r"[0-9a-f]{64}", sha):
            die("سطر %d: sha256 مش 64 hex: %r" % (i, sha))
        rows.append((name, url, sha))
    return rows


def split_url(url):
    """raw.githubusercontent.com/<owner>/<repo>/<ref>/<path> ⇒ (owner, repo, ref, path)."""
    m = re.match(r"^https://raw\.githubusercontent\.com/([^/]+)/([^/]+)/([^/]+)/(.+)$", url)
    if not m:
        die("رابط مش بالشكل المتوقع: %s" % url)
    owner, repo, ref, path = m.groups()
    if ref != "master":
        # لو الـTSV بقى فيه SHA أصلًا، ما فيش داعي نحلّ حاجة.
        pass
    return owner, repo, ref, path


def resolve_master(owner, repo):
    """master ⇒ commit SHA. مفيش رجوع لـmaster لو فشل."""
    url = "https://github.com/%s/%s.git" % (owner, repo)
    try:
        out = subprocess.run(
            ["git", "ls-remote", url, "refs/heads/master"],
            stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=120, check=False,
        )
    except FileNotFoundError:
        die("git مش موجود على الرانر — مفيش حلّ لـmaster ⇒ SHA. محتاج بديل من main.")
    except subprocess.TimeoutExpired:
        die("git ls-remote استنى أكتر من 120 ثانية على %s" % url)
    if out.returncode != 0:
        die("git ls-remote فشل على %s (rc=%d): %s\n"
            "لو الشبكة مقفولة من الرانر، ده مش عيب في السكربت — قول لـmain وهو يدبّر البديل."
            % (url, out.returncode, out.stderr.decode("utf-8", "replace").strip()[:400]))
    for line in out.stdout.decode("utf-8", "replace").splitlines():
        parts = line.split()
        if len(parts) == 2 and parts[1] == "refs/heads/master":
            return parts[0]
    die("ls-remote رجع صفر سطر لـrefs/heads/master على %s" % url)


def fetch(url):
    req = urllib.request.Request(url, headers={"User-Agent": "zad-corpus-src-v1"})
    with urllib.request.urlopen(req, timeout=180) as resp:
        return resp.read()


def sha256_of(data):
    return hashlib.sha256(data).hexdigest()


def verify(rows, blobs):
    """يرجّع قائمة المشاكل. فاضية = كله مطابق. الرسائل بتسمّي الملف."""
    problems = []
    for (name, _url, want) in rows:
        if name not in blobs:
            problems.append("ناقص: %s" % name)
            continue
        got = sha256_of(blobs[name])
        if got != want:
            problems.append("%s: sha256 مش مطابق — متوقع %s · اللي عندي %s" % (name, want, got))
    return problems


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tsv", required=True)
    ap.add_argument("--out-dir", required=True)
    ap.add_argument("--pin", required=True)
    ap.add_argument("--canary", action="store_true",
                    help="يقلب بايت في أول ملف ويأكد إن التحقق بيفشل ويسمّي الملف")
    args = ap.parse_args()

    rows = read_tsv(args.tsv)
    total = len(rows)
    print("SOURCES=%d (من الـTSV نفسه، مش رقم مكتوب بالإيد)" % total)

    # 1) حلّ master ⇒ SHA لكل ريبو على حدة، مرة واحدة.
    repos = {}
    for (_name, url, _sha) in rows:
        owner, repo, ref, _path = split_url(url)
        key = (owner, repo)
        if key in repos:
            continue
        if re.fullmatch(r"[0-9a-f]{40}", ref):
            repos[key] = ref
            print("PIN  %s/%s = %s (من الـTSV مباشرة)" % (owner, repo, ref))
        else:
            sha = resolve_master(owner, repo)
            repos[key] = sha
            print("PIN  %s/%s master ⇒ %s" % (owner, repo, sha))

    # 2) تنزيل من الـSHA.
    os.makedirs(args.out_dir, exist_ok=True)
    blobs = {}
    for (name, url, _sha) in rows:
        owner, repo, _ref, path = split_url(url)
        pinned = repos[(owner, repo)]
        pinned_url = "%s/%s/%s/%s/%s" % (RAW, owner, repo, pinned, path)
        data = fetch(pinned_url)
        blobs[name] = data
        print("GET  %s · %d بايت · من %s" % (name, len(data), pinned_url))

    # 3) التحقق.
    problems = verify(rows, blobs)
    if problems:
        sys.stderr.write("FAIL: %d مشكلة من %d ملف:\n" % (len(problems), total))
        for p in problems:
            sys.stderr.write("  - %s\n" % p)
        return 1
    print("SHA256 OK %d/%d" % (total, total))

    # 4) الحارس لازم يكون حيّ: نقلب بايت، والتحقق لازم يفشل ويسمّي أول ملف.
    if args.canary:
        first = rows[0][0]
        mutated = bytearray(blobs[first])
        if not mutated:
            die("أول ملف فاضي — مش هقدر أعمل canary")
        mutated[0] = mutated[0] ^ 0x01
        bad = dict(blobs)
        bad[first] = bytes(mutated)
        found = verify(rows, bad)
        named = [p for p in found if p.startswith(first + ":")]
        if not named:
            die("CANARY ميّت: قلبت بايت في %s والتحقق عدّاه. الحارس مش شغال." % first)
        print("CANARY OK — قلبت بايت في %s والتحقق مسكه: %s" % (first, named[0][:160]))

    # 5) الكتابة + الـpin جوه الحزمة.
    for (name, _url, want) in rows:
        with open(os.path.join(args.out_dir, name), "wb") as fh:
            fh.write(blobs[name])
    with open(args.pin, "w", encoding="utf-8") as fh:
        fh.write("# SOURCES_PIN — OpenITI, منزّل بالـSHA مش من master\n")
        fh.write("# اتولّد: %s\n" % time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()))
        fh.write("# tsv: %s\n" % args.tsv)
        fh.write("# sources: %d\n" % total)
        fh.write("#\n# repo\tmaster_sha\n")
        for (owner, repo) in sorted(repos):
            fh.write("%s/%s\t%s\n" % (owner, repo, repos[(owner, repo)]))
        fh.write("#\n# file\tsha256\tbytes\n")
        for (name, _url, want) in rows:
            fh.write("%s\t%s\t%d\n" % (name, want, len(blobs[name])))
    print("PIN  %s (%d ملف · %d ريبو)" % (args.pin, total, len(repos)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
