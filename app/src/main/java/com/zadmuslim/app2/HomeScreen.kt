/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import zadcore.Hijri
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * الواجهة الرئيسية — بند M4، والنسخة اللي بترسم التخطيط اللي السمة بتعلنه فعلًا.
 *
 * اللي اتغيّر 2026-12-11، وليه:
 *  - قبل كده الرئيسية كانت بترسم حاجة واحدة بس: `if (d.grid) شبكة عمودين else صفوف`. والـ٣٧ سمة بتعلن
 *    ٢٧ نص تخطيط مختلف = ١٠ تخطيطات محتوى، ومفيش ولا واحد منهم كان بيرسم. يعني عشر تخطيطات مكتوبة
 *    في السمات وواحد مرسوم. دلوقتي `HomeLayout.of(theme.layout)` هي اللي بتقرر، وكل تخطيط له رسمة.
 *  - التخطيطات العشرة ومرسومة إزاي:
 *      شبكة ٣×٢ / شبكة ٢×٣ بلاطات كبيرة → [HomeTileGrid] (عدد أعمدة وارتفاع بلاطة من التخطيط).
 *      بنتو                            → نفس الشبكة، وأول بلاطة في الشريحة بعرض عمودين (`spanOf`).
 *      عمود بطاقات عريضة               → [HomeWideBand] (بلاطة بعرض الشاشة: أيقونة على الجنب + سهم).
 *      خط زمني رأسي للمواقيت           → [HomeTimelinePrayers] + [HomeTimelineRow] (خط رأسي ونقط).
 *      بطل الصلاة + شريط أفقي          → الرأس بيرسم البطل، وبعده [HomeStrip] (شريط بيتسحب أفقيًا).
 *      قائمة صفوف بأيقونة يسار          → [HomeRow] (صف النظام بفاصل — نفسه اللي كان في «ورق»).
 *      كاروسيل صفحات                   → [HomeCarousel] (صفحات بتتسحب أفقيًا + نقاط الصفحات).
 *      دائرة مركزية + أيقونات حولها     → [HomeRingBand] (بلاطة في المركز و٤ حواليها بمواضع محسوبة).
 *      أقسام قابلة للطي                → [HomeFold] (مجموعة بتتفتح وتتقفل).
 *  - «دائرة مركزية» اترسمت راديالي بحق: المواضع محسوبة بـcos/sin على دايرة نصف قطرها من `tileDp`
 *    ([HomeRing.radiusFor]: ١٫٥×العرض بس مقصوص على العرض المتاح، فالدايرة ما بتخرجش بره الشاشة).
 *    مش شبكة متسمّية «دائرة».
 *
 * الحاجات المحفوظة حرف بحرف: التاجات home_scroller · home_greet · home_next_prayer · home_next_name ·
 * home_next_time · home_date · home_line · home_sections · home_resume · home_search · home_<id>.
 * والقائمة واحدة (LazyColumn واحدة) — `hasScrollAction()` في التستات بيلاقي عقدة واحدة بس. عشان كده
 * الكاروسيل والشريط الأفقي بيتسحبوا بـpointerInput مش بـscroll modifier: حركة أفقية حقيقية بلا
 * عقدة تمرير تانية تنافس القائمة، وكل الشاشات بتفضل مركّبة فتاجاتها موجودة في كل التخطيطات.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun HomeScreen(defs: List<ScreenDef>, modifier: Modifier = Modifier, onOpen: (ScreenDef) -> Unit) {
    val d = ZadIdentity.current
    val theme = Theme22Material.active()
    // ألوان (ج): نفس اللوحة اللي الرندرات اتعملت بيها، بدل لوحة السمة.
    val p = SkinC.skinCPalette(theme.mode == "dark")
    val budget = rememberGlassBudget()
    val ctx = LocalContext.current
    val next = remember(Data.ready.value, ctx) { nextPrayer(ctx) }
    val date = remember(Data.ready.value, ctx) { hijriLine(ctx) }
    val user = DataStore.userLine()
    // التخطيط من السمة نفسها: ده اللي بيفرّق سمة عن سمة في المحتوى مش في اللون.
    val layout = HomeLayout.of(theme.layout)
    val density = LocalDensity.current
    val baseStyle = LocalTextStyle.current
    val measurer = rememberTextMeasurer()
    // ارتفاع بلاطة الدايرة من النص — مرة واحدة للرئيسية كلها، عشان عدد البلاطات في الشريحة
    // وارتفاع البلاطة يتحسبوا من نفس الرقم (الحلقة بترسم اللي الصفحة اتقسمت عليه بالظبط).
    // التكلفة: قياس عناوين الشاشات مرة واحدة، وبس على تخطيط الدايرة (سمتين من ال٣٧).
    val ringTileH = remember(defs, layout, density, baseStyle, d) {
        if (!layout.ring) 0f else {
            val w = layout.tileDp.toFloat()
            val lines = labelLines(measurer, baseStyle, d, defs.map { it.title }, w - 2f * d.cardPadDp, density)
            maxOf(w, tileMinHeightDp(d, ZadIdentity.Role.BODY, maxOf(lines, TILE_LABEL_LINES), density.fontScale))
        }
    }
    // مواقيت اليوم كاملة — للخط الزمني بس؛ التخطيطات التانية بتاخد الصلاة القادمة من [next].
    val times = remember(Data.ready.value, ctx, layout) {
        if (layout.timeline) prayerTimeline(ctx) else emptyList()
    }
    // 2026-12-12: التصميم الزخرفي المعتمد — تخطيط [HomeLayout.ORNATE]، وباقي التخطيطات زي ما هي.
    // 2026-12-12: سطر إذن الإشعارات فوق أي تخطيط. الرئيسية هي المكان اللي المستخدم بيشوفه كل يوم،
    // وتطبيق صلاة من غير إذن إشعارات = أذان وإقامة وتذكير جمعة ما بيصوّتش. السطر بيختفي لوحده
    // أول ما الإذن يرجع (الحالة بتتقرا كل رسم + عند كل رجوع للتطبيق).
    if (layout.ornate) {
        Column(modifier.fillMaxSize()) {
            NotifyDeniedLine()
            // 2026-12-13: الأورنات بياخد `defs` و`onOpen` — قبل كده كان بيترسم **بدل** شجرة الرئيسية
            // ومن غير `defs`، فالسمة اللي بتستخدمه كانت بتفقد كل البلاطات وكل المداخل الثابتة.
            HomeOrnateScreen(Modifier.weight(1f).fillMaxWidth(), defs, onOpen)
        }
        return
    }
    // عدد المداخل اللي الشجرة دي بترسمها فعلاً — الحارس بيقراه لكل سمة (HomeEntriesParityTest).
    Column(modifier.fillMaxSize().homeEntries(defs)) {
        NotifyDeniedLine()
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().background(SkinC.pal(theme.mode == "dark").bg)) {
            GlassBackdrop(budget, ZadSurface.blobs(theme), Modifier.fillMaxSize())
            // عدد الشاشات في شريحة الدايرة **دالة في العرض** (٣٢٠ ⇒ ٤ حوالين المركز · ٣٦٠ وطالع ⇒ ٦)،
            // مش رقم ثابت لمقاس متغيّر. باقي التخطيطات بتاخد `pageSize` بتاعها من التخطيط نفسه.
            val ringCount = if (layout.ring)
                HomeRing.pageSize(maxWidth.value - 2f * d.rowPadDp, layout.tileDp.toFloat(), ringTileH)
            else layout.pageSize
            val pages = remember(defs, layout, ringCount) { homePages(defs, layout, ringCount) }
            // المجموعات المفتوحة في «أقسام قابلة للطي». الافتراضي مفتوح: التخطيط بيقفل بإيد المستخدم،
            // مش بيخبّي محتوى من أول مرة.
            val folded = remember(pages.size) { mutableStateMapOf<Int, Boolean>() }
            // سحب لتحت في الرئيسية = يوم جديد. السحب هنا بس — الرئيسية هي المكان الوحيد اللي فيه
            // تحديث، فسكرول القارئ وسحب صفحات المصحف ما بيتلمسوش (WardDay + WardToday.kt).
            var refreshing by remember { mutableStateOf(false) }
            LaunchedEffect(refreshing) {
                if (!refreshing) return@LaunchedEffect
                // الورد بيتحسب من جديد لما اليوم يتغيّر: نفس اليوم = نفس الورد، ويوم جديد = ورد جديد.
                WardDay.version.intValue = WardDay.version.intValue + 1
                delay(REFRESH_SPINNER_MS)
                refreshing = false
            }
            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = {
                    // SAFE-MAIN: معالج سحب من نظام الـrefresh، بيتنادى على الـmain thread.
                    refreshing = true
                },
                modifier = Modifier.fillMaxSize(),
            ) {
            LazyColumn(
                Modifier.fillMaxSize().testTag("home_scroller"),
                contentPadding = PaddingValues(bottom = dockReserve()),
            ) {
                // ورد النهاردة أول عنصر في الرئيسية، والشعلة جوّاه — أول حاجة المستخدم بيشوفها.
                item(key = "ward") {
                    Box(
                        Modifier.zadEnterD(d, 0)
                            .padding(horizontal = dpx(DesignTokens.SCREEN_MARGIN.toFloat()), vertical = dpx(DesignTokens.SPACE[3].toFloat())),
                    ) { WardTodayCard() }
                }
                item(key = "head") {
                    Box(Modifier.zadEnterD(d, 0)) { HomeHead(d, p, date, user, next, d.grid || layout.hero) }
                }
                // حديث اليوم: كارت في أعلى الرئيسية بمصدره ودرجته (2026-12-13). المحتوى جوّه الحزمة، صفر نداء شبكة.
                // الرسم نفسه في `HomeDailyHadithItem` — نفس الدالة بيستخدمها التصميم الزخرفي كمان.
                item(key = "daily_hadith") {
                    Box(
                        Modifier.zadEnterD(d, 1)
                            .padding(horizontal = dpx(DesignTokens.SCREEN_MARGIN.toFloat()), vertical = dpx(DesignTokens.SPACE[3].toFloat())),
                    ) { HomeDailyHadithItem(defs, onOpen) }
                }
                // تتبّع الصلاة: ٥ خانات، ضغطة واحدة، والحالة ظاهرة. البيانات محلية (PrayerTracker) —
                // البوابة G79/G99 بتطلب مدخل من الواجهة، وده المدخل.
                item(key = "prayer_track") {
                    Box(
                        Modifier.zadEnterD(d, 1)
                            .padding(horizontal = dpx(DesignTokens.SCREEN_MARGIN.toFloat()), vertical = dpx(DesignTokens.SPACE[3].toFloat())),
                    ) { HomePrayerTrackItem(defs, onOpen) }
                }
                // محاسبة النفس: كانت مسجّلة وبتفتح، بس مدخلها الوحيد كان البلاطة رقم ١٧٧ من ١٨٦
                // (٢٩ مجموعة سكرول). السطر ده ضغطة واحدة من أول الشاشة، وبيعرض حالة النهارده.
                item(key = "muhasaba") {
                    Box(
                        Modifier.zadEnterD(d, 1)
                            .padding(horizontal = dpx(DesignTokens.SCREEN_MARGIN.toFloat()), vertical = dpx(DesignTokens.SPACE[3].toFloat())),
                    ) { HomeMuhasabaItem(defs, onOpen) }
                }
                // V93: «متابعة القراءة». الموضع كان محفوظ في Store.lastRead ومفيش أي طريق للرجوع له من الرئيسية،
                // فالمستخدم كان لازم يفتكر رقم السورة كل مرة. بيظهر بس لما يكون فيه موضع محفوظ فعلاً.
                val lastRead = Store.lastRead
                if (lastRead in 1..114) {
                    val sName = Data.quran.getOrNull(lastRead - 1)?.name ?: ""
                    item(key = "resume") {
                        Box(Modifier.zadEnterD(d, 1)) {
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp)).testTag("home_resume")
                                    .zadClickable { Nav.go("surah", lastRead) },
                            ) {
                                ZadGroupHeader("متابعة القراءة", d, p, tag = "home_resume_head")
                                Text(ar("سورة $sName"), modifier = Modifier.padding(horizontal = dpx(d.rowPadDp)))
                                Text(ar("اضغط لتكمل من حيث وقفت"), modifier = Modifier.padding(horizontal = dpx(d.rowPadDp), vertical = dpx(d.rowPadDp / 2f)))
                            }
                        }
                    }
                }
                // 2026-12-13: «متابعة قراءة الكتاب» — موضع محفوظ في `BookResume` (مخزن مشفّر مستقل،
                // مش في Store ولا في سكيمة الباك أب). بيظهر بس لما يكون فيه كتاب مفتوح فعلًا.
                val bookPos = BookResume.read()
                if (bookPos != null) {
                    val bookName = Oi.load(Assets.oi)?.book(bookPos.key)?.name ?: ""
                    if (bookName.isNotBlank()) {
                        item(key = "book_resume") {
                            Box(Modifier.zadEnterD(d, 1)) {
                                Column(
                                    Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp)).testTag("home_book_resume")
                                        .zadClickable { BookOpen.request(bookPos); Nav.go("library", 1) },
                                ) {
                                    ZadGroupHeader("متابعة قراءة الكتاب", d, p, tag = "home_book_resume_head")
                                    Text(ar(bookName), modifier = Modifier.padding(horizontal = dpx(d.rowPadDp)))
                                    Text(ar("الجزء ${bookPos.vol} · اضغط لتكمل من حيث وقفت"), modifier = Modifier.padding(horizontal = dpx(d.rowPadDp), vertical = dpx(d.rowPadDp / 2f)))
                                }
                            }
                        }
                    }
                }
                // بحث شامل: مدخل ثابت فوق الأقسام. الشاشة بتدور في كل المصادر مرة واحدة ([ZadIndex]).
                item(key = "search") {
                    Box(Modifier.zadEnterD(d, 1)) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(1)))
                                .background(p.raised, zadShape(d, 18))
                                .border(dpx(DesignTokens.HAIRLINE_DP), p.border, zadShape(d, 18))
                                .zadClickable { Nav.go("unifiedSearch", 1) }
                                .padding(horizontal = dpx(ZadIdentity.space(3)), vertical = dpx(ZadIdentity.space(2)))
                                .testTag("home_search"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("ابحث في كل حاجة…", color = p.inkMuted)
                        }
                    }
                }
                item(key = "sections") {
                    Box(Modifier.zadEnterD(d, 1)) { ZadGroupHeader("الأقسام", d, p, tag = "home_sections") }
                }
                homeContent(d, p, layout, defs, pages, times, folded, ringTileH, onOpen)
            }
            }
        }
    }
}

