/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * طبقة تهذيب التهذيب: الاسم اللي مش في فهرس الرتب بيتحل لو هو جزء متصل من **ترجمة واحدة**،
 * و**بلا حال**: الترجمة بترقمها وبتقول مصدرها، والحال بيفضل «مش في المصدر».
 */
class RijalTahdhibTest {

    private val dpDir = File("src/main/assets/vol/data/dp")

    @Before
    fun setUp() {
        Rijal.reader = { path ->
            val f = File(dpDir, path.substringAfterLast('/'))
            if (f.isFile) f.readText() else null
        }
        Rijal.resetForTest()
    }

    @After
    fun tearDown() {
        Rijal.reader = { null }
        Rijal.resetForTest()
    }

    /** ترجمة تهذيب التهذيب بتتحل بالاسم، وبترجّع ترجمة **بلا حال** — صفر اختراع. */
    @Test
    fun resolvesByNameFromTahdhibWithoutRank() {
        val h = Rijal.lookup("أحمد بن إبراهيم التيمي")
        assertNotNull("الاسم في تهذيب التهذيب", h)
        assertEquals(Rijal.BY_TAHDHIB, h!!.by)
        assertNull("الحال مش في المصدر", h.phrase)
        assertTrue("المصدر لازم يكون ملف تهذيب", h.source.startsWith("rijal_tahdhib_"))
        assertTrue("رقم الترجمة من المصدر", h.num > 0)
    }

    /** الاسم اللي في أكتر من ترجمة ما بيتحلش: مفيش ترجيح. */
    @Test
    fun ambiguousNameStaysUnresolved() {
        assertNull(Rijal.lookup("محمد بن عبد الله"))
    }

    /** اسم مش في أي مصدر بيفضل null — مفيش تخمين. */
    @Test
    fun absentNameStaysUnresolved() {
        assertNull(Rijal.lookup("زيد بن قرة"))
    }

    /** فهرس الرتب ما اتغيرش: الطبقة الجديدة بتحل أسماء، مش بتحوّل الفهرس لكتاب تاني. */
    @Test
    fun rankIndexSizeUnchanged() {
        assertEquals(5986, Rijal.entries())
    }

    /** السطر اللي بيتعرض: الترجمة ورقمها، والحال «مش في المصدر» — مش «غير متاح» ولا حال مخترع. */
    @Test
    fun lineForTahdhibSaysTranslationAndNoRank() {
        val line = Rijal.lineFor("أحمد بن إبراهيم التيمي")
        assertTrue(line, line.contains("الترجمة في rijal_tahdhib_"))
        assertTrue(line, line.contains("الحال مش في المصدر"))
        assertFalse(line, line.contains("«"))
    }
}
