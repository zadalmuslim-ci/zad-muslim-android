package com.zadmuslim.app2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp

/**
 * الزجاج الموحّد لكل الواجهات — بند M4 (الزجاج في كل الـ٧١ شاشة).
 *
 * **الحالة قبل الملف ده، مقيسة على الشجرة:** استدعاءات الزجاج في التطبيق كله ٦:
 * `zadGlass` ٣ (MainActivity:216 · HomeScreen:74 · HomeScreen:147)، `GlassSurface` ١ (MainActivity:194)،
 * `GlassBackdrop` ٢ (HomeScreen:39 · ZadDesign:264). يعني:
 *  - الرئيسية: ٤ مواضع زجاج.
 *  - ٣٠ شاشة غير قارئة: موضع واحد (شريط الرجوع) + بلوب مموّه.
 *  - ٤١ شاشة قارئة: **صفر** — الشريط كان مصمت بالكامل.
 *
 * **بعد الملف ده:** كل شاشة مفتوحة (٧١) بتاخد [ZAD_CHROME_GLASS_PLACES] = ٢ موضع زجاج: شريط علوى + دوك سفلي.
 * المجموع ١٤٢ موضع + ٣٠ بلوب = ١٧٢، ومحدش منهم بيتكرر: الشريط والدوك بيترسموا مرة واحدة لكل شاشة.
 *
 * **قاعدة G33 محفوظة بالكود مش بالكلام:** القارئات بتاخد زجاج بـ`blurDp = 0` وصبغة أعلى
 * ([readerLevel])، وما بتاخدش `GlassBackdrop` خالص (ده في ZadDesign.kt: `glassFor`). فالـblur الواصل
 * لأي شاشة قارئة = صفر، والنص الشرعي بيفضل على أرضية مصمتة.
 */
object ZadChrome {

    /** عدد مواضع الزجاج في كل شاشة مفتوحة: الشريط العلوي + الدوك. */
    const val ZAD_CHROME_GLASS_PLACES = 2

    /** مواضع الزجاج لشاشة بعينها — دالة عشان أي تست/بوابة تعدّها بدل ما تفترضها. */
    fun glassPlaces(@Suppress("UNUSED_PARAMETER") id: String): Int = ZAD_CHROME_GLASS_PLACES

    /** طبقات التمويه لشاشة بعينها: واحدة لغير القارئة، صفر للقارئة (G33). */
    fun blurLayers(id: String): Int = if (glassFor(id)) 0 else 1

    /**
     * مستوى الزجاج للشريط والدوك. القارئة بتاخد نفس المستوى بـ`blurDp = 0` وصبغة ٠٫٣٤:
     * الشكل زجاج (لمعة + إطار + صبغة) لكن مفيش أي RenderEffect بيتنادى، فمفيش blur تحت النص.
     */
    fun levelFor(id: String): DesignTokens.Glass =
        if (glassFor(id)) {
            DesignTokens.Glass("surface", 0, 1.0f, 0.34f, 0.16f, 0.30f, 0.08f)
        } else {
            DesignTokens.GLASS[0]
        }

    /** عنصر في الدوك السفلي: معنى واحد وأيقونة واحدة من [ZadIcons]، زي باقي الواجهة. */
    class DockItem(val id: String, val label: String, val icon: Int)

    /** أربعة أفعال موجودة في كل شاشة، بنفس الترتيب، عشان المستخدم ما يدوّرش. */
    val DOCK: List<DockItem> = listOf(
        // الأربعة كلهم شاشات موجودة فعلاً في Registry، فالدوك بيفتح شاشة حقيقية مش زرار بلا وجهة.
        DockItem("surahSearch", "بحث", ZadIcons.SEARCH),
        DockItem("bookmarks", "إشاراتي", ZadIcons.STAR),
        DockItem("qibla", "القبلة", ZadIcons.COMPASS),
        DockItem("settings", "الإعدادات", ZadIcons.SETTINGS),
    )
}

/**
 * الشريط العلوي الموحّد: رجوع + عنوان الشاشة + أيقونة القسم، كله على سطح زجاج واحد.
 * كان مكتوب بالإيد جوه MainActivity (سطر ٢٠٧–٢٢٠) وبيختلف من شاشة لشاشة؛ دلوقتي تعريف واحد.
 */
