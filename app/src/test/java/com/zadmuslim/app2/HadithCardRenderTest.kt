/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * «٤٢/٤٢»: كل حديث في الأربعين النووية المشحونة بيطلع بطاقة فعلًا — مش ٤١ ولا صورة فاضية.
 * والعدد من الملف نفسه، والنص حرفي من الملف (صفر نص مكتوب بالإيد).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HadithCardRenderTest {

    private lateinit var ctx: android.content.Context

    @Before fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
    }

    @Test fun theFileCarriesFortyTwoHadith() {
        val all = HadithCardGenerator.all(ctx)
        assertEquals("عدد الأحاديث المشحونة", 42, all.size)
        assertTrue("حديث بلا نص", all.all { it.text.length > 20 })
        assertEquals("ترقيم مش متسلسل", (1..42).toList(), all.map { it.n })
    }

    @Test fun everyHadithRendersACardWithInk() {
        val all = HadithCardGenerator.all(ctx)
        var ok = 0
        val failed = ArrayList<String>()
        for (h in all) {
            when (val r = HadithCardGenerator.render(ctx, h)) {
                is CardResult.Ok -> {
                    val bmp = r.bitmap
                    // حبر: نعدّ بكسلات مش بلون الأرضية — صورة فاضية مش بطاقة.
                    var ink = 0
                    var y = 0
                    while (y < bmp.height) {
                        var x = 0
                        while (x < bmp.width) {
                            if (bmp.getPixel(x, y) != Color.rgb(0xF7, 0xF1, 0xE3)) ink++
                            x += 7
                        }
                        y += 7
                    }
                    if (ink < 50) failed.add("الحديث " + h.n + ": بلا حبر (" + ink + ")") else ok++
                }
                is CardResult.Failed -> failed.add("الحديث " + h.n + ": " + r.reason)
            }
        }
        assertTrue("بطاقات ما طلعتش:\n" + failed.joinToString("\n"), failed.isEmpty())
        assertEquals("٤٢/٤٢", 42, ok)
    }

    @Test fun theCaptionNamesTheBookAndTheNumber() {
        val h = HadithCardGenerator.Hadith(7, "نص")
        // 2026-12-22 (قرار main بعد عرض الأدلة): البادئة «زاد المسلم · » صح، والتست هو الغلط.
        // ١) التست والكود اتولّدوا في نفس الكوميت aec486d (2026-12-20 23:24، «بطاقات الحديث ٤٢»)
        //    ومتناقضين من أول يوم — يعني التست عمره ما كان أخضر، وده مش سلوك اتغيّر بعدين.
        // ٢) الكود هو السلوك المقصود: نص المشاركة لازم يقول «زاد المسلم»، والبادئة هي اللي بتعمله
        //    (HadithCardGenerator.kt:81).
        // ٣) شيل البادئة = تغيير نص بيشوفه المستخدم من غير ما يطلبه — مش قرار وكيل.
        assertEquals("زاد المسلم · " + HadithCardGenerator.BOOK + " · الحديث " + ar(7),
            HadithCardGenerator.caption(h))
    }
}
