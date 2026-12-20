/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * قارئ الغريب — اختبار JVM نقي على نص مزروع. مفيش أندرويد ولا باك، **ولا بايت واحد من الحاوية**.
 *
 * اللي بيتقاس:
 *  ١. أربعة أشكال ملفات مختلفة كلها بتتقرا (قاموس مفتاح→نص · قائمة أزواج · قائمة كائنات · مفتاح→كائن).
 *  ٢. الشكل الغلط بيرجّع **صفر مقبول** بأرقامه (شاف كام · قبل كام · رفض كام) — مش معاني مخترعة.
 *  ٣. المطابقة: الكلمة نفسها، وبعد شيل «ال» و«و» و«بال»، وبزيادة «ال» للكلمة المجرّدة. واللي مش موجود null.
 *  ٤. **مفيش قراءة من المصدر الحقيقي**: كل تست بيقفل `source` على null في @Before، و`stats()` مابتناديش
 *     load(). ده اللي بيمنع التعليق اللي حصل: قراءة باك ١٩ ميجا من جوه تست وحدة.
 *
 * كل تست ليه سقف ١٠ ثواني: تست بيعلّق أسوأ من تست بيفشل، فالسقف بيحوّل أي تعليق مستقبلي لفشل بسطر.
 */
class GharibTest {

    private fun js(payload: String) = "/* header */\nwindow.DB.gharib6=" + payload + ";\n"

    private val two = "{\"الصبر\":\"حبس النفس عن الجزع\",\"الفلق\":\"الصبح إذا انفلق عنه الليل\"}"

    /** عزل كامل: مفيش مصدر حقيقي، ومفيش حالة من تست سابق. */
    @Before fun isolate() {
        Gharib.source = { null }
        Gharib.forget()
    }

    @Test(timeout = 10_000) fun mapShapeIsReadAsHeadToMeaning() {
        Gharib.forget()
        val e = Gharib.parse(js(two))
        assertEquals(2, e.size)
        assertEquals("الصبر", e[0].head)
        assertEquals("حبس النفس عن الجزع", e[0].body)
        assertEquals(2, Gharib.stats().accepted)
        assertEquals(0, Gharib.stats().dropped)
    }

    @Test(timeout = 10_000) fun pairListShapeIsRead() {
        Gharib.forget()
        val e = Gharib.parse(js("[[\"الصبر\",\"حبس النفس عن الجزع\"],[\"الفلق\",\"الصبح إذا انفلق عنه الليل\"]]"))
        assertEquals(2, e.size)
        assertEquals("الفلق", e[1].head)
    }

    @Test(timeout = 10_000) fun objectListShapeIsRead() {
        Gharib.forget()
        val e = Gharib.parse(js("[{\"w\":\"الصبر\",\"m\":\"حبس النفس عن الجزع\"},{\"word\":\"الفلق\",\"meaning\":\"الصبح إذا انفلق عنه الليل\"}]"))
        assertEquals(2, e.size)
        assertEquals("الصبر", e[0].head)
        assertEquals("الصبح إذا انفلق عنه الليل", e[1].body)
    }

    @Test(timeout = 10_000) fun mapToObjectShapeIsRead() {
        Gharib.forget()
        val e = Gharib.parse(js("{\"الصبر\":{\"معنى\":\"حبس النفس عن الجزع\"}}"))
        assertEquals(1, e.size)
        assertEquals("الصبر", e[0].head)
    }

    @Test(timeout = 10_000) fun garbageShapeAcceptsNothingAndSaysSo() {
        Gharib.forget()
        val e = Gharib.parse(js("{\"1\":\"2\",\"xx\":\"yy\",\"\":\"\"}"))
        assertEquals(0, e.size)
        val st = Gharib.stats()
        assertFalse(st.ok)
        assertTrue("dropped must be counted: " + st.dropped, st.dropped > 0)
        assertTrue(st.note.contains("صفر مقبول"))
    }

    @Test(timeout = 10_000) fun fileWithNoJsonAcceptsNothing() {
        Gharib.forget()
        val e = Gharib.parse("/* no data here */\nvar x = 1;\n")
        assertEquals(0, e.size)
        assertFalse(Gharib.stats().ok)
    }

    @Test(timeout = 10_000) fun meaningIsExactAndStripsOneOrTwoPrefixes() {
        Gharib.forget()
        Gharib.adopt(Gharib.parse(js(two)))
        assertNotNull("exact", Gharib.meaning("الصبر"))
        assertNotNull("with alef-lam stripped", Gharib.meaning("صبر"))
        assertNotNull("with waw", Gharib.meaning("والصبر"))
        assertNotNull("with ba + alef-lam", Gharib.meaning("بالصبر"))
        assertNotNull("with tashkeel", Gharib.meaning("الصَّبْر"))
        assertEquals("حبس النفس عن الجزع", Gharib.meaning("صبر")?.body)
    }

    @Test(timeout = 10_000) fun unknownWordReturnsNullAndSaysItOnScreen() {
        Gharib.forget()
        Gharib.adopt(Gharib.parse(js(two)))
        assertNull(Gharib.meaning("زززززز"))
        assertEquals(Gharib.NOT_FOUND, Gharib.lineFor("زززززز"))
    }

    @Test(timeout = 10_000) fun normUnifiesTheWritingForms() {
        assertEquals(Gharib.norm("الصَّبْر"), "الصبر")
        assertEquals(Gharib.norm("إبراهيم"), Gharib.norm("ابراهيم"))
        assertEquals(Gharib.norm("رحمة"), Gharib.norm("رحمه"))
        assertEquals(Gharib.norm("موسى"), Gharib.norm("موسي"))
    }

    @Test(timeout = 10_000) fun searchFindsByHeadAndByMeaning() {
        Gharib.forget()
        Gharib.adopt(Gharib.parse(js(two)))
        assertEquals(1, Gharib.search("الصبر").size)
        assertEquals(1, Gharib.search("انفلق").size)
        assertEquals(0, Gharib.search("زززززز").size)
    }

    @Test(timeout = 10_000) fun keysForNeverInventsAKey() {
        val keys = Gharib.keysFor("وبالصبر")
        assertTrue("the word itself comes first: " + keys, keys.first() == "وبالصبر")
        assertTrue("must include the stripped forms: " + keys, keys.contains("الصبر") || keys.contains("صبر"))
        assertTrue("the key count is bounded: " + keys.size, keys.size <= 30)
    }

    /** القراءة بلا مصدر بتقول السبب بأرقامها في أقل من ثانية، ومابتلمسش أي حاوية. */
    @Test(timeout = 2_000) fun loadWithoutASourceSaysWhyAndTouchesNoPack() {
        Gharib.forget()
        val e = Gharib.load()
        assertEquals(0, e.size)
        assertFalse(Gharib.stats().ok)
        assertTrue("the note must name the file: " + Gharib.stats().note, Gharib.stats().note.contains(Gharib.FILE))
    }

    /** لو المصدر رجّع حاوية كاملة بدل المجلد، القارئ بيرفضها بالرقم بدل ما يفهرسها. */
    @Test(timeout = 2_000) fun anOversizedSourceIsRefusedByItsSize() {
        Gharib.forget()
        Gharib.source = { "{" + "x".repeat(Gharib.MAX_BYTES) + "}" }
        val e = Gharib.load()
        assertEquals(0, e.size)
        assertTrue("must say the cap: " + Gharib.stats().note, Gharib.stats().note.contains("السقف"))
    }
}
