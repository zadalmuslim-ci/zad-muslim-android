/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * صفحة المصحف — زخرفة قطرية كاملة، كلها vector في Compose (مش صور bitmap تتبكسل).
 *
 * طبقة الرسم بس: البيانات والنص القرآني والقرارات القديمة (٢٨dp لسطر القرآن، مساحة اللمس، التاجات،
 * عدد الآيات) ثابتة.
 *
 *  - **الإطار**: خط ذهبي خارجي، وبعده شريط بنقشة متشابكة (سلسلة دوائر متداخلة = guilloche)،
 *    وبعده خط داخلي، ووردة مزخرفة (٤ وريقات + نقطة) في الأربع أركان. كله نسبة من مقاس الورقة،
 *    فالزخرفة بتكبر مع الشاشة.
 *  - **هيدر السورة**: شريط معلم بعرض الصفحة كلها (مش كبسولة)، الاسم في النص، و«مكية/مدنية» وعدد
 *    الآيات على الطرفين.
 *  - **البسملة**: سطر مزخرف لوحده بين وردتين.
 *  - **رقم الآية**: U+06DD والرقم بعده — وردة مصحف في آخر الآية.
 *  - **التذييل**: شريط جوه الإطار، رقم الصفحة في زخرفة صغيرة في الوسط واسم السورة في الهامش.
 *  - **الخط**: نص المصحف بخط مجمع الملك فهد من الأصول ([KFQPC_ASSET]) وبس. لو الأصل مش موجود،
 *    الخط بيرجع null والشاشة بتعرض رسالة بدل نص بخط تاني.
 *    **استثناء واحد مقصود (2026-12-21):** اسم السورة في شريط السورة عنوان مش نص قرآني، وبيترسم بخط
 *    الواجهة ([AppFont.Face.NASKH]). السبب: KFGQPC ناقصه `آ`، فـ«آل عمران» كان بياخد حرفه من خط
 *    النظام. النص القرآني نفسه (٦٢٣٦ آية) مفيهوش `آ` أصلاً.
 *  - **الألوان**: لوحة واحدة ثابتة على كل الصفحات ([mushafSkin]): «بني فاتح» نهارًا و«بني ليلي» ليلًا،
 *    ولون الإطار في النهار هو المعتمد من الصفحة المرجعية 0xFF966E32. الكتالوج فيه عشر لوحات لكل وضع للمعاينة بس.
 *
 * التلوين التجويدي مقفول ومش موجود في أي مسار هنا.
 * علامات الحزب والربع والسجدة محتاجة بيانات (أرباع وأسجدة) مش موجودة في الشجرة — الشريط الجانبي
 * مرسوم وجاهز، وبيتحط فيه الجزء اللي البيانات بتوفره ([Mushaf.page] بترجّع رقم الجزء).
 */

/** اسم ملف خط المجمع في الأصول. الملف موجود في assets/fonts/ ومثبَّت ببصمته في Integrity.kt. */
const val KFQPC_ASSET = "fonts/KFGQPCUthmanicScriptHAFS.ttf"

/** لوحة ألوان صفحة: ورق · حبر · ذهبي (الزخرفة) · إطار. */
class MushafSkin(
    val name: String,
    val paper: Long,
    val ink: Long,
    val gold: Long,
    val frame: Long,
) {
    val paperColor: Color get() = Color(paper)
    val inkColor: Color get() = Color(ink)
    val goldColor: Color get() = Color(gold)
    val frameColor: Color get() = Color(frame)
}

