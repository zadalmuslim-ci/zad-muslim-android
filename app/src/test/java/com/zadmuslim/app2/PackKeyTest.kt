/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * حالة مفاتيح الحِزم: كل حزمة مختومة لها مفتاح، وكل مفتاح لحزمة مختومة.
 * الحالات الخمس منقولة حرفيًا من النسخة القديمة اللي كانت `main()` (كانت بتطبع PASS/FAIL ومش بتشتغل في CI).
 * `packKeyOk` نفسه من `Guard.kt` — التست بينادي الدالة المشحونة مش نسخة منها.
 */
class PackKeyTest {

    private val open = setOf("zadlib_apk", "zadlib_vol2", "gap252", "oi_new6")
    private val sealed = setOf("zadlib_apk", "zadlib_vol2", "gap252")
    private val keys = setOf("zadlib_apk", "zadlib_vol2", "gap252")

    /** الشكل المشحون: تلات حزم مختومة، تلات مفاتيح، وأربع حزم مفتوحة (oi_new6 بلا مفتاح). */
    @Test fun shippedStateOk() = assertEquals(true, packKeyOk(sealed, open, keys))

    /** حزمة مختومة بلا مفتاح = فشل. */
    @Test fun seedSealedWithoutKey() = assertEquals(false, packKeyOk(sealed + "seed_pack", open + "seed_pack", keys))

    /** مفتاح بلا حزمة = فشل. */
    @Test fun seedKeyWithoutPack() = assertEquals(false, packKeyOk(sealed, open, keys + "seed_orphan"))

    /** مفتاح لحزمة مفتوحة غير مختومة = فشل. */
    @Test fun seedKeyForPlainPack() = assertEquals(false, packKeyOk(sealed, open, keys + "oi_new6"))

    /** حتى لو oi_new6 بقى مختوم: مفتاحه يبقى سليم — الشرط مش مربوط بالشكل الحالي. */
    @Test fun futureV3WithKeyOk() = assertEquals(true, packKeyOk(sealed + "oi_new6", open, keys + "oi_new6"))
}
