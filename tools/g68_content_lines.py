# -*- coding: utf-8 -*-
"""G68 — جدول أسطر المصحف (content-lines.json) والمقاس الواحد.

البوابة دي بتحمي رقم واحد اتحقق بالقياس: كل صفحة بتتقسم بعدد الأسطر اللي في
assets/data/content-lines.json، بمقاس واحد SIZE_RATIO = 0.036 لكل الـ٦٠٤ صفحة.

**حالة المصدر: الجدول UNVERIFIED against a printed source.**
مفيش نسخة منشورة مجانًا لجدول أسطر كل صفحة من مصحف مجمع الملك فهد. اللي منشور
على QUL لتلات طبعات (V1 1405H · V2 1421H · V4 1441H) بيقول «604 صفحة و15 سطر
في كل صفحة» كبيانات وصفية، وملفاتهن (SQLite فيه جدول pages) مقفولة على حساب.
فالجدول هنا معتمد على قياس داخلي، مش على مصدر مطبوع. أي تغيير فيه بيلغي القياس.

الأرقام المقيسة على MushafFlow.kt md5 5e506392d6f26a24365296ab37b33414
(نفس محرّك 3edf3900 — الفرق بينهم سطر ستايل رسالة الصفحة الفاضية بس):

  · 604/604 صفحة عدد أسطرها = الجدول · صفر احتياطي 1.02 · صفر كسر جشع
  · التوزيع: 15→506 · 14→84 · 13→8 · 12→4 · 7→2 (ص1 وص2)
  · صفر تراكب · أطول حبر 90٪ من المسافة · أقل فراغ 2.07dp (15 سطر) و1.34dp (320dp)
  · الحاكمة ص591 (14 سطر): أقصى SIZE_RATIO = 0.03606 (+0.16٪) وبعدها تفشل
  · ص585 (15 سطر): 0.03676 (+2.12٪) · ص565 (15 سطر): 0.03698 (+2.73٪)

أي فشل هنا معناه: أعد قياس الـ٦٠٤ صفحة قبل البناء. الأوامر في الريبو:
  python3 work/head_path.py 929.9 1183.7 2.85   # 411dp
  python3 work/head_path.py 495.36 640.2 2.0    # 320dp
"""
from __future__ import annotations

import hashlib
import json
import re
import sys
from collections import Counter
from pathlib import Path

GATE_ID = "G68"

# ——— المثبَّتات. التغيير هنا مسموح بس بعد إعادة قياس، ومع تحديث الأرقام فوق.
CONTENT_LINES_REL = "app/src/main/assets/data/content-lines.json"
CONTENT_LINES_MD5 = "1ec10877f1136e60394c0709b18187b0"
DISTRIBUTION = {15: 506, 14: 84, 13: 8, 12: 4, 7: 2}
PAGE_COUNT = 604
EDGE_PAGES = {1: 7, 2: 7, 604: 12}
SHORT_PAGES = 98  # كل صفحة أقل من 15 سطر

FLOW_REL = "app/src/main/java/com/zadmuslim/app2/MushafFlow.kt"
FIXED_LINES = 15
SIZE_RATIO = "0.036000f"
HEIGHT_FILL = "0.94f"
# 2026-12-11: ٨ -> ٩ بقياس على الـ٦٠٤ صفحة. الفرق بين الثابتين سطر واحد في المصحف كله:
# ص٦٠٤ س١٠ كان ناقص ٢٢٫١٦دب (٩٫٩٤مم) عن حافة الكتلة بـ٨، وبقى ٣٫٤١دب (١٫٥٣مم) بـ٩.
# الـ٨٨١٩ سطر الباقية ما اتغيّرش فيها حاجة: لا كشيدة ولا عرض (متوسط ٤٨٫٢ وأقصى ٦٧ في الحالتين).
# الباقي زي ما هو: ٦٠٤/٦٠٤ صفحة بعدد أسطر جدولها، صفر احتياطي ١٫٠٢، صفر خروج عن الإطار.
KASHIDA_MAX = 9
# سقوف المقاس المقيسة — بتتطبع في رسالة الفشل عشان اللي بيقرأ يعرف حدّه
SIZE_CEILING = {"p591": "0.03604 (+0.12%)", "p585": "0.03678 (+2.18%)", "p565": "0.03699 (+2.75%)"}
BLOCK_FRACTION = "0.84f"

UNVERIFIED_NOTE = (
    "content-lines.json: UNVERIFIED against a printed source — "
    "الجدول غير متحقّق مقابل مصبوع؛ أي تعديل فيه يلغي قياس الـ604 صفحة"
)


