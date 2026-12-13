/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import com.zadmuslim.app2.assistant.AssistantRegistry
import com.zadmuslim.app2.assistant.AssistantTransport
import com.zadmuslim.app2.assistant.Forbidden
import com.zadmuslim.app2.assistant.NoOpAssistant
import com.zadmuslim.app2.assistant.RemoteAssistant
import com.zadmuslim.app2.assistant.Resp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * القاعدة اللي محمد حطها: **صفر مزوّدين = صفر فتح socket**. مش `isRemoteEnabled=false` وخلاص.
 *
 * التست بيركّب [Forbidden] كنقل: أي محاولة اتصال بترمي وبتتعدّ. فلو الكود حاول يتصل، العدّاد بيزيد
 * والتست بيفشل — يعني القاعدة **مقيسة**، مش موصوفة في تعليق.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class AssistantAbsentTest {

    @Before fun cleanState() {
        AssistantRegistry.transport = { Forbidden }
        AssistantRegistry.cloudflareAccount = ""
        Forbidden.reset()
        AssistantRegistry.select(AssistantRegistry.Provider.NONE)
        for (p in AssistantRegistry.Provider.values()) AssistantRegistry.setKey(p, "")
    }

    @Test fun noProviderIsNoOpAndOpensNothing() {
        assertTrue("الافتراضي NoOp", AssistantRegistry.current is NoOpAssistant)
        assertFalse(AssistantRegistry.isRemoteEnabled)
        assertNull("NoOp ما بيرجّعش نص", AssistantRegistry.current.review("نص عربي"))
        assertEquals("صفر محاولة اتصال", 0, Forbidden.attempts)
    }

    @Test fun everyRemoteProviderWithoutItsKeyStaysNoOp() {
        for (p in AssistantRegistry.Provider.values()) {
            if (p == AssistantRegistry.Provider.NONE) continue
            assertTrue("الاختيار بيحفظ", AssistantRegistry.select(p))
            assertTrue("$p بلا مفتاح ⇒ NoOp", AssistantRegistry.current is NoOpAssistant)
            assertFalse("$p بلا مفتاح ⇒ مفيش شبكة", AssistantRegistry.isRemoteEnabled)
            assertNull(AssistantRegistry.current.review("نص عربي"))
            assertEquals("$p بلا مفتاح: صفر محاولة اتصال", 0, Forbidden.attempts)
        }
    }

    @Test fun cloudflareNeedsBothKeyAndAccount() {
        AssistantRegistry.select(AssistantRegistry.Provider.CLOUDFLARE)
        AssistantRegistry.setKey(AssistantRegistry.Provider.CLOUDFLARE, "k")
        assertTrue("مفتاح بلا Account ID ⇒ NoOp", AssistantRegistry.current is NoOpAssistant)
        AssistantRegistry.cloudflareAccount = "acc"
        assertTrue(AssistantRegistry.current is RemoteAssistant)
    }

    @Test fun aConfiguredProviderCallsOnceAndReturnsWhatTheServerSaid() {
        var seen = ""
        AssistantRegistry.transport = { AssistantTransport { url, _, body, _, _ ->
            seen = url + " " + body
            Resp(200, "{\"result\":{\"response\":\"النص المصلَّح\"}}")
        } }
        AssistantRegistry.select(AssistantRegistry.Provider.CLOUDFLARE)
        AssistantRegistry.cloudflareAccount = "acc"
        AssistantRegistry.setKey(AssistantRegistry.Provider.CLOUDFLARE, "k")
        val out = AssistantRegistry.current.review("نص فيه غلطة")
        assertEquals("النص المصلَّح", out)
        assertTrue("الـURL فيه الحساب والموديل", seen.contains("accounts/acc/ai/run/@cf/meta/llama-3.3-70b-instruct-fp8-fast"))
        assertEquals("نداء واحد", 1, (AssistantRegistry.current as RemoteAssistant).calls)
    }

    @Test fun aCapReplyStopsTheSessionInsteadOfRetrying() {
        var n = 0
        AssistantRegistry.transport = { AssistantTransport { _, _, _, _, _ -> n++; Resp(429, "{\"error\":\"quota\"}") } }
        AssistantRegistry.select(AssistantRegistry.Provider.COHERE)
        AssistantRegistry.setKey(AssistantRegistry.Provider.COHERE, "k")
        val a = AssistantRegistry.current as RemoteAssistant
        assertNull(a.review("نص"))
        assertTrue("٤٢٩ = السقف خلص", a.capExhausted)
        assertEquals("رسالة واحدة للمستخدم", AssistantRegistry.CAP_NOTE, AssistantRegistry.capNote())
        assertNull("مش بيعيد في نفس الجلسة", a.review("نص تاني"))
        assertEquals("نداء واحد بس", 1, n)
        assertEquals("العدّاد ما زادش", 1, a.calls)
    }

    @Test fun aServerErrorIsNotRetriedAndReturnsNothing() {
        AssistantRegistry.transport = { AssistantTransport { _, _, _, _, _ -> Resp(500, "boom") } }
        AssistantRegistry.select(AssistantRegistry.Provider.OPENROUTER)
        AssistantRegistry.setKey(AssistantRegistry.Provider.OPENROUTER, "k")
        assertNull(AssistantRegistry.current.review("نص"))
        assertFalse("٥٠٠ مش سقف", (AssistantRegistry.current as RemoteAssistant).capExhausted)
    }

    @Test fun noKeyIsEverStoredInTheTree() {
        val files = java.io.File("src/main/java/com/zadmuslim/app2/assistant").listFiles() ?: emptyArray()
        for (f in files) {
            val t = f.readText()
            assertFalse("${f.name}: مفتاح مكتوب", t.contains("Bearer sk-") || t.contains("api_key=") || t.contains("API_KEY ="))
        }
        assertNotNull(AssistantRegistry.Provider.values())
    }
}
