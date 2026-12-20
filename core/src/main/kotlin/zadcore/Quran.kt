/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import java.security.MessageDigest

class Surah(val n: Int, val name: String, val type: String, val total: Int, val verses: List<String>)

object Quran {
    /** Parses data/quran.js: a comment line, "window.DB=...;" and "DB.quran=[...];". */
    fun parse(js: String): List<Surah> {
        val k = js.indexOf("DB.quran=")
        if (k < 0) throw JsonError("no DB.quran")
        var body = js.substring(k + "DB.quran=".length).trimEnd()
        if (body.endsWith(";")) body = body.dropLast(1)
        @Suppress("UNCHECKED_CAST")
        val arr = Json(body).parse() as List<Map<String, Any?>>
        return arr.map { m ->
            @Suppress("UNCHECKED_CAST")
            Surah((m["n"] as Double).toInt(), m["name"] as String, m["type"] as String, (m["total"] as Double).toInt(), m["v"] as List<String>)
        }
    }
    /** Same fingerprint as the shipped app: verses joined by \n inside a surah and between surahs, UTF-8, SHA-256. */
    fun fingerprint(q: List<Surah>): String {
        val joined = q.joinToString("\n") { it.verses.joinToString("\n") }
        return MessageDigest.getInstance("SHA-256").digest(joined.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}
