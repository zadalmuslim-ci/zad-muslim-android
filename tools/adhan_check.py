#!/usr/bin/env python3
# © زاد المسلم · 2026
"""فحص وحدة الأذان من غير Gradle: نفس قواعد AdhanIntegrityTest لكن على الملفات مباشرة.

الاستخدام:  python3 tools/adhan_check.py <src-root>
يخرج JSON فيه النتيجة والأرقام المقيسة، وكود الخروج 0 لو كل القواعد عدّت.
"""
import json, os, sys

def check(root):
    raw_dir = os.path.join(root, "app/src/main/res/raw")
    man = os.path.join(root, "app/src/main/assets/adhan/muezzins.json")
    out = {"root": root, "rules": {}, "measured": {}}
    if not os.path.isfile(man):
        out["rules"]["manifest_exists"] = False
        return out, 1
    raw = {}
    if os.path.isdir(raw_dir):
        for f in sorted(os.listdir(raw_dir)):
            if f.startswith("azan_") and f.endswith(".ogg"):
                p = os.path.join(raw_dir, f)
                b = open(p, "rb").read()
                raw[f[len("azan_"):-len(".ogg")]] = (len(b), b[:4] == b"OggS")
    try:
        entries = json.load(open(man, encoding="utf-8"))
    except Exception as e:
        out["rules"]["manifest_parses"] = False
        out["measured"]["error"] = e.__class__.__name__
        return out, 1
    keys = [e.get("key") or "" for e in entries]
    names = [(e.get("name") or "") for e in entries]
    nums = [e.get("n") for e in entries]

    no_file = sorted(k for k in keys if k and k not in raw)
    no_key = [i + 1 for i, k in enumerate(keys) if not k]
    orphans = sorted(set(raw) - set(keys))
    dup_keys = sorted({k for k in keys if keys.count(k) > 1 and k})
    dup_nums = sorted({n for n in nums if nums.count(n) > 1})
    empty_names = [nums[i] for i, nm in enumerate(names) if not nm.strip()]
    blank_files = sorted(k for k, (n, ok) in raw.items() if n == 0)
    bad_magic = sorted(k for k, (n, ok) in raw.items() if not ok)
    numbered = [nums[i] for i, nm in enumerate(names) if not nm.strip() or nm.strip() == "غير معروف"]

    out["measured"] = {
        "entries": len(entries), "raw_files": len(raw),
        "entries_with_key": sum(1 for k in keys if k), "entries_without_key": len(no_key),
        "entries_with_no_raw_file": no_file, "orphan_raw_files": orphans,
        "duplicate_keys": dup_keys, "duplicate_nums": dup_nums,
        "empty_names": empty_names, "zero_byte_files": blank_files, "bad_ogg_magic": bad_magic,
        "names_not_established_shown_as_numbered": numbered,
    }
    out["rules"] = {
        "manifest_exists": True, "manifest_parses": True,
        "every_entry_has_key": not no_key,
        "every_entry_has_raw_file": not no_file,
        "every_raw_file_has_entry": not orphans,
        "no_duplicate_key": not dup_keys,
        "no_empty_name": not empty_names,
        "n_unique_and_sequential": not dup_nums and sorted(x for x in nums if isinstance(x, int)) == list(range(1, len(entries) + 1)),
        "every_file_nonzero": not blank_files,
        "every_file_is_ogg": not bad_magic,
    }
    ok = all(v for k, v in out["rules"].items() if k != "manifest_exists") and out["rules"]["manifest_exists"]
    out["pass"] = ok
    return out, 0 if ok else 2

if __name__ == "__main__":
    root = sys.argv[1] if len(sys.argv) > 1 else "."
    out, code = check(root)
    print(json.dumps(out, ensure_ascii=False, indent=1))
    sys.exit(code)
