/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import zadcore.Jx
import zadcore.Json

/**
 * حصن المسلم (proof-contract item ١٠٦): data/hisn106.js — a verbatim copy of the IslamHouse edition (كتاب 2522)
 * per the file's own header. 132 chapters, each with a title and its texts. Parsed on first open, cached.
 */
object Hisn {
    class Chapter(val title: String, val texts: List<String>)

    @Volatile private var cached: List<Chapter>? = null

    fun chapters(): List<Chapter> {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            // 2026-12-14 (قرار main): القارئ مايرجّعش `emptyList()` وهو مش قادر يقرأ. القايمة الفاضية
            // الصامتة هي اللي خلت خمس تستات ونص الليل guesses: «مفيش محتوى» و«مش قادر أقرأ» بقوا نفس
            // الشكل. دلوقتي كل مسار فشل بيرمي باسم المجلد واللي دوّر عليه، واللي بينادي يمسك ويوري
            // حالة خطأ مسمّاة. صفر محتوى حقيقي (ملف موجود وفاضي) لسه بيرجّع قايمة فاضية — ده مش فشل قراءة.
            val vol = "data/hisn106.js"
            val js = BookPack.volumeJs(vol)
                ?: throw IllegalStateException("HISN_VOLUME_UNREADABLE: " + vol + " — مفيش مجلد مقروء من الحزمة (BookPack.volumeJs رجّع null)")
            val start = js.indexOf('{', js.lastIndexOf("*/").coerceAtLeast(0))
            if (start < 0) throw IllegalStateException("HISN_VOLUME_NOMARKER: " + vol + " — مفيش كائن JSON بعد الترويسة (طول النص " + js.length + ")")
            val root = Jx.map(orNull { Json(js.substring(start)).parsePrefix() })
                ?: throw IllegalStateException("HISN_VOLUME_UNPARSEABLE: " + vol + " — التحليل فشل من الموضع " + start)
            val arr = Jx.list(root["chapters"])
                ?: throw IllegalStateException("HISN_VOLUME_NOKEY: " + vol + " — مفتاح chapters مش موجود")
            val out = ArrayList<Chapter>(arr.size)
            for (c in arr) {
                val m = Jx.map(c) ?: continue
                val title = Jx.str(m["title"]) ?: ""
                val texts = ArrayList<String>()
                for (t in Jx.list(m["items"]) ?: emptyList<Any?>()) {
                    val tm = Jx.map(t) ?: continue
                    val tx = Jx.str(tm["text"])
                    if (tx != null && tx.isNotBlank()) texts.add(tx)
                }
                out.add(Chapter(title, texts))
            }
            cached = out
            return out
        }
    }
}

@Composable
fun HisnScreen() {
    val d = ZadIdentity.current
    val p = v2Palette(d)

    val chs = Hisn.chapters()
    fun name(c: Hisn.Chapter) = if (c.title.isBlank()) "بلا عنوان" else c.title
    // ١٣٢ صف مرة واحدة، ومحتوى كل فصل مرة واحدة عند أول فتح — مش كل بناء ولا كل بحث خطّى.
    val rows = remember(chs) { chs.map { Row(name(it), "${ar(it.texts.size)} نص") } }
    val byTitle = remember(chs) { chs.associateBy { name(it) } }
    val bodyCache = remember(chs) { HashMap<String, List<Row>>() }
    // جسم الفصل بيتبنى مرة واحدة عند أول فتح: حلقة عادية، مش mapIndexed جوّه لامبدا مش composable.
    fun textsOf(c: Hisn.Chapter?): List<Row> {
        val t = c?.texts ?: return emptyList()
        val out = ArrayList<Row>(t.size)
        for (i in t.indices) out.add(Row("${i + 1}", null, t[i]))
        return out
    }
    CategoryTemplate(rows, tag = "hisn_cats", d = d, p = p) { c -> bodyCache.getOrPut(c.title) { textsOf(byTitle[c.title]) } }
}