/** تاج الشاشة على الرئيسية: نفس معرّف الشاشة. `ZadScreensTagsTest` بيتأكد من الصيغة دي حرفيًا. */
private fun homeTag(def: ScreenDef): String = "home_" + def.id

/**
 * محتوى الرئيسية تحت عنوان «الأقسام» — كل تخطيط بيحطّ شاشاته في القائمة الواحدة بطريقته.
 * الترتيب داخل كل فرع هو ترتيب `defs`، فمفيش شاشة بتتقدّم ولا بتتأخّر.
 */
private fun LazyListScope.homeContent(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    layout: HomeLayout,
    defs: List<ScreenDef>,
    pages: List<List<ScreenDef>>,
    times: List<Triple<String, String, Boolean>>,
    folded: MutableMap<Int, Boolean>,
    ringTileH: Float,
    onOpen: (ScreenDef) -> Unit,
) {
    when {
        // كاروسيل: كل الصفحات مركّبة جنب بعض وبتتسحب أفقيًا، فكل تاج موجود في الشجرة.
        layout.paged -> item(key = "pages") { HomeCarousel(d, p, layout, pages, onOpen) }
        // دائرة مركزية: شريحة = دايرة، وكل شريحة عنصر في القائمة (بتفضل افتراضية الأداء).
        layout.ring -> pages.forEachIndexed { i, page ->
            item(key = "ring_$i") { HomeRingBand(d, p, layout.tileDp.toFloat(), ringTileH, page, onOpen) }
        }
        // أقسام قابلة للطي: كل مجموعة عنصر في القائمة، وحالتها من الخريطة فوق.
        layout.collapsible -> pages.forEachIndexed { i, page ->
            item(key = "fold_$i") {
                val open = folded[i] ?: true
                HomeFold(d, p, i, page, open, onToggle = { folded[i] = !open }, onOpen = onOpen)
            }
        }
        // بطل الصلاة في الرأس، وبعده شريط أفقي بكل الأقسام.
        layout.hero -> item(key = "strip") { HomeStrip(d, p, layout, defs, onOpen) }
        // خط زمني: مواقيت اليوم الأول (خط ونقط)، وبعدهم الأقسام على نفس الخط.
        layout.timeline -> {
            item(key = "tl_times") { HomeTimelinePrayers(d, p, times) }
            defs.forEachIndexed { i, def ->
                item(key = "tl_$i") { HomeTimelineRow(d, p, def, onOpen) }
            }
        }
        // صفوف نظام بأيقونة يسار وفاصل.
        layout.rows -> defs.forEachIndexed { i, def ->
            item(key = "row_$i") { HomeRow(d, p, def, i == defs.lastIndex, onOpen) }
        }
        // عمود بطاقات عريضة.
        layout.wideCards -> pages.forEachIndexed { i, page ->
            item(key = "wide_$i") { HomeWideBand(d, p, layout, page, onOpen) }
        }
        // الشبكات: ٣×٢ · ٢×٣ كبيرة · بنتو.
        else -> pages.forEachIndexed { i, page ->
            item(key = "band_$i") { HomeTileGrid(d, p, layout, page, onOpen) }
        }
    }
}

