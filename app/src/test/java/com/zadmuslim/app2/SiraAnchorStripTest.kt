/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * ملفَّا السيرة المشحونان فيهما ٩٤ و١٧١ مرساة `ms01`…`ms172` جوّه المتن، وملف المصدر ما فيه ولا واحدة
 * ولا فيه قسم حواشٍ يشيروا له. من غير الشيل، المستخدم بيقرأ «أحداثms01سيرة» في كتاب تاريخ.
 */
class SiraAnchorStripTest {

    @Test fun anAnchorInsideASentenceBecomesASpace() {
        assertEquals("حتى ليبدو أن أحداث سيرة الهلالية",
            Oi.stripAnchors("حتى ليبدو أن أحداثms01سيرة الهلالية"))
    }

    @Test fun severalAnchorsInOneLineAllGo() {
        val out = Oi.stripAnchors("فصولms02الحلقة الأولى ثم ms12الحلقة الثانية")
        assertFalse("مرساة باقية: $out", Regex("ms\\d+").containsMatchIn(out))
    }

    @Test fun textWithoutAnchorsIsUntouched() {
        val t = "نص عادي بدون أي مرساة، فيه كلمة ms بلا أرقام."
        assertEquals(t, Oi.stripAnchors(t))
    }

    @Test fun doubleSpacesLeftBehindAreCollapsed() {
        assertEquals("أ ب", Oi.stripAnchors("أ  ms07  ب"))
    }
}
