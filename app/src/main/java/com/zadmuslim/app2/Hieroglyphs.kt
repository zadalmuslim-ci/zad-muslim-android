/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * الأرقام المصرية القديمة بالهيروغليفي: العلامات القياسية السبعة وتركيب الأعداد منها.
 *
 * الإسناد (العلامة ← القيمة ← كود يونيكود): جدول «Egyptian numerals» على ويكيبيديا، قراءة ١٠ ديسمبر ٢٠٢٦:
 * 1 = 𓏤 Z15 شرطة · 10 = 𓎆 V20 رباط البقر · 100 = 𓍢 V1 لفة حبل · 1,000 = 𓆼 M12 زهرة اللوتس ·
 * 10,000 = 𓂭 D50 إصبع مثني · 100,000 = 𓆐 I8 أبو ذنيبة · 1,000,000 = 𓁨 C11 حح.
 * العدد بيتكتب بالعلامات من الأكبر للأصغر بالجمع (٤٨١١ = ٤ لوتس + ٨ لفات + رباط + شرطة).
 *
 * الخط: Noto Sans Egyptian Hieroglyphs (SIL OFL 1.1، Copyright 2022 The Noto Project Authors)،
 * مقتطع على العلامات السبعة بس: assets/fonts/NotoSansEgyptianHieroglyphs-Subset.ttf (٣١٠٠ بايت)،
 * ورخصته جنبه في assets/fonts/LICENSE-NotoSansEgyptianHieroglyphs.txt.
 *
 * أسماء الشهور الهيروغليفية **مش موجودة هنا**: مفيش عندي مصدر موثّق لتهجئتها، والتخمين ممنوع.
 * اللي بيتكتب بالعلامات: رقم اليوم ورقم الشهر ورقم السنة؛ الاسم العربي جنبهم في الشاشة.
 */
object Hieroglyphs {

    /** العلامات مرتّبة من الأكبر للأصغر: ١٠٠٠٠٠ · ١٠٠٠٠ · ١٠٠٠ · ١٠٠ · ١٠ · ١ */
    private val VALUES = intArrayOf(100_000, 10_000, 1_000, 100, 10, 1)
    private val SIGNS = intArrayOf(0x13190, 0x130AD, 0x131BC, 0x13362, 0x13386, 0x133E4)

    /** أكبر عدد ممكن كتابته بالعلامات السبعة قبل ما نكرّر علامة المليون. */
    const val MAX = 1_000_000

    /** عدد صحيح موجب بالعلامات؛ صفر أو سالب بيرجع نص فاضي (مفيش علامة للصفر في الترقيم المصري). */
    fun numeral(n: Int): String {
        if (n <= 0 || n > MAX) return ""
        var v = n
        val sb = StringBuilder()
        for (i in VALUES.indices) {
            while (v >= VALUES[i]) {
                sb.appendCodePoint(SIGNS[i])
                v -= VALUES[i]
            }
        }
        return sb.toString()
    }

    /**
     * تاريخ مصري قديم: اليوم ثم رقم الشهر ثم السنة، كل واحد بالعلامات ومفصولين بمسافة.
     * مثال: ٨ / ٨ / ٤٨١١ ← 𓏤×٨ مسافة 𓏤×٨ مسافة (٤ لوتس + ٨ لفات + رباط + شرطة).
     */
    fun date(day: Int, month: Int, year: Int): String =
        listOf(numeral(day), numeral(month), numeral(year)).filter { it.isNotEmpty() }.joinToString(" ")
}
