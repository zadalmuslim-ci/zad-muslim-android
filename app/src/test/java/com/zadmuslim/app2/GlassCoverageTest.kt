/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * عدّاد تغطية الزجاج المقيس — من السجل نفسه، مش من `grep` على الملفات.
 *
 * `ZadScreenHost` بيلبس كل شاشة مسجّلة لوح زجاج واحد ([ZadGlassPage]) إلا شاشات النص الشرعي
 * (`ZAD_READER_IDS`، قاعدة G33: النص الشرعي على أرضية مصمتة). فالرقم الصح هو اللي السجل بيبنيه
 * فعلاً، والعداد بيطبع:
 *
 *   GLASS_SCREENS=<شاشات بتاخد الزجاج> / GLASS_TOTAL=<إجمالي الشاشات المسجّلة>
 *   SOLID_SCREENS=<قراءات مصمتة بالتصميم> · SOLID_IDS=<أسماؤها>
 */
class GlassCoverageTest {

    @Test fun glassCoverageIsMeasuredFromTheRegistry() {
        val ids = Registry.all().map { it.id }.toSet()
        val solid = ids.filterNot { glassFor(it) }.sorted()
        val glass = ids.filter { glassFor(it) }
        println("GLASS_TOTAL=" + ids.size)
        println("GLASS_SCREENS=" + glass.size)
        println("SOLID_SCREENS=" + solid.size)
        println("SOLID_IDS=" + solid.joinToString(","))
        assertTrue("السجل فاضي — العدّاد أعمى", ids.isNotEmpty())
        assertTrue("مفيش ولا شاشة زجاج", glass.isNotEmpty())
        assertTrue("القراءات لازم يفضلوا مصمتين (G33)", solid.isNotEmpty())
    }
}
