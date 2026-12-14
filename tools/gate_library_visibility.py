# -*- coding: utf-8 -*-
"""G184 / G185 — كتاب مخفي ونصّه مشحون بلا سبب · كتاب ظاهر وفهرسه فاضي.

المقاس 2026-12-13 على الشجرة الحقيقية (`app/src/main/assets/oi_books.json` + `oi_index.js` + `tools/MANIFEST_ALL.tsv`):

  oi_books.json: ٣١١ صف · `hidden=true` في ١٦٧ · معروض ١٤٤ · `pending` ١٦.
  G184: ١٤٢ من الـ١٦٧ المخفيين نصّهم مشحون في الباك (مطابقة `<key>NN.lzma`) ومن غير حقل `reason`،
        و٢٥ ملهمش نص خالص.
  G185: ١٨ كتاب ظاهر ليه مدخل في `oi_index.js` بأقسام فاضية (صفر `secs`).

الحالة المقبولة:
  G184 — كل كتاب مخفي: إما نصّه مش مشحون، أو ليه `reason` مكتوب.
  G185 — كل كتاب ظاهر: إما مفيش مدخل فهرس أصلاً (بيتفتح من الباك)، أو مدخله فيه أقسام.
البوابتان مابيغيّروش أي عرض — بيقيسوا بس.
"""
import json
import os
import re

BOOKS = "app/src/main/assets/oi_books.json"
INDEX = "corpus/oi_index.js"
MANIFEST = "tools/MANIFEST_ALL.tsv"


def _books(root):
    p = os.path.join(root, BOOKS)
    if not os.path.isfile(p):
        return None
    with open(p, encoding="utf-8") as f:
        d = json.load(f)
    rows = d.get("books") if isinstance(d, dict) else d
    return rows if isinstance(rows, list) else None


def _index(root):
    p = os.path.join(root, INDEX)
    if not os.path.isfile(p):
        return None
    txt = open(p, encoding="utf-8", errors="replace").read()
    i = txt.find("DB.oiIdx=")
    if i < 0:
        return None
    try:
        return json.loads(txt[i + len("DB.oiIdx="):].rstrip().rstrip(";"))
    except ValueError:
        return None


def _manifest(root):
    p = os.path.join(root, MANIFEST)
    if not os.path.isfile(p):
        return None
    names = set()
    with open(p, encoding="utf-8", errors="replace") as f:
        for line in f:
            if line.startswith("#") or not line.strip():
                continue
            parts = line.rstrip("\n").split("\t")
            if len(parts) >= 2:
                names.add(parts[1].rsplit("/", 1)[-1])
    return names


def _hidden(r):
    return r.get("hidden") is True or str(r.get("hidden")) == "true"


def _secs(idx, key):
    ent = idx.get(key)
    n = 0
    if isinstance(ent, list):
        for vol in ent:
            if isinstance(vol, dict):
                n += len([s for s in vol.get("secs", []) if str(s).strip()])
    return n


def g184(root):
    rows, names = _books(root), _manifest(root)
    if rows is None:
        return None, "غير مقيسة: %s مش موجود" % BOOKS
    if not names:
        return None, "غير مقيسة: %s مش موجود أو فاضي" % MANIFEST
    hidden = [r for r in rows if _hidden(r)]
    bad, excused, without = [], [], 0
    for r in hidden:
        key = str(r.get("key") or "")
        if not (key and any(re.fullmatch(re.escape(key) + r"\d+\.lzma", n) for n in names)):
            without += 1
            continue
        if str(r.get("reason") or "").strip():
            excused.append(key)
        else:
            bad.append(key)
    if bad:
        return False, ("%d كتاب مخفي ونصّه مشحون في الحزمة ومن غير سبب مسجّل (من %d مخفي · بلا نص %d · بسبب %d) — %s"
                       % (len(bad), len(hidden), without, len(excused), " · ".join(bad[:12])))
    return True, ("كل مخفي إما بلا نص أو ليه سبب — مخفي=%d · بلا نص=%d · بسبب=%d"
                  % (len(hidden), without, len(excused)))


def _shipped_secs(root, key):
    """عدد الأقسام في فهرس الكتاب المشحون `<key>_idx.lzma` — اللي التطبيق بيقراه الأول.

    2026-12-14 (مقاس): `Books.kt:322` بيقول إن `Oi.volumes` بيقرا قايمة الأجزاء من
    `data/oi_lz/<key>_idx.lzma` الأول ويرجع لـ`corpus/oi_index.js` لو الملف مش موجود.
    و`oi_index.js` نفسه اتشال من الـAPK (`Books.kt:320`). فالبوابة كانت بتقيس طبقة التطبيق
    مابيقراهاش، وبتقول «بيفتح على فراغ» عن كتب فهرسها المشحون فيه آلاف الأقسام.
    """
    import lzma as _lz
    for d in ("app/src/main/assets/vol/data/oi_lz", "app/src/main/assets/data/oi_lz"):
        p = os.path.join(root, d, "%s_idx.lzma" % key)
        if not os.path.isfile(p):
            continue
        try:
            raw = _lz.decompress(open(p, "rb").read()).decode("utf-8", "replace")
        except Exception:
            return None
        m = re.search(r'DB\.oiIdx\[[^\]]*\]\s*=\s*(\[.*\]);?\s*$', raw.strip(), re.S)
        if not m:
            return None
        try:
            vols = json.loads(m.group(1))
        except Exception:
            return None
        return sum(len([x for x in v.get("secs", []) if x]) for v in vols if isinstance(v, dict))
    return None


def g185(root):
    rows, idx = _books(root), _index(root)
    if rows is None:
        return None, "غير مقيسة: %s مش موجود" % BOOKS
    if idx is None:
        return None, "غير مقيسة: %s مش موجود أو مش مقروء" % INDEX
    visible = [r for r in rows if not _hidden(r)]
    bad, shipped_ok = [], 0
    for r in visible:
        key = str(r.get("key"))
        n = _shipped_secs(root, key)          # اللي التطبيق بيقراه
        if n is None:                          # مفيش فهرس مشحون ⇒ التطبيق بيرجع لـoi_index.js
            n = _secs(idx, key) if key in idx else None
        if n is None:
            continue                           # بيتفتح من الباك — مش مدخل فهرس
        if n == 0:
            bad.append(key)
        else:
            shipped_ok += 1
    if bad:
        return False, ("%d كتاب ظاهر مدخله في الفهرس بأقسام فاضية — بيفتح على فراغ (من %d معروض) — %s"
                       % (len(bad), len(visible), " · ".join(bad[:12])))
    return True, ("كل كتاب ظاهر مدخله فيه أقسام — معروض=%d · بأقسام=%d · في الفهرس=%d"
                  % (len(visible), shipped_ok, sum(1 for r in visible if str(r.get("key")) in idx)))
