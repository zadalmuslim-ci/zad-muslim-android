/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2026-12-14 (قرار main): القارئ مايرجّعش `emptyList()` وهو مش قادر يقرأ.
 *
 * التست ده بيثبت الشرط اللي اتفقنا عليه: مجلد مش مقروء ⇒ استثناء باسم المجلد، مش صفر صامت.
 * قبل التغيير ده `Hisn.chapters()` كانت بترجّع قائمة فاضية من أربع مسارات، وخمس تستات
 * و`expected:139 but was:0` بلا سبب كانوا كلهم عَرَض لنفس الصمت.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReaderFailsLoudlyTest {

    /** `Hisn` كائن مفرد وبيخزّن آخر نتيجة في `cached`؛ لازم يتفضّى عشان نختبر مسار القراءة. */
    private fun clearCache(target: Any, field: String) {
        val f = target.javaClass.getDeclaredField(field)
        f.isAccessible = true
        f.set(target, null)
    }

    @Test fun unreadableVolumeThrowsWithItsName() {
        val hadReader = BookPack.reader
        BookPack.reader = null
        clearCache(Hisn, "cached")
        try {
            val thrown = try {
                Hisn.chapters()
                null
            } catch (e: IllegalStateException) {
                e
            }
            assertTrue("مجلد مش مقروء لازم يرمي، مش يرجّع قائمة فاضية", thrown != null)
            val msg = thrown!!.message ?: ""
            assertTrue("الرسالة لازم تسمّي المجلد اللي دوّر عليه: $msg", msg.contains("data/hisn106.js"))
        } finally {
            BookPack.reader = hadReader
            clearCache(Hisn, "cached")
        }
    }
}
