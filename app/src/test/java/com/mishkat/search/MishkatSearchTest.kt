package com.mishkat.search

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * تست الانحدار على ٢٧ سؤال حقيقي.
 * الأرقام المرجعية: باب top-3 ≥ ١٨ · قسم top-1 ≥ ١٢.
 * لو نزلوا، التست يفشل — عشان مايحصلش تراجع صامت.
 *
 * الأصل: assets/test/sections.tsv (book \t ordinal \t title \t body)
 *        assets/test/golden.tsv   (qid \t question \t goldBook \t goldOrdinal)
 */
class MishkatSearchTest {

    private fun loadSections(f: File): Map<String, List<MishkatSearch.Section>> {
        val out = LinkedHashMap<String, MutableList<MishkatSearch.Section>>()
        f.forEachLine(Charsets.UTF_8) { line ->
            if (line.isBlank()) return@forEachLine
            val p = line.split('\t', limit = 4)
            if (p.size < 4) return@forEachLine
            out.getOrPut(p[0]) { ArrayList() }
                .add(MishkatSearch.Section(p[1].toInt(), p[2], p[3]))
        }
        return out
    }

    @Test
    fun golden27() {
        val dir = File("assets/test")
        MishkatSearch.loadDict(File("assets/fiqh_dict.tsv"))
        val books = loadSections(File(dir, "sections.tsv"))
            .mapValues { (name, secs) -> MishkatSearch.Index(name, secs.sortedBy { it.ordinal }) }

        var chapterTop3 = 0
        var sectionTop1 = 0
        var n = 0
        File(dir, "golden.tsv").forEachLine(Charsets.UTF_8) { line ->
            if (line.isBlank()) return@forEachLine
            val p = line.split('\t')
            if (p.size < 4) return@forEachLine
            val idx = books[p[2]] ?: return@forEachLine
            n++
            val (secs, chs) = idx.search(p[1])
            if (secs.firstOrNull()?.ordinal == p[3].toInt()) sectionTop1++
            // الباب الذهبي = الباب اللي فيه القسم الذهبي
            val goldChap = idx.chapterOfOrdinal(p[3].toInt())
            if (goldChap != null && goldChap in chs) chapterTop3++
        }

        println("n=$n  باب top-3=$chapterTop3  قسم top-1=$sectionTop1")
        assertTrue(chapterTop3 >= 18, "باب top-3 نزل لـ $chapterTop3 (الحد ١٨)")
        assertTrue(sectionTop1 >= 12, "قسم top-1 نزل لـ $sectionTop1 (الحد ١٢)")
    }
}
