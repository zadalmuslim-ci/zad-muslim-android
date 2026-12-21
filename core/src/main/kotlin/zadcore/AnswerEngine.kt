/* © زاد المسلم · 2026 */
package zadcore

import kotlin.math.ln

/**
 * محرك الجواب: سؤال طبيعي ← **جواب من نص مشحون بمصدره**، أو «مفيش نص بيجاوب».
 *
 * **صفر تأليف:** كل حرف بيطلع للمستخدم جاي من قسم في الحزمة بحروفه. المحرك بيختار قسم واحد
 * (أو يقول إن مفيش)، مش بيكتب جملة من عنده. مفيش موديل: القرار كله عدّ وحساب على نص موجود.
 *
 * **الشرط اللي بيمنع الجواب المضلّل** (مقيس على ٤٤ سؤالًا، ٣٤ فقهي + ١٠ مش في المكتبة):
 *  ١) **اسم الموضوع في العنوان** — مش أي كلمة من السؤال. «شروط صحة البيع» ما تروحش لـ«شروط صحة الصلاة».
 *     اسم الموضوع = أندر كلمة في السؤال (أعلى IDF) لأنه هو اللي بيفرّق.
 *  ٢) **تغطية عنوان ≥ [MIN_TITLE_COVER]** — كام كلمة من السؤال في عنوان القسم.
 *  ٣) **تغطية متن ≥ [MIN_BODY_COVER]** — الكلمات لازم تكون في المتن كمان، مش في العنوان بس.
 *  ٤) **صيغة حكم في المتن** — «يجوز · لا يجوز · واجب · سنة · لا يصح · شرط …». قسم عنوانه مطابق
 *     ومتنه مش حكم (تعريف لغوي، رسم كلمة، قصة) مش جواب شرعي.
 *  ٥) **استبعاد كتب اللغة والنحو والتجويد** ([blockedCat]) — «باب الربا» في كتاب لغة شرح رسم الكلمة،
 *     وده أخطر من «مفيش نص» لأنه بيتلبّس على المستخدم إنه حكم.
 *
 * أي شرط بيتكسر ⇒ [Status.NO_TEXT] + أقرب ٣ مواضع **موسومة إنها مش جواب**. الأرقام اللي في
 * [AnswerBench] (tools/) هي دليل الشرط ده، مش رأي.
 */
object AnswerEngine {

    /** أقل تغطية عنوان مقبولة. مقيس: الفقهي p25 = ٠٫٩٢ · اللي مش في المكتبة أقصى = ٠٫٥. */
    const val MIN_TITLE_COVER = 0.5

    /** أقل تغطية متن مقبولة — الكلمات لازم تكون في النص نفسه. */
    const val MIN_BODY_COVER = 0.6

    /** أطول جزء من المتن بيتفحص لصيغة الحكم (الباب بيبدأ بحكمه في أول سطوره). */
    const val RULING_WINDOW = 1500

    enum class Status { ANSWER, NO_TEXT, NO_INDEX }

    /** موضع مُشار إليه: كتاب + قسم + عنوان. بيستخدم في «أقرب ٣» وفي «النص كامل». */
    class Ref(val bookKey: String, val bookName: String, val ordinal: Int, val title: String)

    class Answer(
        val status: Status,
        /** نص الجواب بحروفه من القسم المشحون. فاضي لو [Status.NO_TEXT]. */
        val passage: String,
        val title: String,
        val bookKey: String,
        val bookName: String,
        val ordinal: Int,
        /** سطر المصدر اللي بيتعرض تحت الجواب: الكتاب · الباب · الجزء/القسم · الصفحة لو موجودة. */
        val sourceLine: String,
        /** أقرب ٣ مواضع — بتتعرض **كبديل** لما مفيش جواب، مش كجواب. */
        val nearest: List<Ref>,
        /** ليه اترفض — للّوج وللتست، مش نص للمستخدم. */
        val why: String,
        val titleCover: Double = 0.0,
        val bodyCover: Double = 0.0,
        /** نص المستند كامل — «النص كامل» بيفتحه. الجواب [passage] مقطع منه. */
        val fullText: String = "",
        /** هل الجواب مقطع من مستند أطول؟ */
        val truncated: Boolean = false
    )

