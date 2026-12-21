#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة «كلام مش قرآن جوّه قوس آية» + رمز U+FDFA — لتفسير الجلالين وأي نص مُقتبس فيه آيات.

المشكلة اللي بتقيسها: خط الاستخراج ساب كلام المفسر جوّه قوس الآية في جزء من المواضع،
وحوّل «صلى الله عليه وسلم» لرمز U+FDFA في مواضع تانية. الاتنين مش قابلين للعدّ بالعين
على ٢٤ ألف قوس — فالقياس هنا آلي، ومخرجاته أرقام + نماذج بتراجعها بنفسك.

الطريقة (بلا تخمين، وكل خطوة على ملفات التطبيق نفسه):
  ١. مفردات القرآن بتتبني من `assets/quran.js` (نص مجمع الملك فهد، ١١٤ سورة · ٦٢٣٦ آية)
     — مش من مصدر خارجي ولا من ذاكرة النموذج.
  ٢. تطبيع موحّد للجهتين: شيل التشكيل والعلامات والتطويل، توحيد أ/إ/آ/ٱ→ا، ى/ئ→ي، ؤ→و،
     ة→ه، حذف الهمزة المفردة، والألف الخنجرية اللي الرسم العثماني بيحطها مكان الألف
     الكاملة (ٱلصَّلَوٰة = الصلاة، ٱلۡحَيَوٰة = الحياة)، وحذف الألف من الكلمتين — فالفرق
     الإملائي في الألف (اللي مش فرق معنى) مابيتحسبش عيب.
  ٣. كل كلمة في القوس بتتحسب «من القرآن» لو هي في المفردات، أو بفارق حرف واحد عن كلمة
     فيها (تسامح للكلمات الطويلة ≥٥ حروف بس: «سَيِّـَٔاتِهِم» = سيئاتهم).
  ٤. القوس بيبقى «فيه كلام مش قرآن» لو فيه **سلسلة متصلة** من الكلمات اللي مالهاش أصل في
     القرآن طولها ≥ --min-run (افتراضي ٢). اختلاف رسم كلمة واحدة بيكسر سلسلة طولها ١،
     فمش بيتحسب. إدخال جملة المفسر (كلمتين ورا بعض أو أكتر) بيتحسب.

الاستخدام:
    python3 tafsir_quote_gate.py <tree>                  # يلاقي ملف التفسير من كتالوج الكتب
    python3 tafsir_quote_gate.py <tree> --file data/tafsir_jalalayn.js
    python3 tafsir_quote_gate.py --file <ملف> --quran <quran.js> --json
    python3 tafsir_quote_gate.py <tree> --selftest       # عيوب معروفة: لازم تتكشف، والسليم لازم يعدّي

