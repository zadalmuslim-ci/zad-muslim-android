/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * صفحة السورة — الشاشة اللي بتعرض [TopicPage.Page] لسورة واحدة، بلا صورة واحدة جوّاها.
 *
 * **ليه Compose مش صورة:** التكبير والبحث واللمس والسمات كلهم مستحيلين من صورة (قرار ٢٠٢٦-١٢-١٢).
 * كل سطر هنا نص حقيقي: بيتكبّر بيكبّر بسلاسة، وبيتقرا بقارئ الشاشة، وبيتلاقى بالبحث.
 *
 * **قواعد الشاشة (متقاسة في `TopicPageTapsTest`):**
 *  ١. كل `testTag` هنا إما **بيتلمس** أو **ديكور مسجّل** — عنصر جديد بلا تصنيف بيفشل التست.
 *  ٢. كل لمسة بتوصل لمكان حقيقي: عنوان الفرع وآيته → المصحف على الآية، سطر المصدر → كتاب التفسير نفسه.
 *  ٣. مفيش `maxLines` على أي نص محتوى: العنوان ما يتقصّش، والزحمة بتتحل بالأعمدة ([TopicPageLayout]).
 *  ٤. مكان ما مفيش مصدر، [TopicPage.NO_SOURCE] بالحرف — ممنوع سطر بديل.
 */
