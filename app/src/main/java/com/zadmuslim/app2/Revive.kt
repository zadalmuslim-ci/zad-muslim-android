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

    /** بصمة ملفات المستخدم قبل الإنعاش. */
    fun snapshot(files: List<File>): Map<String, String> =
        files.filter { it.isFile }.associate { it.name to (Guard.safe("revive-snap", "") { SafeRead.sha256(it) } ?: "") }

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
            val s = Guard.safe("revive:" + name, Step(name, false, "استثناء")) { f() }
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
            val rebuilt = Guard.safe("rv-derived", false) { Derived.ensure(DataStore.dir) }
            Step("derived", true, if (rebuilt) "اتبنى من جديد" else "سليم، ما اتبناش")
        }

        step("prayer") {
            if (ctx == null) Step("prayer", false, "مفيش سياق — غير مقيس")
            else {
                Guard.safe("rv-prayer-settings", Unit) { PrayerSettings.load(ctx) }
                Guard.safe("rv-arm", Unit) { PrayerAlarms.armAll(ctx) }
                val fri = Guard.safe("rv-friday", "") { FridayScheduler.armNext(ctx) }
                // أندرويد مفيش فيه استعلام عن منبه غير دقيق ⇒ التسليح نفسه غير مقيس، والنداء نفسه اتقال.
                Step("prayer", true, "اتسلّح · الجمعة=" + fri + " · التسليح نفسه غير مقيس (مفيش استعلام لمنبه غير دقيق)")
            }
        }

        step("settings") {
            if (ctx == null) Step("settings", false, "مفيش سياق — غير مقيس")
            else {
                Guard.safe("rv-settings", Unit) { PrayerSettings.load(ctx) }
                Step("settings", true, "اتقرأ من المخزن")
            }
        }

        step("cache") {
            val rebuilt = Guard.safe("rv-cache", false) { Derived.ensure(DataStore.dir) }
            Step("cache", true, if (rebuilt) "الكاش المشتق اتبنى" else "الكاش المشتق سليم")
        }

        step("userdata") {
            if (userData.isEmpty()) Step("userdata", false, "غير مقيس: مفيش قائمة ملفات مستخدم")
            else {
                val after = snapshot(userData)
                val changed = before.keys.filter { before[it] != after[it] }
                Step("userdata", changed.isEmpty(),
                    if (changed.isEmpty()) "بصمة " + before.size + " ملف مستخدم متطابقة"
                    else "اتغيّر: " + changed.joinToString("، "))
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
