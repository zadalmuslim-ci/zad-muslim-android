/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import zadcore.Coptic
import java.time.LocalDate

/**
 * ودجت الشاشة الرئيسية — بند M4. الـmanifest كان بيعلن `.ZadWidget` و`@xml/widget_zad_info` من غير كلاس ولا ملف،
 * فالمكوّن كان بيتعلن ومش موجود. الكلاس ده + `res/xml/widget_zad_info.xml` + `res/layout/widget_zad.xml`
 * بيكمّلوا التلاتة، والخلفية من `res/drawable/widget_glass.xml` المشحون.
 *
 * القاعدة: الودجت بيقرا من [NextPrayer.compute] — نفس مصدر الشاشة، واللي بدوره من `PrayerAlarms.displayFor`
 * اللي المنبّه بيستخدمها. فالصلاة اللي بتتعرض هي اللي هتأذّن. وتحتها سطر التاريخ من نفس الملفين المشحونين.
 * صفر صلاحية جديدة، صفر شبكة، صفر منبّه: التحديث من النظام عند إضافة الودجت وعند فتح التطبيق (updatePeriodMillis=0).
 */
class ZadWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) appWidgetManager.updateAppWidget(id, views(context))
    }

    companion object {
        /** الودجت الحالي كـRemoteViews — بيتبنى من نفس دالة الشاشة، فمفيش نص مكتوب بالإيد. */
        fun views(context: Context): RemoteViews {
            // 2026-12-11 (المالك): الودجت كان بيقرا hijri.js من الـassets بلا فحص توقيع — APK معدّل =
            // تاريخ هجري غلط = صلاة غلط. الفحص قبل أي قراءة، والفشل بيقول السبب بدل ما يعرض تاريخًا كاذبًا.
            if (!SignatureGuard.verify(context)) {
                val bad = RemoteViews(context.packageName, R.layout.widget_zad)
                bad.setTextViewText(R.id.widget_prayer, "التطبيق اتعدّل")
                bad.setTextViewText(R.id.widget_time, "—")
                bad.setTextViewText(R.id.widget_dates, "افتح التطبيق")
                bad.setOnClickPendingIntent(R.id.widget_root, open(context))
                return bad
            }
            val v = RemoteViews(context.packageName, R.layout.widget_zad)
            val pair = Guard.safe("widget-prayer", "المواقيت" to "غير متاحة الآن") {
                val t = NextPrayer.compute(context)
                t.first to t.second
            }
            v.setTextViewText(R.id.widget_prayer, pair.first)
            v.setTextViewText(R.id.widget_time, pair.second)
            v.setTextViewText(R.id.widget_dates, Guard.safe("widget", "") { line(context, AppClock.gregorianToday(context)) })
            v.setOnClickPendingIntent(R.id.widget_root, open(context))
            return v
        }

        /** «٢٦ هاتور ١٧٤٣ · ٢٥/٦/١٤٤٨ هـ» — both halves read from data, never typed by hand. */
        /** يعيد بناء الودجت على كل نسخه المثبّتة — بينادى عليه مستقبل الأذان لما الصلاة تتغيّر،
         *  فمفيش إعادة رسم دورية (updatePeriodMillis=0) والودجت مش بيقف على صلاة قديمة. */
        /** عدد مرات إعادة البناء — بيقراه التست ليثبت إن المستقبل بينادى عليه فعلًا. */
        @Volatile var refreshes: Int = 0

        fun refresh(context: Context) {
            refreshes++
            val mgr = AppWidgetManager.getInstance(context)
            for (id in mgr.getAppWidgetIds(ComponentName(context, ZadWidget::class.java)))
                mgr.updateAppWidget(id, views(context))
        }

        fun line(context: Context, today: LocalDate): String {
            val cop = Coptic.fromGregorian(today)
            val js = try { SafeRead.text(context.assets.open("hijri.js").bufferedReader()) } catch (e: Exception) { ErrLog.log("WIDGET", "hijri.js unreadable: ${e.message}"); "" }
            val hij = if (js.isEmpty()) "" else Calendars.hijriLabel(js, today, CalSettings.get(context))
            val left = "${cop[2]} ${Coptic.monthName(cop[1])} ${cop[0]}"
            return if (hij.isEmpty()) left else "$left · $hij"
        }

        private fun open(context: Context): PendingIntent {
            val i = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            return PendingIntent.getActivity(
                context, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
