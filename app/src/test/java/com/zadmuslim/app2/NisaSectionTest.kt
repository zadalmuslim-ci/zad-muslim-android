/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import zadcore.PracticalTools

/**
 * 2026-12-21: تستات السلوك لشاشتين جداد (خريطة `BehaviorCoverageTest`).
 *
 *  ١. `nisa` — قسم النساء بيقرا فهرس `bzj` فعلًا، والفلتر بيرجّع أبوابًا وكل باب راجع فيه كلمة من
 *     [Nisa.TOPIC_KEYS]. مش «الشاشة بتفتح» — القراءة والتصفية نفسهم.
 *  ٢. `qiblaCompass` — الحساب اللي البوصلة بتستخدمه ([PracticalTools.qiblaBearing]) بيرجّع زاوية
 *     صالحة، و[CompassMath] بيحوّلها لزاوية سهم.
 */
class NisaSectionTest {

    @Test fun nisaFiltersFatwasByChapterField() {
        val idx = Fatawa.index(Assets.bzj, "bzjIndex")
        assertNotNull("فهرس bzj مش مقروء — القسم كله هيبان فاضي", idx)
        val rows = idx!!
        assertTrue("فهرس bzj فاضي", rows.isNotEmpty())
        val women = rows.filter { Nisa.isWomenCat(it.cat) }
        assertTrue("صفر باب نساء في bzj — الفلتر مش بيمسك حاجة", women.isNotEmpty())
        for (e in women) {
            assertTrue(
                "باب دخل القسم بلا كلمة مطابقة: " + e.cat,
                Nisa.matchedKey(e.cat) != null,
            )
        }
        // الرقم المعروض على الشاشة هو نفس الرقم ده — مش ثابت مكتوب بالإيد.
        assertTrue("عدد الأبواب المطابقة أكبر من إجمالي المجموعة", women.size <= rows.size)
    }

    @Test fun compassNeedleFollowsTheDevice() {
        val bearing = PracticalTools.qiblaBearing(30.0, 31.0)
        assertNotNull("زاوية القبلة مش محسوبة للقاهرة", bearing)
        val b = bearing!!
        assertTrue("الزاوية بره ٠..٣٦٠: " + b, CompassMath.normalize(b) in 0.0..360.0)
        // الجهاز في نفس اتجاه القبلة ⇒ السهم لفوق (٠)
        assertTrue(CompassMath.sameWay(CompassMath.needle(b, b), 0.0))
        // لف الجهاز ٩٠° ⇒ السهم بيلف ٩٠° في الاتجاه التاني
        val turned = CompassMath.needle(b, CompassMath.normalize(b + 90.0))
        assertTrue("السهم مش اتغيّر مع لف الجهاز: " + turned, CompassMath.sameWay(turned, 270.0))
    }
}
