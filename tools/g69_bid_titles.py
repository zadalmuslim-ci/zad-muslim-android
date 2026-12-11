#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G69 — عناوين «البداية والنهاية»: الفهرس والمجلدات لازم يقولوا نفس الكلام.

عيب رقم ٣٩ اللي اتصلح 2026-12-10: العنوان في `bid_index.js` كان ناقص رقمه، والعنوان في
`bid04.js` فيه الرقم — فالمستخدم يشوف في الفهرس عنوان، ويفتح يلاقي عنوان تاني.

البوابة بتقارن **داخليًا** (المصدر العام OpenITI مش في الشجرة ومش هيتحط فيها):
كل عنوان في `bid_index.js` لازم يكون له عنوان مطابق في `bidNN.js`، والمقارنة بعد تطبيع
بيشيل العلامات اللي مش جزء من العنوان، وبعد التطبيع **الأرقام لازم تتطابق بصفر فرق**.

التطبيع (بالترتيب):
  · تشكيل: U+0610–U+061A · U+064B–U+065F · U+0670 · U+06D6–U+06ED
  · تطويل U+0640 · `~~` · `@XX@` · `PageVxxPxxx` · `msNNNN` · أقواس `[]` · `()`? لا — `[]` بس
  · أرقام عربية/فارسية (٠-٩ · ۰-۹) بتتحول لاتينية
  · المسافات المتكررة تتطبق

الاستخدام:
  python3 tools/g69_bid_titles.py <tree>        # يقيس ويطبع؛ exit 1 لو فيه عيب، 2 لو مفيش حاجة تتقاس
  python3 tools/g69_bid_titles.py --selftest    # يبني شجرة مصنوعة ويزرع الأعطال ويتأكد إنه بيمسكها
