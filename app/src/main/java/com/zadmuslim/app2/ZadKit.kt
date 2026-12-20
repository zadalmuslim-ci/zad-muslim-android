/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/**
 * أدوات الشاشات الستة — كل ما بترسمه الشاشة بيخرج من هنا، والاتجاه هو اللي بيحدد الشكل.
 *
 * القاعدة اللي بتمنع «كل شاشة بشكل»: مفيش شاشة في الملفات دي بتحط `fontSize` أو `padding` أو `RoundedCornerShape`
 * برقم. كلها بتنادى [ZadType] (السلّم)، [ZadCard] (الكارت)، [ZadRow] (الصف)، [ZadTile] (البلاطة)،
 * [ZadRule] (الفاصل)، [ZadGrid] (الشبكة). يعني شكل الصف واحد في الإعدادات والمكتبة وأدوات والرئيسية،
 * واللي بيتغيّر بين اتجاه واتجاه هو القرار في [ZadIdentity]، مش الشاشة.
 */

/**
 * أدوار الألوان للاتجاه الحالي — من طبقة v2 ([v2PaletteOf]). التحويل من هنا مرة واحدة: ٢٦ ملف
 * بينادوا الدالة دي بياخدوا ألوان v2 بلا تعديل فيهم، والـ٢٢ سمة شغالة عبر [V2.forTheme].
 */
@Composable
fun zadPalette(d: ZadIdentity.Direction = ZadIdentity.current): ZadIdentity.Palette {
    val theme = Theme22Material.active()
    return remember(theme.name, d.id) { v2PaletteOf(theme) }
}

/**
 * شكل الكارت الواحد: مستدير (أ/ب) أو قوس (ج). في «قوس» الزاوية العلوية ضعف السفلية،
 * وده الفرق الهندسي الوحيد بينه وبين الاتجاهين التانيين — بلا زخرفة مرسومة ولا صورة.
 */
fun zadShape(d: ZadIdentity.Direction, radiusDp: Int): RoundedCornerShape =
    if (d.arch) {
        val top = dpx(ZadIdentity.archTopDp(radiusDp).toFloat())
        val bottom = dpx(ZadIdentity.archBottomDp(radiusDp).toFloat())
        RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom)
    } else {
        RoundedCornerShape(dpx(radiusDp.toFloat()))
    }

/** السمة النشطة — بتتمرّر للدوال اللي بتحتاج استدارة الكارت. */
@Composable
fun zadTheme(): Themes22.Theme22 = Theme22Material.active()

/**
 * دخول العنصر بإيقاع الاتجاه: تأخير بالتتابع، وبعدها صعود + تصغير (أ بلا تصغير، ب ٦٪).
 * نفس فكرة [zadEnter] القديمة، بس بالمدة والمسافة اللي الاتجاه بيحددها.
 */
@Composable
fun Modifier.zadEnterD(d: ZadIdentity.Direction, index: Int = 0): Modifier {
    val v = remember(d.id) { Animatable(0f) }
    // 2026-12-13: حركة الدخول بالاتجاه بتعدّي على سياسة الحركة.
    val reduce = MotionSpec.LocalReduceMotion.current
    LaunchedEffect(d.id, index) {
        delay((index.coerceIn(0, ZadMotion.MAX_STAGGER_STEPS) * d.staggerMs).toLong())
        v.animateTo(1f, MotionSpec.motionSpec(reduce, tween(d.enterMs, easing = ZadMotion.EASING)))
    }
    val p = v.value
    return this.graphicsLayer {
        alpha = p
        translationY = (1f - p) * dpx(d.riseDp).toPx()
        val sc = d.scaleFrom + (1f - d.scaleFrom) * p
        scaleX = sc
        scaleY = sc
    }
}

/**
 * نص بدور من السلّم. [role] بيحدد الحجم وارتفاع السطر والوزن؛ مفيش حجم مكتوب في الشاشة.
 * [tag] اختيارى، وبيتحط على نفس عقدة النص عشان التستات القديمة تفضل شغالة.
 */