/** لوحات نهارية للكتالوج: المصحف بيستخدم «بني فاتح» بس (لون إطارها 0xFF966E32)، والباقي للمعاينة بـ[mushafSkinOverride]. */
val MUSHAF_SKINS: List<MushafSkin> = listOf(
    MushafSkin("فيروزي", 0xFFE8F5F2, 0xFF0D2B27, 0xFFB4893C, 0xFF0E6E63),
    MushafSkin("بني فاتح", 0xFFF6EBDC, 0xFF2B1A0E, 0xFFB4893C, 0xFF966E32), // ← لوحة المصحف الوحيدة في النهار: لون الإطار المعتمد
    MushafSkin("ورق قديم", 0xFFF2E4CB, 0xFF2E2116, 0xFFA9762F, 0xFF6E4A1C),
    MushafSkin("ذهبي فاتح", 0xFFFBF3E2, 0xFF33240F, 0xFFB98A2E, 0xFF8A6220),
    MushafSkin("سمرة", 0xFFEDDFC6, 0xFF241A10, 0xFF9E7433, 0xFF5E4318),
    MushafSkin("رمل", 0xFFF7EFE0, 0xFF2A2118, 0xFFB08B45, 0xFF71532A),
    MushafSkin("بني وذهبي", 0xFFEFE2C9, 0xFF2A1D11, 0xFFAE8335, 0xFF684A1D),
    MushafSkin("عاجي", 0xFFF8F1E3, 0xFF2B2216, 0xFFB08A3E, 0xFF7B5A24),
    MushafSkin("بني دافئ", 0xFFF4E7D2, 0xFF2A1C10, 0xFFB08539, 0xFF73501E),
    MushafSkin("قشدي", 0xFFF3E9D6, 0xFF272015, 0xFFA9812F, 0xFF6B4E1D),
)

/** لوحات ليلية للكتالوج: المصحف بيستخدم «بني ليلي» بس في الوضع الليلي، والباقي للمعاينة بـ[mushafSkinOverride]. */
val MUSHAF_SKINS_DARK: List<MushafSkin> = listOf(
    MushafSkin("فيروزي ليلي", 0xFF0B2320, 0xFFDCEFEA, 0xFFC79A4A, 0xFF2E8A7C),
    MushafSkin("بني ليلي", 0xFF1F150E, 0xFFF0DFC2, 0xFFC79A4A, 0xFF8A5A24),
    MushafSkin("عنبر ليلي", 0xFF2A1E12, 0xFFF5E6C6, 0xFFCE9E4B, 0xFF9A6B25),
    MushafSkin("بني محروق", 0xFF231710, 0xFFF1E0C2, 0xFFC79A4A, 0xFF875E2F),
    MushafSkin("ليل ذهبي", 0xFF14100A, 0xFFF3E4C4, 0xFFD2A75A, 0xFF8A6220),
    MushafSkin("سمرة ليلية", 0xFF1C140D, 0xFFEEDFC4, 0xFFBE9042, 0xFF7F5C2A),
    MushafSkin("قهوة", 0xFF191009, 0xFFF2E3C6, 0xFFC4943F, 0xFF7C5C32),
    MushafSkin("ليل دافئ", 0xFF221A12, 0xFFF0E2C8, 0xFFC0903C, 0xFF846131),
    MushafSkin("زيتوني ليلي", 0xFF12180F, 0xFFE8EEDA, 0xFFC2A24A, 0xFF4F6C30),
    MushafSkin("ليل هادي", 0xFF171310, 0xFFEFE1C6, 0xFFBE8E3C, 0xFF795D34),
)

/** لوحة الصفحة: واحدة على كل الصفحات — «بني فاتح» نهارًا و«بني ليلي» ليلًا. مفيش دوران بالصفحة. */
/** اختيار لوحة معيّنة بالرقم للمعاينة/الاختبار: -1 يعني اللوحة الثابتة. */
var mushafSkinOverride: Int = -1

/** لون إطار الصفحة المعتمد من المرجع (150,110,50) — بيحدّد لوحة المصحف في النهار. */
const val MUSHAF_FRAME_ARGB = 0xFF966E32

/** أسماء اللوحة الثابتة في الوضعين. */
private const val MUSHAF_SKIN_LIGHT = "بني فاتح"
private const val MUSHAF_SKIN_DARK = "بني ليلي"

/**
 * لوحة المصحف.
 *
 * **[page] مش مستخدم عن قصد:** اللوحة **ثابتة** بقرار الوكيل — صفحة بصفحة اتجرّبت واترفضت
 * (`ZadScreensTagsTest` بيثبت إن اللوحة ما بتتبدّلش بالصفحة، وبيكتب `mushafSkin(p0)`).
 * الباراميتر فاضل عشان النداء يقول «الصفحة» صريح، واليوم اللي القرار يتغيّر ما يتغيّرش توقيع الدالة.
 */
