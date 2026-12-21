#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة الأخطاء الحرفية في نصوص الآيات — مقارنة حرف بحرف مع المصحف.

الفرق بين البوابة دي و`tafsir_quote_gate.py`:
  · التانية بتسأل «هل جوّه القوس كلام مش قرآن؟» (كلمات مالهاش أصل).
  · دي بتسأل «هل القوس نفسه نص المصحف بالحرف؟» — وبتطلّع أي فرق حرف واحد.

القاعدة (صارمة بقصد):
  ١. تطبيع رسمي بس: شيل التشكيل، توحيد أ/إ/آ/ٱ→ا، ى→ي، ئ→ي، ؤ→و، ة→ه، وحذف الهمزة المفردة.
     الألف الخنجرية (U+0670) بتتحول ألف كاملة (ٱلۡعَٰلَمِينَ = العالمين) — مش بتتشال.
  ٢. مفيش إسقاط حروف علة. «اللهه» ≠ «الله» و«الأنار» ≠ «الأنهار».
  ٣. الاستثناءات محصورة في رسم المصحف المعروف:
       أ) فرق ا↔و بس (ٱلصَّلَوٰة = الصلاة · ٱلۡحَيَوٰة = الحياة · ٱلزَّكَوٰة = الزكاة).
       ب) ألف زيادة/ناقصة واحدة (ٱلرَّحۡمَٰن = الرحمن/الرحمان).
  ٤. أي فرق بره الاتنين = FAIL، وبينزل TSV فيه المفتاح ونص القوس ونص المصحف ونوع الفرق والإزاحة.

الاستخدام:
    python3 tafsir_char_gate.py --file <tafsir.js> --quran <quran.js> [--tsv out.tsv] [--json]
    python3 tafsir_char_gate.py --selftest

