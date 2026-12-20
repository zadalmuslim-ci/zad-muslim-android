/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * التوقيت الصيفي المصري بقاعدة القانون، مش بقاعدة بيانات المنطقة الزمنية في الجهاز: جهاز قديم أو منطقة
 * زمنية غلط بيخلّي كل المواقيت ساعة بعيد، والتطبيق أوفلاين فمش بيتصحّح من الشبكة.
 *
 * النص: **قانون رقم ٢٤ لسنة ٢٠٢٣ في شأن تقرير نظام التوقيت الصيفي**، المادة الأولى:
 * «اعتبارًا من الجمعة الأخيرة من شهر أبريل حتى نهاية يوم الخميس الأخير من شهر أكتوبر من كل عام ميلادي،
 * تكون الساعة القانونية في جمهورية مصر العربية هي الساعة بحسب التوقيت المتبع مقدمة بمقدار ستين دقيقة».
 * المصدر: نص القانون (dspace.id.com.eg, 2023-04-16) وتأكيد المركز الإعلامي لمجلس الوزراء ٢٢ أبريل ٢٠٢٦.
 * (الأهرام ويكلي كتبت «قانون ٣٤» مرة؛ الجريدة الرسمية والمركز الإعلامي قالوا ٢٤، وهو المعتمد.)
 *
 * الحدود بالساعة: التقديم ٠٠:٠٠ من الجمعة الأخيرة في أبريل (٠٠:٠٠ ← ٠١:٠٠)، والرجوع ٢٤:٠٠ من الخميس
 * الأخير في أكتوبر (أي ٠٠:٠٠ من الجمعة اللي بعده). ٢٠٢٦: يبدأ الجمعة ٢٤ أبريل وينتهي الخميس ٢٩ أكتوبر —
 * مطابق لإعلان الحكومة، ومقيس في CalendarReferenceTest.
 */
object EgyptDst {

    /** أول يوم بالتوقيت الصيفي: الجمعة الأخيرة من أبريل. */
    fun start(year: Int): LocalDate = lastWeekday(year, 4, DayOfWeek.FRIDAY)

    /** آخر يوم بالتوقيت الصيفي: الخميس الأخير من أكتوبر. */
    fun end(year: Int): LocalDate = lastWeekday(year, 10, DayOfWeek.THURSDAY)

    /** هل التاريخ داخل فترة التوقيت الصيفي؟ (أول يوم وآخر يوم داخلين). */
    fun isActive(d: LocalDate): Boolean = !d.isBefore(start(d.year)) && !d.isAfter(end(d.year))

    /** فرق الساعة عن التوقيت القياسي: ٦٠ دقيقة صيفًا و٠ شتاءً. */
    fun offsetMinutes(d: LocalDate): Int = if (isActive(d)) 60 else 0

    /** تغيير واحد قادم: [date] اليوم اللي بيتغيّر فيه الوضع، و[active] الوضع الجديد بعده. */
    class Change(val date: LocalDate, val active: Boolean)

    /** أول تغيير عند [from] أو بعده — للسطر اللي بيقول للمستخدم إمتى الساعة بتتغيّر. */
    fun nextChange(from: LocalDate): Change {
        val s = start(from.year)
        val e = end(from.year)
        return when {
            from.isBefore(s) || from.isEqual(s) -> Change(s, true)
            from.isBefore(e) || from.isEqual(e) -> Change(e, false)
            else -> Change(start(from.year + 1), true)
        }
    }

    /** آخر يوم في الشهر واقع على يوم الأسبوع المطلوب. */
    private fun lastWeekday(year: Int, month: Int, dow: DayOfWeek): LocalDate {
        val last = LocalDate.of(year, month, 1).plusMonths(1).minusDays(1)
        val back = (last.dayOfWeek.value - dow.value + 7) % 7
        return last.minusDays(back.toLong())
    }
}
