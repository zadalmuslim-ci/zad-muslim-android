/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import zadcore.Jx
import zadcore.Json

/**
 * آية بآية tafsir from the shipped data files (proof-contract items ٢٣ الجلالين and ٢٤ معالم التنزيل):
 *  data/tafsir_jalalayn.js -> DB.tafsir_jalalayn={"1:2":"…"} (1,955,809 bytes, "نص حرفي كامل" per its own header)
 *  data/tafsir_baghawi.js  -> DB.tafsir_baghawi={"1:1":"…"}  (7,436,687 bytes, OpenITI JK000464-ara1)
 * Parsed on first open, off the main thread, cached; no text is written by hand.
 */
object Tafsir {
    class Book(val id: String, val title: String, val map: Map<String, String>)

    /** One cache for every book. The three separate fields it replaces silently mis-filed any fourth id
     *  into the sadi slot, so adding a tafsir used to mean editing the caching logic too. */
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Book>()
    private val titles = mapOf("jalalayn" to "تفسير الجلالين", "baghawi" to "معالم التنزيل",
        "sadi_qenc" to "تيسير الكريم الرحمن — السعدي",
        "muyassar" to "التفسير الميسر", "mokhtasar" to "المختصر في التفسير")
    /** Tafsir that ships inside the corpus pack as an inner-LZMA file (key 1:1 … 114:6). */
    private val packed = mapOf("sadi_qenc" to "data/oi_lz/tafsir_sadi_qenc.lzma")

    fun title(id: String) = titles[id] ?: id

    fun book(id: String): Book? {
        cache[id]?.let { return it }
        synchronized(this) {
            cache[id]?.let { return it }
            val js = packed[id]?.let { p ->
                val raw = BookPack.volumeBytes(p) ?: return null
                val r = LazyData.decode(raw)
                if (r is LazyData.Result.Ok) String(r.bytes, Charsets.UTF_8) else null
            } ?: BookPack.volumeJs("data/tafsir_$id.js") ?: return null
            val at = js.indexOf("DB.tafsir_$id=")
            if (at < 0) return null
            val raw = Jx.map(orNull { Json(js.substring(at + "DB.tafsir_$id=".length)).parsePrefix() }) ?: return null
            val m = LinkedHashMap<String, String>(raw.size)
            for ((k, v) in raw) {
                val key = Jx.str(k) ?: continue
                val text = Jx.str(v) ?: continue
                m[key] = text
            }
            val b = Book(id, title(id), m)
            cache[id] = b
            return b
        }
    }

    fun text(id: String, surah: Int, ayah: Int): String? = book(id)?.map?.get("$surah:$ayah")

    /**
     * Every ayah of the surah, with its tafsir or null. A book that covers 6187 of 6236 ayahs used to make the screen
     * show a shorter surah than the one the user opened: the missing ayahs were filtered out instead of listed as
     * having no tafsir. The list keeps the surah whole; the screen says why a row has no text.
     */
    fun ayahs(id: String, surah: Int, count: Int): List<Pair<Int, String?>> {
        val b = book(id) ?: return emptyList()
        val out = ArrayList<Pair<Int, String?>>(count)
        for (a in 1..count) out.add(a to b.map["$surah:$a"])
        return out
    }
}

@Composable
fun TafsirScreen(id: String) {
    val d = ZadIdentity.current
    val p = zadPalette(d)

    val surahs = Data.quran
    // ١١٤ صف سور مرة واحدة، مش كل بناء.
    val rows = remember(surahs) { surahs.mapIndexed { i, s -> Row("${i + 1}. ${s.name}") } }
    CategoryTemplate(rows, d = d, p = p) { r ->
        // فهرس محسوب من نص بلا فحص حدود: قائمة فاضية أو رقم أكبر من عدد السور = IndexOutOfBounds.
        // العنوان بلا رقم سورة = مفيش تفسير نعرضه. الأول كان بيرجع سورة ١ بصمت، فالتفسير يطلع غلط.
        val idx = r.title.substringBefore('.').trim().toIntOrNull()
            ?.takeIf { it in 1..maxOf(1, surahs.size) }
            ?: return@CategoryTemplate listOf(Row("رقم السورة مش معروف في العنوان", "افتح السورة من الفهرس."))
        val s = surahs.getOrNull(idx - 1)
        if (s == null) emptyList() else Tafsir.ayahs(id, idx, s.verses.size).map { (a, t) ->
            Row("الآية $a", null, t ?: "لا يوجد تفسير لهذه الآية في " + Tafsir.title(id))
        }
    }
}
