/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.security.MessageDigest

/**
 * 2026-12-13: المسار اللي بيقول «الأصل مش موجود في الـAPK».
 *
 * `Guard.restoreStreaming` بترجّع ١ (sourceMissing) لما `assetOpen(name)` ترجّع null، وده اللي بيخلّي
 * `oi_search.idx.gz` يوصل للمستخدم كـ«غير قابل للإصلاح» في ٦١ تست. `assetOpen` بتجرّب
 * `AssetPaths.variants(name, preferVol = true)` واحد ورا التاني وتبلع الاستثناء.
 *
 * التست ده بيعيد نفس النداء بالحرف — نفس الـvariants، نفس `AssetManager` — وبيطبع **أي variant بيرمي
 * وبأي استثناء**، وبيتحقق إن الأصل اللي بيفتح مطابق للـpin بالحجم والبصمة. فلو الفشل من الـAssetManager
 * في Robolectric، اللوج بيقولها بالسطر؛ ولو الأصل نفسه مش مطابق، اللوج بيقول الحجم والبصمة.
 */
@RunWith(RobolectricTestRunner::class)
class AssetSourceProbeTest {

    private fun probe(name: String, exp: Pair<String, Long>): String? {
        val am = RuntimeEnvironment.getApplication().assets
        val variants = AssetPaths.variants(name, preferVol = true)
        println("ASSET_PROBE name=$name variants=$variants pin=${exp.first.take(12)}/${exp.second}")
        var stream: java.io.InputStream? = null
        var used: String? = null
        for (v in variants) {
            val r = runCatching { am.open(v) }
            val e = r.exceptionOrNull()
            println("ASSET_PROBE   try $v -> " + (if (e == null) "OPEN" else "THROW " + e.javaClass.name + ": " + e.message))
            if (e == null) { stream = r.getOrNull(); used = v; break }
        }
        if (stream == null) return "$name: none of $variants opens from the APK"
        stream.use { ins ->
            val md = MessageDigest.getInstance("SHA-256")
            var total = 0L
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = ins.read(buf)
                if (n < 0) break
                md.update(buf, 0, n); total += n
                if (total > exp.second) break
            }
            val sha = md.digest().joinToString("") { "%02x".format(it) }
            println("ASSET_PROBE   via=$used size=$total pin=${exp.second} sha=${sha.take(12)}")
            if (total != exp.second || sha != exp.first) {
                return "$name via $used: size=$total (pin ${exp.second}), sha=${sha.take(12)} (pin ${exp.first.take(12)})"
            }
        }
        return null
    }

    /** الأصول اللي التستات الفاشلة بتسمّيها، بنفس الطريقة اللي طبقة الإصلاح بتفتحها بيها. */
    @Test fun theAssetsTheRepairLayerComplainsAboutOpenAndMatchTheirPins() {
        val names = listOf("oi_search.idx.gz", "oi_search.stamp", "keys.bin", "cities.js")
        val bad = ArrayList<String>()
        for (n in names) {
            val exp = Integrity.FILES[n]
            if (exp == null) { bad.add("$n: not in Integrity.FILES"); continue }
            probe(n, exp)?.let { bad.add(it) }
        }
        assertTrue("الأصول المشحونة لازم تفتح من الـAPK بنفس مسار الإصلاح: $bad", bad.isEmpty())
    }
}
