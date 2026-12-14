/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.runtime.mutableIntStateOf
import zadcore.Khatma
import zadcore.KhatmaWard
import zadcore.WardStreak

/**
 * ورد النهاردة وشعلة الأيام المتصلة — المخزن اللي بين الشاشة واللوحة والحرف.
 *
 * ثلاث قواعد مقيسة هنا:
 *  ١. **مفتاح واحد** في المخزن المشفّر (`ward.days`)، زي السمة والساعة. مفيش ملف برّه `filesDir/enc`.
 *  ٢. **القراءة ما ترميش.** ملف تالف أو ترويسة غلط ⇒ صفر أيام + سطر في [ErrLog]، والشاشة تقول
 *     «لسه مفيش شعلة» بدل ما تقع. الحساب نفسه في [WardStreak] (دالة خالصة، متستّة على JVM).
 *  ٣. **الورد من مصدره الوحيد.** لو فيه خطة ختمة، الورد هو ورد الخطة من [Khatma.reschedule] — نفس الرقم
 *     اللي شاشة «خطة الختمة» بتقوله. لو مفيش خطة، ورد المراجعة من [WirdPlan]. لو مفيش الاتنين،
 *     مفيش ورد مزعوم: البطاقة بتقول كده وبتفتح الشاشة اللي بتعمله.
 *
 * **الكتابة مش من هنا:** [markDone] بيحفظ وبيرجّع النتيجة، واللي بيزوّد [version] هو اللي بيستدعيها
 * (من `onClick`) — فمفيش كتابة حالة من خيط مش main ولا من جسم تركيب.
 */
object WardDay {

    /** مفتاح المخزن المشفّر. */
    const val KEY = "ward.days"

    /**
     * رقم إصدار بيتزوّد بعد أي تغيير في الأيام. كل اللي بيعرض الشعلة بيقراه في التركيب،
     * فأي زيادة بتعيد رسمهم كلهم من غير أي بثّ أو مستمع.
     */
    val version = mutableIntStateOf(0)

    /** يوم اختبار صريح (٠ = ساعة التطبيق). الاختبارات بس هي اللي بتحطّه. */
    @Volatile var testDay: Int = 0

    @Volatile private var cache: List<Int>? = null

    /** يوم المستخدم المدني — من ساعة التطبيق (بعد فارق الساعة اليدوي)، مش من ساعة الجهاز مباشرة. */
    fun today(context: android.content.Context? = null): Int =
        if (testDay > 0) testDay else AppClock.today(context).toEpochDay().toInt()

    /** الأيام اللي خلصت — من الذاكرة بعد أول قراءة، ومن المخزن المشفّر أول مرة. */
    fun load(context: android.content.Context): List<Int> {
        cache?.let { return it }
        val raw = Guard.safe("ward-read", null as ByteArray?) { CryptoStore.read(KEY) }
        val days = WardStreak.decode(raw?.let { String(it, Charsets.UTF_8) })
        cache = days
        return days
    }

    /** صورة الشعلة النهاردة. */
    fun view(context: android.content.Context): WardStreak.View = WardStreak.view(load(context), today(context))

    /**
     * «خلصت وردي النهاردة». بيرجّع false لو الحفظ فشل (والأيام في الذاكرة بتفضل زي ما هي،
     * فالشاشة ما بتكدبش على المستخدم: العدد ما بيتغيّرش والسبب بيتسجل في [WriteFaults]).
     */
    fun markDone(context: android.content.Context): Boolean {
        val t = today(context)
        val next = WardStreak.mark(load(context), t)
        val ok = Guard.safe("ward-write", false) {
            CryptoStore.write(KEY, WardStreak.encode(next).toByteArray(Charsets.UTF_8))
        }
        if (!ok) {
            WriteFaults.fail("ward-days")
            return false
        }
        cache = next
        return true
    }

    /** للاختبارات: ينسى الذاكرة واليوم المزروع كأن العملية بدأت من جديد. */
    internal fun forget() {
        cache = null
        testDay = 0
    }

    /** ورد النهاردة كما هو معروض: نص، والمسار اللي بيفتحه، والصفحة. */
    class Today(val detail: String, val route: String, val page: Int, val hasWard: Boolean)

    /** ورد النهاردة من مصدره: خطة الختمة، وإلا ورد المراجعة، وإلا مفيش ورد بعد. */
    fun todayWard(context: android.content.Context): Today {
        val plan = HifzStore.loadPlan()
        if (plan != null) {
            return when (val s = Khatma.reschedule(plan, HifzStore.today())) {
                is Khatma.State.Planned -> Today(
                    "وردك " + ar(s.portion) + " صفحة · حوالي " + ar(KhatmaWard.minutesFor(s.portion)) +
                        " دقيقة · من صفحة " + ar(plan.nextPage.coerceIn(1, Khatma.TOTAL_PAGES)),
                    "mushaf", plan.nextPage.coerceIn(1, Khatma.TOTAL_PAGES), true,
                )
                is Khatma.State.Done -> Today("ختمت المصحف. مفيش ورد باقي — لو عايز ختمة جديدة اضبط تاريخ جديد.", "khatma", 1, false)
                is Khatma.State.Impossible -> Today("الهدف فات قبل النهاردة — افتح خطة الختمة واضبط تاريخ جديد.", "khatma", 1, false)
            }
        }
        val saved = Store.resume.size
        if (saved > 0) {
            val picks = WirdPlan.pick(saved, HifzStore.today())
            return Today(
                "ورد المراجعة: " + ar(picks.size) + " مواضع محفوظة من " + ar(saved) + " — الضغط يفتح الورد",
                "wird", 1, true,
            )
        }
        return Today("مفيش ورد بعد. حدد خطة ختمة أو احفظ موضع قراءة، والورد يظهر هنا لوحده.", "khatma", 1, false)
    }

    /** «ورد ١٤ رجب ١٤٤٨ هـ» — تاريخ اليوم اللي بيحسب عليه الورد، من نفس جدول التطبيق؛ لو الجدول مش متاح بنقول التاريخ الميلادي بدل ما نخترع هجري. */
    fun dayLabel(context: android.content.Context): String {
        val date = java.time.LocalDate.ofEpochDay(today(context).toLong())
        val hij = Guard.safe("ward-day", "") { AppClock.hijriLabel(date) }
        if (hij.isEmpty()) return "ورد " + AppClock.dayLabel(date)
        return "ورد " + hij
    }
}
