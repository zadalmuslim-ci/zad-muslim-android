/* زاد المسلم — 2026 · استخدام شخصي بحت */
package com.zadmuslim.app2

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * أسد الغابة: الطبعة الكاملة هي الصف الرسمي، والنسخة الجزئية السبعة أجزاء اتشالت من الأصول.
 *
 * كان هنا فحص «السبعة ملفات بتتشحن». اتحوّل ١٠ ديسمبر ٢٠٢٦ بعد ما الكاملة (OpenITI، ملف
 * 0630IbnAthirCizzDin.UsdGhaba.Shamela0023700-ara1) حلت محل الجزئية (ويكي مصدر، ط. الوهبية، ٧ أجزاء من ٣٤):
 * الصف بيشاور على `usdg`، مفيش صف ولا alias بيشاور على `data/asd`، والملفات السبعة مش في الأصول ولا متثبّتة،
 * والحزمة فيها `usdg01` و`usdg_idx`. سبب الشيل: ٨٫٢ ميجا محتوى مفيش صف بيشاور عليه.
 * المصدرين منصوصين فى `assets/LICENSES.txt` سطر الكتاب.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 28, 30, 33, 34])
class AsdShipsTest {
    private lateinit var ctx: Context

    @Before fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
    }

    private fun lib(): OiLib {
        val l = Oi.load(Assets.oi)
        assertNotNull("الكتالوج مش بيتقرأ", l)
        return l!!
    }

    /** ١ — الصف الرسمي: usdg من المكتبة، جزء واحد، ورخصته بتسمّي الطبعتين. */
    @Test fun theRowPointsAtTheFullEdition() {
        val b = lib().book("usdg")
        assertNotNull("مفيش صف usdg في الكتالوج", b)
        assertTrue("اسم الصف مش أسد الغابة: ${b!!.name}", b.name.contains("أسد الغابة"))
        assertEquals("src", "oi", b.src)
        assertEquals("عدد الأجزاء", 1, b.n)
        assertTrue("الرخصة مش بتسمّي الشاملة", b.lic.contains("الشاملة"))
        assertTrue("الرخصة مش بتسمّي ويكي مصدر", b.lic.contains("ويكي مصدر"))
    }

    /** ٢ — مفيش صف ولا alias بيشاور على النسخة الجزئية، وملفاتها مش في الأصول ولا في التثبيت. */
    @Test fun nothingPointsAtThePartialCopyAnyMore() {
        val l = lib()
        val strays = l.books.filter { it.key.contains("data/asd") || it.files.any { f -> f.contains("data/asd/") } }
        assertEquals("صفوف لسه بتشاور على data/asd", emptyList<OiBook>(), strays)
        assertTrue("alias لسه بيشاور على data/asd", l.aliases.keys.none { it.contains("data/asd") })
        for (i in 1..7) {
            val path = "data/asd/asd%02d.js".format(i)
            assertTrue("$path لسه متثبّت في الأصول", !Integrity.VOL_FILES.containsKey(path))
            val shipped = try { ctx.assets.open("vol/$path").close(); true } catch (e: java.io.IOException) { false }
            assertTrue("$path لسه متشحون في الأصول", !shipped)
        }
    }

    /** ٣ — الحزمة فيها المدخلين اللي الصف بيعتمد عليهم. من غير حزمة = غير مقيس، مش PASS. */
    @Test fun thePackCarriesTheFullEdition() {
        val man = try { CorpusPath.manifest() } catch (e: IllegalStateException) { File("zad_corpus.pack") }
        if (!Unmeasured.gate("AsdShipsTest.thePackCarriesTheFullEdition", man, "الحزمة اللي بيتقاس عليها مش موجودة")) return
        val names = man.readLines().mapNotNull { it.split(' ').getOrNull(1) }.toSet()
        assertTrue("الحزمة مش فيها data/oi_lz/usdg01.lzma", names.contains("data/oi_lz/usdg01.lzma"))
        assertTrue("الحزمة مش فيها data/oi_lz/usdg_idx.lzma", names.contains("data/oi_lz/usdg_idx.lzma"))
    }
}
