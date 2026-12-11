/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * درجات الترمذي — قارئ بلا تعاقد على شكل الملف، ومعه الفلتر اللي بيمنع أي نص يتحوّل لحكم.
 *
 * اللي بيتقاس: أربعة أشكال بتتقرا · نص مش حكم بيترفض ويتعدّ · الرقم اللي مش في الملف بيرجّع null.
 */
class TirmidhiGradesTest {

    private fun js(payload: String) = "/* header */\nwindow.DB.tirmidhiGrades=" + payload + ";\n"

    @Test fun mapShapeIsRead() {
        TirmidhiGrades.forget()
        val m = TirmidhiGrades.parse(js("{\"1\":\"حسن صحيح\",\"2\":\"ضعيف\"}"))
        assertEquals(2, m.size)
        assertEquals("حسن صحيح", m[1])
        assertEquals(2, TirmidhiGrades.stats().accepted)
        assertEquals(0, TirmidhiGrades.stats().dropped)
    }

    @Test fun pairListShapeIsRead() {
        TirmidhiGrades.forget()
        val m = TirmidhiGrades.parse(js("[[1,\"حسن صحيح\"],[2,\"غريب\"]]"))
        assertEquals(2, m.size)
        assertEquals("غريب", m[2])
    }

    @Test fun objectListShapeIsRead() {
        TirmidhiGrades.forget()
        val m = TirmidhiGrades.parse(js("[{\"n\":1,\"grade\":\"حسن صحيح\"},{\"n\":7,\"grade\":\"ضعيف\"}]"))
        assertEquals(2, m.size)
        assertEquals("حسن صحيح", m[1])
        assertEquals("ضعيف", m[7])
    }

    @Test fun mapToObjectShapeIsRead() {
        TirmidhiGrades.forget()
        val m = TirmidhiGrades.parse(js("{\"5\":{\"حكم\":\"حسن\"}}"))
        assertEquals(1, m.size)
        assertEquals("حسن", m[5])
    }

    @Test fun textThatIsNotAGradeIsRejectedAndCounted() {
        TirmidhiGrades.forget()
        val m = TirmidhiGrades.parse(js("{\"1\":\"كلام عادي مش حكم\",\"2\":\"حسن\"}"))
        assertEquals(1, m.size)
        assertEquals(1, TirmidhiGrades.stats().dropped)
        assertEquals(1, TirmidhiGrades.stats().accepted)
    }

    @Test fun aFileWithNothingUsableSaysSo() {
        TirmidhiGrades.forget()
        val m = TirmidhiGrades.parse(js("{\"1\":\"x\",\"2\":\"y\"}"))
        assertEquals(0, m.size)
        assertEquals(0, TirmidhiGrades.stats().accepted)
        assertTrue(TirmidhiGrades.stats().note.contains("صفر مقبول"))
    }

    @Test fun unknownHadithNumberReturnsNull() {
        TirmidhiGrades.forget()
        TirmidhiGrades.adopt(TirmidhiGrades.parse(js("{\"1\":\"حسن صحيح\"}")))
        assertEquals("حسن صحيح", TirmidhiGrades.grade(1))
        assertNull(TirmidhiGrades.grade(9999))
        assertEquals(1, TirmidhiGrades.count())
    }
}

/**
 * قياس الدرجات على الملف المشحون الحقيقي (الباك). الأرقام اللي بتتطبع هي اللي تتقال:
 * شاف كام · قبل كام · رفض كام · وأول خمس أرقام عشان العين تشوف الشكل اللي اتقرا.
 */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [26, 28, 30, 33, 34])
class TirmidhiGradesCoverageTest {

    private fun withPacks(block: () -> Unit) {
        val f = CorpusPath.pack()
        org.junit.Assert.assertTrue("corpus pack missing: " + f.path, f.isFile)
        val r = zpk.ZpkReader.open(f)
        CorpusPath.manifest().takeIf { it.isFile }?.let {
            r.setManifest(zpk.ZpkReader.parseManifest(it.readText(Charsets.US_ASCII)))
        }
        BookPack.reader = r
        try {
            block()
        } finally {
            BookPack.reader = null
            r.close()
        }
    }

    @Test fun measuresTheShippedGradesFile() = withPacks {
        TirmidhiGrades.source = { p -> BookPack.volumeJs(p) }
        TirmidhiGrades.forget()
        val t0 = System.nanoTime()
        val m = TirmidhiGrades.load()
        val ms = (System.nanoTime() - t0) / 1_000_000
        val st = TirmidhiGrades.stats()
        println("GRADES_MEASURE file=" + TirmidhiGrades.FILE + " root=" + st.root + " seen=" + st.seen +
            " accepted=" + st.accepted + " dropped=" + st.dropped + " load_ms=" + ms)
        println("GRADES_MEASURE sample=" + m.entries.take(5).joinToString(" · ") { it.key.toString() + "=" + it.value })
        org.junit.Assert.assertTrue("the shipped grades file produced nothing: " + st.note, m.isNotEmpty())
    }
}