fun mushafSkin(page: Int, dark: Boolean = false): MushafSkin {
    val list = if (dark) MUSHAF_SKINS_DARK else MUSHAF_SKINS
    val o = mushafSkinOverride
    if (o >= 0) return list[o % list.size]
    val wanted = if (dark) MUSHAF_SKIN_DARK else MUSHAF_SKIN_LIGHT
    return list.firstOrNull { it.name == wanted }
        ?: list.firstOrNull { it.frame == MUSHAF_FRAME_ARGB }
        ?: list[0]
}

/** علامة آخر الآية: U+06DD (ARABIC END OF AYAH) والرقم بعده — بتترسم وردة فيها الرقم. */
fun ayahMark(n: Int): String = ar(n) + "\u06DD"

/** نص الآية كامل: الآية + علامة رقمها في آخرها. النص نفسه ما بيتغيّرش. */
fun ayahLine(verse: String, n: Int): String = verse + " " + ayahMark(n)

/** الخط المثبّت من الأصول — null يعني الأصل مش موجود أو تالف. */
@Volatile private var kfqpcTf: Typeface? = null
@Volatile private var kfqpcLoaded = false
private val kfqpcLock = Any()

/**
 * 2026-12-11 (fix 11): the font was built once per call site. `zadQuranFamily()` stands at nine places in the mushaf
 * screen, and its `remember(ctx)` is a slot per call site, not one shared slot - so opening the mushaf created up to
 * nine Typeface instances of the same file, with nine copies of the font's tables in native memory and nine glyph
 * caches. One Typeface per process now, and the FontFamily that wraps it is cached with it.
 */
private fun kfqpcTypeface(ctx: Context): Typeface? {
    if (kfqpcLoaded) return kfqpcTf
    synchronized(kfqpcLock) {
        if (!kfqpcLoaded) {
            kfqpcTf = try {
                Typeface.createFromAsset(ctx.assets, KFQPC_ASSET)
            } catch (e: Throwable) {
                // خط المصحف مش مقروء ⇒ الشاشة بتكمل بخط تاني، والمستخدم لازم يبان في التشخيص إن ده حصل.
                ErrLog.log("MUSHAF", "kfqpc typeface unavailable: " + e.javaClass.simpleName)
                null
            }
            kfqpcLoaded = true
        }
    }
    return kfqpcTf
}

/**
 * خط المصحف: ملف مجمع الملك فهد من الأصول، وبس.
 *
 * **مفيش سقوط على خط تاني.** الأصل مثبّت في Integrity، فلو `createFromAsset` فشل يبقى الـAPK
 * متلاعب فيه أو الأصل تالف. السقوط على ScheherazadeNew كان بيعرض صفحة بعروض كلمات مختلفة،
 * وتقسيم الـ١٥ سطر بيفشل، والصفحة تطلع ١٦ أو ١٧ سطر — والمستخدم يفتكر إن ده المصحف.
 * البديل: الخط بيرجع null والشاشة تعرض رسالة صريحة.
 * بيرجّع null لو الأصل مش موجود، و`Text(fontFamily = null)` بيرجع لخط النظام في عناصر
 * واجهة (شريط السورة/التذييل) — لكن صفحة المصحف نفسها ما بتترسمش أصلًا في الحالة دي.
 */
@Volatile private var kfqpcFamily: FontFamily? = null

@Composable
fun zadQuranFamily(): FontFamily? {
    val ctx = LocalContext.current
    val cached = kfqpcFamily
    if (cached != null) return cached
    return remember(ctx) { kfqpcFamily ?: kfqpcTypeface(ctx)?.let { FontFamily(it) }?.also { kfqpcFamily = it } }
}

