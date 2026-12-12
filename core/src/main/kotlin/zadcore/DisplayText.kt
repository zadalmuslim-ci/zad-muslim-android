/* © زاد المسلم · 2026 */
package zadcore

/** Filters structural markers at display time without editing the stored source. */
object DisplayText {

    private val MS = Regex("ms[0-9]+")
    private val PAGE = Regex("PageV[0-9]+P[0-9]+")
    private val BIO = Regex("#{1,6}[ \t]*${'$'}[ \t]*BIO_MAN${'$'}[ \t]*")
    private val BARE = Regex("${'$'}[ \t]*BIO_MAN${'$'}[ \t]*")
    private val OPENITI = Regex("\uFEFF?######OpenITI#")
    private val ENDNOTES = Regex("#*\\bENDNOTES\\b#*")
    private val NO_PAGE = Regex("-{2,}[ \t]*NO PAGE NO[ \t]*-{2,}")
    private val EMPTY_TAG = Regex("<\\\\n>")
    private val BRACES = Regex("\\{\\{([^{}]{0,80})\\}\\}")
    private val MARKERS = listOf(MS, PAGE, BIO, BARE, OPENITI, ENDNOTES, NO_PAGE, EMPTY_TAG)

    fun of(s: CharSequence): String = of(s.toString())

    fun of(s: String): String {
        if ("ms" !in s && "PageV" !in s && '$' !in s && "OpenITI" !in s &&
            "ENDNOTES" !in s && "NO PAGE NO" !in s && '<' !in s && "{{" !in s) return s
        var t = s
        for (rule in MARKERS) t = rule.replace(t) { m ->
            val before = t.getOrNull(m.range.first - 1)
            val after = t.getOrNull(m.range.last + 1)
            if (before?.isLetterOrDigit() == true && after?.isLetterOrDigit() == true) " " else ""
        }
        // Unknown wiki tags keep their text; the caller may resolve known tags first.
        return BRACES.replace(t) { it.groupValues[1] }
    }

    fun has(s: String): Boolean = MARKERS.any { it.containsMatchIn(s) } || BRACES.containsMatchIn(s)
}
