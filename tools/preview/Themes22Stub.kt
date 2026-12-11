/* معاينة فقط — مش جزء من التطبيق. النسخة المختصرة من Themes22 عشان ThemeV2.kt يترجم على JVM. */
package com.zadmuslim.app2

object Themes22 {
    class Theme22(
        val name: String,
        val primary: String,
        val background: String,
        val surface: String,
        val mode: String = "light",
        val bgTop: String = background,
        val bgBottom: String = background,
        val accent: String = primary,
    )

    /** نسخة مختصرة من جدول السمات للاختبار على JVM: فاتحة وغامقة، بنفس قيم المصدر. */
    val SPEC: List<Theme22> = listOf(
        Theme22("مرجان", "#982C1F", "#FCF2F1", "#F2DAD2", mode = "light", bgTop = "#FCF2F1", bgBottom = "#F2DAD2", accent = "#982C1F"),
        Theme22("جمر", "#EC9365", "#362116", "#170A08", mode = "dark", bgTop = "#362116", bgBottom = "#170A08", accent = "#EC9365"),
        Theme22("الزمرد", "#22774D", "#F5FAF7", "#E8F3ED"),
        Theme22("ليل", "#9F65EC", "#241636", "#0B0817", mode = "dark", bgTop = "#241636", bgBottom = "#0B0817", accent = "#9F65EC"),
    )
}
