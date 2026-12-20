/* © زاد المسلم · 2026 */
package zadcore

/**
 * سنة الوفاة من نصّ تقريب التهذيب — دالة نقية، والمصدر هو اللي بيتكلم.
 *
 * تقريب التهذيب بيكتب السنة بالحروف في آخر الترجمة: «مات سنة ست وثلاثين د فق». الملف ده بيقراها ويرجّعها
 * **رقمًا وعبارة**: الرقم للعرض، والعبارة نصّ المصدر كما هو عشان الشاشة تعرضه تحت الرقم.
 *
 * اللي **مش** بيعمله:
 *  - مش بيستنتج سنة من طبقة ولا من تاريخ راوٍ آخر. لو المصدر ما كتبش سنة، [DeathYear.status] = ABSENT.
 *  - مش بيقرّب: «بضع وسبعين» تفضل تقريبية وبيتقال إنها كده، ومش بتتحوّل لـ٧٣ مؤكدة.
 *  - لو كتب سنة وما اتحلّتش، بيرجّع UNPARSED بعبارتها — مش بيرجّع رقمًا ولا بيسكت.
 */
class DeathYear(
    /** السنة الهجرية، أو null لو مفيش سنة مقروءة. */
    val year: Int?,
    /** المصدر قال «بضع» أو «نيف» أو «نحو»: السنة تقريبية وبتتعرض كده. */
    val approximate: Boolean,
    /** عبارة المصدر كما هي، أو null لو ما فيش عبارة سنة. */
    val phrase: String?,
    /** [EXACT] · [APPROX] · [ABSENT] · [UNPARSED]. */
    val status: String,
)

object DeathYears {

    const val EXACT = "exact"
    const val APPROX = "approx"
    const val ABSENT = "absent"
    const val UNPARSED = "unparsed"

    /** أقدم وأحدث سنة معقولة في التقريب — بره المدى ده الرقم غلط مش سنة. */
    const val MIN_YEAR = 1
    const val MAX_YEAR = 1500

    private const val MAX_PHRASE = 70

    private val UNIT = mapOf(
        "احدي" to 1, "احدى" to 1, "واحده" to 1, "واحد" to 1, "اثنتين" to 2, "اثنين" to 2, "اثنتان" to 2, "اثنان" to 2,
        "ثلاث" to 3, "ثلاثه" to 3, "اربع" to 4, "اربعه" to 4, "خمس" to 5, "خمسه" to 5,
        "ست" to 6, "سته" to 6, "سبع" to 7, "سبعه" to 7, "ثمان" to 8, "ثمانيه" to 8, "ثماني" to 8,
        "تسع" to 9, "تسعه" to 9,
    )
    private val TEN = mapOf(
        "عشرين" to 20, "ثلاثين" to 30, "اربعين" to 40, "خمسين" to 50,
        "ستين" to 60, "سبعين" to 70, "ثمانين" to 80, "تسعين" to 90,
    )
    private val HUNDRED = mapOf(
        "مئه" to 100, "مايه" to 100, "مئتين" to 200, "مئتان" to 200, "مايتين" to 200, "مايتان" to 200,
        "ثلاثمئه" to 300, "اربعمئه" to 400, "خمسمئه" to 500, "ستمئه" to 600,
        "سبعمئه" to 700, "ثمانمئه" to 800, "تسعمئه" to 900,
        "ثلاثمايه" to 300, "اربعمايه" to 400, "خمسمايه" to 500, "ستمايه" to 600,
        "سبعمايه" to 700, "ثمانمايه" to 800, "تسعمايه" to 900,
    )
    private val APPROX_WORDS = setOf("بضع", "نيف", "نحو", "قريب", "ضرب")

    private val DEATH = Regex("(?:مات|توفي|توفى|قتل|استشهد)\\s+سنه\\s+")

    /** تطبيع بلا فقدان: تشكيل وتطويل بره، ووحدة الحروف زي فهرس الرواة. */
    fun flat(s: String): String = norm(s).first

