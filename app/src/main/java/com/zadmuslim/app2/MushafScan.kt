/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import com.zadmuslim.content.Entry
import com.zadmuslim.content.Manifest
import zpk.ZpkReader

/**
 * فحص حزمة صفحات المصحف — **بلا أي اعتماد على أندرويد**، فبيتقاس بالتشغيل على الباك الحقيقي
 * من غير جهاز: نفس الملف بيتصرّف لوحده مع `zpk/` و`content/` على الـJVM.
 *
 * 2026-12-11 (red team #1 · أمر المالك: «تتسلّم للمصلح الذاتي»): الفحص **لكل مدخل في الحزمة** —
 * الوجود في الفهرس + الفك (CRC الشانك وCRC الملف)، مش الصفحتين الطرفيتين.
 * قبل كده `MushafPack.state()` كانت بتسأل `has("mushaf/001.webp")` و`has("mushaf/604.webp")` بس،
 * فحزمة تلف منها شانك في النص كانت بتطلع `Ready` و١١٥ صفحة بقت مش قابلة للفك.
 *
 * **مش بنقارن بـ`content_manifest.txt`:** قيسناها — الـ٦٠٤ سطر `mushaf/…` فيه **صفر مطابقة** مع بايتات
 * الحزمة المشحونة (`mushaf/001.webp`: المانيفست `7eca3167…` · الحزمة `c887cec5…`). المانيفست ده مش
 * مانيفست الحزمة دي، ومقارنته كانت هترفض كل استيراد سليم. المرجع للبايتات هو بصمة الملف كله
 * (`MushafPack.EXPECTED_SHA256`) + CRC كل شانك وكل مدخل.
 *
 * الكلفة: فك وبصمة ٤٤٬٤٩٥٬٩٦٣ بايت مرة واحدة لكل ملف (النتيجة متخزّنة في `MushafPack`)، مش كل فتحة شاشة.
 */
object MushafScan {

    /** نوع العطل: المدخل مش في الفهرس · بايتاته اتغيّرت · مش بيتفك. */
    enum class Fault { MISSING, HASH, DECODE }

    class Bad(val path: String, val fault: Fault, val detail: String)

    /**
     * أول مدخل مش سليم، أو `null` لو كل المدخلات سليمة: الوجود في الفهرس + الفك (CRC الشانك وCRC المدخل)
     * + البصمة sha256 اللي في `content_manifest.txt` المشحون. المانيفست مولَّد من بايتات الحزمة نفسها
     * (بوابة `G126` بتمنع انحرافه)، فالبصمة هنا مرجع حقيقي مش رقم مكتوب بالإيد.
     */
    fun firstBad(r: ZpkReader, entries: List<Entry>): Bad? {
        for (e in entries) {
            if (!r.has(e.path)) return Bad(e.path, Fault.MISSING, "المسار مش في فهرس الحزمة")
            val bytes = runCatching { r.readAll(e.path) }.getOrElse { t ->
                return Bad(e.path, Fault.DECODE, t.javaClass.simpleName)
            }
            if (!Manifest.sha256(bytes).equals(e.sha, ignoreCase = true)) {
                return Bad(e.path, Fault.HASH, "البصمة مش مطابقة للمانيفست")
            }
        }
        return null
    }

    /** رقم الصفحة من مسار المدخل (`mushaf/231.webp` ⇒ ٢٣١)، أو null لو المسار مش صفحة. */
    fun pageOf(entry: String): Int? =
        entry.removePrefix("mushaf/").removeSuffix(".webp").toIntOrNull()

    /** نفس تحويل `ar()` بس محلي: الملف ده بيتصرّف لوحده في الهارنس بره التطبيق. */
    fun arabicDigits(s: String): String =
        s.map { if (it in '0'..'9') "٠١٢٣٤٥٦٧٨٩"[it - '0'] else it }.joinToString("")

    /** اسم عربي لنوع العطل — بيتعرض في الشاشة وفي سجل الإصلاح. */
    fun faultName(f: Fault): String = when (f) {
        Fault.MISSING -> "مدخل ناقص"
        Fault.HASH -> "بصمة مخالفة"
        Fault.DECODE -> "فك فاشل"
    }

    /**
     * 2026-12-11 (red team #1-أ): الصفحة اللي مش بتتفتح كان المستخدم بيشوف مكانها **مستطيل فاضي** بلون
     * الورق، بلا نص وبلا `contentDescription`. النصين دول هما اللي بيتعرضوا وبيتقروا لقارئ الشاشة.
     */
    fun brokenPageText(page: Int): String =
        "صفحة " + arabicDigits(page.toString()) + " مش مقروءة من حزمة المصحف"

    fun brokenPageHint(): String =
        "افتح «حزمة صفحات المصحف» ودوس «أصلح» — باقي الصفحات شغالة زي ما هي"
}