@Composable
fun ZadType(
    text: String,
    role: ZadIdentity.Role,
    d: ZadIdentity.Direction,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    weight: Int? = null,
    tag: String? = null,
    textAlign: TextAlign? = null,
) {
    val s = d.type.of(role)
    // تكبير خط النظام بيتّبع، بس بسقف الدور: العنوان الكبير بيكبر أقل من النص الصغير.
    // بدون السقف، عند ٢٫٠ العنوان بياخد نص الشاشة والمحتوى بيخرج منها.
    val dens = LocalDensity.current
    val capped = dens.fontScale.coerceAtMost(d.type.capOf(role))
    CompositionLocalProvider(LocalDensity provides Density(dens.density, capped)) {
        Text(
            text = text,
            modifier = if (tag == null) modifier else modifier.testTag(tag),
            color = color,
            fontSize = spx(s.size),
            lineHeight = spx(s.line),
            fontWeight = FontWeight(weight ?: s.weight),
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign,
        )
    }
}

/**
 * الكارت الواحد للنظام كله.
 *  - أ (ورق): مصمت بلون السطح + حد شعرة. مفيش ظل ومفيش تدرّج: العمق من الحد مش من الضوء.
 *  - ب (عمق): سطح مرفوع (السطح ممزوج ٦٪ ناحية الأبيض) + حد أخف + لمعة علوية رفيعة.
 * اللمعة خط علوي فوق المحتوى، مش طبقة blur، فمفيش استهلاك من ميزانية التمويه (G30).
 */
@Composable
fun ZadCard(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    modifier: Modifier = Modifier,
    radiusDp: Int = ZadIdentity.radiusDp(zadTheme(), d),
    innerPadDp: Float = d.cardPadDp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = zadShape(d, radiusDp)
    // قرار المالك 2026-12-11: الزجاج في كل حاجة. الكارت بياخد مستواه من الشاشة (LocalGlassLevel):
    // قارئ = blurDp 0 وصبغة أعلى، غير قارئ = المستوى الأول. مفيش RenderEffect هنا — الطبقة المميّعة
    // هي الـbackdrop اللي ورا الشاشة، فالكارت بيضيف صبغة + إطار + لمعة بس.
    val glassLevel = LocalGlassLevel.current ?: DesignTokens.GLASS.getOrNull(1) ?: DesignTokens.GLASS[0]
    Box(
        modifier
            .clip(shape)
            .zadGlass(glassLevel, radiusDp, p.surface, p.primary)
    ) {
        if (!d.paper && d.specularAlpha > 0f) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(dpx(DesignTokens.SPECULAR_DP))
                    .background(
                        Brush.verticalGradient(
                            listOf(ThemeTokens.SPECULAR.copy(alpha = d.specularAlpha), Color.Transparent)
                        )
                    )
            )
        }
        Column(Modifier.padding(dpx(innerPadDp))) { content() }
    }
}

/** فاصل شعرة. [insetStartDp] بيبدأ من أول النص (بعد الأيقونة) زى قوائم النظام، مش من حد الكارت. */
@Composable
fun ZadRule(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    insetStartDp: Float,
    tag: String? = null,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = dpx(insetStartDp))
            .height(dpx(DesignTokens.HAIRLINE_DP))
            .background(p.border)
            .testTag(tag ?: "zad_rule")
    )
}

/** عنوان مجموعة: صغير، ثقيل شوية، حبر باهت. فوق الكارت (أ) أو جواه (ب). */
@Composable
fun ZadGroupHeader(
    text: String,
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    tag: String? = null,
    modifier: Modifier = Modifier,
    topPadDp: Float = ZadIdentity.space(4),
) {
    ZadType(
        text = text,
        role = ZadIdentity.Role.LABEL,
        d = d,
        color = p.inkMuted,
        modifier = modifier.padding(
            start = dpx(d.rowPadDp),
            end = dpx(d.rowPadDp),
            top = dpx(topPadDp),
            bottom = dpx(ZadIdentity.space(2)),
        ),
        tag = tag,
    )
}

