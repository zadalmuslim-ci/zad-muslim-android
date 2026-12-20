/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * فحص ستاتيك للأيقونات — JVM عادى بلا Robolectric (اللى كان بيقتل الـdaemon بـOOM على صندوق البناء).
 *
 * بيغطى الجزء اللى مش محتاج جهاز ولا `PackageManager`: المانيفست، والأصول المشحونة، ومنطق الكتالوج.
 * الجزء اللى بيلمس النظام فعلاً (`setComponentEnabledSetting`) باقى فى [AppIconsTest] ومحتاج Robolectric.
 *
 * ١١ alias · ١٠ بدائل · كل بديل بأصوله (anydpi + ٣ طبقات + ٥ كثافات عادية + ٥ مدوّرة) · منطق الكتالوج.
 */
class AppIconsStaticTest {

    private val manifest = File("src/main/AndroidManifest.xml").readText()
    private val res = File("src/main/res")

    @Test fun elevenAliasesAllPointingAtTheOneActivity() {
        assertEquals("عدد الـactivity-alias", 1 + AppIcons.ALL.size, Regex("<activity-alias").findAll(manifest).count())
        assertEquals("كل alias بيشاور على .MainActivity", 1 + AppIcons.ALL.size,
            Regex("android:targetActivity=\"\\.MainActivity\"").findAll(manifest).count())
        assertTrue("alias الأصلية موجودة", manifest.contains("android:name=\".${AppIcons.DEFAULT_ALIAS}\""))
        for (i in AppIcons.ALL) {
            assertTrue("alias ناقص: " + i.alias, manifest.contains("android:name=\".${i.alias}\""))
            assertTrue("أيقونة ناقصة: " + i.alias, manifest.contains("android:icon=\"@mipmap/ic_launcher_v${i.n}\""))
        }
        assertEquals("alias واحد بس مفعّل من أول تشغيل", 1, Regex("android:enabled=\"true\"").findAll(manifest).count())
        assertEquals("المشغّل مش على شاشة التطبيقات: الـalias هو اللى عليها", 1 + AppIcons.ALL.size,
            Regex("android.intent.category.LAUNCHER").findAll(manifest).count())
        val activity = Regex("<activity android:name=\"\\.MainActivity\"[^>]*>").find(manifest)?.value ?: ""
        assertTrue("MainActivity لازم تفضل فى المانيفست", activity.isNotEmpty())
        assertFalse("MainActivity مش عليها LAUNCHER", manifest.substringAfter(activity, "").take(200).contains("android.intent.category.LAUNCHER"))
        assertTrue("الأصلية هى أيقونة الـapplication", manifest.contains("android:icon=\"@mipmap/ic_launcher\""))
    }

    @Test fun everyAlternativeShipsItsOwnRealAssets() {
        val densities = listOf("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")
        for (i in AppIcons.ALL) {
            val n = i.n
            val anydpi = File(res, "mipmap-anydpi-v26/ic_launcher_v$n.xml")
            assertTrue("anydpi ناقص v$n", anydpi.isFile)
            val xml = anydpi.readText()
            for (layer in listOf("bg", "fg", "mono")) {
                assertTrue("طبقة $layer ناقصة فى v$n", xml.contains("@drawable/ic_v${n}_$layer"))
                assertTrue("أصل الطبقة $layer ناقص فى v$n", File(res, "drawable-nodpi/ic_v${n}_$layer.png").isFile)
            }
            for (d in densities) {
                val png = File(res, "mipmap-$d/ic_launcher_v$n.png")
                val round = File(res, "mipmap-$d/ic_launcher_v${n}_round.png")
                assertTrue("png ناقص v$n/$d", png.isFile && png.length() > 0)
                assertTrue("round ناقص v$n/$d", round.isFile && round.length() > 0)
            }
        }
    }

    @Test fun catalogLogicHoldsWithoutAndroid() {
        assertEquals("١٠ بدائل", 10, AppIcons.count)
        assertEquals("١١ اسم على اللانشر", 11, AppIcons.ALL_ALIASES.size)
        assertEquals("الأسماء على اللانشر فريدة", AppIcons.ALL_ALIASES.size, AppIcons.ALL_ALIASES.toSet().size)
        assertEquals("أرقام البدائل فريدة", 10, AppIcons.ALL.map { it.n }.toSet().size)
        assertEquals("الأيقونات فريدة", 10, AppIcons.ALL.map { it.mipmap }.toSet().size)
        assertEquals("أيقونات التدوير فريدة", 10, AppIcons.ALL.map { it.round }.toSet().size)
        assertEquals("الأصلية = 0", AppIcons.DEFAULT_ALIAS, AppIcons.aliasOf(AppIcons.DEFAULT))
        assertEquals("رقم بره الكتالوج بيرجع للأصلية", AppIcons.DEFAULT_ALIAS, AppIcons.aliasOf(99))
        assertEquals("اسم الأصلية", "الأصلية", AppIcons.labelOf(AppIcons.DEFAULT))
        assertEquals("اسم رقم بره الكتالوج", "الأصلية", AppIcons.labelOf(99))
        assertNull("0 مش بديل", AppIcons.byN(0))
        assertNull("11 مش بديل", AppIcons.byN(11))
        assertEquals("آخر بديل", "LauncherIcon10", AppIcons.byN(10)?.alias)
        assertEquals("أول بديل", "LauncherIcon1", AppIcons.byN(1)?.alias)
    }
}
