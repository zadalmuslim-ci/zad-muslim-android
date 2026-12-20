/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * عدّاد الشاشات المقيس — من السجل نفسه، مش من `grep` على الملفات.
 *
 * السبب: `GenScreens.genDefs` و`UserData` **بيولّدوا** شاشات من قوايم وقت التشغيل،
 * ومفلترة بـ`SnapReader.hasText(id)`. فأي عدّ ثابت على الملفات بيطلع رقم مختلف كل مرة
 * (١٠٦ · ١١٤ · ٨٤ في نفس الليلة على نفس الملف). الرقم الصح هو اللي السجل بيبنيه فعلاً.
 *
 * التست بيطبع سطرين يُقرأوا من اللوج/الـXML:
 *   REGISTRY_TOTAL=<عدد الشاشات المسجّلة>
 *   REGISTRY_DUPLICATE_IDS=<الـid اللي اتسجل أكتر من مرة، مفصول بفاصلة>
 *
 * ومش بوابة على التكرار دلوقتي: التكرار بيتقاس ويتطبع، والبوابة تتضاف لما يتصلّح.
 */
class RegistryCensusTest {

    @Test fun registryCountIsMeasured() {
        val all = Registry.all()
        val ids = all.map { it.id }
        val dup = ids.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.sorted()
        println("REGISTRY_TOTAL=${all.size}")
        println("REGISTRY_UNIQUE_IDS=${ids.toSet().size}")
        println("REGISTRY_DUPLICATE_IDS=${dup.joinToString(",")}")
        assertTrue("السجل فاضي — العدّاد أعمى", all.isNotEmpty())
        assertTrue("مفيش ولا id في القايمة", ids.isNotEmpty())
    }
}
