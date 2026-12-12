/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * المحتوى الغني للأماكن: قارئ `places_content.js` بلا مكتبة JSON.
 *
 * شكل الصف: `{ id, name_ar, layer, coord, lat, lon, summary, quran_refs:[{ref,text}],
 *              story, tafsir:[{scholar,book,text,url}], sources:[…], related:[ids] }`
 *
 * **الآية بنصها الكامل، مش رقم** — عشان تتعرض في صندوق مميز من غير ما نروح للمصحف.
 * و**`tafsir` فاضي = لسه مش متحقّق**، مش «مفيش تفسير».
 */
class QuranRef(val ref: String, val text: String) {
    val surah: Int get() = ref.substringBefore(':').toIntOrNull() ?: 0
    val ayah: Int get() = ref.substringAfter(':', "").substringBefore('-').toIntOrNull() ?: 0
}

class TafsirQuote(val scholar: String, val book: String, val text: String, val url: String)

class PlaceContent(
    val id: String,
    val name: String,
    val layer: String,
    val summary: String,
    val refs: List<QuranRef>,
    val story: String,
    val tafsir: List<TafsirQuote>,
    val sources: List<String>,
    val related: List<String>,
)

object KPlaceContent {

    @Volatile private var cache: Map<String, PlaceContent>? = null

    /** المحتوى مفهرس بالـ`id` — الربط مع `places_all.js` بالمفتاح، مش بالاسم. */
    fun byId(): Map<String, PlaceContent> {
        cache?.let { return it }
        // **مفيش سكوت عن تكرار:** `associateBy` كان بياخد الأخير بهدوء، فمحتوى مكان يظهر لمكان تاني.
        // بناخد الأول، وبنسمّي المكرر عشان التست والجرد يشوفوه.
        val m = LinkedHashMap<String, PlaceContent>()
        val dup = ArrayList<String>()
        for (row in parse(Assets.placeContent)) {
            if (m.containsKey(row.id)) dup.add(row.id) else m[row.id] = row
        }
        duplicates = dup
        cache = m
        return m
    }

    /** معرّفات اتكررت في الأصل — فاضية معناها مفيش تكرار. */
    @Volatile var duplicates: List<String> = emptyList()
        private set

    fun of(key: String): PlaceContent? = byId()[key]

    fun resetForTest() { cache = null; duplicates = emptyList() }

    fun parse(text: String): List<PlaceContent> {
        if (text.isBlank()) return emptyList()
        val at = text.indexOf("\"places\"")
        if (at < 0) return emptyList()
        val arr = text.indexOf('[', at)
        if (arr < 0) return emptyList()
        val out = ArrayList<PlaceContent>(16)
        for (obj in objectsInArray(text, arr)) {
            val id = str(obj, "id") ?: continue
            out.add(
                PlaceContent(
                    id = id,
                    name = str(obj, "name_ar") ?: id,
                    layer = str(obj, "layer") ?: LAYER_QURAN,
                    summary = str(obj, "summary") ?: "",
                    refs = refs(obj),
                    story = str(obj, "story") ?: "",
                    tafsir = tafsir(obj),
                    sources = strings(obj, "sources"),
                    related = strings(obj, "related"),
                )
            )
        }
        return out
    }

    /** `quran_refs: [{ref, text}]` — كل آية بنصها. */
    private fun refs(obj: String): List<QuranRef> {
        val at = obj.indexOf("\"quran_refs\"")
        if (at < 0) return emptyList()
        val arr = obj.indexOf('[', at)
        if (arr < 0) return emptyList()
        val out = ArrayList<QuranRef>(4)
        for (o in objectsInArray(obj, arr)) {
            val r = str(o, "ref") ?: continue
            out.add(QuranRef(r, str(o, "text") ?: ""))
        }
        return out
    }

    /** `tafsir: [{scholar, book, text, url}]` — فاضي معناه «لسه مش متحقّق». */
    private fun tafsir(obj: String): List<TafsirQuote> {
        val at = obj.indexOf("\"tafsir\"")
        if (at < 0) return emptyList()
        val arr = obj.indexOf('[', at)
        if (arr < 0) return emptyList()
        val out = ArrayList<TafsirQuote>(3)
        for (o in objectsInArray(obj, arr)) {
            val who = str(o, "scholar") ?: continue
            out.add(TafsirQuote(who, str(o, "book") ?: "", str(o, "text") ?: "", str(o, "url") ?: ""))
        }
        return out
    }

    /** مصفوفة نصوص مسطّحة زي `["geonames:104515"]`. */
    private fun strings(obj: String, key: String): List<String> {
        val at = obj.indexOf("\"" + key + "\"")
        if (at < 0) return emptyList()
        val open = obj.indexOf('[', at)
        if (open < 0) return emptyList()
        val close = obj.indexOf(']', open)
        if (close < 0) return emptyList()
        return Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(obj.substring(open, close))
            .map { it.groupValues[1] }.toList()
    }

    private fun objectsInArray(text: String, arr: Int): List<String> {
        val out = ArrayList<String>(16)
        var depth = 0
        var i = arr
        var start = -1
        while (i < text.length) {
            when (text[i]) {
                '{' -> { if (depth == 0) start = i; depth++ }
                '}' -> { depth--; if (depth == 0 && start >= 0) { out.add(text.substring(start, i + 1)); start = -1 } }
                ']' -> if (depth == 0) return out
            }
            i++
        }
        return out
    }

    private fun str(obj: String, key: String): String? {
        val m = Regex("\"" + key + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(obj) ?: return null
        return m.groupValues[1].replace("\\\"", "\"").replace("\\\\", "\\")
    }
}
