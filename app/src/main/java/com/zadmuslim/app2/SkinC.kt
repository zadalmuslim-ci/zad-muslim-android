/* © زاد المسلم · 2026 — اتجاه ج: «مصحف حقيقي» · تنفيذ بميزان أبل (مسودة اختيار) */
package com.zadmuslim.app2

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp

/**
 * اتجاه ج — «مصحف حقيقي»، والتنفيذ بميزان أبل: المحتوى هو البطل، والزخرفة لمسة واحدة (خط ذهبي رفيع
 * أو نجمة صغيرة)، مفيش إطار حوالين كل عنصر ومفيش خلفية مزخرفة.
 *
 * **كل رقم في الملف ده من التوكنز.** المسافات من [DesignTokens.SPACE]، المقاسات من
 * [DesignTokens.TYPE_A]/[TYPE_WEIGHT_A] (سبعة أدوار)، الأنصاف من [DesignTokens.RADIUS_ALLOWED]،
 * اللمس من [DesignTokens.TOUCH_TARGET_DP]، والظل من [DesignTokens.SHADOW_ELEVATION_IDLE] —
 * ظل واحد في التطبيق كله. صفر رقم مسافة مكتوب بالإيد.
 *
 * **النص القرآني مش هنا:** شاشة المصحف بتستقبل صفحة مطبوعة ([ImageBitmap]) وبتعرضها `Fit` بلا أي
 * إطار أو زخرفة فوقها، والشريطين برّه الصورة.
 *
 * **الخطوط مش هنا كمان:** الشاشة بتاخد [SkinCFonts] من اللي بيرسم (التطبيق بياخدها من [AppFont]،
 * والرندر بياخدها من نفس ملفات `assets/fonts`). الملف ده بلا أي API خاص بسطح واحد، فبيترجم في
 * التطبيق وفي الرندر بنفس البايت.
 */
object SkinC {

    /** ألوان الاتجاه بس. المقاسات والأدوار من التوكنز. */
    class Pal(
        val paper: Color, val paperEdge: Color, val ink: Color, val inkSoft: Color,
        val gold: Color, val goldSoft: Color, val lapis: Color, val bg: Color, val surface: Color,
    )

    /**
     * 2026-12-12 (قرار المالك): اللوحة بقت من الثيم المختار، مش من لوحتين ثابتتين.
     *
     * قبل كده كانت `if (dark) night else day` — يعني ٣٧ ثيم معروضين في شاشة السمات و**لوحتين** بس
     * بيوصلوا للي بيترسم. المستخدم بيختار «فضة» ويلاقي النص زي ما هو. اللوحتين اتشالوا: صفر مرجع
     * ليهم في الشجرة كلها.
     *
     * كل لون من [Theme22Material.active()]، والتباين بيتحسب بـ[Themes22.inkOn] (بحث ثنائي على ٢٤ خطوة)
     * مش بالعين: الحبر بحد ٤٫٥:١، والخفيف والذهبي بحد ٣:١.
     */
    fun pal(dark: Boolean): Pal = fromTheme(Theme22Material.active())

    fun fromTheme(t: Themes22.Theme22): Pal = Pal(
        paper = hex(t.bgTop), paperEdge = hex(t.bgBottom),
        ink = hex(Themes22.inkOn(t.text, t.background, 4.5)),
        inkSoft = hex(Themes22.inkOn(t.text, t.background, 3.0)),
        gold = hex(Themes22.inkOn(t.primary, t.background, 3.0)),
        goldSoft = hex(t.accent), lapis = hex(t.blob),
        bg = hex(t.background), surface = hex(t.surface),
    )

    private fun hex(h: String): Color = Color(android.graphics.Color.parseColor(h))

