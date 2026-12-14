#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""جرد القراءات الصامتة: كل موضع بيقدر يرجّع فاضي/null/افتراضي — والمستدعي بيفرّق ولا لأ؟

**السبب (مقيس ٢٠٢٦-١٢-١٤):** `Hisn.chapters()` و`Wd117.entries()` رجّعوا `emptyList()` لما مجلد ما اتقراش،
والفراغ الصامت ده خبّى كوربس ناقص ١١٠١ مدخل وكلّف ليلة كاملة. نفس صنف الكتابة الصامتة، بس في اتجاه القراءة.

**القاعدة اللي الملف بيقيسها:** الموضع «صامت» لو:
  (أ) بيرجّع فاضي/null/افتراضي عند الفشل، **و**
  (ب) مفيش في نفس الدالة أي إشارة فشل: لا `ErrLog.log`، لا `WriteFaults`، لا حالة خطأ (`error =` ·
      `damaged =` · `failed =` · `lastError`)، **و**
  (ج) نوع الإرجاع مش بيفرّق (`List` مش `List?`، `Map` مش `Map?`، `String` مش `String?`).

الأنماط اللي بتتفحص: `?: emptyList()` · `?: emptyMap()` · `?: listOf()` · `?: ""` · `?: 0` ·
`getOrElse { … }` · `getOrDefault(…)` · `getOrNull()` · `.orNull` · `catch (…) { … }` اللي بترجّع
افتراضي بلا تسجيل · `takeIf { … }` اللي بيوقع على null.

الاستخدام:
  python3 tools/silent_reads.py <tree> [--json]
