/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.Jx
import zadcore.WsEntry

/**
 * Text for all three wisdom entry types, ported from js/wisdom.js wsText():
 *  - 'q' quran verse: text from the shipped mushaf (Data.quran), source "سورة X، الآية N".
 *  - 'r' Riyad al-Salihin hadith: text from Data.riyad by hadith id, source = chapter title.
 *  - 'h' Arba'een al-Nawawi hadith: text from data/had_arbaeen.js in the pack by hadith number.
 * No text is written by hand; every string comes from a shipped data file. FailClosed: null when the
 * data is missing, so the screen can say the text could not be loaded instead of showing an empty card.
 */
object WisdomText {
    class Out(val kind: String, val text: String, val src: String)

    @Volatile private var arb: HadithBook? = null
    @Volatile private var arbTried = false

    /** data/had_arbaeen.js is 23 KB and only read when a hadith-type wisdom entry is shown (decode-on-use). */
    private fun arbaeen(): HadithBook? {
        arb?.let { return it }
        if (arbTried) return arb
        synchronized(this) {
            arb?.let { return it }
            if (arbTried) return arb
            val js = BookPack.rootLoader?.invoke("had_arbaeen.js") ?: BookPack.volumeJs("data/had_arbaeen.js") ?: ""
            val b = Hadiths.parse(js, "HAD_ARBAEEN")
            if (b != null) arb = b
            arbTried = true
            return b
        }
    }

    /** Test seam: forget the parsed Arba'een book (so a test can prove the lazy read happens). */
    fun resetArbaeen() { synchronized(this) { arb = null; arbTried = false } }

    private fun dbl(x: Any?): Int? = Jx.int(x)

    fun of(e: WsEntry): Out? = when (e.t) {
        'q' -> {
            val s = Data.quran.getOrNull(e.s - 1) ?: return null
            val v = s.verses.getOrNull(e.a - 1) ?: return null
            Out("آية", v, "سورة ${s.name}، الآية ${e.a}")
        }
        'r' -> {
            val hs = Jx.list(Data.riyad["hadiths"]) ?: return null
            val row = hs.asSequence().mapNotNull { Jx.map(it) }.firstOrNull { dbl(it["id"]) == e.n } ?: return null
            val t = Jx.str(row["t"]) ?: return null
            val ch = dbl(row["ch"])
            val chs = Jx.list(Data.riyad["chapters"])
            val title = chs?.asSequence()?.mapNotNull { Jx.map(it) }?.firstOrNull { dbl(it["id"]) == ch }?.let { Jx.str(it["title"]) } ?: ""
            Out("حديث", t.replace("\n", " "), if (title.isEmpty()) "رياض الصالحين" else "رياض الصالحين، $title")
        }
        'h' -> {
            val b = arbaeen() ?: return null
            val row = b.hadiths.firstOrNull { it.num == e.n } ?: return null
            Out("حديث", row.text, "الأربعون النووية، الحديث ${e.n}")
        }
        else -> null
    }

    /** Every entry in the shipped wisdom list resolves to a non-empty text (used by the content test). */
    fun missing(ws: List<WsEntry>): List<WsEntry> = ws.filter { e -> of(e)?.text?.isBlank() != false }
}