@Composable
fun TopicPageScreen(surah: Int) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    var page by remember(surah) { mutableStateOf<TopicPage.Page?>(null) }
    var loaded by remember(surah) { mutableStateOf(false) }
    var zoom by remember(surah) { mutableStateOf(TopicPageLayout.ZOOM_MIN) }

    // التفسير بيتقرا من الباك/الأصول — قراءة كتاب كامل على الخيط الرئيسي بتحبس الشاشة.
    LaunchedEffect(surah) {
        page = withContext(Dispatchers.Default) { TopicPageLoader.load(surah) }
        loaded = true
    }

    val pg = page
    if (!loaded) {
        LazyColumn(Modifier.fillMaxSize().testTag("topicpage_screen")) {
            item(key = "loading") {
                ZadType(
                    "بيتجهّز…",
                    ZadIdentity.Role.BODY,
                    d,
                    p.inkMuted,
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = dpx(ZadIdentity.space(6)), vertical = dpx(ZadIdentity.space(4)))
                        .testTag("topicpage_loading"),
                )
            }
        }
        return
    }
    if (pg == null || pg.empty) {
        // صفحة بصفر آيات أو صفر تفسير = عطل مش «قيد التنفيذ»: الشاشة بتقول السبب مش بتسكت.
        LazyColumn(Modifier.fillMaxSize().testTag("topicpage_screen_empty")) {
            item(key = "empty") {
                ZadType(
                    "مفيش صفحة للسورة " + ar(surah) + " في النسخة دي — المصحف أو التفسير مش مقروء.",
                    ZadIdentity.Role.BODY,
                    d,
                    p.inkMuted,
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = dpx(ZadIdentity.space(6)), vertical = dpx(ZadIdentity.space(4)))
                        .testTag("topicpage_empty"),
                )
            }
        }
        return
    }

    // الإطار الحقيقي: العرض بيتقاس من الشاشة، والتخطيط بيتحسب منه هو ومعامل التكبير.
    BoxWithConstraints(Modifier.fillMaxSize()) {
    CompositionLocalProvider(
        LocalDensity provides Density(LocalDensity.current.density, LocalDensity.current.fontScale * zoom),
    ) {
        LazyColumn(
            Modifier.fillMaxSize().testTag("topicpage_screen_ready"),
            contentPadding = PaddingValues(bottom = dockReserve()),
        ) {
            item(key = "title") {
                Column(Modifier.fillMaxWidth()) {
                    ZadLargeTitle(
                        pg.name,
                        d,
                        p,
                        tag = "topicpage_title",
                        sub = "${ar(pg.ayahCount)} آية · ${pg.revelation} · ${ar(pg.branches.size)} فرع",
                        subTag = "topicpage_meta",
                    )
                    ZoomRow(zoom, { zoom = TopicPageLayout.zoomBy(zoom, -1) }, { zoom = TopicPageLayout.zoomBy(zoom, 1) })
                }
            }

            // ——— الأفرع: عمود فقري رأسي، بطاقة يمينه وأخرى شماله، ووصلة عند رقم كل آية ———
            item(key = "branches") { BranchSpine(pg) }

            // 2026-12-13 (توصيل — الموجة ١): «مفكرة التدبّر» كانت بتتخزن ومحدش بيقراها.
            // صفحة السورة هي مكانها الطبيعي: تدبّراتك تظهر قبل الآيات، والضغط يفتح المفكرة.
            item(key = "tadabbur") {
                val n = UserDataDigest.count("tadabburLog")
                Column(Modifier.fillMaxWidth()) {
                    ZadGroupHeader("تدبّراتك — " + ar(n), d, p, tag = "topicpage_tadabbur_head")
                    if (n == 0) {
                        ZadType(
                            "مفيش تدبّر مسجّل بعد — سجّله من «مفكرة التدبّر».",
                            ZadIdentity.Role.CAPTION, d, p.inkMuted,
                            modifier = Modifier.padding(horizontal = dpx(ZadIdentity.space(6))).testTag("topicpage_tadabbur_empty"),
                        )
                    } else {
                        UserData.rows("tadabburLog").takeLast(3).forEach { r ->
                            ZadType(
                                "• " + r.title,
                                ZadIdentity.Role.BODY, d, p.primaryInk,
                                modifier = Modifier.padding(horizontal = dpx(ZadIdentity.space(6)), vertical = dpx(ZadIdentity.space(1))),
                                tag = "topicpage_tadabbur_row",
                            )
                        }
                    }
                }
            }

            // ——— آيات السورة كاملة من المصحف، بنصها بالبايت ———
            item(key = "ayahs_head") {
                ZadGroupHeader("آيات السورة — " + ar(pg.ayahCount), d, p, tag = "topicpage_ayahs_head")
            }
            items(pg.ayahs.size, key = { "a$it" }) { i ->
                val a = pg.ayahs[i]
                Column(
                    Modifier.fillMaxWidth()
                        .padding(horizontal = dpx(ZadIdentity.space(6)), vertical = dpx(ZadIdentity.space(1)))
                        .testTag("topicpage_ayah_${a.n}")
                        .testTag("topicPage_open").zadClickable {
                            Nav.go("mushaf", zadcore.Mushaf.pageOfAyah(Data.quran, Data.pages, pg.surah, a.n))
                        },
                ) {
                    ZadType(
                        "﴿" + ar(a.n) + "﴾",
                        ZadIdentity.Role.LABEL,
                        d,
                        p.primaryInk,
                        tag = "topicpage_ayah_num_${a.n}",
                    )
                    ZadType(
                        a.text,
                        ZadIdentity.Role.QURAN,
                        d,
                        p.ink,
                        modifier = Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(1))),
                    )
                }
            }

            // ——— المصادر: كل كتاب استُعمل في الصفحة، باسمه المشحون ———
            item(key = "sources") {
                Column(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(4)))) {
                    ZadGroupHeader("المصادر", d, p, tag = "topicpage_sources_head")
                    val books = pg.branches.mapNotNull { it.source?.work }.distinct()
                    if (books.isEmpty()) {
                        ZadType(
                            TopicPage.NO_SOURCE,
                            ZadIdentity.Role.BODY,
                            d,
                            p.inkMuted,
                            modifier = Modifier.fillMaxWidth()
                                .padding(horizontal = dpx(ZadIdentity.space(6)))
                                .testTag("topicpage_sources"),
                        )
                    } else {
                        books.forEachIndexed { i, w ->
                            ZadType(
                                "• " + w,
                                ZadIdentity.Role.BODY,
                                d,
                                p.inkMuted,
                                modifier = Modifier.fillMaxWidth()
                                    .padding(horizontal = dpx(ZadIdentity.space(6)), vertical = dpx(ZadIdentity.space(1)))
                                    .testTag("topicpage_sources_$i"),
                            )
                        }
                    }
                    pg.notes.forEachIndexed { i, n ->
                        ZadType(
                            n,
                            ZadIdentity.Role.CAPTION,
                            d,
                            p.inkMuted,
                            modifier = Modifier.fillMaxWidth()
                                .padding(horizontal = dpx(ZadIdentity.space(6)), vertical = dpx(ZadIdentity.space(1)))
                                .testTag("topicpage_note_$i"),
                        )
                    }
                }
            }
        }
    }
    }
}

