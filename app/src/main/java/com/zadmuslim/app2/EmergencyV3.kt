/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.json.JSONObject

/**
 * قارئ `emergency_v3.json` — **المصدر الوحيد** لأرقام الطوارئ (2026-12-12).
 *
 * قبل كده الشاشة كانت بتقرا `emergency.json` (١٢ رقم) والـv3 (١٤٣ رقم، ١٤٤ كيلو) مشحون ومبصوم
 * ومركون مش مقروء. القياس على `c77bd5b`: التطبيق كان بيوري **٨٫٤٪** من المحتوى اللي معاه.
 *
 * بنية الصف في v3: `number · entity · section · source_url · verified_how · dial_safe · kind ·
 * scope · status · verified_at · in_image · note · source_is_image_only`.
 *
 * **الفلتر مش رأي، ده اللي الملف بيقوله:**
 *  • `source_is_image_only = true` (٢٣ صف) = مصدره صورة بس، مفيش رابط نصّي يتأكد منه → **مش بيتعرض**.
 *  • الأرقام المتعارضة (١٢١ · ١٨٥ · ١٤٩ — من `conflicts` في نفس الملف) → **مش بتتعرض** لحد ما يتحسم.
 *  • الاتنين متداخلين في `185`، فالمعروض = ١٤٣ − ٢٥ = **١١٨** في ٢٢ قسم.
 *
 * القارئ نقي: بياخد نص JSON ويرجّع صفوف، بلا أندرويد وبلا ملفات — عشان يتقاس بتست عادي.
 */
object EmergencyV3 {

    /** الأرقام المتعارضة كما هي في `conflicts`. */
    val CONFLICT_NUMBERS: Set<String> = setOf("121", "185", "149")

    class Row(
        val number: String,
        val entity: String,
        val section: String,
        val dialSafe: Boolean,
        val sourceUrl: String,
        val imageOnly: Boolean,
    )

    fun parse(json: String): List<Row> {
        val root = JSONObject(json)
        val sections = root.optJSONArray("sections") ?: return emptyList()
        val out = ArrayList<Row>()
        for (i in 0 until sections.length()) {
            val sec = sections.optJSONObject(i) ?: continue
            val title = sec.optString("title")
            val rows = sec.optJSONArray("rows") ?: continue
            for (j in 0 until rows.length()) {
                val r = rows.optJSONObject(j) ?: continue
                val num = r.optString("number")
                if (num.isEmpty()) continue
                out.add(
                    Row(
                        number = num,
                        entity = r.optString("entity"),
                        section = title,
                        dialSafe = r.optBoolean("dial_safe", false),
                        sourceUrl = r.optString("source_url"),
                        imageOnly = r.optBoolean("source_is_image_only", false),
                    )
                )
            }
        }
        return out
    }

    /** اللي بيتعرض فعلًا: صفر صف بلا مصدر نصّي، وصفر رقم متعارض. */
    fun displayed(rows: List<Row>): List<Row> =
        rows.filter { !it.imageOnly && it.number !in CONFLICT_NUMBERS }

    fun excludedCount(rows: List<Row>): Int = rows.size - displayed(rows).size

    fun emails(json: String): Int = JSONObject(json).optJSONArray("emails")?.length() ?: 0
}

/**
 * نص `emergency_v3.json` المشحون — **تحميل عند أول احتياج** (نفس نمط `Assets.worldZ03` في ZadWorldMap.kt):
 * صفر قراءة في الإقلاع، وقراءة واحدة بدل قراءة+بارس في كل استدعاء، ومخرج واحد للاختبار يقدر يحقن النص
 * من غير `Context` (وهو اللي كان بيخلي شاشة «الطوارئ» ترجع فاضية على JVM).
 */
private object EmergencyText { @Volatile var t: String? = null }

var Assets.emergencyV3: String
    get() = EmergencyText.t ?: synchronized(EmergencyText) {
        EmergencyText.t ?: (DataStore.txtG("emergency_v3.json") ?: "").also { EmergencyText.t = it }
    }
    set(v) { EmergencyText.t = v }
