/* © زاد المسلم · 2026 */
package zadcore

/**
 * ترحيل جدول المراجعة القديم إلى جدول [Hifz] الواحد (٢٠٢٦-١٢-١٢).
 *
 * كان في التطبيق مخزن تقدّم تاني: `HifzSrs` بمفاتيح `srs_<id>` وخمس خانات
 * (`ease|interval|reps|due|lastQ`) والاستحقاق نص ISO. المراجعة هناك ما كانتش بتوصل
 * لـ«ورد المراجعة» ([HifzStore] في التطبيق)، فالتقدّم كان بيتفرّق بين جدولين.
 *
 * الملف ده بيحوّل السجل القديم لـ[Hifz.Item] **بنفس أرقامه**: الفاصل والتكرارات والاستحقاق
 * زي ما هي، والـease مخزّن للعرض. مفيش تقدّم مخترع: سطر تالف بيتشال ويتحسب في
 * [Migration.rejected]، وما بيتحوّلش لعنصر جديد مستحق النهاردة.
 *
 * **أسماء المفاتيح هنا عن قصد:** كود التطبيق مابيشوفش `srs_` خالص (بوابة G155 بتقيس ده)،
 * فمفيش مكان تاني يقدر يكتب مخزن تقدّم موازي.
 */
object HifzLegacy {

    /** فهرس معرّفات الجدول القديم. */
    const val INDEX_KEY = "srs_ids"

    /** بادئة مفتاح كل عنصر في الجدول القديم. */
    const val KEY_PREFIX = "srs_"

    /** علامة إن الترحيل خلص — بتتكتب مرة واحدة، والترحيل ما بيعيدش نفسه. */
    const val MIGRATED_KEY = "hifz.migrated.srs"

    /** عدد خانات السطر القديم. */
    const val FIELDS = 5

    /** حدود الـease المخزّن (بالمية) — نفس حدود [HifzSrs] القديم: ١٫٣٠ إلى ٢٫٥٠. */
    const val MIN_EASE_HUNDREDTHS = 130
    const val MAX_EASE_HUNDREDTHS = 250

    class Migration(val items: List<Hifz.Item>, val adopted: Int, val rejected: Int)

    /** مفتاح العنصر القديم من معرّفه. */
    fun key(id: String): String = KEY_PREFIX + id

    /**
     * عنصر واحد من سطر قديم. `null` = سطر تالف (خانات ناقصة، رقم مش رقم، تاريخ غلط، تقييم برّه ٠–٥).
     * ما بيخمّنش: السطر التالف بيتشال، والباقي بيكمّل.
     */
    fun item(id: String, body: String, today: Int): Hifz.Item? {
        val clean = id.trim()
        if (clean.isEmpty()) return null
        val f = body.split("|")
        if (f.size != FIELDS) return null
        val ease100 = f[0].trim().toIntOrNull() ?: return null
        val interval = f[1].trim().toIntOrNull() ?: return null
        val reps = f[2].trim().toIntOrNull() ?: return null
        val due = epochDay(f[3].trim()) ?: return null
        val lastQ = f[4].trim().toIntOrNull() ?: return null
        if (lastQ < 0 || lastQ > Hifz.TOP_GRADE) return null
        val ease = (ease100.coerceIn(MIN_EASE_HUNDREDTHS, MAX_EASE_HUNDREDTHS) / 100.0)
            .coerceAtLeast(Hifz.MIN_EASE)
        val kind = kindOf(clean)
        val fresh = Hifz.newItem(kind, titleOf(clean), clean, today)
        return fresh.copy(
            due = due,
            ease = ease,
            interval = if (interval < 0) 0 else interval,
            reps = if (reps < 0) 0 else reps,
            lastGrade = lastQ,
        )
    }

    /**
     * ترحيل قائمة كاملة فوق جدول موجود. العنصر اللي معرّفه موجود في الجدول الجديد **بيفضل** —
     * التقدّم الأحدث ما بيترجعش لورا، والترحيل يبقى قابل للتكرار (idempotent) لو العملية اتقطعت.
     */
    fun migrate(legacy: List<Pair<String, String>>, existing: List<Hifz.Item>, today: Int): Migration {
        var items = existing
        var adopted = 0
        var rejected = 0
        for ((id, body) in legacy) {
            val it = item(id, body, today)
            if (it == null) {
                rejected++
                continue
            }
            if (Hifz.byId(items, it.id) != null) continue
            items = items + it
            adopted++
        }
        return Migration(items, adopted, rejected)
    }

    /** نوع العنصر من شكل المعرّف القديم: `٢:٢٥٥` آية، `lesson:<id>` درس، وغيرها متن. */
    fun kindOf(id: String): Hifz.Kind = when {
        id.startsWith("lesson:") -> Hifz.Kind.MATN
        AYAH_ID.matches(id) -> Hifz.Kind.AYAH
        else -> Hifz.Kind.MATN
    }

    /** عنوان مقروء من المعرّف: بادئة `lesson:` بتتشال، والباقي زي ما هو. */
    fun titleOf(id: String): String = if (id.startsWith("lesson:")) id.removePrefix("lesson:") else id

    private val AYAH_ID = Regex("^\\d{1,3}:\\d{1,3}$")

    /** «yyyy-mm-dd» ⇒ يوم مدني، أو null لو التاريخ مش تاريخ حقيقي. */
    fun epochDay(iso: String): Int? {
        val p = iso.split("-")
        if (p.size != 3) return null
        val y = p[0].toIntOrNull() ?: return null
        val m = p[1].toIntOrNull() ?: return null
        val d = p[2].toIntOrNull() ?: return null
        if (y < 1900 || y > 2200 || m !in 1..12 || d !in 1..31) return null
        return Khatma.toEpochDay(y, m, d)
    }
}
