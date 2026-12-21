/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 2026-12-21 (طلب main): **قياس، مش تعديل.** القارئ بيتسأل عن الكتب اللي فهرسها مشحون،
 * والرقم بيتقارن بعدد أقسام **المتن** نفسه (المصدر اللي `ownVolumes` بيبني منه).
 *
 * التست **ما بيفشلش** لو القارئ رجّع أقل من الفهرس المشحون — بيسجّل الرقم ويطبع.
 * الفشل الوحيد: كتاب **صفر أبواب** (ده معنى «بيفتح بلا فهرس»).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class OiIndexReadingTest {
    private val keys = listOf("ojc", "olr", "ola", "ole", "olq", "oumd", "x059", "bagh01", "olf01", "oja01")

    @Before fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
        BookPack.assetBytesLoader = { p ->
            var out: ByteArray? = null
            for (c in listOf(p, "vol/" + p)) {
                out = runCatching { ctx.assets.open(c).use { it.readBytes() } }.getOrNull()
                if (out != null) break
            }
            out
        }
    }

    private fun decodeAsset(path: String): String? =
        runCatching {
            RuntimeEnvironment.getApplication().assets.open(path).use { s ->
                val r = LazyData.decode(s.readBytes())
                if (r is LazyData.Result.Ok) String(r.bytes, Charsets.UTF_8) else null
            }
        }.getOrNull()

    @Test fun everyBookWithAShippedIndexOpensWithChapters() {
        val blind = ArrayList<String>()
        val report = ArrayList<String>()
        for (k in keys) {
            val book = OiBook(key = k, cat = "hist", name = k, note = "", flag = "", lic = "", n = 1, idxGroup = null)
            val vols = Oi.volumes(book, "")
            val chapters = vols?.sumOf { it.secs.size } ?: 0
            // المتن: أقسام الجزء الأول زي ما القارئ بيقراها.
            val matn = Oi.sections(book, 1)?.size ?: 0
            val idxRaw = decodeAsset("vol/data/oi_lz/" + k + "_idx.lzma")
            val idxSections = idxRaw?.let { raw ->
                val root = runCatching { zadcore.DataJs.parse(raw, "oiIdx[\"" + k + "\"]") }.getOrNull()
                (root as? List<*>)?.sumOf { v ->
                    ((v as? Map<*, *>)?.get("secs") as? List<*>)?.size ?: 0
                } ?: 0
            } ?: 0
            report.add("$k: أبواب_القارئ=$chapters · أقسام_المتن=$matn · أقسام_الفهرس_المشحون=$idxSections")
            if (chapters == 0) blind.add(k)
        }
        println("OI_INDEX " + report.joinToString(" | "))
        assertTrue("كتب بتفتح بلا أي باب: " + blind.joinToString(", "), blind.isEmpty())
    }
}
