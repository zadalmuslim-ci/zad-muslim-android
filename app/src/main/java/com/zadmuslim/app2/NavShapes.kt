/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp

/**
 * أشكال التنقّل الثمانية اللي السمات الـ٣٧ بتعلنها في الجزء التاني من حقل `layout`.
 *
 * **الحالة قبل الملف ده، مقيسة:** ٣٧ سمة بتعلن ٩ نصوص تنقّل (٨ أشكال، «شريط جانبي أيمن» مكتوب بصيغتين)،
 * والمنفّذ واحد بس: [ZadGlassDock] — صف بعرض الشاشة، أيقونة + اسم، صفر أنيميشن. فالـ٨ أشكال كانت
 * تصميم معلن وغير موجود، وده اللي الملف ده بيقفله.
 *
 * **قاعدة الشكل:** كل شكل بياخد نفس قائمة الوجهات ([ZadChrome.DOCK] — ٤ أفعال حقيقية في السجل) بنفس
 * التاجات `dock_<id>_<screen>`، فالتستات القديمة بتفضل شغالة، والفرق بين الأشكال في الحاوية والحركة
 * مش في الوجهة. والزر المركزي في [NavShape.DOCK_CENTER] بيروح للمصحف (قرار مالك)، والتبويبات
 * الأربعة الرئيسية/المصحف/الأذكار/المكتبة (قرار مالك)، والدرج بيعرض الـ٨٧ شاشة مقسّمة بمجموعة الأيقونة
 * اللي في [V2Icon.forSection] (قرار مالك: من غير الدرج ٨٢ شاشة مش ممكن الوصول لها).
 *
 * **الحركة:** مدتين بس من المواصفة ([ZadMotion.DUR_FAST_MS] للضغط و[DUR_SLOW_MS] للمؤشر/الدرج) ومنحنى
 * واحد. صفر تمويه: مفيش `backdrop` في أي شكل، فزمن أول إطار مالوش علاقة بالـblur.
 */
enum class NavShape(val ar: String) {
    DOCK_FULL("شريط سفلي ملتصق بعرض الشاشة"),
    DOCK_NAMES("شريط سفلي بأسماء ظاهرة"),
    DOCK_ICONS_LINE("شريط سفلي بأيقونات فقط ومؤشر خط"),
    DOCK_CENTER("شريط سفلي + زر مركزي بارز"),
    DOCK_PILL("شريط سفلي عائم (حبة)"),
    RAIL_RIGHT("شريط جانبي أيمن (RTL)"),
    DRAWER_FAB("درج جانبي فقط + زر عائم"),
    TOP_TABS("تبويبات علوية");

    /** بيقعد تحت المحتوى ويحجز مساحته؟ (الدرج والتبويبات والشريط الجانبي لأ) */
    val bottomBar: Boolean
        get() = this == DOCK_FULL || this == DOCK_NAMES || this == DOCK_ICONS_LINE ||
            this == DOCK_CENTER || this == DOCK_PILL

    /** بيحجز عرض على حرف الشاشة؟ (الشريط الجانبي بس) */
    val endRail: Boolean get() = this == RAIL_RIGHT

    companion object {
        /**
         * النص المعلن ← الشكل. المطابقة على الجزء التاني (بعد « · ») بكلمات مميزة، والترتيب مهم:
         * «درج جانبي فقط + زر عائم» فيه «عائم»، و«شريط سفلي + زر مركزي بارز» فيه «شريط سفلي».
         * الدالة كلية (total): أي نص تاني بيرجع [DOCK_FULL]، و[NavShapeTest] بيثبّت الـ٣٧ سمة بالاسم
         * عشان الاحتياطي ما يبقاش ساتر على نص حقيقي.
         */
        fun of(layout: String): NavShape {
            val parts = layout.split("·")
            val s = if (parts.size > 1) parts[1].trim() else ""
            fun has(vararg keys: String): Boolean = keys.any { s.contains(it) }
            return when {
                has("زر مركزي") -> DOCK_CENTER
                has("درج") -> DRAWER_FAB
                has("أيقونات فقط") -> DOCK_ICONS_LINE
                has("أسماء ظاهرة") -> DOCK_NAMES
                has("عائم") -> DOCK_PILL
                has("شريط جانبي") -> RAIL_RIGHT
                has("تبويبات علوية") -> TOP_TABS
                else -> DOCK_FULL
            }
        }

        fun ofTheme(t: Themes22.Theme22): NavShape = of(t.layout)

        /** الوجهات اللي شكل التنقّل بيعرضها. التبويبات ٤ (قرار مالك)، والباقي قائمة الدوك. */
        val TAB_DESTS: List<Pair<String?, String>> =
            listOf(null to "الرئيسية", "quran" to "المصحف", "azkar" to "الأذكار", "library" to "المكتبة")
    }
}

