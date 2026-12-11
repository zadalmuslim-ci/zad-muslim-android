/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * إعدادات إشعار الصلاة — **لكل صلاة لوحدها**، في نفس المخزن المشفّر ([CryptoStore]) بمفتاح لكل صلاة
 * ولكل إعداد: التنبيه قبل الأذان · الصامت · الصوت.
 *
 * **ضمان الأذان مش بيتلمس:** الصامت هنا **مستوى صوت صفر** ([volumeFor] = ٠f)، مش إلغاء للخدمة ولا
 * للتنبيه. الأذان بيتنادى زي ما هو، والإشعار بيتعرض زي ما هو، والفرق الوحيد إن الصوت مش مسموع.
 * الخدمة بتاخد الرقم ده من مكان واحد، فمفيش نسخة تانية من القرار.
 *
 * **التنبيه قبل الأذان** دالة حسابية بحتة ([preAdhanAt]): بتاخد وقت الأذان وترجّع وقت التنبيه أو
 * `null` لو الإعداد صفر — فالجدولة تقدر تضيف تنبيه تاني من غير ما تلمس تنبيه الأذان نفسه.
 */
object AdhanPrefs {

    /** درجات التنبيه المسموحة — ٥ · ١٠ · ١٥ · صفر (مقفول). */
    val LEADS = intArrayOf(0, 5, 10, 15)

    /**
     * 2026-12-11 (عيب مقيس · أمر المالك): القايمة كانت `["makkah","madinah","egypt","alaqsa"]` مكتوبة بالإيد،
     * ومفيش `res/raw/azan_makkah.ogg` ولا أي واحد منهم — فكل صوت في الشاشة كان بلا ملف، والمعاينة بترجّع
     * «فشل: مفيش ملف صوت». القايمة بقت **من الملفات نفسها**: [Muezzins.rawKeys] بيقرا حقول `R.raw` اللي
     * اسمها `azan_*`، فأي مفتاح هنا له ملف بالضرورة، وأي ملف جديد بيظهر لوحده بلا كود.
     * والافتراضي هو نفسه اللي المنبّه بيمشي عليه ([PrayerSettings.DEFAULT_VOICE]) — مصدر واحد للقرار.
     */
    val VOICES: List<String> get() = Muezzins.rawKeys().sorted()

    const val DEFAULT_VOICE = PrayerSettings.DEFAULT_VOICE

    private fun k(p: PrayerTracker.Prayer, f: String) = "adhan_" + f + "_" + p.id

    private fun readInt(key: String, def: Int): Int = Guard.safe("adhan-read", def) {
        CryptoStore.read(key)?.let { String(it) }?.trim()?.toIntOrNull() ?: def
    }

    private fun writeInt(key: String, v: Int) {
        Guard.safe("adhan-write", false) { CryptoStore.writeNow(key, v.toString().toByteArray()) }
    }

    /** دقايق التنبيه قبل الأذان لهذه الصلاة (٠ = مقفول). */
    fun lead(p: PrayerTracker.Prayer): Int = readInt(k(p, "lead"), 0).let { if (it in LEADS) it else 0 }

    fun setLead(p: PrayerTracker.Prayer, minutes: Int) {
        if (minutes !in LEADS) return
        writeInt(k(p, "lead"), minutes)
    }

    /** الصامت للصلاة دي: التنبيه شغّال، الصوت صفر. */
    fun silent(p: PrayerTracker.Prayer): Boolean = readInt(k(p, "silent"), 0) == 1

    fun setSilent(p: PrayerTracker.Prayer, on: Boolean) = writeInt(k(p, "silent"), if (on) 1 else 0)

    /** الصوت المختار للصلاة دي. */
    fun voice(p: PrayerTracker.Prayer): String = Guard.safe("adhan-voice", DEFAULT_VOICE) {
        val v = CryptoStore.read(k(p, "voice"))?.let { String(it) }?.trim() ?: ""
        if (v in VOICES) v else DEFAULT_VOICE
    }

    fun setVoice(p: PrayerTracker.Prayer, voice: String) {
        if (voice !in VOICES) return
        Guard.safe("adhan-voice-w", false) { CryptoStore.writeNow(k(p, "voice"), voice.toByteArray()) }
    }

    /**
     * مستوى صوت الأذان لهذه الصلاة: **صفر لو «صامت»، و١ غير كده**.
     * الخدمة بتاخد الرقم ده مباشرة — مفيش أي مسار بيقفل التنبيه نفسه.
     */
    fun volumeFor(p: PrayerTracker.Prayer): Float = if (silent(p)) 0f else 1f

    /** وقت التنبيه قبل الأذان، أو `null` لو مقفول. */
    fun preAdhanAt(adhanAtMillis: Long, p: PrayerTracker.Prayer): Long? {
        val m = lead(p)
        return if (m <= 0) null else adhanAtMillis - m * 60_000L
    }

    /** عدد الإعدادات المفعّلة — الشاشة والتقرير بياخدوا الرقم من هنا. */
    fun activeCount(): Int = PrayerTracker.Prayer.values().sumOf { p ->
        (if (lead(p) > 0) 1 else 0) + (if (silent(p)) 1 else 0) + 1
    }

    /** وصف سطر واحد لنتيجة «اختبر الإشعار»: بيقول الصوت المستخدم والصوت المسموع. */
    fun describe(p: PrayerTracker.Prayer): String {
        val v = voice(p)
        val vol = if (silent(p)) "صامت (مستوى ٠)" else "مسموع"
        val l = lead(p)
        val leadTxt = if (l > 0) "تنبيه قبل $l دقيقة" else "بلا تنبيه مسبق"
        // الاسم من `adhan/muezzins.json`، مش المفتاح الإنجليزي/الهاش.
        return "صوت: " + Muezzins.nameOf(v) + " · $vol · $leadTxt"
    }
}
