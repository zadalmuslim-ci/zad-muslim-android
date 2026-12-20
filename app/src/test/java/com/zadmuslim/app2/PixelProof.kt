/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Bitmap
import org.junit.Assert

/**
 * دليل البكسلات: صورة PNG سليمة الحجم ممكن تكون بيضة سادة وتعدّي كل فحوص الملف.
 * الدليل الحقيقي إن الصورة فيها بكسلات فعلية بألوان مختلفة، ودي الحاجة اللي بتثبت إن الرسم شغال.
 */
object PixelProof {
    fun distinctColors(img: Bitmap, step: Int = 7): Int {
        val seen = HashSet<Int>()
        var y = 0
        while (y < img.height) {
            var x = 0
            while (x < img.width) { seen.add(img.getPixel(x, y)); x += step }
            y += step
        }
        return seen.size
    }

    fun nonWhite(img: Bitmap, step: Int = 7): Int {
        var n = 0
        var y = 0
        while (y < img.height) {
            var x = 0
            while (x < img.width) { if ((img.getPixel(x, y) and 0x00FFFFFF) != 0x00FFFFFF) n++; x += step }
            y += step
        }
        return n
    }

    /** لازم الصورة فيها ألوان كفاية وحبر فعلي — صورة بيضة أو لون واحد بترسب. */
    fun assertHasInk(img: Bitmap, name: String) {
        Assert.assertTrue("$name: مقاس غلط ${img.width}x${img.height}", img.width > 0 && img.height > 0)
        val colors = distinctColors(img)
        Assert.assertTrue("$name: ألوان=$colors — الصورة فاضية أو الرسم مش بيحصل", colors >= 8)
        val ink = nonWhite(img)
        Assert.assertTrue("$name: حبر=$ink — كل البكسلات بيضا", ink > 50)
    }
}