/**
 * قياس التنقّل: من لحظة اللمس لأول فريم كامل للوجهة.
 *
 * [tap] بيتنادى في معالِج النقر قبل `Nav.go`، و[firstFrame] بيتنادى من `App()` بعد `withFrameNanos`
 * اللي بيسجّل `open:<id>` أصلاً — فنفس اللحظة اللي الشاشة بقت فيها على الشاشة. الرقم بيروح لـ[Perf]،
 * و[Perf.SLOW_MS] = ٣٠٠ أصلاً، فأي شكل عدّى الهدف بيتسجل SLOW في سجل الأخطاء بالاسم.
 */
object NavPerf {
    @Volatile private var tapAt = 0L
    @Volatile private var key = ""

    fun tap(shape: NavShape, dest: String) {
        tapAt = System.nanoTime()
        key = "nav:" + shape.name + ":" + dest
    }

    fun firstFrame() {
        val t = tapAt
        if (t == 0L) return
        tapAt = 0L
        Perf.record(key, (System.nanoTime() - t) / 1_000_000)
    }

}

/** عرض الشريط الجانبي اللي بيتحجز من المحتوى (هدف لمس ٤٨ + هامشين). */
fun navRailReserve(): Dp = dpx((DesignTokens.TOUCH_TARGET_DP + ZadIdentity.space(3) * 2).toFloat())

/** أيقونة عنصر الدوك بالمعنى: البحث بياخد عدسة، والإشارات بياخد علامة — [V2Icon.forSection]
 *  بيرجّع MUSHAF للاتنين (الاتنين في قسم المصحف)، وده صح للدرج ومش صح للدوك. */
private fun dockIcon(id: String): V2Icon = when (id) {
    "surahSearch" -> V2Icon.SEARCH
    "bookmarks" -> V2Icon.BOOKMARK
    "qibla" -> V2Icon.QIBLA
    "settings" -> V2Icon.SETTINGS
    "home" -> V2Icon.HOME
    else -> V2Icon.forSection(id) ?: V2Icon.HOME
}

/** أسماء مجموعات الدرج — من أيقونة القسم الموجودة أصلاً في [V2Icon.forSection]. */
private fun sectionLabel(kind: V2Icon): String = when (kind) {
    V2Icon.HOME -> "الرئيسية"
    V2Icon.MUSHAF -> "المصحف"
    V2Icon.AZKAR -> "الأذكار"
    V2Icon.BOOKS -> "المكتبة"
    V2Icon.SETTINGS -> "الإعدادات"
    V2Icon.TOOLS -> "أدوات"
    V2Icon.CALENDAR -> "التقويم"
    V2Icon.CLOCK -> "الوقت"
    V2Icon.QIBLA -> "القبلة"
    V2Icon.SEARCH -> "بحث"
    V2Icon.BOOKMARK -> "علامات"
    V2Icon.BELL -> "تنبيهات"
    V2Icon.HEART -> "مفضلة"
    V2Icon.INFO -> "تعريف"
    V2Icon.CHEVRON -> "المزيد"
    V2Icon.MOON -> "الليل"
}

/**
 * الشكل المختار لسمة، بكل ما بيحتاجه: الشريط العلوي (تبويبات) + التنقّل السفلي/الجانبي/الدرج.
 * التبويبات فوق بتترسم بـ[ZadNavTop] من `App()` قبل الشريط العلوي، والباقي هنا.
 */
