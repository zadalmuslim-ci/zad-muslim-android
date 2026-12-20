#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""tools/gen_content_backlog.py — يولّد tools/CONTENT_BACKLOG.tsv من الشجرة.

2026-12-12 (قرار main): المخزون ملف **مشتق**، مش سجل مكتوب بالإيد. قبل كده السجل كان
مكتوب يدوي، فبعد ما الشجرة اتغيّرت بقى فيه ٦٣ شاشة ليها محتوى مسجّلة كمخزون، وG111 كانت
بتحمر على الشجرة السليمة. المعادلة عايشة في `gates.g111_state()` مرة واحدة: البوابة
والمولّد بيسألوا نفس الدالة، فمستحيل يختلفوا.

الأوامر:
  (بلا خيار)  يطبع الملف على الشاشة
  --write     يكتب tools/CONTENT_BACKLOG.tsv
  --check     يقارن الملف بالمشتق من الشجرة · exit 1 لو مختلف (خطوة CI)
  --canary    يزرع سطر غلط ويتأكد إن --check بيرجّع 1، وبعدين يرجّع الملف

الجذر positional (زي integration_map.py)، وأي خيار مش معروف ⇒ exit 2. صفر شاشة معروضة ⇒ exit 3.
"""
import argparse
import importlib.util
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
REL = os.path.join("tools", "CONTENT_BACKLOG.tsv")
HEADER = "screen\tstate\tmissing_source\n"


def _gates():
    spec = importlib.util.spec_from_file_location("zad_gates", os.path.join(HERE, "gates.py"))
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


def render(root):
    st = _gates().g111_state(root)
    if not st["exposed"]:
        raise SystemExit("خطأ: صفر شاشة معروضة من %s — الشجرة غلط أو المسار مش جذر الريبو" % root)
    out = [HEADER]
    for name in sorted(st["backlog"]):
        out.append("%s\tneeds_content\t%s\n" % (name, st["backlog"][name]))
    return "".join(out)


def check(root, path):
    if not os.path.isfile(path):
        print("CHECK FAILED: %s مش موجود — شغّل --write" % path)
        return 1
    old = open(path, encoding="utf-8").read()
    new = render(root)
    if old != new:
        ol, nl = old.splitlines(), new.splitlines()
        for i in range(max(len(ol), len(nl))):
            o = ol[i] if i < len(ol) else "<missing>"
            n = nl[i] if i < len(nl) else "<missing>"
            if o != n:
                print("CHECK FAILED: سطر %d\n  في الملف: %s\n  من الشجرة: %s" % (i + 1, o[:160], n[:160]))
                break
        print("الملف متأخر عن الشجرة — شغّل: python3 tools/gen_content_backlog.py . --write")
        return 1
    print("CHECK OK: CONTENT_BACKLOG.tsv مطابق للشجرة (%d صف)" % (len(new.splitlines()) - 1))
    return 0


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("root", nargs="?", default=".")
    ap.add_argument("--write", action="store_true")
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--canary", action="store_true")
    a = ap.parse_args(argv[1:])
    root = os.path.abspath(a.root)
    path = os.path.join(root, REL)
    text = render(root)
    if a.canary:
        os.makedirs(os.path.dirname(path), exist_ok=True)
        open(path, "w", encoding="utf-8").write(text)
        rows = text.splitlines()
        if len(rows) < 2:
            print("CANARY FAILED: مفيش صف أزرع فيه")
            return 2
        bad = rows[:]
        bad[1] = "zzGhostCanary\tneeds_content\tمزروع"
        open(path, "w", encoding="utf-8").write("\n".join(bad) + "\n")
        rc = check(root, path)
        open(path, "w", encoding="utf-8").write(text)
        print("CANARY: زرعت صف غلط -> check rc=%d (المطلوب 1)" % rc)
        return 0 if rc == 1 else 1
    if a.check:
        return check(root, path)
    if a.write:
        os.makedirs(os.path.dirname(path), exist_ok=True)
        open(path, "w", encoding="utf-8").write(text)
        print("wrote %s (%d صف)" % (path, len(text.splitlines()) - 1))
        return 0
    sys.stdout.write(text)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
