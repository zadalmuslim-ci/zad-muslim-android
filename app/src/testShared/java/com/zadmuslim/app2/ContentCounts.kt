/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File

/**
 * أعداد المحتوى المشحون — من `tools/content_counts.tsv` اللي بيولّده `tools/gen_content_counts.py`.
 *
 * 2026-12-14 (عائلة أ): التستات كانت بتكتب العدد بالإيد جنب المحتوى (`assertEquals(1063, checked)`)،
 * والمحتوى بيتغيّر فالرقم يبقى بايت. ولو الرقم اتشال خالص التست يبقى أعمى (٢٤٠٧ تنزل لـ٥ ويعدّي).
 * الحل: العدد بيتولّد من المحتوى نفسه في الملف، والتست بيقارن **بمساواة صارمة** على الرقم المولّد.
 * أي تغيير في المحتوى بيغيّر الملف، وأي تغيير في الملف بيبان في الـdiff — مفيش رقم مكتوب بالإيد.
 *
 * صفر مدخلات مش نجاح: ملف مش موجود أو أقل من ٣ عدّادات = IllegalStateException، مش صفر صامت.
 */
object ContentCounts {
    private val cache = HashMap<String, Int>()

    private fun file(): File {
        var d = File("").absoluteFile
        repeat(6) {
            val f = File(d, "tools/content_counts.tsv")
            if (f.isFile) return f
            d = d.parentFile ?: d
        }
        throw IllegalStateException("tools/content_counts.tsv مش موجود — شغّل python3 tools/gen_content_counts.py <tree> --write")
    }

    private fun load() {
        if (cache.isNotEmpty()) return
        for (line in file().readLines()) {
            if (line.isBlank() || line.startsWith("#")) continue
            val p = line.split("\t")
            if (p.size < 2) continue
            val n = p[1].trim().toIntOrNull() ?: continue
            cache[p[0].trim()] = n
        }
        if (cache.size < 3) throw IllegalStateException("content_counts.tsv فاضي أو ناقص (" + cache.size + ") — مش قايس حاجة")
    }

    /** العدد المولّد لمفتاح. مفتاح مش موجود = استثناء بالاسم، مش صفر. */
    fun pinned(key: String): Int {
        load()
        return cache[key] ?: throw IllegalStateException("مفيش عدّاد مولّد للمفتاح: " + key)
    }
}
