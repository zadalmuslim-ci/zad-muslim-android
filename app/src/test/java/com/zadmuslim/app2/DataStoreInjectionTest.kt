/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/**
 * 2026-12-14: `DataStore.read` بيقرا من `dir` (filesDir/data) أو من `assetsRef` — الاتنين محتاجين `Context`.
 *  على JVM مفيش `Context`، فكل قراءة كانت بترجع `null`، وكل شاشة محتواها من الشجرة (`surahmap` أولها) كانت
 *  بتبان فاضية، والسبب اتسجل استثناءً في `allowedMissing` بدل ما يتحل.
 *
 *  التست ده بيثبت تلاتة: القراءة بتفشل قبل الحقن · النص المحقون بيرجع بالحرف · وخريطة السورة المشحونة
 *  بتتحل لنفس الشكل اللي الشاشة بترسمه من غير `Context`.
 */
class DataStoreInjectionTest {

    @After fun clean() { DataStore.resetInjected() }

    @Test fun aReadWithoutInjectionFailsOnJvm() {
        DataStore.resetInjected()
        // مفيش `dir`: القراءة بترجع `null` (والسبب متسجل)، مش بترمي على الشاشة.
        assertNull(DataStore.txtG("surah_maps/surah_map_001.json"))
    }

    @Test fun injectedTextComesBackVerbatim() {
        val text = "{\"surah\":1}"
        DataStore.injectTexts(mapOf("surah_maps/surah_map_001.json" to text))
        assertEquals(text, DataStore.txtG("surah_maps/surah_map_001.json"))
        assertEquals(1, DataStore.injectedTexts())
    }

    @Test fun theShippedSurahMapParsesTheWayTheScreenReadsIt() {
        val f = asset("surah_maps/surah_map_001.json") ?: return
        DataStore.injectTexts(mapOf("surah_maps/surah_map_001.json" to f.readText()))
        val map = SurahMap.load(1)
        // فاتحة الكتاب: محور واحد على ١..٧ — نفس اللي `Screens.kt` بيعرضه (`blocks.size`).
        assertEquals(1, map?.blocks?.size)
    }

    /** نفس بحث `ScreenProbeDataTest` عن الأصول: الملف ده بيتشغّل من مجلد الموديول أو من جذر الريبو. */
    private fun asset(name: String): File? {
        var d: File? = File("").absoluteFile
        repeat(4) {
            val f = File(d, "app/src/main/assets/" + name)
            if (f.isFile) return f
            d = d?.parentFile
        }
        val direct = File("src/main/assets/" + name)
        return if (direct.isFile) direct else null
    }
}
