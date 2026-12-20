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

    /**
     * 2026-12-14: البوابة كانت بتفحص **النص الخام**. التعليق في `assistant/AssistantRegistry.kt:18` بيشرح
     * القاعدة وبيسمّي `java.net.` و`HttpURLConnection` كمثال على الممنوع — فالبوابة حمّرت على شرح القاعدة،
     * والحاجة الوحيدة اللي كانت في `app/src/main` هي التعليق نفسه (صفر كود شبكة). تعليق مش كود.
     */
    private fun stripComments(text: String): String =
        text.replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), " ")
            .lines().joinToString("\n") { l -> if (l.trimStart().startsWith("//")) "" else l.substringBefore(" //") }

    /** أسماء الشبكة الممنوعة في نص واحد — نفس القائمة اللي البوابة بتفحص بيها. */
    private fun offendersIn(text: String): List<String> =
        listOf("HttpURLConnection", "java.net.", "java.net.Socket", "okhttp", "Volley").filter { text.contains(it) }

    @Test fun thereIsNoNetworkCodeInTheAppSources() {
        // كاناري: نفس الفحص لازم يفرّق بين تعليق بيسمّي API ونداء حقيقي — وإلا البوابة بتقيس صفر.
        assertTrue("كاناري: تعليق اتعدّ كود",
            offendersIn(stripComments("// java.net. socket مش مستخدم\nval x = 1")).isEmpty())
        assertTrue("كاناري: نداء حقيقي عدّى",
            offendersIn(stripComments("val u = java.net.URL(a)")).isNotEmpty())
        val offenders = ArrayList<String>()
        File("src/main").walkTopDown().filter { it.isFile && it.extension in setOf("kt", "java") }.forEach { f ->
            for (n in offendersIn(stripComments(f.readText()))) offenders.add(f.name + " -> " + n)
        }
        assertTrue("كود شبكة في app/src/main: $offenders", offenders.isEmpty())
    }

    @Test fun theManifestDoesNotAskForInternet() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertFalse("المانيفست بيطلب INTERNET — وعد «صفر شبكة» اتكسر", manifest.contains("android.permission.INTERNET"))
    }
}
