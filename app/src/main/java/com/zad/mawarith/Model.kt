package com.zad.mawarith

/**
 * حاسبة المواريث — نموذج البيانات الأساسي.
 * المرجع: قانون المواريث المصري 77/1943 (آخر تعديل 2017) + الفقه الحنفي (الفرائض السراجية).
 * لا يحتوي هذا الملف أي معادلة؛ القواعد في MawarithEngine.kt وكل ثابت بمصدره في Sources.kt.
 */

/** كسر عادي دقيق (بلا فواصل عشرية) — كل الحساب بالفئران. */
class Frac private constructor(val n: Long, val d: Long) : Comparable<Frac> {

    companion object {
        val ZERO = Frac(0, 1)
        val ONE = Frac(1, 1)

        fun of(n: Long, d: Long): Frac {
            require(d != 0L) { "مقام صفري" }
            val sign = if (d < 0) -1 else 1
            val nn = n * sign
            val dd = d * sign
            val g = gcd(Math.abs(nn), dd)
            return Frac(nn / g, dd / g)
        }

        fun parse(s: String): Frac {
            val t = s.trim()
            if (t.contains('/')) {
                val p = t.split('/')
                return of(p[0].trim().toLong(), p[1].trim().toLong())
            }
            return of(t.toLong(), 1)
        }

        private fun gcd(a: Long, b: Long): Long = if (b == 0L) (if (a == 0L) 1L else a) else gcd(b, a % b)
    }

    operator fun plus(o: Frac) = of(n * o.d + o.n * d, d * o.d)
    operator fun minus(o: Frac) = of(n * o.d - o.n * d, d * o.d)
    operator fun times(o: Frac) = of(n * o.n, d * o.d)
    operator fun div(o: Frac) = of(n * o.d, d * o.n)

    fun isZero(): Boolean = n == 0L
    fun isPositive(): Boolean = n > 0L

    override fun compareTo(other: Frac): Int = (n * other.d).compareTo(other.n * d)
    override fun equals(other: Any?): Boolean = other is Frac && n == other.n && d == other.d
    override fun hashCode(): Int = (n * 31 + d).toInt()
    override fun toString(): String = if (d == 1L) "$n" else "$n/$d"

    /** نسبة مئوية مقربة للعرض فقط (لا تدخل في أي حكم). */
    fun percent(): String {
        val v = n.toDouble() * 100.0 / d.toDouble()
        return String.format("%.4f", v).trimEnd('0').trimEnd('.')
    }
}