/** وردة مزخرفة: دايرتين + ٤ وريقات حولها + نقطة ذهبية في الوسط. */
private fun DrawScope.rosette(c: Offset, r: Float, frame: Color, gold: Color, stroke: Float, petals: Int = 8) {
    drawCircle(frame, r, c, style = Stroke(stroke * 1.7f))
    drawCircle(gold, r * 0.86f, c, style = Stroke(stroke))
    for (i in 0 until petals) {
        val a = (2.0 * PI / petals) * i + PI / petals
        val o = Offset(c.x + cos(a).toFloat() * r * 0.66f, c.y + sin(a).toFloat() * r * 0.66f)
        drawCircle(gold, r * 0.26f, o, style = Stroke(stroke))
    }
    drawCircle(gold, r * 0.20f, c, style = Stroke(stroke))
    drawCircle(frame, r * 0.08f, c)
}

/** معين ذهبي صغير — علامة الإيقاع في نص شريط الإطار. */
private fun DrawScope.lozenge(c: Offset, r: Float, color: Color) {
    if (r <= 0f) return
    val p = Path().apply {
        moveTo(c.x, c.y - r); lineTo(c.x + r, c.y); lineTo(c.x, c.y + r); lineTo(c.x - r, c.y); close()
    }
    drawPath(p, color, style = Stroke(r * 0.34f))
}

/** سلسلة دوائر متداخلة بين نقطتين — النقشة المتشابكة في شريط الإطار. */
private fun DrawScope.guilloche(from: Offset, to: Offset, gold: Color, stroke: Float) {
    val dx = to.x - from.x
    val dy = to.y - from.y
    val len = sqrt(dx * dx + dy * dy)
    if (len <= 0f) return
    val step = DesignTokens.PAGE_GUILLOCHE_STEP_DP * density
    if (step <= 0f) return
    // نص القطر مش قطره: الدواير بتتراكب فتطلع سلسلة متشابكة، مش دواير لامسة بعضها.
    val r = step * 0.62f
    var d = r
    while (d <= len - r) {
        val t = d / len
        drawCircle(gold, r, Offset(from.x + dx * t, from.y + dy * t), style = Stroke(stroke))
        d += step
    }
}

/**
 * رسم الصفحة بهندسة المرجع: شريط مليان سمكه ٠٫٠٢٠٩ من العرض، والنقشة على محوره،
 * وإطار خارجي ٤px على الحرف (٤٫٣٤px عند ١٠٨٠px)، ووردة في كل ركن
 * نصف قطرها ٠٫٠١٣٨٨٩ من العرض ومركزها (الشريط/٢، الشريط/٢).
 * الحد الداخلي اللي كان على حرف الشريط اتشال: المرجع مفيهوش.
 */
private fun DrawScope.mushafFrame(skin: MushafSkin) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val band = w * DesignTokens.PAGE_BAND_F      // ٢٢٫٥٧px عند ١٠٨٠px
    val line = w * DesignTokens.PAGE_LINE_F      // ٤px عند ٩٩٦px
    val stroke = DesignTokens.PAGE_ORNA_STROKE_DP * density
    val loz = DesignTokens.PAGE_LOZENGE_DP * density
    val frame = skin.frameColor
    val gold = skin.goldColor

    // ١) شريط مليان بلون الورق على الجهات الأربع.
    drawRect(skin.paperColor, Offset.Zero, Size(w, band))
    drawRect(skin.paperColor, Offset(0f, h - band), Size(w, band))
    drawRect(skin.paperColor, Offset.Zero, Size(band, h))
    drawRect(skin.paperColor, Offset(w - band, 0f), Size(band, h))

    // ٢) النقشة والمعينات جوه الشريط على محوره — مكان نقشة المدرسة بعد ما تختار.
    val mid = band / 2f
    guilloche(Offset(band, mid), Offset(w - band, mid), gold, stroke)
    guilloche(Offset(band, h - mid), Offset(w - band, h - mid), gold, stroke)
    guilloche(Offset(mid, band), Offset(mid, h - band), gold, stroke)
    guilloche(Offset(w - mid, band), Offset(w - mid, h - band), gold, stroke)
    var x = band * 2.4f
    while (x < w - band * 2f) {
        lozenge(Offset(x, mid), loz, gold); lozenge(Offset(x, h - mid), loz, gold); x += loz * 7f
    }
    var y = band * 2.4f
    while (y < h - band * 2f) {
        lozenge(Offset(mid, y), loz, gold); lozenge(Offset(w - mid, y), loz, gold); y += loz * 7f
    }

    // ٣) الإطار الخارجي ٤px على حرف الورقة.
    drawRect(frame, Offset(line / 2f, line / 2f), Size(w - line, h - line), style = Stroke(line))
    // ٤) وردة كل ركن.
    val rr = w * DesignTokens.PAGE_CORNER_R_F
    val c = band / 2f
    for (cx in listOf(c, w - c)) {
        for (cy in listOf(c, h - c)) {
            rosette(Offset(cx, cy), rr, frame, gold, stroke)
        }
    }
}

