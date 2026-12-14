/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * اسم الكتاب في قائمة القارئات = الاسم اللي جوه الملف المشحون، حرف بحرف.
 *
 * السبب: قايمة القارئات بتكتب الأسماء بإيد، والملفات المشحونة فيها `name` بتاعها. الاسمين اتفصلوا
 * مرة واحدة على الأقل (`had_darimi.js` بيسمّي نفسه «مسند الدارمي» والقائمة كانت بتقول «سنن الدارمي»)،
 * والفرق ده بان في شاشة الراوي كأنه كتاب تاني. التست بيلف على **كل** القايمة اللي الشاشة بتعرضها
 * ([TakhrijIndex.READABLE] = ٢٧ كتابًا)، فأي انحراف جديد بيحمر.
 */
class BookLabelsMatchShippedNamesTest {

    @Test fun everyReaderLabelIsTheNameInsideTheShippedFile() {
        val dir = File("src/main/assets/data")
        var checked = 0
        for (b in TakhrijIndex.READABLE) {
            val f = File(dir, b.file.substringAfterLast('/'))
            assertTrue("missing shipped file: " + f.path, f.isFile)
            val s = f.readText()
            val head = "window." + b.varName + "="
            val k = s.indexOf(head)
            val from = if (k >= 0) k + head.length else s.indexOf('{')
            val o = zadcore.Json(s.substring(from)).parsePrefix() as? Map<*, *>
            assertEquals("label != name in " + b.file, o?.get("name"), b.label)
            checked++
        }
        assertEquals("books checked", TakhrijIndex.READABLE.size, checked)
    }
}
