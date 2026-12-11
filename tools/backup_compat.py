#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""backup_compat — توافق النسخ الاحتياطي v3→v2: الملف القديم بيتقرا، مش بيضيع.

القياس على مصدر الشجرة نفسه (Backup.kt · BackupState.kt · BackupMessages.kt · BackupIo.kt):

  C1 الملف القديم بيتقرا      : `read` مابيرفضش الإصدارات الأقدم، وبيعلّم `migrating`.
  C2 الأقسام الناقصة بتتكمّل   : `decodeLenient` بيغطي كل قسم في [BackupSchema.SECTIONS]
                                بفرع «مش موجود ⇒ الافتراضي».
  C3 الحفظ بلا تخمين           : عنصر الحفظ التالف بيرفض الملف كله (`decodeItem(...) ?: return null`).
  C4 التحقق قبل الترحيل        : البصمة وفحص المفاتيح الممنوعة بيحصلوا **قبل** فك ترميز الأقسام.
  C5 الأحدث لسه مرفوض          : إصدار أعلى من الحالي بيترفض برسالته.
  C6 الترحيل بيتبلّغ           : `Outcome.Ok` بيحمل `migratedFrom`.
  C7 المستخدم بيعرف            : رسالة ترحيل موجودة ومستخدمة في مسار الاستيراد.

usage:
  backup_compat.py <tree>
  backup_compat.py <tree> --only C4
  backup_compat.py <tree> --inject C4