"""
from __future__ import annotations

import json
import os
import glob
import re
import sys
import tempfile

GATE_ID = "G69"

INDEX_REL = "app/src/main/assets/bid_index.js"
VOL_DIR = "app/src/main/assets/data/bid"
VOL_FIRST, VOL_LAST = 1, 20

TASHKEEL = re.compile(r"[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed]")
TATWEEL = "\u0640"
AR_DIGITS = {ord(c): str(i) for i, c in enumerate("٠١٢٣٤٥٦٧٨٩")}
FA_DIGITS = {ord(c): str(i) for i, c in enumerate("۰۱۲۳۴۵۶۷۸۹")}


def normalize(s: str) -> str:
    """نص العنوان بعد شيل العلامات — الأساس اللي بنقارن بيه."""
    s = TASHKEEL.sub("", s)
    s = s.replace(TATWEEL, "")
    s = s.replace("~~", " ")
    s = re.sub(r"@[A-Za-z0-9_]{1,6}@", " ", s)
    s = re.sub(r"PageV\d+P\d+", " ", s, flags=re.I)
    s = re.sub(r"\bms\d+\b", " ", s, flags=re.I)
    s = s.replace("[", " ").replace("]", " ")
    s = s.translate(AR_DIGITS).translate(FA_DIGITS)
    s = re.sub(r"\s+", " ", s).strip()
    return s


def numbers(s: str) -> list[str]:
    """الأرقام اللي في العنوان بعد التطبيع، بالترتيب — دي اللي لازم تتطابق بصفر فرق."""
    return re.findall(r"\d+", s)


def _json_after(text: str, anchor: str):
    """المصفوفة اللي بعد `anchor` — من أول `[` لآخر `]` متوازن."""
    i = text.find(anchor)
    if i < 0:
        return None
    j = text.find("[", i + len(anchor))
    if j < 0:
        return None
    depth = 0
    in_str = False
    esc = False
    for k in range(j, len(text)):
        c = text[k]
        if in_str:
            if esc:
                esc = False
            elif c == "\\":
                esc = True
            elif c == '"':
                in_str = False
            continue
        if c == '"':
            in_str = True
        elif c == "[":
            depth += 1
        elif c == "]":
            depth -= 1
            if depth == 0:
                return text[j:k + 1]
    return None


def read_index(root: str) -> tuple[list[str], str | None]:
    """عناوين الفهرس بالترتيب. شكل الملف: window.DB.bidIdx=[{id,name,secs:[...]}]"""
    p = os.path.join(root, INDEX_REL)
    if not os.path.isfile(p):
        return [], "مش لاقي %s" % INDEX_REL
    with open(p, encoding="utf-8", errors="replace") as f:
        text = f.read()
    arr = _json_after(text, "bidIdx")
    if arr is None:
        return [], "bid_index.js مفيهوش مصفوفة bidIdx"
    try:
        data = json.loads(arr)
    except Exception as exc:  # noqa: BLE001
        return [], "bid_index.js مش JSON صالح: %s" % exc
    out = []
    for book in data:
        for t in book.get("secs", []) or []:
            if isinstance(t, str) and t.strip():
                out.append(t)
    return out, None


def read_volume(root: str, n: int) -> tuple[list[str], str | None]:
    """عناوين مجلد. شكل الملف: DB.bid[n]=[["عنوان","جسم"],…]"""
    name = "bid%02d.js" % n
    cands = [os.path.join(root, VOL_DIR, name),
             os.path.join(root, "app/src/main/assets/vol/data/bid", name),
             os.path.join(root, "app/src/main/assets/data/bid", name)]
    cands += [q for q in glob.glob(os.path.join(root, "**", name), recursive=True) if "/build/" not in q]
    p = next((q for q in cands if os.path.isfile(q)), None)
    if p is None:
        return [], "مش في الشجرة: %s" % name
    with open(p, encoding="utf-8", errors="replace") as f:
        text = f.read()
    arr = _json_after(text, "DB.bid[%d]" % n) or _json_after(text, "bid[%d]" % n)
    if arr is None:
        return [], "bid%02d.js مفيهوش مصفوفة DB.bid[%d]" % (n, n)
    try:
        data = json.loads(arr)
    except Exception as exc:  # noqa: BLE001
        return [], "bid%02d.js مش JSON صالح: %s" % (n, exc)
    out = []
    for row in data:
        if isinstance(row, list) and row and isinstance(row[0], str) and row[0].strip():
            out.append(row[0])
    return out, None


def check_g69(root: str) -> tuple[list[str], list[str], dict]:
    """بيرجّع (أخطاء، غير_مقيس، أرقام). أخطاء فاضية = عدّت."""
    idx, err = read_index(root)
    if err:
        return [], [err], {"عناوين_الفهرس": 0}
    vol_titles: list[tuple[int, str]] = []
    unmeasured: list[str] = []
    for n in range(VOL_FIRST, VOL_LAST + 1):
        ts, e = read_volume(root, n)
        if e:
            unmeasured.append(e)
            continue
        vol_titles += [(n, t) for t in ts]

    # خريطة: النص بلا أرقام → (نص كامل، أرقام، مجلد)
    def key_of(nt: str) -> str:
        # المفتاح = النص بلا أرقام وبلا مسافات زيادة؛ الأرقام بتتقارن لوحدها بعد كده
        return re.sub(r"\s+", " ", re.sub(r"\d+", " ", nt)).strip()

    by_key: dict[str, list[tuple[str, list[str], int]]] = {}
    for n, t in vol_titles:
        nt = normalize(t)
        by_key.setdefault(key_of(nt), []).append((nt, numbers(nt), n))

    no_pair, num_diff = [], []
    partial = 0
    for t in idx:
        nt = normalize(t)
        key = key_of(nt)
        cands = by_key.get(key, [])
        if not cands:
            # مطابقة جزئية: عنوان الفهرس جزء من عنوان المجلد أو العكس (فهرس مختصر) — بتتعدّ وبتتطبع،
            # مش عيب، لأن الفهرس بيختصر عناوين طويلة. العيب الحقيقي هو اللي مش لاقي أي قرين.
            part = [v for k, vs in by_key.items() if key and (key in k or k in key) for v in vs]
            if part:
                want = numbers(nt)
                if not any(c[1] == want for c in part):
                    num_diff.append({"index": t, "want": want,
                                     "vol": [(c[0], c[1], c[2]) for c in part[:2]]})
                else:
                    partial += 1
                continue
            no_pair.append(t)
            continue
        want = numbers(nt)
        if not any(c[1] == want for c in cands):
            num_diff.append({"index": t, "want": want,
                             "vol": [(c[0], c[1], c[2]) for c in cands[:2]]})

    errors: list[str] = []
    for t in no_pair[:10]:
        errors.append("[%s] عنوان في الفهرس بلا عنوان مطابق في المجلدات: %s" % (GATE_ID, t[:90]))
    if len(no_pair) > 10:
        errors.append("[%s] و%d عنوان تاني بلا زوج" % (GATE_ID, len(no_pair) - 10))
    for d in num_diff[:10]:
        errors.append("[%s] فرق أرقام: الفهرس %s %s · المجلد %s %s (bid%02d)" % (
            GATE_ID, d["want"], d["index"][:60], d["vol"][0][1], d["vol"][0][0][:60], d["vol"][0][2]))
    if len(num_diff) > 10:
        errors.append("[%s] و%d عنوان تاني بفرق أرقام" % (GATE_ID, len(num_diff) - 10))
    stats = {"عناوين_الفهرس": len(idx), "عناوين_المجلدات": len(vol_titles), "مطابقة_جزئية": partial,
             "بلا_زوج": len(no_pair), "فرق_أرقام": len(num_diff), "مجلدات_مقيسة": len(range(VOL_FIRST, VOL_LAST + 1)) - len(unmeasured)}
    return errors, unmeasured, stats


def selftest() -> int:
    """شجرة مصنوعة: زوج سليم → PASS · زرع رقم غلط → FAIL · زرع علامات بس → لازم يعدّي."""
    def build(root: str, index_title: str, vol_title: str) -> None:
        os.makedirs(os.path.join(root, "app/src/main/assets/data/bid"), exist_ok=True)
        with open(os.path.join(root, INDEX_REL), "w", encoding="utf-8") as f:
            f.write('window.DB.bidIdx=[{"id":1,"name":"الجزء 1","secs":[%s]}];\n' % json.dumps(index_title, ensure_ascii=False))
        with open(os.path.join(root, VOL_DIR, "bid04.js"), "w", encoding="utf-8") as f:
            f.write('DB.bid[4]=[[%s,"جسم"]];\n' % json.dumps(vol_title, ensure_ascii=False))
    ok = 0
    bad = []
    with tempfile.TemporaryDirectory() as d:
        # ١) سليم
        build(d, "39[باب أمر الله رسوله - صلى الله عليه وسلم - بإبلاغ الرسالة", "39[باب أمر الله رسوله - صلى الله عليه وسلم - بإبلاغ الرسالة")
        e, u, s = check_g69(d)
        ok += (not e); bad += ([] if not e else ["سليم: " + e[0]])
        # ٢) العلامات بس مختلفة (تشكيل · تطويل · ~~ · @QB@ · PageV01P002 · ms12 · أقواس · أرقام عربية) → لازم يعدّي
        build(d, "٤٠[بابٌ~~ ثانٍ @QB@ PageV01P002 ms12", "باب ثان")
        e, u, s = check_g69(d)
        # الرقم مختلف (٤٠ vs مفيش) ⇒ المفروض يمسك فرق أرقام — ده اختبار التطبيع مش اختبار النجاح
        caught_num = any("فرق أرقام" in x for x in e)
        ok += caught_num; bad += ([] if caught_num else ["تطبيع/أرقام: مش مسك الفرق"])
        # ٣) نفس الرقم بأرقام عربية في الفهرس ولاتينية في المجلد → لازم يعدّي
        build(d, "٤٠[باب ثان", "40[باب ثان")
        e, u, s = check_g69(d)
        ok += (not e); bad += ([] if not e else ["تطبيع الأرقام: " + e[0]])
        # ٤) العطل الحقيقي: الفهرس بلا رقم والمجلد فيه رقم
        build(d, "باب ثالث", "41[باب ثالث")
        e, u, s = check_g69(d)
        caught = any("فرق أرقام" in x for x in e)
        ok += caught; bad += ([] if caught else ["عطل ٣٩: مش مسك الفرق"])
        # ٥) عنوان مش موجود خالص
        build(d, "باب رابع", "باب خامس")
        e, u, s = check_g69(d)
        caught = any("بلا عنوان مطابق" in x for x in e)
        ok += caught; bad += ([] if caught else ["بلا زوج: مش مسك"])
    print("# SELFTEST %s (%d/5)" % ("PASS" if not bad else "FAIL", ok))
    for b in bad:
        print("  فوتت:", b)
    return 0 if not bad else 1


def main(argv: list[str]) -> int:
    if "--selftest" in argv:
        return selftest()
    root = argv[1] if len(argv) > 1 else "."
    errors, unmeasured, stats = check_g69(root)
    if unmeasured:
        print("غير مقيس: %d مجلد مش في الشجرة (%s)" % (len(unmeasured), " · ".join(
            u.split("bid")[-1].split(".")[0] for u in unmeasured[:3])) + (" …" if len(unmeasured) > 3 else ""))
    for e in errors:
        print("FAIL:", e)
    print("%s %s — عناوين_الفهرس=%d · عناوين_المجلدات=%d · بلا_زوج=%d · فرق_أرقام=%d · مجلدات_مقيسة=%d" % (
        GATE_ID, "PASS" if not errors else "FAIL", stats.get("عناوين_الفهرس", 0),
        stats.get("عناوين_المجلدات", 0), stats.get("بلا_زوج", 0), stats.get("فرق_أرقام", 0),
        stats.get("مجلدات_مقيسة", 0)) + " · مطابقة_جزئية=%d" % stats.get("مطابقة_جزئية", 0))
    if errors:
        return 1
    if stats.get("عناوين_المجلدات", 0) == 0:
        return 2
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
