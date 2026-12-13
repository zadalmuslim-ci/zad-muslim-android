/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import com.zadmuslim.app2.assistant.AssistantRegistry
import com.zadmuslim.app2.assistant.NoOpAssistant
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * التطبيق بلا شبكة — بالتصميم، ومقيس مش موصوف.
 *
 * 2026-12-13 (قرار مالك): «صفر صلاحية إنترنت» وعد معلن، و`INTERNET` مش في المانيفست. فأي كود شبكة
 * في `app/src/main` كان **مستحيل يشتغل**، وفشله كان صامت. اتشال بالكامل.
 *
 * التست ده بيثبت تلات حاجات: المساعد دايماً `NoOp` · صفر ملف شبكة في `app/src/main` · وصفر
 * `INTERNET` في المانيفست. أي واحدة تنكسر ⇒ FAIL.
 */
class AssistantAbsentTest {

    @Test fun theAssistantIsAlwaysNoOp() {
        assertTrue("الصنف الشغّال لازم يكون NoOp", AssistantRegistry.current is NoOpAssistant)
        assertFalse("مفيش مزوّد بعيد", AssistantRegistry.isRemoteEnabled)
        assertNull("NoOp ما بيرجّعش نص", AssistantRegistry.current.review("نص عربي"))
        assertNull("مفيش رسالة سقف — مفيش مزوّد", AssistantRegistry.capNote())
    }

    @Test fun thereIsNoNetworkCodeInTheAppSources() {
        val offenders = ArrayList<String>()
        val net = listOf("HttpURLConnection", "java.net.", "java.net.Socket", "okhttp", "Volley")
        File("src/main").walkTopDown().filter { it.isFile && it.extension in setOf("kt", "java") }.forEach { f ->
            val t = f.readText()
            for (n in net) if (t.contains(n)) offenders.add(f.name + " -> " + n)
        }
        assertTrue("كود شبكة في app/src/main: $offenders", offenders.isEmpty())
    }

    @Test fun theManifestDoesNotAskForInternet() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertFalse("المانيفست بيطلب INTERNET — وعد «صفر شبكة» اتكسر", manifest.contains("android.permission.INTERNET"))
    }
}
