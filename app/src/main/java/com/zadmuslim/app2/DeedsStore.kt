/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.deeds

import android.content.Context

/**
 * تخزين محلي بحت: SharedPreferences واحدة، مفتاح واحد، نص واحد.
 * مفيش صلاحيات، مفيش شبكة، مفيش ملفات على التخزين العام.
 */
object DeedsStore {
    const val PREFS = "deeds"
    const val KEY = "log"

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** بيرجّع سجل فاضي لو مفيش حاجة متخزّنة أو النص بايظ — مش بيرمي استثناء. */
    fun load(ctx: Context): DeedLog = DeedCodec.decode(prefs(ctx).getString(KEY, null)) ?: DeedLog()

    fun save(ctx: Context, log: DeedLog) {
        prefs(ctx).edit().putString(KEY, DeedCodec.encode(log)).apply()
    }

    /** النهارده بتوقيت الجهاز كرقم يوم. التحويل الوحيد من الزمن لليوم بيحصل هنا. */
    fun today(nowMillis: Long = System.currentTimeMillis()): Int =
        DeedCalendar.epochDayOfMillis(nowMillis, java.util.TimeZone.getDefault())
}

/**
 * عقد النسخة الاحتياطية: مفتاح واحد، نص واحد، نفس ترميز التخزين.
 * الاستيراد دمج اتحاد — ما بيمسحش يوم مسجَّل، وتكرار الاستيراد بنفس النتيجة.
 */
object DeedsBackup {
    /** المفتاح الوحيد اللي وكيل النسخة الاحتياطية بيكتبه ويقراه. */
    const val KEY = "deeds_v1"

    fun export(log: DeedLog): String = DeedCodec.encode(log)

    /** بيرجّع السجل بعد الدمج؛ لو الحمولة بايظة بيرجّع الحالي زي ما هو (مش بيمسح حاجة). */
    fun import(payload: String?, current: DeedLog): DeedLog {
        val incoming = DeedCodec.decode(payload) ?: return current
        return current.mergedWith(incoming)
    }
}
