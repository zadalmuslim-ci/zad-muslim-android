/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.deeds

import android.content.Context
import com.zadmuslim.app2.CryptoStore
import com.zadmuslim.app2.WriteFaults

/**
 * تخزين محلي بحت — **مشفّر** (2026-12-11، V94).
 *
 * قبل كده: SharedPreferences واحدة بنص صريح — يعني سجل الأعمال (أيام + أقنعة عبادة) كان ملف XML مقروء.
 * دلوقتي: نفس الترميز (`DeedCodec`) بيتكتب في `CryptoStore` (AES-256-GCM بمفتاح الكيستور، ربط بالاسم).
 *
 * الترحيل مرة واحدة: لو فيه نص قديم في الـprefs، بيتنقل للخزنة المشفّرة **وبعد** نجاح الكتابة بيتشال.
 * القرار نقي في `DeedsMigration` عشان يتختبر على الـJVM بلا أندرويد.
 */
object DeedsStore {
    /** المصدر القديم — للترحيل فقط. مفيش كتابة هنا بعد النهارده. */
    const val PREFS = "deeds"
    const val KEY = "log"
    /** الاسم في الخزنة المشفّرة. */
    const val ENC = "deeds"

    @Volatile private var migrated = false

    fun migrate(ctx: Context): Boolean {
        if (migrated) return true
        migrated = true
        if (!CryptoStore.ready) { migrated = false; return false }   // لسه مش جاهز: جرّب تاني في النداء الجاي
        val p = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val plan = DeedsMigration.plan(CryptoStore.read(ENC)?.let { String(it) }, p.getString(KEY, null))
        if (plan.write != null) {
            // بنمسح القديم **بس** لو الكتابة المشفّرة نجحت — وإلا النص يفضل مكانه لحد ما تنجح.
            if (CryptoStore.writeWait(ENC, plan.write.toByteArray(Charsets.UTF_8))) p.edit().remove(KEY).apply()
            else { WriteFaults.fail("deeds-migrate"); return false }
        } else if (plan.clearPrefs) {
            p.edit().remove(KEY).apply()
        }
        return true
    }

    /** بيرجّع سجل فاضي لو مفيش حاجة متخزّنة أو النص بايظ — مش بيرمي استثناء. */
    fun load(ctx: Context): DeedLog {
        migrate(ctx)
        return DeedCodec.decode(CryptoStore.read(ENC)?.let { String(it) }) ?: DeedLog()
    }

    /** true = اتكتبت. false = الخزنة رفضت (وضع آمن/مقفولة) — الشاشة لازم تقول للمستخدم. */
    fun save(ctx: Context, log: DeedLog): Boolean {
        migrate(ctx)
        return CryptoStore.writeWait(ENC, DeedCodec.encode(log).toByteArray(Charsets.UTF_8))
    }

    /** النهارده بتوقيت الجهاز كرقم يوم. التحويل الوحيد من الزمن لليوم بيحصل هنا. */
    fun today(nowMillis: Long = System.currentTimeMillis()): Int =
        DeedCalendar.epochDayOfMillis(nowMillis, java.util.TimeZone.getDefault())
}

/**
 * قرار الترحيل من النص الصريح للخزنة المشفّرة — منطق نقي، صفر أندرويد.
 * القاعدة الحاكمة: **مفيش نص بيتشال قبل ما نسخة سليمة تبقى موجودة في مكانها الجديد.**
 */
object DeedsMigration {
    /** write = النص اللي يتكتب في الخزنة (null = مفيش كتابة) · clearPrefs = احذف الـprefs. */
    data class Plan(val write: String?, val clearPrefs: Boolean)

    fun plan(encRaw: String?, prefsRaw: String?): Plan {
        if (prefsRaw == null) return Plan(null, false)                       // مفيش قديم
        if (DeedCodec.decode(encRaw) != null) return Plan(null, true)        // المشفّر سليم ⇒ القديم زيادة
        if (DeedCodec.decode(prefsRaw) != null) return Plan(prefsRaw, false) // انقله؛ المسح بعد نجاح الكتابة
        return Plan(null, false)                                            // القديم بايظ ⇒ متلمسش حاجة
    }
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
