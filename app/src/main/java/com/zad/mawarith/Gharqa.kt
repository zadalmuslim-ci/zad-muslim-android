package com.zad.mawarith

/**
 * الغرقى والهدمى والحرقى — قانون 77/1943 م3 + الرحبية 166–168:
 * «وإن يمت قوم بهدم أو غرق … ولم يكن يعلم حال السابق. فلا تورث زاهقاً من زاهق. وعدّهم كأنهم أجانب».
 *
 * القاعدة: من ماتوا في حادث واحد ولا يُعلم أيّهم مات أولاً لا يرث بعضهم من بعض؛
 * فتُقسم تركة كل واحد منهم على ورثته الأحياء فقط، والمتوفى الآخر في الحادث يُعامل كأنه أجنبي.
 *
 * هذا ليس تخميناً: العدد يُحسب بقانون المواريث نفسه بعد إخراج من مات معه.
 */
class IncidentPerson(val id: String, val heirs: Map<Heir, Int>, val options: Options = Options())

class GharqaResult(
    val id: String,
    /** الوارثون الذين أُخرجوا لأنهم ماتوا في الحادث نفسه. */
    val removed: List<Heir>,
    val outcome: Outcome,
    val note: String
)

object Gharqa {

    /**
     * @param people كل من مات في الحادث، ولكل واحد ورثته.
     * @param deadAmongHeirs لكل شخص: خانات الورثة التي تمثل من مات معه في الحادث (تُخرج من ورثته).
     */
    fun solve(people: List<IncidentPerson>, deadAmongHeirs: Map<String, List<Heir>>): List<GharqaResult> {
        val engine = MawarithEngine()
        val out = ArrayList<GharqaResult>()
        for (p in people) {
            val removed = deadAmongHeirs[p.id] ?: emptyList()
            val heirs = HashMap(p.heirs)
            for (h in removed) heirs.remove(h)
            val o = engine.solve(Case("GH-" + p.id, "تركة " + p.id, heirs, p.options, emptyMap(),
                Status.OK, false, listOf(Sources.A_3, Sources.RH_GHARQA), "غرقى"))
            val note = if (removed.isEmpty())
                "لا أحد من ورثته مات معه في الحادث — التركة توزع كما هي."
            else
                "أُخرج " + removed.joinToString("، ") { it.ar } + " لأنه مات في الحادث نفسه، ولا استحقاق لأحدهما في تركة الآخر — م3 والرحبية 166–168."
            out.add(GharqaResult(p.id, removed, o, note))
        }
        return out
    }
}
