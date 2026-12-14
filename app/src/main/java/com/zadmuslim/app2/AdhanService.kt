/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * خدمة الأذان الأمامية: بتشغّل صوت الأذان في نافذته، وبعد ما يخلص بتقفل نفسها وبتشيل إشعارها.
 *
 * ليه خدمة أصلًا: المنبّه بيصحّي التطبيق لحظة الأذان بس؛ لو العملية اتقتلت بعدها (روم شاومي/فيفو
 * بيقتلوا بسرعة) الصوت بيقطع. الخدمة الأمامية بتخلّي العملية عايشة لحد آخر الأذان، والإشعار
 * (أهمية LOW، بلا صوت) هو التمن اللي أندرويد بيطلبه مقابل ده.
 *
 * نوع الخدمة `mediaPlayback` لأنها بتشغّل صوت فعليًا، ومش `specialUse`: النوع ده ما بيحتاجش
 * تبرير في Play، و`FOREGROUND_SERVICE_MEDIA_PLAYBACK` هي صلاحيته من أندرويد ١٤.
 */
class AdhanService : Service() {

    companion object {
        /** قناة الإشعار: LOW وبلا صوت — الصوت من المشغّل نفسه، وإشعار صامت مش بيتقاطع معاه. */
        const val CHANNEL = "adhan"
        const val NOTIF_ID = 0xAD4A
        const val ACTION_START = "com.zadmuslim.app2.action.ADHAN_START"
        const val ACTION_STOP = "com.zadmuslim.app2.action.ADHAN_STOP"
        const val EXTRA_PRAYER = "prayer"
        const val EXTRA_VOICE = "voice"

        /** اختبار فقط: مشغّل بديل بدل MediaPlayer الحقيقي. بيرجّع دالة الإيقاف. */
        @Volatile var playback: ((Context, Uri, onDone: () -> Unit) -> (() -> Unit)?)? = null

        /** سقف أمان: لو المشغّل ما بلّغش بالانتهاء (ملف تالف مثلًا) الخدمة بتقفل بعد المدة دي. */
        @Volatile var maxMs: Long = 8 * 60_000L

        /** اختبار فقط: يخلّي startForeground يرمي — بيقيس إن الاستثناء ما بيقتلش العملية. */
        @Volatile var failStartForeground: Boolean = false

        /**
         * 2026-12-11: الـusage اللي بيتحط على MediaPlayer — مصدر واحد.
         * القرار: USAGE_ALARM عشان الأذان يضرب في الصامت و«عدم الإزعاج»؛ USAGE_MEDIA/USAGE_NOTIFICATION
         * بيتكتموا. التست بيقيس الدالة دي، والخدمة بتستعملها، فمفيش نسخة تانية من الرقم.
         */
        fun playbackAttributes(): AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()

        /** نفس الـintent اللي [start] بيبعته — بيتستعمل في التستات عشان الاختبار يبعت نفس الشكل. */
        fun startIntent(ctx: Context, prayer: String, voice: String): Intent =
            Intent(ctx, AdhanService::class.java).setAction(ACTION_START)
                .putExtra(EXTRA_PRAYER, prayer).putExtra(EXTRA_VOICE, voice)

        fun start(ctx: Context, prayer: String, voice: String) {
            val i = startIntent(ctx, prayer, voice)
            try {
                if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
            } catch (e: Exception) {
                // FailOpen على الإشعار: الأذان نفسه بيتنادى من PrayerAlarms قبل كده، فالخدمة رفاهية للصوت.
                ErrLog.log("ADHAN", "foreground service refused: " + e.javaClass.simpleName)
            }
        }

        fun stop(ctx: Context) {
            try {
                ctx.startService(Intent(ctx, AdhanService::class.java).setAction(ACTION_STOP))
            } catch (e: Exception) {
                ErrLog.log("ADHAN", "stop refused: " + e.javaClass.simpleName)
            }
        }

        /** القناة مرة واحدة: LOW، بلا صوت، بلا اهتزاز. بتفضل موجودة بعد ما الخدمة تقفل. */
        fun ensureChannel(ctx: Context): String {
            if (Build.VERSION.SDK_INT < 26) return CHANNEL
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return CHANNEL
            if (nm.getNotificationChannel(CHANNEL) == null) {
                val ch = NotificationChannel(CHANNEL, "الأذان شغّال", NotificationManager.IMPORTANCE_LOW)
                ch.description = "إشعار صامت بيقول إن الأذان شغّال، وفيه زرار إيقاف"
                ch.setSound(null, null)
                ch.enableVibration(false)
                ch.setShowBadge(false)
                nm.createNotificationChannel(ch)
            }
            return CHANNEL
        }
    }