@Composable
fun ZadNav(
    shape: NavShape,
    current: String?,
    defs: List<ScreenDef>,
    onPick: (String) -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier,
    startOpen: Boolean = false,
) {
    val pick: (String) -> Unit = { id ->
        NavPerf.tap(shape, id)
        onPick(id)
    }
    val home: () -> Unit = {
        NavPerf.tap(shape, "home")
        onHome()
    }
    when (shape) {
        // الشكل ١ = الدوك الموجود نفسه (أيقونة + اسم). تاجه chrome_dock_<id> زي ما هو.
        NavShape.DOCK_FULL -> ZadGlassDock(current ?: "home_root", onPick = pick, modifier = modifier)
        NavShape.DOCK_NAMES -> NavDockNames(current, pick, modifier)
        NavShape.DOCK_ICONS_LINE -> NavDockIconsLine(current, pick, modifier)
        NavShape.DOCK_CENTER -> NavDockCenter(current, pick, modifier)
        NavShape.DOCK_PILL -> NavDockPill(current, pick, modifier)
        NavShape.RAIL_RIGHT -> NavRailRight(current, pick, modifier)
        NavShape.DRAWER_FAB -> NavDrawerFab(current, defs, pick, home, modifier, startOpen)
        NavShape.TOP_TABS -> Unit
    }
}

/** تبويبات فوق: ٤ وجهات، خط تحت المختار بيتحرك بعرضه. */
@Composable
fun ZadNavTop(
    shape: NavShape,
    current: String?,
    onPick: (String) -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 2026-12-13: مؤشر الشريط العلوي حركة — سياسة واحدة من MotionSpec.
    val reduce = MotionSpec.LocalReduceMotion.current
    if (shape != NavShape.TOP_TABS) return
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val level = ZadChrome.levelFor(current ?: "home_root")
    Row(
        modifier.fillMaxWidth()
            .padding(horizontal = dpx(ZadIdentity.space(3)), vertical = dpx(ZadIdentity.space(1)))
            .zadGlass(level, 28, p.surface, p.primary)
            .padding(horizontal = dpx(ZadIdentity.space(1)), vertical = dpx(ZadIdentity.space(1)))
            .testTag("nav_tabs"),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NavShape.TAB_DESTS.forEach { (id, label) ->
            val on = id == current
            val lineW by animateDpAsState(
                targetValue = dpx((if (on) V2.Space.S3 else V2.Space.S1).toFloat()),
                animationSpec = MotionSpec.motionSpec(reduce, tween(ZadMotion.DUR_SLOW_MS, easing = ZadMotion.EASING)),
            )
            val lineA by animateFloatAsState(
                targetValue = if (on) 1f else 0f,
                animationSpec = MotionSpec.motionSpec(reduce, tween(ZadMotion.DUR_FAST_MS, easing = ZadMotion.EASING)),
            )
            Column(
                Modifier.weight(1f)
                    .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                    .zadClickable {
                        if (id == null) {
                            NavPerf.tap(shape, "home")
                            onHome()
                        } else {
                            NavPerf.tap(shape, id)
                            onPick(id)
                        }
                    }
                    .testTag("nav_tab_" + (id ?: "home")),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                V2Type(label, V2.Role.LABEL, if (on) p.primary else p.ink, textAlign = TextAlign.Center)
                Box(
                    Modifier.padding(top = dpx(V2.Space.S1.toFloat() / 2f))
                        .width(lineW)
                        .height(dpx(V2.Shape.HAIRLINE.toFloat() * 2f))
                        .background(p.primary.copy(alpha = lineA), RoundedCornerShape(dpx(V2.Shape.HAIRLINE.toFloat() * 2f)))
                )
            }
        }
    }
}

