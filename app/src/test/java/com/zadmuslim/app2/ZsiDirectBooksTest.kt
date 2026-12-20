/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * **٣٣ كتابًا من ٣٠٤ كانوا بيرجعوا «كتاب غير مسمّى» في البحث.**
 *
 * السبب: `ZsiBooks.entry` كان بيسأل `Oi.sections` (مسار `data/oi_lz/<الاسم>.lzma`) على كل الكتب، والكتاب
 * اللي `src = direct` ملفه مش lzma ⇒ `null` ⇒ `byPrefix` بيكمّل ⇒ `null`.
 * القارئ المباشر ([Direct]) كان شغال — **النداء كان ناقص، مش القارئ**.
 *
 * التست بيمسك النوع ده كله: **كل كتاب `direct` في الكتالوج لازم يفتح من مسار البحث**، والعدد من
 * الكتالوج نفسه — مش رقم مكتوب هنا.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class ZsiDirectBooksTest {

    @Test fun everyDirectBookOpensThroughTheSearchPath() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        Packs.init(app)
        // نفس إعداد `DumpDirectTest`: الحزم v2 في الـJVM (الـv3 مختومة بمفتاح الجهاز).
        BookPack.newReader = TestPacks.open(File(TestPaths.asset("oi_new6.pack").path), "oi_new6")
        BookPack.fatawaReader = TestPacks.open(File(TestPaths.asset("fatawa_plain.pack").path), "fatawa_plain")
        BookPack.rootLoader = { p ->
            try { AssetIo.open(app, p).readBytes().toString(Charsets.UTF_8) } catch (e: Exception) { null }
        }
        BookPack.assetLoader = { p ->
            try { AssetIo.open(app, p).readBytes().toString(Charsets.UTF_8) } catch (e: Exception) { null }
        }
        val lib = Oi.load(File("src/main/assets/oi_books.json").readText())!!
        ZsiBooks.ensure(lib, "")

        val direct = lib.books.filter { it.src == "direct" && it.shape != "group" }
        assertTrue("فيه كتب مباشرة في الكتالوج", direct.isNotEmpty())

        // **الفشل بالأسماء**، مش بكلمة: أي كتاب مباشر بيرجع null من مسار البحث.
        val broken = direct.filter { ZsiBooks.entry(it.key) == null }.map { it.key }
        assertEquals("كتب مباشرة مش بتفتح من البحث (" + broken.size + " من " + direct.size + ")", emptyList<String>(), broken)

        // ورقم مقيس بيطلع في اللوج، عشان العدد يبقى معروف مش موعود.
        val omda = ZsiBooks.entry("omda")
        println("ZSIDIRECT omda sections=" + (omda?.parts?.size ?: -1))
        assertTrue("omda بيفتح", omda != null)
        assertTrue("omda فيه أقسام", (omda?.parts?.size ?: 0) > 0)
    }
}