/** الرأس: تحية + تاريخ هجري + سطر المستخدم + الصلاة القادمة. [hero] = الصلاة بطاقة بطل واحدة. */
@Composable
private fun HomeHead(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    date: String,
    user: String?,
    next: Triple<String, String, Boolean>,
    hero: Boolean,
) {
    if (hero) {
        // «عمق» و«بطل الصلاة»: كارت بطل واحد. الوقت هو أكبر حاجة على الشاشة، والتحية سطر صغير فوقه.
        ZadCard(
            d = d,
            p = p,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(2)))
                .testTag("home_next_prayer"),
        ) {
            ZadType("السلام عليكم ورحمة الله وبركاته", ZadIdentity.Role.LABEL, d, p.inkMuted, tag = "home_greet")
            Row(
                Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(2))),
                verticalAlignment = Alignment.Bottom,
            ) {
                ZadType(next.second, ZadIdentity.Role.DISPLAY, d, p.primary, tag = "home_next_time")
                Spacer(Modifier.weight(1f))
                ZadType(next.first, ZadIdentity.Role.TITLE, d, p.ink, tag = "home_next_name")
            }
            ZadType(
                date,
                ZadIdentity.Role.CAPTION,
                d,
                p.inkMuted,
                modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))),
                tag = "home_date",
            )
            if (user != null) {
                ZadType(
                    user,
                    ZadIdentity.Role.CAPTION,
                    d,
                    p.inkMuted,
                    maxLines = 2,
                    modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))),
                    tag = "home_line",
                )
            }
        }
    } else {
        // «ورق»: عنوان كبير، وبعده بطاقة الصلاة القادمة على الصفحة مباشرة.
        Column(Modifier.fillMaxWidth()) {
            ZadLargeTitle(
                "السلام عليكم ورحمة الله وبركاته",
                d,
                p,
                tag = "home_greet",
                sub = date,
                subTag = "home_date",
            )
            if (user != null) {
                ZadType(
                    user,
                    ZadIdentity.Role.CAPTION,
                    d,
                    p.inkMuted,
                    maxLines = 2,
                    modifier = Modifier.padding(horizontal = dpx(d.rowPadDp)),
                    tag = "home_line",
                )
            }
            ZadCard(
                d = d,
                p = p,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(3)))
                    .testTag("home_next_prayer_wide"),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        ZadType(next.first, ZadIdentity.Role.LABEL, d, p.inkMuted, tag = "home_next_name")
                        ZadType(next.second, ZadIdentity.Role.DISPLAY, d, p.primary, tag = "home_next_time")
                    }
                    ZadIconSlot(d, ZadIcons.CLOCK, d.iconTileDp, desc = "المواقيت", tint = p.primary)
                }
            }
        }
    }
}

