#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G56 (مقترحة): ملف شجرة بنفس مسار مدخل باك **متشحن** — الباك بيخفيه.

ليه: `BookPack.volumeJs()` بيجرّب القراء قبل `assetLoader`، فأي ملف في الشجرة مساره = مسار مدخل باك
بيتقرا من الباك، وإصلاح الشجرة مش بيوصل للمستخدم. و`stage_packs.seal()` بيختم من نسخة v2 محفوظة
وبينسخها مرة واحدة (`if not os.path.exists(v2)`)، فأول ختم بيجمّد المحتوى.

تمييز لازم: **مانيفست بلا `.pack` جنبه = مخلفة باك متقاعد، مش تعارض.** الـAPK بيشحن `oi_new6.pack`
و`fatawa_plain.pack` بس، و`zadlib_apk`/`zadlib_vol2`/`gap252` متقاعدين (`Packs.kt:11`) وقرّاؤهم
مش بيتحطّ لهم قيمة أصلًا. فمانيفستاتهم بتتخطى بسبب مكتوب، مش بتفشّل البوابة.

الحالات:
  باك موجود + تعارض مسار            → FAIL
  باك موجود + صفر تعارض             → PASS
  كل المانيفستات يتيمة              → N/A («مفيش باك متشحن — مفيش حاجة تخفي»)
  مانيفست تالف/بصمته غلط مع باك موجود → N/A بسببه (مش PASS)

الاستخدام:
  python3 tools/gate_manifest_shadow.py <tree>
  python3 tools/gate_manifest_shadow.py --selftest
