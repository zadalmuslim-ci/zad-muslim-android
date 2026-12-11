package com.zad.mushaf.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.min

/**
 * زخرفة صفحة المصحف — d09 «تذهيب عثماني».
 *
 * الإطار أصل واحد WebP شفاف مرسوم وقت البناء (١٣٣٢×٢٨٠٨ · ٧٣٬٣٩٤ بايت)، ومفكوك مرة
 * واحدة في عمر العملية. مفيش SVG ولا VectorDrawable في وقت التشغيل، ومفيش أي مسار
 * بيرسم الإطار لكل صفحة: الرسم هو drawImage واحدة للصفحة + drawImage واحدة للإطار.
 *
 * مقاسات التصميم (وحدة عرض الصفحة ٨٠٠×١٧٨٤):
 *   الإطار ٤٤ من كل جهة → الوحدة ٨٨٨×١٨٧٢
 *   الأصل ١٣٣٢×٢٨٠٨ = ١.٥× مساحة التصميم
 *   مستطيل الصفحة في الأصل نظيف تمامًا: أقصى ألفا ١ px جوّه الحد = ٠ (مقيس على الأصلين)
 */
object MushafFrame {
    const val INNER_W = 800          // مساحة التصميم لصفحة المصحف
    const val INNER_H = 1784
    const val BORDER = 44
    const val FRAME_W = INNER_W + 2 * BORDER   // 888
    const val FRAME_H = INNER_H + 2 * BORDER   // 1872

    const val ASSET = "mushaf/frame_d09_1332x2808.webp"
    const val ASSET_W = 1332
    const val ASSET_H = 2808

    private var bitmap: Bitmap? = null

    @VisibleForTesting
    internal var decodeCount = 0
        private set

    /** فك ترميز واحد في عمر العملية. آمن للنداء من أي thread. */
    @Synchronized
    fun get(context: Context): Bitmap {
        bitmap?.let { return it }
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inScaled = false
        }
        val bmp = context.assets.open(ASSET).use { BitmapFactory.decodeStream(it, null, opts) }
            ?: error("mushaf frame asset missing: $ASSET")
        decodeCount++
        bitmap = bmp
        return bmp
    }

    @Synchronized
    fun cachedOrNull(): Bitmap? = bitmap

    @VisibleForTesting
    @Synchronized
    fun resetForTest() {
        bitmap = null
        decodeCount = 0
    }
}

/**
 * الفلتر الليلي — مكافئ أندرويد لـ
 *   brightness(0.62) contrast(1.10) sepia(0.30) saturate(0.85)
 * مصفوفة واحدة ٤×٥ (أندرويد بيطبّقها على ٠..٢٥٥).
 *
 * التباين المقيس بنفس حساب أندرويد على بكسلات المصدر:
 *   صفحة ٢٩٣ كاملة: ١٠.٣٦ → ٦.٩٣
 *   قصّة ٣٠٠×٣٠٠ من صفحة ٢٩٣ (نفس اللي في التست): ٧.٣٧ → ٥.٦١
 *   (المتصفح أعطى ٥.٧٧ على رندر ٧٢٠ بعد تصغير + JPEG — رقم مختلف، سببه مسار القياس مش المصفوفة)
 * الاتنين فوق ٤.٥. على جهاز: غير مقيس.
 */
object MushafNight {
    val MATRIX = floatArrayOf(
        0.49822f, 0.21458f, 0.04101f, 0.00000f, -7.90500f,
        0.08381f, 0.60269f, 0.03703f, 0.00000f, -7.90500f,
        0.06868f, 0.16463f, 0.43580f, 0.00000f, -7.90500f,
        0.00000f, 0.00000f, 0.00000f, 1.00000f, 0.00000f
    )

    val colorFilter: ColorFilter = ColorFilter.colorMatrix(ColorMatrix(MATRIX))
}

/**
 * @param page   صورة الصفحة من الباك (٨٠٠×١٧٨٤ أو ٦٢٠×١٣٨٣ — النسبة واحدة).
 * @param framed true = تصفح (بإطار). false = قراءة (صفر إطار، الصفحة أوسع بـ١٤.٣٪).
 * @param night  الفلتر على الصفحة فقط؛ الإطار بيفضل بألوانه.
 */
@Composable
fun MushafPage(
    page: ImageBitmap,
    framed: Boolean,
    night: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    // get() بترجّع الـBitmap المخزّن؛ remember بيلفّها ImageBitmap للرسم بس.
    val frame = remember { MushafFrame.get(context).asImageBitmap() }
    val filter = if (night) MushafNight.colorFilter else null

    Canvas(modifier) {
        if (framed) drawFramed(page, frame, filter) else drawPlain(page, filter)
    }
}

private fun DrawScope.drawFramed(page: ImageBitmap, frame: ImageBitmap, filter: ColorFilter?) {
    val scale = min(size.width / MushafFrame.FRAME_W, size.height / MushafFrame.FRAME_H)
    val unitW = MushafFrame.FRAME_W * scale
    val unitH = MushafFrame.FRAME_H * scale
    val left = (size.width - unitW) / 2f
    val top = (size.height - unitH) / 2f
    val border = MushafFrame.BORDER * scale

    drawImage(
        image = page,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(page.width, page.height),
        dstOffset = IntOffset((left + border).toInt(), (top + border).toInt()),
        dstSize = IntSize((MushafFrame.INNER_W * scale).toInt(), (MushafFrame.INNER_H * scale).toInt()),
        colorFilter = filter,
        filterQuality = FilterQuality.Medium
    )
    drawImage(
        image = frame,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(frame.width, frame.height),
        dstOffset = IntOffset(left.toInt(), top.toInt()),
        dstSize = IntSize(unitW.toInt(), unitH.toInt()),
        filterQuality = FilterQuality.High
    )
}

private fun DrawScope.drawPlain(page: ImageBitmap, filter: ColorFilter?) {
    val scale = min(size.width / MushafFrame.INNER_W, size.height / MushafFrame.INNER_H)
    val w = MushafFrame.INNER_W * scale
    val h = MushafFrame.INNER_H * scale
    drawImage(
        image = page,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(page.width, page.height),
        dstOffset = IntOffset(((size.width - w) / 2f).toInt(), ((size.height - h) / 2f).toInt()),
        dstSize = IntSize(w.toInt(), h.toInt()),
        colorFilter = filter,
        filterQuality = FilterQuality.Medium
    )
}

/** شريحة «وضع ليلي»: ظاهرة طول ما الوضع شغال، والضغط بيرجّع نهاري. */
@Composable
fun NightChip(night: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    if (!night) return
    Box(
        modifier = modifier
            .background(Color(0x8C000000), RoundedCornerShape(12.dp))
            .clickable { onToggle() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(text = "وضع ليلي", color = Color.White, fontSize = 15.sp)
    }
}