    /**
     * لوحة (ج) بنوع [ZadIdentity.Palette] — عشان أي شاشة قايمة تاخد ألوان (ج) بسطر واحد
     * (`val p = skinCPalette(dark)`) بدل ما تتكتب من الأول. الحساب مش مكتوب بالإيد:
     * التباينات بتتحسب بـ[V2.contrast]، والحد بيتخلط على الأرضية بنسبة [DesignTokens.DIVIDER_ALPHA].
     *
     * **ليه نص الحبر على الذهبي مش أبيض:** أبيض على #B4883B = ٣٫٢٢:١، وتحت حد النص الصغير (٤٫٥)؛
     * وحبر (ج) على نفس الذهبي = ٥٫٣٩:١. فالذهبي بيتفضل كتلة، والنص اللي فوقه حبر.
     */
    fun skinCPalette(dark: Boolean): ZadIdentity.Palette {
        val s = pal(dark)
        fun mix(fg: Color, bg: Color, a: Float): Color = Color(
            red = fg.red * a + bg.red * (1f - a),
            green = fg.green * a + bg.green * (1f - a),
            blue = fg.blue * a + bg.blue * (1f - a),
        )
        fun hex(c: Color) = v2Hex(c)
        val ground = s.bg
        val border = mix(s.ink, s.bg, DesignTokens.DIVIDER_ALPHA)
        return ZadIdentity.Palette(
            ZadIdentity.Roles(
                page = hex(s.bg),
                surface = hex(s.surface),
                raised = hex(s.surface),
                ink = hex(s.ink),
                inkMuted = hex(s.inkSoft),
                primary = hex(s.gold),
                onPrimary = hex(s.ink),
                border = hex(border),
                ground = hex(ground),
                inkContrast = V2.contrast(s.ink, ground),
                mutedContrast = V2.contrast(s.inkSoft, ground),
                primaryContrast = V2.contrast(s.gold, ground),
                borderContrast = V2.contrast(border, ground),
                mutedAlpha = 1f,
                raiseContrast = V2.contrast(s.ink, s.surface),
            )
        )
    }

    // ============================== الأدوار السبعة ==============================

    enum class Role { CAPTION, LABEL, BODY, TITLE, HEADLINE, DISPLAY, QURAN }

    fun sizeSp(r: Role): Float = DesignTokens.TYPE_A[r.ordinal * 2]
    fun lineSp(r: Role): Float = DesignTokens.TYPE_A[r.ordinal * 2 + 1]
    fun weight(r: Role): Int = DesignTokens.TYPE_WEIGHT_A[r.ordinal]