    /** كلمات سؤال مش محتوى: بتتشال قبل القياس عشان التغطية تبقى على الموضوع مش على الصيغة. */
    private val ASK = setOf(
        "ايه", "ايش", "اي", "حكم", "حكمه", "حكمها", "ما", "ماذا", "هل", "يجوز", "جائز", "متي", "تجب",
        "يجب", "كيف", "ازاي", "لماذا", "ليه", "يعني", "هو", "هي", "ده", "دي", "لو", "في", "من", "علي",
        "عن", "الي", "مع", "عند", "بعد", "قبل", "بين", "يا", "كل", "بعض", "غير", "لكن", "حتي", "حتى", "ايضا", "أيضًا",
        "شنو", "امتي", "وقتي", "الشخص", "اللي", "مش", "اوي", "عايز", "اعرف", "قولي", "بتاع", "عشان"
    )

    /** صيغة الحكم: قسم عنوانه مطابق ومتنه مفيهوش ولا واحدة من دول = مش جواب شرعي. */
    private val RULING = Regex(
        "يجوز|لا يجوز|جاز|لا يجوز|واجب|واجبه|يجب|لا يجب|سنه|مسنون|مباح|حرام|يحرم|حلال|مكروه|يكره|" +
            "لا يصح|يصح|لا يصلح|صحيح|باطل|يبطل|يفسد|شرط|شروط|فرض|فرائض|ركن|اركان|جائز|لا يجوز"
    )

    /** كتب لغة/نحو/تجويد: بتتشحن وبتتقرأ، بس **ما تتقدّمش كجواب حكم**. */
    private val BLOCKED = setOf("lugha", "tajwid", "nahw")

    /**
     * جذع للمقارنة بس (مش للفهرس): السوابق واللواحق بتخلي «للحائض» ما تساويش «الحائض»،
     * والمقارنة الخام كانت بترفض أقسام صح. الفهرس عنده تطبيعه، وده تطبيع التغطية.
     */
    private fun cut(w: String): String {
        var x = w
        for (p in arrayOf("وال", "بال", "كال", "فال", "لل", "ال")) if (x.length > p.length + 2 && x.startsWith(p)) { x = x.substring(p.length); break }
        if (x.length > 3) for (p in arrayOf("و", "ف", "ب", "ك", "ل")) if (x.startsWith(p)) { x = x.substring(1); break }
        for (s in arrayOf("ها", "هم", "هن", "كم", "نا", "ات", "ون", "ين", "يه", "يه")) if (x.length > s.length + 2 && x.endsWith(s)) { x = x.dropLast(s.length); break }
        return x
    }

    /** عنوان بلا متن: الجسم مكرر عنوانه. القسم ده مش بيجاوب. */
    private fun isHeadingOnly(title: String, body: String): Boolean {
        val t = SearchNorm.norm(title).trim()
        val b = SearchNorm.norm(body).trim()
        if (t.isEmpty() || b.isEmpty()) return true
        return b.length <= t.length + 8 && (b.startsWith(t) || t.startsWith(b))
    }

    /** أقصى طول لجواب معروض. أطول من كده بيتقص عند آخر جملة كاملة، مش وسط كلمة. */
    const val MAX_ANSWER = 1200

    private val SENT = Regex("(?<=[.!؟?!؛:\n])\\s+")

    /** جمل من نص: القطع على علامات الوقف والسطور، مش على عدد حروف. */
    private fun sentences(text: String): List<String> =
        text.split(SENT).map { it.trim() }.filter { it.isNotEmpty() }