/**
 * مجموعة واحدة بشكل قوائم النظام (iOS): عنوان المجموعة **برّه** الكارت فوقه، وكارت واحد للصفوف كلها،
 * والفواصل الشعرية جوه الكارت. المسافة بين مجموعة والتانية [DesignTokens.GROUP_GAP_DP]، وجوّه المجموعة
 * صفر مسافة زيادة — الصفوف بتلزق في بعض والخط الشعري هو اللي بيفصلها.
 *
 * قبل كده كل صف كان بيتلف في كارت لوحده، فالشاشة كانت بتتقري «صناديق» مش «قائمة».
 */
@Composable
fun ZadGroup(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    title: String? = null,
    tag: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(top = dpx(DesignTokens.GROUP_GAP_DP))
            .testTag(tag ?: "zad_group")
    ) {
        if (title != null) {
            ZadGroupHeader(
                text = title,
                d = d,
                p = p,
                tag = if (tag == null) null else tag + "_title",
                topPadDp = 0f,
            )
        }
        ZadCard(
            d = d,
            p = p,
            modifier = Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp)),
            innerPadDp = 0f,
        ) {
            content()
        }
    }
}

/**
 * حاوية الأيقونة: في «عمق» أيقونة جوه مربع مستدير بلون السمة الشفاف؛ في «ورق» الأيقونة لوحدها.
 * [tint] لون الحاوية، وبيتاخد من دور السمة المقيس مش من لون خام.
 */
@Composable
fun ZadIconSlot(
    d: ZadIdentity.Direction,
    icon: Int,
    sizeDp: Float,
    /** وصف عربي لوظيفة الصف/البطاقة اللي الأيقونة جواها. إلزامي — الوضع الأعمى. */
    desc: String,
    tag: String? = null,
    tint: Color = Color.Unspecified,
) {
    val box = if (tag == null) Modifier else Modifier.testTag(tag)
    if (d.paper) {
        Image(painter = painterResource(icon), contentDescription = desc, modifier = box.size(dpx(sizeDp)))
    } else {
        val slot = sizeDp + ZadIdentity.space(3)
        Box(
            box
                .size(dpx(slot))
                .clip(RoundedCornerShape(dpx(DesignTokens.ICON_SLOT_RADIUS_DP)))
                .background(tint.copy(alpha = DesignTokens.ICON_SLOT_TINT_ALPHA)),
            contentAlignment = Alignment.Center,
        ) {
            Image(painter = painterResource(icon), contentDescription = desc, modifier = Modifier.size(dpx(sizeDp)))
        }
    }
}

/**
 * الصف الواحد: أيقونة ← عنوان ← سطر شرح ← سهم شمال، وفاصل تحته (إلا آخر صف في المجموعة).
 * التاجات: [tag] على الصف، و[tag]_icon و[tag]_label و[tag]_sub و[tag]_chevron و[tag]_divider للأجزاء.
 * ارتفاع اللمس ٤٨dp على الأقل من التوكن، مش من رقم في الشاشة.
 */
@Composable
fun ZadRow(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    icon: Int,
    title: String,
    sub: String?,
    tag: String,
    onClick: () -> Unit,
    showDivider: Boolean = true,
    trailing: Boolean = true,
    /** نوع الاهتزاز عند الضغط. الافتراضي نقرة خفيفة؛ «التعزيز الأقصى» بيطلب إحساس تأكيد (COMMIT). */
    haptic: HapticKind = HapticKind.TAP,
    /** الصف مش قابل للضغط دلوقتي: مفيش اهتزاز ومفيش نداء — «ضغطة بتأكيد وهى مش بتعمل حاجة» أسوأ من مفيش ضغطة. */
    enabled: Boolean = true,
) {
    Column(Modifier.fillMaxWidth()) {
        // التاج على نفس عقدة الصف القابل للضغط (مش على العمود اللي شايل الفاصل)،
        // عشان `hasTestTag(tag) and hasClickAction()` يلاقي عقدة واحدة زي ما التستات بتدوّر.
        Row(
            Modifier
                .fillMaxWidth()
                .testTag(tag)
                .zadClickable(enabled = enabled, kind = haptic) { onClick() }
                .heightIn(
                    min = dpx(
                        if (sub == null) DesignTokens.ROW_MIN_DP else DesignTokens.ROW_TWO_LINE_MIN_DP
                    )
                )
                .padding(horizontal = dpx(d.rowPadDp), vertical = dpx(DesignTokens.ROW_V_PAD_DP)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ZadIconSlot(d, icon, d.iconRowDp, desc = title, tag = tag + "_icon", tint = p.primary)
            Column(Modifier.weight(1f).padding(start = dpx(ZadIdentity.space(3)))) {
                ZadType(
                    text = title,
                    role = ZadIdentity.Role.TITLE,
                    d = d,
                    color = p.ink,
                    maxLines = 1,
                    tag = tag + "_label",
                )
                if (sub != null) {
                    ZadType(
                        text = sub,
                        role = ZadIdentity.Role.CAPTION,
                        d = d,
                        color = p.inkMuted,
                        maxLines = 2,
                        modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))),
                        tag = tag + "_sub",
                    )
                }
            }
            if (trailing) {
                Image(
                    painter = painterResource(ZadIcons.BACK),
                    contentDescription = "افتح",
                    modifier = Modifier
                        .padding(start = dpx(ZadIdentity.space(2)))
                        .size(dpx(d.iconInlineDp))
                        .testTag(tag + "_chevron"),
                )
            }
        }
        if (showDivider) {
            ZadRule(
                d = d,
                p = p,
                insetStartDp = d.rowPadDp + d.iconRowDp + ZadIdentity.space(3),
                tag = tag + "_divider",
            )
        }
    }
}

