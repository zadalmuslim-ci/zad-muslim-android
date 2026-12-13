#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
بوابة صفحة السورة — ١١٤/١١٤، مقاسة من المحتوى المشحون نفسه.

**إيه اللي بتقيسه (وكل رقم بيطلع مطبوعًا):**
 ١. **١١٤/١١٤**: كل سورة ليها صفحة بآياتها الكاملة (مجموع ٦٢٣٦ آية) — صفحة بصفر آيات = FAIL.
 ٢. **صفر تفسير = FAIL**: كل فرع لازم يكون معاه نص تفسير من كتاب مشحون، باسم الكتاب والموضع.
 ٣. **٤–٦ أفرع** لكل صفحة (أرضية المالك)، وعناوينها مش مكررة جوّا الصفحة.
 ٤. **صفر اختراع**: كل عنوان فرع إما بداية نص آيته بالحرف، يا إما عنوان محور مشحون في خريطة السورة،
    يا إما اسم كتاب تفسير مشحون (فرع المقارنة). أي عنوان تالت = FAIL بالاسم.
 ٥. **نص الآية بالبايت**: نص كل فرع موجود بالحرف في آيات سورته من `quran.js` — مفيش تشكيل مضاف.
 ٦. **الزحمة بالعدد**: التخطيط ([TopicPageLayout]، نفس الأرقام هنا) على ٣٢٠/٣٦٠/٤١٢/٤٨٠dp
    وعند أقصى تكبير — البطاقة لازم تفضل فوق أرضية القراءة، وعدد الأعمدة يتقاس مش يتخمّن.

