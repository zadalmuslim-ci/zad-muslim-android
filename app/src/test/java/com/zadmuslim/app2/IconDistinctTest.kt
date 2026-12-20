/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * «كل شاشة لازم أيقونة مميزة» — مقيس، مش بالعين.
 *
 * القياس على الشجرة قبل الإصلاح:
 *  - ٦٧٧ شاشة (٧١ مكتوبة بالإيد + ٦٠٦ مولّدة) كان ليها **٥٧ مفتاح بصرى** بس، وأكبر مجموعة **١٢٨ شاشة**
 *    كلهم شريحة «م» بنفس اللون.
 *  - «أدوات» و«الإعدادات» كانوا نفس أيقونة الترس بالحرف، و«السبحة/الأسماء/الحِكم» نفس النجمة،
 *    و«الطوارئ/المؤذن» نفس الجرس.
 *
 * بعد الإصلاح: ٢١ أيقونة لمعنى واحد + ١١ مجموعة عائلية مقصودة (١٣ كتاب حديث بيشاركوا أيقونة الحديث
 * لأنهم كلهم حديث) + ٤٨٢ مفتاح شريحة للشاشات المولّدة، وأكبر مجموعة ١٣ (عيلة الحديث).
 *
 * العائلات اللي بتشارك أيقونة عن قصد: معنى واحد، مش تصادم.
 */
class IconDistinctTest {

    private val hand = listOf(
        "about", "abudawud", "adabmufrad", "asd", "asma", "azkar", "bidaya", "bookmarks", "bukhari",
        "bz", "bzd", "bzj", "bzn", "calc", "calendars", "changelog", "cities", "corpusImport", "dalil",
        "darimi", "datecalc", "dedication", "duaJami", "emergency", "emergencyCorner", "fiqhTopics",
        "guide", "healthy", "hijri", "hisn", "ibnhibban", "ibnkhuzaymah", "ibnmajah", "jumua", "juzMap",
        "kbank", "library", "licenses", "malik", "muezzin", "mushaf", "muslim", "nasai", "occasions",
        "prayer", "qTour", "qibla", "qisas", "quran", "riyad", "seerah", "selfcheck", "settings",
        "sirpop139", "sources", "sunan", "surah", "surahSearch", "tafsirBaghawi", "tafsirJalalayn",
        "tafsirSadi", "tasbih", "textStats", "themes22", "tirmidhi", "tools", "ulum", "wd117", "wiki118",
        "wikt120", "wisdom"
    )

    private val families = listOf(
        setOf(
            "bukhari", "muslim", "tirmidhi", "abudawud", "nasai", "ibnmajah", "malik", "darimi",
            "ibnhibban", "ibnkhuzaymah", "adabmufrad", "riyad", "sunan"
        ),
        setOf("quran", "surah", "mushaf", "surahSearch", "juzMap", "qTour", "bookmarks", "textStats"),
        setOf("fiqhTopics", "bz", "bzd", "bzj", "bzn"),
        setOf("bidaya", "asd", "wiki118", "wd117"),
        setOf("datecalc", "calendars", "occasions", "jumua"),
        setOf("azkar", "hisn", "duaJami"),
        setOf("tafsirJalalayn", "tafsirBaghawi", "tafsirSadi"),
        setOf("seerah", "sirpop139", "qisas"),
        setOf("dalil", "library", "guide"),
        setOf("emergencyCorner", "about"),
        setOf("sources", "changelog")
    )

    /** مفيش أيقونة واحدة بمعنيين مختلفين: أي مجموعة أكبر من واحد لازم تكون عيلة معلنة. */
    @Test
    fun noTwoMeaningsShareAnIcon() {
        val bad = ArrayList<String>()
        val byIcon = hand.filter { ZadIcons.section(it) != null }.groupBy { ZadIcons.section(it) }
        for ((_, ids) in byIcon) {
            if (ids.size < 2) continue
            if (families.none { f -> ids.all { it in f } }) bad.add(ids.sorted().toString())
        }
        assertEquals("أيقونة واحدة لمعنيين مختلفين", emptyList<String>(), bad)
        println("ZAD_ICONS distinct=" + byIcon.size + " of " + hand.size)
    }

    /** العيب اللي اتبلّغ عنه بالحرف: أدوات والإعدادات كانوا نفس الترس. */
    @Test
    fun theGearIsNoLongerShared() {
        assertNotEquals(ZadIcons.section("tools"), ZadIcons.section("settings"))
        assertNotEquals(ZadIcons.section("tasbih"), ZadIcons.section("asma"))
        assertNotEquals(ZadIcons.section("asma"), ZadIcons.section("wisdom"))
        assertNotEquals(ZadIcons.section("emergency"), ZadIcons.section("muezzin"))
    }

    /** كل شاشة مكتوبة بالإيد ليها أيقونة من الجدول — صفر شريحة بحرف. */
    @Test
    fun everyHandScreenHasADrawable() {
        val gaps = hand.filter { ZadIcons.section(it) == null }
        assertEquals("شاشات مكتوبة بالإيد هتنزل لشريحة حرف", emptyList<String>(), gaps)
    }

    /** الشاشات المولّدة: الحرف + درجة اللون بيدّوا ٤٨٢ مفتاح من ٦٠٦ (كانوا ٢٨ من ٦٠٦). الرقم سقف أرضي. */
    @Test
    fun generatedChipsAreDistinctEnough() {
        val ids = GEN_ENTRIES.filter { it.id !in hand.toSet() }
        val keys = ids.map { g ->
            val title = g.probe.takeIf { it.isNotBlank() && it != "undefined" } ?: "شاشة إضافية"
            ZadIcons.chipGlyph(title) + "#" + ZadIcons.chipToneIndex(g.id)
        }
        val distinct = keys.toSet().size
        println("ZAD_CHIP_KEYS " + distinct + "/" + ids.size)
        assertTrue("شرائح الشاشات المولّدة رجعت متكررة: " + distinct + "/" + ids.size, distinct >= 480)
    }
}
