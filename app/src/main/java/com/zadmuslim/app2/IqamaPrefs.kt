/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context

/**
 * فروق الإقامة المعتادة عند المستخدم (٢٠٢٦-١٢-١٢، قرار الوكيل) — **تفضيل، مش ادعاء عن مسجد**.
 *
 * ليه موجودة: ملف المساجد الأوفلاين (`mosques_eg.tsv.gz.bin`) فيه اسم وإحداثيات بس، ومفيش فيه
 * أذان ولا إقامة ولا فروق. فأي رقم إقامة من غير المستخدم = رقم مخترع. اللي بنعمله هنا إن
 * المستخدم يسجّل فروقه المعتادة مرة واحدة، وتبقى **نقطة بداية** لأي مسجد يختاره ويقدر يعدّلها
 * لكل مسجد على حدة.
 *
 * **الشرط الحاكم:** الواجهة ما تقولش إن دي مواقيت المسجد الفعلية. بتقول «تفضيلاتك — المسجد
 * ممكن يختلف». الفرق بين تفضيل وادعاء، ومحمد طلب عدم التخمين في المحتوى الديني.
 *
 * الترميز نفس ترميز [Masjid] (`fajr:20,dhuhr:14`) عشان مسار واحد يفك الاتنين، والدوال هنا
 * نقية (بلا Context) فبتتختبر على الـJVM. صفر شبكة، صفر صلاحية.
 */
object IqamaPrefs {

    /** مفتاح المخزن المشفّر — نفس مخزن الإعدادات. */
    const val KEY = "iqama.prefs"

    /** ترميز الفروق المعروفة بس. الصفر = «مش محددة» وما بيتخزّنش. */
    fun encode(offsets: Map<String, Int>): String =
        PrayerAlarms.PRAYERS.mapNotNull { p ->
            val v = IqamaRules.of(p, offsets[p] ?: IqamaRules.NONE)
            if (v == IqamaRules.NONE) null else p + ":" + v
        }.joinToString(",")

    /** فك الترميز — أي خانة تالفة بتتخطّى، والقيمة الفاضية = مفيش تفضيلات. */
    fun decode(text: String?): Map<String, Int> {
        if (text.isNullOrBlank()) return emptyMap()
        val out = HashMap<String, Int>()
        for (kv in text.split(",")) {
            val i = kv.indexOf(':')
            if (i <= 0) continue
            val p = kv.substring(0, i).trim()
            val v = kv.substring(i + 1).trim().toIntOrNull() ?: continue
            val ok = IqamaRules.of(p, v)
            if (ok != IqamaRules.NONE) out[p] = ok
        }
        return out
    }

    fun load(context: Context): Map<String, Int> =
        Guard.safe("iqama-prefs-read", emptyMap<String, Int>()) {
            decode(CryptoStore.read(KEY)?.let { String(it, Charsets.UTF_8) })
        }

    /** `false` = الحفظ فشل (والسطر «saved» ما بيتكتبش). الشاشة بتقرا من المخزن بعد الكتابة. */
    fun save(context: Context, offsets: Map<String, Int>): Boolean {
        val ok = Guard.safe("iqama-prefs-write", false) {
            CryptoStore.writeNow(KEY, encode(offsets).toByteArray(Charsets.UTF_8))
        }
        if (ok) ErrLog.log("IQAMA", "preferences saved: " + offsets.size + " prayer(s)")
        else WriteFaults.fail("iqama-prefs")
        return ok
    }

    /** نسخة بفرق صلاة واحدة (للتعديل من الشاشة). */
    fun with(offsets: Map<String, Int>, prayer: String, minutes: Int): Map<String, Int> {
        val m = HashMap(offsets)
        val v = IqamaRules.of(prayer, minutes)
        if (v == IqamaRules.NONE) m.remove(prayer) else m[prayer] = v
        return m
    }

    /** فرق الصلاة من التفضيلات، أو [IqamaRules.NONE]. */
    fun offset(offsets: Map<String, Int>, prayer: String): Int =
        IqamaRules.of(prayer, offsets[prayer] ?: IqamaRules.NONE)
}
