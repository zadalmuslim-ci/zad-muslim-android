/* © زاد المسلم · 2026 */
package zadcore

/** Filters structural markers at display time without editing the stored source. */
object DisplayText {

    private val MS = Regex("ms[0-9]+")
    private val PAGE = Regex("PageV[0-9]+P[0-9]+")
    // 2026-12-13 (عيب مقيس من رن 49048112477): `${'$'}` في كوتلن بيدّي `$` **عارية في الـregex**،
    // و`$` في الـregex = علامة نهاية النص مش حرف. فالـBIO والـBARE كانوا مستحيل يطابقوا حاجة أبدًا:
    // الدليل من اللوج بالحرف: input=[### $BIO_MAN$باب] expected=[باب] actual=[### $BIO_MAN$باب].
    // يعني العلامة كانت بتوصل للقارئ زي ما هي. التصليح: `\\${'$'}` = `\$` = دولار حرفي.
    private val BIO = Regex("#{1,6}[ \t]*\\${'$'}[ \t]*BIO_MAN\\${'$'}[ \t]*")
    private val BARE = Regex("\\${'$'}[ \t]*BIO_MAN\\${'$'}[ \t]*")
    private val OPENITI = Regex("\uFEFF?######OpenITI#")
    private val ENDNOTES = Regex("#*\\bENDNOTES\\b#*")
    private val NO_PAGE = Regex("-{2,}[ \t]*NO PAGE NO[ \t]*-{2,}")
    private val EMPTY_TAG = Regex("<\\\\n>")
    private val BRACES = Regex("\\{\\{([^{}]{0,80})\\}\\}")
    // 2026-12-13: وسم السطر — #/|/@ في **أول السطر** بس (وسط النص ممكن يكون محتوى).
    // مقيس: ١٩١ من ٥١١ ملف مشحون أول متنهم وسم، والقارئ كان بيعرضه للمستخدم.
    private val LINE_MARK = Regex("(?m)^[ \\t]*[#|@][#|@ \\t]*")
    private val META_BLOCK = Regex("(?m)^#META#[^\\n]*\\n?")
    private val MARKERS = listOf(META_BLOCK, MS, PAGE, BIO, BARE, OPENITI, ENDNOTES, NO_PAGE, EMPTY_TAG, LINE_MARK)

    /**
     * محارف غير مرئية: رابط صفري (ZWJ) جوّه الكلمة زي «ضعيف‍الحديث» بيخلّي الكلمة تتقري غلط في بعض
     * الخطوط، ومعه ZWNJ وعلامات الاتجاه والشرطة اللينة وBOM. دي **عيب عرض** بيتشال وقت الرسم بس —
     * النص المخزّن ما بيتغيّرش ولا بايت.
     */
    private val INVISIBLE = Regex("[\u200B-\u200F\u00AD\u2060-\u2064\u202A-\u202E\u2066-\u2069\uFEFF]")

    private fun hasInvisible(s: String): Boolean {
        for (c in s) {
            val t = c.code
            if (t in 0x200B..0x200F || t == 0x00AD || t in 0x2060..0x2064 ||
                t in 0x202A..0x202E || t in 0x2066..0x2069 || t == 0xFEFF) return true
        }
        return false
    }

    fun of(s: CharSequence): String = of(s.toString())

    fun of(s: String): String {
        if ("ms" !in s && "PageV" !in s && '$' !in s && "OpenITI" !in s &&
            "ENDNOTES" !in s && "NO PAGE NO" !in s && '<' !in s && "{{" !in s &&
            '#' !in s && '|' !in s && '@' !in s && !hasInvisible(s)) return s
        var t = if (hasInvisible(s)) INVISIBLE.replace(s, "") else s
        for (rule in MARKERS) t = rule.replace(t) { m ->
            val before = t.getOrNull(m.range.first - 1)
            val after = t.getOrNull(m.range.last + 1)
            if (before?.isLetterOrDigit() == true && after?.isLetterOrDigit() == true) " " else ""
        }
        // Unknown wiki tags keep their text; the caller may resolve known tags first.
        return BRACES.replace(t) { it.groupValues[1] }
    }

    fun has(s: String): Boolean = hasInvisible(s) || MARKERS.any { it.containsMatchIn(s) } || BRACES.containsMatchIn(s)
}
