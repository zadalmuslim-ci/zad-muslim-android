/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import java.io.FileNotFoundException
import java.io.InputStream
import org.tukaani.xz.XZInputStream

/**
 * قارئ شفاف للأصول النصية المشحونة مضغوطة `.xz` (2026-12-13).
 *
 * ليه: الـAPK بيضغط الأصول بـdeflate. القياس على مجمّع النصوص (199,587,223 بايت خام، 219 ملف):
 *   deflate9 = 42,026,291 · xz preset 9e لكل ملف = 28,782,463  ⇒ توفير 13,243,828 بايت.
 * الفك بيحصل مرة واحدة لكل ملف عند أول قراءة (المكتبة `org.tukaani:xz` مشحونة أصلًا).
 *
 * العقد: `open(ctx, "data/had_ahmad.js")` بترجّع نفس البايتات بالحرف في الحالتين —
 * الـ.xz موجود (جوّه الـAPK) أو الملف الخام موجود (الشجرة/الاختبارات). يعني البصمات في
 * `Integrity.kt` بتفضل صحيحة لأنها بتتحسب على البايتات المفكوكة.
 *
 * ممنوع يستخدمها أي مسار محتاج `AssetFileDescriptor` (openFd) — دي بتقرأ ملف حقيقي، والـ.xz مش ملف
 * قابل للتجزئة. المسارات دي (`Guard`/`Packs`) بتفضل على `ctx.assets.openFd` زي ما هي.
 */
object AssetIo {

    private fun isText(name: String): Boolean {
        val n = name.lowercase()
        return n.endsWith(".js") || n.endsWith(".json") || n.endsWith(".txt") || n.endsWith(".tsv")
    }

    fun open(ctx: Context, name: String): InputStream = open(ctx.assets, name)

    /**
     * 2026-12-13 (إصلاح جذري): نفس [open] لكن على `AssetManager` مباشرة.
     *
     * ليه: مسار الإصلاح في `DataStore` (`Guard.assetOpen`) كان بيفتح الاسم الخام من غير أي علم بالـ`.xz`،
     * فالملفات النصية المشحونة مضغوطة كانت بتتحسب «مش موجودة» ⇒ `bad=37` ⇒ شاشة «أعد المحاولة».
     * كل من عنده `AssetManager` (زي `DataStore`) لازم يمر من هنا، مش من `am.open`.
     */
    fun open(am: android.content.res.AssetManager, name: String): InputStream {
        if (!isText(name)) return am.open(name)   // باكات/صور/صوت: مسار مباشر، مفيش محاولة .xz
        return try {
            XZInputStream(am.open("$name.xz"))
        } catch (e: FileNotFoundException) {
            am.open(name)
        }
    }

    /** زي [open] بس بترجّع null بدل ما ترمي، للنداءات اللي بتتعامل مع الغياب كحالة عادية. */
    fun openOrNull(ctx: Context, name: String): InputStream? = try {
        open(ctx, name)
    } catch (e: Exception) {
        null
    }

    /** هل الأصل موجود بأي من الشكلين — للفحوص اللي بتسأل «الملف ده في النسخة؟». */
    fun exists(ctx: Context, name: String): Boolean = try {
        ctx.assets.open("$name.xz").close(); true
    } catch (e: FileNotFoundException) {
        try { ctx.assets.open(name).close(); true } catch (e2: FileNotFoundException) { false }
    }
}

/**
 * 2026-12-13: سقف القراءة بيتحدد بالبادئة، مش بمطابقة الاسم الكامل.
 *
 * ليه: `ZsiIndex` بيدوّر على الفهرس بـ`CANDIDATES` — أربعة أسماء (`oi_search.idx.xz` أولًا، وبعده
 * `.gz`، ثم `.gz.gz`، ثم الخام). لما الاسم المشحون بقى `.xz`، أي شرط بيقارن `p == ZsiIndex.ASSET`
 * (واللي لسه `.gz`) بيبقى غلط على الاسم اللي بيتجرّب فعلًا، فالفهرس بيتقرا بسقف `MAX_CONTENT`
 * (8 ميجا) والمفكوك 24,561,159 بايت ⇒ القراءة تترفض والفهرس ما يفتحش.
 *
 * البادئة بتغطي الأربعة، وبتفضل صح لو `CANDIDATES` زاد اسم خامس.
 */
const val INDEX_PREFIX = "oi_search.idx"

fun indexCapFor(name: String): Long =
    if (name.startsWith(INDEX_PREFIX)) SafeRead.MAX_INDEX else SafeRead.MAX_CONTENT
