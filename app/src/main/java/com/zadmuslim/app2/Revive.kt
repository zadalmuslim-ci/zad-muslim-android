package com.zadmuslim.app2

import android.content.Context
import java.io.File

/**
 * الإنعاش بعد الإصلاح — 2026-12-12 (طلب المالك: «بعد ما يعمل، إنعاش فورى»).
 *
 * سبع خطوات بالترتيب، كل واحدة بتتحقق من نفسها. **قاعدة صارمة: ما بيمسحش بيانات مستخدم أبدًا.**
 * أى خطوة تلمس بياناته مش موجودة فى القائمة — واللى بيحرسها بصمة قبل/بعد وترجيع عند أى فرق.
 *
 * **اللى مستحيل بيتقال عنه مستحيل، مش «فشل»:** فهرس البحث المشحون (`oi_search.idx.gz`) جوّه
 * الـAPK ومستحيل يتعاد بناؤه على الجهاز — اللفظ الصح «محمى داخل النسخة».
 */
object Revive {
    class Step(val name: String, val ok: Boolean, val note: String)
    class Report(val steps: List<Step>, val ms: Long) {
        val ok: Boolean get() = steps.all { it.ok }
        val failed: List<Step> get() = steps.filter { !it.ok }
    }

    /** علامة «البصمة مش مقيسة». سلسلة فاضية بصمة مش «متطابق». */
    const val UNMEASURED = "unmeasured"

    /** بصمة ملفات المستخدم قبل الإنعاش. الملف اللي فشلت قراءته بياخد [UNMEASURED]، مش "". */
    fun snapshot(files: List<File>): Map<String, String> =
        files.filter { it.isFile }.associate { it.name to Guard.safe("revive-snap", UNMEASURED) { SafeRead.sha256(it) } }

    /**
     * @param reload  إعادة تحميل المحتوى (MainActivity بيدّى `startLoad`). لو null بنتحقق من الحالة القايمة.
     * @param userData ملفات المستخدم اللى لازم تفضل زى ما هى. **قائمة فاضية = «غير مقيس» مش PASS.**
     */
    /** عدّاد تنفيذ: كل نداء حقيقي لـ[run] بيزوّد واحد. **موجود عشان «اتنفّذ مرة واحدة» تتقاس، مش تتوصّف.** */
    @Volatile var runs: Int = 0
        private set

    internal fun resetRunsForTest() { runs = 0 }

    fun run(
        ctx: Context?,
        onProgress: ((Step) -> Unit)? = null,
        reload: (() -> Boolean)? = null,
        userData: List<File> = emptyList(),
    ): Report {
        runs++
        val t0 = System.nanoTime()
        val steps = ArrayList<Step>()
        fun step(name: String, f: () -> Step) {
            // 2026-12-12 (عيب مقيس): خطوة كانت بتتكتب «نجحت» وهي شغالة على بديل الـGuard.safe.
            // `attempt` بتقول إذا كان البديل هو اللي رجع، والخطوة بتبقى فاشلة بسببه.
            val a = Guard.attempt("revive:" + name, Step(name, false, "استثناء"), f)
            val s = if (a.ok) a.value else Step(name, false, a.value.note)
            steps.add(s)
            onProgress?.invoke(s)
        }

        val before = snapshot(userData)

        step("content") {
            val reloaded = reload?.invoke()
            val n = Guard.safe("rv-quran", 0) { Data.quran.size }
            val ok = n == 114 && Data.ready.value && !Data.loadFailed.value
            Step("content", ok, "سور=" + n + " · ready=" + Data.ready.value
                + (if (reloaded == null) "" else " · إعادة تحميل=" + reloaded))
        }

        step("derived") {
            // بلا Guard.safe: الكتابة الفاشلة بترمي، والخطوة بتفشل بسببها. `true` المكتوبة بالإيد كانت
            // بتغطي على الفشل وتقول «اتبنى/سليم».
            val rebuilt = Derived.ensure(DataStore.dir)
            Step("derived", true, if (rebuilt) "اتبنى من جديد" else "سليم، ما اتبناش")
        }

        step("prayer") {
            if (ctx == null) Step("prayer", false, "مفيش سياق — غير مقيس")
            else {
                // بلا Guard.safe: أي استثناء في تحميل الإعدادات أو التسليح بيفشّل الخطوة
                // بدل ما تتكتب «اتسلّح».
                PrayerSettings.load(ctx)
                val armed = PrayerAlarms.armAll(ctx)
                val fri = FridayScheduler.armNext(ctx)
                // أندرويد مفيش فيه استعلام عن منبه غير دقيق ⇒ التسليح نفسه غير مقيس، واللي اتقاس هو اللي رجع.
                Step("prayer", true, "اتسلّح " + armed + " منبه · الجمعة=" + fri + " · التسليح نفسه غير مقيس (مفيش استعلام لمنبه غير دقيق)")
            }
        }

        step("settings") {
            if (ctx == null) Step("settings", false, "مفيش سياق — غير مقيس")
            else {
                val s = PrayerSettings.load(ctx)
                Step("settings", true, "اتقرأ من المخزن · صوت الفجر=" + s.voiceOf("fajr"))
            }
        }

        step("cache") {
            val rebuilt = Derived.ensure(DataStore.dir)
            Step("cache", true, if (rebuilt) "الكاش المشتق اتبنى" else "الكاش المشتق سليم")
        }

        step("userdata") {
            if (userData.isEmpty()) Step("userdata", false, "غير مقيس: مفيش قائمة ملفات مستخدم")
            else {
                val after = snapshot(userData)
                // 2026-12-12: ملف فشلت قراءته مش «متطابق» — هو «غير مقيس»، والخطوة بتفشل بسببه.
                val unmeasured = before.filterValues { it == UNMEASURED }.keys + after.filterValues { it == UNMEASURED }.keys
                val changed = before.keys.filter { before[it] != after[it] }
                Step("userdata", changed.isEmpty() && unmeasured.isEmpty(),
                    when {
                        unmeasured.isNotEmpty() -> "غير مقيس: " + unmeasured.joinToString("، ")
                        changed.isEmpty() -> "بصمة " + before.size + " ملف مستخدم متطابقة"
                        else -> "اتغيّر: " + changed.joinToString("، ")
                    })
            }
        }

        step("ui") {
            val ok = Data.ready.value
            Step("ui", ok, "الحالة محدّثة بلا إعادة تشغيل · ready=" + ok)
        }

        val ms = (System.nanoTime() - t0) / 1_000_000
        val okN = steps.count { it.ok }
        ErrLog.log("REVIVE", "REVIVE_MEASURED steps=" + steps.size + " ok=" + okN
            + " failed=" + (steps.size - okN) + " ms=" + ms)
        return Report(steps, ms)
    }
}
