/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * Base64 seam. The app uses android.util.Base64; a JVM unit test swaps in java.util.Base64.
 * A seam is required because android.util.* is a stub in unit tests: without it the password-backup
 * tests fail with "not mocked" instead of testing the backup, and the only alternatives are
 * returnDefaultValues (which turns every stub into a silent zero) or not testing the backup at all.
 */
object B64 {
    @Volatile var enc: (ByteArray) -> String = { android.util.Base64.encodeToString(it, android.util.Base64.NO_WRAP) }
    @Volatile var dec: (String) -> ByteArray = { android.util.Base64.decode(it, android.util.Base64.NO_WRAP) }
    fun reset() {
        enc = { android.util.Base64.encodeToString(it, android.util.Base64.NO_WRAP) }
        dec = { android.util.Base64.decode(it, android.util.Base64.NO_WRAP) }
    }
}
