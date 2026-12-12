/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * تفكيك وسوم ويكي مصدر. البيانات تبقى مطابقة للمصدر، والنص المعروض خالٍ من `{{`.
 * كاناري: احذف سطرًا من `Markers.MAP` أو من `PROPHETS` ⇒ التست المقابل لازم يفشل.
 */
class MarkersTest {

    @Test fun muhammadGetsSalah() {
        assertEquals("قال النبي صلى الله عليه وسلم", Markers.resolve("قال النبي {{صل}}"))
        assertEquals("قال رسول الله صلى الله عليه وسلم", Markers.resolve("قال رسول الله {{صل}}"))
        assertEquals("قال صلى الله عليه وسلم", Markers.resolve("قال {{صل}}"))            // «قال» ليست اسم نبي
        assertEquals("وقوله صلى الله عليه وسلم", Markers.resolve("وقوله {{صل}}"))         // «قوله» كذلك
    }

    @Test fun otherProphetGetsSalam() {
        // الموضع الحقيقي الوحيد في الشجرة: قصص الأنبياء، قصة قتيل بني إسرائيل
        assertEquals("إلى رسول الله موسى عليه السلام.",
            Markers.resolve("إلى رسول الله موسى {{صل}}."))
        assertEquals("قال عيسى عليه السلام", Markers.resolve("قال عيسى {{صل}}"))
        assertEquals("عن إبراهيم عليه السلام", Markers.resolve("عن إبراهيم {{صل}}"))
    }

    @Test fun basmalaAndNathr() {
        assertEquals("بسم الله الرحمن الرحيم", Markers.resolve("{{بسملة}}"))
        assertEquals("", Markers.resolve("{{نثر}}"))
        assertEquals("نص\n\nنص", Markers.resolve("نص\n{{نثر}}\nنص"))
    }

    @Test fun unknownMarkerIsKeptAndNeverDropped() {
        assertEquals("{{تصنيف}}", Markers.resolve("{{تصنيف}}"))
        assertEquals("نص {{غير}} نص", Markers.resolve("نص {{غير}} نص"))
    }

    @Test fun sectionIsResolvedWhole() {
        val s = Markers.resolve(BookSection("باب {{صل}}", "قال {{صل}} كذا"))
        assertEquals("باب صلى الله عليه وسلم", s.title)
        assertEquals("قال صلى الله عليه وسلم كذا", s.text)
    }

    @Test fun countersMatchTheMeasuredBaseline() {
        // مقيس على الشجرة المشحونة ١٢ ديسمبر ٢٠٢٦ — أي زيادة معناها كتاب دخل بوسوم غير مفكوكة
        var salah = 0; var basmala = 0; var nathr = 0
        for (f in assetBooks()) {
            val t = f.readText()
            val m = Markers.markersIn(t)
            salah += m["صل"] ?: 0; basmala += m["بسملة"] ?: 0; nathr += m["نثر"] ?: 0
        }
        assertEquals("عدّاد {{صل}}", 724, salah)
        assertEquals("عدّاد {{بسملة}}", 2, basmala)
        assertEquals("عدّاد {{نثر}}", 2, nathr)
    }

    @Test fun noMarkerSurvivesResolutionInAnyBookFile() {
        var checked = 0
        for (f in assetBooks()) {
            val t = f.readText()
            val resolved = Markers.resolve(t)
            assertFalse("وسم بقي بعد التفكيك في " + f.name, resolved.contains("{{"))
            checked++
        }
        assertTrue("لم يُفحص أي ملف", checked > 0)
    }

    /** كل ملفات الكتب النصية المشحونة (`.js` في vol/data). ملفات `.lzma` تُفكّ في مسارها الخاص. */
    private fun assetBooks(): List<File> {
        val roots = listOf(File("src/main/assets/vol/data"), File("src/main/assets/data"))
        return roots.filter { it.isDirectory }.flatMap { r ->
            (r.listFiles() ?: emptyArray()).filter { it.isFile && it.name.endsWith(".js") }
        }
    }
}
