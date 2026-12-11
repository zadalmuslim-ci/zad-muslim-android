#!/usr/bin/env python3
# © زاد المسلم · 2026
"""جرد مفاتيح الباكات: كل `.pack` على الشجرة — هل `keys.bin` بيفتحه، وبأي دليل.

السؤال اللي بيجاوب عليه: الباكات اللي في الشجرة، مين فيهم مقفول بمفتاح مش موجود
(يعني التطبيق مش قادر يفتحه)، ومين منهم أصلًا بيتشحن في الـAPK.

الطريقة: `corpus_lz` هو نفس الكود اللي البوابات بتستخدمه (بصمة الشهادة من الشجرة ⇒ KEK ⇒ DEK)،
وبعدها **بيفتح chunk حقيقي** من كل باك — مش بس بيبص على الاسم في `keys.bin`.
اسم في `keys.bin` مش دليل؛ الدليل إن الـGCM tag عدّى والـLZMA فك والـcrc طابق.

بيطبع لكل باك سطر:
  <المسار> · v<نسخة> · <حجم> · مدخلات=<n> · مفتاح=<id|لا> · فتح=<ok|السبب> · مشحون=<نعم/لا/غير_مقيس> · مانيفست=<نعم/لا>
وسطر إجمالي: باكات=N مقروء=M بلا_مفتاح=K مشحونة_بلا_مفتاح=J

الاستخدام: python3 tools/pack_keys_audit.py <tree> [--all]
  --all  بيضم كمان الباكات اللي في /downloads (بناءات قديمة) — للمقارنة، مش جزء من الشجرة.
الخروج: 0 كل المشحون مقروء · 1 فيه باك مشحون مش مقروء · 2 مفيش باكات
"""
import glob
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import corpus_lz


def shipped_ids(root):
    """أسماء الباكات المشحونة من مصدرها في الشجرة: PACKS في stage_packs.py + بينات Integrity.
    مش تخمين: لو مفيش مصدر، بيرجّع None و«مشحون» يبقى غير_مقيس."""
    ids = set()
    seen = False
    for p in glob.glob(os.path.join(root, "**", "stage_packs.py"), recursive=True):
        if "/build/" in p:
            continue
        t = open(p, encoding="utf-8", errors="replace").read()
        i = t.find("PACKS")
        if i < 0:
            continue
        j = t.find(")", i)
        seg = t[i:j if j > 0 else i + 400]
        for q in seg.split('"')[1::2]:
            if q.strip():
                ids.add(q.strip())
                seen = True
    pins = set()
    for p in glob.glob(os.path.join(root, "**", "Integrity.kt"), recursive=True):
        if "/build/" in p:
            continue
        t = open(p, encoding="utf-8", errors="replace").read()
        for name in __import__("re").findall(r'"([A-Za-z0-9_\-]+\.pack)"', t):
            pins.add(name[:-5])
            seen = True
    return (ids | pins) if seen else None


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    want_all = "--all" in sys.argv[1:]
    if not args:
        print(__doc__)
        return 2
    root = args[0]

    deks, why = corpus_lz.load_deks(root)
    kp = os.environ.get("ZAD_KEYS_BIN") or "keys.bin على الشجرة"
    print("# keys.bin=%s · DEKs=%d [%s]%s" % (
        kp, len(deks), ", ".join(sorted(deks)), "" if why is None else " · سبب: " + why))

    raw = sorted(p for p in glob.glob(os.path.join(root, "**", "*.pack"), recursive=True)
                 if "/build/" not in p and os.path.isfile(p))
    if want_all:
        raw += sorted(p for p in glob.glob("/downloads/*.pack") if os.path.isfile(p))
    # `src/app` سيملينك لـ../app بيكرر كل باك مرتين — العدّ بالمسارات بيضاعف الرقم
    packs, dups, seen = [], [], set()
    for p in raw:
        rp = os.path.realpath(p)
        if rp in seen:
            dups.append(p)
            continue
        seen.add(rp)
        packs.append(p)
    if not packs:
        print("مفيش باكات تحت " + root)
        return 2

    ship = shipped_ids(root)
    rows = []
    readable = locked = 0
    shipped_locked = []
    for p in packs:
        rel = os.path.relpath(p, root).replace(os.sep, "/")
        base = os.path.basename(p)[:-5]
        try:
            pk = corpus_lz.Pack(p, deks)
            ver = pk.ver
            n = len(pk.files)
            size = pk.size
        except Exception as e:
            rows.append("%s · فتح_الهيدر=فشل (%s) · فتح=FAIL" % (rel, str(e)[:60]))
            locked += 1
            continue
        # فتح حقيقي: أول ملف، أول chunk
        opened, reason = "ok", ""
        if n:
            first = sorted(pk.files)[0]
            try:
                data = pk.read(first)
                reason = "%s=%d بايت" % (first, len(data))
            except Exception as e:
                opened = "FAIL"
                # InvalidTag من AES-GCM رسالته فاضية: المفتاح نفسه موجود بس مش مفتاح الختم ده
                reason = str(e) or e.__class__.__name__
                if "Tag" in reason or not str(e):
                    reason = "المفتاح الموجود مش مفتاح الختم (ختم بحملة تانية) — %s" % reason
                reason = reason[:90]
        else:
            opened = "FAIL"
            reason = "باك بلا مدخلات"
        has_key = "نعم" if (pk.dek is not None or ver == 2) else "لا"
        # المعرّف اللي keys.bin اتبناله المفتاح (المطابقة بالبادئة زي corpus_lz) — مش اسم الملف
        key_id = "v2_بلا_مفتاح" if ver == 2 else (
            [k for k in deks if base.startswith(k)][0] if any(base.startswith(k) for k in deks) else "لا")
        if ship is None:
            sh = "غير_مقيس"
        else:
            sh = "نعم" if any(base == s or base.startswith(s) for s in ship) else "لا"
        mf = "نعم" if os.path.isfile(os.path.join(os.path.dirname(p), base + ".manifest")) else "لا"
        if opened == "ok":
            readable += 1
        else:
            locked += 1
            if sh == "نعم":
                shipped_locked.append(rel)
        rows.append("%s · v%s · %d · مدخلات=%d · مفتاح=%s · فتح=%s (%s) · مشحون=%s · مانيفست=%s" % (
            rel, ver, size, n, key_id if has_key == "نعم" else "لا", opened, reason, sh, mf))

    for r in rows:
        print(r)
    print("# باكات=%d مقروء=%d بلا_مفتاح=%d مشحونة_بلا_مفتاح=%d%s" % (
        len(packs), readable, locked, len(shipped_locked),
        "" if not shipped_locked else " [" + ", ".join(shipped_locked) + "]"))
    if dups:
        print("# مسارات مكررة (سيملينك لنفس الملف، متعدّتش): " + ", ".join(
            os.path.relpath(d, root).replace(os.sep, "/") for d in dups))
    if shipped_locked:
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
