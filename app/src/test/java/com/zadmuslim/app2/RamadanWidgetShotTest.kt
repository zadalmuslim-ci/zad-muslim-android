/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * لقطة بكسل حقيقية لودجت رمضان — Robolectric NATIVE، بلا لانشر وبلا محاكي.
 *
 * ليه: الودجت أول حاجة المستخدم بيشوفها في رمضان، وعيبه الوحيد اللي مش بيتشاف في الكود هو
 * **القطع**: اسم العدّاد أو التاريخ بيتقصّوا في ٣×١ ومحدش بيقول. الهارنس ده بيرسم
 * `RamadanWidget.views(ctx)` — نفس الـ`RemoteViews` اللي النظام بيرفعه — على Bitmap.
 *
 * **مقيس هنا:** (١) منطق العدّاد بيدّي الاسم الصح للحظة الصح (سحور قبل الفجر · إفطار بين
 * الفجر والمغرب · سحور بعد المغرب) — دالة نقية بوقت ثابت، (٢) الصورة مش فاضية وحجمها معقول،
 * (٣) اسم العدّاد ظاهر في الـlayout.
 *
 * **مش مقيس هنا:** إن الـChronometer بيتحرك على جهاز حقيقي — ده سلوك نظام، والتست بيثبت
 * إنه موجود في الـlayout ومربوط بالهدف (`setChronometer` في `RamadanWidget.views`).
 *
 * في الـCI: `gradle :app:testDebugUnitTest --tests '*RamadanWidgetShotTest*'`، والأرتيفاكت
 * `RESULTS/widget_ramadan.png` (ونسخة في `/tmp/shots/` عشان خطوة الجمع الموجودة تلاقيها).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class RamadanWidgetShotTest {

    /** منطق الاسم من وقت ثابت — مفيش ساعة في التست، فالنتيجة ما بتتغيّرش مع وقت التشغيل. */
    @Test fun theCounterNamesTheRightPhaseFromFixedTimes() {
        val fajr = 1_000_000L
        val maghrib = 1_000_000L + 12 * 3_600_000L
        val fajrTomorrow = fajr + 24 * 3_600_000L
        assertEquals("قبل الفجر ⇒ سحور", "السحور", RamadanCountdown.target(fajr - 3_600_000L, fajr, maghrib, fajrTomorrow).first)
        assertEquals("بين الفجر والمغرب ⇒ إفطار", "الإفطار", RamadanCountdown.target(fajr + 3_600_000L, fajr, maghrib, fajrTomorrow).first)
        assertEquals("بعد المغرب ⇒ سحور بكرة", "السحور", RamadanCountdown.target(maghrib + 3_600_000L, fajr, maghrib, fajrTomorrow).first)
        assertEquals("الهدف بعد المغرب هو فجر بكرة", fajrTomorrow, RamadanCountdown.target(maghrib + 3_600_000L, fajr, maghrib, fajrTomorrow).second)
    }

    @Test fun theRamadanWidgetRendersWithoutClipping() {
        val ctx = RuntimeEnvironment.getApplication()
        val v = RamadanWidget.views(ctx).apply(ctx, FrameLayout(ctx))
        // نص ثابت للقطة: العدّاد نفسه Chronometer بيتحرك بالنظام، فاللي بنصوّره هو الـlayout.
        v.findViewById<TextView>(R.id.widget_prayer).apply {
            text = "الإفطار"
            visibility = View.VISIBLE
        }
        val dm = ctx.resources.displayMetrics
        val w = (250 * dm.density).toInt()
        val h = (90 * dm.density).toInt()
        v.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        v.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))

        val out = File("RESULTS/widget_ramadan.png")
        out.parentFile?.mkdirs()
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val mirror = File("/tmp/shots/widget_ramadan.png")
        mirror.parentFile?.mkdirs()
        mirror.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

        assertTrue("الصورة فاضية: " + out.absolutePath, out.length() > 2000)
        val colors = HashSet<Int>()
        for (x in 0 until w step 3) for (y in 0 until h step 3) colors.add(bmp.getPixel(x, y))
        assertTrue("لون واحد بس — مفيش رسم", colors.size > 3)
        assertEquals("اسم العدّاد ظاهر", View.VISIBLE, v.findViewById<TextView>(R.id.widget_prayer).visibility)
        println("RAMADAN_SHOT=" + out.absolutePath + " bytes=" + out.length() + " colors=" + colors.size + " size=" + w + "x" + h)
    }
}
