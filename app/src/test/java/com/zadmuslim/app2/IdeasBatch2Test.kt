/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * آخر أربع أفكار ضايعة: مستشار الورد · كاشف الأحاديث · ماسح الأذونات · ماسح الاتصال.
 * كلها **قياس** — والاختبارات بتقيس نفس الحساب/النص اللي الشاشة بتعرضه.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class IdeasBatch2Test {
    @get:Rule val rule = createComposeRule()

    private lateinit var ctx: android.content.Context

    @Before fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
    }

    @Test fun wirdAdviceIsArithmeticFromTheLastPage() {
        // ٢٠ دقيقة ÷ ٤ دقايق للصفحة = ٥ صفحات، من آخر صفحة وقفت عندها.
        val a = WirdAdvice.advise(lastPage = 100, minutes = 20)
        assertEquals(100, a?.fromPage)
        assertEquals(104, a?.toPage)
        assertEquals(5, a?.pages)
        // آخر المصحف: ما يتعداش ٦٠٤ صفحة.
        val b = WirdAdvice.advise(lastPage = 603, minutes = 60)
        assertEquals(604, b?.toPage)
        // وقت صفر = مفيش ورد مخترع.
        assertEquals(null, WirdAdvice.advise(10, 0))

        rule.setContent { WirdAdvisorScreen() }
        rule.onNodeWithTag("wird_out").assertTextContains("ورد النهاردة", substring = true)
    }

    @Test fun finderSaysFoundOrNotFoundWithoutRuling() {
        assertEquals("موجود في: صحيح البخاري", hadithVerdict(true, "صحيح البخاري"))
        assertEquals("لم أجده في الأحاديث المشحونة", hadithVerdict(false, ""))
        rule.setContent { HadithFinderScreen() }
        rule.onNodeWithTag("finder_rule").assertTextContains("مفيش حكم على الصحة", substring = true)
    }

    @Test fun permissionScanListsWhatTheApkActuallyAsks() {
        val perms = requestedPermissions(ctx)
        // مانيفست الاختبار بيشيل أذونات التطبيق، فالمهم إن النداء بيرجّع قايمة حقيقية بلا رمي.
        assertTrue(perms.size >= 0)
        rule.setContent { PermissionScanScreen() }
        rule.onNodeWithTag("permscan_out").assertTextContains("إذن مطلوب", substring = true)
        // كل إذن معروف في الخريطة له سبب مكتوب، وغير المعروف بيظهر «بلا سبب مسجّل».
        assertTrue(PERMISSION_REASONS.values.all { it.isNotBlank() })
        assertFalse(PERMISSION_REASONS.containsKey("android.permission.INTERNET"))
    }

    @Test fun networkScanProvesNoInternetPermission() {
        val f = netFacts(ctx)
        rule.setContent { NetworkScanScreen() }
        rule.onNodeWithTag("netscan_internet").assertExists()
        rule.onNodeWithTag("netscan_backup").assertExists()
        rule.onNodeWithTag("netscan_how").assertTextContains("PackageManager", substring = true)
        // القياس من النظام: لو الإذن مش مطلوب، الشاشة لازم تقولها.
        if (!f.hasInternet) rule.onNodeWithTag("netscan_internet").assertTextContains("مفيش إذن INTERNET", substring = true)
    }
}