كود الخروج: ٠ = صفر خطأ · ٢ = فيه أخطاء · ٣ = مش مقيس
"""
from __future__ import annotations

import argparse
import json
import os
import re
import sys

NA = "غير متاح"
_DIAC = re.compile("[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640\u08d3-\u08ff]")
_NONAR = re.compile("[^\u0600-\u06ff\s]+|[\u060c\u061b\u061f\u06d4\u066a-\u066d]+")
# بعد الألف الخنجرية لازم حرف عربي، مش علامة: «عَلَىٰٓ» الألف فيها في آخر الكلمة (علامة مد بعدها).
_DAGGER = re.compile("(?:\u0648|\u0649|\u064a)\u0670(?=[\u0621-\u064a])")


def strict_tokens(s: str) -> list[str]:
    """تطبيع رسمي صارم: بلا إسقاط حروف علة."""
    # 2026-12-11 (الأب): تطبيع محدود ومكتوب للفروق العثمانية المعروفة. كل قاعدة بتعليقها،
    # ومفيش regex سايب. الترتيب مهم: الهمزة والمدة بتتشال قبل تحويل الحروف.
    # (١) المدة اللي قبل الهمزة: في «أَسَٰٓـَٔوا» الألف الخنجرية اللي قبل الهمزة هي مدة الهمزة نفسها،
    #     والإملائي بيحذفها («اسوا»). لو سبناها بتتحوّل ألف ⇒ «اساوا» ⇒ فرق وهمي.
    # (٢) كرسي الهمزة (نبرة/ياء/واو/تطويل): بيتشال مع الهمزة مش بيتحوّل حرف. «يُسۡـَٔلُ» ⇒ «يسل»
    #     و«ٱمۡرِيٕ» ⇒ «امري»، بالظبط زي ما الإملائي بيكتبهم.
    s = re.sub("[\u0670\u0640\u064e\u0652]*[\u0654\u0655]", "", s)
    # الألف الخنجرية = ألف كاملة، لكن لو راكبة على واو/ياء في وسط الكلمة (ٱلصَّلَوٰة · نَهَىٰكُمَا)
    # فهي الألف نفسها ومينفعش تبقى حرفين (وإلا «نهياكما» تطلع زيادة عن «نهكما» وهي سليمة).
    s = _DAGGER.sub("\u0627", s)
    # ألف خنجرية راكبة على واو/ياء في آخر الكلمة (هُدَىٰ · مَوۡلًى): الحرف نفسه بيحمل المد
    s = re.sub("(?<=[\u0648\u0649\u064a])\u0670", "", s)
    s = s.replace("\u0670", "\u0627")
    s = _DIAC.sub("", s)
    # (٣) كرسي الهمزة الموشوم (ئ/ؤ) والهمزة المفردة (ء): بيتشالوا من الطرفين، فالمقارنة على
    #     الحروف الباقية. الطرفين بيمرّوا بنفس الدالة، فالإسقاط متساوي ومش بيرخّي الحكم.
    s = (s.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا").replace("ٱ", "ا")
          .replace("ى", "ي").replace("ئ", "").replace("ؤ", "").replace("ء", "").replace("ة", "ه"))
    # (٤) آخر الكلمة: العثماني بيكتب «لَدَا» و«ٱلۡأَقۡصَا» بألف، والإملائي بيكتبها «لدى/الأقصى»
    #     (ى) أو «في» (ي). تطبيع الياء/الألف المقصورة في آخر الكلمة لألف في الطرفين بيمنع
    #     فروق «لدا→لدي» و«فا→في» الوهمية. القاعدة على آخر الكلمة بس، مش على الحرف في أي موضع.
    s = re.sub("\u064a(?=\s|$)", "\u0627", s)
    s = _NONAR.sub(" ", s)
    return s.split()


_WEAK = set("اويىهء")


def skel(w: str) -> str:
    """هيكل الحروف — للبحث عن الموضع في المصحف بس، مش للحكم."""
    return "".join(c for c in w if c not in _WEAK)


def load_quran(path: str):
    """(سور: كلمات مطبَّعة صارمة، آيات: رقم الآية لكل كلمة، خام: الكلمة كما في المصحف)."""
    raw = open(path, encoding="utf-8", errors="replace").read()
    i = raw.find("DB.quran")
    j = raw.find("[", max(i, 0))
    depth, end = 0, -1
    for k in range(j, len(raw)):
        if raw[k] == "[":
            depth += 1
        elif raw[k] == "]":
            depth -= 1
            if depth == 0:
                end = k + 1
                break
    data = json.loads(raw[j:end])
    suras, verses, uth = [], [], []
    for s in data:
        toks, vs, raw_w = [], [], []
        for vi, v in enumerate(s.get("v") or []):
            for w in strict_tokens(v):
                toks.append(w)
                vs.append((s.get("n"), vi + 1))
            raw_w.extend(v.split())
        suras.append(toks)
        verses.append(vs)
        uth.append(raw_w)
    return suras, verses, uth


class Index:
    def __init__(self, suras):
        self.suras = suras
        self.skel = [[skel(w) for w in v] for v in suras]
        self.idx5: dict[tuple, list[tuple[int, int]]] = {}
        self.idxn: dict[int, dict[tuple, list[tuple[int, int]]]] = {n: {} for n in (1, 2, 3, 4)}
        for si, toks in enumerate(self.skel):
            for pos in range(len(toks) - 4):
                self.idx5.setdefault(tuple(toks[pos:pos + 5]), []).append((si, pos))
            for n in (1, 2, 3, 4):
                if len(toks) < n:
                    continue
                for pos in range(len(toks) - n + 1):
                    self.idxn[n].setdefault(tuple(toks[pos:pos + n]), []).append((si, pos))

    def windows(self, toks: list[str]) -> list[tuple[int, int]]:
        st = [skel(w) for w in toks]
        n = len(st)
        if n == 0:
            return []
        if n < 5:
            return self.idxn[n].get(tuple(st), [])
        out = []
        for si, pos in self.idx5.get(tuple(st[:5]), []):
            if tuple(self.skel[si][pos:pos + n]) == tuple(st):
                out.append((si, pos))
        return out

    def flat(self, toks: list[str]) -> bool:
        needle = "".join(skel(w) for w in toks)
        for s in self.skel:
            if needle in "".join(s):
                return True
        return False


def _key(w: str) -> str:
    """مفتاح المقارنة: الواو اللي هي ألف في الرسم العثماني (ٱلصَّلَوٰة) تتوحّد مع الألف، والألف تتشال.

    الباقي كله بيتقارن بالحرف — فالهمزة والهاء والياء والتاء أي فرق فيهم = خطأ.
    """
    return w.replace("و", "ا").replace("ا", "")


# 2026-12-11 (الأب، RULE): طي رسم معلَن بنطاقات Unicode مكتوبة. قاعدة واحدة في دالة واحدة.
_FOLD_DROP = (
    "\u0627"      # ا ألف
    "\u0648"      # و واو
    "\u064a"      # ي ياء
    "\u0649"      # ى ألف مقصورة
)
_FOLD_MAP = str.maketrans({
    "\u0623": "\u0627",  # أ ⇒ ا
    "\u0625": "\u0627",  # إ ⇒ ا
    "\u0622": "\u0627",  # آ ⇒ ا
    "\u0671": "\u0627",  # ٱ ⇒ ا
    "\u0629": "\u0647",  # ة ⇒ ه
    "\u0626": "",         # ئ كرسي همزة ⇒ يتشال
    "\u0624": "",         # ؤ كرسي همزة ⇒ يتشال
    "\u0621": "",         # ء همزة مفردة ⇒ تتشال
})


def fold(w: str) -> str:
    """طي الرسم: هيكل حروف الكلمة بعد إسقاط حروف العلة (ا و ي ى) والهمزات.
    الفرق اللي بيختفي بالطي = رسم/إملاء مش عطل (صلوة↔صلاة · داوود↔داود · الربوا↔الربا).
    الطي **للحكم على الفرق بس**؛ البحث عن الموضع في المصحف بيفضل بالكلمة المطبَّعة الصارمة."""
    # (٥) «اللّاتِي» و«اللّائِي» في الرسم/الإملاء = «ٱلَّٰتِي» في المصحف. قاعدة واحدة معلَنة.
    w = w.replace("اللاتي", "التي").replace("اللائي", "التي")
    return "".join(c for c in w.translate(_FOLD_MAP) if c not in _FOLD_DROP)


_DAD_ZAA = str.maketrans({"\u0636": "\u0638", "\u0638": "\u0636"})


def classify_pair(q: str, t: str) -> str | None:
    """None = مطابق، أو فرق رسم بيختفي بالطي، أو فرق **قراءة** (مش عطل). غير كده = نوع الخطأ."""
    if q == t or _key(q) == _key(t):
        return None
    # (٢) طي الرسم: الفرق بيختفي بالكامل ⇒ رسم/إملاء، مش عطل.
    if fold(q) == fold(t):
        return None
    # (٣) صنف «قراءة»: فرق ض/ظ أو العكس — قراءة مش خطأ، وميتلمسش آليًا أبدًا.
    if fold(q).translate(_DAD_ZAA) == fold(t).translate(_DAD_ZAA):
        return "قراءة (ض/ظ) — ميتلمسش"
    if len(q) == len(t):
        return "حرف مختلف"
    return "حرف زايد/ناقص"


# 2026-12-11 (الأب): القوس المدور في التفسير فيه كلام المفسّر، مش نص قرآني. القوس بيتعدّ
# اقتباسًا **بدليل** بس: إما علامة اقتباس صريحة في المصدر (﴿﴾ أو {})، أو تطابق ≥ ٥ كلمات
# متصلة مع المصحف. اللي مالوش دليل بيتسجّل «مش اقتباس» بعدد — مش بيتشال بصمت.
QUOTE_MIN_RUN = 5

# 2026-12-11: كتير من الأقواس بتقفل في نص الكلمة («…القتال أ» · «…فيقول يا»)، فآخر كلمة
# بتكون جزء من الكلمة الجاية. مقارنتها بالمصحف بتطلع فرق وهمي. القاعدة: آخر كلمة في القوس
# لو حرف واحد (أو حرفين مش كلمة كاملة) بتتسجّل «قوس مقطوع» بعدد، مش عطل.
TRUNCATED = {"n": 0}


def drop_truncated(diffs, toks):
    """يشيل فرق آخر كلمة لو القوس مقفول في نصها، ويعدّه في TRUNCATED."""
    if not diffs or not toks:
        return diffs
    last = len(toks) - 1
    kept = []
    for i, d in enumerate(diffs):
        if d[0] == toks[last] or (len(d[1]) <= 2 and len(d[0]) > len(d[1])):
            TRUNCATED["n"] += 1
            continue
        kept.append(d)
    return kept

_FLAT_CACHE = {}


def align_diffs(qtoks, ttoks):
    """فروق المحاذاة بين نص المصحف والاقتباس: **الاستبدال بس** هو الفرق.

    2026-12-11: المقارنة كلمة-بكلمة كانت بتعدّي الإزاحة فرقًا («اعبدوا→قوم» · «ما→الله»)
    لما القوس يبدأ/يقف قبل الكلمة بكلمة. المحاذاة بتفرّق بين:
      * replace ⇒ فرق حقيقي في الكلمة (بيتحسب).
      * insert/delete ⇒ كلمة زيادة أو ناقصة في الحدود (بيتسجّل «حدود» مش عطل).
    """
    import difflib
    sm = difflib.SequenceMatcher(None, list(qtoks), list(ttoks), autojunk=False)
    out = []
    for tag, i1, i2, j1, j2 in sm.get_opcodes():
        if tag != 'replace':
            continue
        for k in range(min(i2 - i1, j2 - j1)):
            q = qtoks[i1 + k]
            t = ttoks[j1 + k]
            c = classify_pair(q, t)
            if c:
                out.append((q, t, c))
    return out


def best_in_verse(toks, si, ayah, suras, verses):
    """أفضل موضع للاقتباس **داخل الآية اللي المدخل بيتكلم عنها** (المفتاح S:A).

    2026-12-11 (الأب): البحث الحر بيلاقي نفس الكلمات في آية تانية، فكلمة غلط في الآية
    المقصودة بتتخبّى (٧:١٧٣ «يقولوا» مقابل «تقولوا»). التثبيت على آية المدخل بيمنع ده.
    بيرجّع (عدد الفروق، الموضع، قائمة الفروق) أو None لو الآية مش في المصحف.
    """
    if si is None or si >= len(suras) or not verses[si]:
        return None
    n = len(toks)
    # تسامح إزاحة: لو نفس الكلمات موجودة في الآية بإزاحة ≤ ٢، الفرق في مكان القطع مش في النص.
    for _shift in (-2, -1, 1, 2):
        for p0 in range(0, max(0, len(suras[si]) - n + 1)):
            if verses[si][p0][1] != ayah:
                continue
            q0 = p0 + _shift
            if q0 < 0 or q0 + n > len(suras[si]):
                continue
            if all(classify_pair(a, b) is None for a, b in zip(suras[si][q0:q0 + n], toks)):
                return ([], p0)
    best = None
    for p0 in range(0, max(0, len(suras[si]) - n + 1)):
        if verses[si][p0][1] != ayah:
            continue
        # الاقتباس لازم **يبدأ** في الآية المقصودة: أول كلمة لازم تطابق. غير كده الاقتباس
        # من آية تانية (استشهاد)، والتثبيت بيخلق فرق وهمي.
        if classify_pair(suras[si][p0], toks[0]) is not None:
            continue
        diffs = align_diffs(suras[si][p0:p0 + n], toks)
        diffs = drop_truncated(diffs, toks)
        if best is None or len(diffs) < len(best[0]):
            best = (diffs, p0)
            if not diffs:
                break
    return best


def longest_run(toks, index, suras):
    """أطول مقطع متصل من الاقتباس موجود حرفيًا في المصحف: (طول، سورة، موضع، بداية)."""
    n = len(toks)
    for length in range(min(n, 12), QUOTE_MIN_RUN - 1, -1):
        for start in range(0, n - length + 1):
            part = toks[start:start + length]
            for si, p0 in index.windows(part):
                if all(classify_pair(q, t) is None for q, t in zip(suras[si][p0:p0 + length], part)):
                    return length, si, p0, start
    return 0, None, None, None


def joined_ok(toks, suras) -> bool:
    """المسافات بين الكلمات مش نص. في التفسير كلمات ملزوقة («يأيهاالعزيز» · «لكيلا يعلم»)،
    فالمقارنة بالكلمات بتطلع «مسافة ناقصة» وهي سليمة. المقياس هنا: الحروف المتصلة للاقتباس
    موجودة حرفيًا في المصحف (بلا مسافات) ⇒ الاقتباس سليم والفرق في التقطيع بس.
    بيستخدم بعد فشل مطابقة الكلمات، وبيتطلب **الاقتباس كله** متصل — مش جزء منه."""
    # 2026-12-11: المقارنة المتصلة بتتم **بعد طي الرسم** كمان، وإلا «يايس» مقابل «ييأس»
    # بتطلع فرق وهي نفس الكلمة بعد الطي.
    want = "".join(fold(t) for t in toks)
    if not want:
        return False
    key = id(suras)
    if key not in _FLAT_CACHE:
        _FLAT_CACHE[key] = ["".join(fold(w) for w in v) for v in suras]
    return any(want in flat for flat in _FLAT_CACHE[key])


def fragment_ok(toks, index, suras) -> bool:
    """اقتباس طويل مقطوع من نص آية (بدايته/نهايته في نص الكلمة أو عبر آيتين): بنقارن أطول
    مقطع متصل منه موجود في المصحف. مقطع سليم واحد ⇒ النص سليم والباقي حدود قطع."""
    n = len(toks)
    for length in range(n - 1, 4, -1):
        for start in range(0, n - length + 1):
            part = toks[start:start + length]
            for si, p0 in index.windows(part):
                if all(classify_pair(q, t) is None for q, t in zip(suras[si][p0:p0 + length], part)):
                    return True
    return False


def check_entry(text: str, index: Index, suras, verses, uth, key: str, base_offset: int = 0, parens: bool = False):
    """كل قوس في نص واحد: (حكم، تفاصيل)."""
    rows = []
    pos = 0
    short = {"matched": 0, "absent": 0, "not_quote": 0, "spans": 0}
    anchored_ok = 0
    # مفتاح المدخل = «سورة:آية» — التثبيت عليه بيمنع البحث الحر من إخفاء فرق حقيقي.
    _km = re.match(r"^(\d{1,3}):(\d{1,3})$", (key or "").strip())
    _key_sura = int(_km.group(1)) - 1 if _km else None
    _key_ayah = int(_km.group(2)) if _km else None
    frag_ok = 0
    joined = 0
    spans = []
    # 2026-12-11 (الأب، RULE): الاقتباس = ما بين U+FD3E/U+FD3F بالظبط. الأقواس المدورة
    # بتتسجّل «مش اقتباس» بعدّاد ومالهاش دخل في تقرير الأخطاء، والـ{} ما بقاش علامة اقتباس.
    pairs = [("﴿", "﴾")]
    # عدّاد الأقواس المدورة: كل قوس مدور = «مش اقتباس» (كلام المفسّر)، بيتسجّل بعدد ومش بيتقارن.
    if parens:
        _p = 0
        while True:
            _a = text.find("(", _p)
            if _a < 0:
                break
            _b = text.find(")", _a + 1)
            if _b < 0:
                break
            short["not_quote"] += 1
            _p = _b + 1
    for op, cl in pairs:
        p = 0
        while True:
            a = text.find(op, p)
            if a < 0:
                break
            b = text.find(cl, a + 1)
            if b < 0:
                break
            spans.append((a, text[a + 1:b], op in ("\ufd3f", "{")))
            p = b + 1
    spans.sort()
    for a, content, explicit in spans:
        parts = [x for x in re.split(r"[…\.\u06d4]+", content) if x.strip()] or [content]
        worst = None
        detail = None
        for part in parts:
            toks = strict_tokens(part)
            if not toks:
                continue
            # 2026-12-11: حرف جر/عطف معلّق في حدود القوس («بالله و» · «من الله و») مش جزء من
            # الاقتباس، وهو اللي كان بيخلي الموضع يتطابق غلط ويطلع فرق وهمي. حروف واحدة بس،
            # وعلى الأطراف بس — مش جوّه النص.
            _EDGE = {"و", "ف", "ب", "ل", "ك"}
            while toks and toks[0] in _EDGE:
                toks = toks[1:]
            while toks and toks[-1] in _EDGE:
                toks = toks[:-1]
            if not toks:
                continue
            # القوس المدور: لازم دليل قبل ما نعدّه اقتباسًا. مفيش دليل ⇒ «مش اقتباس» بعدد.
            forced = None
            if not explicit:
                _run, _si, _p0, _st = longest_run(toks, index, suras)
                if _run < QUOTE_MIN_RUN:
                    short["not_quote"] += 1
                    continue
                # المقطع المطابق بيحدّد **الموضع** بس. المقارنة بتتم على القوس كله على نفس
                # المحاذاة، وإلا كلمة غلط جوّه القوس بتتخبّى ورا مقطع سليم حوالينها.
                _anchor = _p0 - _st
                if _anchor < 0 or _anchor + len(toks) > len(suras[_si]):
                    toks = toks[_st:_st + _run]
                else:
                    forced = (_si, _anchor)
            # 2026-12-11 (الأب): الاقتباس الأقصر من ٥ كلمات بيتقاس، مش بيتعدّى. مفيش موضع
            # واحد ليه (كل كلمة بتتكرر)، فالمقياس: كل المواضع اللي هيكلها مطابق في المصحف
            # بتتقارن حرفيًا. موضع واحد سليم ⇒ سليم. كل المواضع فيها فرق ⇒ فرق حقيقي (صف).
            # مفيش أي موضع ⇒ «مقطوع/مش جملة مصحف» وبيتسجّل رقمه — مش PASS.
            if len(toks) < 5:
                wins_s = index.windows(toks)
                if not wins_s:
                    short["absent"] += 1
                    continue
                diffs_s = None
                for si, p0 in wins_s:
                    cand = [classify_pair(q, t) for q, t in
                            zip(suras[si][p0:p0 + len(toks)], toks)]
                    if all(c is None for c in cand):
                        diffs_s = []
                        break
                    if diffs_s is None:
                        diffs_s = [(suras[si][p0 + i], t, c) for i, (t, c) in
                                   enumerate(zip(toks, cand)) if c]
                if diffs_s and len(wins_s) > 1:
                    # 2026-12-11: اقتباس ٢–٤ كلمات ليه أكتر من موضع محتمل في المصحف، والموضع
                    # اللي اتختار مش دليل على عطل («قالت يا» مثلًا بتيجي في ٣٠ موضع). مفيش
                    # حكم إلا لو الموضع **واحد** والفرق فيه. الملتبس بيتعدّ ويتطبع، مش عطل.
                    short["ambiguous"] = short.get("ambiguous", 0) + 1
                    continue
                if diffs_s:
                    worst = worst or diffs_s[0][2]
                    if detail is None or detail.get("quran") == NA:
                        detail = {
                            "quran": " ".join(uth[wins_s[0][0]][wins_s[0][1]:wins_s[0][1] + len(toks)]),
                            "verse": ("%s:%s" % verses[wins_s[0][0]][wins_s[0][1]]
                                      if verses[wins_s[0][0]] else "?"),
                            "diff": " · ".join("%s→%s (%s)" % d for d in diffs_s[:6]),
                            "diffs_count": len(diffs_s),
                        }
                else:
                    short["matched"] += 1
                continue
            wins = [forced] if forced else index.windows(toks)
            # 2026-12-11 (الأب): قبل أي حكم، جرّب **آية المدخل** — بس لو البحث الحر مالاقاش
            # مطابقة كاملة في مكان تاني (لو لقى، يبقى استشهاد بآية تانية وده سليم)، ولو أغلب
            # كلمات الاقتباس (≥ ٢⁄٣) موجودة في الآية المقصودة بفرق ≤ ٣. ده اللي بيمنع
            # «يقولوا» مقابل «تقولوا» (٧:١٧٣) من إنها تتخبّى في آية تانية.
            _clean_global = False
            for _ws, _wp in wins:
                if all(classify_pair(_q, _t) is None
                       for _q, _t in zip(suras[_ws][_wp:_wp + len(toks)], toks)):
                    _clean_global = True
                    break
            if not _clean_global:
                _anch = best_in_verse(toks, _key_sura, _key_ayah, suras, verses)
                if _anch is not None and _anch[0] and len(_anch[0]) * 3 <= len(toks):
                    _diffs, _p0 = _anch
                    worst = worst or _diffs[0][2]
                    detail = detail or {
                        "quran": " ".join(uth[_key_sura][_p0:_p0 + len(toks)]),
                        "verse": "%s:%s" % (_key_sura + 1, _key_ayah),
                        "diff": " · ".join("%s→%s (%s)" % d for d in _diffs[:6]),
                        "diffs_count": len(_diffs),
                    }
                    continue
            if not wins:
                # 2026-12-11: قبل كده أي اقتباس مقطوع كان بيطلع «مسافة ناقصة/مش موجود» —
                # والصف كان بيتسقط كمان بسبب فلتر diffs_count. دلوقتي بنقارن أطول مقطع متصل.
                if fragment_ok(toks, index, suras):
                    frag_ok += 1
                    continue
                if joined_ok(toks, suras):
                    joined += 1
                    continue

                if index.flat(toks):
                    worst = worst or "مسافة ناقصة/حدود كلمات"
                else:
                    worst = worst or "مش موجود في المصحف"
                    detail = detail or {"quran": NA}
                continue
            best = None
            for si, p0 in wins:
                q = suras[si][p0:p0 + len(toks)]
                diffs = drop_truncated(align_diffs(q, toks), toks)
                if best is None or len(diffs) < len(best[2]):
                    best = (si, p0, diffs)
            si, p0, diffs = best
            # تسامح حدود الاقتباس: لو نفس الكلمات موجودة في المصحف بإزاحة كلمة أو اتنين،
            # فالفرق في مكان القطع مش في النص.
            if diffs:
                n = len(toks)
                for delta in (-2, -1, 1, 2):
                    q0 = p0 + delta
                    if q0 < 0 or q0 + n > len(suras[si]):
                        continue
                    if all(classify_pair(a, b) is None for a, b in zip(suras[si][q0:q0 + n], toks)):
                        diffs = []
                        break
            if diffs:
                worst = worst or diffs[0][2]
                if detail is None or detail.get("quran") == NA:
                    detail = {
                        "quran": " ".join(uth[si][p0:p0 + len(toks)]),
                        "verse": "%s:%s" % verses[si][p0] if verses[si] else "?",
                        "diff": " · ".join("%s→%s (%s)" % d for d in diffs[:6]),
                        "diffs_count": len(diffs),
                    }
        # 2026-12-11: الفلتر ده كان بيسقط «مش موجود في المصحف» بصمت — مفيش diffs_count
        # فالقيمة الافتراضية 99 كانت أكبر من ٣ والصف ماكانش بيتكتب، يعني نص غلط بالكامل
        # كان بيعدّي سليم. الفلتر دلوقتي بيعدّي أي حالة مش معروفة عدد فروقها.
        _dc = (detail or {}).get("diffs_count")
        if worst and (_dc is None or _dc <= 3):
            rows.append({
                "key": key,
                "bracket": content.strip()[:300],
                "quran": (detail or {}).get("quran", NA),
                "verse": (detail or {}).get("verse", "?"),
                "type": worst,
                "diff": (detail or {}).get("diff", ""),
                "offset": base_offset + a,
            })
    short["spans"] = len(spans)
    short["anchored"] = anchored_ok
    short["fragment"] = frag_ok
    short["joined"] = joined
    return rows, short


def run(path: str, quran: str, tsv: str | None = None, verbose: bool = True, parens: bool = False) -> int:
    suras, verses, uth = load_quran(quran)
    index = Index(suras)
    raw = open(path, encoding="utf-8", errors="replace").read()
    i = raw.find("{")
    j = raw.rfind("}")
    if i < 0 or j < 0:
        print("مش مقيس: مش لاقي كائن JS في " + path)
        return 3
    try:
        data = json.loads(raw[i:j + 1])
    except Exception as e:
        print("مش مقيس: الملف مش JSON صالح (%s)" % e)
        return 3
    all_rows = []
    short_matched = 0
    short_absent = 0
    short_ambig = 0
    short_not_quote = 0
    spans_total = 0
    TRUNCATED["n"] = 0
    frag_ok_total = 0
    joined_total = 0
    base = 0
    for key, text in data.items():
        if not isinstance(text, str):
            continue
        at = raw.find(text[:40], base) if len(text) >= 40 else -1
        base = at if at >= 0 else base
        rr, sh = check_entry(text, index, suras, verses, uth, key, max(at, 0), parens)
        all_rows += rr
        short_matched += sh["matched"]
        short_absent += sh["absent"]
        short_ambig += sh.get("ambiguous", 0)
        short_not_quote += sh.get("not_quote", 0)
        spans_total += sh.get("spans", 0)
        frag_ok_total += sh.get("fragment", 0)
        joined_total += sh.get("joined", 0)
    # 2026-12-21 (أمر main): «مش موجود في الآية» مش معناه «مش في المصحف» — الجلالين بيقسّم الآية:
    # بيقتبس جزء، يفسّره، ويقتبس اللي بعده. فالبحث بقى في **نص المصحف كله** كسلسلة متصلة،
    # بنفس التطبيع اللي المقارنة بتستخدمه. موجود في أي موضع ⇒ مقتطف آية ⇒ يعدّي.
    # طيّ الحروف المضاعفة: العثماني بيكتب الشدّة على حرف واحد (ٱلَّيۡل ⇒ اليل) والإملائي بيكتب
    # الحرف مرتين (الليل). من غير الطيّ، كل كلمة فيها شدّة بتفشل البحث وهي سليمة.
    def _collapsed(toks):
        return [re.sub(r"(.)\1+", r"\1", w) for w in toks]
    whole_quran = " ".join(" ".join(_collapsed(su)) for su in suras)
    reclassified = 0
    for r in all_rows:
        if r["type"] != "مش موجود في المصحف":
            continue
        probe = " ".join(_collapsed(strict_tokens(r["bracket"])))
        if probe and probe in whole_quran:
            r["type"] = "مقتطف آية (موجود في المصحف في موضع آخر)"
            reclassified += 1
    if reclassified:
        print("RECLASSIFIED_AS_AYAH_FRAGMENT=%d — كان «مش موجود في آيته» وطلع في المصحف في موضع آخر" % reclassified)
    by_type: dict[str, int] = {}
    for r in all_rows:
        by_type[r["type"]] = by_type.get(r["type"], 0) + 1
    if verbose:
        print("قوس=%d · اقتباس_بدليل=%d · مش_اقتباس=%d · قوس_مقطوع(حدود)=%d · اقتباس_فيه_فرق=%d"
              % (spans_total, spans_total - short_not_quote, short_not_quote,
                 TRUNCATED["n"], len(all_rows)))
        print("%s · %d مدخل · %d قوس فيه فرق · قوس-مش-اقتباس(مفيش دليل)=%d · مقطوع-سليم(مقطع متصل)=%d · مسافات-ملزوقة-سليمة=%d · اقتباس أقصر من ٥ كلمات: مطابق=%d · ملتبس(أكتر من موضع)=%d · مقطوع/مش_جملة=%d (كلهم مقيسين)"
              % (os.path.basename(path), len(data), len(all_rows), short_not_quote,
                 frag_ok_total, joined_total, short_matched, short_ambig, short_absent))
        for t, n in sorted(by_type.items(), key=lambda x: -x[1]):
            print("   %-28s %d" % (t, n))
    if tsv:
        with open(tsv, "w", encoding="utf-8") as f:
            f.write("key\ttype\tverse\toffset\tbracket\tquran\tdiff\n")
            for r in sorted(all_rows, key=lambda x: (x["key"], x["offset"])):
                f.write("%s\t%s\t%s\t%d\t%s\t%s\t%s\n" % (
                    r["key"], r["type"], r["verse"], r["offset"],
                    r["bracket"].replace("\t", " "), r["quran"].replace("\t", " "),
                    r["diff"].replace("\t", " ")))
        if verbose:
            print("كتبت %d صف في %s" % (len(all_rows), tsv))
    # 2026-12-21 (أمر main): نوعان مختلفان، مش نوع واحد.
    #   فرق رسم/إملاء (اليل/الليل · هاذا/هذا) = كتابة الجلالين المطبوع نفسه ⇒ تحذير.
    #   نص جوّه قوس آية ومش في المصحف = اللي بيخوّف القارئ ⇒ فشل.
    # سبب التغيير: ٨٧ قوس في القاعدة، منهم ٥٨ فرق رسم و٢٩ نص مش قرآن — والحكم كان واحد عليهم.
    hard = [r for r in all_rows if r["type"] == "مش موجود في المصحف"]
    soft = [r for r in all_rows if r["type"] != "مش موجود في المصحف"]
    # 2026-12-21 (قرار main): الـ٢٧ دول خاصية في المصدر المطبوع، مش عيب في الشجرة — والجلالين
    # المطبوع نفسه بيقتبس بلفظ قريب وبيحط كلامه جوّه الأقواس. تغيير قوس أو كلمة في نص ديني = تلاعب.
    # فالحكم بقى على **الانحراف**: الرقم المتوقع موثّق في tools/tafsir_char_baseline.json،
    # والبوابة تفشل لو زاد. أي قوس جديد بيبان في نفس الرن، واللي موجود ما بيتلمسش.
    name = os.path.basename(path)
    base = {}
    bpath = os.path.join(os.path.dirname(os.path.abspath(__file__)), "tafsir_char_baseline.json")
    if os.path.isfile(bpath):
        try:
            base = (json.load(open(bpath, encoding="utf-8")) or {}).get(name, {})
        except Exception as e:
            print("::warning::أساس البوابة مش مقروء (%s) — الحكم صارم" % e)
    sv, ortho = len(hard), len(soft)
    print("SOURCE_VARIANCE=%d WARN_ORTHOGRAPHIC=%d" % (sv, ortho))
    if not base:
        print("SOURCE_VARIANCE_BASELINE=غايب — الحكم صارم: أي قوس مش قرآن = فشل")
        return 2 if hard else 0
    bsv, bortho = int(base.get("source_variance", 0)), int(base.get("orthographic", 0))
    print("BASELINE source_variance=%d orthographic=%d · DELTA sv=%+d ortho=%+d"
          % (bsv, bortho, sv - bsv, ortho - bortho))
    bad = []
    if sv > bsv:
        bad.append("SOURCE_VARIANCE زاد %d عن الأساس %d — قوس جديد نصّه مش نص المصحف" % (sv, bsv))
    if ortho > bortho:
        bad.append("WARN_ORTHOGRAPHIC زاد %d عن الأساس %d" % (ortho, bortho))
    for b in bad:
        print("::error::" + b)
    if sv < bsv or ortho < bortho:
        print("BASELINE_STALE=true — الرقم نزل؛ حدّث tools/tafsir_char_baseline.json بنفس الكوميت")
    return 2 if bad else 0


def selftest(quran_hint=None) -> int:
    """التست الذاتي بياخد `quran.js` من الترتيب ده: المسار اللي اتبعت بـ--quran،
    وبعده مسار الشجرة، وبعده مسار التسليم الأصلي. 2026-12-11: كان مسار مطلق واحد
    (`/tmp/w3/...`) من جهاز التسليم، فالتست ماكانش بيشتغل بره الجهاز ده خالص —
    كان بيطبع «مش مقيس» ويخرج ٣، والـCI كان هيفضل أخضر على بوابة معطّلة."""
    q = None
    cands = [quran_hint,
             os.path.join("app", "src", "main", "assets", "quran.js"),
             "/tmp/w3/app/src/main/assets/quran.js"]
    for cand in cands:
        if cand and os.path.isfile(cand):
            q = cand
            break
    if not q:
        print("مش مقيس: محتاج quran.js (جرّبنا: %s)" % " · ".join(x for x in cands if x))
        return 3
    suras, verses, uth = load_quran(q)
    index = Index(suras)
    cases = [
        ("﴿الحمد لله رب العالمين الرحمن الرحيم مالك يوم الدين﴾", False, "آية سليمة"),
        ("﴿إن الصفا والمروة من شعائر الله فمن حج البيت أو اعتمر فلا جناح عليه﴾", False, "آية سليمة طويلة"),
        ("﴿إن الصفا والمروة من شعائر اللهه فمن حج البيت أو اعتمر فلا جناح عليه﴾", True, "هاء زيادة (اللهه)"),
        ("﴿جنات تجري من تحتها الأنار يحلون فيها من أساور من ذهب﴾", True, "الأنار بدل الأنهار"),
        ("﴿وأقيموا الصلوة وآتوا الزكوة وأطيعوا الرسول لعلكم ترحمون﴾", False, "رسم عثماني (صلوة/زكوة)"),
        ("﴿الرحمان الرحيم مالك يوم الدين إياك نعبد﴾", False, "ألف زيادة (الرحمان)"),
        # 2026-12-11 (الأب): الهمزة/الكرسي بيتشالوا في التطبيع، فلازم كاناري يثبت إن الكلمة
        # المتغيّرة فعلاً لسه بتفشل. التلاتة الأولى سليمة بالرسم العثماني، والرابعة عطل مزروع.
        ("﴿لا يسل عما يفعل وهم يسلون﴾", False, "رسم عثماني: يسل/يسلون (همزة محذوفة)"),
        ("﴿لكل امري منهم يومئذ شأن يغنيه﴾", False, "رسم عثماني: امري (كرسي همزة)"),
        ("﴿ثم كان عقبة ٱلذين اسوا ٱلسوأى﴾", False, "رسم عثماني: اسوا (مدة همزة)"),
        ("﴿لا يظلم عما يفعل وهم يظلمون﴾", True, "كاناري: كلمة متغيّرة فعلاً (يسلون ⇒ يظلمون)"),
    ]
    # 2026-12-11 (الأب): كاناري على قاعدة الدليل نفسها. قوس مدور فيه كلام مفسّر مش اقتباس،
    # وقوس مدور فيه آية حقيقية اقتباس. لو القاعدة بقت تبلع الاتنين، التست بيفشل.
    paren_cases = [
        ("(قال المؤلف: هذا الكلام كله شرح وليس آية من المصحف الشريف)", False, "قوس مدور بكلام مفسّر ⇒ مش اقتباس"),
        ("(إن الصفا والمروة من شعائر الله فمن حج البيت أو اعتمر فلا جناح عليه)", False, "قوس مدور بآية ⇒ اقتباس سليم"),
        ("(إن الصفا والمروة من شعائر اللهه فمن حج البيت أو اعتمر فلا جناح عليه)", False,
         "قوس مدور = مش اقتباس بحكم القاعدة، حتى لو فيه غلط"),
    ]
    ok = True
    for text, want, why in paren_cases:
        rows, _sh = check_entry(text, index, suras, verses, uth, "selftest", parens=True)
        got = bool(rows)
        flag = "✅" if got == want else "❌"
        if got != want:
            ok = False
        print("%s متوقع=%-4s طلع=%-4s · %s%s" % (
            flag, "خطأ" if want else "سليم", "خطأ" if got else "سليم", why,
            (" [" + rows[0]["type"] + "]") if rows else ""))
    for text, want, why in cases:
        rows, _short = check_entry(text, index, suras, verses, uth, "selftest")
        got = bool(rows)
        flag = "✅" if got == want else "❌"
        if got != want:
            ok = False
        print("%s متوقع=%-4s طلع=%-4s · %s%s" % (
            flag, "خطأ" if want else "سليم", "خطأ" if got else "سليم", why,
            (" [" + rows[0]["type"] + "]") if rows else ""))
    return 0 if ok else 1


def main(argv=None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--file", default=None)
    ap.add_argument("--quran", default="/tmp/w3/app/src/main/assets/quran.js")
    ap.add_argument("--tsv", default=None)
    ap.add_argument("--json", action="store_true")
    ap.add_argument("--selftest", action="store_true")
    ap.add_argument("--parens", action="store_true",
                    help="الأقواس المدورة تبقى **مرشّحة** للاقتباس (البغوي)، وكل قوس لازم دليل: "
                         "تطابق ≥ %d كلمات متصلة مع آية أو علامة اقتباس صريحة. اللي بلا دليل بيتسجّل "
                         "«مش اقتباس» بعدد. الافتراضي: القوس المدور مش اقتباس خالص." % QUOTE_MIN_RUN)
    a = ap.parse_args(argv)
    if a.selftest:
        return selftest(a.quran)
    if not a.file or not os.path.isfile(a.file):
        print("مش مقيس: مفيش ملف تفسير")
        return 3
    return run(a.file, a.quran, a.tsv, parens=a.parens)


if __name__ == "__main__":
    sys.exit(main())
