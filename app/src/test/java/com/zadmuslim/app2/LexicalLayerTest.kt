/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import com.zad.search.LexicalSearch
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
 * الطبقة اللفظية: الفهرس بيتبني **مرة واحدة**، والقاموس المشحون هو اللي بيوسّع العامية،
 * ولو مفيش قاموس الطبقة تتعطّل بهدوء والبحث القديم يفضل شغال.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LexicalLayerTest {

    @Before fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
        LexicalLayer.resetForTest()
    }

    @Test fun theIndexIsBuiltOnceAndServesQueries() {
        val first = LexicalLayer.ensure(RuntimeEnvironment.getApplication())
        assertTrue("الفهرس ما اتبناش: " + LexicalLayer.faultReason(), first)
        val count = LexicalLayer.buildCount
        assertEquals("البناء حصل أكتر من مرة", 1, count)
        // كل نداء تاني ما بيبنيش تاني — ده اللي بيمنع قراءة القاموس مع كل ضغطة.
        repeat(5) { LexicalLayer.ensure(RuntimeEnvironment.getApplication()) }
        assertEquals("الفهرس اتبنى تاني مع كل نداء", 1, LexicalLayer.buildCount)
        assertTrue("مفيش عناوين اتفهرست", LexicalLayer.titlesCount > 100)
    }

    @Test fun colloquialWordsReachTheTitleThroughTheShippedLexicon() {
        assertTrue(LexicalLayer.ensure(RuntimeEnvironment.getApplication()))
        // «ازاي» في القاموس المشحون → «كيف». العنوان لازم يتلاقى بكلمة فصحى.
        val hits = LexicalLayer.search("ازاي اصلي", 8)
        assertTrue("البحث اللفظي ما رجّعش حاجة للعامية", hits.isNotEmpty())
        assertTrue("النتايج مش مرتّبة تنازليًا", hits.zipWithNext().all { (a, b) -> a.score >= b.score })
    }

    @Test fun titlesComeFromTheTreeNotFromAHandList() {
        val screens = listOf("s1" to "المصحف", "s2" to "المواريث")
        val t = LexicalLayer.titles(null, screens)
        assertEquals("العناوين من غير المكتبة", 2, t.size)
        assertEquals("المصحف", t[0].text)
        assertEquals("s1", t[0].book)
    }

    /** ١) قاموس ناقص/غير مقروء ⇒ الطبقة ترجع صفر بسبب مسمّى، والشاشة ما بتوقعش. */
    @Test fun aMissingLexiconTurnsTheLayerOffInsteadOfCrashing() {
        LexicalLayer.resetForTest()
        val ok = LexicalLayer.ensure(null)
        assertFalse("الطبقة اشتغلت بلا قاموس", ok)
        assertNotNull("مفيش سبب مسمّى للتعطّل", LexicalLayer.faultReason())
        assertTrue("رجّعت نتايج بلا فهرس", LexicalLayer.search("ازاي اصلي", 8).isEmpty())
        assertEquals("الفهرس اتبني بلا قاموس", 0, LexicalLayer.buildCount)
    }

    /** ٢) استعلام فاضي أو رموز بس ⇒ صفر نتايج، فسطر «بحث لفظي» ما بيظهرش (بيترسم على نتايج فقط). */
    @Test fun emptyAndSymbolOnlyQueriesReturnNothing() {
        assertTrue(LexicalLayer.ensure(RuntimeEnvironment.getApplication()))
        assertTrue(LexicalLayer.search("", 8).isEmpty())
        assertTrue(LexicalLayer.search("   ", 8).isEmpty())
        assertTrue(LexicalLayer.search("؟؟؟", 8).isEmpty())
        assertTrue(LexicalLayer.search("...", 8).isEmpty())
    }

    /** ٣) استعلام ٥٠٠ حرف ⇒ مفيش تعليق: بيتقصّر عند السقف ويرجّع في زمن محدود. */
    @Test fun aFiveHundredCharacterQueryDoesNotHang() {
        assertTrue(LexicalLayer.ensure(RuntimeEnvironment.getApplication()))
        val long = ("ازاي اصلي الوتر في الليل ".repeat(20)).take(500)
        assertEquals(500, long.length)
        val t0 = System.nanoTime()
        val hits = LexicalLayer.search(long, 8)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("الاستعلام الطويل علّق: " + ms + " مللي", ms < 2000)
        assertTrue("عدد النتايج فوق السقف", hits.size <= 8)
        assertTrue(LexicalLayer.MAX_QUERY <= 300)
    }

    @Test fun anEmptyQueryDoesNotThrow() {
        assertTrue(LexicalLayer.ensure(RuntimeEnvironment.getApplication()))
        assertTrue(LexicalLayer.search("", 5).isEmpty())
        assertTrue(LexicalSearch.norm("  ") == "")
    }
}
