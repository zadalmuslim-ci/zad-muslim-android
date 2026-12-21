/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import java.util.Calendar
import java.util.TimeZone
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import zadcore.PrayerCalc

/**
 * منبّهات الصلوات الخمس (أمر المستخدم 2026-12-05 02:21).
 *
 * كل صلاة منبّه واحد one-shot عبر [AlarmScheduler]: لا تكرار، لا خدمة، لا WakeLock، لا مؤقّت.
 * إعادة التسليح في ثلاث لحظات فقط: وصول المنبّه، وإعادة التشغيل، وتغيّر المنطقة الزمنية أو الوقت.
 * الصوت لكل صلاة يُختار من الأصوات الأربعة؛ القناة تُسمّى بالصلاة والصوت معًا، فلا نحتاج تعديل قناة قائمة
 * (أندرويد لا يسمح بتغيير صوت قناة بعد إنشائها).
 */
object PrayerAlarms {
    /** الصلوات التى تُنبّه. الشروق ليس صلاة، فلا منبّه له. */
    val PRAYERS = listOf("fajr", "dhuhr", "asr", "maghrib", "isha")
    val LABEL = mapOf("fajr" to "الفجر", "dhuhr" to "الظهر", "asr" to "العصر", "maghrib" to "المغرب", "isha" to "العشاء")
    const val ACTION = "com.zadmuslim.app2.PRAYER"
    private const val BASE_REQ = 200

    fun reqOf(p: String): Int = BASE_REQ + PRAYERS.indexOf(p)
    fun actionFor(p: String): String = "$ACTION.$p"
    fun prayerOf(action: String?): String? = if (action == null) null else PRAYERS.firstOrNull { actionFor(it) == action }

    /** لحظة كل صلاة في يوم يبدأ عند [dayStartMillis]، من [PrayerCalc] نفسه. */
    /** The alarm's list, exactly: the five prayers that can be armed. */
    fun timesFor(dayStartMillis: Long, s: PrayerSettings.S, tzHours: Double = Double.NaN,
                 preciseSeconds: Boolean = false): Map<String, Long> =
        displayFor(dayStartMillis, s, tzHours, preciseSeconds).filterKeys { it in PRAYERS }