/** صف قسم في «قائمة صفوف بأيقونة يسار»: صف النظام الواحد، وفاصل بينه وبين اللي بعده. */
@Composable
private fun HomeRow(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    def: ScreenDef,
    last: Boolean,
    onOpen: (ScreenDef) -> Unit,
) {
    ZadRow(
        d = d,
        p = p,
        icon = ZadIcons.section(def.id) ?: ZadIcons.BOOK,
        title = def.title,
        sub = null,
        tag = homeTag(def),
        onClick = { onOpen(def) },
        showDivider = !last,
    )
}

/**
 * أقصى عدد سطور لأي عنوان من [titles] عند عرض نص [textWidthDp] — قياس حقيقي بـ[TextMeasurer] بنفس
 * ستايل نص البلاطة (حجم الدور وارتفاع السطر ووزنه)، مش تقدير بعدد الحروف.
 *
 * التخطيط بيستخدمه يقرر **قبل** الرسم: عدد الأعمدة في الشبكة، ومقاس بلاطة المحيط. القرار بيفضل قياس
 * على مقاس الخط الحالي، فمفيش رقم ثابت بيفشل عند ١٫٥ أو ٢٫٠.
 */
private const val LABEL_MEASURE_CAP = 64

private fun labelLines(
    measurer: TextMeasurer,
    base: TextStyle,
    d: ZadIdentity.Direction,
    titles: List<String>,
    textWidthDp: Float,
    density: androidx.compose.ui.unit.Density,
): Int {
    if (titles.isEmpty()) return TILE_LABEL_LINES
    val step = d.type.of(ZadIdentity.Role.BODY)
    val style = base.merge(
        TextStyle(fontSize = spx(step.size), lineHeight = spx(step.line), fontWeight = FontWeight(step.weight)),
    )
    val widthPx = with(density) { dpx(textWidthDp.coerceAtLeast(1f)).roundToPx() }
    return titles.maxOfOrNull { t ->
        measurer.measure(
            text = AnnotatedString(t),
            style = style,
            maxLines = LABEL_MEASURE_CAP,
            constraints = Constraints(maxWidth = widthPx),
        ).lineCount
    } ?: TILE_LABEL_LINES
}

/**
 * شريحة شبكة: صفوف بأعمدة التخطيط، والعرض من التقسيم، والارتفاع من النص.
 *
 * 2026-12-11 (قياس الـrig على ١٢٣٣px): البلاطة ٣٣٥px وصندوق نصها ٢٣٩px، والارتفاع المفروض كان بيقص
 * السطر التاني. القاعدة دلوقتي:
 *  - ارتفاع الصف = أطول نص في الصف (`height(IntrinsicSize.Min)` + كل بلاطة `fillMaxHeight`)، فكل
 *    البلاطات في الصف بارتفاع واحد ومفيش قص.
 *  - لو أطول نص في الشريحة مش داخل في [TILE_LABEL_LINES] سطر على عرض العمود، الأعمدة بتقل واحدة
 *    واحدة (٣ → ٢ → ١) قبل أي قص: العرض بيكبر والنص بيدخل. البلاطة نفسها ما بتكبرش لحد ما تخرج عن الشاشة.
 *  - [HomeLayout.tileDp] أرضية تصميم (الشبكة الكبيرة تفضل أعلى)، مش ارتفاع مفروض.
 */
@Composable
private fun HomeTileGrid(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    layout: HomeLayout,
    page: List<ScreenDef>,
    onOpen: (ScreenDef) -> Unit,
    modifier: Modifier = Modifier,
) {
    val gap = ZadIdentity.space(3)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val baseStyle = LocalTextStyle.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val availDp = maxWidth.value - 2f * d.rowPadDp
        // الأعمدة: تبدأ من أعمدة التخطيط، وتقل لما أطول عنوان مش داخل في سطرين على عرض العمود.
        val cols = remember(page, availDp, layout, d, density, baseStyle) {
            val titles = page.map { it.title }
            var c = layout.columns
            while (c > 1) {
                val tileW = (availDp - (c - 1) * gap) / c
                val lines = labelLines(measurer, baseStyle, d, titles, tileW - 2f * d.cardPadDp, density)
                if (lines <= TILE_LABEL_LINES) break
                c--
            }
            c
        }
        val rows = remember(page, cols, layout) {
            if (cols == layout.columns) homeRows(page, layout) else page.chunked(cols)
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(1))),
        ) {
            var indexInPage = 0
            rows.forEachIndexed { r, row ->
                if (r > 0) Spacer(Modifier.height(dpx(gap)))
                // ارتفاع الصف من أطول نص فيه: كل بلاطة بتقول أدنى ارتفاعها، والصف بياخد الأكبر،
                // والبلاطات بتتملى عليه — ارتفاع واحد للصف كله ومفيش قص.
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    var used = 0
                    row.forEachIndexed { k, def ->
                        val span = if (cols == layout.columns) layout.spanOf(indexInPage) else 1
                        indexInPage++
                        used += span
                        if (k > 0) Spacer(Modifier.width(dpx(gap)))
                        ZadTile(
                            d = d,
                            p = p,
                            icon = ZadIcons.section(def.id) ?: ZadIcons.BOOK,
                            title = def.title,
                            tag = homeTag(def),
                            onClick = { onOpen(def) },
                            modifier = Modifier.weight(span.toFloat()).fillMaxHeight(),
                            minHeightDp = layout.tileDp.toFloat(),
                        )
                    }
                    val rest = cols - used
                    if (rest > 0) Spacer(Modifier.weight(rest.toFloat()))
                }
            }
        }
    }
}