"""
import argparse
import json
import os
import re
import sys

MAIN = os.path.join("app", "src", "main", "java", "com", "zadmuslim", "app2")

PATTERNS = [
    ("empty-list", re.compile(r'\?\:\s*(?:emptyList|listOf)\s*\(\s*\)')),
    ("empty-map", re.compile(r'\?\:\s*(?:emptyMap|mapOf)\s*\(\s*\)')),
    ("empty-string", re.compile(r'\?\:\s*""')),
    ("zero", re.compile(r'\?\:\s*-?[01]L?\b')),
    ("get-or-else", re.compile(r'\.getOrElse\s*\{')),
    ("get-or-default", re.compile(r'\.getOrDefault\s*\(')),
    ("get-or-null", re.compile(r'\.getOrNull\s*\(\s*\)')),
    ("or-null", re.compile(r'\.orNull\b')),
    ("catch", re.compile(r'\bcatch\s*\([^)]*\)\s*\{')),
    ("take-if", re.compile(r'\.takeIf\s*\{')),
    # 2026-12-14: الصيغة اللي فوّتت `Hisn.chapters()` و`Wd117.entries()`: رجوع مبكر بقيمة فاضية
    # (`return emptyList()`) بدل `?: emptyList()`. الاتنين رجّعوا فاضي لما القراءة فشلت بلا سبب.
    ("return-empty", re.compile(r'\breturn\s+(?:emptyList|emptyMap|listOf|mapOf)\s*(?:<[^>]*>)?\s*\(\s*\)')),
    ("return-null", re.compile(r'\breturn\s+null\b')),
]
# إشارات إن الدالة بتقول إن فيه مشكلة (فالمستدعي يقدر يفرّق)
SIGNAL = re.compile(r"ErrLog\.log|WriteFaults\.|Faults\.|lastError|\berror\s*=|damaged\s*=|failed\s*=|throw\s+\w*Exception|require\(")


def strip_comments(text):
    """كومنتات بس — النصوص الحرفية بتفضل (الأنماط بتقيس كود، والنصوص بتتشال بالحرف العادي)."""
    out, i, n = [], 0, len(text)
    while i < n:
        c = text[i]
        if c == "/" and i + 1 < n and text[i + 1] == "/":
            j = text.find("\n", i); i = n if j < 0 else j
        elif c == "/" and i + 1 < n and text[i + 1] == "*":
            j = text.find("*/", i + 2)
            seg = text[i:n if j < 0 else j + 2]
            out.append("\n" * seg.count("\n")); i = n if j < 0 else j + 2
        elif c == '"':
            j = i + 1
            while j < n:
                if text[j] == "\\": j += 2; continue
                if text[j] == '"': break
                j += 1
            out.append('""'); i = j + 1
        else:
            out.append(c); i += 1
    return "".join(out)


def close_brace(t, i):
    d = 0
    while i < len(t):
        if t[i] == "{": d += 1
        elif t[i] == "}":
            d -= 1
            if d == 0: return i
        i += 1
    return len(t) - 1


def enclosing_fun(t, pos):
    """(الاسم، نوع الإرجاع، بداية الجسم، نهاية الجسم) للدالة اللي جوه [pos]، أو None."""
    best = None
    for m in re.finditer(r'\bfun\s+(?:<[^>]*>\s*)?(?:[\w.]+\.)?(\w+)\s*\(', t):
        if m.start() > pos:
            break
        # نهاية الأقواس
        i, d = m.end() - 1, 0
        while i < len(t):
            if t[i] == "(": d += 1
            elif t[i] == ")":
                d -= 1
                if d == 0: break
            i += 1
        b = t.find("{", i)
        if b < 0: continue
        e = close_brace(t, b)
        if b < pos < e:
            tail = t[i + 1:b]
            rm = re.match(r'\s*:\s*([\w<>?.,\s]+?)\s*(?:\{|=(?!=))', tail)
            ret = rm.group(1).strip() if rm else None
            best = (m.group(1), ret, b, e, m.start())
    return best


def nullable(ret):
    return bool(ret) and ("?" in ret or "Result" in ret or "Outcome" in ret)


def scan(tree):
    root = os.path.join(tree, MAIN)
    if not os.path.isdir(root):
        return None
    sites = []
    for name in sorted(os.listdir(root)):
        if not name.endswith(".kt"):
            continue
        raw = open(os.path.join(root, name), encoding="utf-8", errors="replace").read()
        t = strip_comments(raw)
        for kind, rx in PATTERNS:
            for m in rx.finditer(t):
                f = enclosing_fun(t, m.start())
                if not f:
                    continue
                fname, ret, b, e, _ = f
                body = t[b:e]
                has_signal = bool(SIGNAL.search(body))
                line = t.count("\n", 0, m.start()) + 1
                # «Unit» = شاشة/إجراء: `?: ""` جوه Text مش قراءة مبلوعة، دي قيمة عرض.
                # الجرد بيخص طبقة البيانات: دالة بترجّع List/Map/String/Int بلا إشارة فشل.
                data_layer = ret not in (None, "Unit") and not nullable(ret)
                silent = (not has_signal) and data_layer
                sites.append({
                    "file": name, "line": line, "kind": kind, "fun": fname,
                    "ret": ret or "Unit", "signal": has_signal, "silent": silent,
                    "snippet": " ".join(t[max(0, m.start() - 40):m.end() + 20].split())[:120],
                })
    return sites


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("tree", nargs="?", default=".")
    ap.add_argument("--json", action="store_true")
    a = ap.parse_args()
    sites = scan(a.tree)
    if sites is None:
        print("MISSING: " + os.path.join(a.tree, MAIN)); return 2
    silent = [s for s in sites if s["silent"]]
    tell = [s for s in sites if not s["silent"]]
    if a.json:
        print(json.dumps({"inspected": len(sites), "silent": len(silent),
                          "caller_can_tell": len(tell), "sites": sites}, ensure_ascii=False))
        return 0
    print("read_sites=%d · silent=%d · caller_can_tell=%d" % (len(sites), len(silent), len(tell)))
    print("-- صامتة (المستدعي مش قادر يفرّق):")
    for s in sorted(silent, key=lambda x: (x["file"], x["line"])):
        print("  %s:%d %s [%s] %s ⇒ %s" % (s["file"], s["line"], s["fun"], s["kind"], s["ret"], s["snippet"][:90]))
    print("-- المستدعي بيفرّق (إشارة أو نوع nullable):")
    for s in sorted(tell, key=lambda x: (x["file"], x["line"])):
        print("  %s:%d %s [%s]" % (s["file"], s["line"], s["fun"], s["kind"]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
