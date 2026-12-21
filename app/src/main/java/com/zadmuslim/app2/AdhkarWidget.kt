/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import zadcore.Quran
import java.time.LocalDate

/**
 * ودجت الأذكار — «ذكر اليوم» من `assets/adhkar_hisn61.json` بنفس القارئ اللي شاشة الأذكار بتستخدمه
 * ([AdhkarData.parse])، فالنص اللي على الودجت هو اللي على الشاشة بالحرف: صفر نص مكتوب بالإيد،
 * وصفر عدد مخترع، والمصدر بيتعرض بس لما الأصل فيه مصدر ([AdhkarData.Dhikr.sourceLine]).
 *
 * **الاختيار اليومي:** الفهرس = `epochDay % عدد الأذكار` — دالة ثابتة من التاريخ، مش قايمة مكتوبة
 * ومش عشوائية. اليوم بيتغيّر على أول منبّه صلاة بعد نص الليل، وده نفس مسار تحديث ودجت الصلاة
 * ([ZadWidget.refresh])، فمفيش منبّه جديد ولا إيقاظ إضافي.
 *
 * **صفر صلاحية جديدة:** الودجت بيقرا من الأصول مباشرة ([SafeRead]) بعد فحص التوقيع، زي ودجت الصلاة؛
 * مش محتاج `App.boot` ولا شبكة ولا `AlarmManager`. و`updatePeriodMillis=0` ⇒ مفيش إعادة رسم دورية.
 *
 * **آية اليوم (٢٠٢٦-١٢-٢٢):** محمد طلب «ودجت أذكار/آية اليوم» بالحرف، وكان المنفّذ أذكار بس.
 * السطر الجديد بياخد الآية بنفس قاعدة الذكر: فهرس ثابت من التاريخ (`epochDay % عدد الآيات`) فوق
 * `quran.js` المشحون (٦٢٣٦ آية، مجمع الملك فهد · حفص V3.0) — مش قايمة مكتوبة بالإيد، والنص بيتعرض
 * بالحرف من الأصل. الاختيار بيتحسب مرة واحدة في اليوم ([ayahOfDay] بيتكاش)، فالتكلفة قراءة واحدة
 * لـ`quran.js` في أول تحديث بعد نص الليل — نفس تحديث الصلاة، صفر منبّه جديد وصفر صلاحية.
 */
class AdhkarWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) appWidgetManager.updateAppWidget(id, views(context))
    }

    companion object {
        /** آخر ذكر اتقرا ليومه — القراءة والتحليل مرة واحدة لكل يوم، مش مع كل بناء. */
        @Volatile private var cache: Pair<LocalDate, AdhkarData.Dhikr?>? = null

        /** آخر نص اتبعت لكل ودجت — عشان ما نبعتش `updateAppWidget` بلا تغيير (IPC لكل ودجت). */
        @Volatile private var lastPushed: Map<Int, String> = emptyMap()

        /** آية اليوم كما هي من الأصل المشحون: اسم السورة ورقم الآية جوه السورة، والنص بالحرف. */
        class AyahLine(val surah: String, val number: Int, val text: String)

        /** آخر آية اتقرا ليومها — التحليل مرة واحدة لكل يوم، مش مع كل بناء. */
        @Volatile private var ayahCache: Pair<LocalDate, AyahLine?>? = null

        /** نتيجة بناء واحدة: الـRemoteViews + النصوص اللي بنقارنها قبل الدفع. */
        class Render(val views: RemoteViews, val title: String, val text: String, val ayah: String, val source: String)

        fun views(context: Context): RemoteViews = render(context).views

        fun render(context: Context): Render {
            val v = RemoteViews(context.packageName, R.layout.widget_adhkar)
            // نفس قاعدة ودجت الصلاة: مفيش قراءة أصل قبل فحص التوقيع — APK معدّل = ذكر مزيّف.
            if (!SignatureGuard.verify(context)) {
                v.setTextViewText(R.id.widget_adhkar_title, "التطبيق اتعدّل")
                v.setTextViewText(R.id.widget_adhkar_text, "افتح التطبيق")
                v.setViewVisibility(R.id.widget_adhkar_ayah, android.view.View.GONE)
                v.setTextViewText(R.id.widget_adhkar_source, "—")
                v.setOnClickPendingIntent(R.id.widget_adhkar_root, open(context))
                return Render(v, "التطبيق اتعدّل", "افتح التطبيق", "", "—")
            }
            val today = AppClock.gregorianToday(context)
            val d = Guard.safe("widget-adhkar", null as AdhkarData.Dhikr?) { pick(context, today) }
            val title = d?.chapter?.takeIf { it.isNotBlank() } ?: "ذكر اليوم"
            val text = d?.text?.takeIf { it.isNotBlank() } ?: "افتح التطبيق لقراءة الأذكار"
            val source = d?.sourceLine()?.takeIf { it.isNotBlank() } ?: if (d == null) "—" else "حصن المسلم"
            v.setTextViewText(R.id.widget_adhkar_title, title)
            v.setTextViewText(R.id.widget_adhkar_text, text)
            v.setTextViewText(R.id.widget_adhkar_source, source)
            // آية اليوم: نص من الأصل + سطر السورة/الرقم. مفيش آية ⇒ السطر بيتخفي (مفيش نص مخترع).
            val ay = Guard.safe("widget-ayah", null as AyahLine?) { ayahOfDay(context, today) }
            val ayahLine = if (ay == null) "" else ay.text + "\n" + "سورة " + ay.surah + " · " + ar(ay.number.toString())
            if (ayahLine.isEmpty()) {
                v.setViewVisibility(R.id.widget_adhkar_ayah, android.view.View.GONE)
            } else {
                v.setViewVisibility(R.id.widget_adhkar_ayah, android.view.View.VISIBLE)
                v.setTextViewText(R.id.widget_adhkar_ayah, ayahLine)
            }
            v.setOnClickPendingIntent(R.id.widget_adhkar_root, open(context))
            return Render(v, title, text, ayahLine, source)
        }

        /**
         * آية اليوم: فهرس ثابت من التاريخ فوق آيات `quran.js` المشحون — مش عشوائي ومش قايمة بإيد.
         * `today` معامل مش قراءة داخلية، فالتست بيقيس يومين مختلفين على نفس القاعدة.
         */
        fun ayahOfDay(context: Context, today: LocalDate): AyahLine? {
            ayahCache?.let { c -> if (c.first == today) return c.second }
            val js = try {
                SafeRead.text(AssetIo.open(context, "quran.js").bufferedReader())
            } catch (e: Exception) {
                ErrLog.log("WIDGET", "quran.js unreadable: " + e.message)
                ""
            }
            val surahs = if (js.isEmpty()) emptyList() else runCatching { Quran.parse(js) }.getOrElse {
                ErrLog.log("WIDGET", "quran.js unparsable: " + it.message)
                emptyList()
            }
            val total = surahs.sumOf { it.verses.size }
            if (total <= 0) {
                ayahCache = today to null
                return null
            }
            var k: Int = (((today.toEpochDay() % total) + total) % total).toInt()
            for (s in surahs) {
                if (k < s.verses.size) {
                    val line = AyahLine(s.name, k + 1, s.verses[k])
                    ayahCache = today to line
                    return line
                }
                k -= s.verses.size
            }
            ayahCache = today to null
            return null
        }

        /**
         * ذكر اليوم: فهرس ثابت من التاريخ فوق قايمة الأذكار المشحونة.
         * `today` معامل مش قراءة داخلية — التست بيقيس يومين مختلفين على نفس القاعدة.
         */
        fun pick(context: Context, today: LocalDate): AdhkarData.Dhikr? {
            cache?.let { c -> if (c.first == today) return c.second }
            val js = try {
                SafeRead.text(context.assets.open("adhkar_hisn61.json").bufferedReader())
            } catch (e: Exception) {
                ErrLog.log("WIDGET", "adhkar_hisn61.json unreadable: " + e.message)
                ""
            }
            val list = if (js.isEmpty()) emptyList() else AdhkarData.parse(js)
            if (list.isEmpty()) {
                cache = today to null
                return null
            }
            val day = today.toEpochDay()
            val d = list[(((day % list.size) + list.size) % list.size).toInt()]
            cache = today to d
            return d
        }

        /** يعيد بناء الودجت على كل نسخه المثبّتة، وبيمنع الدفع لو النصوص ما اتغيّرتش. */
        fun refresh(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, AdhkarWidget::class.java))
            if (ids.isEmpty()) return
            var pushed = lastPushed
            for (id in ids) {
                val r = render(context)
                val key = r.title + "\u0000" + r.text + "\u0000" + r.ayah + "\u0000" + r.source
                if (lastPushed[id] == key) continue
                mgr.updateAppWidget(id, r.views)
                pushed = pushed + (id to key)
            }
            lastPushed = pushed
        }

        private fun open(context: Context): PendingIntent {
            val i = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            return PendingIntent.getActivity(
                context, 2, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