/** «عمود بطاقات عريضة»: بطاقة بعرض الشاشة لكل شاشة — أيقونة على الجنب، عنوان، وسهم. */
@Composable
private fun HomeWideBand(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    layout: HomeLayout,
    page: List<ScreenDef>,
    onOpen: (ScreenDef) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        page.forEach { def ->
            Box(Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(1)))) {
                ZadTile(
                    d = d,
                    p = p,
                    icon = ZadIcons.section(def.id) ?: ZadIcons.BOOK,
                    title = def.title,
                    tag = homeTag(def),
                    onClick = { onOpen(def) },
                    modifier = Modifier.fillMaxWidth(),
                    minHeightDp = layout.tileDp.toFloat(),
                    wide = true,
                )
            }
        }
    }
}

/**
 * «بطل الصلاة + شريط أفقي»: الشريط كل الأقسام في صف واحد بيتسحب أفقيًا.
 *
 * السحب على `translationX` بتاع كل بلاطة، مش بـscroll modifier: ده بيدي حركة أفقية حقيقية من غير عقدة
 * تمرير تانية في الشجرة (القائمة العمودية تفضل الوحيدة، وكل التاجات موجودة دايمًا).
 *
 * ليه إزاحة كل بلاطة على حدة ومش Row واحدة: Row بيقيس ولاده بالتتابع وبينقص من المساحة المتاحة،
 * فأول بلاطة بعرض الشاشة بتخلّي اللي بعدها يتقاس بعرض صفر. البلاطات هنا كلها في Box واحد عند (٠٫٠)،
 * وكل واحدة بتتحرك بإزاحة محسوبة بالبكسل، والقص عند حدود الشريط.
 */
@Composable
private fun HomeStrip(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    layout: HomeLayout,
    defs: List<ScreenDef>,
    onOpen: (ScreenDef) -> Unit,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // اتجاه الشريط: في LTR الشاشة التانية على اليمين، وفي RTL على الشمال.
    val dir = if (rtl) -1f else 1f
    // 2026-12-13: الشريط ده snapTo وقت السحب (الصباع هو اللي بيقود) — مفيش حركة تلقائية
    // تتقفل، والسياسة بتتقرأ هنا عشان تبقى صريحة مش مفهومة بالغلط.
    val reduce = MotionSpec.LocalReduceMotion.current
    val scroll = remember(defs.size) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // 2026-12-11: صندوق الشريط كان ٨٨dp ثابتة والمحتوى محتاج ١١٨–١٢٢dp على المقاس الافتراضي،
    // فالتسع بلاطات كانت مقصوصة ٨/٨. الارتفاع دلوقتي من نفس قاعدة البلاطة، والعرض بيكبر مع مقاس
    // الخط: كان ١٫٧ × ٨٨ = ١٤٩٫٦dp ثابتة، والنص عند ٢٫٠ محتاج ضعف العرض. الشريط بيتسحب أفقيًا،
    // فالعرض مجاني — والارتفاع هو اللي كان بيقص.
    val fontScale = density.fontScale
    val baseStyle = LocalTextStyle.current
    val measurer = rememberTextMeasurer()
    val tileW = layout.tileDp.toFloat() * 1.7f * fontScale
    val stripLines = remember(defs, tileW, d, density, baseStyle) {
        labelLines(measurer, baseStyle, d, defs.map { it.title }, tileW - 2f * d.cardPadDp, density)
    }
    // ارتفاع واحد لكل بلاطات الشريط = أطول نص فيهم.
    val stripH = tileMinHeightDp(d, ZadIdentity.Role.BODY, maxOf(stripLines, TILE_LABEL_LINES), fontScale)
    val gap = ZadIdentity.space(2)
    val stepPx = with(density) { dpx(tileW).toPx() + dpx(gap).toPx() }
    Box(
        Modifier.fillMaxWidth()
            .heightIn(min = dpx(stripH))
            .clip(zadShape(d, d.radiusCapDp))
            .pointerInput(defs.size, rtl, layout) {
                val maxScroll = (defs.size * stepPx - size.width).coerceAtLeast(0f)
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, drag ->
                        change.consume()
                        val want = (scroll.value - drag * dir).coerceIn(0f, maxScroll)
                        scope.launch { scroll.snapTo(want) }
                    },
                )
            },
    ) {
        val start = with(density) { dpx(d.rowPadDp).toPx() }
        defs.forEachIndexed { i, def ->
            ZadTile(
                d = d,
                p = p,
                icon = ZadIcons.section(def.id) ?: ZadIcons.BOOK,
                title = def.title,
                tag = homeTag(def),
                onClick = { onOpen(def) },
                modifier = Modifier
                    .width(dpx(tileW))
                    .graphicsLayer { translationX = dir * (start + i * stepPx - scroll.value) },
                minHeightDp = stripH,
            )
        }
    }
}

/**
 * «كاروسيل صفحات»: صفحة = شريحة شبكة عمودين × ٣ صفوف، والصفحات جنب بعض وبتتسحب أفقيًا.
 * الإفلات بيقفّل على الصفحة الأقرب، ونقاط تحت الكاروسيل بتقول مكانك.
 *
 * كل الصفحات مركّبة (مش lazy) عشان كل تاج `home_<id>` يفضل موجود في الشجرة في أي صفحة، وكل صفحة
 * بتتحرك بإزاحة بكسل محسوبة من [progress] — مش Row عريضة، لأن Row بيقيس ولاده بالمساحة المتبقية
 * فأي ولد بعد الأول كان هيتقاس بعرض صفر.
 */
