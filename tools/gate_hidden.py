#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G135 — الصفوف المخفية مسجّلة ومفسّرة: كل صف `hidden` في `oi_books.json` له سطر في
`tools/HIDDEN.tsv` بسبب مكتوب من مفردات محدودة، ودليل مقيس على السبب نفسه.

**القاعدة (أمر main 2026-12-12):** صفر إخفاء بلا سبب. أي صف مخفي بلا سبب مكتوب = FAIL،
سواء كان له محتوى مشحون أو لأ.

**الخلفية:** كوميت `1e3b072` خفى ٢٢٦ صف بقاعدة بتشوف دليل محتوى واحد (`vol/data/oi_lz`)
وتسيب التاني (`vol/data/*.js`). من ساعتها والرقم «١٧٩ مخفي» رقم مجهول: ١٤٤ منهم كانوا
مكتوبين `no-reason`. السجل ده بقى بيسمّي كل واحد بسببِه ودليله.

**المفردات (reason):**
  · `alias`         صف مرادف — `reason_source` = `alias→<key>`، والهدف لازم يكون في الكتالوج.
  · `second-copy`   نسخة تانية من كتاب في المكتبة — `reason_source` = `dup→<key>[,<key>]`،
                    والهدف لازم يكون في الكتالوج، وممنوع سلسلة نسخ (الهدف نفسه second-copy).
  · `screen`        متنو مشحون لكن بيقدّمه قسمه المستقل — `reason_source` = `screen→<asset>@<Reader>.kt`،
                    والملف لازم يكون موجود في الأصول والقارئ موجود في الكود.
  · `corpus-only`   مفيش ملف متن للصف في الشجرة (لا أصول الـAPK ولا `corpus/archive`)؛
                    اسمه مذكور في `tools/MANIFEST_ALL.tsv` — `reason_source` = `manifest→<path> (<bytes> B)`،
                    والمسار والبايتات لازم يطابقوا المانيفست. **المانيفست إعلان مش تحقق بايتات:**
                    بيقول إن باك اتبنى فيه المسار ده بره الشجرة، ومش بيثبت إن الملف موجود عندنا.
                    البوابة بتفحص الإعلان نفسه (المسار والبايتات)، مش وجود الملف.
  · `archive-only`  متنو في `corpus/archive/oi_lz` بس — `reason_source` = `archive→<path>`،
                    والمسار لازم يكون موجود على القرص.
  · `shown`        مش سبب — **حالة**: صف مش مخفي كان مخفي واتعرّض، فالسبب والتاريخ
                    مكتوبين. `reason_source` = `shown→<date>`. سطر `shown` لصف مخفي = تناقض.

`no-reason` و`rule-1e3b072` اتقفلوا: أي واحد منهم بقى FAIL.

    python3 tools/gate_hidden.py <tree>