    private var player: MediaPlayer? = null
    private var stopPlayback: (() -> Unit)? = null
    /* 2026-12-14: حارس السقف كان `Handler.postDelayed` — إيقاظ مجدول باسمه الممنوع في بوابة الطاقة
       (`BatteryRulesTest.noBackgroundWorkOrWakelocksInMainSource`)، وبيحتاج `removeCallbacks` في مكانين
       عشان ما يضربش بعد ما الخدمة تقفل. مهمة واحدة بتحل الاتنين: `delay` بينلغي بالإلغاء، ومفيش رسالة
       فاضلة في الطابور. السلوك هو هو — لو المشغّل ما بلّغش بالانتهاء، `finishPlayback` بتتنفّذ بعد `maxMs`. */
    private val scope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate
    )
    private var guardJob: kotlinx.coroutines.Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    /** 2026-12-14: الحارس مهمة في الـscope — الخدمة اللي بتتقفل لازم تلغيها، وإلا `delay` بيفضل معلّق.
     *  `CoroutineScope.cancel()` **دالة امتداد** في `kotlinx.coroutines`، والاستيراد فوق إلزامي —
     *  من غيره الكومبايل بيفشل بـ`Unresolved reference 'cancel'` (اتقاس على 51a44a46). */
    override fun onDestroy() {
        guardJob?.cancel(); guardJob = null
        scope.cancel()
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            finishPlayback()
            return START_NOT_STICKY
        }
        val prayer = intent?.getStringExtra(EXTRA_PRAYER).orEmpty()
        val voice = intent?.getStringExtra(EXTRA_VOICE) ?: PrayerSettings.DEFAULT_VOICE
        // 2026-12-11: startForeground بلا حماية كان لو رمى (SecurityException أو روم بيقيّد الخدمات)
        // الاستثناء بيطلع من onStartCommand ويقتل العملية في لحظة الأذان. النتيجة: مفيش أذان ومفيش إشعار.
        // بنمسكه ونسجّله، وبنحاول نعرض إشعار عادي بدل الخدمة؛ الصوت مابيتشغّلش عشان ما نعدش نضرب أذان
        // من غير خدمة أمامية (العملية تتقتل في نصّه).
        val fgOk = try {
            if (failStartForeground) throw SecurityException("startForeground refused (test)")
            startForeground(NOTIF_ID, buildNotification(prayer))
            true
        } catch (e: Throwable) {
            ErrLog.log("ADHAN", "startForeground refused: " + e.javaClass.simpleName + " — adhan skipped, user is told")
            false
        }
        if (!fgOk) {
            // 2026-12-12: الإشعار الصامت هنا كان بيسيب المستخدم بلا أي صوت لما الخدمة تترفض. القناة الناطقة
            // (adhan_fb_*) بتشغّل صوت الأذان بـUSAGE_ALARM، والخدمة مش شغالة في الحالة دي فمفيش صوت مكرر.
            PrayerAlarms.notifyPrayerFallback(this, prayer, voice)
            finishPlayback()
            return START_NOT_STICKY
        }
        play(prayer, voice)
        guardJob?.cancel()
        guardJob = scope.launch { delay(maxMs); finishPlayback() }
        return START_NOT_STICKY
    }

    private fun play(prayer: String, voice: String) {
        stopPlayback?.invoke()
        stopPlayback = null
        val uri = PrayerAlarms.soundUri(this, voice)
        // المشغّل المحقون (تستات) بيتنادى قبل فحص الأصل: التست بيقيس دورة حياة الخدمة، مش وجود الملف.
        val injected = playback
        if (injected != null) {
            stopPlayback = injected(this, uri ?: Uri.EMPTY, { finishPlayback() })
            return
        }
        if (uri == null) {
            ErrLog.log("ADHAN", "no sound asset for voice " + voice + " — service stops")
            finishPlayback()
            return
        }
        // 2026-12-11 (قرار المالك: «الأذان يضرب في الصامت»): كان USAGE_MEDIA وده بيتكتم في الصامت
        // و«عدم الإزعاج». USAGE_ALARM هو السلوك المعلن للصلاة، ومتوافق مع قناة الإشعار.
        // 2026-12-12 (تسريب مقيس): لو `prepare`/`start` رموا، المشغّل كان بيتساب بلا `release` — كائن
        // MediaPlayer أصلي بيتعلّق لحد الـGC (والـfinalizer مش مضمون). المرجع للتنضيف برّه الـtry.
        var created: MediaPlayer? = null
        try {
            val mp = MediaPlayer()
            created = mp
            mp.setAudioAttributes(playbackAttributes())
            // «صامت للصلاة دي» (AdhanPrefs): مستوى صوت صفر — التنبيه بيوصل والخدمة شغالة زي ما هي.
            // السطر ده بعد فحص `uri == null` فوق، فالفشل (مفيش أصل صوت) بيفضل مسموع ١٫٠ مش صامت،
            // ومفيش `return` جديد هنا ولا لمسة على USAGE_ALARM ولا على القناة.
            val vol = AdhanPrefs.volumeFor(PrayerTracker.byId(prayer) ?: PrayerTracker.Prayer.FAJR)
            mp.setVolume(vol, vol)
            mp.setDataSource(this, uri)
            mp.setOnCompletionListener { finishPlayback() }
            mp.setOnErrorListener { _, _, _ -> finishPlayback(); true }
            mp.prepare()
            mp.start()
            player = mp
        } catch (e: Exception) {
            ErrLog.log("ADHAN", "playback failed: " + e.javaClass.simpleName)
            runCatching { created?.release() }
            player = null
            finishPlayback()
        }
    }

    /** نهاية الأذان: وقّف الصوت، اشيل الإشعار، واقفل الخدمة. آمنة لو اتنادت أكتر من مرة. */
    private fun finishPlayback() {
        guardJob?.cancel(); guardJob = null
        stopPlayback?.invoke()
        stopPlayback = null
        // 2026-12-12: كان `stop()` و`release()` في نفس الـtry — لو `isPlaying`/`stop` رموا (مشغّل في حالة
        // خطأ)، `release()` كان بيتخطى والتسريب يفضل. كل خطوة لوحدها دلوقتي، و`release` مضمونة.
        player?.let { p ->
            runCatching { if (p.isPlaying) p.stop() }
                .onFailure { ErrLog.log("ADHAN", "stop failed: " + it.javaClass.simpleName) }
            runCatching { p.release() }
                .onFailure { ErrLog.log("ADHAN", "release failed: " + it.javaClass.simpleName) }
        }
        player = null
        try {
            if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
        } catch (e: Exception) {
            ErrLog.log("ADHAN", "stopForeground failed: " + e.javaClass.simpleName)
        }
        stopSelf()
    }

    private fun buildNotification(prayer: String): Notification {
        val id = ensureChannel(this)
        val open = PendingIntent.getActivity(
            this, NOTIF_ID + 1, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this, NOTIF_ID + 2,
            Intent(this, AdhanService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = if (prayer.isEmpty()) "الأذان شغّال" else "أذان " + (PrayerAlarms.LABEL[prayer] ?: prayer)
        return Notification.Builder(this, id)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText("بيشتغل دلوقتي — بيقفل لوحده لما يخلص")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?, "إيقاف", stopIntent).build())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()
    }
}
