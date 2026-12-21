package com.zad.mawarith

/**
 * المناسخات — الرحبية، باب المناسخة 154–161:
 * «وإن يمت آخر قبل القسمة … فصحح الحساب واعرف سهمه. واجعل له مسألة أخرى كما … قد بين التفصيل فيما قدما».
 *
 * الطريقة المنفَّذة هي عين ما يقوله المتن: تُصحَّح مسألة الميت الأول، ويُعرف سهم من مات من ورثته،
 * ثم تُجعل له مسألة أخرى على ورثته، ويُضرب سهمه في أنصباء مسألته. كل مرحلة تُحسب بقانون المواريث
 * نفسه (م1: يستحق الإرث بموت المورث) — فلا قاعدة مخترعة هنا.
 *
 * الحساب يحتفظ بأسهم الأفراد لا بأسهم الجماعات: سهم من مات هو سهمه هو، لا مجموع إخوته.
 */
class MunasakhatStage(val heirs: Map<Heir, Int>, val options: Options = Options())

class MunasakhatResult(
    val stageOutcomes: List<Outcome>,
    /** أنصباء الورثة الأحياء في التركة كلها بعد كل المراحل (مجموع كل فرد من هذا الصنف). */
    val finalShares: Map<Heir, Frac>,
    /** نصيب الفرد الواحد من كل صنف. */
    val finalPerHead: Map<Heir, Frac>,
    val finalCounts: Map<Heir, Int>,
    /** مقام التصحيح النهائي: أصغر عدد تنقسم عليه كل الأنصباء. */
    val tashihDenominator: Long,
    val status: Status,
    val reason: String,
    val notes: List<String>,
    val refs: List<String>
) {
    fun total(): Frac {
        var s = Frac.ZERO
        for (v in finalShares.values) s += v
        return s
    }
}

object Munasakhat {

    /**
     * @param stages المرحلة الأولى هي تركة الميت الأول، وكل مرحلة بعدها ورثة من مات قبل القسمة.
     * @param deceasedBeforeDivision الوارث الذي مات قبل القسمة، بترتيب المراحل (طولها = stages.size - 1).
     */
    fun solve(stages: List<MunasakhatStage>, deceasedBeforeDivision: List<Heir>): MunasakhatResult {
        require(stages.isNotEmpty()) { "لازم مرحلة واحدة على الأقل" }
        require(deceasedBeforeDivision.size == stages.size - 1) { "عدد المناسخات لازم يساوي عدد المراحل ناقص واحد" }

        val engine = MawarithEngine()
        val outcomes = ArrayList<Outcome>()
        val notes = ArrayList<String>()
        val refs = listOf(Sources.RH_MUNASAKHA, Sources.A_1, Sources.A_4)

        fun stageCase(k: Int, s: MunasakhatStage): Case =
            Case("MN" + k, "مرحلة " + (k + 1), s.heirs, s.options, emptyMap(), Status.OK, false, emptyList(), "مناسخة")

        val first = engine.solve(stageCase(0, stages[0]))
        outcomes.add(first)

        // أسهم الأفراد: لكل وارث قائمة أنصبة، فرد لكل عنصر.
        val holdings = LinkedHashMap<Heir, ArrayList<Frac>>()
        fun addHoldings(o: Outcome) {
            for (s in o.shares) {
                if (s.frac.isZero()) continue
                val lst = holdings.getOrPut(s.heir) { ArrayList() }
                repeat(s.count) { lst.add(s.perHead) }
            }
        }
        addHoldings(first)

        for (k in 1 until stages.size) {
            val dead = deceasedBeforeDivision[k - 1]
            val lst = holdings[dead]
            val shareOfDead: Frac
            if (lst == null || lst.isEmpty()) {
                shareOfDead = Frac.ZERO
            } else {
                shareOfDead = lst.removeAt(lst.size - 1)
                if (lst.isEmpty()) holdings.remove(dead)
            }
            val o = engine.solve(stageCase(k, stages[k]))
            outcomes.add(o)
            if (shareOfDead.isZero()) {
                notes.add("المناسخة " + k + ": " + dead.ar + " ليس وارثاً في المرحلة السابقة — لا سهم ينتقل.")
                continue
            }
            notes.add("المناسخة " + k + ": سهم " + dead.ar + " = " + shareOfDead +
                " ينتقل إلى ورثته بنسبة أنصبائهم في مسألته (الرحبية 154–161).")
            for (s in o.shares) {
                if (s.frac.isZero()) continue
                val target = holdings.getOrPut(s.heir) { ArrayList() }
                repeat(s.count) { target.add(shareOfDead * s.perHead) }
            }
        }

        val finalShares = LinkedHashMap<Heir, Frac>()
        val finalPerHead = LinkedHashMap<Heir, Frac>()
        val finalCounts = LinkedHashMap<Heir, Int>()
        var den = 1L
        for ((h, lst) in holdings) {
            var sum = Frac.ZERO
            for (v in lst) { sum += v; den = lcm(den, v.d) }
            finalShares[h] = sum
            finalPerHead[h] = if (lst.isEmpty()) Frac.ZERO else Frac.of(sum.n, sum.d * lst.size)
            finalCounts[h] = lst.size
        }

        val review = outcomes.firstOrNull { it.status == Status.NEEDS_REVIEW }
        return MunasakhatResult(outcomes, finalShares, finalPerHead, finalCounts, den,
            if (review != null) Status.NEEDS_REVIEW else Status.OK,
            review?.reason ?: "", notes, refs)
    }

    private fun lcm(a: Long, b: Long): Long {
        if (a == 0L || b == 0L) return 1L
        return a / gcd(a, b) * b
    }

    private fun gcd(a0: Long, b0: Long): Long {
        var a = Math.abs(a0); var b = Math.abs(b0)
        while (b != 0L) { val t = a % b; a = b; b = t }
        return if (a == 0L) 1L else a
    }
}
