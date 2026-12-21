/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-21 (طلب محمد: «بوصلة حية + تصحيح الشمال + تست»).
 *
 * الحساب كله دوال نقية في [CompassMath] فبيتختبر على الـJVM من غير حساس ولا جهاز:
 *  ١. التطبيع بيرجّع دايمًا في ٠..٣٦٠ (زاوية سالبة، وأكبر من دورة، وأقل من صفر بدورة).
 *  ٢. السهم = القبلة ناقص اتجاه الموبايل — الحالة اللي بتفرق: الجهاز بيلف ٣٠° والقبلة ١٠٠° ⇒ السهم ٧٠°.
 *  ٣. «السهم لفوق» بسماحية ٥°، وبتشتغل على الحد بين ٣٥٩ و٠.
 *  ٤. مدخلات غير صالحة (NaN) ما بتطلعش «مطابق» — الخطأ ما بيتحوّلش لنجاح.
 */
class CompassMathTest {

    @Test fun normalizeWrapsIntoOneTurn() {
        assertEquals(0.0, CompassMath.normalize(0.0), 0.0001)
        assertEquals(90.0, CompassMath.normalize(450.0), 0.0001)
        assertEquals(270.0, CompassMath.normalize(-90.0), 0.0001)
        assertEquals(350.0, CompassMath.normalize(-370.0), 0.0001)
        assertEquals(359.0, CompassMath.normalize(359.0), 0.0001)
    }

    @Test fun needleIsBearingMinusDeviceAzimuth() {
        assertEquals(70.0, CompassMath.needle(100.0, 30.0), 0.0001)
        // الجهاز على ٣٥٠ والقبلة ١٠ ⇒ السهم ٢٠ (مش ٣٤٠- سالبة)
        assertEquals(20.0, CompassMath.needle(10.0, 350.0), 0.0001)
        assertEquals(0.0, CompassMath.needle(123.0, 123.0), 0.0001)
    }

    @Test fun sameWayWithinTolerance() {
        assertTrue(CompassMath.sameWay(10.0, 14.0))
        assertFalse(CompassMath.sameWay(10.0, 16.0))
        // الحد بين ٣٦٠ و٠: ٣٥٨ مقابل ٢ درجات = فرق ٤
        assertTrue(CompassMath.sameWay(358.0, 2.0))
        assertFalse(CompassMath.sameWay(350.0, 20.0))
    }

    @Test fun unreadableInputIsNeverAMatch() {
        assertFalse(CompassMath.sameWay(Double.NaN, 10.0))
        assertTrue(CompassMath.normalize(Double.NaN).isNaN())
    }
}
