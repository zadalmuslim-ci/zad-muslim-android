/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * عقد النسخة الاحتياطية لخزنة الأعمال: مفتاح واحد، نص واحد، نفس ترميز التخزين.
 * الاستيراد دمج اتحاد — ما بيمسحش يوم مسجَّل، وتكرار الاستيراد بنفس النتيجة.
 *
 * 2026-12-11: الملف ده كان جوه `DeedsStore.kt` والشجرة الرسمية مبنتاهوش، فنسخة المستخدم كانت
 * بتطلع بلا خزنة الأعمال خالص (ولا مفتاح في الحمولة). هنا عشان يكون معاه ربطه في نفس الپاتش.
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
