/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import com.zadmuslim.content.ByteSource
import com.zadmuslim.content.Origin

/**
 * The APK's assets as a content source. The three path variants the old ContentCheck lookup used are kept here, in the
 * same order, so a path that resolved before resolves now: the path itself, "vol/<path>", and "data/" stripped.
 */
class AssetSource(private val ctx: Context) : ByteSource {
    override val origin: Origin get() = Origin.APK

    // 2026-12-11 (قرار المالك): vol أولا، نفس اللي المستخدم بيقراه عبر BookPack.assetLoader
    // (preferVol = true). فحص المحتوى على نسخة والمستخدم على نسخة تانية = نفس الفخ.
    private fun variants(path: String): List<String> = AssetPaths.variants(path, preferVol = true)

    /**
     * Every asset path the APK carries, listed once.
     *
     * The content count asks this source about 2,814 paths x 3 variants = 8,442 times, and every miss was an
     * AssetManager exception that Guard.safe then wrote to the error log: measured 6,600 misses at 31.8 us each -
     * about 210 ms of the boot and 6,600 log lines - to answer one number. One walk of the asset tree answers all of
     * them from a set. `list()` returns the children of a directory and an empty array for a file, which is how the
     * walk tells them apart.
     */
    private val names: Set<String> by lazy {
        val into = HashSet<String>(8192)
        walk("", into, 0)
        into
    }

    /**
     * 2026-12-11: فشل سرد الأصول كان بيرجّع مجموعة فاضية، والمجموعة الفاضية بتقرا عند المشتري كـ«الملف مش
     * موجود» — يعني «الكتاب مش في النسخة» وهو موجود. الفشل بقى متسجّل هنا وفي قناة أخطاء المحتوى مع بعض.
     */
    @Volatile var walkFault: String? = null
        private set

    /**
     * 2026-12-14: **عدد** الأصول اللي السرد شافها. الرقم ده هو الفرق بين «الملف مش موجود»
     * و«الـAssetManager مش شايف حاجة أصلًا» (بيئة، مش كود). صفر = فشل بيئة، مش صفر محتوى.
     */
    val nameCount: Int get() = names.size

    private fun walk(dir: String, into: MutableSet<String>, depth: Int) {
        if (depth > 12) return
        val kids: Array<String> = try { ctx.assets.list(dir) } catch (t: Throwable) {
            ErrLog.log("asset.walk", "list(\"" + dir + "\") failed: " + t.javaClass.simpleName)
            walkFault = t.javaClass.simpleName + (t.message?.let { ": " + it.take(120) } ?: "")
            com.zadmuslim.content.PackErrors.note("assets:" + dir, t)
            null
        } ?: return
        for (k in kids) {
            val path = if (dir.isEmpty()) k else "$dir/$k"
            val sub: Array<String>? = try { ctx.assets.list(path) } catch (t: Throwable) {
                ErrLog.log("asset.walk", "list(\"" + path + "\") failed: " + t.javaClass.simpleName)
                walkFault = t.javaClass.simpleName + (t.message?.let { ": " + it.take(120) } ?: "")
                null
            }
            if (sub != null && sub.isNotEmpty()) walk(path, into, depth + 1)
            into.add(path)
        }
    }

    override fun has(path: String): Boolean {
        val n = names
        // 2026-12-13: الأصول النصية بتتشحن "<name>.xz"، فالاسم في الـAPK بيبقى باللاحقة.
        for (p in variants(path)) if (p in n || (p + ".xz") in n) return true
        return false
    }

    override fun bytes(path: String): ByteArray? {
        for (p in variants(path)) {
            val b = Guard.safe("asset:$p", null as ByteArray?) {
                AssetIo.open(ctx, p).use { SafeRead.bytesOrNull(it, SafeRead.MAX_CONTENT) }
            }
            if (b != null) return b
        }
        return null
    }
}
