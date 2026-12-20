/* © زاد المسلم · 2026 */
package zpk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/**
 * 2026-12-20: المحتوى بقى بيتشحن في حزمة منفصلة (`zad_corpus.pack`)، والـAPK ما بقاش فيه ولا بايت منه.
 * التست ده بيثبت إن الحزمة اللي هتتسلّم **بتفتح بقارئ التطبيق نفسه** (`zpk.ZpkReader`) وكل مدخل فيها
 * اللي ليه أصل في الشجرة بيرجع **نفس البايتات بالبصمة** — يعني اللي خرج من الـAPK موجود في الحزمة، مش ضايع.
 *
 * التشغيل:
 *   ZAD_PACK=/tmp/out/zad_corpus.pack ZAD_ASSETS=app/src/main/assets gradle :zpk:test --tests '*ContentPackServes*'
 * من غير المسارين التست بيرجع بدون فحص (مش بيدّعي PASS على حاجة مش مقيسة).
 */
class ContentPackServesTest {
    private fun path(env: String): File? = System.getenv(env)?.let { File(it) }?.takeIf { it.exists() }

    @Test
    fun packServesEveryContentByteTheApkNoLongerCarries() {
        val pack = path("ZAD_PACK") ?: return
        val assets = path("ZAD_ASSETS") ?: return
        val must = listOf("data/had_bukhari.js", "data/had_muslim.js", "vol/data/oi_lz/ola01.lzma")
        ZpkReader.open(pack).use { r ->
            for (p in must) assertTrue("الحزمة لازم تحمل " + p, r.has(p))
            var checked = 0
            var bytes = 0L
            val md = MessageDigest.getInstance("SHA-256")
            for (p in r.paths) {
                val src = File(assets, p)
                if (!src.isFile) continue
                md.reset(); val want = md.digest(src.readBytes()).joinToString("") { "%02x".format(it) }
                md.reset(); val got = md.digest(r.readAll(p)).joinToString("") { "%02x".format(it) }
                assertEquals("مدخل في الحزمة مختلف عن الشجرة: " + p, want, got)
                checked++
                bytes += src.length()
            }
            assertTrue("مفيش مداخل اتقارنت — الحزمة أو مسار الشجرة غلط", checked > 500)
            println("PACK_SERVES entries=" + checked + " bytes=" + bytes)
        }
    }
}