/** عنصر دوك بأيقونة v2 + اسم — مشترك بين الأشكال اللي بتحتاج أيقونة. */
@Composable
private fun NavIconItem(
    id: String,
    label: String,
    on: Boolean,
    sizeDp: Int,
    onPick: (String) -> Unit,
    tagSuffix: String,
) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    Column(
        Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
            .widthIn(min = dpx((DesignTokens.TOUCH_TARGET_DP + ZadIdentity.space(3)).toFloat()))
            .zadClickable { onPick(id) }
            .testTag("dock_" + id + "_" + tagSuffix),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        IconV2(dockIcon(id), if (on) p.primary else p.ink, desc = label, sizeDp = sizeDp)
        Box(
            Modifier.padding(top = dpx(V2.Space.S1.toFloat() / 2f))
                .width(dpx((if (on) V2.Space.S2 else V2.Space.S1).toFloat()))
                .height(dpx(V2.Shape.HAIRLINE.toFloat()))
                .background(if (on) p.primary else Color.Transparent)
        )
    }
}

/** الشكل ٢: أسماء بس بلا أيقونات. */
@Composable
private fun NavDockNames(current: String?, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val level = ZadChrome.levelFor(current ?: "home_root")
    Row(
        modifier.fillMaxWidth()
            .padding(horizontal = dpx(ZadIdentity.space(4)), vertical = dpx(ZadIdentity.space(2)))
            .zadGlass(level, 28, p.surface, p.primary)
            .padding(horizontal = dpx(ZadIdentity.space(1)), vertical = dpx(ZadIdentity.space(1)))
            .testTag("chrome_dock_names"),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ZadChrome.DOCK.forEach { item ->
            val on = item.id == current
            Box(
                Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                    .widthIn(min = dpx((DesignTokens.TOUCH_TARGET_DP + ZadIdentity.space(2)).toFloat()))
                    .zadClickable { onPick(item.id) }
                    .testTag("dock_" + item.id + "_names"),
                contentAlignment = Alignment.Center,
            ) {
                V2Type(item.label, V2.Role.LABEL, if (on) p.primary else p.ink, textAlign = TextAlign.Center)
            }
        }
    }
}

/** الشكل ٣: أيقونات بس، ومؤشر خط تحت المختار بيكبر ويصغر بحركة. */
@Composable
private fun NavDockIconsLine(current: String?, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val level = ZadChrome.levelFor(current ?: "home_root")
    Row(
        modifier.fillMaxWidth()
            .padding(horizontal = dpx(ZadIdentity.space(4)), vertical = dpx(ZadIdentity.space(2)))
            .zadGlass(level, 28, p.surface, p.primary)
            .padding(horizontal = dpx(ZadIdentity.space(1)), vertical = dpx(ZadIdentity.space(1)))
            .testTag("chrome_dock_icons"),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ZadChrome.DOCK.forEach { item ->
            NavIconItem(
                id = item.id,
                label = item.label,
                on = item.id == current,
                sizeDp = V2.Icon.SIZE_DP,
                onPick = onPick,
                tagSuffix = "icons",
            )
        }
    }
}

/** الشكل ٤: ٤ عناصر + زر مركزي بارز بيروح للمصحف (قرار مالك). */
@Composable
private fun NavDockCenter(current: String?, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val level = ZadChrome.levelFor(current ?: "home_root")
    val items = ZadChrome.DOCK
    Row(
        modifier.fillMaxWidth()
            .padding(horizontal = dpx(ZadIdentity.space(4)), vertical = dpx(ZadIdentity.space(2)))
            .zadGlass(level, 28, p.surface, p.primary)
            .padding(horizontal = dpx(ZadIdentity.space(1)), vertical = dpx(ZadIdentity.space(1)))
            .testTag("chrome_dock_center"),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.take(2).forEach { item ->
            NavIconItem(item.id, item.label, item.id == current, V2.Icon.SIZE_DP, onPick, "center")
        }
        // الزر المركزي: دائرة ذهبية بارزة، هدف لمس ٦٠dp. الضغط بيتحرك من zadClickable نفسه
        // (نفس حركة الدوك)، فمفيش حالة ضغط تانية بتتعارض معاه.
        Box(
            Modifier
                .size(dpx((DesignTokens.TOUCH_TARGET_DP + ZadIdentity.space(2)).toFloat()))
                .shadow(
                    elevation = dpx(V2.Space.S1.toFloat()),
                    shape = V2.Shape.pill(),
                    clip = false,
                    ambientColor = ThemeTokens.SHADOW.copy(alpha = 0.18f),
                    spotColor = ThemeTokens.SHADOW.copy(alpha = 0.18f),
                )
                .clip(V2.Shape.pill())
                .background(p.primary)
                .zadClickable { onPick("quran") }
                .testTag("nav_center_button"),
            contentAlignment = Alignment.Center,
        ) {
            IconV2(V2Icon.MUSHAF, p.onPrimary, desc = "افتح المصحف", sizeDp = V2.Icon.SIZE_DP)
        }
        items.drop(2).forEach { item ->
            NavIconItem(item.id, item.label, item.id == current, V2.Icon.SIZE_DP, onPick, "center")
        }
    }
}