/**
 * الورقة: ورق لوحة الصفحة + الإطار المزخرف. بترسم الخلفية والإطار بس وبتملأ المساحة اللي بتاخدها،
 * والمحتوى بيتحط فوقها في [Box] عشان الوزن يشتغل مع قائمة lazy والورقة تفضل ثابتة.
 */
@Composable
fun ZadPaperFrame(
    d: ZadIdentity.Direction,
    skin: MushafSkin,
    modifier: Modifier = Modifier,
) {
    val base = DesignTokens.PAGE_RADIUS_DP.toInt()
    val shape = if (d.arch) {
        RoundedCornerShape(
            topStart = dpx(ZadIdentity.archTopDp(base).toFloat()),
            topEnd = dpx(ZadIdentity.archTopDp(base).toFloat()),
            bottomEnd = dpx(ZadIdentity.archBottomDp(base).toFloat()),
            bottomStart = dpx(ZadIdentity.archBottomDp(base).toFloat()),
        )
    } else {
        RoundedCornerShape(dpx(DesignTokens.PAGE_RADIUS_DP))
    }
    Box(
        modifier
            .clip(shape)
            .background(skin.paperColor)
            .drawBehind { mushafFrame(skin) }
            .testTag("mushaf_page"),
    )
}

/**
 * هيدر السورة: شريط معلم بعرض الصفحة كلها — الاسم في النص، وعلى الطرفين «مكية/مدنية» وعدد الآيات،
 * والجزء في الطرف التاني. مش كبسولة صغيرة في وسط الصفحة.
 */
@Composable
fun ZadSurahBand(
    name: String,
    kind: String?,
    ayahCount: Int?,
    juz: Int,
    d: ZadIdentity.Direction,
    skin: MushafSkin,
    tag: String,
    hizb: Int = 0,
    modifier: Modifier = Modifier,
) {
    // صندوق السورة زي gen_v24: ورق + حد ذهبي رفيع + استدارة صغيرة،
    // الاسم في النص بين معينتين، «الجزء» شمال و«الحزب» يمين.
    // الارتفاع الافتراضي للحالة اللي جوه السكرول؛ صفحة المصحف بتفرض المقاس بنفسها.
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(dpx(DesignTokens.PAGE_BAND_H_DP)),
        contentAlignment = Alignment.Center,
    ) {
        val pw = maxWidth
        val shape = RoundedCornerShape(pw * DesignTokens.PAGE_BOX_RADIUS_F)
        val fsSura = spx((pw * DesignTokens.PAGE_SURA_FS_F).value)
        val fsMeta = spx((pw * DesignTokens.PAGE_META_FS_F).value)
        val rd = pw * DesignTokens.PAGE_DIAMOND_R_F
        Box(
            Modifier
                .fillMaxSize()
                .clip(shape)
                .background(skin.paperColor)
                .border(pw * DesignTokens.PAGE_BOX_BORDER_F, Color(DesignTokens.PAGE_BOX_BORDER_ARGB), shape)
                .testTag(tag),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                boxDiamond(skin.frameColor, rd)
                Spacer(Modifier.width(pw * DesignTokens.PAGE_DIAMOND_GAP_F))
                // 2026-12-21 (قرار main): اسم السورة عنوان، مش نص قرآني — خط الواجهة مش خط المصحف.
                // السبب مقيس: KFGQPC ناقصه `آ`، واسم «آل عمران» كان بياخد حرفه من خط النظام وسط كلمة بخط المصحف.
                Text(
                    text = name,
                    color = skin.frameColor,
                    fontFamily = AppFont.familyOf(LocalContext.current, AppFont.Face.NASKH, false),
                    fontSize = fsSura,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.width(pw * DesignTokens.PAGE_DIAMOND_GAP_F))
                boxDiamond(skin.frameColor, rd)
            }
            Text(
                text = if (juz > 0) "الجزء " + ar(juz) else "",
                color = skin.frameColor,
                fontFamily = zadQuranFamily(),
                fontSize = fsMeta,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = pw * DesignTokens.PAGE_META_INSET_F)
                    .testTag(tag + "_juz"),
            )
            Text(
                text = if (hizb > 0) "الحزب " + ar(hizb) else "",
                color = skin.frameColor,
                fontFamily = zadQuranFamily(),
                fontSize = fsMeta,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = pw * DesignTokens.PAGE_META_INSET_F)
                    .testTag(tag + "_hizb"),
            )
        }
    }
}

