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
import java.io.RandomAccessFile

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

    /** ٥) الوصلة: مزوّد محمي بيدي الملف من القرص مباشرة، مفيش نسخة في الكاش، والملف من التطبيق المثبَّت. */
    @Test fun theApkIsServedFromDiskByAProtectedProvider() {
        val apk = src("ApkShare.kt")
        assertTrue("مش بياخد ملف التطبيق المثبَّت", apk.contains("applicationInfo.sourceDir"))
        assertTrue("مفيش مزوّد بيفتح الملف من القرص", apk.contains("ParcelFileDescriptor.open"))
        // النسخة القديمة كانت بتنسخ الـAPK في الكاش قبل كل مشاركة؛ البايت الناقص لو التخزين خلص
        // بيطلع ملف مكسور عند اللي بيستلم. المزوّد بيلغى النسخة دي.
        assertFalse("لسه بينسخ الـAPK في الكاش قبل الشير", apk.contains("dir.listFiles()?.forEach { it.delete() }"))
        // 2026-12-14: الرسالة المشحونة `ApkShareTexts.NO_FILE` مكتوبة «مش قادر أقرأ ملف التطبيق المثبَّت»
        // (ApkShare.kt:58)، والتست كان بيدوّر على «أقرا» بلا همزة — نص مش موجود في الشجرة أصلًا، فالتست
        // كان بيحمرّ على رسم إملائي مش على غياب السبب. النداء بقى على النص الحقيقي.
        assertTrue("مفيش سبب عربي لما الملف مش مقروء", apk.contains("مش قادر أقرأ ملف التطبيق"))
        val man = File("src/main/AndroidManifest.xml").readText()
        assertTrue("مزوّد الـAPK مش معلن", man.contains("android:name=\".ApkProvider\""))
        assertTrue(
            "المزوّد مش محمي (exported=false + grantUriPermissions=true)",
            man.contains("android:authorities=\"\${applicationId}.apkshare\" android:exported=\"false\" android:grantUriPermissions=\"true\""),
        )
        assertTrue("FileProvider (مشاركة الآية) مش معلن", man.contains("androidx.core.content.FileProvider"))
    }

    /** ٦) النص المشارَك ما بيبعتش وعد فاضي: لو مفيش رابط، فيه بديل مفيد. */
    @Test fun theInviteTextNeverShipsAnEmptyPromise() {
        val withOut = AppShare.shareText("")
        assertTrue(withOut.contains(AppShare.INVITE))
        assertTrue("النص بلا رابط وبلا بديل — دعوة مش وراها حاجة", withOut.contains(AppShare.NO_LINK))
        assertEquals(AppShare.INVITE + "\n" + "https://example.org/zad", AppShare.shareText("https://example.org/zad"))
    }

    /** ٧) الحجم الحقيقي بالعربي — مقيس على نسختين حقيقيتين، مش تقدير. */
    @Test fun theSizeIsTheRealFileSizeInArabic() {
        assertEquals("٨٨٫٨ ميجا", ApkShare.sizeLabel(93_118_046L))
        assertEquals("١٨٨٫٨ ميجا", ApkShare.sizeLabel(197_935_239L))
        assertEquals("١٫٢ جيجا", ApkShare.sizeLabel(1_288_490_188L))
        assertEquals("٠ ميجا", ApkShare.sizeLabel(0L))
    }

    /** ٨) الاسم المشارَك: امتداد .apk صريح والنسخة فيه — عشان يتفتح كتسطيب مش كملف مجهول. */
    @Test fun theSharedFileNameIsExplicitlyApk() {
        val n = ApkShare.fileName("1.0.0")
        assertTrue(n, n.endsWith(".apk"))
        assertTrue(n, n.contains("1.0.0"))
        assertTrue(ApkShare.fileName("1.0 beta/2").endsWith(".apk"))
    }

    /** ٩) قبل الشير: الحجم وحكم كل قناة مقيس من المصادر، وفيه تصحيح للـ١٠٠ ميجا القديمة. */
    @Test fun theAdviceSaysWhoTakesThisSizeAndWhoRefusesIt() {
        val small = ApkShare.adviceLines(93_118_046L)
        assertTrue(small[0], small[0].contains("٨٨٫٨"))
        assertTrue("واتساب سقفه ٢ جيجا — ملف ٨٨ ميجا لازم يعدّي", small[1].contains("هيقبله"))
        assertTrue("جيميل بيرفض .apk بالنوع", small[2].contains("APK") && small[2].contains("النوع"))
        assertTrue(small[3], small[3].contains("هيقبله"))
        assertTrue(small[4], small[4].contains("الكابل"))
        val huge = ApkShare.adviceLines(3L * 1024 * 1024 * 1024)
        assertTrue(huge[1], huge[1].contains("مش هيقبل"))
        assertTrue(huge[3], huge[3].contains("مش هيقبل"))
    }

    /** ١٠) بوابة التوقيع: ملف مش موقّع v2/v3، أو مقسّم، أو بشهادة غريبة، ما بيتشيّرش. */
    @Test fun aFileThatWouldNotInstallIsNotShared() {
        val good = ApkFacts("/data/app/base.apk", 93_118_046L, "ab", 0, CERT, hasV2V3 = true)
        assertTrue(ApkShare.decide(good, CERT).shareable)
        assertEquals(ApkBlock.NOT_SIGNED, ApkShare.decide(good.copy(hasV2V3 = false), CERT).block)
        assertEquals(ApkBlock.SPLIT, ApkShare.decide(good.copy(splitCount = 2), CERT).block)
        assertEquals(ApkBlock.CERT_MISMATCH, ApkShare.decide(good.copy(certSha256 = "00"), CERT).block)
        assertEquals(ApkBlock.CERT_UNMEASURED, ApkShare.decide(good.copy(certSha256 = null), CERT).block)
        assertEquals(ApkBlock.NO_FILE, ApkShare.decide(good.copy(bytes = 0L), CERT).block)
    }

    /** ١١) بايت واحد اتغيّر ⇒ البصمة بتتغيّر (وده اللي أندرويد نفسه بيبنى عليه رفض التسطيب). */
    @Test fun oneChangedByteChangesTheHash() {
        val f = File.createTempFile("zad-apk-", ".bin")
        try {
            f.writeBytes(ByteArray(8192) { (it % 251).toByte() })
            val before = ApkShare.sha256OfFile(f)
            assertEquals(before, ApkShare.sha256OfFile(f))
            RandomAccessFile(f, "rw").use { raf ->
                raf.seek(4096)
                val b = raf.read()
                raf.seek(4096)
                raf.write(b xor 0x01)
            }
            val after = ApkShare.sha256OfFile(f)
            assertTrue("البصمة ما اتغيّرتش بعد تغيير بايت", before != after)
        } finally {
            f.delete()
        }
    }

    /** ١٢) صفر نص عربي مكتوب جوّه كومپوزابل شاشة المشاركة — الكلام كله من [AppShareTexts]/[ApkShareTexts]. */
    @Test fun noArabicLiteralInsideTheShareComposable() {
        val src = src("AppShare.kt")
        val body = src.substringAfter("fun ShareAppScreen()")
        val arabic = Regex("\"[^\"\\n]*[\\u0600-\\u06FF][^\"\\n]*\"").findAll(body).toList()
        assertTrue("نص عربي مكتوب جوّه الكومپوزابل: " + arabic.take(2).map { it.value }, arabic.isEmpty())
    }

    private companion object {
        const val CERT = "e9dfd9a4368fed0c0c47e00239a9bd767ff94c624d715fbd97ec270e34a05428"
    }
}
