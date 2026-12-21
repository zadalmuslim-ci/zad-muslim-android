/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.net.Uri
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * «قراءة نص من صورة» — ٢٠٢٦-١٢-٢١ (طلب main).
 *
 * اللي التستات دي بتقيسه، واللي مش بتقيسه:
 *  · بتقيس: القاموس المشحون موجود وبصمته مطابقة · النسخ للجهاز بيحصل مرة واحدة · التنضيف ما بيغيّرش
 *    حرفًا · الفشل بيطلع رسالة عربية مش انهيار · الشاشة بتفتح على حالتها الفاضية بزرار واحد ·
 *    وصفر صلاحيات جديدة في المانيفست.
 *  · **مش بتقيس**: دقة القراءة نفسها — المحرّك أصلي (JNI) ومش بيشتغل على JVM. القياس القديم (٩٤٫٧٪)
 *    مكتوب في تعليق في OcrScreen.kt، **ومش على الشاشة** لأنه مش مقيس على الجهاز ولا على البناء ده.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OcrTest {
    @get:Rule val rule = createComposeRule()

    @Before fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
    }

    // ---------------------------------------------------------------- الشاشة

    @Test fun ocrScreenShowsItsEmptyStateAndThePickButton() {
        rule.setContent { OcrScreen() }
        rule.waitForIdle()
        rule.onNodeWithTag("ocr_screen").assertExists()
        rule.onNodeWithTag("ocr_empty").assertExists()
        rule.onNodeWithTag("ocr_text").assertDoesNotExist()
        rule.onNodeWithText("اختار صورة").assertExists()
        // سطر المحرّك هو نفسه اللي البروب بيرجّعه — نفس الدالة، مش نصين متوازيين.
        rule.onNodeWithTag("ocr_engine_line").assertTextEquals(OcrEngine.summary())
        // الشاشة بتعلن حدودها وصلاحياتها بدل ما تسكت.
        rule.onNodeWithTag("ocr_privacy_line").assertExists()
        rule.onNodeWithTag("ocr_limits_measured").assertExists()
    }

    // ---------------------------------------------------------------- المحرّك

    @Test fun ocrShipsTheArabicDictionaryWithItsPinnedSize() {
        val pinned = Integrity.FILES[OcrEngine.ASSET]
        assertNotNull("القاموس مش في بصمات Integrity — البناء هيفشل في G444", pinned)
        val f = TestPaths.asset(OcrEngine.ASSET)
        assertEquals("طول الملف مش مطابق للبصمة", pinned!!.second.longValue(), f.length())
        assertTrue("القاموس صغير بشكل مش معقول", f.length() > 1_000_000L)
    }

    @Test fun ocrCopiesTheDictionaryOnceAndReusesIt() {
        val ctx = RuntimeEnvironment.getApplication()
        OcrEngine.traineddata(ctx).delete()
        val first = OcrEngine.ensure(ctx)
        assertNotNull("النسخ من الأصول فشل", first)
        val f1: File = first!!
        val pinned = Integrity.FILES[OcrEngine.ASSET]!!.second.longValue()
        assertEquals(pinned, f1.length())
        val stamp = f1.lastModified()
        val second = OcrEngine.ensure(ctx)
        assertNotNull("النسخة التانية رجعت فاضية", second)
        assertEquals("المسار اتغيّر في النسخة التانية", f1.absolutePath, second!!.absolutePath)
        assertEquals("النسخ اتعاد تاني بلا داعي", stamp, second.lastModified())
    }

    @Test fun ocrTidyKeepsEveryLetterAndOnlyDropsBlankLines() {
        // الحروف بتبقى زي ما هي — مفيش تطبيع همزات ولا تاء مربوطة ولا تصحيح.
        assertEquals("باب الصلاة", OcrEngine.tidy("  باب الصلاة  \n"))
        assertEquals("أحمد\nإبراهيم\nمسجد", OcrEngine.tidy("أحمد\n\n\n\nإبراهيم\nمسجد"))
        assertEquals("سطر أول\nسطر تاني", OcrEngine.tidy("\n\nسطر أول   \n\nسطر تاني\n\n"))
        assertEquals("", OcrEngine.tidy("   \n \n  "))
        assertEquals("١٢٣", OcrEngine.tidy("١٢٣"))
    }

    @Test fun ocrRefusesAMissingImageWithAnArabicMessageInsteadOfCrashing() {
        val ctx = RuntimeEnvironment.getApplication()
        val out = OcrFlow.runSafe(ctx, Uri.parse("content://zad/no-such-image"))
        assertNull("رجّع نص من صورة مش موجودة", out.text)
        assertNotNull("مفيش رسالة للمستخدم", out.error)
        assertTrue("الرسالة مش عربية: " + out.error, (out.error ?: "").any { it in '\u0600'..'\u06FF' })
    }

    @Test fun ocrFitScalesTheLongSideWithoutChangingTheShape() {
        val src = android.graphics.Bitmap.createBitmap(4000, 1000, android.graphics.Bitmap.Config.ARGB_8888)
        val out = OcrFlow.fit(src, 2000)
        assertEquals(2000, out.width)
        assertEquals(500, out.height)
        // صورة أصغر من الحد ما بتلمسش.
        val small = android.graphics.Bitmap.createBitmap(300, 200, android.graphics.Bitmap.Config.ARGB_8888)
        assertEquals(300, OcrFlow.fit(small, 2000).width)
    }

    // ---------------------------------------------------------------- الصلاحيات

    @Test fun ocrAsksForNoNewPermission() {
        val manifest = findUp("app/src/main/AndroidManifest.xml") ?: findUp("src/main/AndroidManifest.xml")
        assertNotNull("مانيفست التطبيق مش موجود", manifest)
        val txt = manifest!!.readText()
        val declared = Regex("""android\.permission\.([A-Z_]+)""")
            .findAll(txt).map { it.groupValues[1] }.toSet()
        for (bad in listOf(
            "CAMERA", "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE",
            "READ_MEDIA_IMAGES", "INTERNET", "ACCESS_NETWORK_STATE", "RECORD_AUDIO",
        )) {
            assertTrue("صلاحية " + bad + " اتضافت — القراءة الضوئية لازم تشتغل بلا أي إذن", bad !in declared)
        }
    }

    /** الملف من جذر الشجرة، مهما كان مجلد تشغيل الـJVM. */
    private fun findUp(rel: String): File? {
        var d = File("").absoluteFile
        repeat(5) {
            val f = File(d, rel)
            if (f.isFile) return f
            d = d.parentFile ?: d
        }
        return null
    }
}
