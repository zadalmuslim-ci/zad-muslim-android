package com.zadmuslim.app2

import zadcore.ReadFail

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import java.io.File

/**
 * الفحص الدورى — المحور ٢ (2026-12-12).
 *
 * **مفيش مؤقت ومفيش WorkManager** (ممنوعين بقاعدة المالك فى `BatteryRulesTest` على ٥ موديولات).
 * «دورى» هنا = **عند فتح التطبيق** بعد ما الشاشة الرئيسية تظهر، **بخنق ٢٤ ساعة**.
 *
 * **قاعدة التلف (بالعكس من عدّاد الإقلاعات):** الخنق التالف ⇒ **افحص**.
 * العدّاد التالف = صفر (ما نقفلش على مستخدم سليم)، والخنق التالف = اشتغل (ما نسيبهوش بلا فحص).
 * الاتنين نفس القاعدة: الغلط يميل ناحية «ما نضرش المستخدم».
 *
 * بيفحص **الأساسى بس** من غير الحزم — الحزم بتتحقق في مكانها من الـAPK، والكامل على زرار «فحص شامل».
 */
object PeriodicCheck {
    const val NAME = "last_check.txt"
    const val BAK = "last_check.bak"
    const val EVERY_MS = 24L * 60 * 60 * 1000
    const val MIN_BATTERY = 20

    class Report(
        val ran: Boolean,
        val reason: String,
        val files: Int,
        val bytes: Long,
        val ms: Long,
        val bad: List<String>,
        val repaired: List<String>,
    )

    private var dir: File? = null
    fun attach(d: File) { dir = d }
    internal fun forgetForTest() { dir = null }

    fun lastMs(): Long {
        val d = dir ?: return 0L
        num(File(d, NAME))?.let { return it }
        return num(File(d, BAK)) ?: 0L
    }

    /** رقم سليم أو null. أى تلف ⇒ null ⇒ «افحص». */
    private fun num(f: File): Long? = try {
        if (!f.isFile || f.length() > 24L) null
        else f.readText().trim().toLongOrNull()?.takeIf { it > 0L }
    } catch (t: Throwable) {
        // 2026-12-14: ختم موجود ومش مقروء كان بيترجم لـ«مفيش ختم» — فالفحص الدوري يتكرر بلا سبب معروف.
        ReadFail.fail("periodic.stamp", f.name, t.javaClass.simpleName)
        null
    }

    fun stamp(now: Long): Boolean {
        val d = dir ?: return false
        // 2026-12-13: لو الختم ما اتكتبش، الفحص الدوري هيتكرر كل إقلاع — لازم يبان، مش يتبلع.
        var ok = false
        for (n in arrayOf(NAME, BAK)) {
            if (Guard.safe("periodic-stamp", false) { AtomicIo.writeText(File(d, n), now.toString()); true }) ok = true
        }
        if (!ok) WriteFaults.fail("periodic-stamp")
        return ok
    }

    fun due(now: Long): Boolean = now - lastMs() >= EVERY_MS

    /** الملفات اللي الفحص الدورى بيغطيها — الأساسى بالحرف من بيته الوحيد `DataStore.ESSENTIAL`، ناقص الحزم. */
    fun names(): List<String> = DataStore.ESSENTIAL.filter { covers(it) }.sorted()

    /**
     * بوابة واحدة للفحص الدورى: الملف بيتفحص دوريًا لو **مش حزمة** وله بصمة مشحونة في [Integrity.FILES].
     *
     * الحزمة بتتقري من الـAPK في مكانها (نفس قاعدة الفحص الشامل). قبل كده `ESSENTIAL` كان فيه تلات حزم،
     * والفحص الدورى كان بيلاقي بصمتها غلط (مفيش نسخة في filesDir) وينده `repairOne` عليها،
     * فأول فحص دورى بينسخ ~٥٣.٥ ميجا من الـAPK لمساحة المستخدم بلا سبب.
     */
    // 2026-12-14 (G340): كان بيسأل FILES بس، فالـ١٬٠٤٣ ملف المثبتين في HADITH_FILES/VOL_FILES كانوا
    // برّه الفحص الدورى خالص. المقاس: الفحص كان بيغطي ١٩٨ من ١٢٤٢ ملف.
    fun covers(name: String): Boolean = !name.endsWith(".pack") && Integrity.pin(name) != null

    /** قرار نقي: null = اشتغل، وإلا سبب التخطى. */
    fun decide(now: Long, last: Long, level: Int, powerSave: Boolean): String? = when {
        now - last < EVERY_MS -> "آخر فحص أقل من ٢٤ ساعة"
        powerSave && level in 0 until MIN_BATTERY -> "توفير طاقة والبطارية " + level + "٪"
        else -> null
    }

    fun batteryLevel(ctx: Context): Int = Guard.safe("periodic-batt", -1) {
        // 2026-12-14: `registerReceiver(null, …)` بيقرا البطارية من بث لاصق. النداء بلا مستقبل مش تسجيل،
        // بس أي بوابة بتعدّ `registerReceiver` بتراه تسجيل بلا `unregisterReceiver` (PowerBudgetTest:
        // ١ مقابل ٠)، والفحص الدورى مش محتاج يتسلّح للبث أصلًا. `BatteryManager` بيقرا نفس الرقم بلا مستقبل.
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return@safe -1
        val p = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        if (p in 0..100) p else -1
    }

    /**
     * بينفّذ الفحص لو مستحق. بيرجّع null لو مش مستحق أصلًا (مفيش شغل)،
     * وReport فيه ran=false لو اتخطى لسبب (بطارية).
     */
    fun runIfDue(ctx: Context?, now: Long = System.currentTimeMillis()): Report? {
        val level = if (ctx == null) -1 else batteryLevel(ctx)
        val save = ctx != null && Glass.powerSave(ctx)
        val skip = decide(now, lastMs(), level, save)
        if (skip != null) return Report(false, skip, 0, 0L, 0L, emptyList(), emptyList())

        val t0 = System.nanoTime()
        val bad = ArrayList<String>()
        val fixed = ArrayList<String>()
        var bytes = 0L
        var n = 0
        for (name in names()) {
            if (!covers(name)) continue   // بوابة صريحة عند نقطة الإصلاح نفسها: مفيش repairOne على حزمة
            val exp = Integrity.pin(name) ?: continue   // G340: كل الخرايط، مش FILES بس
            n++
            bytes += exp.second
            val f = File(DataStore.dir, name)
            val ok = Guard.safe("pc:sha:" + name, false) { SafeRead.sha256(f) == exp.first }
            if (!ok) {
                bad.add(name)
                if (Guard.safe("pc:fix:" + name, false) { DataStore.repairOne(name, exp) }) fixed.add(name)
            }
        }
        val ms = (System.nanoTime() - t0) / 1_000_000
        // ما نختمش لو فيه فشل لسه ما اتصلحش — يتحاول تانى فى الفتح اللى بعده.
        if (bad.isEmpty() || fixed.size == bad.size) stamp(now)
        ErrLog.log("PERIODIC", "PERIODIC_CHECK_MEASURED files=" + n + " bytes=" + bytes + " ms=" + ms
            + " bad=" + bad.size + " fixed=" + fixed.size)
        return Report(true, "", n, bytes, ms, bad, fixed)
    }
}
