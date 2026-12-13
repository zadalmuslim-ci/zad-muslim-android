/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.assistant

/**
 * نقل HTTP قابل للاستبدال في الاختبار.
 *
 * ليه واجهة مش نداء مباشر: القاعدة اللي محمد حطها إن **صفر مزوّدين = صفر فتح socket**. النداء المباشر
 * بيخلّي القاعدة دي غير قابلة للقياس (بتتأكد بالقراءة). بالنقل المحقون، الاختبار **بيعدّ النداءات**
 * ويثبت إنها صفر، وبيمنع أي اتصال حقيقي بـ[Forbidden].
 */
fun interface AssistantTransport {
    fun post(url: String, headers: Map<String, String>, body: String, connectMs: Int, readMs: Int): Resp
}

/** رد المزوّد: الكود والنص كما وصلا. صفر تفسير هنا. */
class Resp(val code: Int, val body: String)

/** النقل الحقيقي الوحيد. أي حاجة تانية في الاختبارات. */
object HttpTransport : AssistantTransport {
    override fun post(url: String, headers: Map<String, String>, body: String, connectMs: Int, readMs: Int): Resp {
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = connectMs
        conn.readTimeout = readMs
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        for ((k, v) in headers) conn.setRequestProperty(k, v)
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val text = runCatching {
            (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrNull() ?: ""
        return Resp(code, text)
    }
}

/** نقل بيرمي لو أي حد حاول يفتح اتصال — التست بيستخدمه عشان «صفر socket» يبقى مقيس مش موصوف. */
object Forbidden : AssistantTransport {
    var attempts: Int = 0
        private set
    fun reset() { attempts = 0 }
    override fun post(url: String, headers: Map<String, String>, body: String, connectMs: Int, readMs: Int): Resp {
        attempts++
        throw IllegalStateException("شبكة ممنوعة في الاختبار: $url")
    }
}

/** استخراج أول قيمة نصية لمفتاح معيّن من رد JSON بلا مكتبة. `null` لو مش موجود. */
internal fun jsonString(raw: String, key: String): String? {
    val k = "\"" + key + "\""
    var from = 0
    while (true) {
        val i = raw.indexOf(k, from)
        if (i < 0) return null
        val colon = raw.indexOf(':', i + k.length)
        if (colon < 0) return null
        var p = colon + 1
        while (p < raw.length && raw[p].isWhitespace()) p++
        if (p >= raw.length) return null
        if (raw[p] != '"') { from = colon + 1; continue }
        val sb = StringBuilder()
        p++
        while (p < raw.length) {
            val c = raw[p]
            if (c == '\\' && p + 1 < raw.length) {
                when (val e = raw[p + 1]) {
                    'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'r' -> sb.append('\r')
                    'u' -> {
                        val hex = raw.substring(p + 2, minOf(p + 6, raw.length))
                        sb.append(hex.toIntOrNull(16)?.toChar() ?: ' ')
                        p += 4
                    }
                    else -> sb.append(e)
                }
                p += 2; continue
            }
            if (c == '"') return sb.toString()
            sb.append(c); p++
        }
        return null
    }
}

/** تهريب نص لـJSON. مفيش مكتبة JSON في المشروع، فالدالة دي هي الحد الوحيد اللي بيلمس النص. */
internal fun jsonQuote(s: String): String = buildString {
    append('"')
    for (c in s) when (c) {
        '"' -> append("\\\""); '\\' -> append("\\\\"); '\n' -> append("\\n"); '\r' -> append("\\r"); '\t' -> append("\\t")
        else -> if (c < ' ') append(" ") else append(c)
    }
    append('"')
}
