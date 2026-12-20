/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream

/** مسجد من ملف OSM: إحداثيات واسم (الاسم ممكن يكون فاضي — بيانات OSM كده). */
class Mosque(val lat: Double, val lon: Double, val name: String)

/**
 * فهرس المساجد الأوفلاين (٢٠٢٦-١٢-١١): `assets/mosques_eg.tsv.gz`، مستخرج من OpenStreetMap.
 *
 * المصدر: مستخرج Geofabrik لمصر (`egypt-latest.osm.pbf`، ٢٠٢٦-١٢-١٠)، كل عناصر
 * `amenity=place_of_worship` + `religion=muslim` (٢٬٤٢٧ مسجدًا، ١٬٣٣١ منهم باسم).
 * الترخيص: © OpenStreetMap contributors، ODbL 1.0 — الإسناد في شاشة «عن التطبيق» وصفحة التراخيص.
 *
 * **مش مصدر مواقيت:** OSM مافيهوش أي بيانات إقامة (صفر مفتاح `iqama` في الدنيا كلها)، فالملف ده
 * لاختيار المسجد بس. الإقامة من إدخال المستخدم في [Masjid].
 *
 * «الأقرب» محسوب من إحداثيات المدينة اللي المستخدم اختارها للمواقيت — التطبيق مابيقراش الموقع
 * (صفر صلاحية موقع)، فالمدينة هي المرجع.
 */
object MosqueIndex {
    const val ASSET = "mosques_eg.tsv.gz.bin"   // .bin عشان aapt2 بيفكّ ضغط أي أصل لاحقته .gz ويشيلها (2026-12-12)
    /** سقف الحجم المفكوك: الملف الحقيقي ٨١ ك.ب؛ ٤ ميجا سقف يمنع أي ملف مستبدل إنكبر. */
    const val MAX_BYTES = 4 shl 20

    /** بصمة الملف المشحون (gzip) — أي تغيير في الأصل لازم يغيّر الرقم ده، وإلا الفهرس بيترفض كله. */
    const val SHA256 = "d5999ca5bbaa1d5abdb43bbf11e8c13acdbcf201a5c6dab74e877aa637f4c482"
    /** حجم الملف المشحون بالبايت — مقيس على الملف نفسه. */
    const val BYTES = 26_707

    @Volatile private var cache: List<Mosque>? = null

    fun all(context: Context): List<Mosque> {
        cache?.let { return it }
        val list = Guard.safe("mosque-index", emptyList()) { parse(context) }
        cache = list
        return list
    }

    fun count(context: Context): Int = all(context).size

    private fun parse(context: Context): List<Mosque> {
        // التحقق قبل أي قراءة: الحجم ثم البصمة. ملف مستبدل أو ناقص ⇒ فهرس فاضي + سطر في السجل،
        // والشاشة بتقول «مفيش مساجد» بدل ما تعرض أسماء مساجد مش من عندنا.
        val packed = context.assets.open(ASSET).use { readCapped(it, BYTES) }
        if (packed.size != BYTES) {
            ErrLog.log("MASJID", "mosque index size " + packed.size + " != " + BYTES + " — refused")
            return emptyList()
        }
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest(packed).joinToString("") { "%02x".format(it) }
        if (!hash.equals(SHA256, ignoreCase = true)) {
            ErrLog.log("MASJID", "mosque index sha256 " + hash + " != " + SHA256 + " — refused")
            return emptyList()
        }
        val raw = java.io.ByteArrayInputStream(packed).use { ins ->
            GZIPInputStream(ins).use { gz ->
                val out = ByteArrayOutputStream(1 shl 17)
                val buf = ByteArray(1 shl 14)
                var total = 0
                while (true) {
                    val n = gz.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > MAX_BYTES) { ErrLog.log("MASJID", "mosque index over " + MAX_BYTES + " bytes — refused"); return emptyList() }
                    out.write(buf, 0, n)
                }
                out.toString("UTF-8")
            }
        }
        val out = ArrayList<Mosque>(2600)
        for (line in raw.lineSequence()) {
            if (line.isEmpty()) continue
            val a = line.indexOf('\t'); if (a <= 0) continue
            val b = line.indexOf('\t', a + 1); if (b <= 0) continue
            val lat = line.substring(0, a).toDoubleOrNull() ?: continue
            val lon = line.substring(a + 1, b).toDoubleOrNull() ?: continue
            out.add(Mosque(lat, lon, line.substring(b + 1).trim()))
        }
        return out
    }

    /** المسافة بالكيلومتر (haversine). دالة نقية — بتتقاس في تست JVM. */
    fun distanceKm(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(bLat - aLat)
        val dLon = Math.toRadians(bLon - aLon)
        val h = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
            Math.cos(Math.toRadians(aLat)) * Math.cos(Math.toRadians(bLat)) * Math.sin(dLon / 2) * Math.sin(dLon / 2)
        return 2 * r * Math.asin(Math.min(1.0, Math.sqrt(h)))
    }

    /** أقرب [limit] مسجد لإحداثيات المدينة، مرتبين بالمسافة. المسافة بالكيلومتر. */
    fun nearest(context: Context, lat: Double, lon: Double, limit: Int = 20): List<Pair<Mosque, Double>> =
        all(context).asSequence()
            .map { it to distanceKm(lat, lon, it.lat, it.lon) }
            .sortedBy { it.second }
            .take(limit.coerceIn(1, 100))
            .toList()

    /** بحث بالاسم (جزء من الاسم، مش حساس لحالة الحرف اللاتيني). المسافة بتتحسب من نفس النقطة. */
    fun search(context: Context, query: String, lat: Double, lon: Double, limit: Int = 20): List<Pair<Mosque, Double>> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        return all(context).asSequence()
            .filter { it.name.isNotEmpty() && it.name.contains(q, ignoreCase = true) }
            .map { it to distanceKm(lat, lon, it.lat, it.lon) }
            .sortedBy { it.second }
            .take(limit.coerceIn(1, 100))
            .toList()
    }

    /** للاختبارات: يمسح الذاكرة المؤقتة. */
    fun forget() { cache = null }
}
