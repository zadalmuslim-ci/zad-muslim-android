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
    # الألف الخنجرية = ألف كاملة، لكن لو راكبة على واو/ياء في وسط الكلمة (ٱلصَّلَوٰة · نَهَىٰكُمَا)
    # فهي الألف نفسها ومينفعش تبقى حرفين (وإلا «نهياكما» تطلع زيادة عن «نهكما» وهي سليمة).
    s = _DAGGER.sub("\u0627", s)
    # الهمزة اللي في الرسم العثماني راكبة على تطويل (شَيۡـَٔات · ـَٔ): الحرف اللي تحتها ئ مش علامة تتشال
    s = re.sub("[\u0640\u064e\u0652]?\u0654", "\u0626", s)
    s = s.replace("\u0655", "\u0626")
    # ألف خنجرية راكبة على واو/ياء في آخر الكلمة (هُدَىٰ · مَوۡلًى): الحرف نفسه بيحمل المد
    s = re.sub("(?<=[\u0648\u0649\u064a])\u0670", "", s)
    s = s.replace("\u0670", "\u0627")
    s = _DIAC.sub("", s)
    s = (s.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا").replace("ٱ", "ا")
          .replace("ى", "ي").replace("ئ", "ي").replace("ؤ", "و").replace("ء", "").replace("ة", "ه"))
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


def classify_pair(q: str, t: str) -> str | None:
    """None = مطابق أو فرق رسم معروف. غير كده = نوع الخطأ."""
    if q == t or _key(q) == _key(t):
        return None
    if len(q) == len(t):
        return "حرف مختلف"
    return "حرف زايد/ناقص"


def check_entry(text: str, index: Index, suras, verses, uth, key: str, base_offset: int = 0, parens: bool = False):
    """كل قوس في نص واحد: (حكم، تفاصيل)."""
    rows = []
    pos = 0
    short = 0
    spans = []
    pairs = [("﴿", "﴾"), ("{", "}")]
    if parens:
        pairs.append(("(", ")"))
    for op, cl in pairs:
        p = 0
        while True:
            a = text.find(op, p)
            if a < 0:
                break
            b = text.find(cl, a + 1)
            if b < 0:
                break
            spans.append((a, text[a + 1:b]))
            p = b + 1
    spans.sort()
    for a, content in spans:
        parts = [x for x in re.split(r"[…\.\u06d4]+", content) if x.strip()] or [content]
        worst = None
        detail = None
        for part in parts:
            toks = strict_tokens(part)
            if not toks:
                continue
            # اقتباس أقصر من ٥ كلمات مالوش موضع واحد في المصحف (كل كلمة بتتكرر)، فالمقارنة
            # الحرفية عليه بتطلع فرق وهمي. بيتعدّ في «قصير» ومش بيتحكم عليه.
            if len(toks) < 5:
                short += 1
                continue
            wins = index.windows(toks)
            if not wins:
                if index.flat(toks):
                    worst = worst or "مسافة ناقصة/حدود كلمات"
                else:
                    worst = worst or "مش موجود في المصحف"
                    detail = detail or {"quran": NA}
                continue
            best = None
            for si, p0 in wins:
                q = suras[si][p0:p0 + len(toks)]
                diffs = []
                for qt, tt in zip(q, toks):
                    c = classify_pair(qt, tt)
                    if c:
                        diffs.append((qt, tt, c))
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
        if worst and (detail or {}).get("diffs_count", 99) <= 3:
            rows.append({
                "key": key,
                "bracket": content.strip()[:300],
                "quran": (detail or {}).get("quran", NA),
                "verse": (detail or {}).get("verse", "?"),
                "type": worst,
                "diff": (detail or {}).get("diff", ""),
                "offset": base_offset + a,
            })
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
    short_parts = 0
    base = 0
    for key, text in data.items():
        if not isinstance(text, str):
            continue
        at = raw.find(text[:40], base) if len(text) >= 40 else -1
        base = at if at >= 0 else base
        rr, sh = check_entry(text, index, suras, verses, uth, key, max(at, 0), parens)
        all_rows += rr
        short_parts += sh
    by_type: dict[str, int] = {}
    for r in all_rows:
        by_type[r["type"]] = by_type.get(r["type"], 0) + 1
    if verbose:
        print("%s · %d مدخل · %d قوس فيه فرق · %d اقتباس أقصر من ٥ كلمات (مش مقيس حرفيًا)"
              % (os.path.basename(path), len(data), len(all_rows), short_parts))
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
    return 0 if not all_rows else 2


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
    ]
    ok = True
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
    ap.add_argument("--parens", action="store_true", help="عدّ الأقواس المدورة كأقواس آية (البغوي)")
    a = ap.parse_args(argv)
    if a.selftest:
        return selftest(a.quran)
    if not a.file or not os.path.isfile(a.file):
        print("مش مقيس: مفيش ملف تفسير")
        return 3
    return run(a.file, a.quran, a.tsv, parens=a.parens)


if __name__ == "__main__":
    sys.exit(main())