/** أصحاب الفروض والعصبة وذوو الأرحام. */
enum class Heir(val ar: String, val male: Boolean) {
    HUSBAND("الزوج", true),
    WIFE("الزوجة", false),
    SON("الابن", true),
    KHANTHA("الخنثى المشكل", true),
    UNBORN("الحمل", true),
    DAUGHTER("البنت", false),
    SON_SON("ابن الابن", true),
    SON_DAUGHTER("بنت الابن", false),
    FATHER("الأب", true),
    MOTHER("الأم", false),
    GRANDFATHER("الجد الصحيح", true),
    GRANDMOTHER_MAT("الجدة (أم الأم)", false),
    GRANDMOTHER_PAT("الجدة (أم الأب)", false),
    FULL_BROTHER("الأخ الشقيق", true),
    FULL_SISTER("الأخت الشقيقة", false),
    PAT_BROTHER("الأخ لأب", true),
    PAT_SISTER("الأخت لأب", false),
    MAT_BROTHER("الأخ لأم", true),
    MAT_SISTER("الأخت لأم", false),
    FULL_NEPHEW("ابن الأخ الشقيق", true),
    PAT_NEPHEW("ابن الأخ لأب", true),
    FULL_UNCLE("العم الشقيق", true),
    PAT_UNCLE("العم لأب", true),
    FULL_COUSIN("ابن العم الشقيق", true),
    PAT_COUSIN("ابن العم لأب", true),
    // ذوو الأرحام — الصنف الأول (م31)
    DAUGHTER_SON("ابن البنت", true),
    DAUGHTER_DAUGHTER("بنت البنت", false),
    // ذوو الأرحام — الصنف الثاني (م31)
    FALSE_GRANDFATHER("الجد غير الصحيح", true),
    FALSE_GRANDMOTHER("الجدة غير الصحيحة", false),
    // ذوو الأرحام — الصنف الثالث (م31) — ترتيب الطوائف يحتاج مراجعة
    MAT_NEPHEW("ابن الأخ لأم", true),
    SISTER_SON("ابن الأخت", true),
    SISTER_DAUGHTER("بنت الأخت", false),
    BROTHER_DAUGHTER("بنت الأخ", false),
    // ذوو الأرحام — الصنف الرابع، الطائفة الأولى (م31/م35)
    // الطائفة الأولى — بقوة القرابة الصريحة (م35: «قدم أقواهم قرابة… لأبوين ثم لأب ثم لأم»)
    T1_UNCLE_ABWYN("العم لأبوين", true),
    T1_UNCLE_AB("العم لأب", true),
    T1_UNCLE_UM("العم لأم", true),
    T1_AUNT_ABWYN("العمة لأبوين", false),
    T1_AUNT_AB("العمة لأب", false),
    T1_AUNT_UM("العمة لأم", false),
    T1_KHAL_ABWYN("الخال لأبوين", true),
    T1_KHAL_AB("الخال لأب", true),
    T1_KHAL_UM("الخال لأم", true),
    T1_KHALA_ABWYN("الخالة لأبوين", false),
    T1_KHALA_AB("الخالة لأب", false),
    T1_KHALA_UM("الخالة لأم", false),
    // ذوو الأرحام — الصنف الرابع، الطائفة الثانية (م31/م36)
    // الطائفة الثانية — بقوة صريحة (م36: ولد العاصب أولى من ولد ذي الرحم)
    T2_PAT_M_ASB("الطائفة الثانية — فريق الأب (ذكر) ولد عاصب", true),
    T2_PAT_M_RHM("الطائفة الثانية — فريق الأب (ذكر) ولد ذي رحم", true),
    T2_PAT_F_ASB("الطائفة الثانية — فريق الأب (أنثى) ولد عاصب", false),
    T2_PAT_F_RHM("الطائفة الثانية — فريق الأب (أنثى) ولد ذي رحم", false),
    T2_MAT_M_ASB("الطائفة الثانية — فريق الأم (ذكر) ولد عاصب", true),
    T2_MAT_M_RHM("الطائفة الثانية — فريق الأم (ذكر) ولد ذي رحم", true),
    T2_MAT_F_ASB("الطائفة الثانية — فريق الأم (أنثى) ولد عاصب", false),
    T2_MAT_F_RHM("الطائفة الثانية — فريق الأم (أنثى) ولد ذي رحم", false),
    // ذوو الأرحام — الصنف الرابع، الطائفة الثالثة (أعمام الأب والأم وأخوالهما وخالاتهما — م31/م35)
    // الطائفة الثالثة — بقوة القرابة الصريحة (م35: «فمن كان لأبوين فهو أولى ممن كان لأب،
    // ومن كان لأب فهو أولى ممن كان لأم»). الخانة الواحدة ما تجمعش قوتين.
    T3_PAT_M_ABWYN("الطائفة الثالثة — فريق الأب (ذكر) لأبوين", true),
    T3_PAT_M_AB("الطائفة الثالثة — فريق الأب (ذكر) لأب", true),
    T3_PAT_M_UM("الطائفة الثالثة — فريق الأب (ذكر) لأم", true),
    T3_PAT_F_ABWYN("الطائفة الثالثة — فريق الأب (أنثى) لأبوين", false),
    T3_PAT_F_AB("الطائفة الثالثة — فريق الأب (أنثى) لأب", false),
    T3_PAT_F_UM("الطائفة الثالثة — فريق الأب (أنثى) لأم", false),
    T3_MAT_M_ABWYN("الطائفة الثالثة — فريق الأم (ذكر) لأبوين", true),
    T3_MAT_M_AB("الطائفة الثالثة — فريق الأم (ذكر) لأب", true),
    T3_MAT_M_UM("الطائفة الثالثة — فريق الأم (ذكر) لأم", true),
    T3_MAT_F_ABWYN("الطائفة الثالثة — فريق الأم (أنثى) لأبوين", false),
    T3_MAT_F_AB("الطائفة الثالثة — فريق الأم (أنثى) لأب", false),
    T3_MAT_F_UM("الطائفة الثالثة — فريق الأم (أنثى) لأم", false),
    // ذوو الأرحام — الصنف الرابع، الطائفة الرابعة (أولاد الطائفة الثالثة + بنات أعمام الأب — م31/م36)
    // الطائفة الرابعة — بقوة صريحة (م36: «فإن كانوا مختلفين قدم ولد العاصب على ولد ذي الرحم»)
    T4_PAT_M_ASB("الطائفة الرابعة — فريق الأب (ذكر) ولد عاصب", true),
    T4_PAT_M_RHM("الطائفة الرابعة — فريق الأب (ذكر) ولد ذي رحم", true),
    T4_PAT_F_ASB("الطائفة الرابعة — فريق الأب (أنثى) ولد عاصب", false),
    T4_PAT_F_RHM("الطائفة الرابعة — فريق الأب (أنثى) ولد ذي رحم", false),
    T4_MAT_M_ASB("الطائفة الرابعة — فريق الأم (ذكر) ولد عاصب", true),
    T4_MAT_M_RHM("الطائفة الرابعة — فريق الأم (ذكر) ولد ذي رحم", true),
    T4_MAT_F_ASB("الطائفة الرابعة — فريق الأم (أنثى) ولد عاصب", false),
    T4_MAT_F_RHM("الطائفة الرابعة — فريق الأم (أنثى) ولد ذي رحم", false),
    // ذوو الأرحام — الصنف الرابع، الطائفة الخامسة (أعمام الأجداد والجدات — م31/م35)
    // الطائفة الخامسة — بقوة القرابة الصريحة (م35 تطبّق على الثالثة والخامسة)
    T5_PAT_M_ABWYN("الطائفة الخامسة — فريق الأب (ذكر) لأبوين", true),
    T5_PAT_M_AB("الطائفة الخامسة — فريق الأب (ذكر) لأب", true),
    T5_PAT_M_UM("الطائفة الخامسة — فريق الأب (ذكر) لأم", true),
    T5_PAT_F_ABWYN("الطائفة الخامسة — فريق الأب (أنثى) لأبوين", false),
    T5_PAT_F_AB("الطائفة الخامسة — فريق الأب (أنثى) لأب", false),
    T5_PAT_F_UM("الطائفة الخامسة — فريق الأب (أنثى) لأم", false),
    T5_MAT_M_ABWYN("الطائفة الخامسة — فريق الأم (ذكر) لأبوين", true),
    T5_MAT_M_AB("الطائفة الخامسة — فريق الأم (ذكر) لأب", true),
    T5_MAT_M_UM("الطائفة الخامسة — فريق الأم (ذكر) لأم", true),
    T5_MAT_F_ABWYN("الطائفة الخامسة — فريق الأم (أنثى) لأبوين", false),
    T5_MAT_F_AB("الطائفة الخامسة — فريق الأم (أنثى) لأب", false),
    T5_MAT_F_UM("الطائفة الخامسة — فريق الأم (أنثى) لأم", false),
    // ذوو الأرحام — الصنف الرابع، الطائفة السادسة (أولاد الطائفة الخامسة — م31/م36)
    // الطائفة السادسة — بقوة صريحة (م36: «وتطبق أحكام الفقرتين السابقتين على الطائفتين الرابعة والسادسة»)
    T6_PAT_M_ASB("الطائفة السادسة — فريق الأب (ذكر) ولد عاصب", true),
    T6_PAT_M_RHM("الطائفة السادسة — فريق الأب (ذكر) ولد ذي رحم", true),
    T6_PAT_F_ASB("الطائفة السادسة — فريق الأب (أنثى) ولد عاصب", false),
    T6_PAT_F_RHM("الطائفة السادسة — فريق الأب (أنثى) ولد ذي رحم", false),
    T6_MAT_M_ASB("الطائفة السادسة — فريق الأم (ذكر) ولد عاصب", true),
    T6_MAT_M_RHM("الطائفة السادسة — فريق الأم (ذكر) ولد ذي رحم", true),
    T6_MAT_F_ASB("الطائفة السادسة — فريق الأم (أنثى) ولد عاصب", false),
    T6_MAT_F_RHM("الطائفة السادسة — فريق الأم (أنثى) ولد ذي رحم", false),
    // العصبة السببية (م39/م40) — بالولاء لا بالنسب
    MOLA_MASTER("المعتِق — مولى العتاقة", true),
    MOLA_MASTER_KIN("عصبة المعتق", true),
    // جهة القرابة صريحة — الصنف الثاني (م33) والطائفة الثانية (م36)
    FALSE_GRANDFATHER_PAT("الجد غير الصحيح — فريق الأب", true),
    FALSE_GRANDMOTHER_PAT("الجدة غير الصحيحة — فريق الأب", false),
    FALSE_GRANDFATHER_MAT("الجد غير الصحيح — فريق الأم", true),
    FALSE_GRANDMOTHER_MAT("الجدة غير الصحيحة — فريق الأم", false),
}

