/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * الزراير التلاتة في الإعدادات — قاعدة المالك من ١ ديسمبر ٢٠٢٦، وأكّدها بنفسه ١٢ ديسمبر ١٦:٠٢:
 * «الزرار اللي أنا قلت لك تعمله لي بتاع المشاركة اوعى تنساه في الإعدادات».
 *
 * التلاتة لازم يكونوا في شاشة الإعدادات **للمستخدم** (مش في نسخة المطوّر بس):
 *  ١. «اختبار كامل» — ضغطة = [SelfCheck.run] بنفس عدد دورات شاشة الفحص.
 *  ٢. «نسخ التقرير» — [StatusReport.fullReport] على الحافظة.
 *  ٣. «مشاركة البرنامج» — الـAPK نفسه ([ApkShare])، مش التقرير.
 *
 * والفرق المقصود: «اختبار كامل» وحده ورا [DevTools.TRIAL] (المالك قال ٥ ديسمبر ٢٢:٣٠ إنه بيتشال بعد
 * ما تخلص النسخ التجريبية)، والاتنين التانيين في كل نسخة. التست بيثبت إن المفتاح ده هو الوحيد اللي
 * بيحكمه، وإن النسخ والمشاركة مش جوّاه.
 */
@RunWith(RobolectricTestRunner::class)
class SelfCheckTrialButtonsTest {

    private fun src(name: String): String {
        val f = File("src/main/java/com/zadmuslim/app2", name)
        assertTrue("الملف مش موجود: " + f.path, f.isFile)
        return f.readText()
    }

