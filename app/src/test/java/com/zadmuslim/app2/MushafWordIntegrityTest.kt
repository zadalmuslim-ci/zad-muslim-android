package com.zadmuslim.app2

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import zadcore.Quran

/**
 * تدقيق كلمة بكلمة لكل ٦٠٤ صفحة: كل كلمة في المصحف لازم تظهر مرة واحدة، بترتيبها، في صفحتها.
 * الكشيدة (U+0640) بتتشال قبل المقارنة لأنها مطّ عرض مش حرف.
 */
@RunWith(RobolectricTestRunner::class)
class MushafWordIntegrityTest {

    private fun norm(w: String): String =
        w.replace("\u0640", "").trim()

    @Test
    fun everyPageKeepsEveryWordInOrder() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        assertTrue("quran.js missing", AssetIo.open(ctx, "quran.js").use { it.read() >= 0 })
        val q = Quran.parse(AssetIo.open(ctx, "quran.js").bufferedReader().use { it.readText() })
        assertTrue("MushafMap failed to load", MushafMap.ensure(ctx))

        val measure: (String) -> Float = { s -> s.length * 10f }
        var pagesOk = 0
        val bad = ArrayList<String>()

        for (p in 1..604) {
            val refs = MushafMap.page(p)
            val ayat = refs.mapNotNull { r ->
                val s = q.getOrNull(r.surah - 1) ?: return@mapNotNull null
                val t = s.verses.getOrNull(r.ayah - 1) ?: return@mapNotNull null
                PageAyah(r.surah, r.ayah, t)
            }
            val lines = MushafFlow.layout(ayat, 1000f, measure)
            val rendered = lines
                .filter { it.text.trim() != BASMALA }
                .flatMap { it.text.split(" ") }
                .map { norm(it) }
                .filter { it.isNotEmpty() && it != AYAH_MARK.toString() }
                .filterNot { tok -> tok.all { it in '\u0660'..'\u0669' || it == AYAH_MARK } }
            val expected = ayat.flatMap { a -> a.text.trim().split(" ").map { norm(it) } }
                .filter { it.isNotEmpty() }

            if (rendered == expected) pagesOk++ else {
                val i = rendered.indices.firstOrNull { it >= expected.size || rendered[it] != expected[it] } ?: 0
                val r = rendered.getOrNull(i) ?: ""
                val e = expected.getOrNull(i) ?: ""
                bad.add("p$p@$i rs=${rendered.size} es=${expected.size} rcp=" + r.map { it.code }.joinToString(",") + " ecp=" + e.map { it.code }.joinToString(","))
            }
        }
        println("WORD_INTEGRITY pages_ok=$pagesOk bad=${bad.size}")
        bad.take(12).forEach { println("WORD_BAD $it") }
        assertEquals("pages with word mismatch: $bad", 604, pagesOk)
    }
}
