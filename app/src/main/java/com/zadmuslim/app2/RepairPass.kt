<<<<<<< ours
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * «إصلاح» — ضغطة واحدة في الإعدادات: تفحص بصمة كل ملف بيانات، وتصلّح التالف، **وتقول اسم كل ملف اتصلح**.
 *
 * ليه موجود: الفحص الشامل بيصلّح أي ملف تالف بيشوفه وهو ماشي ([SelfCheck.run]، Guard.kt)، والإقلاع بيمشي
 * خطوات إصلاحه ([SelfHeal])، لكن مكانش فيه زرار المستخدم بيدوسه فيرجع له بالاسم: «أصلحت الملفات دي» أو
 * «كل الملفات سليمة». و«تم» بلا تفصيل ممنوعة، والإصلاح في الخلفية بلا نتيجة ممنوع كمان.
 *
 * **مفيش مسار إصلاح جديد:** كل ملف تالف بيتمسك بـ[DataStore.repairOne] نفسه اللي الفحص الشامل بيستعمله،
 * وبنفس البصمة ([Integrity.FILES])، وبنفس [Guard.safe] حوالين كل خطوة. الشاشة بتنده [run] من خيط IO
 * وبتستنى النتيجة قبل ما تكتب أي سطر.
 *
 * **قاعدة الأرقام (أمر المالك 2026-12-12):** كل رقم يظهر للمستخدم بيتحسب وقت العرض من المصدر
 * ([Integrity.FILES] ناقص [Integrity.EXPECTED_MISSING]) — ممنوع رقم ثابت مكتوب بالإيد، لا في الكود
 * ولا في تست بيقول «قياس».
 *
 * **الحزم (`*.pack`) مش بتتصلّح هنا:** التطبيق بيقراها من مكانها في الـAPK ومابينسخهاش على الجهاز
 * (قرار 2026-12-11 في [DataStore.init]، توفير ٩٥.٩ ميجا)، وسلامتها بتتحقق وقت القراءة نفسها
 * (crc الحاوية + مانيفست sha256 لكل مدخل + توقيع الـAPK). نسخها هنا كان هيحط ~٥٦ ميجا في مساحة
 * المستخدم عشان بصمة بتتحسب في مكانها أصلًا. فبتتعدّ في السطر ومابتتلمسش.
 */
object RepairPass {

    /** اللي التطبيق بيبصمه فعلًا: المشحون في الشجرة، من غير المؤجل. */
    private fun shipped(): Map<String, Pair<String, Long>> =
        Integrity.FILES.filterKeys { it !in Integrity.EXPECTED_MISSING }

    /** الملفات اللي بتتفحص على القرص — محسوبة من المصدر، مش رقم مكتوب. */
    val onDiskCount: Int get() = shipped().count { (n, _) -> !n.endsWith(".pack") }

    /** الحزم اللي بتتحقق في مكانها (APK) — بتتعدّ في السطر عشان المستخدم يعرف إنها متغطية. */
    val inPlaceCount: Int get() = shipped().count { (n, _) -> n.endsWith(".pack") }

    class Report(
        val checked: Int,
        val repaired: List<String>,
        val failed: List<String>,
        val inPlace: Int,
        val ms: Long,
    ) {
        /** سطر واحد للمستخدم: أسماء الملفات اللي اتصلحت، أو إن كل حاجة سليمة. مفيش «تم» مجرّدة. */
        fun line(): String {
            val packs = if (inPlace > 0) " · " + inPlace + " حزمة بتتحقق في مكانها" else ""
            val tail = " · " + checked + " ملف مفحوص" + packs + " · " + ms + " مللي"
            return if (repaired.isEmpty() && failed.isEmpty()) {
                "كل الملفات سليمة: " + checked + " ملف" + packs + " · " + ms + " مللي"
            } else buildString {
                if (repaired.isNotEmpty()) {
                    append("أصلحت ").append(repaired.size).append(" ملف: ").append(repaired.joinToString(" · "))
                }
                if (failed.isNotEmpty()) {
                    if (isNotEmpty()) append(" — ")
                    append("تعذّر إصلاح ").append(failed.size).append(": ").append(failed.joinToString(" · "))
                }
                append(tail)
            }
        }
    }

    /** آخر تقرير في نفس تشغيل التطبيق — الصف بيقرا منه بعد إعادة الرسم، والتست بيقيسه. */
    @Volatile var last: Report? = null
        private set

    fun lastLine(): String? = last?.line()

    fun run(): Report {
        val t0 = System.nanoTime()
        val repaired = ArrayList<String>()
        val failed = ArrayList<String>()
        var checked = 0
        // مجلد البيانات بيتفتح عند الإقلاع؛ لو الشاشة اتفتحت قبله بنقولها بدل ما نرمي
        // UninitializedPropertyAccessException من جوّه زرار.
        if (!DataStore.isReady()) {
            val r = Report(0, emptyList(), listOf("مجلد البيانات لسه ما اتفتحش"), inPlaceCount, (System.nanoTime() - t0) / 1_000_000)
            last = r
            ErrLog.log("REPAIR", "button: storage not ready")
            return r
        }
        for ((name, exp) in shipped()) {
            // الحزم بتتقرا من الـAPK في مكانها (DataStore.init) — مش ملف على القرص يتصلّح.
            if (name.endsWith(".pack")) continue
            checked++
            val f = java.io.File(DataStore.dir, name)
            val ok = Guard.safe("repair:sha:$name", false) { SafeRead.sha256(f) == exp.first }
            if (ok) continue
            val fixed = Guard.safe("repair:one:$name", false) { DataStore.repairOne(name, exp) }
            if (fixed) repaired.add(name) else failed.add(name)
        }
        val r = Report(checked, repaired, failed, inPlaceCount, (System.nanoTime() - t0) / 1_000_000)
        last = r
        ErrLog.log(
            "REPAIR",
            "button: checked=" + checked + " repaired=" + repaired.size + " failed=" + failed.size +
                " inPlace=" + r.inPlace + " ms=" + r.ms,
        )
        return r
=======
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
 */
object RepairPass {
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
    )

    fun run(
        cycles: Int = 150,
        ctx: Context?,
        onProgress: ((Progress) -> Unit)? = null,
        isCancelled: () -> Boolean = { false },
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

        val r = Guard.safe("repair-pass", null) { SelfCheck.run(cycles, ctx, hooks) }
        val ms = (System.nanoTime() - t0) / 1_000_000
        // البايتات = مجموع أحجام الملفات المشحونة اللى الدورة ٠ بصمتها كلها (مقيس من البصمات، مش تقدير).
        val bytes = Integrity.FILES.filterKeys { it !in Integrity.EXPECTED_MISSING }.values.sumOf { it.second }
        // `covered_bytes` مش `bytes`: ده مجموع أحجام الملفات اللى الدورة ٠ بصمتها، مش بايتات مقروءة فعلًا.
        val measured = "REPAIR_MEASURED cycles=" + (lastCycle + 1) + " files=" + (r?.checks ?: 0)
            + " covered_bytes=" + bytes + " ms=" + ms + " repaired=" + repaired.size + " failed=" + unfixable.size
        ErrLog.log("REPAIR", measured)
        return Report(
            requested = cycles,
            done = lastCycle + 1,
            checks = r?.checks ?: 0,
            failed = r?.failed ?: 0,
            ms = ms,
            repaired = repaired,
            unfixable = unfixable,
            measured = measured,
        )
>>>>>>> theirs
    }
}