"""
import os
import re
import sys
from gate_common import missing_artifact

GID = "G135"
NAME = "الصفوف المخفية مسجّلة ومفسّرة — صفر إخفاء بلا سبب مكتوب"
F = os.path.join("tools", "HIDDEN.tsv")
CAT = os.path.join("app", "src", "main", "assets", "oi_books.json")
MAN = os.path.join("tools", "MANIFEST_ALL.tsv")
ASSETS = os.path.join("app", "src", "main", "assets")
KOTLIN = os.path.join("app", "src", "main", "java", "com", "zadmuslim", "app2")

REASONS = {"alias", "second-copy", "screen", "corpus-only", "archive-only", "unverified-source"}
RETIRED = {"no-reason", "rule-1e3b072"}
CHAIN_OK = {"corpus-only", "archive-only", "screen"}
ALIAS = re.compile(r"^alias→(.+)$")
DUP = re.compile(r"^dup→(.+)$")
SCREEN = re.compile(r"^screen→([^@]+)@([A-Za-z0-9_]+\.kt)$")
PACK = re.compile(r"^manifest→(\S+) \((\d+) B\)$")
ARCH = re.compile(r"^archive→(.+)$")


def _manifest(root):
    out = {}
    p = os.path.join(root, MAN)
    if not os.path.isfile(p):
        return out
    for line in open(p, encoding="utf-8"):
        if line.startswith("#"):
            continue
        c = line.rstrip("\n").split("\t")
        if len(c) == 3 and c[0] != "pack":
            try:
                out[c[1]] = int(c[2])
            except ValueError:
                pass
    return out


def _book_files(b):
    """ملفات متن الصف كما بيحلها التطبيق (`OiPaths.volumePath` و`Direct`): مسار لكل جزء."""
    if (b.get("src") or "oi").lower() == "direct":
        return [f for f in (b.get("files") or [])]
    parts = b.get("parts") or []
    if parts:
        return ["data/oi_lz/%s01.lzma" % ((p.split("|")[0] or "").strip() or b.get("key", ""))
                for p in parts]
    n = max(int(b.get("n") or 1), 1)
    return ["data/oi_lz/%s%s.lzma" % (b.get("key", ""), "0%d" % v if v < 10 else v)
            for v in range(1, n + 1)]


def _visible_without_text(root, books):
    """صف ظاهر للمستخدم ومالوش ملف متن = طريق مسدود: المستخدم بيدوس ومفيش حاجة تفتح.

    2026-12-13 (أمر main): البوابة كانت بتقيس الإخفاء بس — «صفر إخفاء بلا سبب». الفحص ده بيقيس
    الاتجاه التاني: **صفر صف ظاهر بلا متن**. الملفات بتتحل بنفس قواعد التطبيق (oi_lz للأجزاء،
    و`files` لكتب `direct`)، وبتتأكد على القرص.
    """
    import os as _os
    bad = []
    for b in books:
        if b.get("hidden") is True or str(b.get("hidden")) == "true":
            continue
        # ٢٢ ديسمبر ٢٠٢٦: صف المجلد (`volume_of`) مش صف مكتبة — `Oi.load` بيشيله (OiLib.kt:47)،
        # ومتنه ملف أبوّه مش ملفه. عدّه هنا كان بيدّي «٦٤٦ صف ظاهر بلا متن» وهو بيعدّ ٦٤٥ جزء.
        if b.get("volume_of"):
            continue
        # صف المرادف كمان مش صف مكتبة: `Oi.load` بيحوّله لخريطة أسماء، ومتنه في الصف اللي بيشاور عليه.
        if b.get("alias") is not None:
            continue
        want = _book_files(b)
        if not want:
            bad.append("%s: صف ظاهر ومالوش ملفات معلنة" % b.get("key"))
            continue
        # الملف ممكن يكون على `assets/<path>` أو `assets/vol/<path>` — الاتنين مسار واحد في التطبيق.
        miss = [w for w in want
                if not (_os.path.isfile(_os.path.join(root, ASSETS, w))
                        or _os.path.isfile(_os.path.join(root, ASSETS, "vol", w)))]
        if miss:
            bad.append("%s: صف ظاهر ومفيش ملف متنه (%s)" % (b.get("key"), ", ".join(miss[:3])))
    return bad


def gate_hidden(root):
    import json
    cat = os.path.join(root, CAT)
    reg = os.path.join(root, F)
    if not os.path.isfile(cat):
        return False, "الكتالوج مش موجود: %s" % CAT
    if not os.path.isfile(reg):
        return missing_artifact("tools/HIDDEN.tsv")
    books = json.load(open(cat, encoding="utf-8"))["books"]
    bykey = {b.get("key", ""): b for b in books}

    def hidden(b):
        return b.get("hidden") is True or str(b.get("hidden")) == "true"

    hid = {k for k, b in bykey.items() if hidden(b)}
    rows = {}
    bad_shape = []
    for n, line in enumerate(open(reg, encoding="utf-8"), 1):
        if not line.strip() or line.startswith("#"):
            continue
        c = line.rstrip("\n").split("\t")
        if c[0] == "key":
            continue
        if len(c) < 7:
            bad_shape.append("%d:%s" % (n, c[0] if c else "?"))
            continue
        rows[c[0]] = {"reason": c[2].strip(), "src": c[3].strip(), "content": c[4].strip()}
    if bad_shape:
        return False, "سطور في %s ناقصة الأعمدة (لازم ٧): %s" % (F, " · ".join(bad_shape[:5]))

    # الصنفان دول يتحصّلوا في problems مش يرجعوا فورًا: بوابة بتقف عند أول صنف
    # بتخبّي باقي الأصناف، والقارئ بيفتكر إن دي كل المشاكل.
    problems = []
    # 2026-12-13 (أمر main): صفر مدخلات = FAIL مش PASS.
    # العيب المقيس: كتالوج بلا صف مخفي + سجل بلا صفوف كان بيعدّي، فالبوابة بتقول PASS وهي
    # ماقاستش حاجة — وكاناري «رأس فقط» بيفوت عليها. الرقم اللي مش مقيس مش نجاح.
    if not hid:
        problems.append("صفر صف مخفي في الكتالوج — البوابة مش بتقيس حاجة")
    if not rows:
        problems.append("صفر صف في %s — السجل فاضي، مفيش حاجة مقاسة" % F)
    unregistered = sorted(hid - set(rows))
    if unregistered:
        problems.append("%d صف مخفي مش مسجّل في %s: %s"
                        % (len(unregistered), F, " · ".join(unregistered[:6])))
    # 2026-12-12: البوابة بقت تقيس الاتجاهين. سطر لصف مش مخفي مسموح **بس** بحالة `shown`
    # (كتاب اتعرّض بعد ما كان مخفي، وسببه وتاريخه مكتوبين) — مش بحذف صامت للسطر.
    shown = sorted(k for k in (set(rows) - hid) if rows[k]["reason"] == "shown")
    stale = sorted(k for k in (set(rows) - hid) if rows[k]["reason"] != "shown")
    if stale:
        problems.append("%d سطر في %s لصف مش مخفي بلا حالة `shown` (السجل بايت): %s"
                        % (len(stale), F, " · ".join(stale[:6])))
    nodate = [k for k in shown if not rows[k]["src"].startswith("shown→")]
    if nodate:
        problems.append("%d سطر `shown` بلا تاريخ في العمود الرابع (`shown→<date>`): %s"
                        % (len(nodate), " · ".join(nodate[:6])))

    reasons = {}
    man = _manifest(root)
    for k in sorted(hid):
        if k not in rows:
            continue
        r = rows[k]
        reason, src = r["reason"], r["src"]
        reasons[reason] = reasons.get(reason, 0) + 1
        if not reason:
            problems.append("%s: سبب فاضي" % k)
            continue
        if reason == "shown":
            problems.append("%s: صف مخفي مكتوب عليه `shown` — تناقض" % k)
            continue
        if reason in RETIRED:
            problems.append("%s: سبب مسحوب `%s` — لازم سبب مسمّى" % (k, reason))
            continue
        if reason not in REASONS:
            problems.append("%s: سبب مش من المفردات `%s`" % (k, reason))
            continue
        if reason == "alias":
            m = ALIAS.match(src)
            if not m:
                problems.append("%s: alias بلا هدف `%s`" % (k, src))
            elif m.group(1) not in bykey:
                problems.append("%s: هدف المرادف مش في الكتالوج `%s`" % (k, m.group(1)))
            continue
        if reason == "second-copy":
            m = DUP.match(src)
            if not m:
                problems.append("%s: second-copy بلا هدف `%s`" % (k, src))
                continue
            targets = [t for t in m.group(1).split(",") if t]
            missing = [t for t in targets if t not in bykey]
            if missing:
                problems.append("%s: هدف النسخة التانية مش في الكتالوج `%s`" % (k, ",".join(missing)))
                continue
            if all(rows.get(t, {}).get("reason") == "second-copy" for t in targets):
                problems.append("%s: سلسلة نسخ — كل الأهداف نفسها second-copy" % k)
            continue
        if reason == "screen":
            m = SCREEN.match(src)
            if not m:
                problems.append("%s: screen بلا مسار وقارئ `%s`" % (k, src))
                continue
            asset, reader = m.group(1), m.group(2)
            if not os.path.isfile(os.path.join(root, ASSETS, asset)):
                problems.append("%s: ملف الشاشة مش في الأصول `%s`" % (k, asset))
            if not os.path.isfile(os.path.join(root, KOTLIN, reader)):
                problems.append("%s: قارئ الشاشة مش في الكود `%s`" % (k, reader))
            continue
        if reason == "corpus-only":
            m = PACK.match(src)
            if not m:
                problems.append("%s: corpus-only بلا أثر في المانيفست `%s`" % (k, src))
                continue
            path, size = m.group(1), int(m.group(2))
            if path not in man:
                problems.append("%s: المسار مش في MANIFEST_ALL.tsv `%s`" % (k, path))
            elif man[path] != size:
                problems.append("%s: بايتات الباك مختلفة عن المانيفست (%d ≠ %d)" % (k, man[path], size))
            if r["content"] != "no":
                problems.append("%s: corpus-only ومحتواه مشحون — سبب غلط" % k)
            # السبب المكتوب مش تحقق: لو الملف بقى في أصول الـAPK، «مفيش ملف» بقت كدبة
            name = os.path.basename(path)
            if os.path.isfile(os.path.join(root, ASSETS, "vol", "data", "oi_lz", name)):
                problems.append("%s: corpus-only وملفه موجود في أصول الـAPK `%s` — السبب منقضي" % (k, name))
            continue
        if reason == "archive-only":
            m = ARCH.match(src)
            if not m:
                problems.append("%s: archive-only بلا مسار `%s`" % (k, src))
                continue
            if not os.path.isfile(os.path.join(root, m.group(1))):
                problems.append("%s: مسار الأرشيف مش موجود `%s`" % (k, m.group(1)))
            if r["content"] != "no":
                problems.append("%s: archive-only ومحتواه مشحون — سبب غلط" % k)
    # صفر صف ظاهر بلا متن — الشرط الجديد (أمر main 2026-12-13).
    visible_bad = _visible_without_text(root, books)
    if visible_bad:
        problems.append("%d صف ظاهر بلا متن: %s"
                        % (len(visible_bad), " · ".join(visible_bad[:6])))

    if problems:
        return False, "%d مشكلة: %s" % (len(problems), " · ".join(problems[:8]))
    detail = " · ".join("%s=%d" % (k, reasons[k]) for k in sorted(reasons))
    return True, "مخفي=%d · مسجّل=%d · معروض=%d · %s · صفر بلا سبب · صفر سطر بايت" % (
        len(hid), len(rows), len(shown), detail)


def main(root="."):
    ok, msg = gate_hidden(root)
    print("%s %s %s — %s" % (GID, "PASS" if ok else "FAIL", NAME, msg))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else "."))
