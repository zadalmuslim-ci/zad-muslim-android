/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * «مفكرة في الكود» ← «مثبتة بالضغط».
 *
 * جرد 2026-12-13: شاشات `UDSpec` كانت معرّفة ومسجّلة، و`Showable.yes` كان بيشيلها قبل العرض، فصفر
 * مستخدم وصلها. بعد ما بقى لها مدخل، التست ده بيثبت الوصول بالطريقة اللي المستخدم بيعملها:
 * **يفتح الفهرس من الرئيسية → يدوس الصف → الشاشة تفتح** (تاج `ud_root_<id>` جوه الشجرة).
 *
 * مش بيبني محتوى بالإيد ومش بيدوس `Nav.go` — بيدوس نفس الصف اللي محمد بيدوسه. ولو صف مش موجود
 * (`home_<id>`)، أو الضغط ما فتحش الشاشة، بيفشل ويسمّي المعرّف.
 */
@RunWith(AndroidJUnit4::class)
class UdSpecReachTest {

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun everyUdSpecScreenIsReachableFromTheHomeIndex() {
        rule.waitUntil(timeoutMillis = 120_000) {
            rule.onAllNodesWithTag("home_scroller").fetchSemanticsNodes().isNotEmpty() ||
                rule.onAllNodesWithTag("load_failed").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(
            "الرئيسية ما فتحتش: البيانات مش محمّلة",
            rule.onAllNodesWithTag("home_scroller").fetchSemanticsNodes().isNotEmpty(),
        )

        val ids = UserDataSpecs.ALL.map { it.id }
        assertTrue("صفر شاشة UDSpec — تست بيقارن صفر ممنوع", ids.isNotEmpty())

        // السجل لازم يعرضهم كلهم — مش بس العدد في القايمة.
        val registered = Registry.all().map { it.id }.toSet()
        val missingFromRegistry = ids.filter { it !in registered }
        assertEquals("شاشات UDSpec مش في Registry.all(): $missingFromRegistry", emptyList<String>(), missingFromRegistry)

        val failed = ArrayList<String>()
        for (id in ids) {
            rule.onNodeWithTag("home_scroller").performScrollToNode(hasTestTag("home_" + id))
            rule.onNodeWithTag("home_" + id).performClick()
            rule.waitForIdle()
            if (rule.onAllNodesWithTag("ud_root_" + id).fetchSemanticsNodes().isEmpty()) failed.add(id)
            rule.onNodeWithTag("back_home").performClick()
            rule.waitForIdle()
        }
        assertEquals(
            "شاشات UDSpec ما فتحتش من الفهرس: ${failed.size}/${ids.size} → $failed",
            emptyList<String>(),
            failed,
        )
    }
}
