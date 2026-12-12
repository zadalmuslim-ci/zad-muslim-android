/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File

/**
 * One way for a test to open a shipped pack, whichever container the tree currently carries.
 *
 * The tree normally holds the v2 (plaintext) containers, because the JVM tests have no keystore. Packaging swaps in
 * the v3 containers plus keys.bin (tools/stage_packs.py). A test that opened the file directly therefore failed the
 * moment the tree was sealed, which made "tests on v2, then seal" a rule somebody had to remember (measured
 * 2026-12-10: VolIntegrityTest threw ZpkCorruptException on a sealed tree). This opens either shape: a plaintext
 * container as it is, a sealed one with its DEK from the shipped keys.bin under the release-certificate pin, which is
 * a constant in the code — no keystore, no device key.
 *
 * مقيس 2026-12-11، ومصحَّح 2026-12-12: المفتاح **مشتق من مادة منشورة** — البصمة المكتوبة في
 * `CertPolicy.kt` وفي `.github/workflows/ci-apk.yml` (بقت `96b3e0aa…`، وكانت `0bb9dec6…` وهي
 * **نص لا شهادة**: دخل مع استيراد الشجرة قبل ما أي مفتاح يتولّد، والباكات اتشفّرت منه)،
 * و`keys.bin` مشحون مع الـAPK. يعني ده
 * **تشويش (obfuscation) مش سر**: اللي معاه الـAPK بيشتق نفس الـDEK. القيمة إن إعادة تغليف
 * الـAPK بمفتاح تاني ما بتفتحش الباكات — ده اللي بيتحقق منه التست، مش سرية المحتوى.
 * وفكّيت `keys.bin` بالخوارزمية دي نفسها: 2/2 مفتوح بالـpin ده (المعرّفين `fatawa_plain` و
 * `oi_new6` — وهما الوحيدين في الملف)، فـ`dekFor` مش بترجّع null إلا لمعرّف مش موجود فيه.
 */
object TestPacks {
    private const val BUDGET = 32L shl 20

    fun open(f: File, id: String): zpk.ZpkReader {
        val plain = runCatching { zpk.ZpkReader.open(f, BUDGET, id, null) }.getOrNull()
        if (plain != null && !plain.encrypted) return plain
        plain?.close()
        val keys = File(f.parentFile, "keys.bin")
        check(keys.isFile) {
            "pack ${f.name} is sealed but ${keys.path} is missing: run tools/stage_packs.py, or --revert for the test tree"
        }
        // الترتيب (نص، معرّف، pin) — كان مقلوب هنا فبيرجع null بصمت وبيقول «مفيش مفتاح».
        // dekFor, not openWith: the ring is a singleton shared by every class in the JVM fork, and a DEK left in it
        // makes CryptoOpenTest's "a wrong certificate unwraps nothing" fail in a later class.
        val dek = KeyRing.dekFor(keys.readText(Charsets.US_ASCII), id, SignatureGuard.EXPECTED_CERT_SHA256)
        check(dek != null) { "keys.bin has no DEK for '$id' that the release pin unwraps (${keys.path})" }
        return zpk.ZpkReader.open(f, BUDGET, id, dek)
    }
}
