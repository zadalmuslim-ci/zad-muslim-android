/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context

/**
 * محرّك «الإصلاح المعزّز» — 2026-12-12.
 *
 * **مش بيكرر أى فحص.** المحرك الحقيقى هو `SelfCheck.run` الموجود (بيدوّر على ٧٩٤ ملف مشحون،
 * بيبصم شريحة دوّارة كل دورة، بيفتح الحزم، بيعدّ المحتوى، بيحسب المواقيت، وبيصلّح اللى بيفشل).
 * `RepairPass` بيضيف بس: التقدّم · الإيقاف · تقرير بالدورات · القياس.
 *
 * **معنى الـ١٥٠ دورة (لازم يتكتب جنب الرقم، ما يتكتبش لوحده):**
 * الدورة ٠ مسح كامل، والدورات ١..١٤٩ إعادة تحقق على **شرائح بيانات مختلفة** ومدخلات مختلفة
 * (تاريخ المواقيت · محمول التشفير) — قيمتها كشف عطل عابر وإعادة تحقق بعد الإصلاح، **مش ١٤٩ اكتشاف جديد**.
 *
 * **عدّادات المصدر (قاعدة المالك 2026-12-12):** [onDiskCount] و[inPlaceCount] بيتحسبوا من
 * [Integrity.FILES] ناقص [Integrity.EXPECTED_MISSING] وقت العرض — مفيش رقم مكتوب بالإيد.
 * **الحزم (`*.pack`) مش بتتصلّح هنا:** بتتقرا من مكانها في الـAPK ومابينسخهاش على الجهاز
 * (قرار 2026-12-11 في [DataStore.init])، وسلامتها بتتحقق وقت القراءة نفسها.
 */
object RepairPass {

    /** اللي التطبيق بيبصمه فعلًا: المشحون في الشجرة، من غير المؤجل. */
    private fun shipped(): Map<String, Pair<String, Long>> =
        Integrity.FILES.filterKeys { it !in Integrity.EXPECTED_MISSING && it !in Integrity.NOT_IN_APK }

    /** الملفات اللي بتتفحص على القرص — محسوبة من المصدر، مش رقم مكتوب. */
    val onDiskCount: Int get() = shipped().count { (n, _) -> !n.endsWith(".pack") }

    /** الحزم اللي بتتحقق في مكانها (APK) — بتتعدّ في التقرير عشان المستخدم يعرف إنها متغطية. */
    val inPlaceCount: Int get() = shipped().count { (n, _) -> n.endsWith(".pack") }

    /** آخر تقرير في نفس تشغيل التطبيق — الصف في الإعدادات والتست بيقروا منه. */
    @Volatile var last: Report? = null
        private set

    fun lastLine(): String? = last?.line()

    /**
     * سطر القياس في السجل: `files` = عدد الملفات اللي على القرص (من المصدر)، و`checks` = عدد الفحوص
     * اللي المحرك عملها. حقلين منفصلين — خلطهم في حقل واحد بيقول «ملفات» على رقم فحوص.
     * دالة نقية عشان الفصل ده يتقفل بتست، مش بتعليق.
     */
    fun measuredLine(cycles: Int, checks: Int, coveredBytes: Long, ms: Long, repaired: Int, failed: Int): String =
        "REPAIR_MEASURED cycles=" + cycles + " files=" + onDiskCount + " checks=" + checks +
            " covered_bytes=" + coveredBytes + " ms=" + ms + " repaired=" + repaired + " failed=" + failed

    class Progress(val cycle: Int, val total: Int, val repaired: Int, val elapsedMs: Long, val lastIssue: String?)

    class Report(
        val requested: Int,
        val done: Int,
        val checks: Int,
        val failed: Int,
        val ms: Long,
        val repaired: List<String>,
        val unfixable: List<String>,
        val measured: String,
        /** المحرك نفسه وقع قبل ما يرجّع نتيجة. مش «صفر فشل» — ده «مفيش نتيجة». */
        val engineFailed: Boolean = false,
    ) {
        /** الإصلاح وقف قبل ما يخلص كل الدورات (بطلب المستخدم أو بحد). */
        val stopped: Boolean get() = done < requested

        /** سطر واحد: أسماء اللي اتصلح، أو إن كل حاجة سليمة. مفيش «تم» مجرّدة. */
        fun line(): String = when {
            // 2026-12-12 (عيب مقيس): انهيار المحرك كان بيطلع تقرير بـchecks=0 وfailed=0، والسطر يقول
            // «كل الملفات سليمة». الانهيار له سطره الصريح، وممنوع يتقري نجاح.
            engineFailed ->
                "الفحص انهار — مفيش نتيجة: " + done + " دورة من " + requested + " اتعملوا قبل الوقوع · " + ms + " مللي"
            done == 0 -> "ما اشتغلش — وقف قبل أول دورة"
            // توقف مبكر ⇒ مفيش حكم على اللي ما اتفحصش. «سليمة» محجوزة لفحص كامل رجّع نتيجة.
            repaired.isEmpty() && unfixable.isEmpty() && done < requested ->
                "الفحص ما كملش: " + done + " من " + requested + ". مفيش حكم على الباقي."
            repaired.isEmpty() && unfixable.isEmpty() ->
                "كل الملفات سليمة: " + done + " دورة من " + requested + " · " + ms + " مللي"
            else -> buildString {
                if (repaired.isNotEmpty()) {
                    append("أصلح ").append(repaired.size).append(" ملف: ").append(repaired.joinToString(" · "))
                }
                if (unfixable.isNotEmpty()) {
                    if (isNotEmpty()) append(" — ")
                    append("تعذّر إصلاح ").append(unfixable.size).append(": ").append(unfixable.joinToString(" · "))
                }
                append(" · ").append(done).append(" دورة من ").append(requested).append(" · ").append(ms).append(" مللي")
            }
        }

        /** قسم «الإصلاح» في التقرير النهائي اللي بيتنسخ من الشاشة. */
        fun full(): String {
            val sb = StringBuilder()
            sb.append("== الإصلاح ==").append('\n')
            // الانهيار قبل الإيقاف: انهيار المحرك مش إيقاف بطلب المستخدم.
            if (engineFailed) {
                sb.append("المحرك انهار — مفيش نتيجة مقيسة: ").append(done).append(" دورة من ").append(requested)
                    .append(" اتعملوا قبل الوقوع. الباقي ماتفحصش").append('\n')
            } else if (stopped) {
                sb.append("الإصلاح وقف عند دورة ").append(done).append(" من ").append(requested)
                    .append(" — اللي اتصلح اتصلح، والباقي ما تلمسش").append('\n')
            } else {
                sb.append("الدورات: ").append(done).append(" من ").append(requested).append(" — كاملة").append('\n')
            }
            sb.append("الفحوص: ").append(checks).append(" · الفاشلة: ").append(failed).append('\n')
            // الكلاس المتداخل مالوش مرجع ضمني للـobject الخارجي: التأهيل مطلوب للكومبايل.
            if (RepairPass.inPlaceCount > 0) {
                sb.append("حزم بتتحقق في مكانها: ").append(RepairPass.inPlaceCount).append(" (من غير نسخ على الجهاز)").append('\n')
            }
            sb.append("اتصلح: ").append(repaired.size).append(" ملف")
            if (repaired.isNotEmpty()) sb.append(" — ").append(repaired.joinToString(" · "))
            sb.append('\n')
            sb.append("تعذّر إصلاحه: ").append(unfixable.size)
            if (unfixable.isNotEmpty()) sb.append(" — ").append(unfixable.joinToString(" · "))
            sb.append('\n')
            sb.append("الزمن: ").append(ms).append(" مللي ثانية").append('\n')
            return sb.toString()
        }
    }

