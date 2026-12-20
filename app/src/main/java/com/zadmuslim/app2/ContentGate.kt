/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * V18: content that is not there must say so.
 *
 * The packs are sealed with a data key wrapped by a key derived from the APK signing certificate. A build signed with
 * another certificate unwraps nothing and every pack stays shut — by arithmetic, not by a check. The app must never
 * open on an empty home screen with no explanation: this decides the one sentence the home screen shows and whether
 * the full-check screen is offered. Pure, so the rule is testable without Android.
 */
object ContentGate {
    const val SEALED = "المحتوى مش جاهز — النسخة دي مش متوقّعة بالمفتاح الصح. نزّل النسخة الأصلية."
    const val PACKS = "المحتوى مش جاهز — الحزمة مقفولة. افتح الفحص الشامل وابعت التقرير."

    /** The sentence to show on home, or null when the content is open and readable. */
    fun message(keyCount: Int, keyState: String, packsReady: Boolean, packError: String?): String? = when {
        keyCount <= 0 -> SEALED
        !packsReady -> PACKS
        else -> null
    }

    /** Shown next to the sentence: the machine reason, so a report can name it without a debugger. */
    fun reason(keyCount: Int, keyState: String, packsReady: Boolean, packError: String?): String =
        when {
            keyCount <= 0 -> "المفتاح: " + keyState
            !packsReady -> "الحزمة: " + (packError ?: Packs.step)
            else -> ""
        }

    fun offerCheck(keyCount: Int, packsReady: Boolean): Boolean = keyCount <= 0 || !packsReady
}