كود الخروج: ٠ = صفر عيب · ٢ = فيه عيوب · ٣ = مش مقيس (الملف مش موجود)
"""
from __future__ import annotations

import argparse
import json
import os
import re
import sys

NA = "غير متاح"
PUA_FDFA = "\ufdfa"                                   # ﷺ
PUA_RX = re.compile("[\ue000-\uf8ff]")
MARK_OPEN, MARK_CLOSE = "﴿", "﴾"                       # علامة الآية في التفاسير
BRACE_OPEN, BRACE_CLOSE = "{", "}"

# علامات التشكيل والرموز القرآنية والتطويل
_DIAC = re.compile("[\u0610-\u061a\u064b-\u065f\u0670\u0671\u06d6-\u06ed\u0640]")
# حروف عربية + مسافات بس؛ وعلامات الترقيم العربية (، ؛ ؟ ۔ ٪ ٫ ٬ ٭) تتشال لأنها في نفس النطاق
# وبتتحسب كلمة بره القرآن وتزوّد سلاسل الاتهام كذب.
_NONAR = re.compile("[^\u0600-\u06ff\s]+|[\u060c\u061b\u061f\u06d4\u066a-\u066d]+")
# «و» أو «ى» أو «ي» وراها ألف خنجرية وبعدها حرف ⇒ الألف الكاملة (صلاة · حياة · توفاهم).
# لو الألف الخنجرية في آخر الكلمة (أَعۡطَىٰ) فدي ألف مقصورة ومينفعش تتحول ألف كاملة.
_DAGGER = re.compile("(?:\u0648|\u0649|\u064a)\u0670(?=\\S)")


# كلمات بتاعة شرح المفسر مش متن آية. مش حكم قاطع (زي «قل أي شيء أكبر شهادة» فيها «أي» وهي آية)،
# فبتتطبع كإشارة للمراجعة، مش كفشل. مفيدة لما يكون كلام المفسر كله كلمات قرآنية (زي «أي الجزاء
# والحساب») فمش بيتكشف بالمفردات.
_MARKERS = ("أي", "يعني", "أعني", "المراد", "أيضا", "أيضًا", "قوله", "كقوله",
            "تقديره", "الضمير", "عائد", "ونحوه")
_MARKER_RX = re.compile(r"(?<![\u0621-\u064a])(" + "|".join(_MARKERS) + r")(?![\u0621-\u064a])")


def commentary_markers(text: str) -> list[str]:
    """كلمات شرح المفسر جوّه النص — بعد شيل التشكيل عشان «أيّكم» متتحسبش «أي»."""
    return _MARKER_RX.findall(_DIAC.sub("", text))


def norm_tokens(s: str) -> list[str]:
    """تطبيع عربي موحّد للجهتين (القرآن والنص المقتبس)."""
    s = _DAGGER.sub("\u0627", s)
    s = _DIAC.sub("", s)
    s = (s.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا").replace("ٱ", "ا")
          .replace("ى", "ي").replace("ئ", "ي").replace("ؤ", "و").replace("ء", ""))
    s = s.replace("ة", "ه").replace("ا", "")
    s = _NONAR.sub(" ", s)
    return s.split()


def _deletions(w: str) -> set[str]:
    return {w[:i] + w[i + 1:] for i in range(len(w))}


class Vocab:
    """مفردات القرآن + جيرانها بفارق حرف واحد (للكلمات ≥٥ حروف بس)."""

    def __init__(self, vocab: set[str]):
        self.vocab = vocab
        self.near: set[str] = set()
        for w in vocab:
            if len(w) >= 5:
                self.near |= _deletions(w)

    def has(self, w: str) -> bool:
        if len(w) <= 2:          # «ي» (أي) و«في»: مش دليل على حاجة، لا قرآن ولا كلام مفسر
            return True
        if w in self.vocab:
            return True
        if len(w) < 5:           # كلمة ٣-٤ حروف بفارق حرف واحد بتبقى كلمة تانية خالص
            return False
        if w in self.near:
            return True
        return any(d in self.vocab for d in _deletions(w))


def load_quran(path: str) -> list[list[str]]:
    """سور القرآن كسلاسل كلمات مطبَّعة — من quran.js بتاع التطبيق نفسه.

    كل سورة سلسلة واحدة متصلة: الآية بتتقتبس مع اللي بعدها في نفس السورة
    (﴿الحمد لله رب العالمين الرحمن الرحيم﴾ = ١:٢+١:٣)، فالفصل عند حدود السورة مش الآية.
    """
    raw = open(path, encoding="utf-8", errors="replace").read()
    i = raw.find("DB.quran")
    if i < 0:
        i = 0
    j = raw.find("[", i)
    depth, end = 0, -1
    for k in range(j, len(raw)):
        if raw[k] == "[":
            depth += 1
        elif raw[k] == "]":
            depth -= 1
            if depth == 0:
                end = k + 1
                break
    if end < 0:
        raise SystemExit("مش قادر أقرا مصفوفة DB.quran من " + path)
    data = json.loads(raw[j:end])
    suras: list[list[str]] = []
    for s in data if isinstance(data, list) else []:
        if not isinstance(s, dict):
            continue
        toks: list[str] = []
        for v in (s.get("v") or []):
            toks.extend(norm_tokens(v if isinstance(v, str) else str(v)))
        if toks:
            suras.append(toks)
    return suras


# ملفات التطبيق JS: «{ }» برّه النصوص هي بنية الكود مش قوس آية. عشان كده التحليل بيتشغّل على
# النصوص المقتبسة بس، وكل نص لوحده — قوس مفتوح في نص ومقفول في نص تاني مالوش معنى.
_STR_RX = re.compile(r'"((?:[^"\\]|\\.)*)"|\'((?:[^\'\\]|\\.)*)\'')


def extract_strings(text: str) -> list[str]:
    """كل النصوص المقتبسة في الملف، بعد فك الـ escapes."""
    out = []
    for m in _STR_RX.finditer(text):
        raw = m.group(1) if m.group(1) is not None else m.group(2)
        try:
            s = json.loads('"' + raw.replace('"', '\\"') + '"')
        except Exception:
            s = raw
        out.append(s)
    return out


def extract_brackets(text: str, braces: bool = True) -> tuple[list[tuple[int, int, str, str]], int]:
    """[(بداية، نهاية، المحتوى، النوع)] + عدد الأقواس المفتوحة بلا إغلاق."""
    pairs = [(MARK_OPEN, MARK_CLOSE, "mark")]
    if braces:
        pairs.append((BRACE_OPEN, BRACE_CLOSE, "brace"))
    spans = []
    unclosed = 0
    for op, cl, kind in pairs:
        pos = 0
        while True:
            i = text.find(op, pos)
            if i < 0:
                break
            j = text.find(cl, i + 1)
            if j < 0:
                unclosed += 1
                break
            spans.append((i, j + 1, text[i + 1:j], kind))
            pos = j + 1
        unclosed += max(0, text.count(op) - text.count(cl)) - (1 if text.count(op) > text.count(cl) else 0)
    spans.sort()
    return spans, unclosed


def uncovered(tokens: list[str], voc: Vocab, min_run: int):
    """(كلمات مالهاش أصل في مفردات القرآن، في سلاسل متصلة ≥ min_run، وعددها)."""
    covered = [voc.has(t) for t in tokens]
    runs, cur = [], []
    for i, c in enumerate(covered):
        if c:
            if cur:
                runs.append(cur)
                cur = []
        else:
            cur.append(i)
    if cur:
        runs.append(cur)
    long = [r for r in runs if len(r) >= min_run]
    return [tokens[i] for r in long for i in r], sum(len(r) for r in long)


def analyze(text: str, voc: Vocab, min_run: int = 2, strings: bool = True,
            braces: bool = True) -> dict:
    """strings=True: الملف JS فبيتقاس على نصوصه. False: النص العربي الخام."""
    units = extract_strings(text) if strings else [text]
    spans, unclosed = [], 0
    for u in units:
        sp, un = extract_brackets(u, braces)
        spans += sp
        unclosed += un
    bad = []
    impure = {"mark": 0, "brace": 0}
    total = {"mark": 0, "brace": 0}
    marker_hits = []
    for a, b, content, kind in spans:
        total[kind] += 1
        mk = commentary_markers(content)
        if mk:
            marker_hits.append({"kind": kind, "bracket": content.strip()[:160], "markers": mk[:4]})
        # القوس ممكن يحمل أكتر من آية مفصولة بنقط — كل جزء بيتقاس لوحده
        parts = [p for p in re.split(r"[…\.\u06d4]+", content) if p.strip()] or [content]
        for p in parts:
            toks = norm_tokens(p)
            if not toks:
                continue
            out, n_out = uncovered(toks, voc, min_run)
            if n_out:
                impure[kind] += 1
                bad.append({
                    "kind": kind,
                    "bracket": content.strip()[:200],
                    "part": p.strip()[:160],
                    "outside": " ".join(out)[:120],
                    "tokens": len(toks),
                    "outside_tokens": n_out,
                    "offset": a,
                })
                break
    return {
        "brackets": total["mark"] + total["brace"],
        "brackets_mark": total["mark"],
        "brackets_brace": total["brace"],
        "impure": impure["mark"] + impure["brace"],
        "impure_mark": impure["mark"],
        "impure_brace": impure["brace"],
        "unclosed": unclosed,
        "examples": bad[:12],
        "bad_all": bad,
        "markers": len(marker_hits),
        "marker_examples": marker_hits[:8],
        "pua_total": sum(u.count(PUA_FDFA) for u in units),
        "pua_in_brackets": sum(c.count(PUA_FDFA) for _a, _b, c, _k in spans),
        "pua_any_private_use": sum(len(PUA_RX.findall(u)) for u in units),
    }


# ————————————————————————————— إيجاد الملفات

def find_quran(tree: str) -> str | None:
    for c in ("app/src/main/assets/quran.js", "app/src/main/assets/quran_pages.json"):
        p = os.path.join(tree, c)
        if os.path.isfile(p):
            return p
    return None


def find_tafsir(tree: str, rel: str | None = None) -> str | None:
    if rel:
        p = rel if os.path.isabs(rel) else os.path.join(tree, rel)
        return p if os.path.isfile(p) else None
    for c in ("app/src/main/assets/data/tafsir_jalalayn.js",
              "app/src/main/assets/data/tafsir_sadi_qenc.lzma"):
        p = os.path.join(tree, c)
        if os.path.isfile(p):
            return p
    cat = os.path.join(tree, "app/src/main/assets/oi_books.json")
    if os.path.isfile(cat):
        try:
            books = json.load(open(cat, encoding="utf-8")).get("books") or []
        except Exception:
            books = []
        for b in books:
            if b.get("cat") == "tafsir":
                for f in (b.get("files") or []):
                    p = os.path.join(tree, "app/src/main/assets", f)
                    if os.path.isfile(p):
                        return p
    base = os.path.join(tree, "app/src/main/assets")
    for root, _d, fs in os.walk(base):
        for f in fs:
            if "tafsir" in f and (f.endswith(".js") or f.endswith(".lzma")):
                return os.path.join(root, f)
    return None


WEAK = set("اويىهء")


def _skel(w: str) -> str:
    """هيكل حروف الكلمة: بلا حروف العلة والهمزة — بيمسك الرسم العثماني والرسم العادي سوا."""
    return "".join(c for c in w if c not in WEAK)


def paren_report(text: str, voc: Vocab, suras: list[list[str]], minlen: int = 40) -> dict:
    """قاعدة القوس المدور: «(...) ≥ minlen حرف وهيكل حروفه موجود في المصحف» = اقتباس قرآني.

    التصنيف: مطابق (الهيكل كامل متصل في المصحف) · مسافات (الحروف بنفس الترتيب بس حدود الكلمات
    مختلفة أو الاقتباس ناقص) · تاني (قراءة مختلفة/نص مش قرآن). الأرقام بتطلع بالعدّ، مش بالتقدير.
    """
    corpus = "\x01".join("\x00".join(_skel(w) for w in v) for v in suras)
    flat = "\x01".join("".join(_skel(w) for w in v) for v in suras)

    def full(t):
        return "\x00".join(_skel(w) for w in t) in corpus

    def flatmatch(t):
        return "".join(_skel(w) for w in t) in flat

    cands = []
    for u in (extract_strings(text) if text.lstrip().startswith(("DB.", "window.")) else [text]):
        i = 0
        while True:
            a = u.find("(", i)
            if a < 0:
                break
            b = u.find(")", a + 1)
            if b < 0:
                break
            c = u[a + 1:b]
            i = b + 1
            if len(c) >= minlen:
                cands.append(c)
    ok = sp = other = 0
    ex = {"spacing": [], "other": []}
    for c in cands:
        parts = [p for p in re.split(r"[…\.\u06d4]+", c) if p.strip()] or [c]
        good, sponly = True, False
        for p in parts:
            t = norm_tokens(p)
            if not t:
                continue
            if not full(t):
                good = False
                if flatmatch(t):
                    sponly = True
        if good:
            ok += 1
        elif sponly:
            sp += 1
            if len(ex["spacing"]) < 6:
                ex["spacing"].append(c.strip()[:120])
        else:
            other += 1
            if len(ex["other"]) < 8:
                ex["other"].append(c.strip()[:120])
    return {"minlen": minlen, "candidates": len(cands), "exact": ok,
            "spacing": sp, "other": other, "examples": ex}


def selftest(voc: Vocab, min_run: int = 2) -> int:
    """عيوب معروفة في نص صناعي: لازم تتكشف، والنص السليم لازم يعدّي. كل حالة بتقيس اللي بتقوله."""
    verse = "الحمد لله رب العالمين الرحمن الرحيم مالك يوم الدين"
    cases = [
        ("﴿%s﴾" % verse, "impure", False, "آية سليمة بين علامتي آية"),
        ("﴿%s﴾ أي الثناء على الله بصفاته" % verse, "impure", False, "كلام المفسر بره القوس"),
        ("﴿%s أي الثناء بصفاته﴾" % verse, "impure", True, "كلام المفسر جوّه القوس"),
        ("﴿%s﴾" % verse.replace("الرحمن", "الرحمان"), "impure", False, "اختلاف رسم كلمة (رحمن/رحمان)"),
        ("{%s}" % verse, "impure", False, "آية سليمة بين قوسين معقوفين"),
        ("﴿%s﴾" % verse.replace("الرحيم", "الرحيمﷺ"), "pua", True, "رمز U+FDFA جوّه القوس"),
        ("﴿%s﴾ ﷺ" % verse, "pua", False, "U+FDFA بره القوس (مش عيب قرآن)"),
        ("﴿مالك يوم الدين أي الجزاء والحساب يوم القيامة﴾", "marker", True,
         "شرح بكلمات قرآنية جوّه القوس (بيتكشف بالإشارة)"),
        ("﴿قل أي شيء أكبر شهادة قل الله﴾", "marker", True,
         "آية فيها «أي» — إشارة معروفة، بتراجع بالعين"),
    ]
    ok = True
    for text, measure, want, why in cases:
        r = analyze(text, voc, min_run, strings=False)
        got = (r["pua_in_brackets"] > 0) if measure == "pua" else (
            r["markers"] > 0 if measure == "marker" else r["impure"] > 0)
        flag = "✅" if got == want else "❌"
        if got != want:
            ok = False
        print("%s %-6s متوقع=%-4s طلع=%-4s · %s" % (flag, measure, "عيب" if want else "سليم",
                                                     "عيب" if got else "سليم", why))
    return 0 if ok else 1


def main(argv=None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("tree", nargs="?", default=".")
    ap.add_argument("--file", default=None)
    ap.add_argument("--quran", default=None)
    ap.add_argument("--min-run", type=int, default=2)
    ap.add_argument("--no-braces", action="store_true", help="اقرأ ﴿﴾ بس، واترك { } (عنوان باب في الفهارس)")
    ap.add_argument("--selftest", action="store_true")
    ap.add_argument("--parens", action="store_true", help="قاعدة القوس المدور ≥٤٠ حرفًا (للبغوي)")
    ap.add_argument("--parens-min", type=int, default=40)
    ap.add_argument("--json", action="store_true")
    a = ap.parse_args(argv)

    qp = a.quran or find_quran(a.tree)
    if not qp or not os.path.isfile(qp):
        print("مش مقيس: مفيش quran.js لبناء مفردات القرآن — " + str(qp))
        return 3
    suras = load_quran(qp)
    vocab = {t for s in suras for t in s}
    voc = Vocab(vocab)

    if a.selftest:
        print("# quran: %d سورة · %d كلمة · %d نوع" % (len(suras), sum(len(s) for s in suras), len(vocab)))
        return selftest(voc, a.min_run)

    tf = find_tafsir(a.tree, a.file)
    if not tf or not os.path.isfile(tf):
        print("مش مقيس: ملف التفسير مش في الشجرة (الكتالوج بيطلب data/tafsir_jalalayn.js "
              "والملف مش موجود في الحزمة) — N/A مش PASS")
        return 3
    text = open(tf, encoding="utf-8", errors="replace").read()
    r = analyze(text, voc, a.min_run, braces=not a.no_braces)
    if a.parens:
        r["parens"] = paren_report(text, voc, suras, a.parens_min)
    r["file"] = tf
    r["quran_suras"] = len(suras)
    r["quran_tokens"] = sum(len(s) for s in suras)
    if a.json:
        print(json.dumps(r, ensure_ascii=False, indent=1))
    else:
        print("%s · %d حرف" % (os.path.basename(tf), len(text)))
        print("أقواس: %d (﴿﴾ %d · {} %d) · مفتوحة بلا إغلاق: %d · فيها كلام بره القرآن: %d (﴿﴾ %d · {} %d)"
              % (r["brackets"], r["brackets_mark"], r["brackets_brace"], r["unclosed"],
                 r["impure"], r["impure_mark"], r["impure_brace"]))
        print("U+FDFA: %d (جوّه الأقواس: %d) · رموز private-use: %d"
              % (r["pua_total"], r["pua_in_brackets"], r["pua_any_private_use"]))
        print("كلمات شرح جوّه الأقواس (إشارة للمراجعة، مش حكم): %d" % r["markers"])
        for e in r["marker_examples"]:
            print("  ~ [%s] «%s» — %s" % (e["kind"], e["bracket"][:110], "، ".join(e["markers"])))
        if "parens" in r:
            pr = r["parens"]
            print("القوس المدور ≥%d حرف: مرشحات=%d · مطابق للمصحف=%d · فرق مسافات=%d · تاني=%d"
                  % (pr["minlen"], pr["candidates"], pr["exact"], pr["spacing"], pr["other"]))
            for c in pr["examples"]["spacing"]:
                print("  ~ مسافات: «%s»" % c)
            for c in pr["examples"]["other"]:
                print("  ✗ تاني: «%s»" % c)
        for e in r["examples"]:
            print("  · [%s · %d كلمة · %d بره] «%s» — بره: %s"
                  % (e["kind"], e["tokens"], e["outside_tokens"], e["bracket"][:120], e["outside"][:60]))
    # 2026-12-21 (أمر main): رقم واحد للحقيقة الواحدة. الأساس ملك tools/tafsir_char_baseline.json
    # (نفس الملف اللي tafsir_char_gate.py بيقراه)، والبواية دي **مابتحسبش رقمها بنفسها**:
    # الرقم الموثّق = معروف، والزيادة عليه = فشل. معيار البوابتين مختلف (char = نص مش في المصحف،
    # quote = كلام مش قرآن حتى لو كلماته قرآنية)، فكل واحدة ليها رقمها الموثّق في نفس الملف.
    documented = None
    documented_pua = 0
    try:
        bpath = os.path.join(os.path.dirname(os.path.abspath(__file__)), "tafsir_char_baseline.json")
        b = json.load(open(bpath, encoding="utf-8")).get(os.path.basename(r.get("file") or a.file or ""), {})
        if b.get("quote_gate_impure") is not None:
            documented = int(b["quote_gate_impure"])
        if b.get("quote_gate_pua_in_brackets") is not None:
            documented_pua = int(b["quote_gate_pua_in_brackets"])
        else:
            documented_pua = 0
    except Exception as e:
        print("::warning::أساس الجلالين مش مقروء (%s) — الحكم صارم" % e)
    print("QUOTE_GATE_IMPURE=%d BASELINE=%s · UNCLOSED=%d · PUA=%d"
          % (r["impure"], documented if documented is not None else "غايب", r["unclosed"], r["pua_in_brackets"]))
    grew = documented is not None and r["impure"] > documented
    if grew:
        print("::error::QUOTE_GATE_IMPURE زاد %d عن الأساس %d — قوس جديد فيه كلام مش قرآن" % (r["impure"], documented))
    pua_grew = r["pua_in_brackets"] > documented_pua
    if pua_grew:
        print("::error::PUA_IN_BRACKETS زاد %d عن الأساس %d" % (r["pua_in_brackets"], documented_pua))
    return 0 if (not grew and not pua_grew and r["unclosed"] == 0) else 2


if __name__ == "__main__":
    sys.exit(main())
