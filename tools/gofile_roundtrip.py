"""Round-trip check for a gofile upload: resolve the direct link with no cookies, download it,
compare sha256 + byte size with the file we uploaded.

Usage: python3 tools/gofile_roundtrip.py <downloadPageUrl> <localFile> <outDir> [guestToken]

gofile gives every upload its own guest token in the upload response; the contents API only returns the
file's direct link when that token is presented (the old shared web token stopped working).
Exit 0 = match, 1 = mismatch or unverifiable (prints why).
"""
import hashlib
import json
import os
import sys
import urllib.request

WT = "4fd6sg89d7s6"  # gofile's public guest token used by the web page


def get(url, data=None):
    req = urllib.request.Request(url, data=data, headers={"User-Agent": "Mozilla/5.0"})
    with urllib.request.urlopen(req, timeout=120) as r:
        return r.read()


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def main():
    page, local, out = sys.argv[1], sys.argv[2], sys.argv[3]
    guest = sys.argv[4] if len(sys.argv) > 4 else ""
    os.makedirs(out, exist_ok=True)
    code = page.rstrip("/").split("/")[-1]
    print("content code:", code)

    direct = ""
    for wt in ([guest] if guest else []) + [WT, ""]:
        url = "https://api.gofile.io/contents/%s" % code + (("?wt=" + wt) if wt else "")
        try:
            raw = get(url)
            json.dump(json.loads(raw), open(os.path.join(out, "meta.json"), "w"), ensure_ascii=False, indent=1)
            data = json.loads(raw).get("data", {})
            children = data.get("children") or {}
            if data.get("link"):
                direct = data["link"]
            for _, v in children.items():
                if v.get("link"):
                    direct = v["link"]
                    break
            if direct:
                break
        except Exception as e:  # noqa: BLE001
            print("api attempt failed:", type(e).__name__, e)

    print("direct link:", direct or "(none)")
    if not direct:
        print("ROUNDTRIP=UNVERIFIED no direct link in the api response")
        return 1

    back = os.path.join(out, "back.apk")
    with urllib.request.urlopen(urllib.request.Request(direct, headers={"User-Agent": "Mozilla/5.0"}), timeout=600) as r, open(back, "wb") as f:
        while True:
            b = r.read(1 << 20)
            if not b:
                break
            f.write(b)

    a, b = sha256(local), sha256(back)
    sa, sb = os.path.getsize(local), os.path.getsize(back)
    print("local ", sa, a)
    print("remote", sb, b)
    if a == b and sa == sb:
        print("ROUNDTRIP=MATCH")
        return 0
    print("ROUNDTRIP=MISMATCH")
    return 1


if __name__ == "__main__":
    sys.exit(main())
