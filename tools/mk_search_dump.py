#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بيلقط **خرج البحث** (اللي المستخدم بيشوفه) على الكتب اللي فيها وسوم — عشان البوابة تقيس المخرَج مش المحتوى.

البوابة `tools/gate_markers.py` بقت بتقرا الملف اللي بيتولد هنا، مش ملفات الأصول. السبب إن البوابة القديمة
كانت PASS والوسوم ظاهرة على الشاشة: كانت بتعدّ `{{صل}}` في المحتوى، والمحتوى سليم بالتصميم (البيانات
مطابقة للمصدر بالحرف، والتفكيك بيحصل وقت العرض). العيب كان في مسار البحث اللي ما بيمرّش على `Markers`.

الوضعين:
  --mode raw       المقتطف زي ما كان بيرجع من مسار البحث قبل الإصلاح (نص أصلي بلا تفكيك)
  --mode resolved  المقتطف بعد `Markers.resolve` — اللي بيوصل للشاشة بعد الإصلاح

الاستخدام:
  python3 tools/mk_search_dump.py --root . --mode raw      --out /tmp/out_before.jsonl
  python3 tools/mk_search_dump.py --root . --mode resolved --out /tmp/out_after.jsonl
"""
import argparse, glob, json, lzma, os, re, sqlite3, subprocess, sys, datetime

MAP = {"صل": "صلى الله عليه وسلم", "بسملة": "بسم الله الرحمن الرحيم", "نثر": ""}
PROPHETS = set("""موسى عيسى إبراهيم نوح يوسف داود داوود سليمان هارون يحيى زكريا يعقوب إسحاق اسحاق
إسماعيل اسماعيل أيوب ايوب يونس لوط صالح هود شعيب آدم ادم إلياس الياس اليسع ذو الكفل إدريس ادريس""".split())
MARKER = re.compile(r"\{\{([^{}]{0,80})\}\}")
WORD = re.compile(r"[\u0621-\u064A]+")
TASH = re.compile(r"[\u064B-\u0652\u0670\u0640]")

def resolve(text):
    """نسخة حرفية من Markers.resolve في Markers.kt (بما فيها قاعدة الأنبياء والوسم المجهول اللي بيفضل زي ما هو)."""
    if "{{" not in text: return text
    def rep(m):
        key = m.group(1).strip()
        if key == "صل":
            last = None
            for w in WORD.findall(text[:m.start()]): last = w
            return "عليه السلام" if last in PROPHETS else MAP["صل"]
        return MAP.get(key, m.group(0))
    return MARKER.sub(rep, text)

def ft(s):
    s = TASH.sub("", s)
    return s.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا").replace("ى", "ي").replace("ة", "ه")

def toks(s):
    return [t for t in re.split(r"[^\w\u0621-\u064A]+", ft(s)) if len(t) > 2]

def sections(root):
    """أقسام الكتب اللي فيها وسوم، من ملفات الأصول المشحونة (DB.<key>=...)."""
    out = []

    def walk(node, book):
        if isinstance(node, dict):
            h = str(node.get("t") or node.get("title") or "")
            b = str(node.get("x") or node.get("text") or "")
            if "{{" in h + b:
                out.append({"id": book + ":" + str(len(out)), "book": book, "h": h, "t": b})
            return
        if isinstance(node, list):
            if (len(node) == 2 and isinstance(node[0], str) and isinstance(node[1], str)):
                h, b = node
                if "{{" in h + b:
                    out.append({"id": book + ":" + str(len(out)), "book": book, "h": h, "t": b})
                return
            for x in node:
                walk(x, book)

    for f in sorted(glob.glob(os.path.join(root, "app/src/main/assets/vol/data/*.js"))):
        if f.endswith("_idx.js"): continue
        raw = open(f, encoding="utf-8", errors="replace").read()
        if "{{" not in raw: continue
        m = re.match(r"\s*DB\.([A-Za-z0-9_]+)\s*=\s*(.*?);?\s*$", raw, re.S)
        body = m.group(2) if m else raw
        book = m.group(1) if m else os.path.basename(f)
        try:
            walk(json.loads(body), book)
        except Exception as e:
            print("skip %s: %s" % (os.path.basename(f), e), file=sys.stderr)
    return out

Q = ["إيه اللي حصل في قصة يوسف مع إخوته؟", "إزاي موسى كلم ربنا؟", "إيه اللي حصل لنوح مع قومه؟",
     "قصة داود وسليمان في الحكم", "إبراهيم لما كسر الأصنام", "عيسى اتولد إزاي من غير أب؟",
     "يونس في بطن الحوت", "أيوب وصبره على المرض", "زكريا وابنه يحيى", "لوط وقومه", "صالح والناقة",
     "هود وقوم عاد", "شعيب والميزان", "آدم والشجرة", "إدريس ومكانته", "شرح حديث إنما الأعمال بالنيات",
     "شرح حديث بني الإسلام على خمس", "حديث جبريل لما سأل عن الإسلام", "حديث من حسن إسلام المرء",
     "حديث لا يؤمن أحدكم حتى يحب لأخيه", "حديث الدين النصيحة", "حديث إن الله لا ينظر إلى صوركم",
     "حديث الطهور شطر الإيمان", "حديث من رأى منكم منكرا", "حديث اليد العليا خير من السفلى",
     "حديث ما نقصت صدقة من مال", "حديث الكبر بطر الحق", "حديث من كان يؤمن بالله واليوم الآخر",
     "حديث سبعة يظلهم الله", "حديث إن الله كتب الإحسان على كل شيء"]

def snippet(raw, terms, width=180):
    at = -1
    for m in re.finditer(r"\S+", raw):
        if any(t in ft(m.group(0)) for t in terms): at = m.start(); break
    L = len(raw)
    if L <= width: return raw
    if at < 0: return raw[:width]
    f = max(0, at - width // 3)
    while 0 < f < at and raw[f - 1] != " ": f += 1
    e = min(f + width, L)
    while at < e < L and raw[e] != " ": e += 1
    return ("…" if f > 0 else "") + raw[f:e] + ("…" if e < L else "")

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=".")
    ap.add_argument("--mode", choices=("raw", "resolved"), required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--k", type=int, default=5)
    a = ap.parse_args()
    secs = sections(a.root)
    if not secs:
        print("NO INPUT: no marker-bearing section found under %s" % a.root); return 2
    db = ":memory:"
    c = sqlite3.connect(db)
    c.execute("CREATE TABLE chunks(id INTEGER PRIMARY KEY, t TEXT, book TEXT)")
    c.execute("""CREATE VIRTUAL TABLE fts USING fts5(t, content='chunks', content_rowid='id',
                 tokenize="unicode61 remove_diacritics 2")""")
    c.executemany("INSERT INTO chunks(id,t,book) VALUES (?,?,?)",
                  [(i, ft(s["h"] + " " + s["t"]), s["book"]) for i, s in enumerate(secs)])
    c.execute("INSERT INTO fts(fts) VALUES('rebuild')"); c.commit()
    try:
        sha = subprocess.check_output(["git", "-C", a.root, "rev-parse", "HEAD"], text=True).strip()
    except Exception:
        sha = "unknown"
    n = 0
    with open(a.out, "w", encoding="utf8") as fh:
        fh.write(json.dumps({"provenance": {
            "tool": "tools/mk_search_dump.py + tools/gate_markers.py",
            "tree": sha, "engine": "python-port-of-CorpusSearchIndex",
            "mode": a.mode, "questions": len(Q), "k": a.k, "window": "180 chars",
            "sections": len(secs), "built_at": datetime.datetime.now().isoformat(timespec="seconds"),
        }}, ensure_ascii=False) + "\n")
        for q in Q:
            terms = toks(q)
            expr = " OR ".join('"%s"' % t for t in terms)
            try:
                ids = [r[0] for r in c.execute(
                    "SELECT rowid FROM fts WHERE fts MATCH ? ORDER BY bm25(fts) LIMIT ?", (expr, a.k))]
            except Exception:
                ids = []
            for rank, i in enumerate(ids, 1):
                s = secs[i]
                raw = (s["h"] + " " + s["t"]).strip()
                sn = snippet(raw, terms)
                fh.write(json.dumps({"q": q, "rank": rank, "book": s["book"], "section": s["id"],
                                     "snippet": sn if a.mode == "raw" else resolve(sn)},
                                    ensure_ascii=False) + "\n")
                n += 1
    occ = 0
    for line in open(a.out, encoding="utf8").readlines()[1:]:
        occ += json.loads(line)["snippet"].count("{{")
    print("%s: questions=%d hits=%d markers=%d" % (a.out, len(Q), n, occ))
    return 0

if __name__ == "__main__":
    sys.exit(main())
