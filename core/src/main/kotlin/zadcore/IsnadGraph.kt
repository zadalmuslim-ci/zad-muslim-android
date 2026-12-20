/* © زاد المسلم · 2026 */
package zadcore

/**
 * شبكة الإسناد: السلسلة اللي استخرجها [IsnadParser] تتحوّل رسمًا — دواير وخطوط — بلا أي معلومة جديدة.
 *
 * القواعد:
 *  - **الاسم زي ما هو في النص.** العقدة بتحمل نص المصنف حرفيًا، ومفتاحها الشكل المطبَّع للدمج.
 *  - **الدمج لما الراوي يتكرر في نفس الحديث** (أسانيد متعددة لنفس الحديث): عقدة واحدة، وخطوط أكتر —
 *    وده اللي بيخلّي الشكل شبكة مش خط.
 *  - **مفيش دورة.** لو الدمج هيعمل حلقة (راوي قبل راوٍ وبعده) بنسيب عقدة تانية بنفس الاسم وبنعدّها
 *    [IsnadGraph.repeats]، لأن الرسم بدورة واحدة بيبقى كذبة على القارئ.
 *  - الرقم اللي بيتعرض في كل عقدة (سنة الوفاة) مش من هنا: بتيجي من [DeathYears] على مصدرها.
 */
class IsnadNode(
    /** المفتاح المطبَّع اللي بيتقاس بيه التكرار. */
    val key: String,
    /** الاسم كما كتبه المصنف. */
    val name: String,
    /** صيغة الأداء اللي قبله في النص («حدثنا» · «عن» …). */
    val via: String,
    /** موضعه في نص الحديث. */
    val at: Int,
    /** كام مرة ظهر في السلسلة (١ = مرة واحدة). */
    val occurrences: Int,
    /** الراوي ده هو لفظ النبي ﷺ. */
    val prophet: Boolean,
)

/** خط من راوٍ لمن فوقه في السند. */
class IsnadEdge(val from: Int, val to: Int, val via: String)

class IsnadGraph(
    val nodes: List<IsnadNode>,
    val edges: List<IsnadEdge>,
    /** كام راويًا اتدمج في عقدة موجودة. */
    val merges: Int,
    /** كام عقدة اتكررت بالاسم بس ما اتدمجتش (عشان ما تعملش دورة). */
    val repeats: Int,
    /** عدد الخطوط المتقاطعة: خطوط بتوصل لنفس العقدة من أكتر من أصل — ده معنى «شبكة». */
    val crossings: Int,
) {
    val nodeCount: Int get() = nodes.size
    val edgeCount: Int get() = edges.size
}

object IsnadGraphs {

    private val PROPHET = setOf("رسول الله", "النبي", "نبي الله")

    /** الرسم من نتيجة تحليل جاهزة. */
    fun of(parse: IsnadParse): IsnadGraph {
        val nodes = ArrayList<IsnadNode>(parse.narrators.size)
        val edges = ArrayList<IsnadEdge>(parse.narrators.size)
        val byKey = LinkedHashMap<String, Int>()
        var merges = 0
        var repeats = 0
        var last = -1
        for (n in parse.narrators) {
            val key = SearchNorm.norm(n.name).trim()
            val prophet = key in PROPHET
            var idx = if (key.isEmpty()) -1 else byKey[key] ?: -1
            // التكرار المتتالي (نفس الراوي ورا نفسه) بيتدمج؛ التكرار البعيد بيتدمج بس لو مش هيعمل دورة.
            if (idx >= 0 && idx != last && reaches(edges, idx, last)) {
                // الدمج هيعمل دورة (أو المفتاح فاضي): عقدة تانية بالاسم نفسه، والعدّاد بيقول كده.
                idx = -1
                repeats++
            }
            if (idx >= 0) {
                val old = nodes[idx]
                nodes[idx] = IsnadNode(old.key, old.name, old.via, old.at, old.occurrences + 1, old.prophet)
                merges++
            } else {
                nodes.add(IsnadNode(key, n.name, n.via, n.start, 1, prophet))
                idx = nodes.size - 1
                if (key.isNotEmpty() && !byKey.containsKey(key)) byKey[key] = idx
            }
            if (last >= 0 && last != idx) edges.add(IsnadEdge(last, idx, n.via))
            last = idx
        }
        val inbound = IntArray(nodes.size)
        for (e in edges) inbound[e.to]++
        val crossings = inbound.count { it > 1 }
        return IsnadGraph(nodes, edges, merges, repeats, crossings)
    }

    /** الرسم من نص حديث مباشرة. */
    fun ofText(text: String?): IsnadGraph = of(IsnadParser.parse(text))

    /** هل [from] بيوصل لـ[to] في الخطوط الحالية؟ (بيمنع الدورة قبل ما تتكوّن) */
    private fun reaches(edges: List<IsnadEdge>, from: Int, to: Int): Boolean {
        if (from < 0 || to < 0) return false
        if (from == to) return true
        val seen = HashSet<Int>()
        val stack = ArrayDeque<Int>()
        stack.addLast(from)
        while (stack.isNotEmpty()) {
            val x = stack.removeLast()
            if (x == to) return true
            if (!seen.add(x)) continue
            for (e in edges) if (e.from == x) stack.addLast(e.to)
        }
        return false
    }
}