/** صف التكبير: زرارين ورقم. الحدود من [TopicPageLayout]. */
@Composable
private fun ZoomRow(zoom: Float, out: () -> Unit, inMore: () -> Unit) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(6)), vertical = dpx(ZadIdentity.space(2))),
        horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(2))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ZadTextButton({ out() }, Modifier.testTag("topicpage_zoom_out")) { Text("أ−") }
        ZadType(
            TopicPageLayout.zoomLabel(zoom),
            ZadIdentity.Role.LABEL,
            d,
            p.inkMuted,
            tag = "topicpage_zoom_value",
        )
        ZadTextButton({ inMore() }, Modifier.testTag("topicpage_zoom_in")) { Text("أ+") }
    }
}

/**
 * العمود الفقري: بطاقة المحور فوق، وتحتها صف لكل فرع — البطاقة مرة على يمين المحور ومرة على شماله.
 *
 * الخط والوصلات بيتقاسوا بالبكسل من **موضع رقم الآية** نفسه ([androidx.compose.ui.layout.LayoutCoordinates.boundsInRoot])،
 * مش من حدود البطاقة: الوصلة بتنتهي عند مركز الرقم بالظبط، والخط بيقف عند آخر وصلة (مش بيكمّل في الفراغ).
 */
@Composable
private fun BranchSpine(pg: TopicPage.Page) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val sp = TopicPageLayout.spine(maxWidth.value)
        var origin by remember { mutableStateOf(Offset.Zero) }
        var axisBottom by remember { mutableFloatStateOf(0f) }
        val numY = remember { mutableStateMapOf<Int, Float>() }
        val cardLeft = remember { mutableStateMapOf<Int, Float>() }
        val cardW = remember { mutableStateMapOf<Int, Float>() }
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxWidth().onGloballyPositioned { origin = it.boundsInRoot().topLeft },
        ) {
            Column(Modifier.fillMaxWidth()) {
                AxisCard(
                    pg,
                    sp.gutterDp,
                    Modifier.onGloballyPositioned { axisBottom = it.boundsInRoot().bottom - origin.y },
                )
                pg.branches.forEachIndexed { i, b ->
                    SpineRow(
                        b = b,
                        index = i,
                        surah = pg.surah,
                        sp = sp,
                        rightSide = i % 2 == 0,
                        onCard = { l, w -> cardLeft[i] = l - origin.x; cardW[i] = w },
                        onNum = { y -> numY[i] = y - origin.y },
                    )
                }
            }
            Canvas(Modifier.matchParentSize()) {
                if (numY.isEmpty()) return@Canvas
                val cx = size.width / 2f
                val last = numY.values.max()
                if (last > axisBottom) {
                    drawLine(
                        color = p.primary.copy(alpha = 0.45f),
                        start = Offset(cx, axisBottom),
                        end = Offset(cx, last),
                        strokeWidth = dpx(DesignTokens.AXIS_STROKE_DP).toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                pg.branches.indices.forEach { i ->
                    val y = numY[i] ?: return@forEach
                    val l = cardLeft[i] ?: return@forEach
                    val w = cardW[i] ?: return@forEach
                    val edge = if (l + w / 2f > cx) l else l + w
                    val mid = (cx + edge) / 2f
                    val path = Path().apply {
                        moveTo(cx, y)
                        cubicTo(mid, y - dpx(DesignTokens.SPACE[2].toFloat()).toPx(), mid, y, edge, y)
                    }
                    drawPath(
                        path,
                        color = p.primary,
                        style = Stroke(width = dpx(DesignTokens.AXIS_STROKE_DP).toPx(), cap = StrokeCap.Round),
                    )
                    drawCircle(p.primary, radius = dpx(DesignTokens.AXIS_DOT_R_DP).toPx(), center = Offset(cx, y))
                }
            }
        }
    }
}

