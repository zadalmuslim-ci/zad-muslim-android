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
        /** آخر نص اتبعت لكل ودجت — عشان ما نبعتش `updateAppWidget` بلا تغيير (IPC لكل ودجت). */
        @Volatile private var lastPushed: Map<Int, String> = emptyMap()

        /** سطر التاريخ ليوم واحد: قراءة `hijri.js` وتحليلها مرة لكل يوم، مش مع كل بناء. */
        @Volatile private var lineCache: Pair<LocalDate, String>? = null

        /** نتيجة بناء واحدة: الـRemoteViews + النصوص اللي بنقارنها قبل الدفع. */
        class Render(val views: RemoteViews, val prayer: String, val time: String, val dates: String)

        /** الودجت الحالي كـRemoteViews — بيتبنى من نفس دالة الشاشة، فمفيش نص مكتوب بالإيد. */
        fun views(context: Context): RemoteViews = render(context, false).views

        /**
         * @param small مقاس ١×١: العدّاد لوحده، وباقي السطور مخفية — نفس الـlayout، صفر ملف res زيادة.
         */
        fun render(context: Context, small: Boolean = false): Render {
            // 2026-12-11 (المالك): الودجت كان بيقرا hijri.js من الـassets بلا فحص توقيع — APK معدّل =
            // تاريخ هجري غلط = صلاة غلط. الفحص قبل أي قراءة، والفشل بيقول السبب بدل ما يعرض تاريخًا كاذبًا.
            if (!SignatureGuard.verify(context)) {
                val bad = RemoteViews(context.packageName, R.layout.widget_zad)
                bad.setTextViewText(R.id.widget_prayer, "التطبيق اتعدّل")
                bad.setTextViewText(R.id.widget_time, "—")
                bad.setTextViewText(R.id.widget_dates, "افتح التطبيق")
                bad.setOnClickPendingIntent(R.id.widget_root, open(context))
                if (small) {
                    bad.setViewVisibility(R.id.widget_prayer, android.view.View.GONE)
                    bad.setViewVisibility(R.id.widget_time, android.view.View.GONE)
                    bad.setViewVisibility(R.id.widget_dates, android.view.View.GONE)
                }
                return Render(bad, "التطبيق اتعدّل", "—", "افتح التطبيق")
            }
            val v = RemoteViews(context.packageName, R.layout.widget_zad)
            val pair = Guard.safe("widget-prayer", "المواقيت" to "غير متاحة الآن") {
                val t = NextPrayer.compute(context)
                t.first to t.second
            }
            val dates = Guard.safe("widget", "") { line(context, AppClock.gregorianToday(context)) }
            v.setTextViewText(R.id.widget_prayer, pair.first)
            v.setTextViewText(R.id.widget_time, pair.second)
            v.setTextViewText(R.id.widget_dates, dates)
            // ٢٠٢٦-١٢-١٢: الإقامة جنب اسم الصلاة القادمة — تفضيل المستخدم (مسجده أو تفضيلاته).
            // فاضي = مفيش تفضيل معروف ⇒ السطر بيتخفي، ومفيش رقم مخترع.
            val iqama = iqamaLine(context)
            if (iqama.isEmpty()) {
                v.setViewVisibility(R.id.widget_iqama, android.view.View.GONE)
            } else {
                v.setViewVisibility(R.id.widget_iqama, android.view.View.VISIBLE)
                v.setTextViewText(R.id.widget_iqama, iqama)
            }
            // العدّاد: `Chronometer` أصلي بعدّ تنازلي — النظام بيحرّكه، فمفيش ولا تحديث من التطبيق عشان يمشي.
            // الـbase بتوقيت `elapsedRealtime`، والهدف من **نفس** الحلقة اللي طلعت الاسم والوقت ([NextPrayer.nextAt]).
            val at = Guard.safe("widget-next-at", null as Long?) { NextPrayer.nextAt(context) }
            if (at != null) {
                val base = android.os.SystemClock.elapsedRealtime() + (at - System.currentTimeMillis())
                v.setChronometer(R.id.widget_count, base, null, true)
                v.setChronometerCountDown(R.id.widget_count, true)
            } else {
                v.setViewVisibility(R.id.widget_count, android.view.View.GONE)
            }
            if (small) {
                // ١×١: العدّاد بس. نفس الملف، فمفيش نسخة تانية من النصوص تتعارض مع دي.
                v.setViewVisibility(R.id.widget_prayer, android.view.View.GONE)
                v.setViewVisibility(R.id.widget_iqama, android.view.View.GONE)
                v.setViewVisibility(R.id.widget_time, android.view.View.GONE)
                v.setViewVisibility(R.id.widget_dates, android.view.View.GONE)
            }
            v.setOnClickPendingIntent(R.id.widget_root, open(context))
            // الإقامة جوه مفتاح المقارنة: لو اتغيّرت لازم الودجت يتدفع، وإلا بيفضل على الرقم القديم.
            return Render(v, pair.first, pair.second, dates + "\u0000" + (at ?: 0L) + "\u0000" + iqama)
        }

        /** «٢٦ هاتور ١٧٤٣ · ٢٥/٦/١٤٤٨ هـ» — both halves read from data, never typed by hand. */
        /** يعيد بناء الودجت على كل نسخه المثبّتة — بينادى عليه مستقبل الأذان لما الصلاة تتغيّر،
         *  فمفيش إعادة رسم دورية (updatePeriodMillis=0) والودجت مش بيقف على صلاة قديمة. */
        /** عدد مرات إعادة البناء — بيقراه التست ليثبت إن المستقبل بينادى عليه فعلًا. */
        @Volatile var refreshes: Int = 0

        /**
         * 2026-12-11: بينادي عليه مسار الأذان ٥ مرات في اليوم (بعد كل صلاة) + فتح التطبيق + بث النظام.
         * **بيمنع الدفع لو النصوص ما اتغيّرتش**: `updateAppWidget` نداء IPC لكل ودجت، والبث من اللانشر
         * (resize/تمرير عند بعض اللانشرات) كان بيكلّفه حتى لو الرقم نفسه.
         */
        fun refresh(context: Context) {
            refreshes++
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, ZadWidget::class.java))
            if (ids.isEmpty()) return
            var pushed = lastPushed
            for (id in ids) {
                val small = isSmall(mgr, id)
                val r = render(context, small)
                val key = (if (small) "s" else "l") + "\u0000" + r.prayer + "\u0000" + r.time + "\u0000" + r.dates
                if (lastPushed[id] == key) continue
                mgr.updateAppWidget(id, r.views)
                pushed = pushed + (id to key)
            }
            lastPushed = pushed
        }

        /**
         * مقاس الودجت من خيارات النظام. خيارات فاضية (أو صفر) معناها «مش معروف» ⇒ المقاس الكامل،
         * مش ١×١ — وإلا ودجت على لانشر مش بيدّي خيارات كان هيبقى ناقص من غير سبب.
         */
        private fun isSmall(mgr: AppWidgetManager, id: Int): Boolean {
            // فشل قراءة الخيارات ⇒ المقاس الكامل (نفس قرار الخيارات الفاضية فوق) — والاتنين ليهم سبب مسجّل
            // دلوقتي، عشان «ودجت كبير» ما يبقاش تفسيره مجهول لما اللانشر يرفض يرد.
            val o = try {
                mgr.getAppWidgetOptions(id)
            } catch (e: Throwable) {
                ErrLog.log("WIDGET", "appWidgetOptions " + id + " unreadable: " + e.javaClass.simpleName)
                return false
            }
            val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            if (w <= 0 || h <= 0) return false
            return w < 180 || h < 110
        }


        /** بداية اليوم المحلي — نفس الأساس اللي [PrayerAlarms.displayFor] بياخده. */
        private fun dayStart(context: Context): Long = java.util.Calendar.getInstance().apply {
            timeInMillis = AppClock.nowMillis(context)
            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        /**
         * «إقامة ٦:٢٠» للصلاة القادمة اللي الودجت بيعرضها — من نفس `displayFor` اللي الشاشة
         * والمنبّه بيستخدموه، ومن [IqamaRules] اللي تنبيه الإقامة بيتسلّح بيها. فاضي = مفيش تفضيل
         * معروف للصلاة دي (أو الصلاة القادمة الشروق، ومفيش إقامة له).
         */
        fun iqamaLine(context: Context): String = Guard.safe("widget-iqama", "") {
            val now = AppClock.nowMillis(context)
            val s = PrayerSettings.load(context)
            val offsets = MasjidStore.load(context)?.offsets ?: IqamaPrefs.load(context)
            for (d in longArrayOf(dayStart(context), dayStart(context) + 86_400_000L)) {
                val t = PrayerAlarms.displayFor(d, s)
                for (p in PrayerAlarms.PRAYERS) {
                    val at = t[p] ?: continue
                    if (at <= now) continue
                    val iq = IqamaRules.at(at, p, IqamaPrefs.offset(offsets, p)) ?: return@safe ""
                    val c = java.util.Calendar.getInstance().apply { timeInMillis = iq }
                    return@safe "إقامة " + ar("%02d:%02d".format(c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE)))
                }
            }
            ""
        }

        fun line(context: Context, today: LocalDate): String {
            lineCache?.let { c -> if (c.first == today) return c.second }
            val cop = Coptic.fromGregorian(today)
            val js = try { SafeRead.text(AssetIo.open(context, "hijri.js").bufferedReader()) } catch (e: Exception) { ErrLog.log("WIDGET", "hijri.js unreadable: ${e.message}"); "" }
            val hij = if (js.isEmpty()) "" else Calendars.hijriLabel(js, today, CalSettings.get(context))
            val left = "${cop[2]} ${Coptic.monthName(cop[1])} ${cop[0]}"
            val out = if (hij.isEmpty()) left else "$left · $hij"
            lineCache = today to out
            return out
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
