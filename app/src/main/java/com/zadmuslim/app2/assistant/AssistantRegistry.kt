package com.zadmuslim.app2.assistant

/**
 * نقطة الاختيار الوحيدة. **الافتراضي NoOpAssistant**، والمزوّد بيتحمّل بس
 * لو مفتاحه موجود. لو المفتاح فاضي: صفر شبكة، صفر اعتماد، صفر مسار إلزامي.
 */
object AssistantRegistry {

    /** فاضي افتراضيًا. محدش بيحطّه غير اللي عايز يشغّل المساعد. */
    var apiKey: String = ""

    val current: OfflineAssistant by lazy {
        if (apiKey.isBlank()) NoOpAssistant else PollinationsAssistant()
    }

    val isRemoteEnabled: Boolean get() = current !is NoOpAssistant
}
