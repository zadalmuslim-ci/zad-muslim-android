/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.assistant

/**
 * عقد المساعد الاختياري — الصنف اللي بيتحمّل بس لما مفتاح مزوّد موجود.
 *
 * 2026-12-13: الملف ده ناقص من الپاتش اللي دخل `AssistantRegistry` و`PollinationsAssistant`،
 * فالبناء وقف على `Unresolved reference 'OfflineAssistant'` في `compileShipKotlin`
 * (deliver 49075979935). العقد مكتوب من مواضع الاستخدام نفسها، مش من تخمين:
 *  - `AssistantRegistry.current: OfflineAssistant` و`current !is NoOpAssistant`
 *  - `PollinationsAssistant : OfflineAssistant` بـ`override val id: String` و`override fun review(line: String): String?`
 * أي مزوّد بيرجّع `null` معناها «مش متاح» — والنداء بيفشل مقفول (FailClosed).
 */
interface OfflineAssistant {

    /** معرّف المزوّد كما يظهر في التشخيص. `NoOpAssistant` معرّفه "none". */
    val id: String

    /** يراجع سطرًا ويرجّع النص المقترح، أو `null` لو مفيش مزوّد/فشل/سقف مستهلك. */
    fun review(line: String): String?
}

/** الافتراضي: صفر شبكة، صفر اعتماد، وكل نداء بيرجّع `null`. */
object NoOpAssistant : OfflineAssistant {
    override val id: String = "none"
    override fun review(line: String): String? = null
}