/**
 * قاعدة واحدة لارتفاع البلاطة — جوه المكوّن، مش في كل تخطيط.
 *
 * أدنى ارتفاع = بادينج فوق وتحت + الأيقونة بحاويتها + الفراغ + [lines] سطور من [role] على مقاس
 * خط النظام الحالي. ارتفاع السطر في السلّم بالـsp، والـsp بيتحوّل لـdp بضربه في fontScale، فالرقم
 * بيتغيّر مع إعداد «حجم النص» في النظام من غير ما أي تخطيط يكتب رقم بإيده.
 *
 * ليه الحساب ده جوه المكوّن: القياس على 453266a (١١ ديسمبر) لقى ٥٢ بلاطة مقصوصة على المقاس
 * الافتراضي و١٣٤ على ٢٫٠ في الـ٤٠ سمة. السبب في المكانين:
 *  - الشبكة كانت ناقصة ٤dp: حاوية الأيقونة في «عمق» = الأيقونة + space(3) = ٨dp، والحساب القديم
 *    كان بيجمع space(1) = ٤dp بس.
 *  - «بطل الصلاة + شريط أفقي» كان صندوقه ٨٨dp والمحتوى محتاج ١١٨–١٢٢dp على المقاس الافتراضي.
 * الحل مش تصغير الخط ولا تخفيض الدور ولا سطر واحد: البلاطة بتوسّع نفسها لسطرين على الأقل، وبعدهم
 * بتكبر مع النص. [wide] صف أفقي فالمحتوى جنب الأيقونة مش تحتها، فالحساب بياخد الأكبر مش المجموع.
 */
fun tileMinHeightDp(
    d: ZadIdentity.Direction,
    role: ZadIdentity.Role,
    lines: Int,
    fontScale: Float,
    wide: Boolean = false,
): Float {
    val textDp = lines.coerceAtLeast(1) * d.type.of(role).line * fontScale
    val iconDp = if (d.paper) d.iconTileDp else d.iconTileDp + ZadIdentity.space(3)
    val padDp = 2f * d.cardPadDp
    return if (wide) padDp + maxOf(iconDp, textDp) else padDp + iconDp + ZadIdentity.space(2) + textDp
}

/** أقل عدد سطور لعنوان البلاطة: سطرين. فوقهم البلاطة بتتوسّع، ما بتقصّش. */
const val TILE_LABEL_LINES = 2

