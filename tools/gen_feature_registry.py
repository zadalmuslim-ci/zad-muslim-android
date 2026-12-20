#!/usr/bin/env python3
# © زاد المسلم · 2026
"""مولّد جرد الميزات.

`tools/feature_registry.tsv` **ملف مولَّد** — متعدّلوش بالإيد. البوابة G144 بتعيد التوليد
وبتقارن؛ لو الجرد مش مطابق للكود، البوابة بتحمرّ وبتقول شغّل الأمر ده.

المدخلات المكتوبة بالإيد ملفين صغيرين بس:
  · `tools/feature_probes.tsv`      — الحكم البشري: أي رمز بيثبت الميزة، وأي رمز بيثبت وصولها.
  · `tools/requested_features.tsv`  — اللي محمد طلبه والكود لسه مش عامله (ناقص / مأمور ومتأخر).

الاستخدام:
    python3 tools/gen_feature_registry.py            # يكتب الجرد
    python3 tools/gen_feature_registry.py --check    # يقارن بس، كود خروج 1 لو مش مطابق
    python3 tools/gen_feature_registry.py --print    # يطبع الأرقام
"""
import glob
import json
import os
import re
import sys

REGISTRY = "tools/feature_registry.tsv"
PROBES = "tools/feature_probes.tsv"
REQUESTED = "tools/requested_features.tsv"

HEADER = "\t".join(["# feature", "code", "evidence", "reach", "state", "note"])
LEGEND = [
    "# ملف مولَّد — متعدّلوش بالإيد. المصدر: tools/feature_probes.tsv + tools/requested_features.tsv",
    "# إعادة التوليد: python3 tools/gen_feature_registry.py",
    "# states: wired (دليل حيّ + مدخل حيّ) · partial (دليل حيّ + سبب) · queued (پاتش في الطابور)",
    "#         owed (أمر من المالك ومتأخر) · missing (مطلوب ولسه ما اتبنيش) · unavailable (مدخل كتالوج بلا كود)",
    "#         screen (شاشة مسجّلة في ScreenDef)",
]


def read_tsv(path):
    rows = []
    if not os.path.isfile(path):
        return rows
    for ln in open(path, encoding="utf-8"):
        ln = ln.rstrip("\n")
        if not ln.strip() or ln.startswith("#"):
            continue
        rows.append(ln.split("\t"))
    return rows


def _kt(root):
    return sorted(glob.glob(os.path.join(root, "app", "src", "main", "java", "**", "*.kt"),
                            recursive=True))


def _rel(root, p):
    return os.path.relpath(p, root).replace(os.sep, "/")


def screens_kt_files(root):
    """كل ملفات Screens.kt. أكتر من واحد = البوابة لازم تفشل، مش تقرا واحد وتسكت."""
    return sorted(p for p in _kt(root) if os.path.basename(p) == "Screens.kt")


def screen_defs(root):
    """كل شاشة مسجّلة في أي ملف kotlin — مش في Screens.kt لوحده.

    الشاشة بتتسجّل بتلات طرق، وكلها بتوصل للمستخدم:
      · `ScreenDef("id")` — أي ملف.
      · `SpecRegistry.of("id")` — شاشة مواصفة.
      · `UDSpec("id", …)` — شاشة بيانات مستخدم؛ `UserDataSpecs.defs()` بيبنيها `ScreenDef` حقيقي
        و`Screens.kt` بيحطها في `Registry.all()` (السطر اللي بيبدأ بـ`val hand = UserDataSpecs.defs()`).

    2026-12-20 (توصيل — عيب قياس مقيس): `UDSpec` مكانش في العدّ، فالـ٦٢ شاشة اللي بتتسجّل من
    `UserDataSpecs.defs()` كانت بتتحسب «صفر كود» وبتطلع `unavailable` في `feature_registry.tsv`
    (٦٣ صف، منهم `hifzSrs` اللي جسمه في `GEN_REAL_BODY`). الشاشات دي مسجّلة ومتستة وبتقرا
    `CryptoStore` — الرقم الغلط كان في المولّد، مش في الشجرة.
    """
    hits = {}
    for p in _kt(root):
        txt = open(p, encoding="utf-8").read()
        for i in re.findall(r'ScreenDef\("([A-Za-z0-9_]+)"', txt):
            hits.setdefault(i, (_rel(root, p), 'ScreenDef("%s"' % i))
        for i in re.findall(r'SpecRegistry\.of\(\s*"([A-Za-z0-9_]+)"', txt):
            hits.setdefault(i, (_rel(root, p), 'SpecRegistry.of("%s")' % i))
        for i in re.findall(r'UDSpec\(\s*"([A-Za-z0-9_]+)"', txt):
            hits.setdefault(i, (_rel(root, p), 'UDSpec("%s"' % i))
        # `GEN_REAL_BODY` في GenScreens.kt: معرّفات ليها جسم حقيقي بيترسم (زي `hifzSrs` → `HifzDueToday`)،
        # فالفلاتر بتمشيها ولو مالهاش لقطة. من غير السطر ده تفضل «unavailable» وهي شاشة شغّالة.
        m = re.search(r'GEN_REAL_BODY:\s*Set<String>\s*=\s*setOf\(([^)]*)\)', txt)
        if m:
            for i in re.findall(r'"([A-Za-z0-9_]+)"', m.group(1)):
                hits.setdefault(i, (_rel(root, p), 'GEN_REAL_BODY("%s")' % i))
    return hits