    /**
     * [cycles] **بلا قيمة افتراضية بقصد**: السقف المخفي هو اللي خلّى ضغطة على الصف العادى تعمل ١٥٠ دورة.
     * كل نداء بيقول رقمه صريح — الصف العادى `cycles = 1`، والإصلاح المعزّز `cycles = 150`.
     */
    fun run(
        cycles: Int,
        ctx: Context?,
        onProgress: ((Progress) -> Unit)? = null,
        isCancelled: () -> Boolean = { false },
        /** المحرك نفسه — قابل للاستبدال عشان انهياره يتقاس في تست، مش يتوصّف. الافتراضي هو المحرك الحقيقي. */
        engine: (Int, Context?, SelfCheck.Hooks?) -> SelfCheck.Result? = { c, x, h -> SelfCheck.run(c, x, h) },
    ): Report {
        val t0 = System.nanoTime()
        val repaired = ArrayList<String>()
        val unfixable = ArrayList<String>()
        var lastIssue: String? = null
        var lastCycle = -1

        val hooks = SelfCheck.Hooks(
            onCycle = { c ->
                lastCycle = c
                onProgress?.invoke(
                    Progress(c + 1, cycles, repaired.size, (System.nanoTime() - t0) / 1_000_000, lastIssue)
                )
            },
            onRepair = { name, c -> repaired.add(name + "@" + (c + 1)) },
            onIssue = { name, c ->
                if (unfixable.size < 200) unfixable.add(name + "@" + (c + 1))
                lastIssue = name
            },
            stop = isCancelled,
        )

        val r = Guard.safe("repair-pass", null) { engine(cycles, ctx, hooks) }
        // رجّع null ⇒ الـGuard مسك استثناء من المحرك. ده مش «صفر فشل»، ده «مفيش نتيجة».
        val engineFailed = r == null
        val ms = (System.nanoTime() - t0) / 1_000_000
        // البايتات = مجموع أحجام الملفات المشحونة اللى الدورة ٠ بصمتها كلها (مقيس من البصمات، مش تقدير).
        // 2026-12-22 (مقاس على 218c666): السطر ده كان بيجمع `NOT_IN_APK` كمان — `oi_search.idx.gz`
        // مبصوم ومولَّد في البناء ومش في الشجرة، فحجمه كان بيتحسب ضمن «البايتات المغطاة» وهي
        // مش موجودة. كل مسار تانى في الشجرة (Guard.kt:243 و675 · RepairPass.kt:26) بيستثنيهم —
        // ده كان الوحيد اللي فات. `BUILD_GENERATED` = بيتحقق بعد التوليد، مش بيتحسب مشحون.
        val bytes = Integrity.FILES
            .filterKeys { it !in Integrity.EXPECTED_MISSING && it !in Integrity.NOT_IN_APK }
            .values.sumOf { it.second }
        // `covered_bytes` مش `bytes`: ده مجموع أحجام الملفات اللى الدورة ٠ بصمتها، مش بايتات مقروءة فعلًا.
        val measured = measuredLine(
            cycles = lastCycle + 1,
            checks = r?.checks ?: 0,
            coveredBytes = bytes,
            ms = ms,
            repaired = repaired.size,
            failed = unfixable.size,
        ) + if (engineFailed) " engine=FAILED" else ""
        ErrLog.log("REPAIR", measured)
        val report = Report(
            requested = cycles,
            done = lastCycle + 1,
            checks = r?.checks ?: 0,
            failed = r?.failed ?: 0,
            ms = ms,
            repaired = repaired,
            unfixable = unfixable,
            measured = measured,
            engineFailed = engineFailed,
        )
        last = report
        return report
    }
}
