#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يعيد تطبيق تعديلات جولة الإظهار (الـ139 + العلامة على الغلاف + مسار الحزمة في البوابتين)."""
import io
import sys

REPL = []


def rep(path, old, new, label):
    REPL.append((path, old, new, label))


# ---------- BookCover.kt ----------
rep('app/src/main/java/com/zadmuslim/app2/BookCover.kt',
    """ * [big] = الغلاف المكبّر (صفحة الكتاب). الغلاف اللي عرضه أصغر من [DesignTokens.COVER_COMPACT_MAX_DP]
 * بيدخل وضعًا مصغّرًا: أول كلمة من العنوان بحجم مقروء + لون العلم + الإطار، لأن النص الصغير على ٤٨dp بيبقى نقط.
 */
@Composable
fun BookCover(""",
    """ * [big] = الغلاف المكبّر (صفحة الكتاب). الغلاف اللي عرضه أصغر من [DesignTokens.COVER_COMPACT_MAX_DP]
 * بيدخل وضعًا مصغّرًا: أول كلمة من العنوان بحجم مقروء + لون العلم + الإطار، لأن النص الصغير على ٤٨dp بيبقى نقط.
 *
 * [packBadge] = سطر بيقول إن الكتاب بييجي مع حزمة المحتوى. الأمر (main 2026-12-12): الكتاب اللي ملفاته مش
 * في الـAPK ماينفعش يبان كتاب عادي ويفتح على رسالة — العلامة تبقى على الغلاف نفسه في القايمة.
 */
@Composable
fun BookCover(""", 'bookcover-kdoc')

rep('app/src/main/java/com/zadmuslim/app2/BookCover.kt',
    """    modifier: Modifier = Modifier,
    big: Boolean = false,
    tag: String? = null,
    onClick: (() -> Unit)? = null,
) {""",
    """    modifier: Modifier = Modifier,
    big: Boolean = false,
    tag: String? = null,
    packBadge: String? = null,
    onClick: (() -> Unit)? = null,
) {""", 'bookcover-param')

rep('app/src/main/java/com/zadmuslim/app2/BookCover.kt',
    """                ZadType(
                    text = years,
                    role = ZadIdentity.Role.CAPTION,
                    d = d,
                    color = colors.ink.copy(alpha = DesignTokens.COVER_YEAR_ALPHA),
                    maxLines = 1,
                )
            }
        }
    }
}""",
    """                ZadType(
                    text = years,
                    role = ZadIdentity.Role.CAPTION,
                    d = d,
                    color = colors.ink.copy(alpha = DesignTokens.COVER_YEAR_ALPHA),
                    maxLines = 1,
                )
            }
            // 2026-12-12 (أمر main): العلامة اللي بتقول إن الكتاب بييجي مع حزمة المحتوى، على الغلاف نفسه،
            // قبل أي ضغطة. من غيرها الكتاب بيبان عادي ويفتح على «مش متاح» — وده أسوأ من الإخفاء.
            if (packBadge != null) {
                Spacer(Modifier.height(dpx(DesignTokens.COVER_YEAR_LIFT_DP)))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(dpx(DesignTokens.COVER_CHIP_RADIUS_DP.toFloat())))
                        .background(colors.chip)
                        .padding(horizontal = dpx(ZadIdentity.space(2)), vertical = dpx(DesignTokens.COVER_CHIP_PAD_V_DP))
                        .then(if (tag == null) Modifier else Modifier.testTag("${tag}_pack")),
                ) {
                    ZadType(
                        text = packBadge,
                        role = ZadIdentity.Role.CAPTION,
                        d = d,
                        color = Color(DesignTokens.COVER_CHIP_INK),
                        maxLines = 2,
                    )
                }
            }
        }
    }
}""", 'bookcover-badge')

rep('app/src/main/java/com/zadmuslim/app2/BookCover.kt',
    """ * عشان العقد القديم (`<tag>_book_<i>` و`<tag>_need_<i>`) يفضل زي ما هو والتستات ما تتكسرش.
 */
@Composable
fun BookCoversGrid(
    books: List<OiBook>,
    art: Map<String, BookCoverArt.Art>,
    d: ZadIdentity.Direction,
    dark: Boolean,
    tagOf: (Int, OiBook) -> String,
    onOpen: (Int, OiBook) -> Unit,
) {""",
    """ * عشان العقد القديم (`<tag>_book_<i>` و`<tag>_need_<i>`) يفضل زي ما هو والتستات ما تتكسرش.
 *
 * [badgeOf] بيرجّع سطر العلامة اللي يتحط على الغلاف (مثال: «بييجي مع حزمة المحتوى»)، أو null لكتاب متنو في الـAPK.
 */
@Composable
fun BookCoversGrid(
    books: List<OiBook>,
    art: Map<String, BookCoverArt.Art>,
    d: ZadIdentity.Direction,
    dark: Boolean,
    tagOf: (Int, OiBook) -> String,
    badgeOf: (OiBook) -> String? = { null },
    onOpen: (Int, OiBook) -> Unit,
) {""", 'grid-signature')

