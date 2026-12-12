/* © زاد المسلم · 2026 */
package zadcore

/**
 * فلتر العرض: علامات بنية النص بتتشال **وقت الرسم**، والمحتوى المشحون ما بيتغيّرش فيه حرف.
 *
 * العلامتين المقصودتين، ومقيسين على الشجرة المشحونة (١٢ ديسمبر ٢٠٢٦):
 *  - `ms###`: مراسي صفحات OpenITI (`ms1` · `ms01` · `ms0001`)، ملزوقة في الكلمة من الجهتين،
 *    فبتظهر للمستخدم «أحداثms01سيرة». بتتحوّل لمسافة لأنها كانت فاصل كلمة.
 *  - `$BIO_MAN$`: علامة مدخل ترجمة في كتب التراجم، وبيجي قبلها سطر `###`.
 *
 * ليه في العرض مش في المحتوى: قرار المالك — صفر حذف من النص المشحون. الفلتر دالة نقية
 * على النص وقت العرض، فالحروف العربية قبل = بعد بالحرف، والملفات المشحونة زي ما هي.
 *
 * الشكل الوحيد المسموح: [of]. أي مسار عرض (نص · ورق · بحث · اقتباس · نسخ · مشاركة)
 * لازم يعدّي منها، و`tools/gate_display_markers.py` بيمنع أي مسار إنه يعدّي من غيرها.
 */
object DisplayText {

    /** `ms` + أرقام إنجليزية بس (زي ما بتكتبها OpenITI) — `ms١٢` مش علامة، ومش بتتشال. */
    private val MS = Regex("ms[0-9]+")

    /** `### $BIO_MAN$` بالسطر اللي قبله، بالمسافات اللي حواليه. */
    private val BIO = Regex("#{1,6}[ \\t]*${'$'}[ \\t]*BIO_MAN${'$'}[ \\t]*")

    /** `$BIO_MAN$` من غير سطر عنوان. */
    private val BARE = Regex("${'$'}[ \\t]*BIO_MAN${'$'}[ \\t]*")

    /** المسافات المزدوجة اللي بتفضل بعد شيل مرساة كانت فاصل كلمة. */
    private val SPACES = Regex("[ \\t]{2,}")

    /**
     * النص زي ما بيتعرض. النص اللي مفيهوش علامة بيرجع **بنفس الكائن** (مفيش نسخة جديدة)،
     * فالشاشات اللي بترسم آلاف السطور ما بتدفعش تمن الفلتر غير على السطر اللي فيه علامة.
     */
    /** نفس الفلتر لـ`CharSequence` — `CorpusSearch` بيمرّر نتيجة `text(doc)` وهي CharSequence،
     *  والتحويل في مكان واحد بدل ما كل مسار يعمل `.toString()` بنفسه. */
    fun of(s: CharSequence): String = of(s.toString())

    fun of(s: String): String {
        if (s.indexOf('m') < 0 && s.indexOf('$') < 0) return s
        var t = s
        var changed = false
        if (t.contains("BIO_MAN")) {
            val a = BARE.replace(BIO.replace(t, ""), "")
            if (a.length != t.length) { t = a; changed = true }
        }
        if (t.contains("ms")) {
            val b = MS.replace(t, " ")
            if (b.length != t.length) { t = b; changed = true }
        }
        return if (!changed) s else SPACES.replace(t, " ")
    }

    /** هل النص ده فيه علامة بنية؟ — للبوابات والتستات، مش للعرض. */
    fun has(s: String): Boolean = MS.containsMatchIn(s) || BARE.containsMatchIn(s)
}
