/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.assistant

import com.zadmuslim.app2.CryptoStore

/**
 * نقطة الاختيار الوحيدة للمساعد. **الافتراضي `NONE` ⇒ `NoOpAssistant`**: صفر شبكة، صفر اعتماد،
 * صفر مسار إلزامي. المزوّد بيتحمّل **بس لو مفتاحه موجود** في المخزن المشفّر، ومفيش مفتاح في الشجرة.
 *
 * المزوّدين المقيسين (بنداءات حقيقية، صفر دفع):
 *  - [Provider.CLOUDFLARE] llama-3.3-70b — لهجة ١٠/١٠ · ٨٦٫٩ توكن/ث · ٥٠٦ مللي · ١٠٬٠٠٠ neuron/يوم
 *  - [Provider.COHERE] command-a-03-2025 — لهجة ١٠/١٠ · ١٠٠٠/شهر · ٢٠/دقيقة
 *  - [Provider.OPENROUTER] nemotron-3-ultra — لهجة ٩/١٠ · ٥٠/يوم
 *  - [Provider.POLLINATIONS] — الاحتياطي القديم
 *
 * **قاعدة محمد:** أي موديل مش متأكد إنه بينسخ النص حرف بحرف **ممنوع يلمس نص قرآني**.
 * `gpt-oss-120b` طلع ضرر ٨٠٪ على الآيات، فمش موجود في القايمة أصلًا.
 */
object AssistantRegistry {

    /** رسالة السقف اللي المستخدم بيشوفها لما ٤٢٩. التطبيق بيكمل عادي بعدها. */
    const val CAP_NOTE = "خلص السقف النهاردة — التطبيق شغال عادي بلا مساعد"

    /** المزوّدين بالترتيب اللي بيتعرضوا بيه في الإعدادات. `NONE` أول واحد وهو الافتراضي. */
    enum class Provider(val id: String, val label: String, val note: String) {
        NONE("none", "مفيش مساعد", "صفر شبكة · صفر اعتماد"),
        CLOUDFLARE("cloudflare", "Cloudflare · llama-3.3-70b", "لهجة ١٠/١٠ · ٨٦٫٩ توكن/ث · ١٠٬٠٠٠/يوم"),
        COHERE("cohere", "Cohere · command-a", "لهجة ١٠/١٠ · ١٠٠٠/شهر · ٢٠/دقيقة"),
        OPENROUTER("openrouter", "OpenRouter · nemotron", "لهجة ٩/١٠ · ٥٠/يوم"),
        POLLINATIONS("pollinations", "Pollinations · openai-fast", "رد كل ٤٥ ثانية لكل IP"),
    }

    /** النقل. بيتستبدل في الاختبار بـ[Forbidden] عشان «صفر socket» يبقى مقيس. */
    @Volatile
    var transport: () -> AssistantTransport = { HttpTransport }

    /** حساب Cloudflare — معرّف مش سر، بيتخزن مع المفتاح عشان الإعدادات تفضل كاملة. */
    @Volatile
    var cloudflareAccount: String = ""

    @Volatile
    private var providerId: String = readString(KEY_PROVIDER) ?: Provider.NONE.id

    /** المزوّد المختار دلوقتي. */
    val provider: Provider
        get() = Provider.values().firstOrNull { it.id == providerId } ?: Provider.NONE

    /** بيحفظ الاختيار في المخزن المشفّر. بيرجّع `false` لو الكتابة فشلت (والاختيار ما بيتغيّرش). */
    fun select(p: Provider): Boolean {
        val ok = writeString(KEY_PROVIDER, p.id)
        if (ok) providerId = p.id else ErrLog.log("ERR", "assistant-select NOT-SAVED key=$KEY_PROVIDER id=${p.id}")
        return ok
    }

    /** مفتاح مزوّد. فاضي = مش مضبوط. */
    fun keyOf(p: Provider): String = readString(keyName(p)) ?: ""

    /** يحفظ مفتاح مزوّد. بيرجّع `false` لو الكتابة فشلت. **مفيش مفتاح افتراضي في الشجرة.** */
    fun setKey(p: Provider, key: String): Boolean {
        val v = key.trim()
        val ok = if (v.isEmpty()) CryptoStore.writeNow(keyName(p), ByteArray(0)) else writeString(keyName(p), v)
        if (!ok) ErrLog.log("ERR", "assistant-key NOT-SAVED key=${keyName(p)}")
        return ok
    }

    /** الصنف الشغّال. `NoOp` لو مفيش اختيار أو مفتاح ناقص — **مفيش مزوّد بيتحمّل بلا مفتاح**. */
    val current: OfflineAssistant
        get() {
            val p = provider
            if (p == Provider.NONE) return NoOpAssistant
            val k = keyOf(p)
            return when (p) {
                Provider.CLOUDFLARE ->
                    if (k.isBlank() || cloudflareAccount.isBlank()) NoOpAssistant else CloudflareAssistant(cloudflareAccount, k, transport)
                Provider.COHERE -> if (k.isBlank()) NoOpAssistant else CohereAssistant(k, transport)
                Provider.OPENROUTER -> if (k.isBlank()) NoOpAssistant else OpenRouterAssistant(k, transport)
                Provider.POLLINATIONS -> if (k.isBlank()) NoOpAssistant else PollinationsAssistant()
                Provider.NONE -> NoOpAssistant
            }
        }

    /** فيه مزوّد شغّال فعلًا بمفتاحه؟ */
    val isRemoteEnabled: Boolean get() = current !is NoOpAssistant

    /** رسالة السقف لو المزوّد الشغّال خلّص سقفه في الجلسة دي. */
    fun capNote(): String? = (current as? RemoteAssistant)?.capNote()

    private fun keyName(p: Provider): String = "assistant.key." + p.id

    private fun readString(name: String): String? =
        runCatching { CryptoStore.read(name)?.let { String(it, Charsets.UTF_8) }?.takeIf { it.isNotBlank() } }.getOrNull()

    private fun writeString(name: String, v: String): Boolean =
        runCatching { CryptoStore.writeNow(name, v.toByteArray(Charsets.UTF_8)) }.getOrDefault(false)

    private const val KEY_PROVIDER = "assistant.provider"
}
