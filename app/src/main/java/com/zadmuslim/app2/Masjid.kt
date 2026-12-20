/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context

/** مصدر الإقامة: المستخدم أدخل فروق مسجده، أو مفيش إدخال. مفيش حالة تالتة (مفيش تقديري). */
enum class IqamaSource { KNOWN, UNKNOWN }

/**
 * مسجد المستخدم (٢٠٢٦-١٢-١١): اسم + إحداثيات (اختيارية، للترتيب بس) + فروق الإقامة لكل صلاة.
 *
 * **مفيش شبكة ومفيش رقم مخترع:** كل فرق هنا أدخله المستخدم من مسجده. أي صلاة بلا فرق بتبقى
 * `iqama_unknown` وسطر الإقامة بيتشال من العرض، وما بيتجدولش لها تنبيه إقامة.
 */
class Masjid(val name: String, val lat: Double, val lon: Double, val offsets: Map<String, Int>) {
    /** المسجد ده عنده إقامة معروفة؟ (فرق واحد صالح على الأقل) */
    val source: IqamaSource get() = if (PrayerAlarms.PRAYERS.any { (offsets[it] ?: IqamaRules.NONE) > IqamaRules.NONE }) IqamaSource.KNOWN else IqamaSource.UNKNOWN

    fun offset(p: String): Int = IqamaRules.of(p, offsets[p] ?: IqamaRules.NONE)

    /** وقت إقامة الصلاة دي في يوم معيّن من لحظة أذانها المحسوبة. null = مش معروفة. */
    fun iqamaAt(p: String, adhanMillis: Long): Long? = IqamaRules.at(adhanMillis, p, offset(p))

    /**
     * مسجد بلا فروق مسجّلة بياخد تفضيلات المستخدم المعتادة كنقطة بداية (٢٠٢٦-١٢-١٢).
     * مسجد عنده فروق بالفعل ما بيتغيّرش — تعديل المستخدم لمسجده ما بيتمسحش.
     */
    fun seedFrom(prefs: Map<String, Int>): Masjid =
        if (offsets.isNotEmpty() || prefs.isEmpty()) this
        else Masjid(name, lat, lon, HashMap(prefs.filter { IqamaRules.of(it.key, it.value) != IqamaRules.NONE }))

    /** نسخة بفرق صلاة واحدة (للتعديل من الشاشة). */
    fun withOffset(p: String, minutes: Int): Masjid {
        val m = HashMap(offsets)
        if (IqamaRules.of(p, minutes) == IqamaRules.NONE) m.remove(p) else m[p] = IqamaRules.of(p, minutes)
        return Masjid(name, lat, lon, m)
    }

    companion object {
        /** ترميز سطر واحد في المخزن المشفّر: `name;lat;lon;fajr:20,dhuhr:14`. */
        fun encode(m: Masjid): String {
            val n = m.name.replace(';', ' ').replace('\n', ' ').trim().take(120)
            val off = PrayerAlarms.PRAYERS.mapNotNull { p ->
                val v = IqamaRules.of(p, m.offsets[p] ?: IqamaRules.NONE)
                if (v == IqamaRules.NONE) null else p + ":" + v
            }.joinToString(",")
            return "n=" + n + ";lat=" + m.lat + ";lon=" + m.lon + ";off=" + off
        }

        /** فك الترميز. سطر تالف أو بلا اسم ⇒ null (الشاشة تقول «مفيش مسجد محفوظ»، مش تعرض مسجد وهمي). */
        fun decode(t: String?): Masjid? {
            if (t.isNullOrBlank()) return null
            val f = HashMap<String, String>()
            for (part in t.split(";")) {
                val i = part.indexOf('=')
                if (i <= 0) continue
                f[part.substring(0, i)] = part.substring(i + 1)
            }
            val name = f["n"]?.trim().orEmpty()
            if (name.isEmpty()) return null
            val lat = f["lat"]?.toDoubleOrNull() ?: 0.0
            val lon = f["lon"]?.toDoubleOrNull() ?: 0.0
            val off = HashMap<String, Int>()
            f["off"]?.split(",")?.forEach { kv ->
                val i = kv.indexOf(':')
                if (i <= 0) return@forEach
                val p = kv.substring(0, i)
                val v = kv.substring(i + 1).toIntOrNull() ?: return@forEach
                val ok = IqamaRules.of(p, v)
                if (ok != IqamaRules.NONE) off[p] = ok
            }
            return Masjid(name, lat, lon, off)
        }
    }
}

/**
 * تخزين مسجد المستخدم محليًا في نفس المخزن المشفّر اللي بيحمل إعدادات الأذان (`CryptoStore`).
 * صفر شبكة، صفر صلاحيات، والقراءة مرة واحدة في الذاكرة زي `PrayerSettings`.
 */
object MasjidStore {
    private const val KEY = "masjid"
    @Volatile private var current: Masjid? = null
    @Volatile private var loaded = false
    /** السطر المخزّن تالف (مش فاضي). الشاشة بتقول للمستخدم بدل ما تعرض «مفيش مسجد» وهو حافظه. */
    @Volatile var damaged = false; private set

    fun load(context: Context): Masjid? {
        if (loaded) return current
        val t = Guard.safe<String?>("masjid-read", null) { CryptoStore.read(KEY)?.let { String(it, Charsets.UTF_8) } }
        val m = Masjid.decode(t)
        if (m == null && !t.isNullOrBlank()) {
            damaged = true
            ErrLog.log("MASJID", "stored masjid record is unreadable — the user is told")
        }
        current = m; loaded = true
        return m
    }

    fun save(context: Context, m: Masjid): Boolean {
        // 2026-12-13: `writeNow` بترجّع Boolean وكانت بتترمي، والحالة بتتحدث قبل القرص.
        if (!CryptoStore.writeNow(KEY, Masjid.encode(m).toByteArray(Charsets.UTF_8))) {
            WriteFaults.fail("masjid")
            return false
        }
        current = m; loaded = true; damaged = false
        ErrLog.log("MASJID", "saved masjid, offsets=" + m.offsets.size)
        return true
    }

    fun clear(context: Context): Boolean {
        // مفيش delete في CryptoStore: الكتابة الفاضية بتقرأ فاضية، و`decode` بيرجّع null — نفس النتيجة بلا API جديد.
        if (!Guard.safe("masjid-clear", false) { CryptoStore.writeNow(KEY, ByteArray(0)) }) {
            WriteFaults.fail("masjid-clear")
            return false
        }
        current = null; loaded = true; damaged = false
        ErrLog.log("MASJID", "cleared")
        return true
    }

    /** للاختبارات. */
    fun forget() { current = null; loaded = false; damaged = false }
}
