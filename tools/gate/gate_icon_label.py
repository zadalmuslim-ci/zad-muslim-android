#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G225 — كل أيقونة جوه عنصر بيتداس ليها اسم.

**العيب اللي البوابة بتمنعه:** `Icon(..., contentDescription = null, ...)` جوه `Box` بيتداس وبلا
نص ظاهر = قارئ الشاشة بيقول «زر» وخلاف كده. محمد مش هيقدر يعرف الزر بيعمل إيه. اتقاس على الشجرة
(2026-12-13): ١٦ أيقونة بـnull، ١٥ منهم زينة أو جوه صف فيه عنوان، و**واحد** عيب حقيقي
(`PrayerTrackUi.kt` · `prayer_week_open` — سهم بلا اسم جوه زر). الإصلاح اتحط، والبوابة دي بتمنع رجوعه.

**القاعدة (وحدة، بالاسم):** أيقونة بـ`contentDescription = null` مسموحة **بس** لو:
  (أ) الحاوية بتاعتها فيها نص ظاهر (`Text(...)` بـarg أول غير فاضي، أو `stringResource(`)، أو
  (ب) الحاوية مش قابلة للضغط ومش عنصر تفاعلي (مفيش `.clickable/.zadClickable/.skinPress/...`
      في سلسلة الـModifier بتاعتها، ومش `IconButton`/`TextButton`...)
غير كده ⇒ FAIL بالسطر.

**ليه ده محلل مش regex:** التعليقات والنصوص الحرفية بتتشال الأول (`code_only`)، والحاوية بتتحدد
بالأقواس المتوازنة (مش بأول `)`)، والوسائط بتتقسم على المستوى الأعلى (مش بفاصلة عادية) — الدرس
المسجّل في `MEASUREMENTS.tsv`: بوابة بتقرا نص لازم تشيل الكومنتات وتقرا بنية.

الاستخدام:
  python3 tools/gate/gate_icon_label.py --tree .
  python3 tools/gate/gate_icon_label.py --tree . --selftest
