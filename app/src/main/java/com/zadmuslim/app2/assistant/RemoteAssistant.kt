/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.assistant

/**
 * أساس كل مزوّد بعيد. فيه الحاجات اللي كلهم بيتشاركوا فيها:
 *  - **بلا مفتاح = الصنف مش بيتعمل أصلًا** (الشغل ده في [AssistantRegistry])، فمفيش مسار شبكة بلا مفتاح.
 *  - **٤٢٩ = خلص السقف النهاردة**: المزوّد بيتقفل للجلسة كلها، بيرجّع `null`، والتطبيق بيشتغل عادي.
 *    **مش بيعيد المحاولة في نفس الجلسة** — كل نداء تاني بيستهلك سقف مش موجود.
 *  - أي كود مش ٢٠٠ أو أي استثناء = `null` + سطر في السجل. مفيش رد متألّف.
 */
abstract class RemoteAssistant(protected val transport: () -> AssistantTransport) : OfflineAssistant {

    /** خلص السقف في الجلسة دي. لما يبقى true مفيش ولا نداء شبكة تاني من الصنف ده. */
    @Volatile
    var capExhausted: Boolean = false
        private set

    /** آخر كود HTTP وصal، أو صفر لو مفيش نداء. مقيس مش مقدّر. */
    @Volatile
    var lastCode: Int = 0
        private set

    /** عدد النداءات اللي خرجت فعلًا من الصنف ده. */
    @Volatile
    var calls: Int = 0
        private set

    protected abstract fun url(): String
    protected abstract fun headers(): Map<String, String>
    protected abstract fun body(line: String): String
    protected abstract fun parse(raw: String): String?

    /** رسالة السقف اللي المستخدم بيشوفها. `null` لو السقف لسه. */
    fun capNote(): String? = if (capExhausted) AssistantRegistry.CAP_NOTE else null

    override fun review(line: String): String? {
        if (line.isBlank()) return null
        if (capExhausted) return null
        calls++
        val r = runCatching { transport().post(url(), headers(), body(line), CONNECT_MS, READ_MS) }.getOrNull()
        if (r == null) { ErrLog.log("assistant", "$id transport-failed"); return null }
        lastCode = r.code
        if (r.code == 429) {
            capExhausted = true
            ErrLog.log("assistant", "$id 429 cap — " + AssistantRegistry.CAP_NOTE)
            return null
        }
        if (r.code !in 200..299) { ErrLog.log("assistant", "$id http " + r.code); return null }
        val out = parse(r.body)
        if (out.isNullOrBlank()) { ErrLog.log("assistant", "$id empty-parse"); return null }
        return out
    }

    /** للاختبار: يعيد ضبط عدّاد الجلسة. */
    fun resetCap() { capExhausted = false }

    private companion object {
        const val CONNECT_MS = 15_000
        const val READ_MS = 30_000
    }
}

/**
 * برومبت واحد للكل. **قاعدة محمد:** أي موديل مش متأكد إنه بينسخ النص حرف بحرف **ممنوع يلمس نص قرآني**،
 * والبرومبت هنا بيمنع أي إعادة صياغة: تصحيح إملائي واحد بس، والنص كامل زي ما هو.
 */
internal const val FIX_PROMPT =
    "نص عربي من واجهة تطبيق (عامية مصرية مقصودة). صحّح خطأ إملائي واحد بس: " +
        "همزة، تاء مربوطة، ألف مقصورة، حرف ناقص أو زايد. ممنوع تغيير العامية أو الشدة " +
        "أو تقصير النص. رجّع JSON بس: {\"results\":[{\"i\":1,\"ok\":false,\"fixed\":\"النص كامل\"}]}"

internal fun chatBody(model: String, line: String, extra: String = ""): String =
    "{\"model\":" + jsonQuote(model) + (if (extra.isEmpty()) "" else "," + extra) +
        ",\"messages\":[{\"role\":\"user\",\"content\":" + jsonQuote(FIX_PROMPT + "\n1. " + line) + "}]}"

/** Cloudflare Workers AI · llama-3.3-70b-instruct-fp8-fast. مقيس: لهجة ١٠/١٠ · ٨٦٫٩ توكن/ث · ٥٠٦ مللي. */
class CloudflareAssistant(
    private val accountId: String,
    private val key: String,
    transport: () -> AssistantTransport,
) : RemoteAssistant(transport) {
    override val id: String = "cloudflare:llama-3.3-70b"
    override fun url(): String =
        "https://api.cloudflare.com/client/v4/accounts/$accountId/ai/run/$MODEL"
    override fun headers(): Map<String, String> = mapOf("Authorization" to "Bearer $key")
    override fun body(line: String): String =
        "{\"messages\":[{\"role\":\"user\",\"content\":" + jsonQuote(FIX_PROMPT + "\n1. " + line) + "]}"
    override fun parse(raw: String): String? = jsonString(raw, "response")
    private companion object { const val MODEL = "@cf/meta/llama-3.3-70b-instruct-fp8-fast" }
}

/** Cohere · command-a-03-2025. مقيس: لهجة ١٠/١٠ · سقف ١٠٠٠/شهر · ٢٠/دقيقة. */
class CohereAssistant(
    private val key: String,
    transport: () -> AssistantTransport,
) : RemoteAssistant(transport) {
    override val id: String = "cohere:command-a-03-2025"
    override fun url(): String = "https://api.cohere.com/v2/chat"
    override fun headers(): Map<String, String> = mapOf("Authorization" to "Bearer $key")
    override fun body(line: String): String = chatBody(MODEL, line)
    override fun parse(raw: String): String? = jsonString(raw, "text")
    private companion object { const val MODEL = "command-a-03-2025" }
}

/** OpenRouter · nemotron-3-ultra-550b-a55b:free. مقيس: لهجة ٩/١٠ · ٥/٥ آيات · سقف ٥٠/يوم. */
class OpenRouterAssistant(
    private val key: String,
    transport: () -> AssistantTransport,
) : RemoteAssistant(transport) {
    override val id: String = "openrouter:nemotron-3-ultra"
    override fun url(): String = "https://openrouter.ai/api/v1/chat/completions"
    override fun headers(): Map<String, String> = mapOf("Authorization" to "Bearer $key")
    override fun body(line: String): String = chatBody(MODEL, line)
    override fun parse(raw: String): String? = jsonString(raw, "content")
    private companion object { const val MODEL = "nvidia/nemotron-3-ultra-550b-a55b:free" }
}
