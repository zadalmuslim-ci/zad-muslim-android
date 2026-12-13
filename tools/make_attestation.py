#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""BUILD_ATTESTATION — إثبات بناء **حتمي**، بيتولّد بعد التوقيع، جنب الـAPK مش جوّاه.

ليه جنب الـAPK: جوّه `assets` بيبقى جزء من بصمة الـAPK، فمستحيل يحتوي بصمته، وأي تعديل فيه يكسر
توقيع v3 (main، 2026-12-13).

الحتمية: صفر `os.urandom` · صفر `time.time()` · صفر `datetime.now()` · `commit_date` من git ·
مفاتيح مرتّبة · `separators=(',',':')` · LF · `ensure_ascii=False`. **الاختبار الإلزامي: ولّده
مرتين ⇒ نفس الـsha256** (`--verify-deterministic`).

التوقيع: RSA PKCS#1 v1.5 عبر `openssl dgst -sha256 -sign` — حتمي. **ممنوع RSA-PSS** (عشوائي).

  python3 tools/make_attestation.py --apk OUT/app.apk --out OUT/BUILD_ATTESTATION.json \
      --key att.json --workflow deliver.yml [--gates-report gates_report.json] [--cert SHA]
  python3 tools/make_attestation.py --apk OUT/app.apk --out X.json --key k --verify-deterministic
"""
import argparse
import hashlib
import json
import os
import subprocess
import sys


def sha256_file(p):
    h = hashlib.sha256()
    with open(p, "rb") as f:
        for b in iter(lambda: f.read(1 << 20), b""):
            h.update(b)
    return h.hexdigest()


def git(root, *args):
    r = subprocess.run(["git", "-C", root] + list(args), capture_output=True, text=True)
    return r.stdout.strip() if r.returncode == 0 else ""


def packs(root):
    """بصمات الباكات المشحونة (مفتاح = اسم الباك)."""
    out = {}
    for base in ("app/src/main/assets", "app/src/main/assets/data"):
        d = os.path.join(root, base)
        if not os.path.isdir(d):
            continue
        for f in sorted(os.listdir(d)):
            if f.endswith(".pack"):
                out[f] = sha256_file(os.path.join(d, f))
    return out


def cert_sha(apk):
    """cert_sha256 من apksigner لو موجود (وإلا فاضي — والبوابة بتفشل)."""
    try:
        r = subprocess.run(["apksigner", "verify", "--print-certs", apk],
                           capture_output=True, text=True, timeout=120)
        for ln in (r.stdout or "").splitlines():
            if "SHA-256" in ln and "certificate" in ln.lower():
                return ln.split(":")[-1].strip().lower()
    except Exception:
        pass
    return ""


def build(apk, root, workflow, gates_report=None, cert=None):
    st = os.stat(apk)
    d = {
        "schema": 1,
        "commit": git(root, "rev-parse", "HEAD"),
        "commit_date": git(root, "show", "-s", "--format=%cI", "HEAD"),
        "workflow": workflow,
        "builder": {"python": sys.version.split()[0], "platform": sys.platform},
        "artifact": {"name": os.path.basename(apk), "bytes": st.st_size, "sha256": sha256_file(apk)},
        "signing": {"cert_sha256": (cert or cert_sha(apk) or "").lower()},
        "inputs": {"packs": packs(root)},
        # العشوائي **مش** جوّه الإثبات — إعلان بس (main: keys.bin وشرائح v3)
        "nondeterminism": [
            "keys.bin: يُولَّد بـos.urandom عند أول تشغيل (مفتاح الجهاز) — مش جزء من الإثبات",
            "شرائح v3: مفتاح كل باك مقفول مشتق من keys.bin — البصمة تتحقق من الملف لا من المفتاح",
        ],
    }
    cm = os.path.join(root, "app/src/main/assets/content_manifest.txt")
    if os.path.isfile(cm):
        d["inputs"]["content_manifest_sha256"] = sha256_file(cm)
    if gates_report and os.path.isfile(gates_report):
        try:
            rep = json.load(open(gates_report, encoding="utf-8"))
            tally = rep.get("summary", {}).get("tally", {})
            # 2026-12-13 (main): N/A مش كفاية — لازم **السبب الحرفي** لكل بوابة في الإثبات،
            # والعدد. كده «صفر حماية» مستحيل يعدّي بصمت: الرقم بيتنشر مع البناء.
            na = []
            for row in (rep.get("gates") or []) + (rep.get("subproc") or []):
                if row.get("verdict") == "N/A":
                    na.append({"gate": row.get("id"), "reason": (row.get("detail") or "").strip()})
            if (rep.get("coverage") or {}).get("verdict") == "N/A":
                na.append({"gate": "gate_coverage",
                           "reason": ((rep.get("coverage") or {}).get("detail") or "").strip()})
            na.sort(key=lambda x: str(x.get("gate")))
            d["gates"] = {"total": rep.get("summary", {}).get("total", 0),
                          "fail": tally.get("FAIL", 0), "skipped": tally.get("SKIP", 0),
                          "na_count": len(na), "na": na,
                          "report_sha256": sha256_file(gates_report)}
        except Exception:
            d["gates"] = {"total": 0, "fail": 0, "skipped": 0, "na": 0, "report_sha256": ""}
    return d


def canonical(d):
    return json.dumps(d, ensure_ascii=False, sort_keys=True, separators=(",", ":")).encode("utf-8")


def sign(payload, key):
    r = subprocess.run(["openssl", "dgst", "-sha256", "-sign", key],
                       input=payload, capture_output=True)
    if r.returncode != 0:
        raise SystemExit("openssl sign فشل: " + r.stderr.decode("utf-8", "replace")[:200])
    return r.stdout


def pubkey_sha(key):
    r = subprocess.run(["openssl", "rsa", "-in", key, "-pubout"], capture_output=True)
    return hashlib.sha256(r.stdout).hexdigest() if r.returncode == 0 else ""


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("--apk", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--key", required=True, help="مفتاح RSA مستقل عن مفتاح توقيع الـAPK")
    ap.add_argument("--root", default=".")
    ap.add_argument("--workflow", default="deliver.yml")
    ap.add_argument("--gates-report", default="")
    ap.add_argument("--cert", default="")
    ap.add_argument("--verify-deterministic", action="store_true")
    a = ap.parse_args(argv)
    if not os.path.isfile(a.apk):
        print("FAIL: الـAPK مش موجود: " + a.apk)
        return 1
    d = build(a.apk, a.root, a.workflow, a.gates_report or None, a.cert or None)
    payload = canonical(d)
    if a.verify_deterministic:
        d2 = build(a.apk, a.root, a.workflow, a.gates_report or None, a.cert or None)
        if canonical(d2) != payload:
            print("FAIL: الإثبات مش حتمي — توليدين أعطوا محتوى مختلف")
            return 1
        print("PASS: توليدين ⇒ نفس المحتوى · sha256=%s" % hashlib.sha256(payload).hexdigest()[:16])
    sig = sign(payload, a.key)
    doc = dict(d)
    doc["signature"] = {"alg": "rsa-pkcs1v15-sha256", "pubkey_sha256": pubkey_sha(a.key),
                        "sig_b64": __import__("base64").b64encode(sig).decode()}
    with open(a.out, "wb") as f:
        f.write(json.dumps(doc, ensure_ascii=False, sort_keys=True, indent=1).encode("utf-8") + b"\n")
    print("ATTESTATION %s · bytes=%d · sha256=%s · commit=%s"
          % (a.out, os.path.getsize(a.out), d["artifact"]["sha256"][:16], d["commit"][:8]))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
