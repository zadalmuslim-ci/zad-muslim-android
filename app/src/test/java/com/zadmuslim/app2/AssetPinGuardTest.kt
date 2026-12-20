/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 2026-12-13: الحارس اللي كان ناقص على `TopicIndex`.
 *
 * `TopicIndex.kt` كان بيثبّت `BYTES = 260236` و`SHA256 = 9a51fdcc…` والملف المشحون
 * `topic_index.js` = ٢٦٠٬٢٢٠ بايت و`2c22f911…`. القارئ بيرفض أي ملف مش مطابق، فالفهرس
 * ما اتحمّلش خالص وست كلاسات مواضيع وقعت. الرقم كان **مكتوب بالإيد** جنب ملف بيتغيّر.
 *
 * القاعدة اللي التست ده بيثبّتها: **أي `const val ASSET` في الكود لازم يكون له سطر في
 * `tools/assets_sha256.txt`، وأي `BYTES`/`SHA256` جنبه لازم يساوي السطر ده بالحرف.** المانيفست
 * هو اللي بيتولّد من الملفات نفسها (٨٩٤/٨٩٤ مطابق وقت كتابة التست)، فالثابت ما يقدرش يتزحلق
 * عن الملف من غير ما التست يقع.
 *
 * مش بيقيس سلوك: بيقيس اتساق مصدرين. ولو المانيفست مش موجود (شجرة مبتورة) التست بيقول كده
 * بدل ما يعدّي وهو مش قايس حاجة.
 */
class AssetPinGuardTest {

    private fun root(): File {
        var d = File("").absoluteFile
        repeat(5) {
            val f = File(d, "tools/assets_sha256.txt")
            if (f.isFile) return f
            d = d.parentFile ?: d
        }
        throw IllegalStateException("tools/assets_sha256.txt مش موجود من " + File("").absolutePath)
    }

    /** <path inside assets> -> (bytes, sha256) */
    private fun manifest(): Map<String, Pair<Long, String>> {
        val m = LinkedHashMap<String, Pair<Long, String>>()
        for (line in root().readLines()) {
            if (line.isBlank() || line.startsWith("#")) continue
            val p = line.split("\t")
            if (p.size < 3) continue
            m[p[0]] = Pair(p[1].toLongOrNull() ?: continue, p[2].trim())
        }
        assertTrue("المانيفست فاضي — مش قايس حاجة", m.size > 100)
        return m
    }

    private fun sources(): List<File> {
        var d = File("").absoluteFile
        repeat(5) {
            val f = File(d, "app/src/main/java/com/zadmuslim/app2")
            if (f.isDirectory) return f.listFiles { x -> x.name.endsWith(".kt") }!!.sortedBy { it.name }
            d = d.parentFile ?: d
        }
        throw IllegalStateException("مصدر التطبيق مش موجود من " + File("").absolutePath)
    }

    private fun assetsDir(): File {
        var d = File("").absoluteFile
        repeat(5) {
            val f = File(d, "app/src/main/assets")
            if (f.isDirectory) return f
            d = d.parentFile ?: d
        }
        throw IllegalStateException("assets مش موجودة من " + File("").absolutePath)
    }

    private val assoc = Regex("const val ASSET\\s*=\\s*\"([^\"]+)\"")
    private val bytesRx = Regex("const val BYTES\\s*=\\s*([0-9_]+)L?")
    private val shaRx = Regex("const val SHA256\\s*=\\s*\"([0-9a-fA-F]{64})\"")

    @Test fun everyPinnedAssetHasAManifestLineAndTheSameNumbers() {
        val man = manifest()
        val a = assetsDir()
        val bad = ArrayList<String>()
        var checked = 0
        for (f in sources()) {
            val t = f.readText()
            val assetApk = assoc.find(t)?.groupValues?.get(1) ?: continue
            // 2026-12-14 (عيب مقاس · شِردة ٧ في رن 49194609820): الثابت بيسمّي مدخل الـAPK،
            // والملف في الشجرة اسمه مختلف — `tools/apk_names.py` بيوثّق القاعدة: `X.gz.gz` في الشجرة
            // بيشحن `X.gz` في الـAPK (AGP بيفك طبقة). `gate_assets_tracked.py:63` بيعمل التحويل ده
            // من زمان؛ الحارس ده كان بينساه فبيقول «مش في الشجرة» على ملف موجود.
            val asset = if (assetApk.endsWith(".gz") && !assetApk.endsWith(".gz.gz")) assetApk + ".gz" else assetApk
            checked++
            val line = man[asset] ?: run { bad.add("${f.name}: $asset مش في tools/assets_sha256.txt"); null } ?: continue
            if (!File(a, asset).isFile && !File(File(a, "vol"), asset).isFile) bad.add("${f.name}: $asset مش في الشجرة")
            bytesRx.find(t)?.groupValues?.get(1)?.let { raw ->
                val n = raw.replace("_", "").toLong()
                if (n != line.first) bad.add("${f.name}: BYTES=$n والملف ${line.first} ($asset)")
            }
            shaRx.find(t)?.groupValues?.get(1)?.let { h ->
                if (!h.equals(line.second, ignoreCase = true)) {
                    bad.add("${f.name}: SHA256=${h.take(12)}… والملف ${line.second.take(12)}… ($asset)")
                }
            }
        }
        assertTrue("مفيش ولا ثابت ASSET اتقاس — الحارس نفسه بايظ", checked >= 5)
        assertEquals("ثوابت الأصول ما تطابقش المانيفست: $bad", emptyList<String>(), bad)
    }
}
