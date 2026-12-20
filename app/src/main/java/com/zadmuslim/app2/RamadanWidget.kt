/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/**
 * ودجت رمضان على الشاشة الرئيسية. عنوان الصلاة بيبقى اسم العدّاد، والوقت بيبقى العدّاد،
 * وسطر التاريخ بيبقى «رمضان ١٤ · الإفطار ٦:١٢ م».
 *
 * **2026-12-11 (عيب مقيس، أمر المالك):** العدّاد كان `setTextViewText` بنص محسوب لحظة البناء
 * ([RamadanCountdown.remaining]) — يعني «باقي ٤:٣٥» بيتجمّد لحد ما حد يفتح التطبيق، والودجت بيكدب.
 * وبقى `Chronometer` أصلي في `R.layout.widget_ramadan` بيتحرك جوّه النظام بلا أي تحديث من التطبيق.
 * (الملف ده هو ملف res الجديد الوحيد؛ كان في تعليق قديم «صفر ملف res جديد» — اتغيّر بالسبب.)
 */
class RamadanWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) appWidgetManager.updateAppWidget(id, views(context))
    }

    companion object {
        fun views(context: Context): RemoteViews {
            val v = RemoteViews(context.packageName, R.layout.widget_ramadan)
            val now = AppClock.nowMillis()
            val s = PrayerSettings.load(context)
            val today = AppClock.gregorianToday(context)
            val d0 = RamadanCountdown.dayStart(now)
            // timesFor مش plan: plan بيشيل الصلوات المقفولة، والعدّاد لازم يشتغل حتى لو تنبيه الصلاة مقفول.
            val t0 = PrayerAlarms.timesFor(d0, s)
            val t1 = PrayerAlarms.timesFor(RamadanCountdown.nextDayStart(d0), s)
            val fajrToday = t0["fajr"] ?: now
            val maghribToday = t0["maghrib"] ?: now
            val fajrTomorrow = t1["fajr"] ?: (now + 24L * 3600_000L)
            val pair = RamadanCountdown.target(now, fajrToday, maghribToday, fajrTomorrow)
            v.setTextViewText(R.id.widget_prayer, pair.first)
            // عدّاد أصلي: قاعدة الـChronometer بتوقيت `elapsedRealtime`، فالهدف بالوال-كوك بيتحوّل ليه.
            // النظام بيحرّكه بنفسه — صفر استيقاظ، وصفر `updateAppWidget` عشان العدّاد يمشي.
            val base = android.os.SystemClock.elapsedRealtime() + (pair.second - System.currentTimeMillis())
            v.setChronometer(R.id.widget_time, base, null, true)
            v.setChronometerCountDown(R.id.widget_time, true)
            v.setTextViewText(R.id.widget_dates, Guard.safe("ramadan-widget", "") { ZadWidget.line(context, today) })
            v.setOnClickPendingIntent(R.id.widget_root, open(context))
            return v
        }

        fun refresh(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            for (id in mgr.getAppWidgetIds(ComponentName(context, RamadanWidget::class.java)))
                mgr.updateAppWidget(id, views(context))
        }

        private fun open(context: Context): PendingIntent {
            val i = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            return PendingIntent.getActivity(
                context, 1, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
