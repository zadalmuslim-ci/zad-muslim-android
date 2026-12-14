/* © زاد المسلم · 2026 */
package zadcore

/**
 * شعلة الورد — الأيام المتصلة اللي المستخدم خلّص فيها ورده، كدالة خالصة (بلا واجهة ولا مخزن ولا ساعة).
 *
 * **اليوم المدني هو الهوية، واليوم الهجري هو الاسم.** التطبيق بيحسب التاريخ الهجري من اليوم الميلادي
 * اللي المستخدم واقف فيه (`AppClock.hijriToday`)، فاليوم الهجري بيتغيّر عند نص الليل المحلي بالظبط زي
 * اليوم الميلادي — يعني اليوم المدني (epoch day) والمفتاح الهجري بيمشوا سوا خطوة بخطوة. فالحساب هنا
 * على اليوم المدني (رقم ثابت ما بيتأثرش بتصحيح الهجري ±يومين اللي المستخدم ممكن يغيّره من الإعدادات)،
 * واللي بيتعرض للمستخدم هو التاريخ الهجري. تصحيح الهجري ما بيكسرش الشعلة ولا بيخلق يومًا وهميًا.
 *
 * القواعد:
 *  · الشعلة = عدد الأيام المتصلة اللي **خلص فيها**، وآخرها النهاردة أو إمبارح.
 *    (النهاردة اللي لسه ما اتقراش ما بتكسرش شعلة إمبارح — المستخدم لسه عنده بقية اليوم.)
 *  · فات يوم كامل (مش النهاردة ومش إمبارح) ⇒ الشعلة صفر، و[View.broken] بتقول إن ده **كسر** مش بداية،
 *    و[View.missed] بتقول فاته كام يوم. الكسر بيبان للمستخدم، ما بيختفيش.
 *  · [KEEP] يومًا محفوظين بالكتير: الشعلة عمرها ما بتتعدّى الرقم ده، والملف ما بيكبرش بلا سقف.
 */
object WardStreak {

    /** أول سطر في الملف المحفوظ. سطر مش مطابق = الملف مش بتاعنا ⇒ صفر أيام (مش استثناء). */
    const val HEADER = "ward1"

    /** أقصى عدد أيام بنحفظها — سقف للشعلة ولحجم الملف. */
    const val KEEP = 400

    /**
     * صورة اللحظة: الشعلة، وهل النهاردة خلص، وهل فيه كسر، وآخر يوم خلص، وكام يوم فات.
     * [lastDay] و[missed] صفر لما ما يبقاش فيه كسر ولا تاريخ.
     */
    class View(
        val streak: Int,
        val todayDone: Boolean,
        val broken: Boolean,
        val lastDay: Int,
        val missed: Int,
    )

    /**
     * حساب الشعلة عند يوم [today]. [days] أي مجموعة أيام خلصت (بتتظبّط هنا: مكرر بيتشال، والترتيب مش مهم).
     * دالة نقية: نفس المدخلات بترجع نفس النتيجة دايمًا.
     */
    fun view(days: Collection<Int>, today: Int): View {
        val set = HashSet<Int>(days.size * 2)
        for (d in days) if (d > 0) set.add(d)
        val todayDone = set.contains(today)
        val anchor = when {
            todayDone -> today
            set.contains(today - 1) -> today - 1
            else -> 0
        }
        var n = 0
        if (anchor != 0) {
            // عدّ تنازلي بحد أقصى [KEEP] — مفيش حلقة بلا سقف مكتوب.
            for (k in 0 until KEEP) {
                if (!set.contains(anchor - k)) break
                n++
            }
        }
        val last = if (set.isEmpty()) 0 else set.max()
        val broken = !todayDone && !set.contains(today - 1) && set.isNotEmpty()
        val missed = if (broken) (today - last - 1).coerceAtLeast(0) else 0
        return View(n, todayDone, broken, last, missed)
    }

    /** بيضيف [today] للقائمة (بلا تكرار، مرتّبة، ومقصوصة على [KEEP] أحدث يوم). */
    fun mark(days: Collection<Int>, today: Int): List<Int> {
        val out = ArrayList<Int>(days.size + 1)
        for (d in days) if (d > 0 && d != today) out.add(d)
        out.add(today)
        out.sort()
        val from = (out.size - KEEP).coerceAtLeast(0)
        return ArrayList<Int>(out.subList(from, out.size))
    }

    /** نص الملف: ترويسة وبعدها يوم في كل سطر. */
    fun encode(days: Collection<Int>): String {
        val sorted = ArrayList<Int>(days.size)
        for (d in days) if (d > 0) sorted.add(d)
        sorted.sort()
        val sb = StringBuilder(HEADER.length + 8 + sorted.size * 7)
        sb.append(HEADER).append('\n')
        for (d in sorted) sb.append(d).append('\n')
        return sb.toString()
    }

    /** قراءة متسامحة: ترويسة غلط أو سطر مش رقم ⇒ السطر بيتشال، والباقي بيفضل. ما بترميش أبدًا. */
    fun decode(text: String?): List<Int> {
        if (text == null || text.isEmpty()) return emptyList()
        val lines = text.split('\n')
        if (lines.firstOrNull()?.trim() != HEADER) return emptyList()
        val out = ArrayList<Int>()
        for (l in lines) {
            val v = l.trim().toIntOrNull() ?: continue
            if (v > 0 && !out.contains(v)) out.add(v)
        }
        out.sort()
        return out
    }
}