rep('app/src/main/java/com/zadmuslim/app2/BookCover.kt',
    """                                tag = tagOf(i, b),
                                onClick = { onOpen(i, b) },""",
    """                                tag = tagOf(i, b),
                                packBadge = badgeOf(b),
                                onClick = { onOpen(i, b) },""", 'grid-badge')

# ---------- OiLib.kt ----------
rep('app/src/main/java/com/zadmuslim/app2/OiLib.kt',
    """import zadcore.DataJs
import zadcore.Json
""",
    """import zadcore.DataJs
import zadcore.Json

/** العلامة اللي بتظهر على غلاف الكتاب اللي ملفاته في حزمة المحتوى مش في الـAPK.
 *  أمر main 2026-12-12: الصف يبقى ظاهر، لكن العلامة تبقى على الغلاف نفسه في القايمة — مش رسالة بعد الضغط. */
private const val PACK_BADGE = "بييجي مع حزمة المحتوى"
""", 'oilib-const')

rep('app/src/main/java/com/zadmuslim/app2/OiLib.kt',
    """                    tagOf = { i, _ -> "${tag}_all_$i" },
                    onOpen = { _, b -> view = OiView.Book(b.cat, byCat[b.cat] ?: emptyList(), b, vols(b)) },""",
    """                    tagOf = { i, _ -> "${tag}_all_$i" },
                    badgeOf = { b -> if (Oi.needsPack(b)) PACK_BADGE else null },
                    onOpen = { _, b -> view = OiView.Book(b.cat, byCat[b.cat] ?: emptyList(), b, vols(b)) },""", 'oilib-all')

rep('app/src/main/java/com/zadmuslim/app2/OiLib.kt',
    """                    tagOf = { i, b -> if (Oi.needsPack(b)) "${tag}_need_$i" else "${tag}_book_$i" },
                    onOpen = { _, b ->""",
    """                    tagOf = { i, b -> if (Oi.needsPack(b)) "${tag}_need_$i" else "${tag}_book_$i" },
                    badgeOf = { b -> if (Oi.needsPack(b)) PACK_BADGE else null },
                    onOpen = { _, b ->""", 'oilib-cat')

# ---------- gate_work_paths.py ----------
rep('tools/gate_work_paths.py',
    """V7 = os.path.join("tools", "v7_names.tsv")
ORPH = os.path.join("tools", "ORPHANS.tsv")""",
    """V7 = os.path.join("tools", "v7_names.tsv")
ORPH = os.path.join("tools", "ORPHANS.tsv")
MAN = os.path.join("tools", "MANIFEST_ALL.tsv")


def _pack(root):
    \"\"\"أصول حزمة المحتوى (zad_corpus.pack) من المانيفست — مسار محتوى تالت زي الأصول والأرشيف.
    من غير المسار ده البوابة كانت بتحسب كل كتاب في الحزمة «بلا ملف» وتخفيه (درس 1e3b072).\"\"\"
    out = set()
    p = os.path.join(root, MAN)
    if not os.path.isfile(p):
        return out
    for line in open(p, encoding="utf-8"):
        if line.startswith("#"):
            continue
        c = line.rstrip("\\n").split("\\t")
        if len(c) == 3 and c[0] != "pack" and c[1].endswith(".lzma"):
            out.add(os.path.basename(c[1])[:-5])
    return out""", 'gwp-pack')

rep('tools/gate_work_paths.py',
    """    shipped = _shipped(root)
    assets = os.path.join(root, A)
    claimed, missing, direct = set(), [], []""",
    """    shipped = _shipped(root)
    pack = _pack(root)
    assets = os.path.join(root, A)
    claimed, missing, direct, inpack = set(), [], [], 0""", 'gwp-vars')

rep('tools/gate_work_paths.py',
    """        for v in _declared(b):
            claimed.add(v)
            if v not in shipped:
                missing.append("%s (%s مش في الشجرة)" % (k, v))""",
    """        for v in _declared(b):
            claimed.add(v)
            if v in shipped:
                continue
            if v[:-5] in pack:
                inpack += 1
                continue
            missing.append("%s (%s مش في الشجرة ولا في الحزمة)" % (k, v))""", 'gwp-loop')

