#!/usr/bin/env python3
# © زاد المسلم · 2026
"""بوابة ترويسات الحقوق: أي أصل نصّي ترويسته فيها رخصة محفوظة أو غير تجارية ⇒ البناء يفشل.

السبب (٢١ ديسمبر ٢٠٢٦): `oir_hilal01.lzma` و`oir_tabacina01.lzma` (هنداوي · CC BY-NC-SA 4.0)
اتشالوا من الكتالوج بقرار `DEC-306`/`DEC-307`، **والملفات فضلت في الشجرة وبتتشحن في الـAPK**.
يعني القرار اتطبّق على الصفوف بس. البوابة دي بتمنع الرجوع.

الفحص: أول ٤٠٠ بايت من كل ملف نصّي (js · json · txt · md) ومن كل `.lzma` بعد فكّه.
الاستخدام:
  python3 tools/gate_rights_headers.py --tree .            # الفحص
  python3 tools/gate_rights_headers.py --tree . --canary    # كاناري: ملف مزروع لازم يفشل
"""
import argparse
import lzma
import os
import sys
import tempfile

# الترويسات الممنوعة — نصّية وبالحرف، مش تخمين.
BANNED = (
    # 2026-12-21: «راجع الرخصة قبل الشحن» كانت ملاحظة لنفسنا في ترويسة ٩ ملفات، مش بيان رخصة.
    # الملاحظة دي بتفضل معلّقة للأبد من غير ما حد يرجع لها — فبقت ممنوعة زي الرخصة المحفوظة.
    "راجع الرخصة",
    "CC BY-NC-SA",
    "CC-BY-NC-SA",
    "BY-NC-ND",
    "جميع الحقوق محفوظة",
    "هنداوي",
    "Hindawi",
)
TEXT_EXT = (".js", ".json", ".txt", ".md", ".tsv")
HEAD = 400
SKIP_DIRS = {".git", "build", "node_modules", ".gradle"}


def head_of(path):
    try:
        if path.endswith(".lzma"):
            with lzma.open(path, "rb") as f:
                return f.read(HEAD).decode("utf-8", "replace")
        with open(path, "rb") as f:
            return f.read(HEAD).decode("utf-8", "replace")
    except Exception:
        return ""


def scan(tree):
    hits = []
    for dp, dn, fn in os.walk(os.path.join(tree, "app/src/main/assets")):
        dn[:] = [d for d in dn if d not in SKIP_DIRS]
        for f in fn:
            if not (f.endswith(".lzma") or os.path.splitext(f)[1].lower() in TEXT_EXT):
                continue
            p = os.path.join(dp, f)
            h = head_of(p)
            # 2026-12-21 (قرار main): ملف مولّد عندنا مش طرف تالت. الشرط: الترويسة بتقول
            # «تطبيق زاد المسلم» **و** فيها سطر مصدر بيشاور على مولّد جوّه الشجرة (`tools/...`).
            # الاتنين لازم يكونوا موجودين — مجرد ذكر اسم التطبيق مش كفاية.
            if "تطبيق زاد المسلم" in h and "tools/" in h:
                continue
            for b in BANNED:
                if b in h:
                    hits.append((os.path.relpath(p, tree), b))
                    break
    return hits


def canary():
    """ملف مزروع بترويسة ممنوعة لازم البوابة تشوفه — لو عدّى، البوابة كذّابة."""
    with tempfile.TemporaryDirectory() as t:
        d = os.path.join(t, "app/src/main/assets")
        os.makedirs(d)
        with open(os.path.join(d, "planted.js"), "w", encoding="utf-8") as f:
            f.write("/* كتاب — طبعة هنداوي — رخصة CC BY-NC-SA 4.0. */\nDB.x=1;\n")
        hits = scan(t)
        if len(hits) == 1:
            print("CANARY OK — الملف المزروع اتلقط (%s · %s)" % hits[0])
            return 0
        print("CANARY FAIL — البوابة ما لقطتش الملف المزروع (hits=%d)" % len(hits))
        return 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--canary", action="store_true")
    a = ap.parse_args()
    if a.canary:
        return canary()
    hits = scan(a.tree)
    if hits:
        for p, b in hits:
            print("FAIL    %s  ←  «%s»" % (p, b))
        print("rights-headers: FAIL — %d ملف برخصة محفوظة أو غير تجارية" % len(hits))
        return 1
    print("rights-headers: PASS — صفر ملف برخصة محفوظة")
    return 0


if __name__ == "__main__":
    sys.exit(main())