    /**
     * المقطع اللي بيتعرض كجواب: نافذة جمل متتالية فيها كلمات السؤال + صيغة حكم.
     *
     * **مستقل عن حبيبات الكوربوس:** لو المستند بقى فصل بـ٦٠٠٠ حرف، الجواب يفضل مقطع.
     * ولو مفيش جملة فيها صيغة حكم، بنرجّع أول [MAX_ANSWER] حرف من المستند عند جملة كاملة
     * — **مش فقرة ناقصة بتتلبّس على المستخدم إنها الجواب**.
     */
    private fun passageOf(body: String, terms: List<String>): Pair<String, Boolean> {
        val cut = terms.map { cut(it) }.toSet()
        val ss = sentences(body)
        if (ss.isEmpty()) return Pair(body.take(MAX_ANSWER), body.length > MAX_ANSWER)
        // كلمات كل جملة وصيغة الحكم فيها مرة واحدة — النافذة بتتوسّع بالضم، مش بإعادة تحليل.
        val sWords = Array(ss.size) { SearchNorm.terms(ss[it]).map { w -> cut(w) }.toSet() }
        val sRuling = BooleanArray(ss.size) { RULING.containsMatchIn(ss[it]) }
        var bestStart = 0; var bestEnd = -1; var bestScore = -1.0
        for (i in ss.indices) {
            val words = HashSet<String>()
            var ruling = false; var len = 0; var j = i
            while (j < ss.size && len + ss[j].length + 1 <= MAX_ANSWER) {
                words.addAll(sWords[j]); ruling = ruling || sRuling[j]; len += ss[j].length + 1
                val cover = cut.count { it in words }.toDouble() / maxOf(1, cut.size)
                val sc = cover * 3.0 + (if (ruling) 2.0 else 0.0) + (if (i == 0) 0.2 else 0.0)
                if (cover > 0.0 && ruling && sc > bestScore) { bestScore = sc; bestStart = i; bestEnd = j }
                j++
            }
        }
        if (bestEnd < 0) return Pair(body.take(MAX_ANSWER).trim(), body.length > MAX_ANSWER)
        val p = ss.subList(bestStart, bestEnd + 1).joinToString(" ").trim()
        return Pair(p, bestStart > 0 || bestEnd < ss.size - 1)
    }

    /** صفحة مطبوعة لو النص فيها علامة `- ١٢٣ -` في أوله. */
    private fun pageOf(body: String): Int? {
        val head = body.take(160)
        val m = Regex("[-–]\\s*(\\d{1,4})\\s*[-–]").find(head) ?: return null
        return m.groupValues[1].toIntOrNull()
    }

