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

from gate_scanned import scanned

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
        return False, ("%d كتاب مخفي ونصّه مشحون في الحزمة ومن غير سبب مسجّل (من %d مخفي · بلا نص %d · بسبب %d) — %s · %s"
                       % (len(bad), len(hidden), without, len(excused), " · ".join(bad[:12]), scanned(len(hidden), 'books')))
    return True, ("كل مخفي إما بلا نص أو ليه سبب — مخفي=%d · بلا نص=%d · بسبب=%d · %s"
                  % (len(hidden), without, len(excused), scanned(len(hidden), 'books')))


def g185(root):
    rows, idx = _books(root), _index(root)
    if rows is None:
        return None, "غير مقيسة: %s مش موجود" % BOOKS
    if idx is None:
        return None, "غير مقيسة: %s مش موجود أو مش مقروء" % INDEX
    visible = [r for r in rows if not _hidden(r)]
    bad = [str(r.get("key")) for r in visible
           if str(r.get("key")) in idx and _secs(idx, str(r.get("key"))) == 0]
    if bad:
        return False, ("%d كتاب ظاهر مدخله في الفهرس بأقسام فاضية — بيفتح على فراغ (من %d معروض) — %s · %s"
                       % (len(bad), len(visible), " · ".join(bad[:12]), scanned(len(visible), 'books')))
    return True, "كل كتاب ظاهر مدخله فيه أقسام — معروض=%d · في الفهرس=%d · %s" % (
        len(visible), sum(1 for r in visible if str(r.get("key")) in idx), scanned(len(visible), 'books'))
