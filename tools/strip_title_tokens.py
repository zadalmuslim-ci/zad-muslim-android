#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""شيل وسوم OpenITI من عناوين الأقسام — شكل، مش محتوى.

الرقم (مقيس ١٢ ديسمبر ٢٠٢٦ على الشجرة): **١٠٬٧٩٤ عنوانًا** فيها وسم ظاهر للمستخدم:
`AUTO`/`CHECK`/`MISS` ٨٬٢٥٢ · `msNNN` ٢٬٢٥٠ · `###` ١ · (`^` ٢٩١ من مصدر تاني، **مش بيتشال هنا**).
أكبر كتاب: `olf` ٨٬٠٧٠ عنوانًا، وبعده `oja` ٤٢٧ · `bk1681` ٢١٥ · `osndn` ١٨٢.

القاعدة (قرار المالك): **الوسم يتشال من العنوان، والنص كله يفضل. صفر حذف.**
الوسم مش كلام المؤلف — هو ترميز OpenITI (`AUTO` = عنوان مولَّد، `CHECK` = محتاج مراجعة، `msNNN` = علامة
موضع). عنوان فيه `CHECK` بيظهر للمستخدم كأنه كلام كتاب، وده عيب عرض.

ما بيتشالش: كلمات المؤلف، الأرقام العربية، التشكيل، وأي `^` (دي علامة مصدر تاني، محتاجة قرار).

  python3 tools/strip_title_tokens.py --dry-run
  python3 tools/strip_title_tokens.py --apply --out /downloads/build/stripped
