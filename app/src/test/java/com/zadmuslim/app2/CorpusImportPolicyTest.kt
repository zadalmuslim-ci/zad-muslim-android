/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-21 (قرار main): البانر وشاشة الاستيراد كانوا بيقروا حاجتين مختلفين عن نفس السؤال، فالبانر
 * بيقول «استورد حزمة المحتوى» والكتب كلها جوّه التطبيق (١٠٢٨ جزء في `assets/vol/data/oi_lz`).
 * التست ده بيثبّت الحقيقة الواحدة: الملفات في الشجرة ⇒ مش محتاج استيراد ⇒ لا شاشة ولا بانر.
 */
class CorpusImportPolicyTest {

    @Test
    fun treeContentMeansNoImportNeeded() {
        // ١٠٢٨ جزء في الشجرة، الحزمة مش جاهزة ⇒ مش محتاج استيراد
        assertFalse(CorpusImportPolicy.importNeeded(corpusReady = false, volumesInTree = 1028))
    }

    @Test
    fun noTreeNoPackMeansImportNeeded() {
        // كاناري: شيل الملفات ⇒ محتاج استيراد
        assertTrue(CorpusImportPolicy.importNeeded(corpusReady = false, volumesInTree = 0))
    }

    @Test
    fun readyPackMeansNoImportNeeded() {
        assertFalse(CorpusImportPolicy.importNeeded(corpusReady = true, volumesInTree = 0))
    }
}
