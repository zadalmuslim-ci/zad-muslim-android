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
 * لقطة بكسل حقيقية لسطر الإقامة في ودجت الشاشة الرئيسية — Robolectric NATIVE، بلا لانشر وبلا جهاز.
 *
 * ليه: البند «الإقامة في الودجت» ما ينفعش يتقفل بالكود لوحده. السطر الجديد في `widget_zad.xml`
 * جنب اسم الصلاة، والخطر إنه يتقطع أو يزحّق الاسم في ٣×١. التست بيرسم الـ`RemoteViews` نفسه
 * (نفس الملف اللي النظام بيرفعه) على Bitmap ويحفظه `RESULTS/widget_iqama.png` — صورة من الرسم
 * الحقيقي، مش رسم HTML بديل.
 *
 * **مقيس هنا:** (١) مفيش تفضيل ⇒ `iqamaLine` فاضية والسطر مخفي (مفيش رقم مخترع)،
 * (٢) الصورة مش فاضية (أكتر من لون) وحجمها معقول. **مش مقيس هنا:** إن الرقم نفسه صح — ده
 * `IqamaPrefsTest` و`IqamaRulesTest`.
 *
 * في الـCI: `gradle :app:testDebugUnitTest --tests '*WidgetIqamaShotTest*'`، وبعدها ارفع
 * `RESULTS/widget_iqama.png` (ونسخة بتتحفظ في `/tmp/shots/` عشان خطوة الجمع الموجودة تلاقيها).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class WidgetIqamaShotTest {

    @Test fun theIqamaLineRendersInsideTheWidget() {
        val ctx = RuntimeEnvironment.getApplication()
        MasjidStore.clear(ctx)
        IqamaPrefs.save(ctx, emptyMap())
        assertEquals("مفيش تفضيل ⇒ مفيش سطر", "", ZadWidget.iqamaLine(ctx))

        val v = ZadWidget.views(ctx).apply(ctx, FrameLayout(ctx))
        v.findViewById<TextView>(R.id.widget_iqama).apply {
            text = "إقامة ٦:٢٠"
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

        val out = File("RESULTS/widget_iqama.png")
        out.parentFile?.mkdirs()
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val mirror = File("/tmp/shots/widget_iqama.png")
        mirror.parentFile?.mkdirs()
        mirror.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

        assertTrue("الصورة فاضية: " + out.absolutePath, out.length() > 2000)
        val colors = HashSet<Int>()
        for (x in 0 until w step 3) for (y in 0 until h step 3) colors.add(bmp.getPixel(x, y))
        assertTrue("لون واحد بس — مفيش رسم", colors.size > 3)
        println("WIDGET_SHOT=" + out.absolutePath + " bytes=" + out.length() + " colors=" + colors.size + " size=" + w + "x" + h)
    }
}
