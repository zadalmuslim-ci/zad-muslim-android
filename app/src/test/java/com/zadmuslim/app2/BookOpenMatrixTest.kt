/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * 2026-12-11: مصفوفة «الكتاب بيفتح ولا لأ».
 *
 * كل البوابات بتعدّ ملفات وبصمات؛ مفيش بوابة بتعدّ الحاجة اللي المستخدم بيسأل عنها: دوست على
 * الكتاب، فتح ولا لأ؟ التست ده بيمشي مسار القراءة الحقيقي لكل مفتاح ظاهر في الكتالوج ويكتب صف:
 * `key · visible · layer · bytes · opens · reason`، ويحفظه في `build/test-out/book_open_matrix.tsv`
 * عشان يتقرا كـartifact في كل رن.
 *
 * القياس من الحزم المشحونة نفسها بعد `Packs.init` — مش من خرايط البصمات. `readableNow` بتقول
 * «موجود» من البصمة، وده اللي ضحّك على شاشة التفسير مع البغوي.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class BookOpenMatrixTest {

    private val catalogue = File("src/main/assets/oi_books.json")

    @Test fun everyVisibleBookSaysWhetherItOpens() {
        assertTrue("الكتالوج مش موجود: " + catalogue.absolutePath, catalogue.isFile)
        val ctx = RuntimeEnvironment.getApplication()
        Packs.init(ctx)
        // نفس التسليك اللي MainActivity بيعمله — التست لازم يمشي نفس مسار الشاشة، مش مسار أسهل.
        BookPack.assetLoader = { p -> assetText(ctx, p, preferVol = true) }
        BookPack.assetBytesLoader = { p -> assetBytes(ctx, p, preferVol = true) }

        val rows = BookOpenMatrix.measure(catalogue.readText(Charsets.UTF_8))
        assertTrue("الكتالوج فاضي — القياس أعمى", rows.isNotEmpty())

        val out = File("build/test-out/book_open_matrix.tsv")
        out.parentFile?.mkdirs()
        out.writeText(BookOpenMatrix.toTsv(rows), Charsets.UTF_8)

        val opens = rows.count { it.opens == "Y" }
        val no = rows.count { it.opens == "N" }
        val unknown = rows.count { it.opens == "?" }
        println("BOOK_OPEN_MATRIX rows=${rows.size} opens=$opens closed=$no unmeasured=$unknown out=" + out.absolutePath)
        assertTrue("مفيش كتاب واحد فتح — القياس مش بيقيس", opens > 0)
    }
}
