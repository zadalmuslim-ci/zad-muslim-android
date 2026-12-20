/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.assistant

/**
 * المساعد الاختياري — **بلا شبكة، بالتصميم.**
 *
 * 2026-12-13 (قرار مالك): التطبيق بيعلن **«صفر صلاحية إنترنت»**، و`AndroidManifest.xml` مفيهوش
 * `INTERNET`. فكل كود شبكة في `app/src/main` كان **مش قادر يشتغل أصلًا**: أي محاولة اتصال بترمي
 * `SecurityException`، والفشل كان صامت جوه `runCatching` — يعني المستخدم يختار مزوّد في الإعدادات
 * ويظن إنه شغال وهو مستحيل يشتغل. **أسوأ من عدم وجود الميزة.**
 *
 * فاتشال: `AssistantTransport` · `RemoteAssistant` · `PollinationsAssistant` · Cloudflare/Cohere/
 * OpenRouter · وقايمة المزوّدين من الإعدادات.
 *
 * **الموديلات بتتستغل في المكان الصح: وقت البناء** (تدقيق إملائي · فهارس · تشكيل · مراجعة) — على
 * رانرات وموديلات مجانية، ونتايجها بتدخل الشجرة كبيانات مقيسة، مش كنداء من جهاز المستخدم.
 *
 * البوابة: `G38` بلا استثناء — أي `java.net.` أو `HttpURLConnection` في `app/src/main` = FAIL،
 * و`AssistantAbsentTest` بيثبتها من جوه التستات كمان.
 */
object AssistantRegistry {

    /** الصنف الوحيد الموجود. مفيش اختيار، ومفيش مفتاح، ومفيش مسار شبكة. */
    val current: OfflineAssistant get() = NoOpAssistant

    /** دايماً false — التطبيق بلا شبكة. الفلاج باقي عشان أي نداء قديم ما ينكسرش. */
    val isRemoteEnabled: Boolean get() = false

    /** رسالة السقف — مفيش سقف ومفيش مزوّد، فدايماً null. */
    fun capNote(): String? = null
}
