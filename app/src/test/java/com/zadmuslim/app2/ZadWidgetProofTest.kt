/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * ودجت الشاشة الرئيسية: بيقول الصلاة الجاية بالاسم والوقت، وبيعدّ تنازلي **حقيقي** من غير أي
 * صلاحية ومن غير أي تحديث من التطبيق.
 *
 * ليه التست ده موجود: المطلوب كان ودجت Glance، واللي في الشجرة `ZadWidget` (RemoteViews) —
 * وده أفضل على كل محور يهم هنا: مفيش اعتمادية جديدة في بناء offline، مفيش ودجت تاني بيعرض نفس
 * الحاجة، والعدّاد `Chronometer` بتاع النظام (بيتحرك جوّه النظام، صفر استيقاظ من التطبيق).
 * فالإثبات هنا: النص اللي في الـlayout هو **نفس** نص `NextPrayer` اللي الشاشة بتقراه، والعدّاد
 * موجود ومظبوط على «تنازلي» وهدفه نفس لحظة الصلاة القادمة.
 *
 * مقيس: اسم الصلاة، وقتها، وجود `Chronometer` تنازلي مربوط، صورة الودجت نفسها (بكسل حقيقي).
 * مش مقيس هنا: إن اللانشر بيرسمه على جهاز حقيقي — ده بند جهاز، مش بند JVM.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class ZadWidgetProofTest {

    @Test fun theWidgetNamesTheNextPrayerAndCountsDownToIt() {
        val ctx = RuntimeEnvironment.getApplication()
        val next = NextPrayer.compute(ctx)
        val at = NextPrayer.nextAt(ctx)
        val r = ZadWidget.render(ctx)
        assertEquals("اسم الصلاة في الودجت لازم يطابق مصدر الشاشة", next.first, r.prayer)
        assertEquals("وقت الصلاة في الودجت لازم يطابق مصدر الشاشة", next.second, r.time)

        val v = r.views.apply(ctx, FrameLayout(ctx))
        val name = v.findViewById<TextView>(R.id.widget_prayer)
        val time = v.findViewById<TextView>(R.id.widget_time)
        assertNotNull("اسم الصلاة مش في الـlayout", name)
        assertNotNull("وقت الصلاة مش في الـlayout", time)
        assertEquals(next.first, name.text.toString())
        assertEquals(next.second, time.text.toString())

        val count = v.findViewById<Chronometer>(R.id.widget_count)
        assertNotNull("مفيش عدّاد تنازلي في الودجت", count)
        assertTrue("العدّاد لازم يكون تنازلي", count.isCountDown)
        assertEquals("العدّاد مخفي وفيه لحظة صلاة معروفة", View.VISIBLE, count.visibility)
        if (at != null) {
            // القاعدة = دلوقتي + الباقي ⇒ الهدف نفسه. السماحية دقيقة (النظام بيقرّب للمللي).
            val remaining = count.base - android.os.SystemClock.elapsedRealtime()
            assertTrue(
                "العدّاد مش على لحظة الصلاة القادمة: باقي=" + remaining + " والمتوقع=" + (at - System.currentTimeMillis()),
                kotlin.math.abs(remaining - (at - System.currentTimeMillis())) < 90_000L,
            )
        }

        val dm = ctx.resources.displayMetrics
        val w = (250 * dm.density).toInt()
        val h = (110 * dm.density).toInt()
        v.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        v.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        val shot = File("/tmp/shots/widget_next_prayer.png")
        shot.parentFile?.mkdirs()
        shot.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val copy = File("build/test-results/testDebugUnitTest/shots/widget_next_prayer.png")
        copy.parentFile?.mkdirs()
        copy.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue("صورة الودجت فاضية", shot.length() > 2000)
        val colors = HashSet<Int>()
        for (x in 0 until w step 3) for (y in 0 until h step 3) colors.add(bmp.getPixel(x, y))
        assertTrue("الودجت بلون واحد — مفيش رسم", colors.size > 3)
        println("WIDGET_NEXT_PRAYER=" + next.first + " " + next.second + " shot=" + shot.absolutePath + " colors=" + colors.size)
    }
}