"""
import argparse
import pathlib
import re
import shutil
import sys
import tempfile

SRC = "app/src/main/java/com/zadmuslim/app2"
# الصيغة بتقبل اللامبدا المتدلّية كمان: `.zadClickable { ... }` — مش بس `.zadClickable(...)`
PRESS = r"\.(?:clickable|zadClickable|skinPress|toggleable|selectable|combinedClickable)\s*[({]"
PRESS_RE = re.compile(PRESS)
MATERIAL_BUTTON = re.compile(r"\b(IconButton|TextButton|Button|FilledTonalButton|OutlinedButton|ElevatedButton|FloatingActionButton)\s*\(")
CONTAINERS = re.compile(r"\b(Box|Row|Column|LazyRow|LazyColumn|Surface|Card|Scaffold)\s*\(")


def read(p):
    return p.read_text(encoding="utf-8", errors="replace")


def code_only(text):
    """كود بلا تعليقات ولا نصوص حرفية — النص الحرفي بيتحوّل لعلامة، عشان «Icon(» جوه نص ما يتحسبش نداء."""
    t = re.sub(r"/\*.*?\*/", lambda m: "\n" * m.group(0).count("\n"), text, flags=re.S)
    t = "\n".join(re.sub(r"//.*$", "", l) for l in t.split("\n"))
    out = []
    i = 0
    while i < len(t):
        c = t[i]
        if c == '"':
            j = i + 1
            while j < len(t):
                if t[j] == "\\":
                    j += 2
                    continue
                if t[j] == '"':
                    break
                j += 1
            out.append('""' if j == i + 1 else '"\u00abtxt\u00bb"')
            i = j + 1
        else:
            out.append(c)
            i += 1
    return "".join(out)


def _close(text, i):
    """فهرس القوس المقفول اللي بيقفل القوس اللي في `i` (متوازن على (){}[])."""
    d = 0
    while i < len(text):
        if text[i] in "({[":
            d += 1
        elif text[i] in ")}]":
            d -= 1
            if d == 0:
                return i
        i += 1
    return len(text) - 1


def _args(call):
    """وسائط النداء على المستوى الأعلى (مش أي فاصلة جوه أقواس داخلية)."""
    inner = call[call.index("(") + 1:call.rindex(")")]
    out, depth, cur = [], 0, ""
    for c in inner:
        if c in "([{":
            depth += 1
        elif c in ")]}":
            depth -= 1
        if c == "," and depth == 0:
            out.append(cur)
            cur = ""
        else:
            cur += c
    out.append(cur)
    return [a.strip() for a in out]


def _icon_description(args):
    """وصف الأيقونة: `contentDescription = ...` أو الوسيط التاني (Compose: imageVector, contentDescription)."""
    for a in args:
        m = re.match(r"contentDescription\s*=\s*(.+)$", a, flags=re.S)
        if m:
            return m.group(1).strip()
    return args[1] if len(args) >= 2 else None


def _container(text, pos):
    """أقرب حاوية (Box/Row/Column/... أو زر مادي) بتلفّ الموضع — بنطاق الأقواس الكامل.

    النسخة الأولى كانت بتخمّن من الكلمة اللي قبل أول `{`، وكانت بتفشل لما الحاوية نفسها فيها
    lambda بيتداس جواها (`.zadClickable { }`) — فالعيب المزروع كان بيعدّي. الدرس: الحاوية بتتحدد
    بالنطاق اللي بيحتوي الموضع، مش بالنص اللي قبله.
    """
    best = None
    for m in CONTAINERS.finditer(text):
        if m.start() > pos:
            break
        open_paren = text.find("(", m.end() - 1)
        if open_paren < 0:
            continue
        end = _close(text, open_paren)
        # المحتوى بيبقى في لامبدا بعد الأقواس (`Box(...) { ... }`) — النطاق لازم يشملها
        k = end + 1
        while k < len(text) and text[k] in " \t\n\r":
            k += 1
        if k < len(text) and text[k] == "{":
            end = _close(text, k)
        if open_paren < pos <= end:
            best = text[m.start():end + 1]
    if best is not None:
        return best
    for m in MATERIAL_BUTTON.finditer(text):
        if m.start() > pos:
            break
        open_paren = text.find("(", m.end() - 1)
        if open_paren < 0:
            continue
        end = _close(text, open_paren)
        k = end + 1
        while k < len(text) and text[k] in " \t\n\r":
            k += 1
        if k < len(text) and text[k] == "{":
            end = _close(text, k)
        if open_paren < pos <= end:
            best = text[m.start():end + 1]
    if best is not None:
        return best
    b = text.rfind("{", 0, pos)
    return text[b:_close(text, b) + 1] if b >= 0 else ""


def _has_visible_text(block):
    for m in re.finditer(r"\bText\s*\(", block):
        end = _close(block, m.end() - 1)
        a = _args(block[m.start():end + 1])
        if a and a[0].strip() and a[0].strip() != '""':
            return True
    return "stringResource(" in block


def _is_pressable(block):
    return bool(PRESS_RE.search(block)) or bool(MATERIAL_BUTTON.search(block))


def check(tree):
    """[(file, line, reason)] — كل أيقونة بلا وصف جوه عنصر بيتداس وبلا نص ظاهر."""
    src = pathlib.Path(tree) / SRC
    if not src.is_dir():
        return None
    bad = []
    for f in sorted(src.glob("*.kt")):
        t = code_only(read(f))
        for m in re.finditer(r"\bIcon\s*\(", t):
            if re.search(r"class\s+$", t[max(0, m.start() - 12):m.start()]):
                continue
            end = _close(t, m.end() - 1)
            call = t[m.start():end + 1]
            if _icon_description(_args(call)) != "null":
                continue
            block = _container(t, m.start())
            if _has_visible_text(block) or not _is_pressable(block):
                continue
            bad.append((f.name, t.count("\n", 0, m.start()) + 1,
                        "أيقونة بلا contentDescription جوه عنصر بيتداس وبلا نص ظاهر"))
    return bad


def verdict(tree):
    bad = check(tree)
    if bad is None:
        return None, ["مجلد المصادر مش موجود: " + SRC]
    return (not bad), ["%s:%d %s" % b for b in bad]


def selftest():
    """كانارين: العيب المزروع لازم يحمر، والحالة الصح (أيقونة جوه صف بعنوان) لازم تعدّي."""
    tmp = pathlib.Path(tempfile.mkdtemp())
    try:
        src = tmp / SRC
        src.mkdir(parents=True)

        def write(name, body):
            (src / name).write_text("package pkg\n\n" + body, encoding="utf-8")

        # (١) عيب: أيقونة null جوه Box بيتداس بلا نص ⇒ FAIL
        write("Bad.kt",
              "fun Bad() {\n"
              "    Box(Modifier.size(48.dp).zadClickable { go() }) {\n"
              "        Icon(ZadVectors.of(VIcon.CHEVRON), null, Modifier.size(24.dp))\n"
              "    }\n"
              "}\n")
        ok1, bad1 = verdict(tmp)
        caught_bad = (ok1 is False) and any("Bad.kt" in b for b in bad1)

        # (٢) صح: أيقونة null جوه صف فيه عنوان ⇒ لازم تعدّي (البوابة اللي بتحمر على الصح بتتشال)
        (src / "Bad.kt").unlink()
        write("Good.kt",
              "fun Good() {\n"
              "    Row(Modifier.fillMaxWidth().zadClickable { go() }) {\n"
              "        Icon(ZadVectors.of(VIcon.BELL), null, Modifier.size(24.dp))\n"
              "        Text(\"الأذان\", style = s)\n"
              "    }\n"
              "}\n")
        ok2, bad2 = verdict(tmp)
        clean_ok = (ok2 is True) and not bad2

        # (٣) صح كمان: أيقونة زينة جوه حاوية مش بتتداس ⇒ لازم تعدّي
        write("Deco.kt",
              "fun Deco() {\n"
              "    Row(Modifier.fillMaxWidth()) {\n"
              "        Icon(ZadVectors.of(VIcon.INFO), null, Modifier.size(16.dp))\n"
              "    }\n"
              "}\n")
        ok3, bad3 = verdict(tmp)
        deco_ok = (ok3 is True) and not bad3

        # (٤) عيب تاني: IconButton بلا وصف (زر مادي بيتداس) ⇒ FAIL
        write("Btn.kt",
              "fun Btn() {\n"
              "    IconButton(onClick = { go() }) {\n"
              "        Icon(ZadVectors.of(VIcon.SEARCH), null, Modifier.size(24.dp))\n"
              "    }\n"
              "}\n")
        ok4, bad4 = verdict(tmp)
        caught_btn = (ok4 is False) and any("Btn.kt" in b for b in bad4)

        ok = caught_bad and clean_ok and deco_ok and caught_btn
        print("selftest: bad=%s row_with_title=%s decorative=%s icon_button=%s"
              % (caught_bad, clean_ok, deco_ok, caught_btn))
        print("verdict=" + ("PASS" if ok else "FAIL"))
        return 0 if ok else 1
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    tree = pathlib.Path(a.tree).resolve()
    ok, bad = verdict(tree)
    for b in bad[:12]:
        print("FAIL " + b)
    if ok is None:
        print("verdict=NA")
        return 2
    print("icons_checked=all · violations=%d" % len(bad))
    print("verdict=" + ("PASS" if ok else "FAIL"))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