    /** The same computation, unfiltered, so the prayer screen shows the sunrise row the alarm never arms.
     *  V58: the screen used to call PrayerCalc.computeTimes itself with its own timezone offset while the alarm
     *  used this function at noon, so on a DST change day the screen and the alarm named different minutes.
     *  There is one function now: the screen renders this map and the alarm filters it. */
    fun displayFor(dayStartMillis: Long, s: PrayerSettings.S, tzHours: Double = Double.NaN,
                   preciseSeconds: Boolean = false): Map<String, Long> {
        val c = Calendar.getInstance().apply { timeInMillis = dayStartMillis }
        /* الإزاحة تُحسب من اليوم نفسه لا من «الآن»: عند تغيّر التوقيت (آخر جمعة أبريل في مصر) اليوم التالى
           يكون على إزاحة مختلفة، وحسابها من لحظة التسليح يزيح كل صلوات اليوم التالى ساعة كاملة. */
        // The offset is read at local NOON, not at midnight. On the day Egypt switches to summer time the day starts on
        // the old offset and ends on the new one; taking midnight's offset added a full hour to every prayer after the
        // change (24 Apr 2026: maghrib 19:20 instead of 18:20). Fixed by V44.
        val zone = java.time.ZoneId.systemDefault()
        val tzone = TimeZone.getDefault()
        val noon = Calendar.getInstance().apply {
            timeInMillis = dayStartMillis; set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        // V41: dstAuto=false يعنى «وقت قياسى ثابت» — الإزاحة القياسية للمنطقة بدون تحويل صيفى.
        // 2026-12-11 (بند ١٤): مصر بتاخد الصيفي من `TzOffset.dstActive` — وهي بترجع لقانون ٢٤/٢٠٢٣
        // (`zadcore.EgyptDst`) مش لقاعدة بيانات الجهاز. قبل كده السطر ده كان بيقرا `tzone.getOffset`
        // على طول، فالقاعدة القانونية كانت موصولة في TzOffset ومتخطّاة في حساب المواقيت نفسه.
        // غير مصر: نفس الفرق اللي الجهاز بيقوله (getOffset − rawOffset) — بيغطي مناطق بتقديم نص ساعة.
        val stdHours = tzone.rawOffset / 3_600_000.0
        val dstHours = when {
            !s.dstAuto -> 0.0
            TzOffset.isEgypt(tzone) -> if (TzOffset.dstActive(tzone, noon)) 1.0 else 0.0
            else -> (tzone.getOffset(noon) - tzone.rawOffset) / 3_600_000.0
        }
        val tz = if (tzHours.isNaN()) stdHours + dstHours else tzHours
        val t = PrayerCalc.computeTimes(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
            s.lat, s.lng, tz, s.method)
        val day = java.time.LocalDate.of(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
        val out = LinkedHashMap<String, Long>()
        for (p in t.keys) {
            val h = t[p] ?: continue
            // Local wall clock to a real instant through the zone's own rules, so a DST gap or overlap is resolved by
            // the timezone instead of by adding milliseconds to midnight.
            // V42: NaN أو ساعة خارج اليوم كانت بتتحوّل لـ٠٠:٠٠ بصمت (منبّه في وقت غلط بدون رسالة).
            // و٢٣:٥٩:٣٠+ كانت بتلف لـ٠٠:٠٠ في نفس اليوم، فتبقى في الماضي ويضيع منبّه الليلة.
            // V43: ساعة حقيقية بعد نص الليل (عشاء في مدينة عالية العرض بترجع ٢٤+) كانت بتترفض وتختفي من الجدول.
            // دلوقتي: أي ساعة في [0,48) بتتجدول باليوم المزاح، والـNaN والسالبة بس هي اللي تترفض.
            val inst = instantFor(day, h, zone, s.manualMin + AppClock.get(), preciseSeconds)
            if (inst == null) {
                ErrLog.log("ALARM", "hour refused: " + p + "=" + h)
                continue
            }
            out[p] = inst
        }
        return out
    }

    /**
     * V44: التحويل من ساعة محسوبة إلى لحظة حقيقية، دالة نقية بلا أندرويد ولا PrayerCalc — عشان تتقاس بتست JVM عادي.
     * ترجع null للساعة المرفوضة (NaN أو سالبة أو ≥٤٨)، وأي ساعة في [0,48) بتتجدول مع اليوم المزاح،
     * **وبالطبع لفوق لأقرب ثانية** — صفر تقريب لدقيقة.
     */
    internal fun instantFor(day: java.time.LocalDate, h: Double, zone: java.time.ZoneId, manualMin: Int,
                            preciseSeconds: Boolean = false): Long? {
        // 2026-12-13 (مراجعة nemotron، قرار main): الحد على `h` بقى [-24, 48) مش [0, 48).
        // كان `h < 0` بيرجّع null — والوقت السالب مش خيال: عند خطوط العرض العالية الفجر بيطلع قبل
        // نص الليل بالساعات، والقيمة بتوصل سالب. رفضها كان بيسقّط الصلاة كلها. دلوقتي بتتحوّل لتاريخ
        // اليوم اللي قبلها، وده الصح.
        // وبعدين: `dayShift` كان `totalSecs / 86400` — قسمة Kotlin بتقرّب **نحو الصفر**، فـ`-1800`
        // كانت بتطلع `dayShift=0` و`secs=-1800`، و`atTime(-0, -30, 0)` بيرمي استثناء. `floorDiv`/
        // `floorMod` بيدوّروا للأسفل، فالباقي دايماً في [0, 86400) والاستثناء مستحيل.
        if (!h.isFinite() || h <= -24.0 || h >= 48.0) return null
        // 2026-12-13 (قرار main، مقيس على ١٠٩ تست): التقريب **لدقيقة** هو أصل العيب، في الاتجاهين.
        //   · الفجر كان `floor` ⇒ القاهرة ٠٥:٠٩:١٣٫٣٧١ اتحادت ٠٥:٠٩:٠٠ = **١٣٫٣٧١ ثانية بدري**،
        //     ومكة ٤٦٫٨٧٥ بدري. والسبب حتمي: كسر الدقيقة نفسه.
        //   · و`ceil` للباقي كان بيأخّر لحد ٥٩ ثانية.
        // الحل: **دقة بالثانية، لفوق، لكل الصلوات** ⇒ صفر بدري بأي جزء من الثانية، وأقصى تأخير ثانية واحدة.
        // ده بيحقق القرارين: «الإعلان عند الوقت أو بعده أبدًا قبله» (١٩:٠٠)، و«الفجر يتقدّم مش يتأخر»
        // (التأخير اللي كان ٥٩ ثانية بقى ≤١). والـ1e-9 بتشيل ضجيج الفاصلة العائمة بس، مش تقريب.
        // 2026-12-13: باراميتر `fajr` اتشال — كان بلا أثر في الحساب (كود ميت)، وباراميتر بلا أثر
        // بيوهم القارئ إن فيه تقريبين. الحساب واحد لكل الصلوات: لفوق بالثانية.
        // 2026-12-14 (عيب مقيس: PrayerDstTest.transitionDayMaghribIsNotAnHourLate — متوقع ١٩:٢٨ وجايب ١٩:٢٧):
        // كان `Math.ceil(h * 3600.0)` = تقريب **بالثانية**، وده بيخالف القاعدة المكتوبة في LIMITS.md §10
        // («الإعلان في أول دقيقة عند الوقت المحسوب أو بعده، أبدًا قبله») وبيخالف `PrayerInstantTest` نفسه:
        // `at(12.9999)` لازم يطلع ١٣:٠٠، وبالثانية كان بيطلع ١٢:٥٩:٥٦ — يعني الشاشة بتكتب ١٢:٥٩ لصلاة
        // وقتها ١٢:٥٩:٥٦، والمستخدم يصلي قبل الوقت يدخل. التقريب دلوقتي **لدقيقة كاملة**، لفوق.
        // 2026-12-21 (main، مقيس): التسليح بيدقيقة كاملة كان بيأخّر فجر القاهرة 46629 مللي
        // (60 - 13.371 ثانية كسر الدقيقة)، ومكة 13125 — والتست بيسقّط أي تأخير > 1 ثانية.
        // القرار: العرض يفضل بالدقيقة (زي ما PrayerInstantTest بيشترط)، والتسليح بالثانية لفوق.
        val totalSecs = if (preciseSeconds) Math.ceil(h * 3600.0 - 1e-9).toLong()
        else Math.ceil(h * 60.0 - 1e-9).toLong() * 60L
        val dayShift = Math.floorDiv(totalSecs, 86400L)
        val secs = Math.floorMod(totalSecs, 86400L).toInt()
        val hh = secs / 3600; val mm = (secs % 3600) / 60; val ss = secs % 60
        // V41: the manual offset shifts the scheduling/display instant only; the computed prayer time is untouched.
        return TzOffset.apply(day.plusDays(dayShift).atTime(hh, mm, ss).atZone(zone).toInstant().toEpochMilli(), manualMin)
    }

    private fun midnight(now: Long): Long = Calendar.getInstance().apply {
        timeInMillis = now; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun nextMidnight(dayStart: Long): Long = Calendar.getInstance().apply {
        timeInMillis = dayStart; add(Calendar.DAY_OF_YEAR, 1)
    }.timeInMillis

    /** خطة اللحظة: الصلوات المفتوحة فقط، كل واحدة في أقرب occurrence بعد [now]. */
    fun plan(now: Long, s: PrayerSettings.S, tzHours: Double = Double.NaN): Map<String, Long> {
        val today = midnight(now)
        val t0 = timesFor(today, s, tzHours, preciseSeconds = true)
        val t1 = timesFor(nextMidnight(today), s, tzHours, preciseSeconds = true)
        val out = LinkedHashMap<String, Long>()
        for (p in PRAYERS) {
            if (!s.isOn(p)) continue
            val a = t0[p] ?: continue
            out[p] = if (a > now) a else (t1[p] ?: continue)
        }
        return out
    }

    /** V42: the instant we asked the platform for, carried to the receiver so the real drift can be measured. */
    const val EXTRA_SCHEDULED_AT = "scheduled_at"

    /**
     * تنبيه «قبل الأذان» — **مسار مستقل تمامًا** عن تنبيه الأذان.
     * [reqOf] بترجّع BASE_REQ + indexOf(p)، وأي اسم مش في [PRAYERS] بيرجّع -1، فلو استعملنا نفس الدالة
     * للتنبيه المسبق كل الصلوات هتتشارك كود طلب واحد (وبيتصادم كمان). عشان كده كود طلب وقناة خاصين.
     */
    const val PRE_REQ_BASE = 9000
    fun reqOfPre(p: String): Int = PRE_REQ_BASE + PRAYERS.indexOf(p)
    fun actionForPre(p: String): String = ACTION + ".pre." + p
    fun prayerOfPre(action: String?): String? =
        if (action == null) null else PRAYERS.firstOrNull { actionForPre(it) == action }

    private fun pendingPre(context: Context, p: String, scheduledAt: Long = 0L): PendingIntent {
        val i = Intent(context, AlarmReceiver::class.java).setAction(actionForPre(p))
            .putExtra(EXTRA_SCHEDULED_AT, scheduledAt)
        return PendingIntent.getBroadcast(context, reqOfPre(p), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun pending(context: Context, p: String, scheduledAt: Long = 0L): PendingIntent {
        val i = Intent(context, AlarmReceiver::class.java).setAction(actionFor(p))
            .putExtra(EXTRA_SCHEDULED_AT, scheduledAt)
        return PendingIntent.getBroadcast(context, reqOf(p), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /**
     * يجدول كل صلاة مفتوحة ويُلغي منبّه كل صلاة مقفولة. يُرجع عدد المنبّهات المجدولة الآن.
     * لا يُرمى استثناء أبدًا: فشل إذن أو جدولة يُسجَّل ويُرجع العدد الفعلى.
     */
    fun armAll(context: Context, now: Long = AppClock.nowMillis()): Int {
        App.boot(context)
        val s = PrayerSettings.load(context)
        // V86: إعدادات تالفة ⇒ مبنعيدش الجدولة بمواقيت القاهرة فوق منبّهات المستخدم القديمة؛
        // بنسيب اللي متسلّح زي ما هو وبنقول للمستخدم (userLine). أول تشغيل سليم مش متأثر (damaged=false).
        if (PrayerSettings.damaged) { ErrLog.log("PRAYER", "armAll skipped: stored prayer settings are damaged"); return 0 }
        // V42: DriftGuard was written and tested but never called from here, so a device that fires late kept
        // firing late. The compensation moves the SCHEDULING instant only; the computed prayer time is untouched.
        val comp = driftComp(context)
        var n = 0
        for ((p, at) in plan(now, s)) {
            val when_ = DriftGuard.adjustTrigger(at, comp, now)
            if (AlarmScheduler.scheduleOnce(context, when_, pending(context, p, when_)) != "failed") n++
            // التنبيه المسبق **إضافي**: الأذان فوقه اتجدول بالفعل ومستقل. الـtry لوحده وبيسجّل الفشل،
            // فلو أي حاجة هنا رمت الأذان بيفضل مجدول — الشرط ده مش تفصيلة، ده اللي بيمنع كسر الضمان.
            try {
                val pr = PrayerTracker.byId(p)
                val pre = if (pr == null) null else AdhanPrefs.preAdhanAt(when_, pr)
                if (pre != null && pre > now) AlarmScheduler.scheduleOnce(context, pre, pendingPre(context, p, pre))
            } catch (e: Exception) {
                ErrLog.log("ADHAN", "pre-adhan schedule skipped: " + e.javaClass.simpleName)
            }
        }
        for (p in PRAYERS) if (!s.isOn(p)) AlarmScheduler.cancel(context, pending(context, p))
        return n
    }

    private fun driftStore(context: Context) = DriftGuard.Store(java.io.File(context.filesDir, "drift.log"))

    /** The compensation the last ten alerts justify, in milliseconds. Zero when there is not enough evidence. */
    fun driftComp(context: Context): Long = Guard.safe("drift-comp", 0L) {
        val (entries, _) = driftStore(context).load()
        val st = DriftGuard.analyze(entries)
        if (st.compMillis != 0L) ErrLog.log("DRIFT", "compensating " + st.compMillis + "ms (" + st.reason + ")")
        if (st.stopped) ErrLog.log("DRIFT", "compensation stopped: " + st.reason)
        st.compMillis
    }

    /** Called by the receiver on every real fire: the only place the drift is measured. */
    fun recordDelivery(context: Context, scheduledAt: Long, actualAt: Long): Long = Guard.safe("drift-record", 0L) {
        val st = driftStore(context).recordAndAnalyze(scheduledAt, actualAt, actualAt)
        if (st.compMillis != 0L) ErrLog.log("DRIFT", "next arm compensates " + st.compMillis + "ms (" + st.reason + ")")
        st.compMillis
    }

    /**
     * 2026-12-11: كانت بتقرا **الصلاحية** بس، فتقول «شغالة» والتطبيق مقفول من النظام أو قناة الصلاة
     * مبلّكة — والتنبيه بيتشال بصمت. الحالة الحقيقية = التطبيق مسموح **و** القناة مفتوحة.
     */
    fun canNotify(context: Context): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm != null && !nm.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT < 33) return true
        return context.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED
    }

    /** ليه التنبيه مش هيظهر — مش «شغال/مش شغال» بس. */
    enum class NotifyState { OK, PERMISSION_DENIED, CHANNEL_BLOCKED }

    fun notifyState(context: Context): NotifyState = notifyState(context, PrayerSettings.load(context))

    fun notifyState(context: Context, s: PrayerSettings.S): NotifyState {
        if (!canNotify(context)) return NotifyState.PERMISSION_DENIED
        return if (blockedPrayer(context, s) != null) NotifyState.CHANNEL_BLOCKED else NotifyState.OK
    }

    /** قناة الصلاة نفسها مبلّكة من إعدادات النظام (أهمية NONE). */
    fun channelBlocked(context: Context, p: String, voice: String): Boolean {
        if (Build.VERSION.SDK_INT < 26) return false
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        val ch = nm.getNotificationChannel(channelId(p, voice)) ?: return false
        return ch.importance == NotificationManager.IMPORTANCE_NONE
    }

    /** أول صلاة **مفعّلة** وقناتها مقفولة. الصلاة المتوقفة مش عيب: مش هتنبّه أصلًا. */
    fun blockedPrayer(context: Context, s: PrayerSettings.S): String? =
        PRAYERS.firstOrNull { s.isOn(it) && channelBlocked(context, it, s.voiceOf(it)) }

    fun exactAllowed(context: Context): Boolean = AlarmScheduler.canExactNow(context)

    /**
     * النص العربي لحالة التنبيه — **المكان الوحيد اللي بيكتبها**. الرمز [NotifyState] هو العقد،
     * والنص عرض. التستات بتقيس الرمز، فتغيير الكلام هنا مش بيكسر تست.
     */
    fun notifyStateText(state: NotifyState, blocked: String? = null): String = when (state) {
        NotifyState.OK -> "الإشعارات شغالة"
        NotifyState.PERMISSION_DENIED -> "الإشعارات ممنوعة — إشعار الأذان مش هيظهر"
        NotifyState.CHANNEL_BLOCKED ->
            "قناة أذان " + (LABEL[blocked] ?: blocked.orEmpty()) + " مقفولة من إعدادات النظام — التنبيه مش هيظهر"
    }

    /** سطر حالة واحد يُعرض للمستخدم: العدد، والدقة، والإشعارات. لا يقول «شغّال» وهو مش شغّال. */
    fun status(context: Context, scheduled: Int = -1): String {
        val s = PrayerSettings.load(context)
        val open = PRAYERS.count { s.isOn(it) }
        val exact = if (exactAllowed(context)) "دقيق" else "غير دقيق (إذن المنبّه الدقيق مقفول)"
        val state = notifyState(context, s)
        val blocked = if (state == NotifyState.CHANNEL_BLOCKED) blockedPrayer(context, s) else null
        val n = if (scheduled >= 0) scheduled else open
        return "منبّهات الصلاة: $n من $open · $exact · " + notifyStateText(state, blocked)
    }

    private fun channelId(p: String, voice: String) = "adhan_${p}_$voice"

    /** صوت الأذان من res/raw؛ ولو الملف غير موجود يرجع null ويُستخدم صوت النظام. */
    fun soundUri(context: Context, voice: String): Uri? {
        val id = context.resources.getIdentifier("azan_$voice", "raw", context.packageName)
        if (id == 0) return null
        return Uri.parse("android.resource://" + context.packageName + "/raw/azan_" + voice)
    }

    fun ensureChannel(context: Context, p: String, voice: String): String {
        val id = channelId(p, voice)
        if (Build.VERSION.SDK_INT < 26) return id
        val nm = context.getSystemService(NotificationManager::class.java) ?: return id
        val ch = NotificationChannel(id, "أذان " + (LABEL[p] ?: p), NotificationManager.IMPORTANCE_HIGH)
        ch.description = "أذان " + (LABEL[p] ?: p) + " بالصوت المختار"
        ch.setShowBadge(true)
        val u = soundUri(context, voice)
        // 2026-12-11 (عيب مقيس: صوتين أذان في نفس اللحظة): القناة كانت بتشغّل نفس ملف الأذان، والخدمة
        // الأمامية كانت بتشغّله تاني بـMediaPlayer — الصوتين متراكبين. مسار واحد بس: الخدمة بتشغّل
        // الصوت، والقناة ساكتة (setSound(null)). الإشعار بيفضل يظهر، والزرار بيوقف الخدمة.
        // صوت القناة كان كمان USAGE_NOTIFICATION — بيتكتم في الصامت، فحتى لو فضل مش هيضرب.
        ch.setSound(null, null)
        nm.createNotificationChannel(ch)
        return id
    }

    /**
     * قناة الأذان البديلة — ناطقة. بتُستعمل **بس** لما المنبّه الدقيق مرفوض: المسار غير الدقيق مالوش
     * استثناء يسمح ببدء خدمة أمامية من الخلفية (قائمة الاستثناءات بتسمّي «exact alarm» بس)، وبدون الخدمة
     * مفيش صوت أصلًا. فالقناة دي هي الصوت الوحيد المتاح على المسار ده.
     *
     * **قناة جديدة مش تعديل على [channelId]:** المستند — «After you create a notification channel, you
     * can't change the notification behaviors... you can't change the importance level». والقناة القديمة
     * ساكنة بالتصميم عشان ما يحصلش صوتين في نفس اللحظة مع الخدمة.
     *
     * **USAGE_ALARM مش USAGE_NOTIFICATION:** التاني بيتكتم في الصامت وفي «عدم الإزعاج»، والأول بيضرب.
     */
    fun ensureFallbackChannel(context: Context, p: String, voice: String): String {
        val id = "adhan_fb_" + p + "_" + voice
        if (Build.VERSION.SDK_INT < 26) return id
        val nm = context.getSystemService(NotificationManager::class.java) ?: return id
        if (nm.getNotificationChannel(id) != null) return id
        val ch = NotificationChannel(id, "أذان " + (LABEL[p] ?: p) + " (تنبيه)", NotificationManager.IMPORTANCE_HIGH)
        ch.description = "صوت الأذان لما إذن المنبّه الدقيق مقفول"
        ch.setShowBadge(false)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        val u = soundUri(context, voice)
            ?: android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_ALARM)
        if (u != null) ch.setSound(u, attrs) else ch.setSound(null, null)
        ch.enableVibration(true)
        nm.createNotificationChannel(ch)
        return id
    }

    /**
     * تنبيه الصلاة على المسار غير الدقيق: إشعار ناطق بدل الخدمة الأمامية.
     * النص بيقول للمستخدم إن ده بديل — الوعد بصوت كامل من غير الصلاحية يبقى وعد ناقص.
     */
    fun notifyPrayerFallback(context: Context, p: String, voice: String) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val id = ensureFallbackChannel(context, p, voice)
        // 2026-12-12: الحارس الموحّد ([NotifyGuard]) بدل الخروج الصامت — بيسجّل المسار عشان الرئيسية تقوله.
        if (!NotifyGuard.allow(context, NotifyPaths.ADHAN_FALLBACK)) return
        val title = "حان الآن وقت صلاة " + (LABEL[p] ?: p)
        val body = "تنبيه صوتي قصير. الصوت الكامل محتاج تفعيل «المنبّه الدقيق» من إعدادات التطبيق."
        val open = PendingIntent.getActivity(context, reqOf(p) + 20, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(context, id)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(title + " — " + body))
            .setCategory(Notification.CATEGORY_ALARM)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        Guard.safe("adhan-notify-fallback", Unit) { nm.notify(reqOf(p), n) }
    }

    /** يعرض تنبيه الصلاة. بلا إذن إشعارات لا يرمى استثناء: يخرج بهدوء ويُسجَّل. */
    fun notifyPrayer(context: Context, p: String, voice: String) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val id = ensureChannel(context, p, voice)
        // 2026-12-12: الحارس الموحّد ([NotifyGuard]) بدل الخروج الصامت — بيسجّل المسار عشان الرئيسية تقوله.
        if (!NotifyGuard.allow(context, NotifyPaths.ADHAN)) return
        val open = PendingIntent.getActivity(context, reqOf(p) + 20, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(context, id)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("حان الآن وقت صلاة " + (LABEL[p] ?: p))
            .setContentText("زاد المسلم — الأذان")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        Guard.safe("adhan-notify", Unit) { nm.notify(reqOf(p), n) }
    }
}

/**
 * إعدادات الأذان: المدينة (إحداثياتها)، طريقة الحساب، أى صلاة تُنبّه، وصوت كل صلاة.
 * تُخزَّن مشفّرة عبر [CryptoStore] كسطر واحد، وتُقرأ من الـreceiver بعد إعادة التشغيل بدون حاجة لتحميل الحزم.
 */
object PrayerSettings {
    /** الافتراضى القطامى كما أمر المستخدم. */
    const val DEFAULT_VOICE = "16dce64a"

    /** [manualMin] is the V41 manual offset (TzOffset), applied to the scheduling/display instants only.
     *  Automatic DST is NOT applied here: the offset is already read at local noon inside displayFor (V44), so
     *  adding an hour for DST would shift every summer prayer twice. */
    class S(val lat: Double, val lng: Double, val method: String, val on: List<String>, val voice: Map<String, String>,
            val manualMin: Int = 0, val dstAuto: Boolean = true) {
        init { require(manualMin in -TzOffset.MAX_MANUAL_MIN..TzOffset.MAX_MANUAL_MIN) { "manual offset beyond ±60" } }
        fun isOn(p: String) = p in on
        /**
         * صوت الصلاة: المخصص لو موجود، وإلا **الاختيار العام للمؤذن** ([Muezzins.chosenOrRaw])، وإلا الافتراضي.
         * 2026-12-11 (أمر المالك): قبل كده كان بيرجع للافتراضي مباشرة، فالاختيار العام كان بيتقرأ في النسخ
         * الاحتياطي بس — المستخدم يختار مؤذن والشاشة تعرضه والمنبّه يمشي على القطامي.
         */
        fun voiceOf(p: String) = voice[p] ?: Muezzins.chosenOrRaw()
        fun withCity(lat: Double, lng: Double) = S(lat, lng, method, on, voice, manualMin, dstAuto)
        fun withMethod(m: String) = S(lat, lng, m, on, voice, manualMin, dstAuto)
        fun withOn(p: String, yes: Boolean) = S(lat, lng, method, if (yes) (on + p).distinct() else on.filter { it != p }, voice, manualMin, dstAuto)
        fun withVoice(p: String, v: String) = S(lat, lng, method, on, voice + (p to v), manualMin, dstAuto)
        fun withManualOffset(min: Int) = S(lat, lng, method, on, voice, min, dstAuto)
        fun withDstAuto(auto: Boolean) = S(lat, lng, method, on, voice, manualMin, auto)
    }

    /** القاهرة، الهيئة المصرية: نفس ما كان التطبيق يعرضه قبل الإعدادات. */
    val DEFAULT = S(30.0444, 31.2357, "egypt", PrayerAlarms.PRAYERS, emptyMap())

    @Volatile private var current: S = DEFAULT
    @Volatile private var loaded = false

    fun encode(s: S): String = "lat=${s.lat};lng=${s.lng};method=${s.method};on=${s.on.joinToString(",")};" +
        "v=" + s.voice.entries.joinToString(",") { it.key + ":" + it.value } +
        ";tz=" + s.manualMin + ";dst=" + s.dstAuto

    /** Null means "there is a stored value and it cannot be read". That is not the same as "nothing stored":
     *  returning DEFAULT for both put a user in Alexandria on Cairo times without telling him (V86). */
    fun decode(t: String?): S? {
        if (t.isNullOrBlank()) return null   // "nothing stored" is not "valid settings" (V86)
        return Guard.safe("prayer-settings", null as S?) {
            var lat = DEFAULT.lat; var lng = DEFAULT.lng; var method = DEFAULT.method
            var on: List<String> = PrayerAlarms.PRAYERS; val v = LinkedHashMap<String, String>()
            var manualMin = 0; var dstAuto = true
            for (part in t.split(";")) {
                val k = part.substringBefore("="); val x = part.substringAfter("=", "")
                when (k) {
                    "lat" -> lat = x.toDouble()
                    "lng" -> lng = x.toDouble()
                    "method" -> method = x
                    "on" -> on = x.split(",").filter { it in PrayerAlarms.PRAYERS }
                    "v" -> for (e in x.split(",")) if (e.contains(":")) v[e.substringBefore(":")] = e.substringAfter(":")
                    // V41: absent in an older stored line, which must keep working (defaults 0 / true).
                    "tz" -> manualMin = x.toIntOrNull()?.coerceIn(-TzOffset.MAX_MANUAL_MIN, TzOffset.MAX_MANUAL_MIN) ?: 0
                    "dst" -> dstAuto = x.toBooleanStrictOrNull() ?: true
                }
            }
            S(lat, lng, method, on, v, manualMin, dstAuto)
        }
    }

    /** True when stored settings exist but could not be read; the UI must say so instead of showing Cairo times. */
    @Volatile var damaged = false

    fun load(context: Context): S {
        if (loaded) return current
        val t = Guard.safe<String?>("prayer-read", null) { CryptoStore.read("prayer")?.let { String(it) } }
        val d = decode(t)
        if (d == null && t != null) { damaged = true; ErrLog.log("PRAYER", "stored prayer settings are unreadable — defaults are shown, the user must be told") }
        current = d ?: DEFAULT; loaded = true
        return current
    }

    /** الكتابة **متزامنة** عن قصد، نفس قرار DisplayModes: الحمولة أقل من ٣٠٠ بايت، وضياع قفل صلاة أو
     *  تغيير طريقة حساب مرئى للمستخدم — والأسوأ إن المنبّهات بتتسلّح بالحالة الجديدة، فلو العملية اتقتلت
     *  قبل الفلاش يفضل المنبّه شغّال على إعداد قديم. `writeNow` بترجع بعد ما البايتات تتفلش. */
    // WRITE-NOW-CAP: 256
    fun save(context: Context, s: S): Boolean {
        // 2026-12-13: `writeNow` بترجّع Boolean وكانت بتترمي، والحالة بتتحدث قبل القرص — يعني الشاشة
        // بتعرض مواقيت محفوظة وهي مش محفوظة.
        if (!CryptoStore.writeNow("prayer", encode(s).toByteArray())) { WriteFaults.fail("prayer-settings"); return false }
        current = s; loaded = true
        return true
    }

    /** للاختبارات: يُعيد الحالة إلى «لم تُقرأ بعد». */
    fun forget() { current = DEFAULT; loaded = false; damaged = false }
}

/**
 * كل منطق إعدادات الأذان في مكان واحد بلا واجهة: الشاشة تنادى الأكشنز فقط، والاختبارات تختبرها مباشرة.
 * كل أكشن يحفظ فورًا ويُعيد تسليح المنبّهات، ويُرجع العدد المجدول بعد التغيير.
 */
class AdhanSettingsState(val ctx: Context) {
    var s by androidx.compose.runtime.mutableStateOf(PrayerSettings.load(ctx))
        private set
    var scheduled by androidx.compose.runtime.mutableIntStateOf(0)
        private set

    init { rearm() }

    // SAFE-MAIN: بيتنادى من init الكلاس ومن شاشة الأذان — الاتنين على الـmain
    fun rearm(): Int { scheduled = PrayerAlarms.armAll(ctx); return scheduled }
    // SAFE-MAIN: كل مناديه دوال الأكشنز بتاعة الشاشة (toggle/setOn/setVoice…) — على الـmain
    // 2026-12-11: التسليح (armAll) بيتكلم مع AlarmManager. لو رمى، الاستثناء كان بيطلع من زرار الشاشة
    // ويبلع الاختيار اللي المستخدم لسه عمله — المفتاح يرجع مكانه والمستخدم مش فاهم ليه.
    // القرار بيتحفظ ويتعرض؛ فشل التسليح يتسجل ويظهر في سطر الحالة، مش يقلب الاختيار.
    private fun commit(n: PrayerSettings.S): Int {
        // 2026-12-13 (G212): النتيجة كانت بتتبلع — فشل حفظ المواقيت كان بيعدّي بلا أثر.
        if (!PrayerSettings.save(ctx, n)) ErrLog.log("PRAYER", "prayer settings not persisted")
        s = n
        return runCatching { rearm() }.getOrElse {
            ErrLog.log("PRAYER", "rearm after change failed: " + it.javaClass.simpleName); scheduled
        }
    }

    fun togglePrayer(p: String): Int = commit(s.withOn(p, !s.isOn(p)))
    fun setOn(p: String, on: Boolean): Int = commit(s.withOn(p, on))
    fun setVoice(p: String, voice: String): Int = commit(s.withVoice(p, voice))
    fun setCity(lat: Double, lng: Double): Int = commit(s.withCity(lat, lng))
    fun setMethod(m: String): Int = commit(s.withMethod(m))
    fun setManualOffset(min: Int): Int = commit(s.withManualOffset(min.coerceIn(-TzOffset.MAX_MANUAL_MIN, TzOffset.MAX_MANUAL_MIN)))
    fun nudgeManualOffset(delta: Int): Int = setManualOffset(s.manualMin + delta)
    fun setDstAuto(auto: Boolean): Int = commit(s.withDstAuto(auto))
}

/** تهيئة واحدة مشتركة بين الشاشة والـreceivers: القراءة المشفّرة تحتاج مفاتيح ومجلدًا. */
object App {
    @Volatile private var done = false
    /** The application context, set once at boot: screen probes need it to read an asset before any screen exists. */
    @Volatile var ctx: Context? = null
    fun boot(context: Context) {
        if (done) return
        synchronized(this) {
            if (done) return
            val c = context.applicationContext
            ctx = c
            Guard.safe("boot", Unit) { SafeMode.attach(java.io.File(c.filesDir, "safemode.txt")) }
            ErrLog.file = java.io.File(c.filesDir, "errors.log")
            KeyHolder.init(c); CryptoStore.init(c)
            // الأرقام: الإعداد بيتقرا بعد ما المخزن يتفتح، قبل أي شاشة.
            Digits.init()
            // 2026-12-21: السمة اللي المستخدم اختارها كانت مش بترجع عند الإقلاع —
            // `Themes22.Chosen.init()` كان معرّف ومش بيتنادى من أي مكان في الشجرة.
            Themes22.Chosen.init()
            // الفارق اليدوي وتصحيحا اليوم بيتقروا مرة واحدة بعد ما المخزن يتفتح، فالمواقيت والودجت
            // والتاريخ بيشوفوا نفس القيمة من غير ما كل شاشة تقرا الملف المشفّر بنفسها.
            AppClock.load(c); CalSettings.load(c)
            done = true
        }
    }
    /** للاختبارات فقط. */
    fun forget() { done = false }
}
