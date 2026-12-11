/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * أذكار الصباح والمساء — قارئ لأصل `assets/adhkar_hisn61.json` **بلا أي تعديل على النص**.
 *
 * **قواعد إلزامية متشفّرة في الكود نفسه:**
 * · **مفيش عدد مخترع**: [Dhikr.count] بيتعرض بس لو الأصل فيه رقم موجب. الأصل الحالي كل قيمه `null`
 *   ⇒ الشاشة ما بتعرضش «×٣» ولا أي عدد.
 * · **مفيش مصدر مخترع**: [Dhikr.sourceLine] بترجّع نص بس لما `hadith_number` موجود؛ اللي `null`
 *   ما بيتعرضش له مصدر خالص.
 * · **النص حرفي**: القارئ بياخد `text` زي ما هو — صفر تشكيل مضاف وصفر تصحيح.
 * · **الرخصة ظاهرة**: [LICENSE_NOTE] سطر إلزامي في الشاشة، مش مخفي في الإعدادات.
 */
object AdhkarData {

    /** المصدر كما هو مطلوب عرضه. */
    const val SOURCE_LABEL = "حصن المسلم — نسخة الإسلام هاوس (كتاب ٢٥٢٢)"

    /** الرخصة غير موثّقة — السطر ده إلزامي على الشاشة. */
    const val LICENSE_NOTE = "المصدر: حصن المسلم — نسخة الإسلام هاوس (كتاب ٢٥٢٢) · الرخصة غير موثّقة"

    class Dhikr(
        val chapter: String,
        val chapterIndex: Int,
        val itemIndex: Int,
        val text: String,
        /** العدد من الأصل. `null` = الأصل ما قالش، ومفيش رقم بيتكتب مكانه. */
        val count: Int?,
        val fadl: String?,
        val book: String?,
        val number: String?,
    ) {
        /** سطر المصدر — فاضي لو الأصل مافيهوش رقم حديث. */
        fun sourceLine(): String {
            val b = book?.trim().orEmpty()
            val n = number?.trim().orEmpty()
            if (b.isEmpty() || n.isEmpty()) return ""
            return b + " · حديث " + n
        }

        /** نص العدد للعرض، أو فاضي. مش بيخترع «١» لما الأصل يقول `null`. */
        fun countLabel(): String {
            val c = count ?: return ""
            return if (c <= 0) "" else SkinC.num(c)
        }
    }

    /**
     * قراءة الأصل. أي عنصر تالف بيتخطّى (بلا رمي)، والترتيب زي الأصل: `chapter_index` ثم `item_index`.
     */
    fun parse(json: String): List<Dhikr> {
        val rows = runCatching { MiniJson.objects(json) }
            .onFailure { Faults.bad("adhkar.parse", Faults.MSG_CONTENT, it) }
            .getOrElse { emptyList() }
        val out = ArrayList<Dhikr>()
        for ((i, o) in rows.withIndex()) {
            val text = o["text"]?.takeIf { !it.isNull }?.str ?: ""
            if (text.isBlank()) continue
            out.add(
                Dhikr(
                    chapter = o["chapter"]?.takeIf { !it.isNull }?.str ?: "",
                    chapterIndex = o["chapter_index"]?.takeIf { !it.isNull }?.num?.toIntOrNull() ?: 0,
                    itemIndex = o["item_index"]?.takeIf { !it.isNull }?.num?.toIntOrNull() ?: i,
                    text = text,
                    count = o["count"]?.takeIf { !it.isNull }?.num?.toDoubleOrNull()?.toInt(),
                    fadl = o["fadl"]?.takeIf { !it.isNull }?.str?.ifBlank { null },
                    book = o["hadith_book"]?.takeIf { !it.isNull }?.str?.ifBlank { null },
                    number = o["hadith_number"]?.takeIf { !it.isNull }?.str?.ifBlank { null },
                ),
            )
        }
        return out.sortedWith(compareBy({ it.chapterIndex }, { it.itemIndex }))
    }

    /** تجميع بالأبواب بالترتيب — الشاشة بتلفّ على الناتج ده. */
    fun chapters(list: List<Dhikr>): List<Pair<String, List<Dhikr>>> =
        list.groupBy { it.chapter }.entries
            .sortedBy { e -> e.value.minOf { it.chapterIndex } }
            .map { it.key to it.value }

    /** عدد الأذكار اللي ليها مصدر حديث — للعرض والتقرير، مش رقم ثابت. */
    fun withSource(list: List<Dhikr>): Int = list.count { it.sourceLine().isNotEmpty() }

    /** عدد الأذكار اللي ليها عدد في الأصل — الأصل الحالي صفر. */
    fun withCount(list: List<Dhikr>): Int = list.count { !it.countLabel().isEmpty() }
}

/**
 * قارئ JSON صغير: **مصفوفة من كائنات مسطّحة** بس — اللي الأصل بيستخدمه.
 * مكتوب هنا بدل مكتبة، عشان الملف يترجم ويترسم في الساحة والجهاز بنفس البايت (org.json مش موجود في الرندر).
 * أي مدخل مش على الشكل ده بيترجع فاضي، ومفيش استثناء بيطلع برّه.
 */
internal object MiniJson {
    class V(val str: String, val num: String?, val isNull: Boolean)

    fun objects(text: String): List<Map<String, V>> {
        val out = ArrayList<Map<String, V>>()
        var i = text.indexOf('[')
        if (i < 0) return out
        i++
        val n = text.length
        while (i < n) {
            while (i < n && text[i].isWhitespace()) i++
            if (i >= n || text[i] == ']') break
            if (text[i] == ',') { i++; continue }
            if (text[i] != '{') { i++; continue }
            val obj = HashMap<String, V>()
            i++
            while (i < n && text[i] != '}') {
                while (i < n && (text[i].isWhitespace() || text[i] == ',')) i++
                if (i >= n || text[i] != '"') break
                val (k, ni) = readString(text, i) ?: break
                i = ni
                while (i < n && (text[i].isWhitespace() || text[i] == ':')) i++
                if (i >= n) break
                if (text[i] == '"') {
                    val (v, ni2) = readString(text, i) ?: break
                    obj[k] = V(v, null, false); i = ni2
                } else {
                    val start = i
                    while (i < n && text[i] != ',' && text[i] != '}') i++
                    val raw = text.substring(start, i).trim()
                    obj[k] = if (raw == "null") V("", null, true) else V(raw, raw, false)
                }
            }
            out.add(obj)
            while (i < n && text[i] != '}') i++
            i++
        }
        return out
    }

    /** يقرا نص بين علامتي تنصيص ويفكّ الـescapes. بيرجّع (النص، الموضع بعد علامة الإغلاق). */
    private fun readString(t: String, start: Int): Pair<String, Int>? {
        if (start >= t.length || t[start] != '"') return null
        val sb = StringBuilder()
        var i = start + 1
        while (i < t.length) {
            val c = t[i]
            when {
                c == '\\' && i + 1 < t.length -> {
                    when (t[i + 1]) {
                        'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'r' -> sb.append('\r')
                        '"' -> sb.append('"'); '\\' -> sb.append('\\'); '/' -> sb.append('/')
                        'u' -> {
                            val hex = t.substring(i + 2, minOf(i + 6, t.length))
                            val cp = hex.toIntOrNull(16) ?: 0
                            sb.append(cp.toChar()); i += 4
                        }
                        else -> sb.append(t[i + 1])
                    }
                    i += 2
                }
                c == '"' -> return sb.toString() to (i + 1)
                else -> { sb.append(c); i++ }
            }
        }
        return null
    }
}