    /**
     * ستايل الدور. ارتفاع السطر من التوكنز، والتوسيط في الصندوق (Center) بلا تشذيب (None) لأن
     * ارتفاع سطر أقل من ارتفاع الخط بيطلّع الحروف فوق صندوقها فبتتقص من فوق.
     */
    fun style(r: Role, color: Color, fonts: SkinCFonts): TextStyle = TextStyle(
        color = color,
        fontSize = spx(sizeSp(r)),
        lineHeight = spx(lineSp(r)),
        fontWeight = FontWeight(weight(r)),
        fontFamily = if (weight(r) >= 600) fonts.bold else fonts.regular,
        lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
            androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
            androidx.compose.ui.text.style.LineHeightStyle.Trim.None,
        ),
    )

    // ============================== الشبكة ==============================

    /** درجات السلّم بإسمها — الشاشة بتقول `S.g16` مش ١٦. */
    object S {
        val g2: Dp = dpx(DesignTokens.SPACE[0].toFloat())
        val g4: Dp = dpx(DesignTokens.SPACE[1].toFloat())
        val g6: Dp = dpx(DesignTokens.SPACE[2].toFloat())
        val g8: Dp = dpx(DesignTokens.SPACE[3].toFloat())
        val g12: Dp = dpx(DesignTokens.SPACE[4].toFloat())
        val g16: Dp = dpx(DesignTokens.SPACE[5].toFloat())
        val g20: Dp = dpx(DesignTokens.SPACE[6].toFloat())
        val g24: Dp = dpx(DesignTokens.SPACE[7].toFloat())
        val g32: Dp = dpx(DesignTokens.SPACE[8].toFloat())
        val g40: Dp = dpx(DesignTokens.SPACE[9].toFloat())
        val g48: Dp = dpx(DesignTokens.SPACE[10].toFloat())
        /** هامش الشاشة رقم واحد، وبين المجموعتين، واللمس، والدوك. */
        val gutter: Dp = dpx(DesignTokens.SPACE_GUTTER.toFloat())
        val group: Dp = dpx(DesignTokens.SPACE_GROUP.toFloat())
        val touch: Dp = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())
        val rowIcon: Dp = dpx(DesignTokens.ROW_ICON_DP)
        val inlineIcon: Dp = dpx(DesignTokens.ICON_INLINE_DP)
        val dock: Dp = dpx(DesignTokens.NAV_PILL_HEIGHT.toFloat())
        val divider: Dp = dpx(DesignTokens.DIVIDER_DP)
        val hairline: Dp = dpx(DesignTokens.HAIRLINE_DP)
    }

    object R {
        private fun r(i: Int): Dp = dpx(DesignTokens.RADIUS_ALLOWED[i].toFloat())
        val page: Dp = r(0)
        val chip: Dp = r(0)
        val iconSquare: Dp = r(1)
        val button: Dp = r(2)
        val card: Dp = r(3)
        fun shape(dp: Dp) = RoundedCornerShape(dp)
    }

    /** الظل الواحد. مفيش ظل تاني بأرقام تانية في أي شاشة. */
    fun Modifier.skinCard(p: Pal, pressed: Boolean = false): Modifier =
        shadow(
            elevation = dpx(
                (if (pressed) DesignTokens.SHADOW_ELEVATION_PRESSED else DesignTokens.SHADOW_ELEVATION_IDLE).toFloat(),
            ),
            shape = RoundedCornerShape(R.card),
            clip = false,
        ).clip(RoundedCornerShape(R.card)).background(p.surface)

    /**
     * ضغط: العنصر بينزل [DesignTokens.PRESS_DROP_DP] ويصغر ١٪ في [DesignTokens.PRESS_DOWN_MS].
     * الحركة قابلة للمقاطعة (حالة مش تسلسل)، ومفيش fade كحل عام.
     */
    @Composable
    fun Modifier.skinPress(onClick: () -> Unit): Modifier {
        val src = remember { MutableInteractionSource() }
        val down by src.collectIsPressedAsState()
        val t by animateFloatAsState(
            targetValue = if (down) 1f else 0f,
            animationSpec = tween(DesignTokens.PRESS_DOWN_MS, easing = ZadMotion.EASING),
            label = "press",
        )
        return this
            .graphicsLayer {
                translationY = DesignTokens.PRESS_DROP_DP * t
                val sc = 1f - 0.01f * t
                scaleX = sc
                scaleY = sc
            }
            .clickable(interactionSource = src, indication = LocalIndication.current, onClick = onClick)
            .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
    }

    fun num(n: Int): String = n.toString().map {
        if (it in '0'..'9') "\u0660\u0661\u0662\u0663\u0664\u0665\u0666\u0667\u0668\u0669"[it - '0'] else it
    }.joinToString("")

    // ============================== مكوّنات مشتركة ==============================

    /** عنوان قسم: دور TITLE، ومعه سطر ذهبي رفيع واحد — الزخرفة لمسة مش إطار. */
    @Composable
    fun SectionTitle(text: String, p: Pal, fonts: SkinCFonts, accent: Boolean = true) {
        Column {
            Text(text, style = style(Role.TITLE, p.ink, fonts), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (accent) {
                Spacer(Modifier.height(S.g6))
                Box(Modifier.width(S.g24).height(S.hairline).background(p.gold))
            }
        }
    }

    @Composable
    fun Hairline(p: Pal) {
        Box(Modifier.fillMaxWidth().height(S.divider).background(p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA)))
    }

    /** صف واحد: أيقونة في مربّع هادى + نص + سهم. أقل ارتفاع ٤٨، والفاصل بيفصل (مفيش مسافة جوّه المجموعة). */
    @Composable
    fun SkinRow(
        icon: VIcon,
        title: String,
        meta: String,
        p: Pal,
        fonts: SkinCFonts,
        dense: Boolean = false,
        onClick: () -> Unit = {},
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(S.touch).skinPress(onClick)
                .padding(vertical = if (dense) dpx(DesignTokens.SPACE_IN_GROUP.toFloat()) else S.g8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).clip(RoundedCornerShape(R.iconSquare))
                    .background(p.gold.copy(alpha = DesignTokens.ICON_SLOT_TINT_ALPHA)),
                contentAlignment = Alignment.Center,
            ) { Icon(ZadVectors.of(icon), null, Modifier.size(S.rowIcon), tint = p.gold) }
            Spacer(Modifier.width(S.g16))
            Column(Modifier.weight(1f)) {
                Text(title, style = style(Role.BODY, p.ink, fonts), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (meta.isNotEmpty()) {
                    Spacer(Modifier.height(S.g2))
                    Text(meta, style = style(Role.CAPTION, p.inkSoft, fonts), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(S.g8))
            Icon(ZadVectors.of(VIcon.CHEVRON), null, Modifier.size(S.inlineIcon), tint = p.inkSoft)
        }
    }

    /** الدوك: ٤٨ ثابت، ٥ عناصر، النشط بلون ذهبي وخط رفيع تحته. */
    @Composable
    fun SkinDock(labels: List<String>, icons: List<VIcon>, active: Int, p: Pal, fonts: SkinCFonts, onTap: (Int) -> Unit = {}) {
        Row(Modifier.fillMaxWidth().height(S.dock), verticalAlignment = Alignment.CenterVertically) {
            labels.forEachIndexed { i, label ->
                val on = i == active
                val tint = if (on) p.gold else p.inkSoft
                Column(
                    Modifier.weight(1f).fillMaxSize().skinPress { onTap(i) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(ZadVectors.of(icons[i]), null, Modifier.size(S.rowIcon), tint = tint)
                    Spacer(Modifier.height(S.g2))
                    Text(
                        label,
                        style = style(Role.CAPTION, tint, fonts),
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(S.g4))
                    Box(
                        Modifier.width(S.g16).height(dpx(DesignTokens.DIVIDER_DP)).background(
                            if (on) p.gold else Color.Transparent,
                        ),
                    )
                }
            }
        }
    }

    // ============================== ١) الرئيسية ==============================

    /**
     * الرئيسية: المحتوى بطل. عنوان الصفحة (HEADLINE) · الصلاة القادمة (DISPLAY) · مواقيت اليوم كأعمدة
     * بفاصل رفيع مش بلاطات · متابعة القراءة صف واحد · الأذكار صفوف · الورد شريط تقدّم.
     */
    @Composable
    fun SkinCHome(
        dark: Boolean,
        fonts: SkinCFonts,
        date: String,
        title: String,
        subtitle: String,
        nextLabel: String,
        nextName: String,
        nextTime: String,
        nextRemaining: String,
        prayers: List<Pair<String, String>>,
        prayersTitle: String,
        continueTitle: String,
        continueBook: String,
        continueMeta: String,
        azkarTitle: String,
        azkar: List<Pair<String, String>>,
        wirdTitle: String,
        wirdDone: Int,
        wirdTotal: Int,
        dockLabels: List<String>,
        dockIcons: List<VIcon>,
        dockActive: Int,
    ) {
        val p = pal(dark)
        Column(Modifier.fillMaxSize().background(p.bg).padding(horizontal = S.gutter)) {
            Spacer(Modifier.height(S.g24))
            Text(date, style = style(Role.CAPTION, p.inkSoft, fonts))
            Spacer(Modifier.height(S.g6))
            Text(title, style = style(Role.HEADLINE, p.ink, fonts), maxLines = 1)
            Spacer(Modifier.height(S.g4))
            Text(subtitle, style = style(Role.CAPTION, p.inkSoft, fonts), maxLines = 1)

            Spacer(Modifier.height(S.g20))
            // البطل: الصلاة القادمة — رقم كبير ومعه اسمه، مش بلاطة وسط بلاطات.
            Row(verticalAlignment = Alignment.Bottom) {
                Text(nextTime, style = style(Role.DISPLAY, p.ink, fonts), maxLines = 1)
                Spacer(Modifier.width(S.g12))
                Column(Modifier.padding(bottom = S.g6)) {
                    Text(nextLabel, style = style(Role.CAPTION, p.inkSoft, fonts), maxLines = 1)
                    Spacer(Modifier.height(S.g2))
                    Text(nextName + " · " + nextRemaining, style = style(Role.LABEL, p.ink, fonts), maxLines = 1)
                }
            }
            Spacer(Modifier.height(S.g8))
            Box(Modifier.width(S.g40).height(S.hairline).background(p.gold))

            Spacer(Modifier.height(S.g20))
            SectionTitle(prayersTitle, p, fonts)
            Spacer(Modifier.height(S.g8))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                prayers.forEachIndexed { i, pr ->
                    if (i > 0) Box(Modifier.width(S.divider).height(S.g32).background(p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA)))
                    Column(
                        Modifier.weight(1f).heightIn(S.touch),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(pr.first, style = style(Role.CAPTION, p.inkSoft, fonts), maxLines = 1)
                        Spacer(Modifier.height(S.g4))
                        Text(pr.second, style = style(Role.LABEL, p.ink, fonts), maxLines = 1)
                    }
                }
            }

            Spacer(Modifier.height(S.g20))
            SectionTitle(continueTitle, p, fonts)
            Spacer(Modifier.height(S.g6))
            Row(
                Modifier.fillMaxWidth().heightIn(S.touch).skinPress {}.padding(vertical = S.g8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).clip(RoundedCornerShape(R.iconSquare))
                        .background(p.gold.copy(alpha = DesignTokens.ICON_SLOT_TINT_ALPHA)),
                    contentAlignment = Alignment.Center,
                ) { Icon(ZadVectors.of(VIcon.MUSHAF), null, Modifier.size(S.rowIcon), tint = p.gold) }
                Spacer(Modifier.width(S.g16))
                Column(Modifier.weight(1f)) {
                    Text(continueBook, style = style(Role.BODY, p.ink, fonts), maxLines = 1)
                    Spacer(Modifier.height(S.g2))
                    Text(continueMeta, style = style(Role.CAPTION, p.inkSoft, fonts), maxLines = 1)
                }
                Icon(ZadVectors.of(VIcon.CHEVRON), null, Modifier.size(S.inlineIcon), tint = p.inkSoft)
            }
            Hairline(p)

            Spacer(Modifier.height(S.g20))
            SectionTitle(azkarTitle, p, fonts)
            Spacer(Modifier.height(S.g2))
            azkar.forEachIndexed { i, a ->
                SkinRow(if (i == 0) VIcon.AZKAR else if (i == 1) VIcon.MOON else VIcon.HEART, a.first, a.second, p, fonts)
                if (i < azkar.size - 1) Hairline(p)
            }

            Spacer(Modifier.height(S.g16))
            // الورد: شريط تقدّم رفيع بدل بلاطة.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(wirdTitle, style = style(Role.LABEL, p.ink, fonts), maxLines = 1)
                Spacer(Modifier.weight(1f))
                Text(num(wirdDone) + " / " + num(wirdTotal), style = style(Role.CAPTION, p.inkSoft, fonts), maxLines = 1)
            }
            Spacer(Modifier.height(S.g8))
            Box(Modifier.fillMaxWidth().height(dpx(DesignTokens.DIVIDER_DP)).background(p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA))) {
                Box(
                    Modifier.fillMaxWidth(if (wirdTotal <= 0) 0f else wirdDone.toFloat() / wirdTotal.toFloat())
                        .height(dpx(DesignTokens.DIVIDER_DP)).background(p.gold),
                )
            }

            Spacer(Modifier.weight(1f))
            SkinDock(dockLabels, dockIcons, dockActive, p, fonts)
            Spacer(Modifier.height(S.g8))
        }
    }

    // ============================== ٢) المكتبة ==============================

    @Composable
    fun SkinCLibrary(
        dark: Boolean,
        fonts: SkinCFonts,
        title: String,
        countLabel: String,
        searchHint: String,
        chips: List<String>,
        chipActive: Int,
        listTitle: String,
        books: List<Triple<String, String, String>>,
        dockLabels: List<String>,
        dockIcons: List<VIcon>,
        dockActive: Int,
    ) {
        val p = pal(dark)
        Column(Modifier.fillMaxSize().background(p.bg).padding(horizontal = S.gutter)) {
            Spacer(Modifier.height(S.g24))
            Text(countLabel, style = style(Role.CAPTION, p.inkSoft, fonts))
            Spacer(Modifier.height(S.g6))
            Text(title, style = style(Role.HEADLINE, p.ink, fonts), maxLines = 1)

            Spacer(Modifier.height(S.g16))
            // حقل بحث: ارتفاع ٤٨ (لمس)، نصف قطر ٨، سطح هادى، بلا حد.
            Row(
                Modifier.fillMaxWidth().height(S.touch).clip(RoundedCornerShape(R.chip)).background(p.surface)
                    .padding(horizontal = S.g16),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(ZadVectors.of(VIcon.SEARCH), null, Modifier.size(S.inlineIcon), tint = p.inkSoft)
                Spacer(Modifier.width(S.g8))
                Text(searchHint, style = style(Role.BODY, p.inkSoft, fonts), maxLines = 1)
            }

            Spacer(Modifier.height(S.g16))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                chips.forEachIndexed { i, c ->
                    if (i > 0) Spacer(Modifier.width(S.g8))
                    val on = i == chipActive
                    Box(
                        Modifier.weight(1f).height(S.touch).clip(RoundedCornerShape(R.chip))
                            .background(if (on) p.gold else p.surface).skinPress {},
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(c, style = style(Role.CAPTION, if (on) p.bg else p.inkSoft, fonts), maxLines = 1)
                    }
                }
            }

            Spacer(Modifier.height(S.g20))
            SectionTitle(listTitle, p, fonts)
            Spacer(Modifier.height(S.g8))
            books.forEachIndexed { i, b ->
                Row(
                    Modifier.fillMaxWidth().heightIn(S.touch).skinPress {}.padding(vertical = S.g8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(b.first, style = style(Role.BODY, p.ink, fonts), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(S.g2))
                        Text(b.second, style = style(Role.CAPTION, p.inkSoft, fonts), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(b.third, style = style(Role.CAPTION, p.inkSoft, fonts), maxLines = 1)
                    Spacer(Modifier.width(S.g8))
                    Icon(ZadVectors.of(VIcon.CHEVRON), null, Modifier.size(S.inlineIcon), tint = p.inkSoft)
                }
                if (i < books.size - 1) Hairline(p)
            }

            Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(dpx(DesignTokens.DOCK_GAP_DP)))
            SkinDock(dockLabels, dockIcons, dockActive, p, fonts)
            Spacer(Modifier.height(S.g8))
        }
    }

    // ============================== ٣) المصحف ==============================

    /**
     * المصحف: الصفحة المطبوعة هي الشاشة. `contentScale = Fit`، بلا إطار ولا زخرفة فوقها، والشريطين
     * (علوي/سفلي) برّه الصورة. الهامش الداخلي للورقة مش فراغ ميت — ده مطبوع.
     */
    @Composable
    fun SkinCMushafImage(
        dark: Boolean,
        fonts: SkinCFonts,
        surahName: String,
        juzLabel: String,
        pageNo: Int,
        page: ImageBitmap?,
        progress: Float,
    ) {
        val p = pal(dark)
        Column(Modifier.fillMaxSize().background(p.bg)) {
            Spacer(Modifier.height(S.g8))
            Row(
                Modifier.fillMaxWidth().height(S.touch).padding(horizontal = S.gutter),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(ZadVectors.of(VIcon.BACK), null, Modifier.size(S.rowIcon), tint = p.ink)
                Spacer(Modifier.width(S.g12))
                Text(surahName, style = style(Role.TITLE, p.ink, fonts), maxLines = 1, modifier = Modifier.weight(1f))
                Text(juzLabel, style = style(Role.CAPTION, p.inkSoft, fonts), maxLines = 1)
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                if (page != null) {
                    Image(
                        bitmap = page,
                        contentDescription = "صفحة المصحف",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                } else {
                    Text("…", style = style(Role.BODY, p.inkSoft, fonts))
                }
            }
            Spacer(Modifier.height(S.g8))
            Row(
                Modifier.fillMaxWidth().height(S.touch).padding(horizontal = S.gutter),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.weight(1f).height(dpx(DesignTokens.DIVIDER_DP))
                        .background(p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA)),
                ) {
                    Box(
                        Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(dpx(DesignTokens.DIVIDER_DP))
                            .background(p.gold),
                    )
                }
                Spacer(Modifier.width(S.g12))
                Text(num(pageNo), style = style(Role.LABEL, p.ink, fonts), maxLines = 1)
            }
            Spacer(Modifier.height(S.g8))
        }
    }
    // ============================== ٤) الإعدادات ==============================

    /**
     * أنواع المعاينة: كل طريقة قراءة ليها **معاينة حقيقية** — سطر من النص بخطّه الفعلي وبالعلاج
     * الفعلي، مش اسم الطريقة وبس.
     */
    enum class Preview { DUAL, THEME, SIZE, RULER, AUDIO, NOTE, HIFZ }

    /**
     * سطر معاينة. النص جاي كمعامل (مش مكتوب هنا): الشاشة بترسم، مش بتروي.
     * [gold] بيذهّب أول كلمة (تتبّع الصوت) · [dimRest] بيفتّل باقي السطر (الحفظ بالتبصير) ·
     * [ruler] بيرسم مسطرة ورا السطر.
     */
    @Composable
    fun MiniLine(
        sample: String,
        p: Pal,
        fonts: SkinCFonts,
        gold: Boolean = false,
        dimRest: Boolean = false,
        ruler: Boolean = false,
    ) {
        val st = style(Role.CAPTION, p.ink, fonts).copy(fontFamily = fonts.quran ?: fonts.regular)
        val head = sample.trim().split(" ").firstOrNull() ?: sample
        val tail = sample.trim().removePrefix(head).trim()
        val line = buildAnnotatedString {
            if (gold || dimRest) {
                withStyle(SpanStyle(color = if (gold) p.gold else p.ink)) { append(head) }
                if (tail.isNotEmpty()) {
                    append(" ")
                    withStyle(SpanStyle(color = if (dimRest) p.ink.copy(alpha = DesignTokens.MUTED_INK_ALPHA) else p.ink)) {
                        append(tail)
                    }
                }
            } else {
                append(sample)
            }
        }
        Box(Modifier.fillMaxWidth()) {
            if (ruler) {
                Box(
                    Modifier.matchParentSize().height(S.g20).align(Alignment.CenterStart)
                        .background(p.gold.copy(alpha = DesignTokens.ICON_SLOT_TINT_ALPHA)),
                )
            }
            Text(line, style = st, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    /** صف طريقة قراءة: الاسم + المعاينة الحقيقية تحته. أقل ارتفاع ٤٨، والفاصل بيفصل. */
    @Composable
    fun ReadingRow(
        label: String,
        preview: Preview,
        sample: String,
        explain: String,
        p: Pal,
        fonts: SkinCFonts,
        onClick: () -> Unit = {},
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(S.touch).skinPress(onClick)
                .padding(horizontal = S.g16, vertical = S.g4),
        ) {
            Text(label, style = style(Role.LABEL, p.ink, fonts), maxLines = 1)
            Spacer(Modifier.height(S.g2))
            when (preview) {
                Preview.DUAL -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { MiniLine(sample, p, fonts) }
                    Spacer(Modifier.width(S.g8))
                    Box(Modifier.weight(1f)) {
                        Text(
                            explain,
                            style = style(Role.CAPTION, p.ink.copy(alpha = DesignTokens.MUTED_INK_ALPHA), fonts),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Preview.THEME -> Row(verticalAlignment = Alignment.CenterVertically) {
                    listOf(day, night).forEach { q ->
                        Box(
                            Modifier.size(S.g20).clip(RoundedCornerShape(R.chip)).background(q.paper)
                                .border(dpx(DesignTokens.DIVIDER_DP), p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA), RoundedCornerShape(R.chip)),
                        ) {
                            Box(
                                Modifier.align(Alignment.Center).width(S.g12).height(dpx(DesignTokens.DIVIDER_DP))
                                    .background(q.ink),
                            )
                        }
                        Spacer(Modifier.width(S.g6))
                    }
                    Box(
                        Modifier.size(S.g20).clip(RoundedCornerShape(R.chip)).background(day.ink)
                            .border(dpx(DesignTokens.DIVIDER_DP), p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA), RoundedCornerShape(R.chip)),
                    ) {
                        Box(
                            Modifier.align(Alignment.Center).width(S.g12).height(dpx(DesignTokens.DIVIDER_DP))
                                .background(day.paper),
                        )
                    }
                    Spacer(Modifier.width(S.g6))
                    Box(
                        Modifier.size(S.g20).clip(RoundedCornerShape(R.chip)).background(night.bg)
                            .border(dpx(DesignTokens.DIVIDER_DP), p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA), RoundedCornerShape(R.chip)),
                    ) {
                        Box(
                            Modifier.align(Alignment.Center).width(S.g12).height(dpx(DesignTokens.DIVIDER_DP))
                                .background(night.ink),
                        )
                    }
                }
                Preview.SIZE -> Row(verticalAlignment = Alignment.Bottom) {
                    Text("أ", style = style(Role.CAPTION, p.ink, fonts))
                    Spacer(Modifier.width(S.g8))
                    Text("أ", style = style(Role.BODY, p.ink, fonts))
                    Spacer(Modifier.width(S.g8))
                    Text("أ", style = style(Role.TITLE, p.gold, fonts))
                }
                Preview.RULER -> MiniLine(sample, p, fonts, ruler = true)
                Preview.AUDIO -> MiniLine(sample, p, fonts, gold = true)
                Preview.NOTE -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { MiniLine(sample, p, fonts) }
                    Spacer(Modifier.width(S.g8))
                    Icon(ZadVectors.of(VIcon.INFO), null, Modifier.size(S.inlineIcon), tint = p.gold)
                }
                Preview.HIFZ -> MiniLine(sample, p, fonts, dimRest = true)
            }
        }
    }

    /**
     * الإعدادات: مجموعات بأسماء، وكل مجموعة بنفس المسافة والعنوان. **طرق القراءة أول مجموعة**
     * وعليها أيقونتها المميزة وبطاقتها، لأنها الأهم عند محمد. باقي المجموعات بطاقة تانية بنفس الشكل.
     */
    @Composable
    fun SkinCSettings(
        dark: Boolean,
        fonts: SkinCFonts,
        title: String,
        caption: String,
        readingTitle: String,
        sample: String,
        explain: String,
        modes: List<Pair<String, Preview>>,
        groups: List<Triple<String, String, VIcon>>,
        dockLabels: List<String>,
        dockIcons: List<VIcon>,
        dockActive: Int,
    ) {
        val p = pal(dark)
        Column(Modifier.fillMaxSize().background(p.bg).padding(horizontal = S.gutter)) {
            Spacer(Modifier.height(S.g20))
            Text(caption, style = style(Role.CAPTION, p.inkSoft, fonts), maxLines = 1)
            Spacer(Modifier.height(S.g6))
            Text(title, style = style(Role.HEADLINE, p.ink, fonts), maxLines = 1)

            Spacer(Modifier.height(S.g16))
            // عنوان أول مجموعة ومعه أيقونتها المميزة — ده بطل الشاشة.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                        .clip(RoundedCornerShape(R.iconSquare))
                        .background(p.gold.copy(alpha = DesignTokens.ICON_SLOT_TINT_ALPHA)),
                    contentAlignment = Alignment.Center,
                ) { Icon(ZadVectors.of(VIcon.READING), null, Modifier.size(S.rowIcon), tint = p.gold) }
                Spacer(Modifier.width(S.g12))
                Column {
                    Text(readingTitle, style = style(Role.TITLE, p.ink, fonts), maxLines = 1)
                    Spacer(Modifier.height(S.g6))
                    Box(Modifier.width(S.g24).height(S.hairline).background(p.gold))
                }
            }
            Spacer(Modifier.height(S.g8))
            Column(Modifier.fillMaxWidth().skinCard(p)) {
                modes.forEachIndexed { i, m ->
                    ReadingRow(m.first, m.second, sample, explain, p, fonts)
                    if (i < modes.size - 1) Hairline(p)
                }
            }

            Spacer(Modifier.height(S.g16))
            Column(Modifier.fillMaxWidth().skinCard(p)) {
                groups.forEachIndexed { i, g ->
                    SkinRow(g.third, g.first, g.second, p, fonts, dense = true)
                    if (i < groups.size - 1) Hairline(p)
                }
            }

            Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(dpx(DesignTokens.DOCK_GAP_DP)))
            SkinDock(dockLabels, dockIcons, dockActive, p, fonts)
            Spacer(Modifier.height(S.g8))
        }
    }

}

/**
 * خطوط الشاشة: عرض للعناوين، ومتن للنص، ونسخ للمصحف. كلها `FontFamily?` — `null` يعني خط المنصة،
 * واللي بيرسم بيحددها (التطبيق من [AppFont] على `assets/fonts`، والرندر من نفس الملفات).
 */
class SkinCFonts(
    val regular: FontFamily? = null,
    val bold: FontFamily? = null,
    val quran: FontFamily? = null,
)
