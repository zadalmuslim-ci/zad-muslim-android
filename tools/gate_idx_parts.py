#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G137 — الفهرس مطابق للأجزاء: كل جزء في assets/vol/data/oi_lz لازم يكون عدد مدخلات الفهرس
مساويًا عدد مدخلات الجزء نفسه. الفهرس اللي بيشاور على قسم مش موجود = المستخدم بيدوس على باب
فيروح لمكان تاني.

القياس (مش تقدير): بنفكّ ضغط الجزء والملف اللي جنبه `*_idx.lzma`، وبنعدّ:
  * مدخلات الجزء  = طول مصفوفة `DB.oi["<key>"]`
  * مدخلات الفهرس = طول `secs` في `DB.oiIdx["<base>"][<n>-1]`
أي جزء الاتنين مش متساويين ⇒ مخالف بالاسم والفرق.
"""
import os, re, sys, json, lzma

GID = "G137"
NAME = "الفهرس مطابق للأجزاء"
DIR = "app/src/main/assets/vol/data/oi_lz"
MAX_SHOW = 12


def rd_text(path):
    with open(path, encoding="utf-8", errors="ignore") as f:
        return f.read()


def _load(path):
    """يفك ضغط جزء. 2026-12-12: كان بيرمي EOFError على ملف مقصوص (الكاناري المزروع بتاع G137
    بيزرع جزءًا مقطوعًا بالتصميم)، فالسيلفتست كله كان بيقع بـEOFError بدل ما البوابة تفشل.
    البوابة اللي بتقع مش بوابة: بترجع "" وهنا الحكم يبقى «مقصوص»، مش استثناء بيوقف ١١٧ بوابة.
    """
    try:
        with lzma.open(path, "rb") as f:
            return f.read().decode("utf-8", "replace")
    except Exception:
        return ""


def _balanced(txt, i):
    """نص المصفوفة/الكائن المتوازن اللي بيبدأ عند i (نص JS بعلامات تنصيص مزدوجة)."""
    if i < 0 or i >= len(txt) or txt[i] not in "[{":
        return None
    depth, k, in_str, esc = 0, i, False, False
    while k < len(txt):
        c = txt[k]
        if in_str:
            if esc:
                esc = False
            elif c == "\\":
                esc = True
            elif c == '"':
                in_str = False
        else:
            if c == '"':
                in_str = True
            elif c in "[{":
                depth += 1
            elif c in "]}":
                depth -= 1
                if depth == 0:
                    return txt[i:k + 1]
        k += 1
    return None


def _json_len(txt, var, key=None):
    """طول المصفوفة بعد `var` (أو طول secs لو key). بيرجّع None لو مش موجود."""
    i = txt.find(var)
    if i < 0:
        return None
    if key is None:
        j = txt.find("[", i + len(var))
        raw = _balanced(txt, j)
    else:
        m = re.search(r'"%s"\s*:\s*' % key, txt[i:])
        if not m:
            return None
        j = txt.find("[", i + m.end())
        raw = _balanced(txt, j)
    if raw is None:
        return None
    try:
        return len(json.loads(raw))
    except Exception:
        return None


def _idx_secs(idx_txt, base, num):
    """طول secs للجزء رقم num من DB.oiIdx[base] — بفكّ المصفوفة كلها JSON وبندور على id.

    المصدرين بصيغتين: ملف `*_idx.lzma` بيكتب `DB.oiIdx["base"]=`، و`oi_index.js` بيكتب `"base": [`."""
    i = idx_txt.find('DB.oiIdx["%s"]=' % base)
    off = len('DB.oiIdx["%s"]=' % base)
    if i < 0:
        i = idx_txt.find('"%s":' % base)
        off = len('"%s":' % base)
    if i < 0:
        return None
    j = idx_txt.find("[", i + off)
    raw = _balanced(idx_txt, j)
    if raw is None:
        return None
    try:
        arr = json.loads(raw)
    except Exception:
        return None
    for e in arr:
        if isinstance(e, dict) and e.get("id") == num and isinstance(e.get("secs"), list):
            return len(e["secs"])
    return None


CAPS_FILE = "tools/IDX_PARTS_BASELINE.tsv"


def _caps(root):
    """السقوف المتحركة: kind=count · name · value · note. الزيادة بواحد تفشل، والنقص مسموح."""
    p = os.path.join(root, CAPS_FILE)
    caps = {}
    if not os.path.isfile(p):
        return None
    for ln in rd_text(p).splitlines():
        if not ln.strip() or ln.startswith("#") or ln.startswith("kind\t"):
            continue
        c = ln.split("\t")
        if len(c) >= 3 and c[0].strip() == "count" and c[2].strip().isdigit():
            caps[c[1].strip()] = int(c[2].strip())
    return caps


def main(root="."):
    d = os.path.join(root, DIR)
    if not os.path.isdir(d):
        return None, "مجلد الأجزاء مش موجود — مش مقيس"
    parts = sorted(f[:-5] for f in os.listdir(d) if f.endswith(".lzma") and not f.endswith("_idx.lzma"))
    if not parts:
        return None, "مفيش أجزاء — مش مقيس"
    js_p = os.path.join(root, "app/src/main/assets/oi_index.js")
    js_idx = rd_text(js_p) if os.path.isfile(js_p) else None
    bad, checked, noidx, short = [], 0, [], []
    for p in parts:
        m = re.match(r"^(.*?)(\d{2})$", p) or re.match(r"^(.*?)(\d+)$", p)
        if not m:
            continue
        base, num = m.group(1), int(m.group(2))
        ip = os.path.join(d, base + "_idx.lzma")
        part_txt = _load(os.path.join(d, p + ".lzma"))
        if not part_txt:
            bad.append((p, 0, 0, 0))   # جزء مقصوص/مش مقروء = مدخل مش مقيس، والبواية تحمر
            continue
        key = base + str(num)
        n_part = _json_len(part_txt, 'DB.oi["%s"]=' % key)
        n_idx = None
        if os.path.isfile(ip):
            n_idx = _idx_secs(_load(ip), base, num)
        if n_idx is None and js_idx is not None:
            n_idx = _idx_secs(js_idx, base, num)   # الفهرس ممكن يكون في oi_index.js
        if n_part is None or n_idx is None:
            noidx.append(p)
            continue
        checked += 1
        # الحكم: كل تسمية في الفهرس لازم تشاور على قسم موجود. التطبيق بينطّ بالترتيب،
        # فالتسمية رقم i بتشاور على القسم i — أي i >= عدد الأقسام = قفزة على لا شيء.
        out = max(0, n_idx - n_part)
        if out:
            bad.append((p, n_part, n_idx, out))
        elif n_idx < n_part:
            short.append((p, n_part, n_idx, n_part - n_idx))
    caps = _caps(root)
    measured = {"out_of_range": sum(b[3] for b in bad), "untitled": sum(s2[3] for s2 in short),
                "noindex": len(noidx)}
    over = []
    if caps is None:
        over.append("سقوف %s مش موجودة — مفيش سقف = مفيش حكم" % CAPS_FILE)
    else:
        for k, v in measured.items():
            if k not in caps:
                over.append("سقف %s مش مسجّل" % k)
            elif v > caps[k]:
                over.append("%s زاد: %d > السقف %d" % (k, v, caps[k]))
    head = ("سقوف=%s · أجزاء=%d · مقيسة=%d · سليمة=%d · إشارات_خارج_المدى=%d في %d جزء · بلا_فهرس=%d"
            " · أقسام_بلا_تسمية=%d في %d جزء" % (
                "/".join("%s=%s" % (k, caps.get(k) if caps else "?") for k in ("out_of_range", "untitled", "noindex")),
                len(parts), checked, checked - len(bad) - len(short), sum(b[3] for b in bad), len(bad),
                len(noidx), sum(s2[3] for s2 in short), len(short)))
    if over:
        return False, head + " || " + " · ".join(over) + ((" || " + " · ".join("%s: %d مقابل %d (+%d)" % b for b in bad[:MAX_SHOW])) if bad else "")
    if bad:
        detail = " · ".join("%s: %d قسم مقابل %d تسمية (+%d خارج المدى)" % b for b in bad[:MAX_SHOW])
        return False, head + " || " + detail + (" · ...+%d" % (len(bad) - MAX_SHOW) if len(bad) > MAX_SHOW else "")
    return True, head


if __name__ == "__main__":
    ok, msg = main(sys.argv[1] if len(sys.argv) > 1 else ".")
    print("%s %s — %s" % (GID, NAME, msg))
    sys.exit(0 if ok else 1)