@Composable
private fun HomeCarousel(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    layout: HomeLayout,
    pages: List<List<ScreenDef>>,
    onOpen: (ScreenDef) -> Unit,
) {
    if (pages.isEmpty()) return
    // 2026-12-13 (إصلاح ترجمة): السياسة بتتقرا هنا — HomeCarousel كانت بتستخدم reduce بلا تعريف في نطاقها.
    val reduce = MotionSpec.LocalReduceMotion.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dir = if (rtl) -1f else 1f
    // تقدّم الصفحات بالوحدات: ٠ = الأولى، ١ = التانية… وبينهم كسور وقت السحب.
    val progress = remember(pages.size) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val pageW = maxWidth
        val pagePx = with(LocalDensity.current) { pageW.toPx() }.coerceAtLeast(1f)
        val last = (pages.size - 1).toFloat()
        val current = progress.value.roundToInt().coerceIn(0, pages.size - 1)
        Column(Modifier.fillMaxWidth()) {
            Box(
                Modifier.fillMaxWidth()
                    .clip(zadShape(d, d.radiusCapDp))
                    .pointerInput(pages.size, rtl, layout) {
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { change, drag ->
                                change.consume()
                                val want = (progress.value - drag * dir / w).coerceIn(0f, last)
                                scope.launch { progress.snapTo(want) }
                            },
                            onDragEnd = {
                                val k = progress.value.roundToInt().coerceIn(0, pages.size - 1)
                                scope.launch {
                                    // 2026-12-13: تثبيت الصفحة بعد السحب حركة — snap لما الحركة مقفولة.
                                    progress.animateTo(k.toFloat(), MotionSpec.motionSpec(reduce, tween(ZadMotion.SWITCH_MS)))
                                }
                            },
                        )
                    },
            ) {
                pages.forEachIndexed { i, page ->
                    HomeTileGrid(
                        d = d,
                        p = p,
                        layout = layout,
                        page = page,
                        onOpen = onOpen,
                        modifier = Modifier
                            .width(pageW)
                            .graphicsLayer { translationX = dir * (i - progress.value) * pagePx },
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(2))),
                horizontalArrangement = Arrangement.Center,
            ) {
                pages.indices.forEach { i ->
                    Box(
                        Modifier.padding(horizontal = dpx(ZadIdentity.space(1)))
                            .size(dpx(DesignTokens.HOME_PAGE_DOT_DP))
                            .clip(CircleShape)
                            .background(if (i == current) p.primary else p.border)
                    )
                }
            }
        }
    }
}

/**
 * «دائرة مركزية + أيقونات حولها»: أول شاشة في الشريحة في النص، والباقي موزّعين على دايرة حولها.
 *
 * المواضع محسوبة في [HomeRing]، ونصف القطر من [HomeRing.radiusFor] (مقصوص على العرض المتاح).
 * عدم التراكب بيتقاس بالشرط الحقيقي للمستطيلات: `|dx| < w && |dy| < h` معًا — مش الوتر بين المركزين.
 */
@Composable
private fun HomeRingBand(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    tileW: Float,
    tileH: Float,
    page: List<ScreenDef>,
    onOpen: (ScreenDef) -> Unit,
) {
    // 2026-12-12 (رندر على ٣٦٠dp): البلاطة كانت **مربعة** بضلع = أقصى احتياج رأسي (١١٤dp)،
    // ونصف القطر ١٫٥×الضلع = ١٧١dp ⇒ الحلقة ٤٥٦dp عرض والمساحة المتاحة ٣٢٨dp. النتيجة: بلاطتين
    // كانوا بيتقصّوا ٤٨dp لكل واحدة وعناوينهم معاهم (اللقطة: ring-before). القاعدة دلوقتي:
    //  - العرض من التخطيط (`tileDp`)، والارتفاع من النص — مش مربع.
    //  - نصف القطر من [HomeRing.radiusFor]: ١٫٥×العرض بس مقصوص على العرض المقيس، فالحلقة ما بتخرجش.
    //  - اللي حول المركز ٤ (`pageSize`)، وهو أقصى عدد بيقعد عند أضيق شاشة — HomeRingGeometryTest.
    // العرض والارتفاع جايين من [HomeScreen]: نفس الرقمين اللي عدد الشاشات في الشريحة اتحسب بيهم،
    // فمستحيل الحلقة ترسم عدد أكبر من اللي العرض بيسمح بيه.
    val centerW = tileW * HomeRing.CENTER_UNITS
    val centerH = maxOf(centerW, tileH)

    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp)),
        contentAlignment = Alignment.Center,
    ) {
        val radius = HomeRing.radiusFor(maxWidth.value, tileW)
        val band = maxOf(centerH, 2f * (radius + tileH / 2f))
        Box(Modifier.fillMaxWidth().heightIn(min = dpx(band)), contentAlignment = Alignment.Center) {
            val center = page.firstOrNull()
            if (center != null) {
                ZadTile(
                    d = d,
                    p = p,
                    icon = ZadIcons.section(center.id) ?: ZadIcons.BOOK,
                    title = center.title,
                    tag = homeTag(center),
                    onClick = { onOpen(center) },
                    modifier = Modifier.width(dpx(centerW)).heightIn(min = dpx(centerH)),
                    minHeightDp = centerH,
                )
            }
            val around = page.drop(1)
            val offs = remember(around.size, radius, tileW) {
                if (tileW <= 0f) emptyList()
                else HomeRing.offsets(around.size, radius / tileW).map { it.first * tileW to it.second * tileW }
            }
            around.forEachIndexed { i, def ->
                val o = offs[i]
                Box(
                    Modifier.offset(
                        x = dpx(o.first),
                        y = dpx(o.second),
                    )
                ) {
                    ZadTile(
                        d = d,
                        p = p,
                        icon = ZadIcons.section(def.id) ?: ZadIcons.BOOK,
                        title = def.title,
                        tag = homeTag(def),
                        onClick = { onOpen(def) },
                        modifier = Modifier.width(dpx(tileW)).heightIn(min = dpx(tileH)),
                        minHeightDp = tileH,
                    )
                }
            }
        }
    }
}