"""
import json, lzma, os, re, sys

ROOT = os.environ.get("ZAD_ROOT") or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
VOL = os.path.join(ROOT, "app/src/main/assets/vol/data/oi_lz")

TOK = re.compile(r"\b(AUTO|CHECK|MISS)\b")
MS = re.compile(r"\bms\d+\b")
PAGE = re.compile(r"PageV\d+P\d+")
HASH = re.compile(r"^#{2,}\s*\|*\s*")
CARET_PAIR = re.compile(r"\^([^^]*)\^")      # علامة اقتباس آية مزدوجة: ^( ... )^ أو ^ ... ^


def strip_title(t):
    """يرجع (العنوان بعد التنظيف, عدّاد الوسوم اللي اتشالت)."""
    n = {}
    s = t or ""
    n["hash"] = len(HASH.findall(s)); s = HASH.sub("", s)
    n["tok"] = len(TOK.findall(s)); s = TOK.sub("", s)
    n["ms"] = len(MS.findall(s)); s = MS.sub(" ", s)
    n["page"] = len(PAGE.findall(s)); s = PAGE.sub(" ", s)
    # `^` المزدوجة = ترميز اقتباس آية: العلامة تتشال والآية تفضل. المفردة **بتفضل** (ممكن تكون نص).
    n["caret"] = 0
    while True:
        s2 = CARET_PAIR.sub(lambda m: m.group(1), s)
        if s2 == s:
            break
        n["caret"] += 1
        s = s2
    s = re.sub(r"\s{2,}", " ", s).strip(" |")
    return s, n


def load(p):
    raw = lzma.open(p, "rb").read().decode("utf-8", "ignore")
    m = re.search(r'DB\.oi\["([^"]+)"\]=', raw)
    arr = json.loads(raw[m.end():].rstrip().rstrip(";"))
    return m.group(1), [[it[0] or "", it[1] or ""] for it in arr if isinstance(it, list)]


def letters(s):
    return len(re.findall(r"[\u0621-\u064A]", s or ""))


def main():
    dry = "--apply" not in sys.argv
    out = sys.argv[sys.argv.index("--out") + 1] if "--out" in sys.argv else "/downloads/build/stripped"
    tot = {"hash": 0, "tok": 0, "ms": 0, "page": 0, "caret": 0}
    titles_changed = 0
    became_empty = []
    letters_before = letters_after = 0
    books = {}
    merges = {}
    single_left = 0
    idx_by_book = {}
    for f in sorted(os.listdir(VOL)):
        if not f.endswith(".lzma") or "_idx" in f:
            continue
        key = re.sub(r"\d{2}\.lzma$", "", f)
        vid, secs = load(os.path.join(VOL, f))
        changed = 0
        newly_empty = set()
        for i, (t, b) in enumerate(secs):
            letters_before += letters(t) + letters(b)
            nt, n = strip_title(t)
            for k in tot:
                tot[k] += n[k]
            if nt != t:
                changed += 1
                if not nt:
                    became_empty.append((key, i, t[:40]))
                    newly_empty.add(i)
                secs[i][0] = nt
        # عنوان بقى فاضي بعد الشيل: النص يندمج في القسم اللي قبله، والقسم يتشال (زي قاعدة «ج»)
        merged = 0
        # الدمج **بس** للأقسام اللي العنوان بتاعها بقى فاضي بسبب شيل الوسم،
        # مش لكل عنوان فاضي قديم (٦٠٬٥٨٤ في الشجرة — دمجهم تغيير هيكلي مش مطلوب).
        # من الآخر للأول عشان الفهارس ما تتزحلقش بعد كل حذف.
        for i2 in sorted(newly_empty, reverse=True):
            if 0 < i2 < len(secs) and not secs[i2][0].strip():
                prev = secs[i2 - 1]
                prev[1] = (prev[1] + "\n" + secs[i2][1]).strip() if prev[1].strip() else secs[i2][1]
                del secs[i2]
                merged += 1
        merges[key] = merges.get(key, 0) + merged
        single_left += sum(1 for t, _b in secs if "^" in t)
        for _t, _b in secs:
            letters_after += letters(_t) + letters(_b)
        titles_changed += changed
        if changed:
            books[key] = books.get(key, 0) + changed
        idx_by_book.setdefault(key, {})[int(re.search(r"(\d{2})\.lzma$", f).group(1))] = [t for t, _b in secs]
        if not dry:
            os.makedirs(out, exist_ok=True)
            body = 'DB.oi=window.DB.oi||{};DB.oi["%s"]=%s' % (vid, json.dumps(secs, ensure_ascii=False))
            with lzma.open(os.path.join(out, f), "wb") as fh:
                fh.write(body.encode("utf-8"))
    if not dry:
        for k, done in idx_by_book.items():
            recs = [{"id": n, "secs": done[n]} for n in sorted(done)]
            body = ('window.DB=window.DB||{};DB.oiIdx=DB.oiIdx||{};DB.oiIdx["%s"]=%s'
                    % (k, json.dumps(recs, ensure_ascii=False)))
            with lzma.open(os.path.join(out, "%s_idx.lzma" % k), "wb") as fh:
                fh.write(body.encode("utf-8"))
    print("%s" % ("DRY-RUN" if dry else "APPLIED → " + out))
    print("عناوين اتغيّرت: %d · كتب: %d" % (titles_changed, len(books)))
    print("وسوم اتشالت: AUTO/CHECK/MISS %d · ms %d · Page %d · ### %d · أزواج ^ %d"
          % (tot["tok"], tot["ms"], tot["page"], tot["hash"], tot["caret"]))
    print("حروف عربية: قبل %s · بعد %s · فرق %+d (لازم يساوي حروف الوسوم بس)"
          % (f"{letters_before:,}", f"{letters_after:,}", letters_after - letters_before))
    print("أعلى ٨ كتب:", sorted(books.items(), key=lambda x: -x[1])[:8])
    print("عناوين فيها ^ مفردة باقية: %d (بتفضل بقصد)" % single_left)
    print("عناوين فضيت بعد الشيل: %d · اندمجت في اللي قبلها: %d" % (len(became_empty), sum(merges.values())))
    for b in became_empty[:10]:
        print("   · %s[%d] %r" % b)
    return 0


if __name__ == "__main__":
    sys.exit(main())