/** الشكل ٥: حبة عائمة بهوامش جانبية وسفلية — مش ملتصقة بحرف الشاشة. */
@Composable
private fun NavDockPill(current: String?, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val level = ZadChrome.levelFor(current ?: "home_root")
    Row(
        modifier.fillMaxWidth()
            .padding(horizontal = dpx(ZadIdentity.space(4)))
            .padding(bottom = dpx(ZadIdentity.space(3)))
            .zadGlass(level, 999, p.surface, p.primary)
            .padding(horizontal = dpx(ZadIdentity.space(1)), vertical = dpx(ZadIdentity.space(1)))
            .testTag("chrome_dock_pill"),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ZadChrome.DOCK.forEach { item ->
            NavIconItem(item.id, item.label, item.id == current, V2.Icon.SIZE_DP, onPick, "pill")
        }
    }
}

/** الشكل ٦: شريط جانبي على الحرف الأيمن (RTL)، عمودي، بيحجز عرضه من المحتوى. */
@Composable
private fun NavRailRight(current: String?, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val level = ZadChrome.levelFor(current ?: "home_root")
    Column(
        modifier.fillMaxHeight()
            .width(navRailReserve())
            .padding(vertical = dpx(ZadIdentity.space(3)))
            .zadGlass(level, 999, p.surface, p.primary)
            .padding(vertical = dpx(ZadIdentity.space(2)))
            .testTag("nav_rail"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        ZadChrome.DOCK.forEach { item ->
            NavIconItem(item.id, item.label, item.id == current, V2.Icon.SIZE_DP, onPick, "rail")
        }
    }
}

/** الشكل ٧: زر عائم + درج بيفتح من اليمين فيه الـ٨٧ شاشة مقسّمة بمجموعة الأيقونة. */
@Composable
private fun NavDrawerFab(
    current: String?,
    defs: List<ScreenDef>,
    onPick: (String) -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier,
    startOpen: Boolean = false,
) {
    // 2026-12-13: دخول/خروج الدرج حركة — بيحترم «تقليل الحركة».
    val reduce = MotionSpec.LocalReduceMotion.current
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val level = ZadChrome.levelFor(current ?: "home_root")
    // startOpen: للاختبار والمعاينة بس — بيفتح الدرج من غير لمس، عشان اللقطة تبان.
    var open by remember { mutableStateOf(startOpen) }
    // زر الرجوع بيتقفل من الـscrim أو من زر الإغلاق؛ مفيش BackHandler هنا عشان الملف يفضل قابل للترجمة
    // على JVM (نفس سبب عدم استيراد activity-compose). الرجوع بيتعالج في App() لو احتجناه.
    val groups = remember(defs) {
        defs.groupBy { V2Icon.forSection(it.id) ?: V2Icon.TOOLS }
            .toList()
            .sortedBy { sectionLabel(it.first) }
    }
    Box(modifier.fillMaxSize()) {
        // الزر العائم: نفس قياس الزر المركزي، على الحرف السفلي.
        Box(
            Modifier.align(Alignment.BottomEnd)
                .padding(dpx(ZadIdentity.space(4)))
                .size(dpx((DesignTokens.TOUCH_TARGET_DP + ZadIdentity.space(2)).toFloat()))
                .shadow(
                    elevation = dpx(V2.Space.S2.toFloat()),
                    shape = V2.Shape.pill(),
                    clip = false,
                    ambientColor = ThemeTokens.SHADOW.copy(alpha = 0.20f),
                    spotColor = ThemeTokens.SHADOW.copy(alpha = 0.20f),
                )
                .clip(V2.Shape.pill())
                .background(p.primary)
                .zadClickable { open = true }
                .testTag("nav_fab"),
            contentAlignment = Alignment.Center,
        ) {
            IconV2(V2Icon.TOOLS, p.onPrimary, desc = "افتح الأدوات", sizeDp = V2.Icon.SIZE_DP)
        }

        // الحجاب: بيقفل الدرج باللمس عليه، وبيمنع الوصول للمحتوى وراه.
        AnimatedVisibility(
            visible = open,
            enter = MotionSpec.motionEnter(reduce, androidx.compose.animation.fadeIn(tween(ZadMotion.DUR_FAST_MS))),
            exit = MotionSpec.motionExit(reduce, androidx.compose.animation.fadeOut(tween(ZadMotion.DUR_FAST_MS))),
        ) {
            Box(
                Modifier.fillMaxSize()
                    .background(ThemeTokens.SHADOW.copy(alpha = 0.42f))
                    .zadClickable { open = false }
                    .testTag("nav_drawer_scrim")
            )
        }

        AnimatedVisibility(
            visible = open,
            enter = MotionSpec.motionEnter(reduce, slideInHorizontally(tween(ZadMotion.DUR_SLOW_MS, easing = ZadMotion.EASING)) { it }),
            exit = MotionSpec.motionExit(reduce, slideOutHorizontally(tween(ZadMotion.DUR_SLOW_MS, easing = ZadMotion.EASING)) { it }),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
                Column(
                    // قاعدة مصمتة بلون الصفحة تحت الزجاج: الدرج مودال، مش سطح عائم — مش سايبه يعتمد
                    // على التمويه عشان يفصل عن المحتوى (اتشاف في الرندر: نص المحتوى بيبان من وراه).
                    Modifier.fillMaxWidth(0.84f).fillMaxHeight()
                        .background(p.page)
                        .zadGlass(level, 28, p.surface, p.primary)
                        .padding(dpx(ZadIdentity.space(3)))
                        .testTag("nav_drawer")
                ) {
                    V2Type("كل الشاشات", V2.Role.H2, p.ink)
                    Box(
                        Modifier.padding(top = dpx(V2.Space.S2.toFloat()))
                            .fillMaxWidth()
                            .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                            .zadClickable { open = false; onHome() }
                            .testTag("nav_drawer_home"),
                        contentAlignment = Alignment.CenterStart,
                    ) { V2Type("الرئيسية", V2.Role.LABEL, p.primary) }
                    // weight مش fillMaxSize: fillMaxSize جوه Column بياخد طول الأب كله فبيطلع فوق
                    // العناوين اللي قبله (بان في الرندر: اسم المجموعة فوق أول عنصر).
                    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                        groups.forEach { (kind, list) ->
                            // عنوان المجموعة بيتشال لو أول عنصر جوّاها بيقول نفس الكلام: «أدوات» فوق
                            // «أدوات» كان نص مكرر متتالي في الرندر (لقطة ٢٧). صفر تكرار متتالي.
                            if (sectionLabel(kind) != list.firstOrNull()?.title) {
                                item(key = "h_" + kind.name) {
                                    V2Type(
                                        sectionLabel(kind),
                                        V2.Role.LABEL, p.primary,
                                        modifier = Modifier.padding(top = dpx(V2.Space.S2.toFloat()), bottom = dpx(V2.Space.S1.toFloat())),
                                    )
                                }
                            }
                            items(list, key = { it.id }) { def ->
                                Box(
                                    Modifier.fillMaxWidth()
                                        .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                                        .zadClickable { open = false; onPick(def.id) }
                                        .testTag("nav_drawer_" + def.id),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    V2Type(
                                        def.title,
                                        V2.Role.BODY,
                                        if (def.id == current) p.primary else p.ink,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
