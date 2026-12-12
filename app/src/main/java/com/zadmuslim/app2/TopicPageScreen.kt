/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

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
        LazyColumn(Modifier.fillMaxSize().testTag("topicpage_screen")) {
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
    val plan = TopicPageLayout.plan(maxWidth.value, pg.branches.size, zoom)
    CompositionLocalProvider(
        LocalDensity provides Density(LocalDensity.current.density, LocalDensity.current.fontScale * zoom),
    ) {
        LazyColumn(
            Modifier.fillMaxSize().testTag("topicpage_screen"),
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
                    val spine = pg.spine
                    if (spine != null) {
                        ZadType(
                            spine,
                            ZadIdentity.Role.TITLE,
                            d,
                            p.primary,
                            modifier = Modifier.fillMaxWidth()
                                .padding(horizontal = dpx(ZadIdentity.space(6)))
                                .testTag("topicpage_spine"),
                        )
                    }
                    ZoomRow(zoom, { zoom = TopicPageLayout.zoomBy(zoom, -1) }, { zoom = TopicPageLayout.zoomBy(zoom, 1) })
                }
            }

            // ——— الأفرع: ٤–٦، شبكة بعمود أو عمودين حسب العرض والتكبير ———
            val rows = pg.branches.chunked(plan.columns)
            items(rows.size, key = { "row$it" }) { ri ->
                Row(
                    Modifier.fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .padding(
                            horizontal = dpx(plan.gutterDp),
                            vertical = dpx(plan.gapDp / 2f),
                        ),
                    horizontalArrangement = Arrangement.spacedBy(dpx(plan.gapDp)),
                ) {
                    rows[ri].forEachIndexed { ci, b ->
                        val gi = ri * plan.columns + ci
                        BranchCard(b, gi, pg.surah, Modifier.weight(1f).fillMaxHeight())
                    }
                    // صف ناقص: بنحط فراغ بنفس وزن البطاقة عشان البطايق ما تتمددش لبرّه الشبكة.
                    repeat(plan.columns - rows[ri].size) {
                        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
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
                        .zadClickable {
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
 * بطاقة فرع واحدة: عنوان مقتبس، مرجعه، الآية بنص المصحف، سطر المصدر، ونص التفسير.
 * اللمس: البطاقة والآية → المصحف على الآية، سطر المصدر → كتاب التفسير.
 */
@Composable
private fun BranchCard(b: TopicPage.Branch, index: Int, surah: Int, modifier: Modifier = Modifier) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    ZadCard(d, p, modifier.testTag("topicpage_branch_$index")) {
        Column(
            Modifier.fillMaxWidth()
                .zadClickable {
                    Nav.go("mushaf", zadcore.Mushaf.pageOfAyah(Data.quran, Data.pages, surah, b.ayah.n))
                },
        ) {
            ZadType(
                b.title,
                ZadIdentity.Role.TITLE,
                d,
                p.ink,
                modifier = Modifier.fillMaxWidth(),
                tag = "topicpage_branch_title_$index",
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
            "﴿" + b.ayahPreview + "﴾",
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
                    .zadClickable { Nav.go("topicPage", s.n) },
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