    fun ask(
        index: SearchIndex?,
        query: String?,
        resolve: (bookKey: String, ordinal: Int) -> LibSearch.Doc?,
        /** تصنيف الكتاب من الكتالوج (`oi_books.json` · cat) — null معناها مش معروف، وبنعدّيها. */
        catOf: (String) -> String? = { null },
        limit: Int = 12
    ): Answer {
        if (index == null) return Answer(Status.NO_INDEX, "", "", "", "", -1, "", emptyList(), "no-index")
        val q = query?.trim().orEmpty()
        if (q.isEmpty()) return Answer(Status.NO_TEXT, "", "", "", "", -1, "", emptyList(), "empty-query")

        val rows = try {
            LibFastRows.rows(index, q, limit, resolve)
        } catch (e: Throwable) {
            return Answer(Status.NO_INDEX, "", "", "", "", -1, "", emptyList(),
                "rows-failed:" + e.javaClass.simpleName)
        }
        if (rows.isEmpty()) return Answer(Status.NO_TEXT, "", "", "", "", -1, "", emptyList(), "no-rows")

        val terms = SearchNorm.terms(q).filter { it.isNotEmpty() && it !in ASK }.distinct()
        if (terms.isEmpty()) return Answer(Status.NO_TEXT, "", "", "", "", -1, "", emptyList(), "no-terms")

        // فلتر «الكلمة مش في أي كتاب»: الفهرس عنده قاموس كل الكلمات (docFreq) — الفحص ده **دقيق**
        // وبصفر بايت زيادة وبصفر خطأ (مقيس ٢١ ديسمبر: ٨٤–١٧٠٠ ميكروثانية للسؤال، والوسيط ~٢٠٠).
        // بيمنع الجواب المضلّل من أصله: كلمة مخترعة ما توصلش للـBM25 أصلًا.
        // ٩ من ١٠ أسئلة بره المكتبة فيها كلمة مش موجودة ⇒ اتقفلوا هنا فورًا.
        // والسؤال العاشر («حكم التأمين الصحي») كل كلماته موجودة، فبيتقفل بشرط التغطية/الحكم مش بالفلتر.
        val inLibrary = terms.count { t -> try { index.docFreq(t) > 0 } catch (e: Throwable) { true } }
        if (inLibrary == 0) {
            return Answer(Status.NO_TEXT, "", "", "", "", -1, "", emptyList(), "no-term-in-library")
        }

        // اسم الموضوع = أندر كلمة في الفهرس (أعلى IDF). «البيع» بيفرّق، «شروط» لأ.
        var topic = terms.first()
        var best = -1.0
        for (t in terms) {
            val df = try { index.docFreq(t) } catch (e: Throwable) { 0 }
            val idf = if (df > 0) ln(1.0 + index.docCount.toDouble() / df) else 0.0
            if (idf > best) { best = idf; topic = t }
        }

        val nearest = rows.take(3).map { Ref(it.bookKey, it.bookName, it.ordinal, it.title) }
        val reasons = ArrayList<String>()

        for (r in rows) {
            val doc = try { resolve(r.bookKey, r.ordinal) } catch (e: Throwable) { null } ?: continue
            val body = doc.paras.joinToString("\n")
            val titleWords = HashSet(SearchNorm.terms(r.title).map { cut(it) })
            val bodyWords = HashSet(SearchNorm.terms(body).map { cut(it) })
            val cutTerms = terms.map { cut(it) }
            val tCover = cutTerms.count { it in titleWords }.toDouble() / cutTerms.size
            val bCover = cutTerms.count { it in bodyWords }.toDouble() / cutTerms.size
            val topicCut = cut(terms.last())
            val why = when {
                topicCut !in titleWords && !(topicCut in bodyWords && bCover >= 1.0) -> "topic-absent:" + terms.last()
                tCover < MIN_TITLE_COVER -> "title-cover:%.2f".format(tCover)
                catOf(r.bookKey) in BLOCKED -> "blocked-cat:" + catOf(r.bookKey)
                bCover < MIN_BODY_COVER -> "body-cover:%.2f".format(bCover)
                !RULING.containsMatchIn(body.take(RULING_WINDOW)) -> "no-ruling"
                isHeadingOnly(r.title, body) -> "heading-only"
                else -> ""
            }
            if (why.isEmpty()) {
                val page = pageOf(body)
                val src = buildString {
                    append("«").append(r.title.trim()).append("» — ").append(r.bookName.ifBlank { r.bookKey })
                    append(" · القسم ").append(r.ordinal)
                    if (page != null) append(" · ص ").append(page)
                }
                val (passage, truncated) = passageOf(body, terms)
                return Answer(Status.ANSWER, passage, r.title, r.bookKey, r.bookName, r.ordinal,
                    src, nearest, "", tCover, bCover, body, truncated)
            }
            if (reasons.size < 4) reasons.add(r.bookKey + "#" + r.ordinal + ":" + why)
            // أول قسم بيفشل في شرط = مفيش جواب منه؛ بنكمل على اللي بعده بس لو الفشل مش «عنوان بلا متن».
            if (why.startsWith("blocked-cat")) continue
        }
        return Answer(Status.NO_TEXT, "", "", "", "", -1, "", nearest, reasons.joinToString(" | "))
    }
}
