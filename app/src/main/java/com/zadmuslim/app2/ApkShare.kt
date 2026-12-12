/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * مشاركة البرنامج نفسه كملف APK — الزرار التالت في «الزراير التلاتة» (قرار المالك ١ ديسمبر ٢٠٢٦،
 * وأكّده ١٢ ديسمبر ١٦:٠٢: «الزرار اللي أنا قلت لك تعمله لي بتاع المشاركة اوعى تنساه في الإعدادات»).
 *
 * **ليه نسخة في الكاش:** الـAPK المثبَّت ساكن في `/data/app/…/base.apk`، و`FileProvider` مش بيخدم
 * مسار برّه المسارات المعلنة في `res/xml/zad_share_paths.xml`. فبننسخ الملف في `cacheDir/apk_share/`
 * (مسار معلن هناك) وبنشارك النسخة دي.
 *
 * **صفر صلاحية زيادة:** الكاش ملك التطبيق، والقراءة بتتفتح للمستقبل بـ`FLAG_GRANT_READ_URI_PERMISSION`
 * على السطر ده بس. مفيش كتابة على مساحة المستخدم، ومفيش شبكة، ومفيش صلاحية تخزين.
 *
 * **صفر تراكم:** المجلد بيتفضّى قبل كل نسخة، فنسخة واحدة بس على القرص في أي وقت.
 *
 * **الاتنين على مرحلتين عن قصد:** [prepare] بينسخ الملف — والـAPK عشرات الميجابايت، فده بيتنفّذ على
 * `Dispatchers.IO` عند اللي بينادي، مش على خيط الواجهة. [open] بيفتح قائمة المشاركة على خيط الواجهة.
 * كل واحدة بترجّع سبب عربي بدل ما ترمي: الشاشة بتقول للمستخدم إيه اللي حصل، ومفيش كراش.
 */
object ApkShare {

    /** نوع الـAPK — بيفتح مستقبل الحزمة عند الطرف التاني (بلوتوث · Nearby Share · SHAREit · تليجرام…). */
    const val MIME = "application/vnd.android.package-archive"

    /** مجلد الكاش — لازم يطابق `<cache-path name="apk_share" path="apk_share/" />`. */
    const val DIR = "apk_share"

    /** اسم الملف المشارَك. ثابت عشان النسخة القديمة تتحوّل بدل ما تتراكم. */
    const val FILE = "zad.apk"

    /** نتيجة التجهيز: إما Uri مقروء للمستقبل، أو سطر عربي بالسبب. */
    sealed class Prep {
        class Ok(val uri: Uri) : Prep()
        class Fail(val why: String) : Prep()
    }

    /**
     * الـIntent نفسه — دالة نقية بلا Context عشان تتقاس على JVM: النوع، والملف، والإذن.
     *
     * `clipData` مش تزيين: تليجرام وبعض مستقبلين أندرويد ١١+ بيقروا الـUri من الـclip مش من الـextra،
     * ومن غيرها بيوصلهم ملف مش مقروء (أو رسالة فاضية).
     */
    fun sendIntent(uri: Uri, name: String = FILE): Intent = Intent(Intent.ACTION_SEND).apply {
        type = MIME
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TITLE, name)
        clipData = ClipData.newRawUri(name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    /** ملف الـAPK المركّب على الجهاز. `null` لو مش مقروء (مسار غايب أو ملف فاضي). */
    fun sourceApk(ctx: Context): File? {
        val f = try {
            File(ctx.applicationInfo.sourceDir)
        } catch (e: Throwable) {
            null
        }
        return if (f != null && f.isFile && f.length() > 0L) f else null
    }

    /** بينسخ الـAPK في الكاش بعد ما يفضّي المجلد. `null` لو القراءة أو النسخ فشل. */
    fun stage(ctx: Context): File? {
        val src = sourceApk(ctx) ?: return null
        return try {
            val dir = File(ctx.cacheDir, DIR)
            dir.listFiles()?.forEach { it.delete() }
            if (!dir.isDirectory && !dir.mkdirs()) return null
            val out = File(dir, FILE)
            src.inputStream().use { i -> out.outputStream().use { o -> i.copyTo(o) } }
            if (out.length() > 0L) out else null
        } catch (e: Throwable) {
            ErrLog.log("APKSHARE", "stage failed: " + e.javaClass.simpleName)
            null
        }
    }

    /** Uri مقروء للمستقبل من مسار الكاش المعلن. `null` لو FileProvider رفض. */
    fun uriOf(ctx: Context, f: File): Uri? = try {
        FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
    } catch (e: Throwable) {
        ErrLog.log("APKSHARE", "uri failed: " + e.javaClass.simpleName)
        null
    }

    /** المرحلة التقيلة: نسخ + تجهيز الـUri. بتتنفّذ على خيط خلفي عند اللي بينادي. */
    fun prepare(ctx: Context): Prep {
        val f = stage(ctx) ?: return Prep.Fail("مش قادر أقرأ ملف التطبيق المثبَّت")
        val uri = uriOf(ctx, f) ?: return Prep.Fail("مش قادر أجهّز الملف للمشاركة")
        return Prep.Ok(uri)
    }

    /** المرحلة الخفيفة: قائمة مشاركة النظام. بترجّع `null` لو نجحت، أو سطر عربي بالسبب. */
    fun open(ctx: Context, uri: Uri): String? = try {
        ctx.startActivity(
            Intent.createChooser(sendIntent(uri), "مشاركة التطبيق")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        null
    } catch (e: Throwable) {
        ErrLog.log("APKSHARE", "no receiver: " + e.javaClass.simpleName)
        "مفيش تطبيق على الجهاز بيستقبل ملف APK"
    }
}
