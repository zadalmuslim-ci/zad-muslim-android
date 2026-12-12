/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * مسبار: أي نوع أصل بيرمي «Only VectorDrawables and rasterized asset types are supported»؟
 *
 * الشاشات بترسم على Robolectric، و`VisualCoverageTest` بيموت عند `waitForIdle` بالرسالة دي قبل أي
 * صورة. الرسالة بتطلع لما حاجة **مش vector ومش صورة نقطية** تتحوّل لـBitmap. الملف ده بيجرّب
 * كل نوع موجود في `res/` لوحده، في معزل عن أي شاشة، عشان الشاشة والأصل يتسمّوا بالدليل مش بالترجيح.
 *
 * الملف **مش بيفشل** بالتصميم: بيسجّل النتيجة في stdout وخلاص — قياس مش بوابة.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
class DrawableDecodeProbeTest {

    private fun probe(name: String, id: Int) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val line = try {
            val b: Bitmap? = BitmapFactory.decodeResource(ctx.resources, id)
            if (b == null) "DECODE_NULL" else "OK " + b.width + "x" + b.height
        } catch (e: Throwable) {
            "THROW " + e.javaClass.simpleName + ": " + (e.message ?: "").take(140)
        }
        println("DECODE_PROBE " + name + " => " + line)
    }

    @Test fun whichResourceTypeCannotDecode() {
        probe("drawable/widget_glass.xml", R.drawable.widget_glass)
        probe("drawable/splash_bg.xml", R.drawable.splash_bg)
        probe("mipmap-anydpi-v26/ic_launcher_v1.xml", R.mipmap.ic_launcher_v1)
        probe("mipmap-anydpi-v26/ic_launcher.xml", R.mipmap.ic_launcher)
        probe("drawable/adhkar.png", R.drawable.adhkar)
        println("DECODE_PROBE done")
    }
}
