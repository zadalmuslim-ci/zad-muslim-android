package zadcore

/**
 * تقسيم النص العربي لجُمل — الوحدة اللي هيتظلل عليها في قارئ الكتب.
 *
 * **ليه الجملة مش الفقرة:** قِسنا ٩٦ فقرة في الشجرة: الوسيط ٣٫٨ سطر، لكن **٣٤٪ فوق ٦ سطور** وأطولها
 * ٤١ سطر. تظليل الفقرة يعني تلوين صفحة في تلت الحالات، فالجملة هي الوحدة المفيدة.
 *
 * **والعربي مش إنجليزي، فالتقسيم بيدخل حاجات مالهاش مثيل:**
 *  - **الآيات `﴿…﴾`**: ممنوع التقسيم جوّاها حتى لو فيها نقطة.
 *  - **الاختصارات**: «ص ١٢٥.» · «ج٣/٤٥٦» · «(ت ٢٥٦هـ)» — النقطة جوه رقم أو بعد اختصار مش نهاية جملة.
 *  - **الألقاب**: «ﷺ» · «صلى الله عليه وسلم» · «رضي الله عنه» · «رحمه الله» · «عليه السلام» —
 *    الجملة اللي في وسطها لقب تفضل **جملة واحدة**.
 *  - **القطع القصيرة**: أي جزء أقل من [MIN_WORDS] كلمات بيتدمج باللي قبله، عشان ما يطلعش «قال.»
 *    لوحده كوحدة تظليل مالهاش معنى.
 *
 * منطق نقي: بيتقاس على الـJVM من غير أندرويد.
 */
object SentenceSplit {

    /** أقل عدد كلمات لوحدة مستقلة. أقل من كده بيتدمج باللي قبله. */
    const val MIN_WORDS = 3

    private const val OPEN_AYAH = '﴿'
    private const val CLOSE_AYAH = '﴾'

    /** نهايات الجمل. النقطتان والفواصل مش نهايات: بيستعملوا كتير جوه السند والترقيم. */
    private val ENDS = charArrayOf('.', '؟', '!', '؛')

    /** ألقاب لو الجملة وقفت عندها تبقى مقطوعة في نصها. */
    private val TITLES = listOf("ﷺ", "صلى الله عليه وسلم", "رضي الله عنه", "رحمه الله", "عليه السلام")

    /** اختصارات اللي نقطتها مش نهاية جملة. */
    private val ABBREV = setOf("ص", "ج", "ت", "هـ", "د", "ط", "م", "خ", "هـ.")

    private fun words(s: String): Int = s.trim().split(' ', '\n', '\t', '\u00a0').count { it.isNotBlank() }

    /**
     * المدى (بداية..نهاية) للجملة اللي فيها الحرف رقم [offset]، أو null لو النص فاضي.
     *
     * التظليل محتاج **مكان** الجملة في النص الأصلي مش نصها: المدى بيرجع على النص الأصلي بالحرف،
     * فالتظليل بيقع على الحرف الصح من غير ما النص يتغيّر.
     */
    fun rangeAt(text: String, offset: Int): IntRange? {
        if (text.isEmpty()) return null
        val at = offset.coerceIn(0, text.length - 1)
        var start = 0
        var i = 0
        var inAyah = false
        var lastEnd = -1
        var lastStart = 0
        while (i < text.length) {
            val c = text[i]
            if (c == OPEN_AYAH) inAyah = true
            if (c == CLOSE_AYAH) inAyah = false
            if (!inAyah && ENDS.contains(c)) {
                val end = i
                if (at <= end) return start..end
                lastStart = start
                lastEnd = end
                // 2026-12-22 (ReaderHighlightTest): البداية كانت `i + 1` — يعنى على **المسافة**
                // اللي بعد النقطة. التظليل كان بيبدأ بحرف مسافة، فيبان مزحلق حرف لليمين،
                // والمدى اللي بيترجّع كان بيتضمن المسافة. البداية بقت أول حرف غير مسافة.
                var s = i + 1
                while (s < text.length && text[s].isWhitespace()) s++
                start = s
            }
            i++
        }
        if (lastEnd < 0) return 0 until text.length
        return lastStart..text.lastIndex
    }

    /** بترجّع الجُمل بترتيبها. النص الفاضي بيرجّع قائمة فاضية، مش عنصر فاضي. */
    fun split(text: String): List<String> {
        val t = text.trim()
        if (t.isEmpty()) return emptyList()
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var inAyah = false
        var i = 0
        while (i < t.length) {
            val c = t[i]
            if (c == OPEN_AYAH) inAyah = true
            if (c == CLOSE_AYAH) inAyah = false
            cur.append(c)
            if (!inAyah && ENDS.contains(c)) {
                val tail = cur.toString().trimEnd()
                // اختصار: كلمة واحدة قصيرة قبل النقطة، أو نقطة جوه رقم
                val lastWord = tail.dropLast(1).trimEnd().substringAfterLast(' ').trim()
                val afterDigit = i > 0 && t[i - 1].isDigit()
                val looksAbbrev = lastWord.length <= 3 && lastWord in ABBREV
                val titleCut = TITLES.any { tail.endsWith(it) }
                val nextCh = t.getOrNull(i + 1)
                val atEnd = nextCh == null || nextCh == ' ' || nextCh == '\n'
                if (!afterDigit && !looksAbbrev && !titleCut && atEnd && words(cur.toString()) >= MIN_WORDS) {
                    out.add(cur.toString().trim())
                    cur.setLength(0)
                }
            }
            i++
        }
        if (cur.toString().isNotBlank()) out.add(cur.toString().trim())
        return mergeShort(out)
    }

    /** الدمج: أي وحدة أقل من [MIN_WORDS] كلمات بتتضم للي قبلها، وأول وحدة بتتضم للي بعدها. */
    private fun mergeShort(list: List<String>): List<String> {
        if (list.size <= 1) return list
        val out = ArrayList<String>()
        var carry = ""
        for (s in list) {
            val piece = if (carry.isEmpty()) s else carry + " " + s
            if (words(piece) < MIN_WORDS) {
                carry = piece
            } else {
                out.add(piece)
                carry = ""
            }
        }
        if (carry.isNotEmpty()) {
            if (out.isEmpty()) out.add(carry) else out[out.size - 1] = out[out.size - 1] + " " + carry
        }
        return out
    }
}