@Composable
fun ZadGlassTopBar(id: String, title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val theme = Theme22Material.active()
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val level = ZadChrome.levelFor(id)
    val shape = zadShape(d, if (theme.cardRadiusDp >= 999) ZadIdentity.DOCK_RADIUS_DP else theme.cardRadiusDp)
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = dpx(ZadIdentity.space(4)), vertical = dpx(ZadIdentity.space(2)))
            .zadGlass(level, theme.cardRadiusDp, p.surface, p.primary)
            .padding(horizontal = dpx(ZadIdentity.space(3)), vertical = dpx(ZadIdentity.space(1)))
            .testTag("chrome_top_" + id),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // «الرئيسية» كانت بتترسم بلون السمة (أحمر على سمة مرجان) جوه الشريط الزجاجى، فبتتقري كخطأ.
        // الرجوع إجراء عادى، فحبره onSurface زى العنوان.
        ZadTextButton(
            onClick = onBack,
            modifier = Modifier.testTag("back_home"),
        ) { Text("الرئيسية", color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        ZadIcon(id, title, "top_icon_" + id, p.primary, d.iconRowDp,
            Modifier.padding(horizontal = dpx(ZadIdentity.space(2))))
        Text(
            title,
            style = ZadStyle(ZadIdentity.Role.TITLE, d),
            color = p.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).testTag("chrome_title_" + id),
        )
    }
}

/**
 * الدوك السفلي: أربع أيقونات على سطح زجاج واحد، عائم فوق قاع الشاشة بهامش [dpx] ١٢.
 * القارئة بتاخده بنفس الشكل — الزجاج فيها بلا blur (G33).
 */
@Composable
fun ZadGlassDock(id: String, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val theme = Theme22Material.active()
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val level = ZadChrome.levelFor(id)
    val shape = RoundedCornerShape(dpx(ZadIdentity.DOCK_RADIUS_DP.toFloat()))
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = dpx(ZadIdentity.space(4)), vertical = dpx(ZadIdentity.space(2)))
            .zadGlass(level, 28, p.surface, p.primary)
            .padding(horizontal = dpx(ZadIdentity.space(2)), vertical = dpx(ZadIdentity.space(0)))
            .testTag("chrome_dock_" + id),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ZadChrome.DOCK.forEach { item ->
            Column(
                // هدف لمس ٤٨dp: العنصر ٢٢dp أيقونة + نص صغير، فمساحة اللمس كانت ٢٢dp.
                // heightIn/widthIn بعد zadClickable (جوّه العقدة) عشان اللمس نفسه هو اللى يكبر.
                Modifier.padding(vertical = dpx(ZadIdentity.space(1))).zadClickable { onPick(item.id) }
                    .widthIn(min = dpx((DesignTokens.TOUCH_TARGET_DP + ZadIdentity.space(3)).toFloat()))
                    .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                    .testTag("dock_" + item.id + "_" + id),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(item.icon),
                    contentDescription = item.label,
                    modifier = Modifier.size(dpx(d.iconRowDp)),
                )
                // 2026-12-11: كان بلا `maxLines`/`overflow`، فاسم المحطة الطويل بيلفّ سطرين ويخرج
                // بره صندوق الدوك (ده واحد من النصوص السبعة اللي ZadDesignSweepTest بيقيسها).
                Text(
                    item.label,
                    style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                    color = p.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = dpx(ZadIdentity.space(0))),
                )
            }
        }
    }
}



/**
 * المساحة السفلية اللي أى قائمة لازم تسيبها تحت آخر سطر: ارتفاع الدوك الثابت + سطر النص بمقياس خط القارئ
 * + هامش. قبل كده آخر سطر في قائمة السور كان بيتقطع عند حد الدوك بالظبط (لقطة قائمة السور).
 * بتكبر مع مقياس الخط لأن الدوك بيكبر معاه.
 */
@Composable
fun dockReserve(): Dp = dpx(
    DesignTokens.DOCK_HEIGHT_DP + DesignTokens.TEXT_LABEL * LocalDensity.current.fontScale + DesignTokens.DOCK_GAP_DP
)