rep('tools/gate_work_paths.py',
    """    return True, ("كتب=%d · مجلدات مشحونة=%d · معلنة=%d · صف مباشر=%d · orphan مسجّل=%d"
                  % (len(visible), len(shipped), len(claimed), len(direct), len(reg)))""",
    """    return True, ("كتب=%d · مجلدات مشحونة=%d · معلنة=%d · صف مباشر=%d · مجلدات من الحزمة=%d · orphan مسجّل=%d"
                  % (len(visible), len(shipped), len(claimed), len(direct), inpack, len(reg)))""", 'gwp-detail')

# ---------- gate_visible_books.py ----------
rep('tools/gate_visible_books.py',
    """EXEMPT = os.path.join("tools", "VISIBLE_BOOKS_EXEMPT.tsv")""",
    """EXEMPT = os.path.join("tools", "VISIBLE_BOOKS_EXEMPT.tsv")
MAN = os.path.join("tools", "MANIFEST_ALL.tsv")


def load_pack(root):
    \"\"\"أصول zad_corpus.pack من المانيفست — مسار محتوى تالت: الصف الظاهر مسموح إن ملفه في الحزمة
    مش في الـAPK، بشرط إن المسار مذكور بالبايت في المانيفست (يعني مقيس، مش موعود).\"\"\"
    out = set()
    p = os.path.join(root, MAN)
    if not os.path.isfile(p):
        return out
    for line in open(p, encoding="utf-8"):
        if line.startswith("#"):
            continue
        c = line.rstrip("\\n").split("\\t")
        if len(c) == 3 and c[0] != "pack" and c[1].endswith(".lzma"):
            out.add(os.path.basename(c[1])[:-5])
    return out""", 'gvb-pack')

rep('tools/gate_visible_books.py',
    """    lz = sorted(os.path.basename(p)[:-5] for p in glob.glob(os.path.join(root, LZ, "*.lzma")))
    exempt = load_exempt(root)""",
    """    lz = sorted(os.path.basename(p)[:-5] for p in glob.glob(os.path.join(root, LZ, "*.lzma")))
    pack = load_pack(root)
    exempt = load_exempt(root)""", 'gvb-vars')

rep('tools/gate_visible_books.py',
    """        elif not any(f.startswith(key) for f in lz):
            bad.append("%s (مفيش %s*.lzma)" % (key, key))""",
    """        elif not any(f.startswith(key) for f in lz) and not any(f.startswith(key) for f in pack):
            bad.append("%s (مفيش %s*.lzma في الشجرة ولا في الحزمة)" % (key, key))""", 'gvb-loop')

# ---------- OiBooksAssetTest.kt ----------
rep('app/src/test/java/com/zadmuslim/app2/OiBooksAssetTest.kt',
    """        // المقيس على الملف المشحون: ٢٨٥ صف · ١٥ صف alias · ٢٢٢ مخفي · ٦٦ ظاهر (بعد إسقاط الـalias والـhidden).
        assertEquals("catalogue rows in the file", 285, Regex("\\"key\\":").findAll(text).count())
        assertEquals("alias rows in the file", 15, Regex("\\"alias\\":").findAll(text).count())
        val lib = Oi.load(text)!!
        val visible = lib.books.size
        assertEquals("visible books after aliases collapse", 66, visible)""",
    """        // 2026-12-12 (جرد الإخفاء): الكتالوج اللي في الشجرة ٣٠٣ صف — الأرقام القديمة ٢٨٥/٦٦ كانت بتفشل أصلًا.
        // المقيس بأمر: ٣٠٣ صف · ١٥ صف alias · ٣٥ مخفي · ٢٦٨ ظاهر (بعد إسقاط الـalias والـhidden).
        // الظاهر ٢٦٨ = ١٢٩ متنهم في الـAPK + ١٣٩ متنهم في zad_corpus.pack (قرار main 2026-12-12: يظهروا
        // بعلامة «بييجي مع حزمة المحتوى» على الغلاف بدل ما يتخفوا). تفصيل المخفي كله في tools/HIDDEN.tsv.
        assertEquals("catalogue rows in the file", 303, Regex("\\"key\\":").findAll(text).count())
        assertEquals("alias rows in the file", 15, Regex("\\"alias\\":").findAll(text).count())
        val lib = Oi.load(text)!!
        val visible = lib.books.size
        assertEquals("visible books after aliases collapse", 268, visible)""", 'asset-test')


def main():
    bad = 0
    for path, old, new, label in REPL:
        s = io.open(path, encoding='utf-8').read()
        if s.count(old) != 1:
            print('FAIL %-16s %s — موجود %d مرة' % (label, path, s.count(old)))
            bad += 1
            continue
        io.open(path, 'w', encoding='utf-8').write(s.replace(old, new))
        print('ok   %s' % label)
    return 1 if bad else 0


if __name__ == '__main__':
    sys.exit(main())