    /** ١) زرار المشاركة: الـIntent نوعه حزمة أندرويد، ومعه ملف، وإذن قراءة، وclip للمستقبلين. */
    @Test fun theShareButtonSendsTheApkItself() {
        val uri = Uri.parse("content://com.zadmuslim.app2.fileprovider/apk_share/zad.apk")
        val i = ApkShare.sendIntent(uri)
        assertEquals(Intent.ACTION_SEND, i.action)
        assertEquals("application/vnd.android.package-archive", i.type)
        assertEquals("النوع مش من الثابت", ApkShare.MIME, i.type)
        val stream = i.extras?.get(Intent.EXTRA_STREAM)
        assertNotNull("الـIntent بلا EXTRA_STREAM — بيتبعت كلام مش ملف", stream)
        assertEquals(uri, stream)
        assertTrue("مفيش FLAG_GRANT_READ_URI_PERMISSION — المستقبل مش هيقرا الملف",
            i.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertNotNull("الـclipData غايب — تليجرام وبعض مستقبلين أندرويد ١١+ مش هيقروا الملف", i.clipData)
    }

    /** ٢) التلاتة في شاشة الإعدادات، والنداء مربوط بالمجموعة مش بنسخة المطوّر. */
    @Test fun theThreeButtonsAreInTheSettingsScreenForTheUser() {
        val s = src("SettingsV2.kt")
        assertTrue("زرار «اختبار كامل» مش في الإعدادات", s.contains("\"settings_fulltest\""))
        assertTrue("زرار «نسخ التقرير» مش في الإعدادات", s.contains("\"settings_copy_report\""))
        assertTrue("زرار «مشاركة البرنامج» مش في الإعدادات", s.contains("\"settings_share_apk\""))
        assertTrue("التلاتة مش مربوطين بمجموعة «الصيانة والنسخ»",
            s.contains("if (group == \"الصيانة والنسخ\") {") && s.contains("ZadTrialButtons(d, p)"))
        // «إصلاح» السريع كمان ظاهر للمستخدم: ما بقاش مربوط بصف «الفحص الشامل» الـdevOnly.
        assertFalse("صف «إصلاح» لسه مربوط بالفحص الـdevOnly",
            s.contains("if (s.id == \"selfcheck\") ZadRepairRow(d, p)"))
        assertTrue("صف «إصلاح» مش في بلوك الصيانة الظاهر", s.contains("ZadRepairRow(d, p)"))
        // مفيش فلتر أدوات تطوير على التلاتة: البلوك مش بيسأل DevTools.enabled.
        val block = s.substringAfter("private fun ZadTrialButtons(")
        assertFalse("التلاتة اتحطوا تحت فلتر أدوات التطوير", block.contains("DevTools.enabled"))
        // «اختبار كامل» وحده ورا مفتاح النسخة التجريبية.
        assertTrue("«اختبار كامل» مش خلف مفتاح واحد صريح",
            s.contains("if (DevTools.TRIAL) ZadFullTestButton(d, p)"))
    }

    /** ٣) النسخ والمشاركة في كل نسخة — مش جوّه مفتاح التجريب. */
    @Test fun copyAndShareAreNotInsideTheTrialSwitch() {
        val s = src("SettingsV2.kt")
        assertTrue("دالة الزرارين مش موجودة", s.contains("private fun ZadReportButtons("))
        val report = s.substringAfter("private fun ZadReportButtons(")
        assertTrue("النسخ مش جوّه الزرارين", report.contains("\"settings_copy_report\""))
        assertTrue("المشاركة مش جوّه الزرارين", report.contains("\"settings_share_apk\""))
        assertFalse("النسخ أو المشاركة اتحطوا جوّه مفتاح التجريب", report.contains("DevTools.TRIAL"))
        assertEquals("مفتاح التجريب بيتقرا من أكتر من مكان في الإعدادات", 1,
            Regex("if \\(DevTools\\.TRIAL\\)").findAll(s).count())
    }

    /** ٤) مفتاح التجريب: وقت بناء لكل variant، ومفيش فلاج ثابت في الكود، والتجريبية فيها الزرار فعلًا. */
    @Test fun theTrialSwitchIsTheOnlyThingThatRemovesTheFullTestButton() {
        val dev = src("DevTools.kt")
        assertFalse("مفتاح التجريب رجع const في الكود — لازم يتحدد وقت البناء",
            dev.contains("const val TRIAL"))
        assertTrue("مفتاح التجريب مش مربوط بالـBuildConfig المولّد",
            dev.contains("val TRIAL: Boolean get() = BuildConfig.TRIAL"))
        assertTrue("الشاشة نفسها اتفتحت للشحن — قرار المالك ٥ ديسمبر",
            dev.contains("get() = BuildConfig.DEBUG"))
        val gradle = File("build.gradle.kts").readText()
        assertTrue("TRIAL مش معرّف كـbuildConfigField افتراضي false (release/ciTest/ship)",
            gradle.contains("buildConfigField(\"boolean\", \"TRIAL\", \"false\")"))
        assertTrue("debug مش بيقلب TRIAL لـtrue — النسخة التجريبية هتطلع من غير الزرار",
            gradle.contains("buildConfigField(\"boolean\", \"TRIAL\", \"true\")"))
        assertTrue("مفيش حارس بيقيس قيمة المفتاح على كل variant بيتغلّف",
            gradle.contains("verifyTrialFlag") && gradle.contains("trialFlagExpected"))
        // كاناري على البناء اللي التست ده بيشتغل عليه: debug فيها الزرار، وأي نسخة تانية من غيره.
        assertEquals("قيمة TRIAL مش مطابقة لنوع البناء (debug ⇒ true · غير كده ⇒ false)",
            BuildConfig.DEBUG, BuildConfig.TRIAL)
    }

    /** ٥) الوصلة: المسار معلن في FileProvider، والكاش بيتفضّى قبل كل نسخة، والملف من التطبيق المثبَّت. */
    @Test fun theSharePathIsDeclaredAndTheCacheIsEmptiedBeforeEachCopy() {
        val apk = src("ApkShare.kt")
        assertTrue("مش بياخد ملف التطبيق المثبَّت", apk.contains("applicationInfo.sourceDir"))
        assertTrue("مش بيستخدم FileProvider", apk.contains("FileProvider.getUriForFile"))
        assertTrue("مش بيفضّي الكاش قبل النسخ — نسخ بتتراكم",
            apk.contains("dir.listFiles()?.forEach { it.delete() }"))
        assertTrue("مفيش سبب عربي لما الملف مش مقروء", apk.contains("مش قادر أقرا ملف التطبيق"))
        val xml = File("src/main/res/xml/zad_share_paths.xml").readText()
        assertTrue("مسار apk_share مش معلن في FileProvider",
            xml.contains("name=\"apk_share\" path=\"apk_share/\""))
        val man = File("src/main/AndroidManifest.xml").readText()
        assertTrue("FileProvider مش معلن في المانيفست", man.contains("androidx.core.content.FileProvider"))
        assertTrue("سلطة FileProvider مش هي اللي الكود بيستخدمها",
            man.contains("android:authorities=\"\${applicationId}.fileprovider\""))
    }

    /** ٦) النص المشارَك ما بيبعتش وعد فاضي: لو مفيش رابط، فيه بديل مفيد. */
    @Test fun theInviteTextNeverShipsAnEmptyPromise() {
        val withOut = AppShare.shareText("")
        assertTrue(withOut.contains(AppShare.INVITE))
        assertTrue("النص بلا رابط وبلا بديل — دعوة مش وراها حاجة", withOut.contains(AppShare.NO_LINK))
        assertEquals(AppShare.INVITE + "\n" + "https://example.org/zad", AppShare.shareText("https://example.org/zad"))
    }
}