"""
import os
import shutil
import sys
import tempfile

PKG = os.path.join("app", "src", "main", "java", "com", "zadmuslim", "app2")
SECTIONS = ("READING", "HIFZ", "KHATMA", "PRAYER", "SETTINGS", "NOTES", "READERS")


def rd(p):
    with open(p, encoding="utf-8", errors="replace") as f:
        return f.read()


def code_only(t):
    """الكود من غير تعليقات: البحث عن ترتيب الخطوات ما يتلخبطش بتعليق بيذكر الاسم."""
    import re
    t = re.sub(r"/\*.*?\*/", "", t, flags=re.S)
    return "\n".join(re.sub(r"//.*$", "", l) for l in t.splitlines())


def src(root, name):
    p = os.path.join(root, PKG, name)
    return code_only(rd(p)) if os.path.isfile(p) else None


def body_of(t, header):
    """جسم دالة/كلاس: من أول `{` بعد العنوان لمطابقة القوس."""
    i = t.find(header)
    if i < 0:
        return None
    j = t.find("{", i + len(header))
    if j < 0:
        return None
    d = 0
    for k in range(j, len(t)):
        if t[k] == "{":
            d += 1
        elif t[k] == "}":
            d -= 1
            if d == 0:
                return t[j:k + 1]
    return None


def c1(root):
    t = src(root, "Backup.kt")
    if t is None:
        return None, "Backup.kt مش موجود"
    if "if (version < VERSION) return reject(BackupMessages.oldVersion" in t:
        return False, "الإصدار الأقدم لسه بيترفض فورًا (بيانات المستخدم القديمة بتضيع)"
    if "val migrating = version < VERSION" not in t:
        return False, "مفيش علامة ترحيل (migrating) في read"
    return True, "الإصدار الأقدم بيتقرا بمسار ترحيل"


def c2(root):
    t = src(root, "BackupState.kt")
    if t is None:
        return None, "BackupState.kt مش موجود"
    b = body_of(t, "fun decodeLenient")
    if b is None:
        return False, "decodeLenient مش موجودة"
    missing = [s for s in SECTIONS if ("o.field(K_" + s + ")") not in b]
    if missing:
        return False, "أقسام بلا فرع افتراضي: " + " · ".join(missing)
    no_default = [s for s in SECTIONS
                  if ("o.field(K_" + s + ")" in b and "null, is BVal.Null ->" not in b.split("o.field(K_" + s + ")")[1][:80])]
    if no_default:
        return False, "قسم من غير «مش موجود ⇒ افتراضي»: " + " · ".join(no_default)
    return True, "كل الأقسام السبعة ليها فرع افتراضي"


def c3(root):
    t = src(root, "BackupState.kt")
    if t is None:
        return None, "BackupState.kt مش موجود"
    b = body_of(t, "fun decodeLenient")
    if b is None:
        return False, "decodeLenient مش موجودة"
    if "decodeItem(c) ?: return null" not in b:
        return False, "عنصر الحفظ التالف مش بيرفض الملف (فيه تخمين في بيانات الحفظ)"
    if "?.let { out.add(it) }" in b or "mapNotNull" in b:
        return False, "الحفظ بيعدّي العناصر التالفة بالصمت"
    return True, "عنصر حفظ تالف = الملف كله يترفض"


def c4(root):
    t = src(root, "Backup.kt")
    if t is None:
        return None, "Backup.kt مش موجود"
    b = body_of(t, "fun read")
    if b is None:
        return False, "read مش موجودة"
    sha = b.find("constantTimeEquals(actual")
    forb = b.find("FORBIDDEN.any")
    dec = b.find("BackupStateCodec.decode")
    dec2 = b.find("BackupStateCodec.decodeLenient")
    if sha < 0:
        return False, "فحص البصمة مش موجود في read"
    if forb < 0:
        return False, "فحص المفاتيح الممنوعة مش موجود في read"
    first_dec = min([x for x in (dec, dec2) if x >= 0] or [-1])
    if first_dec < 0:
        return False, "مفيش فك ترميز أقسام في read"
    if sha > first_dec:
        return False, "فك الترميز بيحصل قبل فحص البصمة"
    if forb > first_dec:
        return False, "فك الترميز بيحصل قبل فحص المفاتيح الممنوعة"
    return True, "البصمة والمفاتيح الممنوعة قبل أي ترحيل"


def c5(root):
    t = src(root, "Backup.kt")
    if t is None:
        return None, "Backup.kt مش موجود"
    if "if (version > VERSION) return reject(BackupMessages.newVersion" not in t:
        return False, "الإصدار الأحدث مش مرفوض — ملف من نسخة أحدث ممكن يتقرا ناقص"
    return True, "الإصدار الأحدث بيترفض برسالته"


def c6(root):
    t = src(root, "Backup.kt")
    if t is None:
        return None, "Backup.kt مش موجود"
    if "val migratedFrom: Int? = null" not in t:
        return False, "Outcome.Ok مش بيحمل migratedFrom"
    if "migratedFrom = if (migrating) version else null" not in t:
        return False, "read مش بيبلّغ رقم الإصدار اللي اترحّل منه"
    return True, "الترحيل بيتبلّغ في Outcome.Ok"


def c7(root):
    m = src(root, "BackupMessages.kt")
    io = src(root, "BackupIo.kt")
    if m is None or io is None:
        return None, "BackupMessages.kt أو BackupIo.kt مش موجود"
    if "fun migratedNote(" not in m:
        return False, "مفيش رسالة ترحيل للمستخدم"
    if "migratedNote(" not in io:
        return False, "رسالة الترحيل مش مستخدمة في مسار الاستيراد"
    return True, "المستخدم بيتبلّغ إن الملف قديم واللي مش فيه اتساب افتراضي"


CHECKS = (("C1", c1), ("C2", c2), ("C3", c3), ("C4", c4), ("C5", c5), ("C6", c6), ("C7", c7))


def run(root, only=None):
    fails = 0
    for cid, fn in CHECKS:
        if only and cid != only:
            continue
        ok, msg = fn(root)
        if ok is None:
            print("%s N/A %s" % (cid, msg))
            fails += 1
        else:
            print("%s %s %s" % (cid, "PASS" if ok else "FAIL", msg))
            if not ok:
                fails += 1
    return 0 if fails == 0 else 1


# ------------------------------------------------------------------ كاناري

def _edit(root, name, old, new, must=True):
    p = os.path.join(root, PKG, name)
    t = rd(p)
    if must and old not in t:
        raise SystemExit("الحقن مش لاقي النص في " + name)
    open(p, "w", encoding="utf-8").write(t.replace(old, new, 1))


def _m1(root):
    _edit(root, "Backup.kt", "val migrating = version < VERSION",
          "val migrating = false\n        if (version < VERSION) return reject(BackupMessages.oldVersion(version, VERSION))")


def _m2(root):
    _edit(root, "BackupState.kt",
          '''        val notes = when (val n = o.field(K_NOTES)) {
            null, is BVal.Null -> emptyMap()
            else -> strMap(n.asObj() ?: return null) ?: return null
        }''',
          '''        val notes = strMap(o.obj(K_NOTES) ?: return null) ?: return null''')


def _m3(root):
    _edit(root, "BackupState.kt", "out.add(decodeItem(c) ?: return null)",
          "decodeItem(c)?.let { out.add(it) }")


def _m4(root):
    _edit(root, "Backup.kt",
          "if (!constantTimeEquals(actual, shaMatch.groupValues[1])) return reject(BackupMessages.checksum())",
          "")


def _m5(root):
    _edit(root, "Backup.kt", "if (version > VERSION) return reject(BackupMessages.newVersion(version, VERSION))", "")


def _m6(root):
    _edit(root, "Backup.kt", "migratedFrom = if (migrating) version else null", "migratedFrom = null")


def _m7(root):
    _edit(root, "BackupIo.kt", "BackupMessages.migratedNote(from)", '""')


INJECT = {"C1": _m1, "C2": _m2, "C3": _m3, "C4": _m4, "C5": _m5, "C6": _m6, "C7": _m7}


def inject(root, cid):
    if cid not in INJECT:
        print("كاناري مش معروف: " + cid)
        return 2
    tmp = tempfile.mkdtemp(prefix="bak-")
    try:
        dst = os.path.join(tmp, "t")
        shutil.copytree(root, dst, ignore=shutil.ignore_patterns("build", ".git", "__pycache__"))
        try:
            INJECT[cid](dst)
        except (SystemExit, FileNotFoundError):
            # شجرة ناقصة: مفيش نص نزرعه. الفحص لازم يفشل عليها زي ما هي — وده اللي بنثبته.
            ok0, msg0 = dict(CHECKS)[cid](dst)
            hit0 = (ok0 is False)
            print("inject %s: اتمسك=%s · الشجرة ناقصة فمفيش نص للحقن · %s" % (cid, hit0, msg0[:110]))
            return 0 if hit0 else 1
        ok, msg = dict(CHECKS)[cid](dst)
        others = []
        for oid, ofn in CHECKS:
            if oid == cid:
                continue
            o = ofn(dst)[0]
            if o is False:
                others.append(oid)
        hit = (ok is False)
        print("inject %s: اتمسك=%s%s · %s" % (cid, hit, (" · أضرار: " + ",".join(others)) if others else "", msg[:120]))
        return 0 if hit else 1
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main(argv):
    if "--inject" in argv:
        return inject(argv[1], argv[argv.index("--inject") + 1])
    if len(argv) < 2:
        print(__doc__)
        return 2
    root = argv[1]
    only = argv[argv.index("--only") + 1] if "--only" in argv else None
    return run(root, only)


if __name__ == "__main__":
    sys.exit(main(sys.argv))
