package zadcore

/**
 * منطق «مصحف يتكيّف مع حفظك»: أي آيات تتخفي وأيها تظهر.
 *
 * الفكرة: المستخدم بيعلّم الآيات اللي حفظها، والشاشة بتخفي الباقي عشان يختبر نفسه. الحساب هنا
 * **منطق نقي** — بيتقاس على الـJVM من غير أندرويد ولا واجهة.
 *
 * **قاعدة الأمان:** لو مفيش ولا آية معلّمة في السورة، **مفيش حاجة تتخفي**. شاشة كلها صناديق فاضية
 * مش «مصحف بيتكيّف»، دي مصحف اتقفل. الشاشة بتقول للمستخدم يعلّم الأول.
 */
object HifzHide {

    /** تمثيل فاضي — ملف مش موجود أو سورة بلا تعليم. */
    const val EMPTY = ""

    /**
     * يقرا «1-3,7,9» إلى {1,2,3,7,9}. متسامح: أي جزء تالف بيتشال، والسطر كله مش بيرمي.
     * الأرقام ≤ ٠ بتتشال — مفيش آية رقم صفر.
     */
    fun parse(raw: String): Set<Int> {
        val out = LinkedHashSet<Int>()
        for (part in raw.split(',')) {
            val t = part.trim()
            if (t.isEmpty()) continue
            val dash = t.indexOf('-')
            if (dash > 0) {
                val a = t.substring(0, dash).trim().toIntOrNull()
                val b = t.substring(dash + 1).trim().toIntOrNull()
                if (a != null && b != null && a <= b) {
                    for (i in a..b) out.add(i)
                } else if (a != null) {
                    out.add(a)
                }
            } else {
                val n = t.toIntOrNull()
                if (n != null) out.add(n)
            }
        }
        return out.filter { it > 0 }.toSet()
    }

    /** العكس: {1,2,3,7} ⇒ «1-3,7». مرتّب دائمًا، فالملف على القرص ما بيتغيّرش بترتيب الإدخال. */
    fun format(set: Set<Int>): String {
        val s = set.filter { it > 0 }.sorted()
        if (s.isEmpty()) return EMPTY
        val sb = StringBuilder()
        var i = 0
        while (i < s.size) {
            var j = i
            while (j + 1 < s.size && s[j + 1] == s[j] + 1) j++
            if (sb.isNotEmpty()) sb.append(',')
            if (j == i) {
                sb.append(s[i])
            } else {
                sb.append(s[i]).append('-').append(s[j])
            }
            i = j + 1
        }
        return sb.toString()
    }

    /** تعليم/إلغاء تعليم آية واحدة. */
    fun toggle(set: Set<Int>, ayah: Int): Set<Int> =
        if (ayah <= 0) set else if (set.contains(ayah)) set - ayah else set + ayah

    /**
     * true = الآية تتخفي. الفهرس صفري: العنصر ٠ هو الآية ١.
     * لو [memorized] فاضية ⇒ كله false (شوف قاعدة الأمان فوق).
     */
    fun hideMask(count: Int, memorized: Set<Int>): List<Boolean> {
        if (count <= 0) return emptyList()
        if (memorized.isEmpty()) return List(count) { false }
        return (1..count).map { !memorized.contains(it) }
    }

    /** «محفوظ ٣ من ٧» — الأرقام بتتحوّل عربي في الشاشة، مش هنا. */
    fun summary(count: Int, memorized: Set<Int>): String {
        val n = (1..count).count { memorized.contains(it) }
        return "محفوظ " + n + " من " + count
    }
}
