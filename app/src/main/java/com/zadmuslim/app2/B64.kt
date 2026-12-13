/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * Base64 seam. The app uses android.util.Base64; a JVM unit test needs java.util.Base64.
 * A seam is required because android.util.* is a stub in unit tests: without it the password-backup
 * tests fail with "not mocked" instead of testing the backup, and the only alternatives are
 * returnDefaultValues (which turns every stub into a silent zero) or not testing the backup at all.
 *
 * 2026-12-13: الاختيار بقى **مرة واحدة من البيئة** بدل ما يكون `android.util.Base64` افتراضيًا
 * وكل تست يفتكر يبدّله. ثمانية تستات ما افتكرتش، فطلعت `Method encodeToString in android.util.Base64
 * not mocked` بدل ما تقيس النسخة الاحتياطية — عيب في الـseam مش في النسخة الاحتياطية.
 * نفس الطريقة اللي `KeyHolder.init` بيعرف بيها بيئة Robolectric.
 */
object B64 {
    /** هل إحنا على JVM (تست) ولا على جهاز أندرويد؟ يتقاس مرة واحدة عند تحميل الكلاس. */
    private val jvm: Boolean = runCatching {
        android.os.Build.FINGERPRINT.startsWith("robolectric")
    }.getOrDefault(false) || System.getProperty("java.vm.name", "").contains("OpenJDK", ignoreCase = true)

    private val androidEnc: (ByteArray) -> String = { android.util.Base64.encodeToString(it, android.util.Base64.NO_WRAP) }
    private val androidDec: (String) -> ByteArray = { android.util.Base64.decode(it, android.util.Base64.NO_WRAP) }
    private val jvmEnc: (ByteArray) -> String = { java.util.Base64.getEncoder().encodeToString(it) }
    private val jvmDec: (String) -> ByteArray = { java.util.Base64.getDecoder().decode(it) }

    @Volatile var enc: (ByteArray) -> String = if (jvm) jvmEnc else androidEnc
    @Volatile var dec: (String) -> ByteArray = if (jvm) jvmDec else androidDec

    fun reset() {
        enc = if (jvm) jvmEnc else androidEnc
        dec = if (jvm) jvmDec else androidDec
    }
}
