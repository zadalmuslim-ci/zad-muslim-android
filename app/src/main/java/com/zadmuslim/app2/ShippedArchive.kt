/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context

/**
 * المشحون في الـAPK نفسه، مقروءًا وقت التشغيل — مش مكتوبًا بإيد.
 *
 * الحاجة اللي التطبيق شايلها أصلًا المفروض ما يطلبهاش من المستخدم: أرشيف الخطوط وفهرس الصور
 * كانوا بيقولوا «٠» ويفضلوا كده لحد ما المستخدم يكتب بإيده اسم الخط وحجمه.
 *
 * قاعدتان:
 *  - الاسم والحجم من الملفات نفسها (`assets/fonts` · `assets/mushaf_frames` · `R.drawable`).
 *  - **الوصف مايتألّفش**: مفيش وصف مشحون ⇒ بنعرض الاسم والمصدر بس، والوصف يفضل من المستخدم.
 */
object ShippedArchive {

    /** الخطوط المشحونة: الاسم ← الحجم بالكيلوبايت. فاضي لو الـassets مش متاحة (زي تست بلا سياق). */
    fun fonts(ctx: Context?): List<Pair<String, Long>> {
        val c = ctx ?: return emptyList()
        val names = try {
            c.assets.list("fonts")?.filter { it.isNotBlank() } ?: emptyList()
        } catch (t: Throwable) {
            ErrLog.log("ARCHIVE", "assets/fonts مش مقروء: " + t.javaClass.simpleName)
            return emptyList()
        }
        return names.map { n -> n to kb(c, "fonts/" + n) }.sortedBy { it.first.lowercase() }
    }

    /** فهرس الصور المشحونة: drawable في الـAPK + مشاهد المصحف. أسماء ملفات، مفيش وصف مؤلَّف. */
    fun images(ctx: Context?): List<String> {
        val out = LinkedHashSet<String>()
        // res/drawable: الأسماء من R نفسه، مش من قايمة مكتوبة بإيد.
        try {
            val r = Class.forName("com.zadmuslim.app2.R\$drawable")
            for (f in r.fields) {
                if (!f.name.contains("$") && !f.name.startsWith("Companion")) out.add(f.name + ".png")
            }
        } catch (t: Throwable) {
            ErrLog.log("ARCHIVE", "R.drawable مش مقروء: " + t.javaClass.simpleName)
        }
        if (ctx != null) {
            try {
                ctx.assets.list("mushaf_frames")?.filter { it.isNotBlank() }?.forEach {
                    out.add("mushaf_frames/" + it)
                }
            } catch (t: Throwable) {
                ErrLog.log("ARCHIVE", "assets/mushaf_frames مش مقروء: " + t.javaClass.simpleName)
            }
        }
        return out.sorted()
    }

    private fun kb(c: Context, asset: String): Long = try {
        c.assets.open(asset).use { (it.available().toLong() / 1024L).coerceAtLeast(1L) }
    } catch (t: Throwable) {
        0L
    }
}
