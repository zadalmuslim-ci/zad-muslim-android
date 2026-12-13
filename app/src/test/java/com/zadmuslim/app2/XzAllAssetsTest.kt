/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.test.core.app.ApplicationProvider
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * عقد الفك: **كل** أصل نصي مشحون `.xz` لازم يفك لنفس بايتاته الأصلية — ٢٢٧ من ٢٢٧، مش عيّنة.
 *
 * المانيفست `assets/xz_manifest.manifest` بيكتبه `tools/xz_assets.py` وقت البناء: مسار · الحجم ·
 * sha256 للبايتات **قبل** الضغط. التست بيمشي عليه سطرًا سطرًا وبيفشل عند أول أصل بيرجع مختلفًا.
 *
 * لو أصل واحد فشل، الپاتش كله يترجع: أصل نصي بلا قارئ = شاشة فاضية، وأصول القرآن والأذكار بينها.
 */
@RunWith(RobolectricTestRunner::class)
class XzAllAssetsTest {

    private fun sha256(b: ByteArray): String {
        val d = MessageDigest.getInstance("SHA-256").digest(b)
        val sb = StringBuilder(d.size * 2)
        for (x in d) sb.append(String.format("%02x", x))
        return sb.toString()
    }

    @Test
    fun everyXzAssetDecompressesToItsOriginalBytes() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val manifest = AssetIo.open(ctx, "xz_manifest.manifest").use { it.readBytes().toString(Charsets.UTF_8) }
        var checked = 0
        val bad = ArrayList<String>()
        for (line in manifest.lineSequence()) {
            if (line.isBlank() || line.startsWith("#")) continue
            val parts = line.split('\t')
            if (parts.size != 3) { bad.add("سطر مش مفهوم: $line"); continue }
            val (path, size, sha) = parts
            val bytes = try {
                AssetIo.open(ctx, path).use { it.readBytes() }
            } catch (e: Throwable) {
                bad.add("$path: فك فشل (${e.javaClass.simpleName})"); continue
            }
            if (bytes.size.toLong() != size.toLong()) bad.add("$path: الحجم ${bytes.size} ≠ $size")
            else if (sha256(bytes) != sha) bad.add("$path: البصمة مختلفة")
            checked++
        }
        assertTrue("المانيفست فاضي أو مش موجود", checked > 0)
        assertTrue("أصول فشلت: ${bad.size} من $checked\n" + bad.take(10).joinToString("\n"), bad.isEmpty())
        println("XZ-ASSETS: $checked/$checked فكّت مطابقة")
    }
}
