package com.zadmuslim.app2.assistant

import java.util.concurrent.atomic.AtomicLong

/**
 * مساعد اختياري مبني على Pollinations (موديل openai-fast).
 *
 * سقف المزوّد المقيس: **رد واحد كل ٤٥ ثانية لكل IP** (402 FREE_LIMIT).
 * عشان كده الصنف ده بيرفض النداء اللي بيجي قبل ٤٥ ثانية من اللي قبله
 * ويرجّع null بدل ما يستنى أو يعيد المحاولة — النداء المتكرر بيحرق السقف.
 *
 * مقيس عليه: حاجز اللهجة ١٠/١٠ · تشكيل ٩١٪ حرف بحرف · تصحيح إملائي ٥٥٪
 * بتعديلات غلط صفر. **مش مسار إلزامي ومش بوابة قبول.**
 */
class PollinationsAssistant(
    private val endpoint: String = "https://text.pollinations.ai/openai",
    private val model: String = "openai-fast",
) : OfflineAssistant {

    override val id: String = "pollinations:$model"

    private val lastCall = AtomicLong(0L)
    private val gateMs = 45_000L

    override fun review(line: String): String? {
        val now = System.currentTimeMillis()
        if (now - lastCall.get() < gateMs) return null
        lastCall.set(now)
        return runCatching { request(line) }.getOrNull()
    }

    private fun request(line: String): String? {
        val body = "{\"model\":\"$model\",\"max_tokens\":600,\"messages\":[{\"role\":\"user\",\"content\":" +
            quote(PROMPT + "\n1. " + line) + "}]}"
        val conn = java.net.URL(endpoint).openConnection() as java.net.HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        if (conn.responseCode != 200) return null
        val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        return extractFixed(text)
    }

    /** استخراج أول "fixed" من رد JSON، ولو الرد مش JSON نرجّع null. */
    private fun extractFixed(raw: String): String? {
        val i = raw.indexOf("\"fixed\"")
        if (i < 0) return null
        val q = raw.indexOf('"', raw.indexOf(':', i) + 1)
        if (q < 0) return null
        val sb = StringBuilder()
        var p = q + 1
        while (p < raw.length) {
            val c = raw[p]
            if (c == '\\' && p + 1 < raw.length) { sb.append(raw[p + 1]); p += 2; continue }
            if (c == '"') break
            sb.append(c); p++
        }
        return sb.toString().ifBlank { null }
    }

    private fun quote(s: String): String = buildString {
        append('"')
        for (c in s) when (c) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            else -> append(c)
        }
        append('"')
    }

    private companion object {
        const val PROMPT =
            "نص عربي من واجهة تطبيق (عامية مصرية مقصودة). صحّح خطأ إملائي واحد بس: " +
            "همزة، تاء مربوطة، ألف مقصورة، حرف ناقص أو زايد. ممنوع تغيير العامية أو الشدة " +
            "أو تقصير النص. رجّع JSON بس: {\"results\":[{\"i\":1,\"ok\":false,\"fixed\":\"النص كامل\"}]}"
    }
}
