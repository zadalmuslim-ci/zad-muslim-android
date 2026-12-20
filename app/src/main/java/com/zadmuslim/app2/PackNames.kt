/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * Pack facts the repair layer needs, kept out of [Packs] on purpose.
 *
 * `Guard.kt` used to call `Packs.manifestKeepNames()` and read `Packs.ready`, while `Packs.kt` calls
 * `Guard.safe(...)` — the two files imported each other. Everything Guard needs is data, so it lives
 * here and `Packs` writes into it: the dependency now runs one way (Packs -> Guard).
 */
object PackNames {
    /** Extracted packs carry the container version in their name, so an app update never reuses a plaintext copy. */
    const val FORMAT = "3"

    private val bundled = listOf("oi_new6.pack")

    /** The manifests the pack layer writes into the data dir (`$name.$FORMAT.manifest`).
     *  Treating them as stray files made the repair pass reopen and re-verify every pack on every launch. */
    fun manifestKeepNames(): Set<String> = (bundled + "fatawa_plain.pack").map { "$it.$FORMAT.manifest" }.toSet()

    /** True once both bundled packs are open. [Packs] publishes it; the self-check reads it. */
    @Volatile private var flag = false

    val ready: Boolean get() = flag

    /** Called from [Packs] only, on the one guarded line that decides readiness. */
    fun publish(v: Boolean) { flag = v }
}
