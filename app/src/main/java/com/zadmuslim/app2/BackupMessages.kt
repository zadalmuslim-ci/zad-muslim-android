/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * كل رسائل النسخة الاحتياطية في مكان واحد. عربية فقط (التطبيق عربي بالكامل، حتى الإعدادات).
 *
 * كل رسالة رفض بتقول: إيه اللي حصل، وإن بياناتك ما اتغيّرتش. المستخدم لازم يخرج من الرسالة عارف
 * إن الملف هو اللي اتعبث أو اتقطع، مش إن التطبيق ضيّع حاجة.
 */
object BackupMessages {

    const val NOTHING_CHANGED = "مفيش أي حاجة اتغيّرت في بياناتك."

    fun empty(): String = "الملف فاضي — مفيش فيه أي بيانات. " + NOTHING_CHANGED

    fun notBackup(detail: String?): String =
        "الملف ده مش نسخة احتياطية من زاد المسلم. " + NOTHING_CHANGED +
            (detail?.let { " (" + it + ")" } ?: "")

    fun truncated(): String =
        "الملف ناقص — النسخ أو النقل وقف في النص، فآخر جزء منه مش موجود. " + NOTHING_CHANGED

    fun checksum(): String =
        "الملف تالف: البصمة مش مطابقة للمحتوى، يعني حاجة فيه اتغيّرت بعد ما اتكتب. " + NOTHING_CHANGED

    fun badJson(detail: String?): String =
        "الملف مش نسخة احتياطية مظبوطة — المحتوى اللي جواه مش بيتقرأ. " + NOTHING_CHANGED +
            (detail?.let { " (" + it + ")" } ?: "")

    fun missingSection(name: String): String =
        "الملف ناقص قسم «" + sectionLabel(name) + "». " + NOTHING_CHANGED

    fun oldVersion(found: Int, current: Int): String =
        "الملف ده من إصدار أقدم من التطبيق (" + found + ") والتطبيق الحالي بيقرا إصدار " + current +
            ". اعمل نسخة احتياطية جديدة من التطبيق بعد تحديثه على الجهاز القديم. " + NOTHING_CHANGED

    /** ملاحظة الاستيراد لملف قديم: اللي فيه اتنقل، واللي مش فيه سيبنا الافتراضي — بلا تخمين. */
    fun migratedNote(found: Int): String =
        "الملف ده من إصدار أقدم (" + found + ")، فاتقرا واتنقل اللي فيه. الأقسام اللي مش موجودة فيه " +
            "سيبناها على وضعها عندك، مش اتخمّنت."

    fun newVersion(found: Int, current: Int): String =
        "الملف ده من إصدار أحدث (" + found + ") من التطبيق اللي عندك (" + current +
            "). حدّث التطبيق الأول وبعدين استورد. " + NOTHING_CHANGED

    fun tooLarge(limitBytes: Long): String =
        "الملف أكبر من الحد المسموح (" + (limitBytes / (1024 * 1024)) + " ميجا)، وغالبًا مش ملف نسخة احتياطية. " +
            NOTHING_CHANGED

    /** حاوية مقفولة بس ترويستها مش مفهومة — الرسالة لازم تقول ده، مش تطلب كلمة سر. */
    fun damaged(): String = "الملف مقفول بكلمة سر بس ترويسته تالفة (خوارزمية أو عدد دورات مش مفهوم). " + NOTHING_CHANGED

    fun needPassword(): String =
        "الملف محمي بكلمة سر. اكتب كلمة السر عشان يتفتح. " + NOTHING_CHANGED

    fun wrongPassword(): String =
        "كلمة السر غلط، أو الملف اتغيّر بعد ما اتكتب. " + NOTHING_CHANGED

    fun hasKeyField(name: String): String =
        "الملف فيه مفتاح («" + name + "») — النسخة الاحتياطية عمرها ما بتحمل مفاتيح. " + NOTHING_CHANGED

    fun writeFailed(detail: String?): String =
        "مقدرتش أكتب ملف النسخة الاحتياطية." + (detail?.let { " (" + it + ")" } ?: "")

    fun readFailed(detail: String?): String =
        "مقدرتش أقرا الملف المختار." + (detail?.let { " (" + it + ")" } ?: "")

    /** اسم القسم بالعربي للرسالة. */
    /** مفاتيح جاية من الملف واسمها مش صالح للحفظ. بتتقال في نفس سطر النتيجة، مش في اللوج بس. */
    fun refusedKeys(n: Int): String =
        "· " + ar(n) + " عنصر في الملف اسمه مش صالح فما اتحفظش. باقي الملف اتحفظ."

    fun sectionLabel(name: String): String = when (name) {
        BackupSchema.READING -> "مواضع القراءة والإشارات"
        BackupSchema.HIFZ -> "الحفظ بالتباعد"
        BackupSchema.KHATMA -> "خطة الختمة"
        BackupSchema.PRAYER -> "إعدادات الصلاة"
        BackupSchema.SETTINGS -> "الإعدادات"
        BackupSchema.NOTES -> "الملاحظات"
        BackupSchema.READERS -> "إعدادات القارئ"
        else -> name
    }

    /**
     * رسالة نجاح الاستيراد. الأرقام جاية من الدمج نفسه ([MergeCounts])، مش تقديرات.
     * القفل بالبصمة مذكور صريح لأنه الحاجة الوحيدة اللي ما بتنتقلش — إعداد أمان خاص بالجهاز.
     */
    fun importDone(c: MergeCounts): String {
        val parts = ArrayList<String>(8)
        if (c.bookmarksAdded > 0) parts.add(ar(c.bookmarksAdded) + " إشارة")
        if (c.resumeUpdated > 0) parts.add(ar(c.resumeUpdated) + " موضع قراءة")
        if (c.hifzMerged > 0) parts.add(ar(c.hifzMerged) + " موضع حفظ")
        if (c.khatmaAdvanced) parts.add("خطة الختمة")
        if (c.prayerFields > 0) parts.add(ar(c.prayerFields) + " إعداد صلاة")
        if (c.settingsFields > 0) parts.add(ar(c.settingsFields) + " إعداد")
        if (c.notesAdded > 0) parts.add(ar(c.notesAdded) + " ملاحظة")
        if (c.readersAdded > 0) parts.add(ar(c.readersAdded) + " إعداد قارئ")
        if (c.positionApplied) parts.add("موضع القراءة")
        val head = if (parts.isEmpty()) {
            "الملف اتقرا سليم، وكل اللي جواه موجود عندك بالفعل."
        } else {
            "تم الاستيراد: " + parts.joinToString("، ") + "."
        }
        return head + " اللي كان عندك زي ما هو — الاستيراد بيضيف ومش بيمسح. " +
            "قفل القارئ بالبصمة إعداد خاص بالجهاز، فما اتنقلش."
    }
}