الخروج: 0 PASS · 1 FAIL · 2 N/A
"""
import glob
import hashlib
import io
import os
import shutil
import sys
import tempfile

HEADER = "ZPKMANIFEST2"
END = "ZPKMANIFEST2-END"
ASSETS = os.path.join("app", "src", "main", "assets")


def parse_manifest(path):
    """(entries, خطأ). entries = [(path, sha256)] بعد التحقق من الهيدر والعدد والبصمة."""
    try:
        text = io.open(path, encoding="utf-8", errors="replace").read()
    except Exception as e:
        return None, "مش مقروء: %s" % e
    lines = [l for l in text.split("\n") if l]
    if not lines or not lines[0].startswith(HEADER + " "):
        return None, "هيدر مش ZPKMANIFEST2"
    if not lines[-1].startswith(END + " "):
        return None, "نهاية المانيفست ناقصة"
    body = "\n".join(lines[:-1]) + "\n"
    if lines[-1][len(END) + 1:] != hashlib.sha256(body.encode("utf-8")).hexdigest():
        return None, "بصمة المانيفست غلط"
    try:
        n = int(lines[0][len(HEADER) + 1:])
    except ValueError:
        return None, "عدد المدخلات مش رقم"
    ents = []
    for l in lines[1:-1]:
        parts = l.split(" ", 1)
        if len(parts) != 2 or len(parts[0]) != 64:
            return None, "سطر مش بصيغة <sha256> <path>"
        ents.append((parts[1], parts[0]))
    if len(ents) != n:
        return None, "العدد %d والمعلن %d" % (len(ents), n)
    return ents, None


def pack_beside(manifest):
    """الباك اللي جنب المانيفست: `<name>.manifest` → `<name>.pack` في نفس المجلد."""
    base = manifest[: -len(".manifest")] if manifest.endswith(".manifest") else manifest
    for c in (base + ".pack", base + ".pack".upper()):
        if os.path.isfile(c):
            return c
    return None


def tree_hits(root, path):
    out = []
    for c in (os.path.join(root, ASSETS, path),
              os.path.join(root, ASSETS, "vol", path),
              os.path.join(root, path)):
        if os.path.isfile(c) and not c.endswith(".pack"):
            out.append(os.path.relpath(c, root))
    return out


def run(root):
    assets = os.path.join(root, ASSETS)
    if not os.path.isdir(assets):
        return None, "غير مقيس: مفيش %s" % ASSETS
    mans = sorted(glob.glob(os.path.join(assets, "**", "*.manifest"), recursive=True))
    packs = sorted(glob.glob(os.path.join(assets, "**", "*.pack"), recursive=True))
    if not mans:
        if packs:
            return False, "باك=%d بلا مانيفست — مش مقيس: مفيش مرجع أعرف منه المسارات" % len(packs)
        return True, "مانيفستات=0 · باكات=0 — مفيش باك متشحن يخفي أي ملف"
    live, orphan, broken = [], [], []
    for m in mans:
        pk = pack_beside(m)
        if pk is None:
            orphan.append(os.path.basename(m))
            continue
        ents, err = parse_manifest(m)
        if ents is None:
            broken.append((os.path.basename(m), err))
            continue
        live.append((m, pk, ents))
    if broken:
        return None, "غير مقيس: %s — %s" % (broken[0][0], broken[0][1])
    if not live:
        return None, "غير مقيس: كل المانيفستات يتيمة بلا .pack (%d) — مفيش باك متشحن يخفي حاجة" % len(orphan)
    checked = 0
    hits = []
    for m, pk, ents in live:
        for path, _sh in ents:
            checked += 1
            for h in tree_hits(root, path):
                hits.append((os.path.basename(m), path, h))
    if checked == 0:
        return None, "غير مقيس: صفر مدخل في الباكات المتشحنة (صفر عدّاد = FAIL)"
    line = "باكات_متشحنة=%d · مدخلات=%d · ملفات_شجرة_مخفية=%d · مانيفستات_يتيمة=%d%s" % (
        len(live), checked, len(hits), len(orphan),
        (" [" + ", ".join(o.replace(".manifest", "") for o in orphan[:4]) + "]") if orphan else "")
    if hits:
        line += " · " + " · ".join("%s↔%s" % (p, h) for _m, p, h in hits[:5])
        return False, line
    return True, line


def _write_manifest(path, paths):
    body = HEADER + " %d\n" % len(paths) + "".join(("a" * 64) + " " + p + "\n" for p in paths)
    open(path, "w", encoding="utf-8").write(body + END + " " + hashlib.sha256(body.encode()).hexdigest() + "\n")


def selftest():
    ok = True
    tmp = tempfile.mkdtemp(prefix="g56_")
    try:
        # ١. باك متشحن + مدخل مش على الشجرة ⇒ PASS
        t1 = os.path.join(tmp, "live_clean")
        a1 = os.path.join(t1, ASSETS)
        os.makedirs(a1)
        _write_manifest(os.path.join(a1, "x.manifest"), ["data/bz/bz_001.js"])
        open(os.path.join(a1, "x.pack"), "wb").write(b"ZPK1")
        r, line = run(t1)
        print("١ باك سليم:", "PASS" if r is True else "FAIL", "—", line)
        ok &= (r is True)

        # ٢. عطل مزروع: نفس المسار على الشجرة ⇒ FAIL
        t2 = os.path.join(tmp, "live_shadow")
        shutil.copytree(t1, t2)
        a2 = os.path.join(t2, ASSETS)
        os.makedirs(os.path.join(a2, "data", "bz"))
        open(os.path.join(a2, "data", "bz", "bz_001.js"), "w").write("window.DB=1;")
        r2, line2 = run(t2)
        caught = (r2 is False) and ("data/bz/bz_001.js" in line2)
        print("٢ عطل مزروع:", "أمسكت" if caught else "فوتت", "—", line2)
        ok &= caught

        # ٣. مانيفست يتيم بلا باك ⇒ N/A بسبب، مش FAIL
        t3 = os.path.join(tmp, "orphan")
        a3 = os.path.join(t3, ASSETS)
        os.makedirs(a3)
        _write_manifest(os.path.join(a3, "zadlib_apk.manifest"), ["data/qis.js"])
        os.makedirs(os.path.join(a3, "data"))
        open(os.path.join(a3, "data", "qis.js"), "w").write("x")
        r3, line3 = run(t3)
        orphan_ok = (r3 is None) and ("يتيمة" in line3)
        print("٣ مانيفست يتيم:", "أمسكت" if orphan_ok else "فوتت", "—", line3)
        ok &= orphan_ok

        # ٤. مانيفست تالف مع باك موجود ⇒ N/A بسببه
        t4 = os.path.join(tmp, "broken")
        shutil.copytree(t1, t4)
        open(os.path.join(t4, ASSETS, "x.manifest"), "a").write("00\n")
        r4, line4 = run(t4)
        broken_ok = (r4 is None) and ("بصمة" in line4 or "نهاية" in line4)
        print("٤ مانيفست تالف:", "أمسكت" if broken_ok else "فوتت", "—", line4)
        ok &= broken_ok

        # ٥. يتيم + متشحن مع بعض ⇒ المتشحن بس اللي بيتقاس
        t5 = os.path.join(tmp, "mixed")
        shutil.copytree(t2, t5)
        _write_manifest(os.path.join(t5, ASSETS, "retired.manifest"), ["data/qis.js"])
        os.makedirs(os.path.join(t5, ASSETS, "data"), exist_ok=True)
        open(os.path.join(t5, ASSETS, "data", "qis.js"), "w").write("x")
        r5, line5 = run(t5)
        mixed_ok = (r5 is False) and ("يتيمة=1" in line5) and ("data/qis.js" not in line5.split("·")[-1])
        print("٥ مختلط:", "أمسكت" if mixed_ok else "فوتت", "—", line5)
        ok &= mixed_ok
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    print("# SELFTEST " + ("PASS" if ok else "FAIL"))
    return 0 if ok else 1


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        return 2
    if sys.argv[1] == "--selftest":
        return selftest()
    ok, line = run(sys.argv[1])
    if ok is None:
        print("N/A " + line)
        return 2
    print(("PASS " if ok else "FAIL ") + line)
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