    /** النص المطبَّع + خريطة كل حرف مطبَّع لموضعه في الأصل — عشان العبارة المعروضة تفضل نص المصدر بحروفه. */
    private fun norm(s: String): Pair<String, IntArray> {
        val sb = StringBuilder(s.length)
        val map = IntArray(s.length + 1)
        for (i in s.indices) {
            val c = s[i]
            val t = c.code
            if (t in 0x064B..0x065F || t == 0x0670 || t == 0x0640 || t in 0x06D6..0x06ED) continue
            val k = when (c) {
                'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                'ى' -> 'ي'
                'ة' -> 'ه'
                'ئ' -> 'ي'
                'ؤ' -> 'و'
                'ک' -> 'ك'
                else -> c
            }
            map[sb.length] = i
            sb.append(k)
        }
        return Pair(sb.toString(), map)
    }

    /**
     * سنة الوفاة من ترجمة: [title] عنوانها (فيه الاسم والرتبة والطبقة) و[body] جسمها (فيه السنة).
     * الجسم الأول لأن السنة فيه، والعنوان بديل.
     */
    fun of(title: String, body: String): DeathYear {
        for (src in listOf(body, title)) {
            val (flatText, map) = norm(src)
            val m = DEATH.find(flatText) ?: continue
            val phrase = phraseAt(src, flatText, map, m.range.first)
            val num = numberAfter(flatText, m.range.last + 1)
            if (num == null) return DeathYear(null, false, phrase, UNPARSED)
            if (num.first < MIN_YEAR || num.first > MAX_YEAR) return DeathYear(null, false, phrase, UNPARSED)
            // «بضع وسبعين» مش ٧٠ ولا ٧٣: المصدر قال تقريبي، فبنعرض العبارة بلا رقم.
            if (num.second) return DeathYear(null, true, phrase, APPROX)
            return DeathYear(num.first, false, phrase, EXACT)
        }
        return DeathYear(null, false, null, ABSENT)
    }

    /**
     * عبارة المصدر من أول «مات» لحد آخر الجملة أو ٧٠ حرفًا على حدود الكلمة.
     * بتتقطّع من **النص الأصلي** بالخريطة، فالعبارة المعروضة هي حروف المصنف نفسه بتشكيلها.
     */
    private fun phraseAt(src: String, flatText: String, map: IntArray, from: Int): String {
        var end = from
        val stop = minOf(flatText.length, from + MAX_PHRASE)
        while (end < stop) {
            val c = flatText[end]
            if (c == '\n' || c == '.' || c == '،' || c == '؛') break
            end++
        }
        if (end == stop && stop < flatText.length) {
            val sp = flatText.lastIndexOf(' ', end)
            if (sp > from) end = sp
        }
        if (end <= from) end = minOf(flatText.length, from + 1)
        val a = map[from]
        val b = map[end - 1] + 1
        return src.substring(a, b).trim().trim('.', '،', '؛')
    }

    /** الأرقام المكتوبة بالحروف بعد «سنة»: (السنة، تقريبية؟) أو null. */
    private fun numberAfter(flatText: String, at: Int): Pair<Int, Boolean>? {
        val rest = flatText.substring(at).substringBefore('\n')
        val toks = rest.split(' ', '\t').filter { it.isNotBlank() }.take(8)
        var total = 0
        var approx = false
        var got = 0
        for (i in toks.indices) {
            val raw = toks[i].trim('.', ':', ')', '(', '،', '؛')
            if (raw.isEmpty()) break
            val w = if (raw.length > 2 && raw.startsWith("و")) raw.substring(1) else raw
            if (APPROX_WORDS.contains(w)) { approx = true; continue }
            if (w == "عشر" || w == "عشره") { if (total == 0) total = 10; got++; continue }
            val ten = TEN[w]
            val hundred = HUNDRED[w]
            val unit = UNIT[w]
            when {
                hundred != null -> { total += hundred; got++ }
                ten != null -> { total += ten; got++ }
                unit != null -> {
                    val next = if (i + 1 < toks.size) toks[i + 1].trim('.', ':', ')', '(', '،', '؛') else ""
                    if (next == "عشر" || next == "عشره") total += 10 + unit else total += unit
                    got++
                }
                else -> break
            }
        }
        if (got == 0 || total <= 0) return null
        return Pair(total, approx)
    }
}