/** صف فرع واحد: البطاقة في مسارها، والعمود الفقري في النص، والمسار التاني فاضي. */
@Composable
private fun SpineRow(
    b: TopicPage.Branch,
    index: Int,
    surah: Int,
    sp: TopicPageLayout.Spine,
    rightSide: Boolean,
    onCard: (Float, Float) -> Unit,
    onNum: (Float) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = dpx(sp.gutterDp), vertical = dpx(sp.rowGapDp / 2f)),
        verticalAlignment = Alignment.Top,
    ) {
        if (rightSide) {
            BranchCard(b, index, surah, Modifier.width(dpx(sp.laneDp)), onCard, onNum)
            Spacer(Modifier.width(dpx(sp.railDp + 2 * sp.stubDp)))
            Spacer(Modifier.width(dpx(sp.laneDp)))
        } else {
            Spacer(Modifier.width(dpx(sp.laneDp)))
            Spacer(Modifier.width(dpx(sp.railDp + 2 * sp.stubDp)))
            BranchCard(b, index, surah, Modifier.width(dpx(sp.laneDp)), onCard, onNum)
        }
    }
}

/** محور السورة: عنوانه المشحون (لو موجود) ونطاق آياته — ده اللي الأفرع بتتفرّع منه. */
@Composable
private fun AxisCard(pg: TopicPage.Page, gutterDp: Float, modifier: Modifier = Modifier) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    ZadCard(
        d,
        p,
        modifier.fillMaxWidth().padding(horizontal = dpx(gutterDp)).testTag("topicpage_axis"),
    ) {
        ZadType("محور السورة", ZadIdentity.Role.LABEL, d, p.primaryInk, tag = "topicpage_axis_label")
        val spine = pg.spine
        if (spine != null) {
            ZadType(
                spine,
                ZadIdentity.Role.TITLE,
                d,
                p.primary,
                modifier = Modifier.fillMaxWidth().testTag("topicpage_spine"),
            )
        }
        ZadType(
            "سورة " + ar(pg.surah) + " · الآيات " + ar(1) + "–" + ar(pg.ayahCount),
            ZadIdentity.Role.CAPTION,
            d,
            p.inkMuted,
            modifier = Modifier.fillMaxWidth().testTag("topicpage_axis_sub"),
        )
    }
}

/**
 * بطاقة فرع واحدة: ﴿رقم الآية﴾، مرجع الفرع، الآية بنص المصحف **كاملة**، سطر المصدر، ومقتطف التفسير.
 * مفيش سطر عنوان مقتبس: العنوان المقتبس كان بيتقرا كأنه آية مقطوعة، والرقم أوضح وأصدق.
 * اللمس: البطاقة والآية → المصحف على الآية، سطر المصدر → كتاب التفسير.
 */
