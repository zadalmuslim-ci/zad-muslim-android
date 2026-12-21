package com.zad.mawarith

/**
 * الوصية الواجبة — قانون الوصية رقم 71 لسنة 1946، المواد 76–79 (نصّها في `Sources.W_76..W_79`).
 *
 * ليست إرثاً: هي وصية تُخرج من التركة قبل القسمة (م4: تجهيز ← دين ← وصية ← توزيع)،
 * وتُقدَّم على الوصايا الاختيارية (م78)، وتُحدّ بالثلث (م76).
 *
 * شرط الاستحقاق (م76): أن يكون فرع الولد المتوفى **غير وارث**، وأن يكون الميت لم يعطه
 * بغير عوض قدر ما يجب له. والنصيب = «بقدر ما كان يستحقه هذا الولد ميراثاً» لو كان حياً،
 * أي يُحسب بإدخال الولد المتوفى في الورثة ثم يُؤخذ نصيبه.
 *
 * ما لا يُغطَّى هنا ويُعلن صراحةً: الديون وتنفيذ وصية اختيارية سابقة (مدخل للمستخدم)،
 * وتزاحم الوصايا الاختيارية مع الواجبة (م79–م80) — تُعرض «تحتاج مراجعة» ولا تُخمَّن.
 */
class WasiyyaBranch(
    /** الولد المتوفى في حياة الميت: ابن (true) أم بنت (false). */
    val parentIsSon: Boolean,
    /** أولاد الولد المتوفى الأحياء: ذكور وإناث. */
    val sons: Int,
    val daughters: Int,
    /** م76: «ألا يكون الميت قد أعطاه بغير عوض قدر ما يجب له». */
    val alreadyGiven: Boolean = false
)

class WasiyyaBranchResult(
    val index: Int,
    val hypothetical: Frac,
    val awarded: Frac,
    val skipped: Boolean,
    val skipReason: String,
    val perChild: Map<Heir, Frac>
)

class WasiyyaResult(
    val branches: List<WasiyyaBranchResult>,
    val wajibaTotal: Frac,
    val cappedToThird: Boolean,
    val base: Outcome,
    val heirsAfter: Map<Heir, Frac>,
    val status: Status,
    val reason: String,
    val notes: List<String>,
    val refs: List<String>
)

object Wasiyya {

    private val third = Frac.of(1, 3)

    fun solve(c: Case, branches: List<WasiyyaBranch>): WasiyyaResult {
        val engine = MawarithEngine()
        val base = engine.solve(c)
        val notes = ArrayList<String>()
        val refs = LinkedHashSet<String>()
        refs.add(Sources.W_76); refs.add(Sources.W_77); refs.add(Sources.W_78); refs.add(Sources.A_4)

        val hypo = ArrayList<Pair<WasiyyaBranch, Frac>>()
        val out = ArrayList<WasiyyaBranchResult>()

        for ((i, b) in branches.withIndex()) {
            val kids = b.sons + b.daughters
            if (kids <= 0) {
                out.add(WasiyyaBranchResult(i, Frac.ZERO, Frac.ZERO, true, "لا فرع حي للولد المتوفى", emptyMap()))
                continue
            }
            if (b.alreadyGiven) {
                out.add(WasiyyaBranchResult(i, Frac.ZERO, Frac.ZERO, true,
                    "الميت أعطاه بغير عوض قدر ما يجب له — م76", emptyMap()))
                continue
            }
            val childIsHeir = b.parentIsSon &&
                !c.heirs.containsKey(Heir.SON) &&
                (c.heirs.containsKey(Heir.SON_SON) || c.heirs.containsKey(Heir.SON_DAUGHTER))
            if (childIsHeir) {
                out.add(WasiyyaBranchResult(i, Frac.ZERO, Frac.ZERO, true,
                    "الفرع وارث بالفعل (أبناء الابن يرثون) فلا وصية واجبة — م76", emptyMap()))
                continue
            }

            // نصيب الولد المتوفى لو كان حياً: يُدخل في الورثة ويُحسب له نصيبه.
            val parentHeir = if (b.parentIsSon) Heir.SON else Heir.DAUGHTER
            val withChild = HashMap(c.heirs)
            withChild[parentHeir] = (withChild[parentHeir] ?: 0) + 1
            val hypoOut = engine.solve(Case(c.id + "-h" + i, "فرض تقديري: " + c.title, withChild,
                Options(), emptyMap(), Status.OK, false, emptyList(), "تقدير الوصية الواجبة (م76)"))
            // نصيب الفرد الواحد: لو كان في الورثة إخوة للولد المتوفى فنصيبه هو نصيب الفرد لا نصيب الجماعة.
            val h = hypoOut.shares.firstOrNull { it.heir == parentHeir }?.perHead ?: Frac.ZERO
            hypo.add(b to h)
            out.add(WasiyyaBranchResult(i, h, h, false, "", emptyMap()))
        }

        var total = Frac.ZERO
        for ((_, h) in hypo) total += h

        var capped = false
        val scale: Frac
        if (total > third) {
            capped = true
            scale = third / total
            notes.add("مجموع الوصية الواجبة (" + total + ") زاد على الثلث، فحُدّ بالثلث وقُسم بين الفروع بالمحاصة — م76/م78.")
        } else {
            scale = Frac.ONE
        }

        val finalResults = ArrayList<WasiyyaBranchResult>()
        var awardedTotal = Frac.ZERO
        for (r in out) {
            if (r.skipped) { finalResults.add(r); continue }
            val awarded = r.hypothetical * scale
            awardedTotal += awarded
            val b = branches[r.index]
            val units = b.sons * 2L + b.daughters.toLong()
            val per = LinkedHashMap<Heir, Frac>()
            if (units > 0) {
                if (b.sons > 0) per[Heir.SON] = Frac.of(awarded.n * 2L, awarded.d * units)
                if (b.daughters > 0) per[Heir.DAUGHTER] = Frac.of(awarded.n, awarded.d * units)
            }
            finalResults.add(WasiyyaBranchResult(r.index, r.hypothetical, awarded, false, "", per))
        }

        if (awardedTotal.isPositive())
            notes.add("الوصية الواجبة " + awardedTotal + " تُخرج من التركة قبل القسمة، ويقسم الباقي على الورثة بنسبة فروضهم — م4/م76.")

        val remain = Frac.ONE - awardedTotal
        val heirsAfter = LinkedHashMap<Heir, Frac>()
        for (s in base.shares) {
            if (s.frac.isZero()) continue
            heirsAfter[s.heir] = (heirsAfter[s.heir] ?: Frac.ZERO) + s.frac * remain
        }

        val status = if (base.status == Status.NEEDS_REVIEW) Status.NEEDS_REVIEW else Status.OK
        val reason = if (base.status == Status.NEEDS_REVIEW) base.reason else ""
        if (capped) notes.add("تنبيه: تزاحم الوصايا الاختيارية مع الواجبة (م79–م80) خارج نطاق هذه الحاسبة — يُراجع يدوياً.")

        return WasiyyaResult(finalResults, awardedTotal, capped, base, heirsAfter, status, reason, notes, refs.toList())
    }
}