def snap_ids(root):
    """مفاتيح screens_snap اللي ليها سطور نص حقيقية."""
    ids = set()
    p = os.path.join(root, "app", "src", "main", "assets", "screens_snap.json")
    if os.path.isfile(p):
        try:
            for k, v in json.load(open(p, encoding="utf-8")).items():
                if isinstance(v, dict) and [x for x in (v.get("l") or []) if str(x).strip()]:
                    ids.add(k)
        except Exception:
            pass
    return ids


def route_ids(root):
    """مسارات LegacyRoutes."""
    ids = set()
    p = os.path.join(root, "app", "src", "main", "java", "com", "zadmuslim", "app2", "LegacyRoutes.kt")
    if os.path.isfile(p):
        ids |= set(re.findall(r'"([A-Za-z0-9_]+)"\s*to\s*"',
                              open(p, encoding="utf-8").read()))
    return ids


def catalogue_ids(root):
    """كل مدخل كتالوج: Gen713 + مسارات قديمة + محتوى في screens_snap + مواصفات."""
    ids = set()
    p = os.path.join(root, "app", "src", "main", "java", "com", "zadmuslim", "app2", "Gen713.kt")
    if os.path.isfile(p):
        ids |= set(re.findall(r'GenEntry\("([A-Za-z0-9_]+)"',
                              open(p, encoding="utf-8").read()))
    p = os.path.join(root, "app", "src", "main", "java", "com", "zadmuslim", "app2", "LegacyRoutes.kt")
    if os.path.isfile(p):
        ids |= route_ids(root)
    p = os.path.join(root, "app", "src", "main", "assets", "screens_snap.json")
    if os.path.isfile(p):
        ids |= snap_ids(root)
    return ids


MARKER = re.compile(r'//\s*@feature\s+(.+?)\s*$')


def marker_rows(root):
    """صفوف الميزات المكتوبة **في الكود نفسه** كتعليق `// @feature`.

    الشكل (ستة حقول مفصولة بـ`|`): code | feature | evidence | reach | state | note
    السبب: پاتش الميزة يلمس **ملفاته هو بس** — مفيش ملف جرد مشترك يتعارض عليه وكيلين.
    """
    rows = []
    for p in _kt(root):
        for ln in open(p, encoding="utf-8"):
            m = MARKER.search(ln)
            if not m:
                continue
            parts = [x.strip() for x in m.group(1).split("|")]
            if len(parts) < 6:
                raise ValueError("علامة @feature ناقصة (٦ حقول) في " + _rel(root, p) + ": " + ln.strip()[:70])
            code, feat, ev, reach, state, note = parts[:6]
            rows.append([feat, code, ev, reach, state, note])
    return rows


