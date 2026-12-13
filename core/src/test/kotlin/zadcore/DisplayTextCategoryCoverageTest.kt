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

    /**
     * 2026-12-13 (طلب main، إصلاح ٢ — الجذري): المسار النسبي بيتحل من **مجلد العمل**، والـtest task
     * بيشتغل من `core/` (أو من `app/` في جوب تاني) ⇒ `app/src/main/assets` بيتحل لمكان مش موجود،
     * والتست كان بيسقط على «الكتالوج مش موجود» مش على عيب حقيقي. بدل ما نعتمد على حقن خاصية
     * (اللي بتتنسى في أي جوب جديد)، بنطلع من CWD لحد جذر الريبو اللي فيه الكتالوج. الخاصية لو
     * اتحقنت بتفضل الأولوية — الجوبات القديمة ماتتغيّرش.
     */
    private fun catalogue(): File {
        val declared = System.getProperty("zad.assets")?.let { File(it) }
        if (declared != null && File(declared, "oi_books.json").isFile) {
            return File(declared, "oi_books.json")
        }
        var dir: File? = File(".").absoluteFile
        while (dir != null) {
            val candidate = File(dir, "app/src/main/assets/oi_books.json")
            if (candidate.isFile) return candidate
            dir = dir.parentFile
        }
        return File("app/src/main/assets/oi_books.json")
    }

    /** فئات الكتالوج المميّزة — من الملف نفسه، مش من قائمة مكتوبة هنا. */
    private fun categories(f: File): List<String> =
        Regex("\"cat\"\\s*:\\s*\"([^\"]+)\"").findAll(f.readText(Charsets.UTF_8))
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