/** معين صغير حوالين اسم السورة — نفس معين gen_v24. */
@Composable
private fun boxDiamond(c: Color, r: Dp) {
    Canvas(Modifier.size(r * 2f)) {
        val p = Path()
        p.moveTo(size.width / 2f, 0f)
        p.lineTo(size.width, size.height / 2f)
        p.lineTo(size.width / 2f, size.height)
        p.lineTo(0f, size.height / 2f)
        p.close()
        drawPath(p, c)
    }
}

/** آية على الصفحة: سطور معدولة تملأ العرض بين الخطين الداخليين، ووردة رقم الآية في آخرها. */
@Composable
fun ZadPageAyah(
    verse: String,
    n: Int,
    d: ZadIdentity.Direction,
    ink: Color,
    tag: String? = null,
    /** ضغط على كلمة: الكلمة نفسها بحركاتها. null يعني النص للقراءة بس (زي صفحة المصحف). */
    onWord: ((String) -> Unit)? = null,
) {
    val mod = Modifier
        .fillMaxWidth()
        .padding(vertical = dpx(ZadIdentity.space(0)))
    val size = spx(d.type.of(ZadIdentity.Role.QURAN).size)
    val line = spx(d.type.of(ZadIdentity.Role.QURAN).line)
    val body = ayahLine(verse, n)
    if (onWord == null) {
        Text(
            text = body,
            color = ink,
            fontFamily = zadQuranFamily(),
            fontSize = size,
            lineHeight = line,
            textAlign = TextAlign.Justify,
            modifier = mod.let { if (tag == null) it else it.testTag(tag) },
        )
    } else {
        WordTapText(
            text = body,
            color = ink,
            fontSize = size,
            lineHeight = line,
            fontFamily = zadQuranFamily(),
            textAlign = TextAlign.Justify,
            modifier = mod,
            tag = tag,
            onWord = onWord,
        )
    }
}

/** تذييل الورقة: شريط جوه الإطار — رقم الصفحة في وردة صغيرة في الوسط، واسم السورة في الهامش. */
@Composable
fun ZadPageFooter(
    label: String,
    progress: Float,
    surahName: String,
    d: ZadIdentity.Direction,
    skin: MushafSkin,
) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = surahName,
                color = skin.goldColor,
                fontFamily = zadQuranFamily(),
                fontSize = spx(V2.Role.CAPTION.size),
                maxLines = 1,
                modifier = Modifier.testTag("mfooter_surah"),
            )
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(dpx(DesignTokens.PAGE_FOOT_ORNA_DP))
                        .drawBehind {
                            val stroke = DesignTokens.PAGE_ORNA_STROKE_DP * density
                            val r = size.minDimension / 2f - stroke * 2f
                            rosette(center, r, skin.frameColor, skin.goldColor, stroke)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = skin.frameColor,
                        fontFamily = zadQuranFamily(),
                        fontSize = spx(V2.Role.BODY.size),
                        lineHeight = spx(V2.lineHeightSp(V2.Role.BODY)),
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("mfooter"),
                    )
                }
            }
            // مساحة موازية للطرف التاني عشان رقم الصفحة يفضل في نص الورقة بالظبط.
            Text(
                text = "",
                fontSize = spx(V2.Role.CAPTION.size),
                modifier = Modifier.testTag("mfooter_pad"),
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = dpx(V2.Space.S1.toFloat()))
                .height(dpx(DesignTokens.PAGE_PROGRESS_DP))
                .background(skin.frameColor.copy(alpha = DesignTokens.PAGE_PROGRESS_TRACK))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .height(dpx(DesignTokens.PAGE_PROGRESS_DP))
                    .background(skin.goldColor)
            )
        }
    }
}

