#!/usr/bin/env python3
# © زاد المسلم · 2026
"""AE2: أي تست بيقيس الرئيسية لازم يتخطى بوابة استيراد المصحف **قبل** إنشاء الـActivity.

**ليه بوابة (عيب حصل فعلًا 2026-12-13):** `NavDiagTest` كان بيفشل بـtimeout على `home_scroller`،
واتشخّص غلط إن «الرئيسية مش بترسم». الحقيقة: `MainActivity.kt:409` بيعرض `CorpusImportScreen`
لما `CorpusImport.needed && !skipped`، فالرئيسية مش موجودة أصلًا. والتخطي لازم يحصل **قبل** إنشاء
الـActivity، لأن الـrule بتفتح الـActivity قبل `@Before` — التخطي في `@Before` بيعتمد على recomposition.

القاعدة: ملف تست فيه `createAndroidComposeRule<MainActivity>` وبيقيس تاجات `home_` لازم فيه
`CorpusImport.skipped` أو `CorpusImport.needed` جوّه companion/`@BeforeClass`.

usage:
  python3 tools/gate/gate_import_gate_skip.py <tree>
  python3 tools/gate/gate_import_gate_skip.py --selftest
"""
import os
import re
import sys
import tempfile

NAME = "تستات الرئيسية بتتخطى بوابة الاستيراد قبل إنشاء الـActivity"
GATE_ID = "G237"
AUTO_REGISTER = False
TEST_DIR = "app/src/test"

CANARY = {"AE2": ("__files__", [
    ("app/src/test/java/pkg/PlantedHomeTest.kt",
     "package pkg\nimport com.zadmuslim.app2.MainActivity\nclass PlantedHomeTest {\n"
     "    val rule = createAndroidComposeRule<MainActivity>()\n"
     "    fun f() { rule.onNodeWithTag(\"home_quran\") }\n}\n"),
])}

SKIP_PAT = re.compile(r'CorpusImport\.(skipped|needed)')


def _files(root):
    for dirpath, _, files in os.walk(os.path.join(root, TEST_DIR)):
        for f in files:
            if f.endswith(".kt"):
                yield os.path.join(dirpath, f)


def run(root):
    checked = 0
    bad = []
    for p in _files(root):
        t = open(p, encoding="utf-8").read()
        if "createAndroidComposeRule<MainActivity>" not in t:
            continue
        if not re.search(r'"home_[a-z0-9_]*"|hasTestTag\("home_', t):
            continue
        checked += 1
        if not SKIP_PAT.search(t):
            bad.append(os.path.relpath(p, root))
    if checked == 0:
        return False, "صفر ملفات مقيسة — بوابة بلا مدخلات مش بوابة"
    if bad:
        return False, "%d ملف بيفتح الرئيسية · %d منهم بلا تخطي: %s" % (checked, len(bad), ", ".join(bad[:5]))
    return True, "%d ملف مقيس · كلهم بيتخطوا بوابة الاستيراد" % checked


def main():
    args = sys.argv[1:]
    if "--selftest" in args:
        tmp = tempfile.mkdtemp()
        root = os.path.join(tmp, "tree")
        for rel, body in CANARY["AE2"][1]:
            p = os.path.join(root, rel)
            os.makedirs(os.path.dirname(p), exist_ok=True)
            open(p, "w", encoding="utf-8").write(body)
        ok_planted, msg_planted = run(root)
        print(("PASS" if not ok_planted else "FAIL") + "  سالب · تست بلا تخطي ⇒ "
              + ("FAIL" if not ok_planted else "PASS") + " — " + msg_planted)
        p = os.path.join(root, CANARY["AE2"][1][0][0])
        open(p, "w", encoding="utf-8").write(
            "package pkg\nimport com.zadmuslim.app2.MainActivity\nclass PlantedHomeTest {\n"
            "    companion object { @org.junit.BeforeClass @JvmStatic fun s() { CorpusImport.skipped = true } }\n"
            "    val rule = createAndroidComposeRule<MainActivity>()\n"
            "    fun f() { rule.onNodeWithTag(\"home_quran\") }\n}\n")
        ok_clean, msg_clean = run(root)
        print(("PASS" if ok_clean else "FAIL") + "  موجب · تخطي في companion ⇒ "
              + ("PASS" if ok_clean else "FAIL") + " — " + msg_clean)
        sys.exit(0 if (not ok_planted and ok_clean) else 1)
    root = args[0] if args else "."
    ok, msg = run(root)
    print(("PASS " if ok else "FAIL ") + NAME + " — " + msg)
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
