/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * عقد «مفيش مفتاح خام في شاشة» (٢٠٢٦-١٢-١٢): الأبواب بتتعرض باسم الكتاب من كتالوج المكتبة،
 * والأحاديث باسم الكتاب من كتالوج كتب الحديث. مفتاح مش موجود في الكتالوج ⇒ «—»، مش المفتاح.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class TopicScreenBookNameTest {

    private fun asset(name: String): String =
        AssetIo.open(RuntimeEnvironment.getApplication(), name).bufferedReader().use { it.readText() }

    /** شكل المفتاح الخام: حروف لاتينية صغيرة + أرقام (`z144` · `fb1663` · `dalil1406`). */
    private val keyShape = Regex("^[a-z]+\\d+$")

    private var lib: OiLib? = null

    @Before
    fun up() {
        val app = RuntimeEnvironment.getApplication()
        KeyHolder.init(app)
        CryptoStore.init(app)
        assertTrue(TopicIndex.loadFrom(asset(TopicIndex.ASSET)))
        lib = Oi.load(asset("oi_books.json"))
        assertNotNull("فهرس المكتبة", lib)
    }

    /** كل باب في الفهرس ⇒ اسمه من الكتالوج، ومش شكله شكل مفتاح. */
    @Test
    fun everyAbwabBookHasANameNotAKey() {
        var named = 0
        var missing = 0
        for (q in listOf("الصبر", "الشرك", "التوبة", "الصلاة", "النكاح")) {
            for (h in TopicIndex.search(q).abwab) {
                val label = TopicIndex.bookName(h.book, lib)
                assertFalse("مفتاح خام في الشاشة: «$label» (من ${h.book})", keyShape.matches(label))
                if (label == "—") missing++ else named++
            }
        }
        assertTrue("مفيش ولا باب اتقاس", named + missing > 0)
        assertTrue("ولا باب طلع باسم — الكتالوج مش موصول", named > 0)
    }

    /** كاناري: مفتاح مش في المكتبة ⇒ «—». لو الدالة رجّعت المفتاح زي ما هو، بتحمر. */
    @Test
    fun canaryUnknownKeyIsADashNotTheKey() {
        assertEquals("—", TopicIndex.bookName("zzz9", lib))
        assertEquals("—", TopicIndex.bookName("z144", null))
        // ومفتاح حقيقي لازم يترجم لاسم حقيقي، مش لشرطة.
        assertTrue("z144 مش في الكتالوج", lib!!.book("z144") != null)
        assertTrue("z144 لازم يطلع باسم", TopicIndex.bookName("z144", lib) != "—")
    }

    /** كتب الحديث: كل مفتاح في الفهرس موجود في كتالوج كتب الحديث، وإلا الشاشة بتطبع «—». */
    @Test
    fun everyHadithBookHasALabelInTheCatalog() {
        val ids = TakhrijIndex.READABLE.map { it.id }.toSet()
        var checked = 0
        for (q in listOf("الصبر", "الصلاة", "التوبة")) {
            for (h in TopicIndex.search(q).ahadith) {
                assertTrue("كتاب حديث مش في الكتالوج: «${h.book}»", ids.contains(h.book))
                checked++
            }
        }
        assertTrue("مفيش ولا حديث اتقاس", checked > 0)
    }
}
