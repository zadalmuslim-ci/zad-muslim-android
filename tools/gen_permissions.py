#!/usr/bin/env python3
"""يولّد tools/permissions.json من AppPermissions.kt — المصدر الواحد للصلاحيات.

ليه: كانت الصلاحيات متعرّفة في أربع أماكن (المانيفست · AppPermissions.kt · قائمة بوابة G1 ·
نص شاشة الصلاحيات)، ولما اتضافت صلاحية اتحدّث بعضها وبعضها لأ. البوابة G1 بقت تقرا ملف
مولّد من الكود، فمستحيل تختلف عن AppPermissions.kt: أي تعديل في الكود بيتكتب في الملف
بأمر واحد، والبوابة بتقارن المانيفست بالملف.

الاستخدام:
    python3 tools/gen_permissions.py            # يكتب tools/permissions.json
    python3 tools/gen_permissions.py --check    # يفشل لو الملف مش مطابق للكود (للـCI)
"""
import json
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
TREE = os.path.dirname(HERE)
KT = os.path.join(TREE, "app/src/main/java/com/zadmuslim/app2/AppPermissions.kt")
OUT = os.path.join(HERE, "permissions.json")

# صلاحيات ممنوعة على مستوى التطبيق كله، بسبب مكتوب. مش جزء من AppPermissions لأنه مش معلن.
BANNED = {
    "INTERNET": "التطبيق بلا شبكة — أي صلاحية شبكة تفشّل البوابة",
    "ACCESS_NETWORK": "التطبيق بلا شبكة",
    "ACCESS_WIFI": "التطبيق بلا شبكة",
    "NETWORK_STATE": "التطبيق بلا شبكة",
    "CHANGE_NETWORK": "التطبيق بلا شبكة",
    "WAKE_LOCK": "ممنوع: البطارية — الشغل كله على منبّهات الصلاة بس",
}


def parse(path):
    """يقرا `Decl(\"NAME\", \"عنوان\", \"سبب\")` من AppPermissions.kt بالترتيب."""
    if not os.path.isfile(path):
        return None, "AppPermissions.kt مش موجود: " + path
    src = open(path, encoding="utf-8").read()
    out = []
    # 2026-12-13 (عيب مقيس): الـregex القديم كان بيطلب نص واحد لكل وسيط، فـ`USE_EXACT_ALARM` — اللي
    # سببه مكتوب على سطرين بـ`+` — كان **بيختفي من الملف المولَّد بصمت** (6 صلاحيات في الشجرة ⇒ 5 في
    # الملف). قايمة المصدر الواحد اللي بتنقص صلاحية أسوأ من مفيش قايمة. دلوقتي بيتقرا أي عدد من
    # النصوص المتوصّلة بـ+.
    LIT = re.compile(r'\s*"((?:[^"\\]|\\.)*)"\s*(\+)?', re.S)

    def _lits(text, i):
        parts = []
        while True:
            m = LIT.match(text, i)
            if not m:
                return None, i
            parts.append(m.group(1))
            i = m.end()
            if m.group(2):
                continue
            return "".join(parts), i

    for m in re.finditer(r'Decl\(\s*"([A-Z_]+)"\s*,', src):
        name = m.group(1)
        title, i = _lits(src, m.end())
        if title is None:
            continue
        cm = re.compile(r'\s*,\s*').match(src, i)
        if not cm:
            continue
        reason, _ = _lits(src, cm.end())
        if reason is None:
            continue
        if name not in out:
            out.append(name)
    if not out:
        return None, "مفيش Decl(…) مقروء في AppPermissions.kt"
    return out, ""


def build():
    names, why = parse(KT)
    if names is None:
        return None, why
    body = {
        "_generated_by": "tools/gen_permissions.py من AppPermissions.kt — متعدّلش بإيدك",
        "_rule": "قائمة واحدة للصلاحيات المعلنة. كل صلاحية في المانيفست لازم تكون هنا، وكل صلاحية هنا لازم تكون في المانيفست. العدد بيتحسب من القايمة، مش مكتوب بالإيد.",
        "permissions": {"android.permission." + n: "معلنة في AppPermissions.kt" for n in names},
        "banned_substrings": BANNED,
    }
    return body, ""


def main(argv):
    body, why = build()
    if body is None:
        print("FAIL: " + why)
        return 1
    text = json.dumps(body, ensure_ascii=False, indent=2) + "\n"
    if "--check" in argv:
        cur = open(OUT, encoding="utf-8").read() if os.path.isfile(OUT) else ""
        if cur != text:
            print("FAIL: tools/permissions.json مش مطابق لـAppPermissions.kt — شغّل tools/gen_permissions.py")
            return 1
        print("OK: permissions.json مطابق لـAppPermissions.kt (%d صلاحية)" % len(body["permissions"]))
        return 0
    open(OUT, "w", encoding="utf-8").write(text)
    print("WROTE %s — %d صلاحية: %s" % (OUT, len(body["permissions"]),
                                        " · ".join(body["permissions"])))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
