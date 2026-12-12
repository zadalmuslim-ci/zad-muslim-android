/* © زاد المسلم · 2026 */
package zadcore

/**
 * مفتاح الراوي الموحَّد: نفس الشخص بنفس المفتاح مهما اختلف إعرابه أو كتابته.
 *
 * المشكلة المقيسة (١٣ ديسمبر ٢٠٢٦): «أبو هريرة» طلّع **٢٧٨** حديثًا و«أبي هريرة» **١٣٬٧٦٤** و«أبا هريرة» **٩٩٣** —
 * نفس الراوي تلات مفاتيح، فالواجهة كانت هتعرض ٢٪ من أحاديثه وتقول إن دي كلها. و«عبدالله» طلّع **صفر**
 * مقابل **٤٬٩٤٥** لـ«عبد الله».
 *
 * اللي بيتوحّد هنا **رسم الكلمة نفسها** مش أشخاص مختلفين:
 *  - أبو · أبي · أبا ⇒ ابو (كلمة واحدة في حالات مختلفة).
 *  - عبدالله · عبدالرحمن… ⇒ عبد + الاسم (فرق مسافة، مش فرق شخص).
 * مفيش دمج لأي كلمتين مختلفتين، ومفيش حذف حروف.
 */
object NarratorKey {

    private val CASES = setOf("ابو", "ابي", "ابا")

    fun of(name: String): String {
        val norm = SearchNorm.norm(name).trim()
        if (norm.isEmpty()) return ""
        val out = StringBuilder(norm.length + 8)
        for (w in norm.split(' ')) {
            if (w.isEmpty()) continue
            var word = if (CASES.contains(w)) "ابو" else w
            // «عبدالله» و«عبدالرحمن»: الكلمتين مكتوبين ملزوقين — بنفصلهم زي ما الأغلب بيكتب.
            if (word.length > 4 && word.startsWith("عبدال")) word = "عبد " + word.substring(3)
            if (out.isNotEmpty()) out.append(' ')
            out.append(word)
        }
        return out.toString().trim()
    }
}
