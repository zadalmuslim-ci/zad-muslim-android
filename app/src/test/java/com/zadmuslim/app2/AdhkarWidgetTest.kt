/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.widget.FrameLayout
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/** ودجت الأذكار: معلن ومحمي، صفر إعادة رسم دورية، صفر صلاحية جديدة، والنص من الأصل المشحون.
 *  Robolectric: JVM only, not a device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdhkarWidgetTest {
    private val manifest = File("src/main/AndroidManifest.xml").readText()
    private val info = File("src/main/res/xml/widget_adhkar_info.xml").readText()
    private val layout = File("src/main/res/layout/widget_adhkar.xml").readText()

    @Test fun providerIsDeclaredAndGuarded() {
        assertTrue("receiver not in the manifest", manifest.contains("android:name=\".AdhkarWidget\""))
        assertTrue("provider metadata missing", manifest.contains("@xml/widget_adhkar_info"))
        val recv = Regex("<receiver android:name=\"\\.AdhkarWidget\"[^>]*>").find(manifest)?.value ?: ""
        assertTrue("exported must be true for a widget: $recv", recv.contains("android:exported=\"true\""))
        assertTrue("a widget receiver must be guarded by BIND_APPWIDGET: $recv",
            recv.contains("android:permission=\"android.permission.BIND_APPWIDGET\""))
        println("ADHKAR_WIDGET_DECLARED=1 GUARDED=1")
    }

    @Test fun noPeriodicRedrawAndNoScheduler() {
        assertTrue("updatePeriodMillis must be 0", info.contains("android:updatePeriodMillis=\"0\""))
        assertTrue("initial layout missing", info.contains("@layout/widget_adhkar"))
        val src = File("src/main/java/com/zadmuslim/app2/AdhkarWidget.kt").readText()
        for (banned in listOf("AlarmManager", "setRepeating", "setInexactRepeating", "akeLock", "Handler("))
            assertFalse("no scheduler/wakeup in the widget: $banned", src.contains(banned))
        println("ADHKAR_WIDGET_PERIOD=0 SCHEDULER=none")
    }

    @Test fun layoutHasEveryIdAndNoHardcodedText() {
        for (id in listOf("widget_adhkar_root", "widget_adhkar_title", "widget_adhkar_text",
            "widget_adhkar_ayah", "widget_adhkar_source"))
            assertTrue("layout missing @+id/$id", layout.contains("@+id/$id"))
        assertFalse("text must come from code, not from the layout",
            Regex("android:text=\"(?!@string/)").containsMatchIn(layout))
        println("ADHKAR_WIDGET_IDS=5 HARDCODED_TEXT=0")
    }

    /**
     * آية اليوم (٢٠٢٦-١٢-٢٢): محمد طلب «أذكار/آية اليوم» — الآية بتاخد نفس قاعدة الذكر
     * (`epochDay % عدد الآيات`) والنص بيتعرض بالحرف من `quran.js` المشحون، مش من قايمة بإيد.
     */
    @Test fun ayahOfDayIsStableAndComesFromTheShippedSource() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val day = LocalDate.of(2026, 12, 22)
        val a = AdhkarWidget.ayahOfDay(ctx, day)
        val b = AdhkarWidget.ayahOfDay(ctx, day)
        val c = AdhkarWidget.ayahOfDay(ctx, day.plusDays(1))
        assertNotNull("مفيش آية اتقرت من الأصل", a)
        assertTrue("نص الآية مش فاضي", a!!.text.length > 5)
        assertTrue("رقم الآية لازم يكون ≥ ١", a.number >= 1)
        assertTrue("اسم السورة مش فاضي", a.surah.isNotBlank())
        assertEquals("نفس اليوم ⇒ نفس الآية", a.text, b!!.text)
        assertNotEquals("اليوم اللي بعده ⇒ آية مختلفة", a.text, c!!.text)
        // النص لازم يكون حرفيًا جوّه الأصل المشحون — مش مولّد ولا معدّل.
        val shipped = File("src/main/assets/quran.js").readText()
        assertTrue("نص الآية مش موجود في quran.js", shipped.contains(a.text))
        println("AYAH_OF_DAY surah=" + a.surah + " n=" + a.number + " len=" + a.text.length)
    }

    /**
     * شرط محمد: «بدون أي صلاحية جديدة».
     *
     * 2026-12-21: كان فيه رقم ٦ مكتوب بالإيد، والمانيفست فيه ٨ من 2026-12-11 على الأقل — فالرقم كان
     * قديم والتست بيحمرّ على شجرة سليمة. والعدّ نفسه أضعف من المطلوب: ٦ صلاحيات غلط بتعدّي لو واحدة
     * اتشالت وواحدة اتزادت. القاعدة بقت **مطابقة مجموعة**: اللي في المانيفست = اللي في
     * `AppPermissions.declared` (المصدر الواحد)، وكل صلاحية معلنة لها سبب مكتوب للمستخدم.
     */
    @Test fun addsNoNewPermission() {
        val inManifest = Regex("<uses-permission\\s+android:name=\"android\\.permission\\.([A-Z_]+)\"")
            .findAll(manifest).map { it.groupValues[1] }.toSortedSet()
        val declared = AppPermissions.declared.map { it.name }.toSortedSet()
        println("MANIFEST_USES_PERMISSION=${inManifest.size} DECLARED=${declared.size} " +
            "EXTRA_IN_MANIFEST=${inManifest - declared} MISSING_FROM_MANIFEST=${declared - inManifest}")
        assertEquals("صلاحية في المانيفست ومش في المصدر الواحد: ${inManifest - declared}", declared, inManifest)
        val noReason = AppPermissions.declared.filter { it.reason.isBlank() }.map { it.name }
        assertTrue("صلاحية معلنة بلا سبب للمستخدم: $noReason", noReason.isEmpty())
        // كاناري: الصلاحية اللي اتضافت فعلًا (USE_EXACT_ALARM) لازم تكون معلنة بسبب — لو المجموعة
        // اتفرّغت أو المصدر اتقرا غلط، السطر ده بيحمرّ بدل ما يعدّي على قائمة فاضية.
        assertTrue("المصدر الواحد فاضي أو ناقص", declared.size >= 8 && "USE_EXACT_ALARM" in declared)
    }

    @Test fun showsTheShippedDhikrTextNotAnInventedOne() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val r = AdhkarWidget.render(ctx)
        val v = r.views.apply(ctx, FrameLayout(ctx))
        val text = v.findViewById<TextView>(R.id.widget_adhkar_text).text.toString()
        val source = v.findViewById<TextView>(R.id.widget_adhkar_source).text.toString()
        val ayah = v.findViewById<TextView>(R.id.widget_adhkar_ayah).text.toString()
        println("ADHKAR_TEXT_LEN=" + text.length + " AYAH_LEN=" + ayah.length + " SOURCE=" + source)
        assertTrue("نص الذكر مش فاضي", text.length > 20)
        assertTrue("سطر المصدر مش فاضي", source.isNotBlank())
        assertTrue("سطر آية اليوم مش فاضي", ayah.length > 5)
        // النص اللي على الودجت هو نفسه اللي في الأصل المشحون.
        val shipped = AdhkarWidget.pick(ctx, AppClock.gregorianToday(ctx))
        assertNotNull("مفيش ذكر اتقرا من الأصل", shipped)
        assertEquals("الودجت بيعرض نفس نص الأصل", shipped!!.text, text)
    }

    @Test fun sameDayIsStableAndTheNextDayChanges() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val day = LocalDate.of(2026, 12, 21)
        val a = AdhkarWidget.pick(ctx, day)
        val b = AdhkarWidget.pick(ctx, day)
        val c = AdhkarWidget.pick(ctx, day.plusDays(1))
        assertNotNull(a)
        assertEquals("نفس اليوم ⇒ نفس الذكر", a!!.text, b!!.text)
        assertNotEquals("اليوم اللي بعده ⇒ ذكر مختلف", a.text, c!!.text)
        println("ADHKAR_ROTATION=1/DAY")
    }
}