def build_rows(root):
    """يرجّع (rows, info). rows = قائمة صفوف جاهزة، info = أرقام التقرير."""
    probes = read_tsv(os.path.join(root, PROBES))
    requested = read_tsv(os.path.join(root, REQUESTED))
    sd = screen_defs(root)
    cat = catalogue_ids(root)

    marks = marker_rows(root)
    rows = [list(r) for r in probes] + [list(r) for r in marks]

    # الطلب المنجَز بيسقط لوحده: لو الميزة ليها بروب أو علامة بنفس الـcode، مش محتاجة صف طلب.
    done_codes = {r[1] for r in rows if len(r) > 1 and r[1] != "-"}

    for r in requested:
        if len(r) < 6:
            raise ValueError("صف ناقص في " + REQUESTED + " (٦ أعمدة): " + "\t".join(r)[:60])
        feat, code, state, owner, due, note = r[:6]
        if code in done_codes:
            continue
        bits = [note.strip()] if note.strip() else []
        if owner.strip():
            bits.append("مالِك: " + owner.strip())
        if due.strip():
            bits.append("ميعاد: " + due.strip())
        rows.append([feat, code, "-", "-", state, " · ".join(bits)])

    covered = ({r[1] for r in rows if r[1] != "-"} | set(sd))
    snaps, routes = snap_ids(root), route_ids(root)
    for cid in sorted(cat - covered):
        # مدخل كتالوج بيوصل للمستخدم بمسار قديم أو بمحتوى محفوظ = موصول، مش «بلا كود».
        # «unavailable» محجوز للمدخل اللي فعلًا مش معروض: صفر محتوى وصفر مسار وصفر شاشة.
        if cid in routes:
            ev = 'app/src/main/java/com/zadmuslim/app2/LegacyRoutes.kt::"%s" to "' % cid
            rows.append(["كتالوج: " + cid, cid, ev, ev, "wired", "مسار قديم شغّال في LegacyRoutes"])
        elif cid in snaps:
            ev = 'app/src/main/assets/screens_snap.json::"%s"' % cid
            rows.append(["كتالوج: " + cid, cid, ev, ev, "wired", "محتوى محفوظ في screens_snap"])
        else:
            rows.append([
                "كتالوج: " + cid, cid, "-", "-", "unavailable",
                "مسجّل في الكتالوج كـ`%s` · صفر محتوى · صفر مسار · صفر كود — "
                "**unavailable**: مش معروض للمستخدم، ويفضل في الكتالوج بسببه (فلتر عرض، مش حذف)" % cid,
            ])

    for sid in sorted(sd):
        f, lit = sd[sid]
        ev = "%s::%s" % (f, lit)
        rows.append(["شاشة: " + sid, sid, ev, ev, "screen", "مسجّلة في " + os.path.basename(f)])

    old = {r[1] for r in read_tsv(os.path.join(root, REGISTRY)) if len(r) > 1}
    info = {
        "screens_files": [_rel(root, p) for p in screens_kt_files(root)],
        "screens": len(sd),
        "catalogue": len(cat),
        "new_ids": sorted((cat | set(sd)) - old),
        "total": len(rows),
        "visible": sorted(set(sd) | snap_ids(root) | route_ids(root)),
    }
    return rows, info


def render(rows):
    return "\n".join([HEADER] + LEGEND + ["\t".join(r) for r in rows]) + "\n"


def main(argv):
    root = os.getcwd()
    rows, info = build_rows(root)
    text = render(rows)
    path = os.path.join(root, REGISTRY)
    if "--check" in argv:
        cur = open(path, encoding="utf-8").read() if os.path.isfile(path) else ""
        if cur == text:
            print("الجرد مطابق للكود · %d صف · جديد: %d" % (info["total"], len(info["new_ids"])))
            return 0
        cur_l = cur.split("\n")
        new_l = text.split("\n")
        for i in range(max(len(cur_l), len(new_l))):
            a = cur_l[i] if i < len(cur_l) else "<نهاية الملف>"
            b = new_l[i] if i < len(new_l) else "<نهاية الملف>"
            if a != b:
                print("أول اختلاف — سطر %d:" % (i + 1))
                print("  في الجرد : " + a[:140])
                print("  من الكود: " + b[:140])
                break
        print("الجرد مش مطابق للكود — شغّل: python3 tools/gen_feature_registry.py")
        return 1
    open(path, "w", encoding="utf-8").write(text)
    print("اتكتب %s · %d صف · شاشات=%d · كتالوج=%d · جديد=%d"
          % (REGISTRY, info["total"], info["screens"], info["catalogue"], len(info["new_ids"])))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