**مصادر الأرقام:** `app/src/main/assets/quran.js` · `surah_maps/*.json` · `vol/data/tafsir_*.js` ·
أسماء الكتب من `Tafsir.kt` (مصدر واحد للأسماء، مفيش كتالوج تاني هنا).
"""
import glob
import json
import os
import re
import sys

MIN_BRANCHES = 4
MAX_BRANCHES = 6
TITLE_WORDS = 5
TITLE_CHARS = 34
PREVIEW_AYAH_CHARS = 96
PREVIEW_TAFSIR_CHARS = 76
NO_SOURCE = "مفيش مصدر عندنا"
BOOKS = ["muyassar", "mokhtasar", "jalalayn"]
# 2026-12-13 (main): مفتاح الخريطة `bagh` هو نفسه `baghawi` في Tafsir.kt — ربط مؤكد من المالك.
BOOK_ALIAS = {"bagh": "baghawi"}

# نفس أرقام TopicPageLayout.kt — أي اختلاف بينهم عيب، والتست بيقيسها من الملف.
MIN_CARD_DP = 148.0
MAX_COLUMNS = 2
GUTTER_STEP = 6
GAP_STEP = 2
SPACE = [2, 4, 6, 8, 12, 16, 20, 24, 32, 40, 48]
ZOOM_MIN, ZOOM_MAX = 1.0, 1.6
FRAMES = [320.0, 360.0, 412.0, 480.0]


def rd(p):
    with open(p, encoding="utf-8") as f:
        return f.read()


def load_js(path, prefix):
    t = rd(path)
    i = t.index(prefix)
    body = t[i + len(prefix):].strip()
    if body.endswith(";"):
        body = body[:-1]
    return json.loads(body)


def space(step):
    return float(SPACE[max(0, min(len(SPACE) - 1, step))])


def plan(frame_w, count, zoom=ZOOM_MIN):
    z = ZOOM_MIN if zoom <= 0 else zoom
    gutter, gap = space(GUTTER_STEP), space(GAP_STEP)
    usable = max(0.0, (frame_w - 2 * gutter) / z)
    cols = 1
    while cols < MAX_COLUMNS and (usable - gap * cols) / (cols + 1) >= MIN_CARD_DP:
        cols += 1
    card = usable if (count <= 0 or cols <= 1) else (usable - gap * (cols - 1)) / cols
    rows = 0 if count <= 0 else (count + cols - 1) // cols
    return dict(columns=cols, card=card, rows=rows, gutter=gutter, gap=gap, zoom=z)


def quote(text, words=TITLE_WORDS, chars=TITLE_CHARS):
    """نفس TopicPage.quote: أول كلمات بحدّ حرف، والقطع على حدّ كلمة."""
    t = text.strip()
    parts = t.split(" ")
    take, ln = [], 0
    for part in parts:
        if len(take) >= words:
            break
        nxt = len(part) if not take else ln + 1 + len(part)
        if len(take) >= 2 and nxt > chars:
            break
        take.append(part)
        ln = nxt
    joined = " ".join(take)
    return joined + "…" if len(take) < len(parts) else joined


def clip(text, chars):
    """نفس TopicPage.clip: اقتباس مقصوص عند حدّ كلمة، والقاطع «…»."""
    t = text.strip()
    if len(t) <= chars:
        return t
    cut = t.rfind(" ", 0, min(chars, len(t) - 1) + 1)
    if cut <= 0:
        cut = min(chars, len(t) - 1)
    return t[:cut].rstrip() + "…"


def spread(items, k):
    if not items or k <= 0:
        return []
    if k >= len(items):
        return list(items)
    if k == 1:
        return [items[0]]
    out = []
    for i in range(k):
        at = round(i * (len(items) - 1) / (k - 1))
        v = items[at]
        if not out or out[-1] != v:
            out.append(v)
    return out


def book_titles(root):
    """أسماء كتب التفسير من Tafsir.kt — مصدر واحد، مفيش نسخة تانية هنا."""
    hits = [x for x in glob.glob(os.path.join(root, "**", "Tafsir.kt"), recursive=True) if "/build/" not in x]
    if not hits:
        raise FileNotFoundError("Tafsir.kt")
    t = rd(sorted(hits)[0])
    i = t.index("val titles = mapOf(")
    seg = t[i:t.index(")", i)]
    out = dict(re.findall(r'"([a-z_0-9]+)"\s+to\s+"([^"]+)"', seg))
    if not out:
        raise SystemExit("مفيش أسماء كتب في Tafsir.kt")
    return out


def build_page(surah, smap, books, titles):
    """نفس خوارزمية TopicPage.build في Kotlin — مرآة حرفية، والتست بيقارن الاتنين بالاسم."""
    ayahs = list(surah["v"])
    notes, out, seen = [], [], set()
    own_used = [0]

    def add(b):
        if b["title"] in seen:
            return False
        seen.add(b["title"])
        out.append(b)
        return True

    def first_source(sn, an):
        for bk in BOOKS:
            txt = books[bk].get("%d:%d" % (sn, an), "").strip()
            if txt:
                return bk, txt
        return None, None

    def ayah_branch(an):
        txt = ayahs[an - 1]
        bk, body = first_source(surah["n"], an)
        if bk is None:
            notes.append("الآية %d: %s" % (an, NO_SOURCE))
        return dict(kind="آية", title=quote(txt), title_ref="الآية %d" % an, frm=an, to=an,
                    ayah=an, text=txt, book=bk, span="%d:%d" % (surah["n"], an) if bk else None, tafsir=body)

    # ١) محاور مشحونة
    axes = []
    if smap:
        for block in smap.get("blocks") or []:
            for t in block.get("topics") or []:
                title = quote((t.get("title") or "").strip())
                if not title:
                    continue
                rng = t.get("range") or [1, 1]
                frm = max(1, min(len(ayahs), int(rng[0])))
                to = max(frm, min(len(ayahs), int(rng[1])))
                src = max(1, min(len(ayahs), int(t.get("src_ayah") or frm)))
                # 2026-12-13 (قرار main): تفسير المحور الأول بمصدره وموضعه، وبعده أول كتاب مشحون.
                # المحور المشحون معاه تفسيره هو — ورميه أرضًا كان بيخفي ٢٬٤٠٧ مقتطف مشحون.
                tf = t.get("tafsir") or {}
                if (tf.get("text") or "").strip() and (tf.get("book_ar") or "").strip():
                    bk, body, span = tf.get("book_ar"), tf.get("text").strip(), tf.get("span")
                    own_used[0] += 1
                    own_key = BOOK_ALIAS.get(tf.get("book") or "", tf.get("book") or "")
                    linked = own_key in titles
                else:
                    bk, body = first_source(smap["surah"], src)
                    span = "%d:%d" % (smap["surah"], src) if bk else None
                axes.append(dict(kind="محور", title=title, title_ref="محور السورة", frm=frm, to=to,
                                 ayah=src, text=ayahs[src - 1], book=bk, span=span, tafsir=body,
                                 own=bool((tf.get("text") or "").strip()),
                                 own_key=own_key, linked=linked))
    for b in axes:
        add(b)
    if len(out) > MAX_BRANCHES:
        keep = sorted(out, key=lambda b: (-(b["to"] - b["frm"]), b["frm"]))[:MAX_BRANCHES]
        out, seen = [], set()
        for b in sorted(keep, key=lambda b: b["frm"]):
            add(b)

    # ٢) تكملة من الآيات غير المغطاة
    if len(out) < MIN_BRANCHES:
        covered = set()
        for b in out:
            covered.update(range(b["frm"], b["to"] + 1))
        free = [n for n in range(1, len(ayahs) + 1) if n not in covered]
        for n in spread(free, min(len(free), MAX_BRANCHES - len(out))):
            add(ayah_branch(n))

    # ٣) محور واحد بيغطي السورة: الأفرع من الآيات
    if len(out) < MIN_BRANCHES:
        by_ayah = [ayah_branch(n) for n in spread(list(range(1, len(ayahs) + 1)), min(len(ayahs), MAX_BRANCHES))]
        if len(by_ayah) > len(out):
            out, seen = [], set()
            for b in by_ayah:
                add(b)

    # ٤) آيات أقل من الأرضية: تفسير تانٍ
    if len(out) < MIN_BRANCHES and ayahs:
        for bk in BOOKS:
            if len(out) >= MIN_BRANCHES:
                break
            if any(b["book"] == bk for b in out):
                continue
            body = books[bk].get("%d:1" % surah["n"], "").strip()
            if not body:
                continue
            add(dict(kind="مقارنة", title=titles.get(bk, bk), title_ref="الآية 1 · تفسير ثانٍ", frm=1, to=1,
                     ayah=1, text=ayahs[0], book=bk, span="%d:1" % surah["n"], tafsir=body))

    # ٥) آخر ملجأ
    if len(out) < MIN_BRANCHES:
        for n in range(1, len(ayahs) + 1):
            if len(out) >= MIN_BRANCHES:
                break
            add(ayah_branch(n))

    return dict(surah=surah["n"], name=surah["name"], ayahs=ayahs,
                branches=sorted(out, key=lambda b: (b["frm"], b["kind"])), notes=notes,
                own=sum(1 for b in out if b.get("own")))


BASELINE = os.path.join("tools", "TOPIC_PAGES_BASELINE.tsv")


def read_baseline(root):
    """أرقام المحتوى المشحون المعلنة: عدد السور ومجموع الآيات. أي تغيير في المحتوى لازم يعدّي من هنا."""
    p = os.path.join(root, BASELINE)
    if not os.path.isfile(p):
        return None
    out = {}
    for line in rd(p).splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        f = line.split("\t")
        if len(f) >= 2 and f[1].strip().isdigit():
            out[f[0].strip()] = int(f[1].strip())
    return out or None


def gate_topic_pages(root):
    """١١٤ صفحة مقاسة من المحتوى المشحون. (ok, رسالة) — ورسالة فيها كل الأرقام."""
    qp = os.path.join(root, "app/src/main/assets/quran.js")
    tp = os.path.join(root, "app/src/main/assets/vol/data/tafsir_muyassar.js")
    if not os.path.isfile(qp) or not os.path.isfile(tp):
        return None, "المصحف أو التفاسير مش في الشجرة — صفحة السورة مش مقاسة"
    try:
        quran = load_js(os.path.join(root, "app/src/main/assets/quran.js"), "DB.quran=")
        books = {b: load_js(os.path.join(root, "app/src/main/assets/vol/data/tafsir_%s.js" % b),
                            "DB.tafsir_%s=" % b) for b in BOOKS}
        titles = book_titles(root)
    except Exception as e:  # noqa: BLE001
        return False, "مصادر الصفحة مش مقروءة: %s: %s" % (type(e).__name__, e)

    base = read_baseline(root)
    if base is None:
        return None, "مفيش " + BASELINE + " — أرقام المحتوى مش معلنة، فالصفحة مش مقاسة"

    maps = {}
    for n in range(1, 115):
        p = os.path.join(root, "app/src/main/assets/surah_maps/surah_map_%03d.json" % n)
        if os.path.isfile(p):
            maps[n] = json.loads(rd(p))

    bad = []
    pages = 0
    ayah_total = 0
    branch_total = 0
    sourced_total = 0
    own_total = 0
    linked_total = 0
    max_title = 0
    max_preview = 0
    longest = ""
    plan_checks = 0
    for s in quran:
        n = int(s["n"])
        smap = maps.get(n)
        if smap is None:
            bad.append("سورة %d بلا خريطة مشحونة" % n)
            continue
        pg = build_page(s, smap, books, titles)
        pages += 1
        shipped = list(s["v"])
        if len(pg["ayahs"]) != int(s["total"]):
            bad.append("سورة %d: آيات %d مقابل %d" % (n, len(pg["ayahs"]), int(s["total"])))
        ayah_total += len(pg["ayahs"])
        if not (MIN_BRANCHES <= len(pg["branches"]) <= MAX_BRANCHES):
            bad.append("سورة %d: %d فرع (المطلوب ٤–٦)" % (n, len(pg["branches"])))
        if len({b["title"] for b in pg["branches"]}) != len(pg["branches"]):
            bad.append("سورة %d: عنوان مكرر" % n)
        shipped_titles = set()
        for block in smap.get("blocks") or []:
            for t in block.get("topics") or []:
                shipped_titles.add((t.get("title") or "").strip())
        own_total += pg.get("own", 0)
        linked_total += sum(1 for b in pg["branches"] if b.get("linked"))
        for b in pg["branches"]:
            branch_total += 1
            if b["text"] not in shipped:
                bad.append("سورة %d: نص آية مش من المصحف (%s)" % (n, b["ayah"]))
            if not (b["book"] and b["tafsir"] and b["tafsir"].strip()):
                bad.append("سورة %d: فرع «%s» بلا تفسير مشحون" % (n, b["title"]))
            else:
                sourced_total += 1
            if NO_SOURCE in (b["tafsir"] or ""):
                bad.append("سورة %d: علامة غياب جوّه نص مشحون" % n)
            if b["span"] and not re.match(r"^\d+:\d+(?:-\d+)?$", b["span"]):
                bad.append("سورة %d: موضع غلط %s" % (n, b["span"]))
            cut = b["title"][:-1] if b["title"].endswith("…") else b["title"]
            quoted = b["text"].startswith(cut)
            from_map = any(st.startswith(cut) for st in shipped_titles if st)
            from_book = b["kind"] == "مقارنة" and b["title"] == titles.get(b["book"])
            if not (quoted or from_map or from_book):
                bad.append("سورة %d: عنوان مخترع «%s»" % (n, b["title"]))
            pv = clip(b["tafsir"] or "", PREVIEW_TAFSIR_CHARS)
            if pv and not (b["tafsir"] or "").startswith(pv[:-1] if pv.endswith("…") else pv):
                bad.append("سورة %d: معاينة التفسير مش من أوّل النص" % n)
            max_preview = max(max_preview, len(pv))
            if len(b["title"]) > max_title:
                max_title, longest = len(b["title"]), b["title"]
        for fw in FRAMES:
            for z in (ZOOM_MIN, ZOOM_MAX):
                pl = plan(fw, len(pg["branches"]), z)
                plan_checks += 1
                if not (pl["card"] >= MIN_CARD_DP or pl["columns"] == 1):
                    bad.append("سورة %d: بطاقة %.0fdp عند %.0fdp/×%.1f تحت الأرضية" % (n, pl["card"], fw, z))
                if pl["columns"] * pl["card"] + (pl["columns"] - 1) * pl["gap"] > ((fw - 2 * pl["gutter"]) / z) + 0.01:
                    bad.append("سورة %d: الأعمدة أوسع من الإطار عند %.0fdp" % (n, fw))

    if pages != base.get("surahs"):
        bad.append("الصفحات %d مش %d (المعلن في %s)" % (pages, base.get("surahs", -1), BASELINE))
    if ayah_total != base.get("ayahs"):
        bad.append("مجموع الآيات %d مش %d (المعلن)" % (ayah_total, base.get("ayahs", -1)))
    if pages != len(quran):
        bad.append("صفحات %d من %d سورة في المصحف" % (pages, len(quran)))
    if sourced_total != branch_total:
        bad.append("أفرع بمصدر %d من %d" % (sourced_total, branch_total))

    head = ("صفحات=%d/%d · آيات=%d · أفرع=%d · بمصدر=%d · بمصدر_المحور=%d · محور_مرتبط=%d · أطول_عنوان=%d حرفًا «%s» · أطول_معاينة=%d · قياسات_تخطيط=%d"
            % (pages, base.get("surahs", 0), ayah_total, branch_total, sourced_total, own_total, linked_total,
               max_title, longest[:24], max_preview, plan_checks))
    if bad:
        return False, head + " || " + " · ".join(bad[:6]) + (" (+%d)" % (len(bad) - 6) if len(bad) > 6 else "")
    return True, head + " · صفر صفحة فاضية · صفر عنوان مخترع"


if __name__ == "__main__":
    root = sys.argv[1] if len(sys.argv) > 1 else "."
    ok, msg = gate_topic_pages(root)
    print(("PASS " if ok else "FAIL ") + msg)
    sys.exit(0 if ok else 1)
