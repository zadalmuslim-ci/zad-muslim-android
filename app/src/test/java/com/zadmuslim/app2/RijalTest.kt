/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * قاعدة الرواة على الملفات المشحونة نفسها (تقريب التهذيب، ٣ أجزاء).
 *
 * التست بيقرا الملفات من الشجرة بمحلّل JSON بتاع التطبيق وبيمشي على نفس مسار [Rijal] — بس من غير أندرويد،
 * فالأرقام دي بتتشغّل على الـCI مش على كلامي. الأرقام المقيسة (١٣ ديسمبر ٢٠٢٦): ٥٬٩٨٦ ترجمة،
 * مطابقة حرفية صفر، مطابقة بالاسم ١٨٧٬٦٥٩ موضعًا من ١٬٢١٨٬٠٧٠.
 */
class RijalTest {

    private val dir = File("src/main/assets/vol/data/dp")

    @Before fun useTheShippedFiles() {
        Rijal.reader = { path ->
            val f = File(dir, path.substringAfterLast('/'))
            if (f.exists()) f.readText() else null
        }
        Rijal.resetForTest()
    }

    @Test fun readsEveryNumberedEntryInTheShippedTaqrib() {
        assertEquals(5986, Rijal.entries())  // design: pinned-by-contract
        assertEquals(9, Rijal.filesShipped())  // design: pinned-by-contract
    }

    @Test fun aShortenedNameInTheChainResolvesToItsEntryByName() {
        val h = Rijal.lookup("عمرو بن يحيى بن عمارة بن أبي حسن")
        assertNotNull("الاسم مش مطابق ولا بالبادئة", h)
        assertEquals(Rijal.BY_NAME, h!!.by)
        assertEquals(5139, h.num)  // design: pinned-by-contract
        assertTrue("الترجمة غلط: " + h.name, h.name.startsWith("عمرو بن يحيى بن عمارة"))
    }

    @Test fun theRankComesFromTheTitleAndKeepsTheSourceException() {
        val h = Rijal.lookup("داود بن الحصين")
        assertNotNull(h)
        val phrase = h!!.phrase ?: ""
        assertTrue("الرتبة ما اتقرتش من العنوان: «$phrase»", phrase.isNotEmpty())
        assertTrue("الاستثناء ضاع من النص: «$phrase»", phrase.contains("إلا في عكرمة"))
    }

    @Test fun anAmbiguousNameIsRefusedNotGuessed() {
        // «عبد الرزاق» بيبدأ بيه ٣ تراجم: ٤٠٦٢ و٤٠٦٣ و٤٠٦٤. الاختيار بينهم تخمين، فالمخرج null.
        assertNull(Rijal.lookup("عبد الرزاق"))
        assertEquals("حال هذا الراوي غير متاح في المصادر المشحونة", Rijal.lineFor("عبد الرزاق"))
    }

    @Test fun aNarratorOutsideTheSourceSaysSoPlainly() {
        val name = "زيد بن عبد الرحمن بن زيد"
        assertNull(Rijal.lookup(name))
        assertEquals("حال هذا الراوي غير متاح في المصادر المشحونة", Rijal.lineFor(name))
    }

    @Test fun aNameMatchSaysItIsByNameOnTheScreen() {
        val line = Rijal.lineFor("عمرو بن يحيى بن عمارة بن أبي حسن")
        assertTrue("السطر مش بيقول إنها مطابقة بالاسم: $line", line.contains("مطابقة بالاسم"))
        assertTrue("السطر مش فيه نص المصدر: $line", line.contains("«"))
    }
}
