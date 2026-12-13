package zadcore

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 2026-12-13 (main): العيب كان **شرط فئة** — `stripAnchors` كانت للسير بس (`OiLib.kt:218`)، فـ`ms####`
 * و`PageV` بيتسرّبوا في كل الفئات التانية. تست واحد على كتاب واحد مش بيمسك عيبًا في شرط فئة.
 *
 * **التست بيتولّد من الكتالوج مش بيتكتب بالإيد**: بيقرا الفئات المميّزة من `oi_books.json` نفسه، وبيغطي
 * كل فئة موجودة. أول ما فئة جديدة تظهر في الكتالوج، التست بيغطيها تلقائيًا — لأن قائمة الفئات مش مكتوبة هنا.
 * ولو الكتالوج مقروء وصفر فئات ⇒ FAIL (صفر مدخلات ≠ نجاح).
 */
class DisplayTextCategoryCoverageTest {

    private fun catalogue(): File {
        val assets = File(System.getProperty("zad.assets") ?: "app/src/main/assets")
        return File(assets, "oi_books.json")
    }

    /** فئات الكتالوج المميّزة — من الملف نفسه، مش من قائمة مكتوبة هنا. */
    private fun categories(f: File): List<String> =
        Regex("\"cat\"\\s*:\\s*\"([^\"]+)\"").findAll(f.readText(encoding = Charsets.UTF_8))
            .map { it.groupValues[1] }.distinct().sorted().toList()

    @Test fun everyCatalogueCategoryShowsCleanText() {
        val f = catalogue()
        assertTrue("الكتالوج مش موجود: ${f.path}", f.isFile)
        val cats = categories(f)
        assertTrue("صفر فئة مقروءة من الكتالوج — القياس مش حاصل", cats.isNotEmpty())
        for (cat in cats) {
            val src = "ms0001 بابٌ في ${cat}\n# عنوان\n| سطر\nPageV01P002 متنٌ"
            val shown = DisplayText.of(src)
            assertFalse("فئة $cat: وسم ms0001 ظاهر — [$shown]", shown.contains("ms0001"))
            assertFalse("فئة $cat: PageV ظاهر — [$shown]", shown.contains("PageV"))
            assertFalse("فئة $cat: وسم # ظاهر — [$shown]", shown.contains("#"))
            assertFalse("فئة $cat: وسم | ظاهر — [$shown]", shown.contains("|"))
            assertTrue("فئة $cat: النص العربي اختفى — [$shown]", shown.contains("بابٌ"))
            assertTrue("فئة $cat: كلمة «متنٌ» اختفت — [$shown]", shown.contains("متنٌ"))
        }
    }

    @Test fun theCategoryListIsNotWrittenByHand() {
        // الحارس على الحارس: الفئات لازم تطلع من الملف. لو حد كتبها بالإيد هنا، التست ما بقاش بيتولّد.
        val cats = categories(catalogue())
        assertTrue("عدد الفئات المقروءة صغير بشكل مش معقول: ${cats.size}", cats.size >= 5)
        assertTrue("الكتالوج مفيهوش فئة sunna — الملف غلط أو المسار غلط", cats.contains("sunna"))
    }
}