/** طريق الإرث. */
enum class Basis(val ar: String) {
    FARD("فرض"),
    ASABA("تعصيب بالنفس"),
    ASABA_GH("عصبة بالغير"),
    ASABA_MAA("عصبة مع الغير"),
    RADD("رد"),
    ARHAM("ذوو الأرحام"),
    MAHRUM("محروم بمانع"),
    MAHJOOB("محجوب"),
    MAUQUF("موقوف (حمل أو مفقود)"),
    NONE("لا شيء")
}

class Share(
    val heir: Heir,
    val count: Int,
    val frac: Frac,
    val basis: Basis,
    val perHead: Frac,
    val refs: List<String>,
    val note: String = ""
)

enum class Status { OK, NEEDS_REVIEW }

class Divergence(
    val topic: String,
    val law: String,
    val hanafi: String,
    val refs: List<String>
)

/**
 * حجب النقصان: وارث له أهلية الإرث لكنه ينتقل من فرض إلى أقل منه لوجود وارث آخر (م23).
 * مثال: الزوج من النصف إلى الربع بالفرع الوارث (م11)، والأم من الثلث إلى السدس (م14).
 */
class HajbNuqsan(
    val heir: Heir,
    val from: Frac,
    val to: Frac,
    val cause: String,
    val refs: List<String>
)

