package com.zadmuslim.app2

/**
 * ضم أقسام الكتاب **وقت العرض** — صفر حرف من المحتوى بيتغيّر.
 *
 * 2026-12-13 (قرار الوكيل): الجرد المولّد من الـ٦٤٣ ملف `oi_lz` فيه ١٨٤٬٠٩٢ قسم متنهم فاضي،
 * و١٨٤٬٠٥٠ منهم نصّهم موجود جوّه الملف نفسه: إمّا في خانة العنوان (عنوان هو فقرة كاملة)،
 * أو في متن القسم اللي بعد سلسلة عناوين. فالإصلاح ضم وقت العرض، مش إعادة تقسيم:
 * إعادة التقسيم تلمس ١٤٨٫٦ م.ب من بايتات المحتوى وتعيد فتح G107/G122/G123/G137.
 *
 * القواعد:
 *  ١. سلسلة عناوين متنها فاضي ⇒ بتتضم كلها لمتنها اللي بعدها، وتتعرض كعنوان واحد بمتنه.
 *     (١٦٨٬٤٥١ قسم في الجرد)
 *  ٢. عنوان طويل (≥٦٠ حرف) ومتنه فاضي ⇒ بيتعرض كنص عادي، مش كعنوان. (١٥٬٥٩٩)
 *  ٣. عنوان في آخر سلسلة ومفيش متن بعدها ⇒ بيتعرض كعنوان لوحده. (٤٢) مفيش حذف.
 *  ٤. الترتيب زي ما هو: عنوان السلسلة الأول بس هو اللي بيتعرض كعنوان، والباقي بيدخل النص
 *     بنفس ترتيبه — فالترتيب الأصلي ما بيتقلبش.
 *
 * الضمان المقيس: مجموع حروف (العناوين + المتون) قبل الضم = بعده، في كل ملف.
 * الضم بينقل نصوصًا كاملة بين العنوان والنص، وما بيقصّش حرفًا وما بيضيفش حرفًا غير فاصل سطر.
 */
object OiSectionJoin {

    /** حد «العنوان اللي هو فقرة» — نفس الحد المقيس في الجرد (١٥٬٥٩٩ قسم ≥ ٦٠ حرفًا). */
    const val PARA = 60

    /** فاتحة نثر: عنوان القسم اللي بيبدأ بكده هو نص، مش عنوان. */
    private val PROSE = Regex(
        "^\\s*(?:و|قال|عن|ثم|وقد|وكان|وقال|وهو|فقال|وذكر|وولد|ومات|توفي|ولد)"
    )

    /** استثناء: «و» + كلمة رأس ⇒ عنوان حقيقي («ووفاة فلان» · «وذكر كذا») — يفضل عنوان. */
    private val HEAD_W = Regex(
        "^\\s*و\\s*(?:ذكر|باب|فصل|وفاة|ترجمة|مسألة|كتاب|الباب|الفصل|الترجمة|وفيات)(?![\\p{L}\\p{N}_])"
    )

    /** أقل طول يتحوّل بيه العنوان نص بفاتحة نثر — تحته عناوين حقيقية زي «ذكر شجاعته». */
    const val PROSE_MIN = 25

    /**
     * هل العنوان نص يتعرض كمتن؟
     *   · ≥٦٠ حرف ⇒ نص دايمًا (فوق ٦٠ كل اللي اتقاس نثر ٨/٨).
     *   · ٢٥–٥٩ + فاتحة نثر + مش «و»+رأس ⇒ نص (٢٤٬٦٨١ قسم · غلط ١٣٦ = ٠٫٦٪، أقل من حد ٢٪).
     *   · غير كده ⇒ عنوان: بيتعرض عنوان ويفضل في الفهرس.
     * القاعدة بتغيّر **مكان** النص (عنوان↔متن) مش حروفه — فمجموع الحروف قبل = بعد.
     */
    fun asText(title: String): Boolean {
        val t = title.trim()
        if (t.length >= PARA) return true
        if (t.length < PROSE_MIN) return false
        if (HEAD_W.find(t) != null) return false
        return PROSE.find(t) != null
    }

    /**
     * قسم للعرض. [title] فاضي معناه «مفيش عنوان» — يتعرض النص لوحده.
     * [parts] هي النصوص بالترتيب الأصلي، و[text] بيفصل بينها بسطرين (فاصل عرض، مش محتوى).
     * [sources] فهارس الأقسام الأصلية اللي اتضمّت هنا — للحفاظ على عدد الحواشي.
     */
    data class Joined(val title: String, val parts: List<String>, val sources: List<Int>) {
        val text: String get() = parts.joinToString("\n\n")
    }

    fun join(raw: List<Pair<String, String>>): List<Joined> {
        val out = ArrayList<Joined>(raw.size)
        val run = ArrayList<Triple<Int, String, String>>()
        for (i in raw.indices) {
            val (t, b) = raw[i]
            run.add(Triple(i, t, b))
            if (b.isNotBlank()) {
                out.add(build(run))
                run.clear()
            }
        }
        if (run.isNotEmpty()) out.add(build(run))
        return out
    }

    /**
     * كل قسم في السلسلة بيدخل بعنوانه ومتنه: العنوان الأول بس بيتعرض كعنوان (لو قصير)،
     * والباقي بيدخل النص بترتيبه. مفيش حرف بيتشال — ولا متن فاضي (مسافات) بيتحذف.
     */
    private fun build(run: List<Triple<Int, String, String>>): Joined {
        val sources = ArrayList<Int>(run.size)
        run.forEach { sources.add(it.first) }

        val firstT = run[0].second
        val firstB = run[0].third
        val headAsTitle = firstT.isNotBlank() && !asText(firstT)
        val parts = ArrayList<String>(run.size * 2)
        if (!headAsTitle) {
            parts.add(firstT)
            if (firstB.isNotEmpty()) parts.add(firstB)
        } else if (firstB.isNotEmpty()) {
            parts.add(firstB)
        }
        for (pos in 1 until run.size) {
            parts.add(run[pos].second)
            if (run[pos].third.isNotEmpty()) parts.add(run[pos].third)
        }
        return Joined(if (headAsTitle) firstT else "", parts, sources)
    }
}
