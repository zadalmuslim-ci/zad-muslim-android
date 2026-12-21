/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context

/**
 * «التعزيز الأقصى» — كل تحسينات الأداء المتاحة في ضغطة واحدة.
 *
 * المبدأ: مفيش خطوة بتغيّر محتوى ولا إعداد ولا بتاخد صلاحية. كل خطوة واحدة من تلاتة:
 *  ١. **تسخين**: بتبني اللي كان بيتبني عند أول استخدام (فهرس البحث، فهرس المصحف، محرك المواقيت،
 *     فهرس البحث في المكتبة) — يعني أول بحث/أول فتح بيبقى على الحرارة بدل ما المستخدم يدفع تمنه.
 *  ٢. **تحرير ذاكرة مؤقتة**: كاش النصوص المفكوكة ([LazyData]) لما يعدّي سقفه بيتفضّى؛ النص بيتفك
 *     تاني عند الطلب بنفس التحقق، فمافيش فقدان.
 *  ٣. **قياس**: كل خطوة بتتقاس بالمللي، وقبل/بعد بيتقاس على شغل ثابت (نفس البحث مرتين) وعلى
 *     ذاكرة العملية — الأرقام اللي بتظهر على الشاشة هي اللي اتقاست في الضغطة دي، مش وعد.
 *
 * الخطوات بتشتغل على خيط خلفي (الشاشة بتنده من Dispatchers.Default)، ومحصّنة بـ[Guard.safe]،
 * وفشل خطوة واحدة بيسجّل سببها ويكمّل الباقي.
 */
object ZadBoost {

    class Step(val name: String, val ms: Long, val detail: String, val ok: Boolean = true)

    class Report(
        val steps: List<Step>,
        val totalMs: Long,
        val coldMs: Long,
        val warmMs: Long,
        val usedBefore: Long,
        val usedAfter: Long,
    ) {
        val okCount: Int get() = steps.count { it.ok }
        val failed: Int get() = steps.size - okCount
        /** سطر التقرير: خطوات · زمن كلي · البحث البارد ← الدافئ. الأرقام لاتينية هنا وبتتحوّل عربي عند العرض. */
        fun line(): String =
            okCount.toString() + " خطوة · " + totalMs + " مللي · بحث " + coldMs + "←" + warmMs + " مللي"
    }

    /** آخر تقرير في نفس تشغيل التطبيق — الشاشة والتست بيقروا منه. */
    @Volatile var last: Report? = null
        private set

    /** نص السطر المحفوظ (بيتعرض تحت الصف بعد إعادة فتح التطبيق). */
    @Volatile var savedLine: String? = null
        private set

    private const val KEY = "boost"
    private const val CACHE_CEILING = 24L * 1024 * 1024

    fun loadSaved() {
        savedLine = Guard.safe("boost-read", null) { CryptoStore.read(KEY)?.let { String(it) } }
    }

    private fun used(): Long = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() }

    /** بحث ثابت للقياس: كلمة موجودة في أكتر من مصدر، بنفس الطول كل مرة. */
    private const val PROBE = "الصبر"

    fun run(ctx: Context? = null): Report {
        val t0 = System.nanoTime()
        val usedBefore = used()

        // القياس البارد: أول بحث في التشغيل بيدفع تمن بناء الفهرس كله.
        val c0 = System.nanoTime()
        Guard.safe("boost-cold", Unit) { ZadIndex.search(PROBE); Unit }
        val coldMs = (System.nanoTime() - c0) / 1_000_000

        val steps = ArrayList<Step>(10)
        // 2026-12-21 (قرار main): «التعزيز الأقصى» = تمريرة إصلاح كاملة، مش تسخين بس.
        // الإصلاح قبل التسخين: مفيش فايدة تسخّن فهرس مبني على ملف تالف.
        // الخطوتين مقيسين زي الباقي، وفشل أي واحدة بيتسجل ويكمّل.
        steps += timed("إصلاح البيانات") {
            val c = ctx ?: throw IllegalStateException("الإصلاح محتاج سياق التطبيق")
            val r = DataStore.deepRepair(c)
            "فُحص " + r.checked + " ملف · أُصلح " + r.restored.size + " · تعذّر " + r.unrecoverable.size
        }
        steps += timed("الإصلاح الذاتي") {
            val c = ctx ?: throw IllegalStateException("الإصلاح الذاتي محتاج سياق التطبيق")
            val r = SelfHeal.rescan(c)
            "خطوات " + r.steps + " · أُصلح " + r.repaired + " · فشل " + r.failed + " · معزولة " + r.quarantined.size
        }

        steps += timed("فهرس البحث") {
            val n = ZadIndex.ensure().size
            n.toString() + " نص مفهرس"
        }
        steps += timed("فهرس المصحف") {
            if (Data.pages.isEmpty() && Data.quran.isEmpty()) throw IllegalStateException("المحتوى لسه ما اتحمّلش")
            Data.pages.size.toString() + " صفحة · " + Data.juz.size + " جزء"
        }
        steps += timed("محرك المواقيت") {
            val s = ctx?.let { PrayerSettings.load(it) } ?: PrayerSettings.DEFAULT
            val c = java.util.Calendar.getInstance()
            val t = zadcore.PrayerCalc.computeTimes(
                c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH) + 1,
                c.get(java.util.Calendar.DAY_OF_MONTH), s.lat, s.lng, 2.0, s.method,
            )
            t.size.toString() + " موقّت"
        }
        steps += timed("فهرس المكتبة") {
            KBank.manifest() ?: throw IllegalStateException("بحث المكتبة مش مستورد")
            "فهرس البحث جاهز"
        }
        steps += timed("ذاكرة النصوص المؤقتة") {
            val bytes = LazyData.cacheBytes()
            if (bytes <= CACHE_CEILING) return@timed (bytes / (1024 * 1024)).toString() + " ميجا تحت السقف"
            val freed = LazyData.trimCache()
            "حرّر " + (freed / (1024 * 1024)) + " ميجا"
        }

        // القياس الدافئ: نفس البحث بعد التسخين.
        val w0 = System.nanoTime()
        Guard.safe("boost-warm", Unit) { ZadIndex.search(PROBE); Unit }
        val warmMs = (System.nanoTime() - w0) / 1_000_000

        val r = Report(
            steps = steps,
            totalMs = (System.nanoTime() - t0) / 1_000_000,
            coldMs = coldMs,
            warmMs = warmMs,
            usedBefore = usedBefore,
            usedAfter = used(),
        )
        last = r
        savedLine = r.line()
        Guard.safe("boost-write", Unit) { CryptoStore.writeAsync(KEY, r.line().toByteArray()) }
        ErrLog.log("BOOST", "steps=" + r.okCount + "/" + r.steps.size + " total=" + r.totalMs + "ms cold=" + r.coldMs + " warm=" + r.warmMs + "ms")
        return r
    }

    /** خطوة واحدة مقيسة. أي استثناء بيتحوّل لخطوة فاشلة بسبب مكتوب، والباقي بيكمّل. */
    private fun timed(name: String, body: () -> String): Step {
        val t = System.nanoTime()
        var detail = ""
        var ok = true
        try {
            detail = body()
        } catch (e: Throwable) {
            ok = false
            detail = "تعذّرت: " + (e.message ?: e.javaClass.simpleName).take(60)
            ErrLog.log("BOOST", name + ": " + detail)
        }
        val ms = (System.nanoTime() - t) / 1_000_000
        Perf.record("boost:" + name, ms)   // نفس سجل الأداء اللي الشاشات بتسجّل فيه
        return Step(name, ms, detail, ok)
    }
}
