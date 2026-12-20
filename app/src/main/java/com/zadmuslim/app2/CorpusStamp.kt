/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * 2026-12-11 (V1/V2): ختم استيراد المصحف.
 *
 * قبل كده كان ملف نص عادى فيه `sha الطول`، والفتح كان بيقارنه بالـpin **وبالطول** بس:
 *  - أى ملف بنفس الطول بيفتح «متحقَّق منه» (البصمة ما كانتش بتتحسب وقت الفتح أصلًا)،
 *  - والختم نفسه ما كانش موقّع، فأى حد عنده كتابة على مجلد التطبيق بيكتبه من جديد.
 *
 * دلوقتى الختم موقّع بـHMAC-SHA256 بمفتاح الجهاز غير القابل للتصدير (`zad_hmac`)، وبيربط
 * (بصمة الملف، طوله) مع بعض. الفتح بيتحقق من التوقيع، وبعدين بيحسب بصمة الملف كامل ويقارنها
 * باللى فى الختم وبالـpin. مفيش مقارنة على الطول لوحدها فى أى مسار.
 *
 * الشكل:
 *   ZADCORPUS1 <sha256> <length>
 *   <hmac-hex over the first line>
 *
 * مفيش أندرويد فى الملف، فاختبار JVM بيقيسه. مفتاح الـHMAC بيتعدّى كدالة عشان يفضل نقي.
 */
object CorpusStamp {
    const val PREFIX = "ZADCORPUS1"

    private fun body(sha: String, len: Long): String = PREFIX + " " + sha.trim().lowercase() + " " + len

    fun seal(sha: String, len: Long, hmac: (ByteArray) -> ByteArray): String {
        val b = body(sha, len)
        val tag = hmac(b.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        return b + "\n" + tag
    }

    /** (sha, length) اللى الختم بيدّعى إنه مربوط بيهم — بلا أى وعد إنه صحيح. التوقيع لوحده هو اللى يقرر. */
    fun binding(stamp: String?): Pair<String, Long>? {
        val first = firstLine(stamp) ?: return null
        val p = first.split(" ")
        if (p.size != 3 || p[0] != PREFIX) return null
        val sha = p[1].takeIf { it.length == 64 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } } ?: return null
        val len = p[2].toLongOrNull()?.takeIf { it >= 0 } ?: return null
        return Pair(sha, len)
    }

    /** التوقيع صح؟ المقارنة بوقت ثابت. */
    fun authentic(stamp: String?, hmac: (ByteArray) -> ByteArray): Boolean {
        val s = stamp?.trim() ?: return false
        val nl = s.indexOf('\n')
        if (nl <= 0) return false
        val first = s.substring(0, nl).trim()
        val tag = s.substring(nl + 1).trim().lowercase()
        if (binding(s) == null) return false
        if (tag.length != 64) return false
        val want = hmac(first.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        return java.security.MessageDigest.isEqual(want.toByteArray(Charsets.UTF_8), tag.toByteArray(Charsets.UTF_8))
    }

    /** ختم النسخة القديمة (`<sha> <length>` بلا توقيع) — بيتقرا مرة واحدة للترقية، وبعدها بيتكتب موقّع. */
    fun legacyBinding(stamp: String?): Pair<String, Long>? {
        val s = stamp?.trim() ?: return null
        if (s.contains('\n')) return null
        val p = s.split(" ")
        if (p.size != 2) return null
        val sha = p[0].takeIf { it.length == 64 } ?: return null
        val len = p[1].toLongOrNull() ?: return null
        return Pair(sha.lowercase(), len)
    }

    private fun firstLine(stamp: String?): String? {
        val s = stamp ?: return null
        val nl = s.indexOf('\n')
        if (nl <= 0) return null
        return s.substring(0, nl).trim()
    }
}
