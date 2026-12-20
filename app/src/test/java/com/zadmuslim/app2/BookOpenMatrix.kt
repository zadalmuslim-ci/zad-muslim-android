/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.json.JSONObject

/**
 * مصفوفة فتح الكتب — الحساب هنا منفصل عن التست عشان يتقرا ويتقاس لوحده.
 *
 * مسار القراءة اللي بيتمشي هو نفس اللي الشاشة بتمشيه: `Books.volumeBytes` (قارئات الحزم) ثم
 * `BookPack.assetLoader` (الأصول، مع `preferVol = true`). مفيش تخمين من خرايط البصمات.
 */
object BookOpenMatrix {

    data class Row(
        val key: String,
        val visible: String,
        val layer: String,
        val path: String,
        val bytes: Long,
        val opens: String,
        val reason: String,
    )

    private fun pathsFor(key: String, files: List<String>): List<String> {
        if (files.isNotEmpty()) return files
        return listOf("data/oi_lz/${key}01.lzma", "data/oi_lz/${key}_idx.lzma")
    }

    private fun layerOf(p: String): String = when {
        BookPack.coreReader?.has(p) == true -> "zad_core"
        BookPack.gapReader?.has(p) == true -> "gap"
        BookPack.volReader?.has(p) == true -> "vol"
        BookPack.reader?.has(p) == true -> "reader"
        BookPack.newReader?.has(p) == true -> "oi_new6"
        BookPack.fatawaReader?.has(p) == true -> "fatawa"
        BookPack.corpusReader?.has(p) == true -> "corpus"
        else -> "assets"
    }

    fun measure(catalogueJson: String): List<Row> {
        val books = JSONObject(catalogueJson).optJSONArray("books") ?: return emptyList()
        val out = ArrayList<Row>(books.length())
        for (i in 0 until books.length()) {
            val b = books.optJSONObject(i) ?: continue
            val key = b.optString("key", "")
            if (key.isEmpty()) continue
            val alias = b.optString("alias", "")
            /* 2026-12-12: الصف المخفي مش ظاهر للمستخدم — القياس كان بيعدّه ظاهر، فـ٢١٠ صف
               بلا محتوى كانوا داخلين في «ظاهر» وبيغطّوا على الكتاب الواحد اللي بيفتح فاضي فعلًا. */
            val hidden = b.optBoolean("hidden", false) || b.optString("hidden", "") == "true"
            val visible = alias.isEmpty() && !hidden
            val files = ArrayList<String>()
            b.optJSONArray("files")?.let { a -> for (j in 0 until a.length()) files.add(a.optString(j, "")) }
            val candidates = pathsFor(key, files).filter { it.isNotEmpty() }
            var row: Row? = null
            for (p in candidates) {
                val bytes = try { BookPack.volumeBytes(p) } catch (t: Throwable) { null }
                if (bytes != null && bytes.isNotEmpty()) {
                    row = Row(key, if (visible) "Y" else "N", layerOf(p), p, bytes.size.toLong(), "Y", "")
                    break
                }
            }
            if (row == null) {
                // مفيش حزمة جاوبت. نجرب نفس اللي `volumeJs` بيعمله بعد القارئات: الأصول.
                var assetPath: String? = null
                for (p in candidates) {
                    val s = try { BookPack.assetLoader?.invoke(p) } catch (t: Throwable) { null }
                    if (s != null && s.isNotEmpty()) { assetPath = p; break }
                }
                row = if (assetPath != null) {
                    Row(key, if (visible) "Y" else "N", "assets", assetPath, 0L, "Y", "من الأصول عبر assetLoader")
                } else {
                    val exists = candidates.firstOrNull { Integrity.FILES.containsKey(it) || Integrity.VOL_FILES.containsKey("vol/" + it) }
                    Row(
                        key,
                        if (visible) "Y" else "N",
                        if (exists != null) "assets" else "none",
                        exists ?: candidates.firstOrNull().orEmpty(),
                        0L,
                        "N",
                        if (exists != null) "الملف مشحون ومبصوم، وقارئ الكتب ملقاهوش في أي حزمة (volumeBytes بلا fallback للأصول)"
                        else "مش في أي حزمة ولا في الأصول — محتاج حزمة المحتوى",
                    )
                }
            }
            out.add(row)
        }
        return out
    }

    fun toTsv(rows: List<Row>): String {
        val sb = StringBuilder("key\tvisible\tlayer\tpath\tbytes\topens\treason\n")
        for (r in rows) {
            sb.append(r.key).append('\t').append(r.visible).append('\t').append(r.layer).append('\t')
                .append(r.path).append('\t').append(r.bytes).append('\t').append(r.opens).append('\t')
                .append(r.reason.replace('\t', ' ').replace('\n', ' ')).append('\n')
        }
        return sb.toString()
    }
}
