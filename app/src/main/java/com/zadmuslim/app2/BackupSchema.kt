/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * خريطة التغطية: كل مفتاح حالة في المخزن المشفّر ⇄ القسم اللي بيصدّره، وكل حقل جوه كل قسم.
 *
 * الملف ده هو اللي بوابة `tools/gates.py` (G82) بتقراه: أي `CryptoStore.write` في الشجرة بمفتاح
 * مش موجود هنا (ولا في [EXCLUDED_KEYS] بسبب مكتوب) = البوابة تفشل. وأي حقل في كلاسات الحالة
 * (Store · PrayerSettings.S · Hifz.Item · Khatma.Plan) مش موجود في [EXPORTED_FIELDS] = البوابة تفشل.
 *
 * يعني: مفيش حالة بتتخزن للمستخدم وبتفلت من التصدير بالصمت.
 */
object BackupSchema {

    // أسماء الأقسام
    const val READING = "reading"
    const val HIFZ = "hifz"
    const val KHATMA = "khatma"
    const val PRAYER = "prayer"
    const val SETTINGS = "settings"
    const val NOTES = "notes"
    const val READERS = "readers"
    const val USERDATA = "userdata"

    /** أقسام الملف، بترتيبها في التصدير. */
    val SECTIONS: List<String> = listOf(READING, HIFZ, KHATMA, PRAYER, SETTINGS, NOTES, READERS, USERDATA)

    /** عائلات مفاتيح بتتبني في وقت التشغيل (مفتاح لكل كتاب/موضع) — البادئة والقسم. */
    val KEY_FAMILIES: Map<String, String> = mapOf(
        "note:" to NOTES,            // Notes.key(book, ref)
        "rb_" to READERS,            // Reader.setBookmark(id)
        "rp_" to READERS,            // Reader.savePos(id)
        "deeds_v1" to USERDATA,     // DeedsBackup: خزنة الأعمال (عقدها في DeedsBackup، دمج اتحاد)
        "ud:" to USERDATA,           // UserData.key(id): سجل/مفاتيح/مدخلات شاشات بيانات المستخدم
    )

    /**
     * مفاتيح بتتكتب في المخزن ومش بتتصدّر — بقرار مكتوب، مش بالنسيان.
     * البوابة بتقبلها بس لو السبب موجود هنا.
     */
    val EXCLUDED_KEYS: Map<String, String> = mapOf(
        "lock.reader" to "قفل القارئ بالبصمة — إعداد أمان خاص بالجهاز، ونقله لجهاز تاني قرار أمني مش نسخة احتياطية",
    )

    /** مواضع كتابة مفتاحها مش حرفي (باراميتر)، فالبوابة بتعتمد على إعلان هنا: «ملف:دالة» ⇄ القسم. */
    val DYNAMIC_WRITE_SITES: Map<String, String> = mapOf(
        "ContentScreen.kt:put" to READERS,   // Reader.put(name, v): rb_/rp_/rf/rn
        "ReaderKit.kt:write" to NOTES,       // Notes.write(book, ref, text): note:
        "BackupIo.kt:applyReader" to READERS, // استعادة إعداد قارئ على مفتاحه (rf/rn/rb_*/rp_*)
    )

    /**
     * كل حقل حالة بيتصدّر، بمساره. البوابة بتقارنه بحقول الكلاسات الحقيقية في الشجرة:
     * Store (lastRead · bookmarks · resume) · PrayerSettings.S (٧ حقول) · Hifz.Item (١٢ حقلًا) ·
     * Khatma.Plan (٣ حقول).
     */
    val EXPORTED_FIELDS: List<String> = listOf(
        // Store
        "reading.lastRead", "reading.bookmarks", "reading.resume",
        // Hifz.Item
        "hifz.item.id", "hifz.item.kind", "hifz.item.title", "hifz.item.ref", "hifz.item.due",
        "hifz.item.added", "hifz.item.ease", "hifz.item.interval", "hifz.item.reps",
        "hifz.item.lapses", "hifz.item.lastGrade", "hifz.item.lastDay",
        // Khatma.Plan
        "khatma.targetDay", "khatma.nextPage", "khatma.maxDailyPages",
        // PrayerSettings.S
        "prayer.lat", "prayer.lng", "prayer.method", "prayer.on", "prayer.voice",
        "prayer.manualMin", "prayer.dstAuto",
        // الإعدادات العامة
        "settings.theme", "settings.viewMode", "settings.appIcon", "settings.uiDir",
        "settings.muezzin", "settings.clockMin", "settings.liTab", "settings.boostLine",
        "settings.hijriOffset", "settings.gregOffset",
        // القارئ
        "notes", "readers",
        // شاشات بيانات المستخدم (سجل · مفاتيح · مدخلات حاسبة)
        "userdata",
    )

}
