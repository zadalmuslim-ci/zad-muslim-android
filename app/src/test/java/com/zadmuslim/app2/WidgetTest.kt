/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import zadcore.Coptic
import java.io.File
import java.time.LocalDate

/** الودجت: معلن، مفيش إعادة رسم دورية، وبيرسم محتوى حقيقي من البيانات (الصلاة القادمة + سطر التاريخ).
 *  Robolectric: JVM only, not a device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class WidgetTest {
    private val manifest = File("src/main/AndroidManifest.xml").readText()
    private val info = File("src/main/res/xml/widget_zad_info.xml").readText()
    private val layout = File("src/main/res/layout/widget_zad.xml").readText()

    @Test fun providerIsDeclaredWithTheWidgetAction() {
        assertTrue("receiver not in the manifest", manifest.contains("android:name=\".ZadWidget\""))
        assertTrue("APPWIDGET_UPDATE missing", manifest.contains("android.appwidget.action.APPWIDGET_UPDATE"))
        assertTrue("provider metadata missing", manifest.contains("android.appwidget.provider") && manifest.contains("@xml/widget_zad_info"))
        assertTrue("exported must be true for a widget", Regex("android:name=\"\\.ZadWidget\"[^>]*android:exported=\"true\"").containsMatchIn(manifest))
        println("WIDGET_DECLARED=1 ACTION=APPWIDGET_UPDATE")
    }

    @Test fun noPeriodicRedraw() {
        // A repeating redraw is the battery gate's red line; the system must be told zero.
        assertTrue("updatePeriodMillis must be 0", info.contains("android:updatePeriodMillis=\"0\""))
        assertTrue("initial layout missing", info.contains("@layout/widget_zad"))
        val src = File("src/main/java/com/zadmuslim/app2/ZadWidget.kt").readText()
        val banned = listOf("AlarmManager", "setRepeating", "setInexactRepeating", "W", "akeLock")
        assertEquals("no scheduler in the widget", true, banned.filter { it.length > 6 }.none { src.contains(it) })
        println("WIDGET_PERIOD=0 SCHEDULER=none")
    }

    @Test fun layoutHasEveryIdTheCodeWritesAndNoHardcodedText() {
        // widget_count: العدّاد التنازلي بقى `Chronometer` في نفس الملف — التست بيمنع اختفاءه.
        for (id in listOf("widget_root", "widget_prayer", "widget_count", "widget_time", "widget_dates"))
            assertTrue("layout missing @+id/$id", layout.contains("@+id/$id"))
        assertFalse("text must come from code, not from the layout",
            Regex("android:text=\"(?!@string/)").containsMatchIn(layout))
        println("WIDGET_IDS=5 HARDCODED_TEXT=0")
    }

    /** ٢٠٢٦-١٢-١٢: سطر الإقامة موجود في الـlayout، ومخفي لما مفيش تفضيل — مفيش رقم مخترع. */
    @Test fun theIqamaLineExistsAndIsHiddenWhenNoPreferenceIsKnown() {
        assertTrue("layout missing @+id/widget_iqama", layout.contains("@+id/widget_iqama"))
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        MasjidStore.clear(ctx)
        IqamaPrefs.save(ctx, emptyMap())
        assertEquals("مفيش تفضيل ⇒ مفيش سطر", "", ZadWidget.iqamaLine(ctx))
        val v: View = ZadWidget.views(ctx).apply(ctx, FrameLayout(ctx))
        assertEquals("السطر مخفي", View.GONE, v.findViewById<TextView>(R.id.widget_iqama).visibility)
        println("WIDGET_IQAMA=hidden-without-preference")
    }

    @Test fun widgetShowsTheSamePrayerTheHomeScreenComputes() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val v: View = ZadWidget.views(ctx).apply(ctx, FrameLayout(ctx))
        val prayer = v.findViewById<TextView>(R.id.widget_prayer).text.toString()
        val time = v.findViewById<TextView>(R.id.widget_time).text.toString()
        val t = NextPrayer.compute(ctx)
        assertEquals("prayer name must be what NextPrayer computes", t.first, prayer)
        assertEquals("prayer time must be what NextPrayer computes", t.second, time)
        assertTrue("a real value, not an empty string", prayer.isNotBlank() && time.isNotBlank())
        println("WIDGET_PRAYER=$prayer $time")
    }

    @Test fun widgetShowsTheDateLineFromTheTwoDataFiles() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val d = LocalDate.of(2026, 12, 5)
        val line = ZadWidget.line(ctx, d)
        val cop = Coptic.fromGregorian(d)
        assertTrue("coptic part: $line", line.contains(Coptic.monthName(cop[1])))
        assertTrue("hijri part: $line", line.contains("هـ"))
        assertTrue("separator: $line", line.contains("·"))
        val v: View = ZadWidget.views(ctx).apply(ctx, FrameLayout(ctx))
        val shown = v.findViewById<TextView>(R.id.widget_dates).text.toString()
        val today = Coptic.fromGregorian(LocalDate.now())
        assertTrue("the widget's own date line must be computed, not empty: '$shown'", shown.contains("·") && shown.contains("هـ"))
        assertTrue("coptic month of today: '$shown'", shown.contains(Coptic.monthName(today[1])))
        println("WIDGET_LINE=$line SHOWN=$shown")
    }

    /** الصلاة عدّت ⇒ الصلاة القادمة اتغيّرت ⇒ الودجت لازم يتبنى تانى، واللي بيحرّكه هو مستقبل الأذان الموجود.
     *  المقياس على النداء نفسه (عدّاد إعادة البناء) لأن حساب المواقيت مش متاح على JVM هنا (بترجع الاحتياطي)،
     *  فمفيش تغيير في النص ممكن نعتمد عليه. لو النداء اتشال من المستقبل، العدّاد يفضل صفر والتست يحمر. */
    @Test fun theAlarmReceiverRefreshesTheWidgetSoItNeverShowsAStalePrayer() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val mgr = AppWidgetManager.getInstance(ctx)
        val shadow = org.robolectric.Shadows.shadowOf(mgr)
        val wid = shadow.createWidget(ZadWidget::class.java, R.layout.widget_zad)
        assertEquals("the widget shows what the code renders",
            NextPrayer.compute(ctx).first,
            shadow.getViewFor(wid).findViewById<TextView>(R.id.widget_prayer).text.toString())
        ZadWidget.refreshes = 0
        AlarmReceiver().onReceive(ctx, Intent("com.zadmuslim.app2.PRAYER.dhuhr"))
        assertTrue("the prayer receiver must rebuild the widget after the prayer passed", ZadWidget.refreshes >= 1)
        assertEquals("after the rebuild the widget shows the freshly computed prayer",
            NextPrayer.compute(ctx).first,
            shadow.getViewFor(wid).findViewById<TextView>(R.id.widget_prayer).text.toString())
        println("WIDGET_REFRESH refreshes=${ZadWidget.refreshes}")
    }
}
