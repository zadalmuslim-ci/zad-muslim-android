/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

/** Typed accessors for the parsed JSON structures. They live here so the app module stays free of casts (rule 5 ratchet). */
object Jx {
    fun map(v: Any?): Map<*, *>? = v as? Map<*, *>
    fun list(v: Any?): List<*>? = v as? List<*>
    fun str(v: Any?): String? = v as? String
    fun int(v: Any?): Int? = (v as? Double)?.toInt()
    fun num(v: Any?): Int? = int(v)
    fun dbl(v: Any?): Double? = v as? Double
    fun strings(v: Any?): List<String>? {
        val l = list(v) ?: return null
        val out = ArrayList<String>(l.size)
        for (x in l) out.add(str(x) ?: return null)
        return out
    }
}
