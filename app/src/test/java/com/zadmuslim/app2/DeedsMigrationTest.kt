/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import com.zadmuslim.app2.deeds.DeedCodec
import com.zadmuslim.app2.deeds.DeedsMigration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * قرار ترحيل سجل الأعمال من SharedPreferences النصية للخزنة المشفّرة — منطق نقي، بلا أندرويد.
 * القاعدة: مفيش نص بيتشال قبل ما نسخة سليمة تبقى في مكانها الجديد (V94، 2026-12-11).
 */
class DeedsMigrationTest {
    private val good = "v1;19723=15,19724=1"

    @Test fun noLegacyNoWrite() = assertEquals(DeedsMigration.Plan(null, false), DeedsMigration.plan(null, null))

    @Test fun legacyMovesToEncrypted() = assertEquals(DeedsMigration.Plan(good, false), DeedsMigration.plan(null, good))

    @Test fun encryptedWinsAndLegacyIsCleared() =
        assertEquals(DeedsMigration.Plan(null, true), DeedsMigration.plan(good, good))

    @Test fun corruptLegacyIsNeverDestroyed() =
        assertEquals(DeedsMigration.Plan(null, false), DeedsMigration.plan(null, "garbage"))

    @Test fun corruptEncryptedRetriesFromLegacy() =
        assertEquals(DeedsMigration.Plan(good, false), DeedsMigration.plan("zzz", good))

    /** كاناري: نفس القرار بيتغير لو الشرط اتقلب — يثبت إن التست مش بيمرّ بالصدفة. */
    @Test fun canaryPlanIsNotAlwaysEmpty() {
        assertFalse(DeedsMigration.plan(null, good).write == null)
        assertNull(DeedsMigration.plan(null, null).write)
        assertEquals("v1;19723=15", DeedCodec.encode(DeedCodec.decode("v1;19723=15")!!))
    }
}
