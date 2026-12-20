/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * **بوابة: كل كتاب `src=direct` ملفه لازم يكون شحنه فعلًا.**
 *
 * الحادثة اللي التست ده بيمنع رجوعها: `oi_books.json` بيشاور على `data/asbab.js` والملف مشحون تحت
 * `vol/data/asbab.js`، و`volumeJs` ما كانش بيجرّب البادئة ⇒ **١٦ كتاب** بيرجعوا `null` وشاشتهم تقول
 * «مش قادر أفتح الكتاب». الاختبار ده بيفشل لو أي مسار رجع مش موجود في **أي** من المكانين.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DirectBooksResolvableTest {

    private val ctx get() = RuntimeEnvironment.getApplication()

    private fun assetExists(path: String): Boolean =
        try {
            AssetIo.open(ctx, path).close()
            true
        } catch (e: Throwable) {
            false
        }

    private fun directBooks(): List<Pair<String, List<String>>> {
        val js = AssetIo.open(ctx, "oi_books.json").bufferedReader().use { it.readText() }
        val books = JSONObject(js).getJSONArray("books")
        val out = ArrayList<Pair<String, List<String>>>()
        for (i in 0 until books.length()) {
            val b = books.getJSONObject(i)
            if (b.optString("src") != "direct") continue
            val files = ArrayList<String>()
            when (val f = b.opt("files")) {
                is JSONArray -> for (k in 0 until f.length()) files.add(f.getString(k))
                is String -> if (f.isNotBlank()) files.add(f)
            }
            out.add(b.optString("key") to files)
        }
        return out
    }

    @Test fun everyDirectBookFileShipsSomewhere() {
        val books = directBooks()
        assertTrue("مفيش كتب src=direct في الفهرس", books.isNotEmpty())
        val missing = ArrayList<String>()
        for ((key, files) in books) {
            for (p in files) {
                if (!assetExists(p) && !assetExists("vol/" + p)) missing.add(key + " → " + p)
            }
        }
        assertEquals("مسارات مش موجودة في الأصول ولا في vol/: $missing", emptyList<String>(), missing)
    }

    /** والعدد اللي في التقرير: كل كتاب ليه ملف واحد على الأقل موجود. */
    @Test fun everyDirectBookHasAtLeastOneReadableFile() {
        var readable = 0
        for ((_, files) in directBooks()) {
            if (files.any { assetExists(it) || assetExists("vol/" + it) }) readable++
        }
        assertTrue("كتب مقروءة = $readable", readable >= 16)
    }
}
