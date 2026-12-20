/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zpk

/** Diagnostics without println: the pack tools log at FINE, off by default, so a release build prints nothing. */
object Dbg {
    private val log = java.util.logging.Logger.getLogger("zpk")
    fun p(m: Any?) { log.fine(m?.toString() ?: "null") }
}