/**
 * تصحيح المسألة: أصغر مضاعف يجعل نصيب كل فرد من الورثة عدداً صحيحاً من الأسهم.
 * المصدر: الرحبية، باب تصحيح المسائل (١٣٦–١٥٣) — «وإن تر السهام ليست تنقسم على ذوي الميراث فاتبع ما رسم».
 *
 * asl     = أصل المسألة (بعد العول إن وقع)
 * multiplier = جزء السهم الذي يضرب فيه الأصل
 * total   = أصل المسألة المصحح = asl × multiplier
 * perHeadUnits = نصيب الفرد الواحد بعد التصحيح (سهام صحيحة)
 */
class Tashih(
    val asl: Long,
    val multiplier: Long,
    val total: Long,
    val perHeadUnits: Map<Heir, Long>
) {
    val needsCorrection: Boolean get() = multiplier != 1L
    fun text(): String =
        if (!needsCorrection) "المسألة صحيحة من " + total + " بلا تصحيح"
        else "المسألة صحيحة من " + total + " (أصلها " + asl + " × " + multiplier + " للتصحيح)"
}

class Excluded(val heir: Heir, val reason: String, val mahrum: Boolean)

class Outcome(
    val shares: List<Share>,
    val excluded: List<Excluded>,
    val asl: Long,
    val awlFrom: Long?,
    val awlTo: Long?,
    val raddApplied: Boolean,
    val arhamApplied: Boolean,
    val status: Status,
    val reason: String,
    val divergences: List<Divergence>,
    val notes: List<String>,
    val tashih: Tashih = Tashih(1L, 1L, 1L, emptyMap()),
    val hajbNuqsan: List<HajbNuqsan> = emptyList()
) {
    fun fractionOf(h: Heir): Frac {
        var acc = Frac.ZERO
        for (s in shares) if (s.heir == h) acc += s.frac
        return acc
    }

    fun total(): Frac {
        var acc = Frac.ZERO
        for (s in shares) acc += s.frac
        return acc
    }

    fun has(h: Heir): Boolean = shares.any { it.heir == h }
}

/** خيارات الحالة: الأحوال الخاصة المنصوص عليها في القانون. */
class Options(
    val khantha: Int = 0,                    // خنثى مشكل — م46
    val missing: Heir? = null,               // مفقود من الورثة — م45
    val pregnancy: Boolean = false,          // حمل موجود — م42
    val blocked: Set<Heir> = emptySet(),     // محرومون بمانع: قاتل (م5) أو مخالف دين (م6)
    val illegitimate: Boolean = false,       // ولد زنا أو ولد لعان — لا نسب من الأب (م47)
    val motherNotFreeborn: Boolean = false   // م39(٣): الأم غير حرة الأصل — شرط الجرّ غير ممثَّل
)

class Case(
    val id: String,
    val title: String,
    val heirs: Map<Heir, Int>,
    val options: Options,
    val expected: Map<Heir, String>,
    val expectStatus: Status,
    val expectDivergence: Boolean,
    val refs: List<String>,
    val source: String
)
