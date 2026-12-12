/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * سطر «متابعة القراءة» في الرئيسية الزخرفية — النص اللي المستخدم بيقراه.
 *
 * القاعدة (قرار المالك ٢٠٢٦-١٢-١٢): `lastAyah = 0` معناها السورة اتفتحت ومحدش قرا، فالسطر يقول اسم
 * السورة بس. **«آية ٠» ممنوعة** — رقم مش موجود بيتعرض = كدب.
 */
class OrnateResumeLabelTest {

    @Test fun ayahZeroShowsTheSurahNameOnly() {
        val line = ornateResumeLabel("البقرة", 0)
        assertTrue("السطر لازم فيه اسم السورة: $line", line.contains("البقرة"))
        assertFalse("مفيش «آية ٠» على الشاشة: $line", line.contains("آية"))
    }

    @Test fun positiveAyahShowsTheNumber() {
        val line = ornateResumeLabel("البقرة", 12)
        assertTrue("السطر لازم يقول آية: $line", line.contains("آية"))
        // الأرقام بتتعرض هندية (٠١٢…) زي باقي التطبيق.
        assertTrue("الرقم لازم يكون بالأرقام العربية: $line", line.contains("١٢"))
    }

    @Test fun negativeAyahIsTreatedAsNoPosition() {
        val line = ornateResumeLabel("يس", -3)
        assertFalse("رقم سالب مش موضع — مايتعرضش: $line", line.contains("آية"))
    }

    @Test fun theLabelAlwaysCarriesTheSurahName() {
        for (name in listOf("الفاتحة", "الكهف", "الناس")) {
            assertTrue(name, ornateResumeLabel(name, 0).contains(name))
            assertTrue(name, ornateResumeLabel(name, 7).contains(name))
        }
    }
}
