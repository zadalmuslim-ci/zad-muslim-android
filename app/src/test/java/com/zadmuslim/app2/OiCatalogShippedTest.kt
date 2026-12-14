/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * الكتالوج المشحون لازم **يتحمّل**، والعدد بيطلع من الملف نفسه مش من رقم مكتوب هنا بالإيد.
 *
 * 2026-12-14: `Oi.load` كان بيشترط `cats` و`tibbStrip` في الجذر، والملف المشحون فيه `books` بس — فالقارئ
 * كان بيرجّع `null` لكل نداء في التطبيق، وكل شاشات الكتب بتقول «الكتالوج تلف». التست دي بتحمر لو رجع يرفضه.
 */
class OiCatalogShippedTest {

    private fun repoFile(rel: String): File {
        var d = File("").absoluteFile
        repeat(6) {
            val f = File(d, rel)
            if (f.isFile) return f
            d = d.parentFile ?: d
        }
        throw IllegalStateException("$rel مش موجود من " + File("").absolutePath)
    }

    @Test fun theShippedCatalogueLoadsAndHasBooks() {
        val text = repoFile("app/src/main/assets/oi_books.json").readText()
        val lib = Oi.load(text)
        assertNotNull("الكتالوج المشحون اترفض — `Oi.load` رجّع null على ملف فيه كتب", lib)
        // العدد المتوقّع محسوب من الملف بنفس القاعدة اللي القارئ بيمشي عليها: صف له `key`، وبلا `alias`،
        // ومش `hidden`. مفيش رقم مكتوب بالإيد هنا.
        val root = zadcore.Jx.map(zadcore.Json(text).parse())
        assertNotNull("الملف مش JSON كائن", root)
        val live = (zadcore.Jx.list(root!!["books"]) ?: emptyList<Any?>())
            .mapNotNull { zadcore.Jx.map(it) }
            .count { zadcore.Jx.str(it["alias"]) == null && !(it["hidden"] == true || zadcore.Jx.str(it["hidden"]) == "true") }
        assertTrue("الملف مش فيه كتب حية أصلًا", live > 0)
        assertEquals("عدد الكتب اللي القارئ طلّعه مش عدد الصفوف الحية في الملف", live, lib!!.books.size)
        // التصنيفات مش في الملف: لازم تتشتق من `cat` في الصفوف، ومتكونش فاضية.
        assertTrue("التصنيفات فضلت فاضية — الاشتقاق من `cat` مش شغال", lib.catOrder.isNotEmpty())
        assertEquals("catOrder وcats مش متساويين في الطول — كسر في الفهرس", lib.catOrder.size, lib.cats.size)
        assertTrue("مفيش كتاب في تصنيف معروف", lib.books.all { b -> lib.catOrder.contains(b.cat) })
    }
}
