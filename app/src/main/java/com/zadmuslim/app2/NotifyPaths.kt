/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context

/**
 * مسارات التنبيه السبعة — أسماء ثابتة في مكان واحد.
 *
 * العيب اللي اتقفل هنا (2026-12-12) مكانش عطلًا بيرمي: كان **صمتًا**. ستة مسارات بتخرج مبكرًا لما إذن
 * الإشعارات مقفول، وواحد (تنبيه ما قبل الأذان) ما كانش فيه حارس أصلًا فالنظام بيبلع إشعاره، و**ولا مسار
 * فيهم** كان بيقول للمستخدم إن تنبيهه اتشال. في تطبيق صلاة ده مش تحسين، ده العيب نفسه.
 *
 * القاعدة اللي الملف ده بيحرسها: كل مسار تنبيه بيمرّ من [NotifyGuard.allow] قبل ما يبعت. إما الإشعار
 * بيوصل، أو المستخدم بيلاقي سطر على الرئيسية بيسمّي الإذن بالحرف واللي خسره.
 */
object NotifyPaths {
    /** أذان الصلاة على المسار الدقيق. */
    const val ADHAN = "adhan"

    /** أذان الصلاة على المسار غير الدقيق — إشعار ناطق بدل الخدمة الأمامية. */
    const val ADHAN_FALLBACK = "adhan_fallback"

    /** إقامة المسجد. */
    const val IQAMA = "iqama"

    /** تذكير سورة الكهف يوم الجمعة. */
    const val FRIDAY = "friday"

    /** تنبيه قبل الأذان بعدد دقايق يختاره المستخدم. */
    const val PRE_ADHAN = "pre_adhan"

    /** المؤقّت (العدّ التنازلي). */
    const val TIMER = "timer"

    /** المنبّه العام. */
    const val ALARM = "alarm"

    /** السبعة كلهم: التست بيلفّ عليهم واحد واحد، والبوابة بتقيس إن كل واحد فيهم محروس. */
    val ALL = listOf(ADHAN, ADHAN_FALLBACK, IQAMA, FRIDAY, PRE_ADHAN, TIMER, ALARM)

    /** اسم المسار بالعربي — للسطر اللي المستخدم بيقراه. */
    fun label(path: String): String = when (path) {
        ADHAN -> "الأذان"
        ADHAN_FALLBACK -> "أذان (تنبيه صوتي)"
        IQAMA -> "الإقامة"
        FRIDAY -> "تذكير الجمعة"
        PRE_ADHAN -> "تنبيه قبل الأذان"
        TIMER -> "المؤقّت"
        ALARM -> "المنبّه"
        else -> path
    }

    /** اللي المستخدم بيخسره بالحرف لما الإذن يكون مقفول — نص واحد، مش نسخة في كل مسار. */
    const val LOSS = "من غير الإذن ده الأذان والإقامة وتذكير الجمعة وتنبيه ما قبل الأذان والمؤقّت مش هينبّهوك"

    /** الإذن بالحرف: اسمه في النظام، مش وصف مجازي. */
    const val PERMISSION = NotificationGate.PERMISSION
}

/**
 * سجل المسارات اللي كان لازم تنبّه واتشالت بسبب الإذن.
 *
 * الغرض واحد: المستخدم يعرف **إيه** اللي ضاع، مش بس إن «في حاجة غلط». السطر اللي بيعرض الحالة بيسمّي
 * المسارات دي بدل ما يقول كلام عام.
 */
object NotifySilence {
    @Volatile private var seen: List<String> = emptyList()

    /** آخر مسارات اتشالت (بلا تكرار، بحد أقصى عدد المسارات السبعة). */
    val last: List<String> get() = seen

    /** يسجّل مسارًا اتشال. النداء بيحصل من [NotifyGuard] بعد ما الحارس يرفض، وقبل خروج المسار. */
    fun record(path: String) {
        ErrLog.log("NOTIFY", "path=" + path + " silenced: notifications are off — the user is told on home")
        if (path in seen) return
        seen = (seen + path).take(NotifyPaths.ALL.size)
    }

    fun forget() { seen = emptyList() }

    /** سطر واحد يسمّي المسارات اللي اتشالت — فاضي لو مفيش حاجة اتشالت. */
    fun line(): String =
        if (seen.isEmpty()) "" else "اتشال: " + seen.joinToString(" · ") { NotifyPaths.label(it) }
}

/**
 * الحارس الواحد اللي كل مسار تنبيه بيمرّ منه.
 *
 * `true` = الإذن مفتوح والإشعار مسموح. `false` = المسار يخرج، بس **بعد** ما يسجّل نفسه في [NotifySilence]
 * عشان الرئيسية تقول للمستخدم. قبل كده كل مسار كان بيسجّل في السجل بس، والمستخدم ما كانش بيعرف حاجة.
 */
object NotifyGuard {
    fun allow(context: Context, path: String): Boolean {
        if (PrayerAlarms.canNotify(context)) return true
        NotifySilence.record(path)
        return false
    }
}