/**
 * بلاطة: أيقونة في حاوية، وعنوان تحتها. **العرض من التخطيط، والارتفاع من النص.**
 *
 * اللي بينادي بيمرّر العرض بس (`Modifier.weight` أو `.width`)، و[ZadTile] بيحسب أدنى ارتفاعه بنفسه من
 * [tileMinHeightDp]. مفيش `Modifier.height(<رقم>)` ولا `Modifier.size(<رقم>)` في أي تخطيط: أي رقم ثابت
 * بيقصّ النص عند أول مقاس خط مش افتراضي. [minHeightDp] أرضية تصميم اختيارية (تخطيط عايز بلاطة أعلى
 * من الحاجة) — أرضية، مش سقف. [wide] البطاقة العريضة: أيقونة على الجنب، عنوان، وسهم.
 *
 * العنوان مفتوح السطور (`maxLines` غير محدود) وله أدنى ارتفاع سطرين: فمهما لفّ النص البلاطة بتكبر،
 * و`TextOverflow.Ellipsis` في [ZadType] ما بيتفعّلش أبدًا هنا.
 */
@Composable
fun ZadTile(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    icon: Int,
    title: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    wide: Boolean = false,
    minHeightDp: Float = DesignTokens.TILE_MIN_DP,
) {
    val shape = zadShape(d, d.radiusCapDp)
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    val labelRole = if (wide) ZadIdentity.Role.TITLE else ZadIdentity.Role.BODY
    val labelLinesDp = TILE_LABEL_LINES * d.type.of(labelRole).line * fontScale
    val minH = maxOf(tileMinHeightDp(d, labelRole, TILE_LABEL_LINES, fontScale, wide), minHeightDp)
    val glassLevel = LocalGlassLevel.current ?: DesignTokens.GLASS.getOrNull(1) ?: DesignTokens.GLASS[0]
    Box(
        modifier
            .heightIn(min = dpx(minH))
            .clip(shape)
            .zadGlass(glassLevel, d.radiusCapDp, p.surface, p.primary)
            .zadClickable { onClick() }
            .testTag(tag)
    ) {
        if (!d.paper && d.specularAlpha > 0f) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(dpx(DesignTokens.SPECULAR_DP))
                    .background(
                        Brush.verticalGradient(
                            listOf(ThemeTokens.SPECULAR.copy(alpha = d.specularAlpha), Color.Transparent)
                        )
                    )
            )
        }
        if (wide) {
            Row(
                Modifier.fillMaxWidth().padding(dpx(d.cardPadDp)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ZadIconSlot(d, icon, d.iconTileDp, desc = title, tag = tag + "_icon", tint = p.primary)
                ZadType(
                    text = title,
                    role = labelRole,
                    d = d,
                    color = p.ink,
                    modifier = Modifier.weight(1f)
                        .heightIn(min = dpx(labelLinesDp))
                        .padding(start = dpx(ZadIdentity.space(3))),
                    tag = tag + "_label",
                )
                Image(
                    painter = painterResource(ZadIcons.BACK),
                    contentDescription = "افتح",
                    modifier = Modifier.padding(start = dpx(ZadIdentity.space(2))).size(dpx(d.iconInlineDp)).testTag(tag + "_chevron"),
                )
            }
        } else {
            Column(Modifier.padding(dpx(d.cardPadDp))) {
                ZadIconSlot(d, icon, d.iconTileDp, desc = title, tag = tag + "_icon", tint = p.primary)
                ZadType(
                    text = title,
                    role = labelRole,
                    d = d,
                    color = p.ink,
                    modifier = Modifier.padding(top = dpx(ZadIdentity.space(2))).heightIn(min = dpx(labelLinesDp)),
                    tag = tag + "_label",
                )
            }
        }
    }
}

/** عنوان كبير (Large Title) مع سطر شرح اختيارى — أول حاجة العين بتشوفها في الشاشة. */
@Composable
fun ZadLargeTitle(
    text: String,
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    tag: String,
    sub: String? = null,
    subTag: String? = null,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(
                start = dpx(d.rowPadDp),
                end = dpx(d.rowPadDp),
                top = dpx(ZadIdentity.space(5)),
                bottom = dpx(ZadIdentity.space(3)),
            )
    ) {
        ZadType(text = text, role = ZadIdentity.Role.HEADLINE, d = d, color = p.ink, maxLines = 2, tag = tag)
        if (sub != null) {
            ZadType(
                text = sub,
                role = ZadIdentity.Role.LABEL,
                d = d,
                color = p.inkMuted,
                maxLines = 2,
                modifier = Modifier.padding(top = dpx(ZadIdentity.space(0))),
                tag = subTag,
            )
        }
    }
}
