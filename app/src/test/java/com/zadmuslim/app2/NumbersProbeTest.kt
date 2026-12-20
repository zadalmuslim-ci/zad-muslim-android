/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * عدّاد للأرقام اللي محتاجة تشغيل — بيطبع سطور `NUM <key>=<value>` في اللوج، و`tools/numbers.py` بيقراها.
 * مفيش رقم مكتوب هنا: كل سطر نتيجة نداء وقت التشغيل.
 * القاعدة: أي عدّاد بيرمي استثناء بيطبع `NUM <key>=UNMEASURED <السبب>` — مش صفر ومش نجاح.
 * التشغيل: gradle :app:testDebugUnitTest --tests '*NumbersProbeTest*'
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NumbersProbeTest {

    private fun num(key: String, f: () -> Any?) {
        val v = try { f()?.toString() ?: "UNMEASURED no value" } catch (t: Throwable) {
            "UNMEASURED " + t.javaClass.simpleName + ": " + (t.message ?: "").replace('\n', ' ').take(120)
        }
        println("NUM $key=$v")
    }

    @Test
    fun numbers() {
        val ctx = RuntimeEnvironment.getApplication()
        num("integrity_files") { Integrity.FILES.size }
        num("integrity_vol_files") { Integrity.VOL_FILES.size }
        num("themes") { Themes22.SPEC.size }
        num("screens") { Registry.all().size }
        num("library_books") {
            val js = AssetIo.open(ctx, "oi_books.json").bufferedReader().use { it.readText() }
            Oi.load(js)?.books?.size ?: throw IllegalStateException("Oi.load returned null")
        }
        num("catalog_rows") {
            val js = AssetIo.open(ctx, "oi_books.json").bufferedReader().use { it.readText() }
            val root = zadcore.Json(js).parse() as? Map<*, *> ?: throw IllegalStateException("not an object")
            (root["books"] as? List<*>)?.size ?: throw IllegalStateException("no books[]")
        }
        num("apk_bytes") { java.io.File(ctx.applicationInfo.sourceDir).length() }
    }
}
