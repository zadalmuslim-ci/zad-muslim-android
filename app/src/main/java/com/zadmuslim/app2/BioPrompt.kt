/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * 2026-12-11 (F10): لو `BiometricPrompt` رمى استثناء (جهاز بلا مستشعر، أو طلب مرفوض من النظام)،
 * الكود كان جوه `Guard.safe` — الاستثناء بيتبلع، و`ok` ما بتتنفذش و`fail` ما بتتنفذش، فالزرار
 * بيفضل ميت بلا كلمة. القرار هنا: نص واحد بيتعرض للمستخدم.
 *
 * رسالة الاستثناء نفسها ما بتتعرضش ولا بتتكتب: بتحتوى أسماء كلاسات وأحيانًا مسارات. اسم النوع
 * كفاية للمستخدم وللتشخيص.
 */
object BioPrompt {
    fun unavailable(e: Throwable): String =
        "تعذّر فتح التحقق بالبصمة (" + e.javaClass.simpleName + ") — جرّب تانى"

    /** نوع الاستثناء لوحده، للسجل. */
    fun logLine(e: Throwable): String = "prompt failed: " + e.javaClass.simpleName
}
