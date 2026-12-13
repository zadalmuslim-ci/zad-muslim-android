/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.MushafTone

/**
 * اختيارات عرض صفحة المصحف المصوّرة: مستوى التباين والهامش.
 *
 * بتتحفظ في نفس المخزن المشفّر (CryptoStore) اللي بيحفظ اختيار تبويب المكتبة (LibTabs)، فبترجع مع فتح الشاشة
 * وبعد قفل التطبيق. القراءة بتفشل مقفولة على القيمة الافتراضية (الأصل · بلا هامش) لو المخزن مش جاهز أو القيمة بايظة.
 */
object MushafViewPrefs {
    const val KEY_TONE = "ms_tone"
    const val KEY_MARGIN = "ms_margin"

    fun tone(): Int = Guard.safe("ms-tone-read", 0) {
        MushafTone.clamp(CryptoStore.read(KEY_TONE)?.let { String(it) }?.toIntOrNull() ?: 0)
    }

    fun setTone(level: Int) {
        val v = MushafTone.clamp(level)
        // 2026-12-13: الهدّاف كان `false` والنتيجة بتترمي — قيمة فشل وهمية (النوع استقر `Any`، والكلمة
        // ما كانتش بتتقري). الكتابة غير متزامنة عن قصد، والفشل بيتعدّ في CryptoStore.commit (WriteFaults).
        Guard.safe("ms-tone-write", Unit) { CryptoStore.writeAsync(KEY_TONE, v.toString().toByteArray()) }
    }

    fun margin(): Float = Guard.safe("ms-margin-read", 0f) {
        MushafTone.marginAt(MushafTone.marginIndex(CryptoStore.read(KEY_MARGIN)?.let { String(it) }?.toFloatOrNull() ?: 0f))
    }

    fun setMargin(pct: Float) {
        val v = MushafTone.marginAt(MushafTone.marginIndex(pct))
        // 2026-12-13: نفس السبب — الفشل بيتعدّ في نقطة الاختناق، والهدّاف الوهمي اتشال.
        Guard.safe("ms-margin-write", Unit) { CryptoStore.writeAsync(KEY_MARGIN, v.toString().toByteArray()) }
    }
}
