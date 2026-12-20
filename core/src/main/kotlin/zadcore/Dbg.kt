/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

/** Diagnostics without println: the check harnesses log at FINE, which java.util.logging keeps off by default,
 *  so a release build prints nothing. */
object Dbg {
    private val log = java.util.logging.Logger.getLogger("zadcore")
    /**
     * Never throws. Every call site is a diagnostic inside a catch block, so an exception escaping here would
     * replace the error being reported with a logging error. m?.toString() runs before log.fine is entered, so a
     * value whose toString throws used to escape: that is the bug DbgTest.loggingNullAndObjectsDoesNotThrow pins.
     */
    fun p(m: Any?) { runCatching { log.fine(m?.toString() ?: "null") } }
}
