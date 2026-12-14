/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * مفتاح المجلد لازم يميّز المجلد. سير أعلام النبلاء (ojc · ٢٣ مجلد) كان كل ملفاته بتخزّن `DB.oi["ojc"]`
 * المجرّد، والقارئ بيطلب `ojc1..ojc23`، فالمجلدات الـ٢٣ كلها كانت بترجع فاضي والكتاب ظاهر في المكتبة.
 * التست بيقفل الحالتين: المفتاح المجرّد يترصد بسببه، والمفتاح المميّز يعدّي.
 */
class OiKeyDistinctTest {

    private fun book(key: String, n: Int) =
        OiBook(key = key, cat = "tarajim", name = "سير أعلام النبلاء", note = "", flag = "", lic = "", n = n, idxGroup = null)

    @Test
    fun bareKeyInMultiVolumeBookIsFaultedForEveryVolume() {
        val b = book("ojc", 23)
        for (vol in 1..23) {
            val js = """DB.oi=window.DB.oi||{};DB.oi["ojc"]=[["مقدمة","نص"]];"""
            val why = OiPaths.keyFault(b, vol, js)
            assertEquals("المجلد $vol لازم يترصد", "key_not_distinct:ojc", why)
            // والمفتاح اللي القارئ بيدوّر عليه مش موجود في الملف
            assertTrue("ojc$vol مش موجود في الملف المجرّد", !js.contains("oi[\"ojc$vol\"]"))
        }
    }

    @Test
    fun distinctKeyPassesForEveryVolume() {
        val b = book("ojc", 23)
        for (vol in 1..23) {
            val js = """DB.oi=window.DB.oi||{};DB.oi["ojc$vol"]=[["مقدمة","نص"]];"""
            assertNull("المجلد $vol مميّز ولازم يعدّي", OiPaths.keyFault(b, vol, js))
            assertTrue("ojc$vol موجود", js.contains("oi[\"ojc$vol\"]"))
        }
    }

    @Test
    fun singleVolumeBookMayKeepBareKey() {
        val b = book("z150", 1)
        val js = """DB.oi=window.DB.oi||{};DB.oi["z150"]=[["باب","نص"]];"""
        assertNull("مجلد واحد مسموح له بالمجرّد — القارئ بيقبله", OiPaths.keyFault(b, 1, js))
        assertTrue("z1501 أو z150", OiPaths.dbKeys(b, 1).contains("z150"))
    }

    @Test
    fun multiVolumeDbKeysNeverOffersTheBareKey() {
        val b = book("ojc", 23)
        for (vol in 1..23) {
            val keys = OiPaths.dbKeys(b, vol)
            assertEquals("مفتاح واحد بس للمتعدد", 1, keys.size)
            assertEquals("ojc$vol", keys[0])
        }
    }
}