@Composable
private fun BranchCard(
    b: TopicPage.Branch,
    index: Int,
    surah: Int,
    modifier: Modifier,
    onCard: (Float, Float) -> Unit,
    onNum: (Float) -> Unit,
) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    ZadCard(
        d,
        p,
        modifier.testTag("topicpage_branch_$index").onGloballyPositioned { c ->
            val r = c.boundsInRoot()
            onCard(r.left, r.width)
        },
    ) {
        Column(
            Modifier.fillMaxWidth()
                .testTag("topicpage_branch_head_$index")
                .zadClickable {
                    Nav.go("mushaf", zadcore.Mushaf.pageOfAyah(Data.quran, Data.pages, surah, b.ayah.n))
                },
        ) {
            ZadType(
                "﴿" + ar(b.ayah.n) + "﴾",
                ZadIdentity.Role.LABEL,
                d,
                p.primaryInk,
                modifier = Modifier.onGloballyPositioned { c -> onNum(c.boundsInRoot().center.y) },
                tag = "topicpage_branch_num_$index",
            )
            ZadType(
                b.titleRef + " · " + ar(b.from) + "–" + ar(b.to),
                ZadIdentity.Role.CAPTION,
                d,
                p.inkMuted,
                modifier = Modifier.fillMaxWidth().testTag("topicpage_branch_ref_$index"),
            )
        }
        ZadType(
            "﴿" + b.ayah.text + "﴾",
            ZadIdentity.Role.QURAN,
            d,
            p.ink,
            modifier = Modifier.fillMaxWidth()
                .padding(top = dpx(ZadIdentity.space(2)))
                .testTag("topicpage_branch_ayah_$index")
                .zadClickable {
                    Nav.go("mushaf", zadcore.Mushaf.pageOfAyah(Data.quran, Data.pages, surah, b.ayah.n))
                },
        )
        val src = b.source
        if (src == null || b.tafsir.isNullOrBlank()) {
            // القاعدة ٤: غياب المصدر بيتقال، ما بيتغطّاش.
            ZadType(
                TopicPage.NO_SOURCE,
                ZadIdentity.Role.BODY,
                d,
                p.inkMuted,
                modifier = Modifier.fillMaxWidth()
                    .padding(top = dpx(ZadIdentity.space(2)))
                    .testTag("topicpage_branch_nosource_$index"),
            )
        } else {
            ZadType(
                src.label,
                ZadIdentity.Role.LABEL,
                d,
                p.primaryInk,
                modifier = Modifier.fillMaxWidth()
                    .padding(top = dpx(ZadIdentity.space(2)))
                    .testTag("topicpage_branch_src_$index")
                    .zadClickable { Nav.go(tafsirRoute(src.bookId), surah) },
            )
            ZadType(
                b.tafsirPreview,
                ZadIdentity.Role.BODY,
                d,
                p.inkMuted,
                modifier = Modifier.fillMaxWidth()
                    .padding(top = dpx(ZadIdentity.space(1)))
                    .testTag("topicpage_branch_tafsir_$index"),
            )
        }
    }
}

/** معرّف كتاب التفسير ← شاشته المسجّلة. مصدر واحد لكل الأسماء. */
fun tafsirRoute(bookId: String): String = when (bookId) {
    "muyassar" -> "tafsirMuyassar"
    "mokhtasar" -> "tafsirMokhtasar"
    "jalalayn" -> "tafsirJalalayn"
    "baghawi" -> "tafsirBaghawi"
    "sadi_qenc" -> "tafsirSadi"
    else -> "tafsirList"
}

/**
 * فهرس الـ١١٤ صفحة: صف لكل سورة، والدوسة بتفتح صفحتها. الأرقام من المصحف المشحون
 * ([Data.quran]) مش من جدول مكتوب بالإيد.
 */
@Composable
fun SurahPagesScreen() {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val surahs = Data.quran
    LazyColumn(
        Modifier.fillMaxSize().testTag("surahpages_screen"),
        contentPadding = PaddingValues(bottom = dockReserve()),
    ) {
        item(key = "head") {
            ZadLargeTitle(
                "صفحات السور",
                d,
                p,
                tag = "surahpages_title",
                sub = ar(surahs.size) + " سورة · آياتها وتفسيرها بمصدرها",
                subTag = "surahpages_meta",
            )
        }
        items(surahs.size, key = { "s$it" }) { i ->
            val s = surahs[i]
            Row(
                Modifier.fillMaxWidth()
                    .padding(horizontal = dpx(ZadIdentity.space(6)), vertical = dpx(ZadIdentity.space(2)))
                    .testTag("surahpages_row_${s.n}")
                    .testTag("surahPages_open").zadClickable { Nav.go("topicPage", s.n) },
                horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(2))),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ZadType(ar(s.n) + ".", ZadIdentity.Role.LABEL, d, p.primaryInk)
                Column(Modifier.weight(1f)) {
                    ZadType(s.name, ZadIdentity.Role.TITLE, d, p.ink, modifier = Modifier.fillMaxWidth())
                    ZadType(
                        ar(s.total) + " آية · " + s.type,
                        ZadIdentity.Role.CAPTION,
                        d,
                        p.inkMuted,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            ZadRule(d, p, insetStartDp = ZadIdentity.space(6))
        }
    }
}