/** «أقسام قابلة للطي»: عنوان المجموعة بيتفتح ويتقفل، والصفوف جوّه كارت واحد. */
@Composable
private fun HomeFold(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    index: Int,
    page: List<ScreenDef>,
    open: Boolean,
    onToggle: () -> Unit,
    onOpen: (ScreenDef) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .testTag("home_fold_$index")
                .zadClickable { onToggle() }
                .heightIn(min = dpx(DesignTokens.ROW_MIN_DP))
                .padding(horizontal = dpx(d.rowPadDp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ZadType(
                text = "مجموعة " + ar(index + 1),
                role = ZadIdentity.Role.LABEL,
                d = d,
                color = p.inkMuted,
                modifier = Modifier.weight(1f),
            )
            Image(
                painter = painterResource(ZadIcons.BACK),
                contentDescription = if (open) "مفتوح" else "مقفول",
                modifier = Modifier.size(dpx(d.iconInlineDp)).graphicsLayer {
                    rotationZ = if (open) 90f else 270f
                },
            )
        }
        if (open) {
            ZadCard(
                d = d,
                p = p,
                modifier = Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp)),
                innerPadDp = 0f,
            ) {
                page.forEachIndexed { i, def ->
                    ZadRow(
                        d = d,
                        p = p,
                        icon = ZadIcons.section(def.id) ?: ZadIcons.BOOK,
                        title = def.title,
                        sub = null,
                        tag = homeTag(def),
                        onClick = { onOpen(def) },
                        showDivider = i != page.lastIndex,
                    )
                }
            }
        }
    }
}

/** مواقيت اليوم على خط رأسي: نقطة وخط لكل ميقات، والقادم بلون السمة. */
@Composable
private fun HomeTimelinePrayers(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    times: List<Triple<String, String, Boolean>>,
) {
    if (times.isEmpty()) return
    ZadCard(
        d = d,
        p = p,
        modifier = Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(2))),
        innerPadDp = 0f,
    ) {
        times.forEach { t ->
            val next = t.third
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                HomeDotColumn(d, p, active = next)
                Row(
                    Modifier.weight(1f)
                        .padding(horizontal = dpx(ZadIdentity.space(2)), vertical = dpx(ZadIdentity.space(2))),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ZadType(
                        text = t.first,
                        role = if (next) ZadIdentity.Role.TITLE else ZadIdentity.Role.BODY,
                        d = d,
                        color = if (next) p.ink else p.inkMuted,
                        modifier = Modifier.weight(1f),
                    )
                    ZadType(
                        text = t.second,
                        role = ZadIdentity.Role.LABEL,
                        d = d,
                        color = if (next) p.primaryInk else p.inkMuted,
                    )
                }
            }
        }
    }
}

/** عمود الخط الزمني: خط شعري طول الصف، ونقطة في نصه. */
@Composable
private fun HomeDotColumn(d: ZadIdentity.Direction, p: ZadIdentity.Palette, active: Boolean) {
    Box(
        Modifier.width(dpx(DesignTokens.HOME_DOT_COL_DP)).fillMaxHeight(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.width(dpx(DesignTokens.HAIRLINE_DP)).fillMaxHeight().background(p.border)
        )
        Box(
            Modifier.size(dpx(DesignTokens.HOME_DOT_DP)).clip(CircleShape)
                .background(if (active) p.primary else p.inkMuted)
        )
    }
}

/** قسم على الخط الزمني: نقطة وخط وأيقونة وعنوان — نفس خط المواقيت فوقه. */
@Composable
private fun HomeTimelineRow(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    def: ScreenDef,
    onOpen: (ScreenDef) -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = dpx(d.rowPadDp))) {
        HomeDotColumn(d, p, active = false)
        Row(
            Modifier.weight(1f)
                .testTag(homeTag(def))
                .zadClickable { onOpen(def) }
                .heightIn(min = dpx(DesignTokens.ROW_MIN_DP))
                .padding(horizontal = dpx(ZadIdentity.space(2))),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ZadIconSlot(d, ZadIcons.section(def.id) ?: ZadIcons.BOOK, d.iconRowDp, desc = def.title, tint = p.primary)
            // 2026-12-11: التاج home_<id> كان على الصف بس والنص مالوش `_label`، فقياس الـ٤٠ سمة ما لقاش
            // بلاطة يقيسها في التلات تخطيطات دي وطلع «غير مقيس». والنص كان سطر واحد (maxLines=1) وده مصدر
            // قص تاني. الاتنين اتصلحوا: تاج على النص، وأدنى سطرين مفتوحين فوقهم.
            ZadType(
                text = def.title,
                role = ZadIdentity.Role.TITLE,
                d = d,
                color = p.ink,
                modifier = Modifier.weight(1f)
                    .heightIn(min = dpx(TILE_LABEL_LINES * d.type.of(ZadIdentity.Role.TITLE).line * LocalDensity.current.fontScale))
                    .padding(start = dpx(ZadIdentity.space(3))),
                tag = homeTag(def) + "_label",
            )
        }
    }
}

/**
 * مصدر واحد للصلاة القادمة: الشاشة والودجت بيقروا من هنا، فالاتنين ما يختلفوش.
 * (المنبّه نفسه بيحسب من PrayerAlarms.displayFor — نفس الدالة.)
 */
object NextPrayer {
    fun compute(ctx: android.content.Context): Triple<String, String, Boolean> = nextPrayer(ctx)
    /** لحظة الصلاة القادمة بالمللي — نفس الحلقة اللي بتطلع الاسم والوقت، عشان العدّاد يتحسب من نفس المصدر. */
    fun nextAt(ctx: android.content.Context): Long? = nextPrayerAt(ctx)?.second
}

/** أسماء المواقيت الستة بترتيب اليوم — مصدر واحد للصلاة القادمة وللخط الزمني. */
private val PRAYER_NAMES: List<Pair<String, String>> = listOf(
    "fajr" to "الفجر", "shurouq" to "الشروق", "dhuhr" to "الظهر",
    "asr" to "العصر", "maghrib" to "المغرب", "isha" to "العشاء",
)

/**
 * الاسم ولحظة الصلاة القادمة — حلقة واحدة هي مصدر الاسم والوقت **والعدّاد**.
 * الودجت بياخد منها التلاتة (اسم · وقت · `base` العدّاد)، فمستحيل العدّاد يعدّ لصلاة والودجت يكتب صلاة تانية.
 */
