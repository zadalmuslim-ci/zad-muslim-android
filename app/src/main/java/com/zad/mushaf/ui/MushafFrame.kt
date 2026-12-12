package com.zad.mushaf.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.VisibleForTesting
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix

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
