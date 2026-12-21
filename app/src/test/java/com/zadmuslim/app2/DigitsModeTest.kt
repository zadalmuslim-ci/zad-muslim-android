/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 2026-12-21: شاشة «الأرقام» (`digits`) كانت **الشاشة الوحيدة** في الشجرة بلا تست سلوك —
 * مقيس على `fc928806` قبل أي شغل جديد: `G46` و`G79` بيقولوا `زيادة=['digits']`.
 * الإصلاح تست بيقيس السلوك نفسه، **مش** توسيع `BASE_UNCOVERED` (السقف بينزل مش بيزيد).
 *
 * اللي بيتقاس: تغيير الوضع بيغيّر اللي بيتعرض فعلًا، وقاعدة `auto` (فوق ٢٤sp لاتيني، وعندها وتحت عربي).
 * `Digits.set` بيحفظ في المخزن المشفّر بـ`runCatching`، فالوضع بيتغيّر حتى لو الحفظ مش متاح على الـJVM.
 */
class DigitsModeTest {

    @Test fun digitsScreenShowsTheChosenMode() {
        val before = Digits.mode
        try {
            Digits.set(Digits.AR)
            assertEquals("الوضع عربي والرقم طلع لاتيني", "١٢٣", Digits.num(123))
            assertEquals("الوضع عربي والنص المخلوط ما اتحوّلش", "سنة ٢٠٢٦", Digits.num("سنة 2026"))

            Digits.set(Digits.LAT)
            assertEquals("الوضع لاتيني والرقم طلع عربي", "123", Digits.num(123))
            assertEquals("الوضع لاتيني وما رجّعش العربي لاتيني", "2026", Digits.num("٢٠٢٦"))

            Digits.set(Digits.AUTO)
            // auto: فوق ٢٤sp لاتيني، وعندها وتحت عربي — الحد نفسه (٢٤) عربي.
            assertEquals("auto فوق الحد لازم لاتيني", "123", Digits.num(123, Digits.LATIN_ABOVE_SP + 1f))
            assertEquals("auto عند الحد لازم عربي", "١٢٣", Digits.num(123, Digits.LATIN_ABOVE_SP))
            assertEquals("auto تحت الحد لازم عربي", "١٢٣", Digits.num(123, 14f))
        } finally {
            Digits.set(before)
        }
    }
}
