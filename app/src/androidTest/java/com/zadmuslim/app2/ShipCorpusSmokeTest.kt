/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * بوابة التسليم الحقيقية: **الـAPK المسلَّم نفسه** (`-Pzad.testBuildType=ship`) + حزمة المحتوى الحقيقية.
 *
 * المشكلة اللي البوابة دي اتولدت منها: نسخة `ship` بتشيل الكوربس **بره** الـAPK بقرار M3، والبوابة
 * القديمة كانت بتقيس وجود الملف جوّه الـAPK. ولما الملف مش جوّه، التطبيق بيفتح **فاضي** — الرئيسية
 * والمصحف والأذكار `NOT_FOUND`. فالبوابة الجديدة ما بتسألش «الملف فين»، بتسأل **«التطبيق بيشتغل بعد
 * الاستيراد ولا لأ»**.
 *
 * اللي بيتقاس (والرسالة بتطبع الأرقام):
 *  1. الاستيراد بيمرّ من **نفس الكود اللي بيشتغل من منتقي الملفات** ([CorpusImport.import] على `content://`).
 *  2. `Packs.corpusReady` = true — والختم الموقّع هو اللي بيخليها true، فالباك بلا ختم ما بيعدّيش.
 *  3. الملف المستورد **١١٨٬٠٤٣٬٩٣٩ بايت** بالظبط.
 *  4. **كتب المكتبة > ٠** من `OiLib.load` على الفهرس المشحون — رقم بالحرف، مش «أكبر من صفر».
 *  5. شاشة الاستيراد بتختفي بعد النجاح (مفيش `import_button`).
 *
 * **زرار «بعدين» مش نجاح:** التيست ما بيدوسوش، ولو حد داسه المكتبة بتفضل فاضية والتيست بيفشل عند (٤).
 */
@RunWith(AndroidJUnit4::class)
class ShipCorpusSmokeTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun importedCorpusTurnsIntoRealContent() {
        val path = InstrumentationRegistry.getArguments().getString("packPath") ?: "/sdcard/Download/zad_corpus.pack"
        val f = File(path)
        assertTrue("الباك مش على الجهاز: $path", f.isFile)
        assertEquals("حجم الباك على الجهاز", CorpusImport.BYTES, f.length())

        val uri = Uri.parse("content://com.zadmuslim.app2.testpack/pack?path=" + Uri.encode(path))
        rule.activity.runOnUiThread { CorpusImport.import(ctx, uri) }

        val t0 = System.currentTimeMillis()
        while (!Packs.corpusReady && System.currentTimeMillis() - t0 < 240_000) Thread.sleep(1_000)
        println("SHIP_SMOKE corpusReady=" + Packs.corpusReady + " message=" + (CorpusImport.message ?: "-"))
        assertTrue("الاستيراد ما خلصش: " + (CorpusImport.message ?: "بلا رسالة"), Packs.corpusReady)

        val copied = Packs.corpusFile(ctx)
        assertEquals("بايتات الملف المستورد", CorpusImport.BYTES, copied.length())

        val js = assetText(ctx, "oi_index.js", false) ?: ""
        assertTrue("فهرس المكتبة المشحون فاضي", js.isNotBlank())
        val lib = OiLib.load(js)
        val books = lib?.books?.size ?: 0
        val cats = lib?.cats?.size ?: 0
        println("SHIP_SMOKE books=$books cats=$cats")

        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("import_button").fetchSemanticsNodes().isEmpty() }
        println("SHIP_SMOKE importScreen=gone")
        assertTrue("كتب المكتبة = $books — المحتوى مش متاح بعد الاستيراد", books > 0)
    }
}
