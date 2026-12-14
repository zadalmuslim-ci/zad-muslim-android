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

    fun setTone(level: Int): Boolean {
        val v = MushafTone.clamp(level)
        // 2026-12-13: القيمة بترجع للمستدعي — الكتابة المتزامنة هي اللي بتعرف الحقيقة.
        if (CryptoStore.writeWait(KEY_TONE, v.toString().toByteArray())) return true
        WriteFaults.fail("mushaf-tone")
        return false
    }

    fun margin(): Float = Guard.safe("ms-margin-read", 0f) {
        MushafTone.marginAt(MushafTone.marginIndex(CryptoStore.read(KEY_MARGIN)?.let { String(it) }?.toFloatOrNull() ?: 0f))
    }

    fun setMargin(pct: Float): Boolean {
        val v = MushafTone.marginAt(MushafTone.marginIndex(pct))
        if (CryptoStore.writeWait(KEY_MARGIN, v.toString().toByteArray())) return true
        WriteFaults.fail("mushaf-margin")
        return false
    }
}
