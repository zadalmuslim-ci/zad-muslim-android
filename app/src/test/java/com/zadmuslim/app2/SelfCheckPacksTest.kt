/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2026-12-12: الحزم المشحونة (`*.pack`) بتتقرا من مكانها في الـAPK ومابينسخهاش على الجهاز.
 *
 * العيب اللي بيمسكه: `SelfCheck.run` كان بيبصم الحزم من `filesDir` وهي مش موجودة هناك، فتفشل كلها في
 * أول فحص، وبعدها `repairOne` ينسخ ~٥٦ ميجا في مساحة المستخدم. وده بيحصل عند **كل** إقلاع (MainActivity
 * بتشغّل فحص ٣٠ دورة في الخلفية).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class SelfCheckPacksTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun packsAreCheckedInPlaceAndNeverCopiedToTheDevice() {
        rule.waitUntil(UiWait.CAP_MS) { Data.ready.value || Data.loadFailed.value }
        val ctx = rule.activity.applicationContext
        val shipped = Integrity.FILES.filterKeys { it !in Integrity.EXPECTED_MISSING }
        val packs = shipped.keys.filter { it.endsWith(".pack") }
        assertTrue("الشجرة لازم تشحن حزم عشان التست يبقى معنى", packs.isNotEmpty())

        val r = SelfCheck.run(1, ctx)

        assertEquals("عدد الحزم في التقرير = عدد الحزم المشحونة", packs.size, r.packs)
        for (n in packs) {
            assertFalse(
                "الحزمة $n اتنسخت على جهاز المستخدم",
                java.io.File(DataStore.dir, n).exists(),
            )
            assertFalse(
                "الحزمة $n لسه بتتبصم من القرص (sha:) — لازم تتحقق في مكانها",
                r.byName.keys.any { it == "sha:$n" },
            )
            assertTrue(
                "الحزمة $n لازم تفضل متحققة في مكانها (pack_open:)",
                r.byName.keys.any { it == "pack_open:$n" },
            )
        }
    }
}
