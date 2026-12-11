#!/usr/bin/env python3
# © زاد المسلم · 2026
"""يفتح كل باك فعليًا ويقيسه من الداخل — مش بيقارن بجدول.

الاستخدام:  python3 tools/pack_verify.py <pack> [<pack> ...]
لكل باك: الحجم · sha256 · الإصدار · عدد الملفات · أول وآخر مفتاح · وجود المانيفست وحجمه · أول ٥ مسارات.
الباك اللي مش بيفتح = تالف (يُطبع TALF ولا يُفترض أنه «جدول قديم»).

المخرج: سطر JSON لكل باك + سطر جدول نظيف في الآخر بالصيغة اللي `gate_pack_hash.py` بيقراها:
    name<TAB>bytes<TAB>sha256
"""
import hashlib, json, os, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
try:
    from zpk_v2 import Zpk
except Exception:  # zpk_v2.py جنب السكربت أو في نفس المجلد
    from importlib import import_module
    Zpk = import_module("zpk_v2").Zpk


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        while True:
            b = f.read(1 << 20)
            if not b:
                break
            h.update(b)
    return h.hexdigest()


def measure(path):
    out = {"path": path, "bytes": os.path.getsize(path), "sha256": sha256(path)}
    try:
        z = Zpk(path)
        names = sorted(z.files)
        out["opens"] = True
        out["version"] = z.ver
        out["files"] = len(names)
        out["first"] = names[0] if names else ""
        out["last"] = names[-1] if names else ""
        out["head"] = names[:5]
        man = [n for n in names if "manifest" in n.lower()]
        out["manifest_entries"] = man
        out["manifest_bytes"] = {n: z.files[n][1] for n in man}
    except Exception as e:
        out["opens"] = False
        out["error"] = e.__class__.__name__ + ": " + str(e)[:120]
    return out


if __name__ == "__main__":
    rows = []
    for p in sys.argv[1:]:
        if not os.path.isfile(p):
            print(json.dumps({"path": p, "opens": False, "error": "missing"}, ensure_ascii=False))
            continue
        m = measure(p)
        rows.append(m)
        print(json.dumps(m, ensure_ascii=False))
    print("\n# جدول نظيف بالصيغة اللي gate_pack_hash.py بيقراها (سطر لكل باك موجود وفُتح فعلًا):")
    for m in rows:
        if m.get("opens"):
            print("%s\t%d\t%s" % (os.path.basename(m["path"]), m["bytes"], m["sha256"]))