def _md5(path: Path) -> str:
    h = hashlib.md5()
    with path.open("rb") as fh:
        for chunk in iter(lambda: fh.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def check_g68(root: str | Path) -> tuple[list[str], list[str]]:
    """بيرجّع (أخطاء، ملاحظات). أخطاء فاضية = البوابة عدّت."""
    root = Path(root)
    errors: list[str] = []
    notes: list[str] = [UNVERIFIED_NOTE]

    # 1) بصمة الجدول — أي تغيير بيبطّل القياس
    cl = root / CONTENT_LINES_REL
    if not cl.is_file():
        return [f"[{GATE_ID}] مش لاقي {CONTENT_LINES_REL}"], notes
    got = _md5(cl)
    if got != CONTENT_LINES_MD5:
        errors.append(
            f"[{GATE_ID}] {CONTENT_LINES_REL} اتغيّر: md5 {got} بدل {CONTENT_LINES_MD5}. "
            "الجدول ده هو أساس تقسيم الـ604 صفحة — لازم إعادة قياس كاملة قبل أي بناء، "
            "وبعدها حدّث CONTENT_LINES_MD5 والتوزيع في البوابة."
        )

    # 2) التوزيع وأطرافه
    try:
        raw = json.loads(cl.read_text(encoding="utf-8"))
        counts = {int(k): int(v) for k, v in raw.items()}
    except Exception as exc:  # noqa: BLE001
        return errors + [f"[{GATE_ID}] content-lines.json مش JSON صالح: {exc}"], notes

    if sorted(counts) != list(range(1, PAGE_COUNT + 1)):
        missing = [p for p in range(1, PAGE_COUNT + 1) if p not in counts]
        extra = [p for p in counts if p < 1 or p > PAGE_COUNT]
        errors.append(f"[{GATE_ID}] الجدول مش 604 صفحة متصلة: ناقص {missing[:8]} · زيادة {extra[:8]}")
    dist = dict(sorted(Counter(counts.values()).items(), reverse=True))
    if dist != DISTRIBUTION:
        errors.append(f"[{GATE_ID}] توزيع الأسطر اتغيّر: {dist} بدل {DISTRIBUTION}")
    short = sum(1 for v in counts.values() if v < FIXED_LINES)
    if short != SHORT_PAGES:
        errors.append(f"[{GATE_ID}] عدد الصفحات الأقل من 15 سطر = {short} بدل {SHORT_PAGES}")
    for page, want in EDGE_PAGES.items():
        if counts.get(page) != want:
            errors.append(f"[{GATE_ID}] ص{page} = {counts.get(page)} سطر بدل {want}")

    # 3) المحرّك: المقاس الواحد وعدد الأسطر
    flow = root / FLOW_REL
    if not flow.is_file():
        return errors + [f"[{GATE_ID}] مش لاقي {FLOW_REL}"], notes
    src = flow.read_text(encoding="utf-8")

    def const(name: str) -> str | None:
        m = re.search(rf"const val {name}\s*=\s*([0-9.]+f?)", src)
        return m.group(1) if m else None

    if const("FIXED_LINES") != str(FIXED_LINES):
        errors.append(f"[{GATE_ID}] FIXED_LINES = {const('FIXED_LINES')} بدل {FIXED_LINES}")
    if const("SIZE_RATIO") != SIZE_RATIO:
        errors.append(
            f"[{GATE_ID}] SIZE_RATIO = {const('SIZE_RATIO')} بدل {SIZE_RATIO}. "
            "المقاس مقيس بالظبط على 0.036: أي زيادة بتكسر ص591 الأول — "
            f"سقوف المقاس المقيسة: ص591 {SIZE_CEILING['p591']} · "
            f"ص585 {SIZE_CEILING['p585']} · ص565 {SIZE_CEILING['p565']}."
        )
    if const("HEIGHT_FILL") != HEIGHT_FILL:
        errors.append(f"[{GATE_ID}] HEIGHT_FILL = {const('HEIGHT_FILL')} بدل {HEIGHT_FILL}")
    if const("KASHIDA_MAX") != str(KASHIDA_MAX):
        errors.append(f"[{GATE_ID}] KASHIDA_MAX = {const('KASHIDA_MAX')} بدل {KASHIDA_MAX}")

    # 4) مسار الجدول والاحتياطي والمسافة — لو اتشالوا، البوابة مالهاش معنى
    for needle, why in (
        ("MushafLineCounts.of", "مسار جدول الأسطر"),
        ("wantLines", "متغيّر عدد أسطر الصفحة"),
        ("maxWidth * 1.02f", "احتياطي 1.02 قبل الكسر الجشع"),
        ("maxOf(wantLines, lines.size)", "ضغط المسافة بدل خروج سطر"),
    ):
        if needle not in src:
            errors.append(f"[{GATE_ID}] {why} مش موجود في MushafFlow.kt (بندوّر على «{needle}»)")

    # 5) عرض الكتلة = 86٪ من الورقة (من التوكنز، وممنوع يتغيّر من غير قياس)
    spec = root / "app/src/main/java/com/zadmuslim/app2/DesignSpec.kt"
    if spec.is_file():
        ssrc = spec.read_text(encoding="utf-8")
        m = re.search(r"const val PAGE_TEXT_W_F\s*=\s*([0-9.]+f)", ssrc)
        if m is None:
            notes.append("[G68] PAGE_TEXT_W_F مش موجود في DesignSpec.kt — عرض الكتلة مش متأكد منه، راجع البوابة")
        elif m.group(1) != BLOCK_FRACTION:
            errors.append(
                f"[{GATE_ID}] PAGE_TEXT_W_F = {m.group(1)} بدل {BLOCK_FRACTION} — "
                "عرض الكتلة اتغيّر، وده بيغيّر المقاس النسبي: إعادة قياس مطلوبة"
            )
    else:
        notes.append("[G68] DesignSpec.kt مش موجود — عرض الكتلة مش متأكد منه")

    return errors, notes


def main(argv: list[str]) -> int:
    root = argv[1] if len(argv) > 1 else "."
    errors, notes = check_g68(root)
    for n in notes:
        print(f"note: {n}")
    if errors:
        for e in errors:
            print(f"FAIL: {e}")
        print(f"{GATE_ID}: {len(errors)} فشل")
        return 1
    print(f"{GATE_ID}: عدّت — 604 صفحة · توزيع {DISTRIBUTION} · SIZE_RATIO {SIZE_RATIO} (الحاكمة ص591)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