/** هل الوضع ليلي؟ بيتقرا مرة واحدة في شاشة المصحف. */
@Composable
fun mushafDark(): Boolean = isSystemInDarkTheme()


/**
 * الحزب لكل صفحة من ١ لـ٦٠٤ — من نفس فهرس الصفحات اللي الرندر بيقرأ منه
 * (quran_pages: «سورة:آية» → [صفحة، جزء، حزب، ربع، علم])، مفيش جدول تاني.
 */
private val PAGE_HIZB = intArrayOf(1,1,1,1,1,1,1,1,1,1,1,2,2,2,2,2,2,2,2,2,2,3,3,3,3,3,3,3,3,3,3,4,4,4,4,4,4,4,4,4,4,5,5,5,5,5,5,5,5,5,5,6,6,6,6,6,6,6,6,6,6,6,7,7,7,7,7,7,7,7,7,7,8,8,8,8,8,8,8,8,8,9,9,9,9,9,9,9,9,9,9,9,10,10,10,10,10,10,10,10,10,11,11,11,11,11,11,11,11,11,11,11,12,12,12,12,12,12,12,12,12,13,13,13,13,13,13,13,13,13,13,14,14,14,14,14,14,14,14,14,14,15,15,15,15,15,15,15,15,15,16,16,16,16,16,16,16,16,16,16,16,17,17,17,17,17,17,17,17,17,17,17,18,18,18,18,18,18,18,18,18,19,19,19,19,19,19,19,19,19,19,19,20,20,20,20,20,20,20,20,20,21,21,21,21,21,21,21,21,21,21,22,22,22,22,22,22,22,22,22,22,23,23,23,23,23,23,23,23,23,23,24,24,24,24,24,24,24,24,24,24,25,25,25,25,25,25,25,25,25,25,26,26,26,26,26,26,26,26,26,26,27,27,27,27,27,27,27,27,27,27,27,28,28,28,28,28,28,28,28,28,29,29,29,29,29,29,29,29,29,29,29,30,30,30,30,30,30,30,30,30,31,31,31,31,31,31,31,31,31,31,31,32,32,32,32,32,32,32,32,32,33,33,33,33,33,33,33,33,33,33,34,34,34,34,34,34,34,34,34,34,35,35,35,35,35,35,35,35,35,35,36,36,36,36,36,36,36,36,36,36,37,37,37,37,37,37,37,37,37,37,38,38,38,38,38,38,38,38,38,38,39,39,39,39,39,39,39,39,39,39,40,40,40,40,40,40,40,40,40,40,41,41,41,41,41,41,41,41,41,41,41,41,42,42,42,42,42,42,42,42,43,43,43,43,43,43,43,43,43,43,44,44,44,44,44,44,44,44,44,44,45,45,45,45,45,45,45,45,45,45,46,46,46,46,46,46,46,46,46,46,47,47,47,47,47,47,47,47,47,47,48,48,48,48,48,48,48,48,48,48,49,49,49,49,49,49,49,49,49,49,50,50,50,50,50,50,50,50,50,50,50,51,51,51,51,51,51,51,51,51,51,51,52,52,52,52,52,52,52,52,53,53,53,53,53,53,53,53,53,53,54,54,54,54,54,54,54,54,54,54,55,55,55,55,55,55,55,55,55,55,55,56,56,56,56,56,56,56,56,56,57,57,57,57,57,57,57,57,57,57,58,58,58,58,58,58,58,58,58,58,59,59,59,59,59,59,59,59,59,59,60,60,60,60,60,60,60,60,60,60,60,60,60)

/** حزب الصفحة. */
fun hizbOf(page: Int): Int = PAGE_HIZB.getOrElse((page - 1).coerceIn(0, PAGE_HIZB.size - 1)) { 0 }
