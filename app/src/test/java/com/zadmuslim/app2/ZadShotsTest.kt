/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * لقطات حقيقية بكسلات من التطبيق نفسه (Robolectric NATIVE): بترسم decorView فى Bitmap،
 * فبتشوف الخطوط والألوان والأحجام والمسافات الحقيقية — مش هندسة بس.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class ZadShotsTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String) {
        rule.waitForIdle()
        val a: Activity = rule.activity
        val root = a.window.decorView
        if (root.width == 0 || root.height == 0) {
            root.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(822, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(1782, android.view.View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, 822, 1782)
        }
        val w = if (root.width > 0) root.width else 822
        val h = if (root.height > 0) root.height else 1782
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        val out = File("/tmp/shots/$name.png")
        out.parentFile?.mkdirs()
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT=$name ${w}x${h} bytes=${out.length()}")
        assertTrue("shot $name empty", out.length() > 2000)
    }

    @Test fun captureRealScreens() {
        // 2026-12-12: ١٥ ثانية مش كفاية على runner بارد — الإقلاع بيفتح الباكات ويقرا الأصول.
        // الانتظار على شرط حقيقي (ready أو loadFailed) بميزانية ١٨٠ ثانية، والرسالة بتفرّق
        // بين «مهلة خلصت والمحتوى لسه بيحمّل» و«المحتوى فشل فعلًا» — قبل كده الاتنين كانوا
        // بيطلعوا نفس الرسالة وضيّعوا سبب الفشل.
        rule.waitUntil(180_000) { Data.ready.value || Data.loadFailed.value }
        assertTrue(
            "content load failed: ready=" + Data.ready.value + " loadFailed=" + Data.loadFailed.value +
                " failedFiles=" + Data.failedFiles.value + " errors=" + ErrLog.snapshot().takeLast(3),
            Data.ready.value)
        CorpusImport.skipped = true
        try { rule.waitUntil(10_000) { Packs.ready } } catch (e: Throwable) { }
        // اختيارى: /tmp/shotsel.txt فيه سطور "dir:screen" — لو موجود بنصوّر المطلوب بس
        val selFile = File("/tmp/shotsel.txt")
        val sel: List<Pair<String, String>>? = if (selFile.exists())
            selFile.readLines().map { it.trim() }.filter { it.contains(":") }
                .map { it.substringBefore(":") to it.substringAfter(":") }
        else null
        if (sel != null) {
            var cur = ""
            for ((dir, idRaw) in sel) {
                val skinRaw = idRaw.substringAfter("#", "")
                mushafSkinOverride = skinRaw.toIntOrNull() ?: -1
                val id = idRaw.substringBefore("#").substringBefore("@")
                val arg = idRaw.substringBefore("#").substringAfter("@", "1").toIntOrNull() ?: 1
                if (dir != cur) { ZadIdentity.select(dir); cur = dir; rule.waitForIdle() }
                Nav.target = null
                rule.waitForIdle()
                Nav.go(id, arg)
                rule.waitForIdle()
                shot("dir${dir}_${id}_${arg}_s" + (if (mushafSkinOverride >= 0) mushafSkinOverride.toString() else "auto"))
            }
            mushafSkinOverride = -1
            ZadIdentity.select("A")
            return
        }
        for (dir in listOf("A", "B", "C")) {
            ZadIdentity.select(dir)
            rule.waitForIdle()
            shot("dir${dir}_home")
            for (id in listOf("settings", "quran", "mushaf", "library", "tools")) {
                Nav.target = null
                Nav.go(id, 1)
                rule.waitForIdle()
                shot("dir${dir}_$id")
            }
        }
        ZadIdentity.select("A")
    }
}
