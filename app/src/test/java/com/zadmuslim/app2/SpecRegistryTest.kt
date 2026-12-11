package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * بوابة المخطط: كل شاشة موصوفة لازم تكون كاملة (id · عنوان · probe · تغطية · كتل)، ومتسجّلة في
 * [Registry] مرة واحدة بالظبط. الشاشة اللي توصيفها ناقص أو اتسجّلت مرتين بتفشل هنا قبل ما توصل
 * للجهاز، وده اللي بيمنع الشاشات المولّدة من التكرار مع الموصوفة.
 */
class SpecRegistryTest {

    @Test
    fun everySpecIsComplete() {
        val specs = SpecRegistry.specs()
        assertEquals("عدد الشاشات الموصوفة", 10, specs.size)
        val ids = specs.map { it.id }
        assertEquals("مفيش معرّف مكرر", ids.size, ids.toSet().size)
        for (s in specs) {
            assertTrue("معرّف فاضي", s.id.isNotBlank())
            assertTrue("عنوان فاضي: " + s.id, s.title.isNotBlank())
            assertTrue("تغطية فاضية: " + s.id, s.coverage.isNotBlank())
            assertTrue("مفيش كتل: " + s.id, s.blocks.isNotEmpty())
            assertTrue("probe فاضي: " + s.id, s.probe().isNotBlank())
        }
    }

    @Test
    fun everySpecIsRegisteredOnceWithItsOwnDescription() {
        val all = Registry.all().map { it.id }
        for (s in SpecRegistry.specs()) {
            assertEquals("الشاشة متسجّلة " + s.id, 1, all.count { it == s.id })
            val def = SpecRegistry.of(s.id)
            assertEquals("المعرّف من الوصف", s.id, def.id)
            assertEquals("العنوان من الوصف", s.title, def.title)
            assertEquals("نص الفتح من الوصف", s.probe(), def.probe())
        }
    }

    @Test
    fun everySpecKeepsItsSearchKeyAndTitle() {
        for (s in SpecRegistry.specs()) {
            val src = s.search ?: continue
            assertTrue("مفتاح بحث فاضي: " + s.id, src.key.isNotBlank())
            assertTrue("عنوان بحث فاضي: " + s.id, src.label.isNotBlank())
        }
    }
}