private fun nextPrayerAt(ctx: android.content.Context): Pair<String, Long>? {
    // «الآن» من ساعة التطبيق (الفارق اليدوي). وبعد العشاء بنقرا مواقيت بكرة بدل «غير متاحة الآن».
    val now = AppClock.nowMillis(ctx)
    val s = PrayerSettings.load(ctx)
    for (dayStart in longArrayOf(dayStartMillis(ctx), dayStartMillis(ctx) + 86_400_000L)) {
        val t = Guard.safe("home-prayer", emptyMap<String, Long?>()) { PrayerAlarms.displayFor(dayStart, s) }
        for ((k, label) in PRAYER_NAMES) {
            val at = t[k] ?: continue
            if (at > now) return label to at
        }
    }
    return null
}

/** الاسم والوقت (والعلم إن الحساب فشل) — قراءة واحدة من PrayerSettings + displayFor. */
private fun nextPrayer(ctx: android.content.Context): Triple<String, String, Boolean> {
    val n = nextPrayerAt(ctx) ?: return Triple("المواقيت", "غير متاحة الآن", false)
    return Triple(n.first, clock(n.second), true)
}

/** كل مواقيت اليوم كخط زمني: الاسم والوقت، وعلم على الميقات القادم. */
private fun prayerTimeline(ctx: android.content.Context): List<Triple<String, String, Boolean>> {
    val now = AppClock.nowMillis(ctx)
    val t = Guard.safe("home-times", emptyMap<String, Long?>()) {
        PrayerAlarms.displayFor(dayStartMillis(ctx), PrayerSettings.load(ctx))
    }
    val out = ArrayList<Triple<String, String, Boolean>>()
    var marked = false
    for ((k, label) in PRAYER_NAMES) {
        val at = t[k] ?: continue
        val next = !marked && at > now
        if (next) marked = true
        out.add(Triple(label, clock(at), next))
    }
    return out
}

/** بداية اليوم بالساعة المحلية — نفس الأساس اللي [PrayerAlarms.displayFor] بياخده. */
private fun dayStartMillis(ctx: android.content.Context): Long = Calendar.getInstance().apply {
    timeInMillis = AppClock.nowMillis(ctx)
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** الوقت «HH:MM» من اللحظة المحلية. */
private fun clock(at: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = at }
    return "%02d:%02d".format(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
}

/** التاريخ الهجري من الجدول المشحون؛ لو الجدول مش متحمّل السطر بيقول كده ومش بيفبرك تاريخ. */
private fun hijriLine(ctx: android.content.Context): String = Guard.safe("home-date", "التاريخ الهجري غير متاح") {
    // تاريخ اليوم من ساعة التطبيق + تصحيح اليوم الهجري المحفوظ، مش من ساعة الجهاز مباشرة.
    val t = AppClock.hijriToday(ctx)
    HijriLabel.of(Data.hijOrNull(), t.year, t.monthValue, t.dayOfMonth)
}

// ---------------------------------------------------------------- مداخل الرئيسية الثابتة

/**
 * المداخل التلاتة اللي لازم تظهر في **كل** سمة: حديث اليوم · تتبّع الصلاة · محاسبة النفس.
 *
 * الدوال دي هي الرسم الوحيد ليهم، والمساريْن (التخطيطات العادية في [HomeScreen] والتصميم الزخرفي
 * في `HomeOrnateScreen`) بينادوا على نفس الدوال — فمفيش مسار بيقدر ينسى واحد منهم، ولو حد شال
 * واحد منهم الحارس `HomeEntriesParityTest` بيبقى أحمر بالاسم.
 */
@Composable
fun HomeDailyHadithItem(defs: List<ScreenDef>, onOpen: (ScreenDef) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // المحتوى بيتحمّل هنا مرة واحدة (كارت الرئيسية بيترسم قبل ما أي شاشة تفتح).
    remember { com.zadmuslim.app2.dailyhadith.DailyHadith.load(ctx) }
    Box(Modifier.testTag("home_daily_hadith")) {
        // 2026-12-13: التحميل بيتنفّذ **قبل** أول قراءة في نفس التركيب، واليوم بيتحسب
        // بدالة واحدة (`DailyHadith.todayEpoch`) بنفس توقيت المستخدم — مش حساب محلّي هنا.
        com.zadmuslim.app2.dailyhadith.DailyHadithCard(
            entry = com.zadmuslim.app2.dailyhadith.DailyHadith.ofDay(
                com.zadmuslim.app2.dailyhadith.DailyHadith.todayEpoch(
                    System.currentTimeMillis(), java.util.TimeZone.getDefault()
                )
            ),
            onOpen = { defs.firstOrNull { it.id == "dailyHadith" }?.let { onOpen(it) } },
        )
    }
}

@Composable
fun HomePrayerTrackItem(defs: List<ScreenDef>, onOpen: (ScreenDef) -> Unit) {
    Box(Modifier.testTag("home_prayer_track")) {
        PrayerTrackChips(
            day = PrayerTracker.today(),
            dark = Theme22Material.active().mode == "dark",
            fonts = rememberSkinCFonts(),
            onOpenWeek = { defs.firstOrNull { it.id == "prayerWeek" }?.let { onOpen(it) } },
        )
    }
}

@Composable
fun HomeMuhasabaItem(defs: List<ScreenDef>, onOpen: (ScreenDef) -> Unit) {
    com.zadmuslim.app2.muhasaba.MuhasabaHomeRow(dark = Theme22Material.active().mode == "dark") {
        defs.firstOrNull { it.id == "muhasaba" }?.let { onOpen(it) }
    }
}

/** صفحات بلاطات المداخل — نفس تقسيم التخطيط، متاحة للتصميم الزخرفي عشان يرسم نفس البلاطات. */
fun homeEntryPages(defs: List<ScreenDef>, layout: HomeLayout): List<List<ScreenDef>> =
    homePages(defs, layout, layout.pageSize)

@Composable
fun HomeEntriesPage(page: List<ScreenDef>, onOpen: (ScreenDef) -> Unit) {
    val d = ZadIdentity.current
    val p = SkinC.skinCPalette(Theme22Material.active().mode == "dark")
    val layout = HomeLayout.of(Theme22Material.active().layout)
    HomeTileGrid(d, p, layout, page, onOpen)
}
