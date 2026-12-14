/* © زاد المسلم · 2026 */
package zadcore

import java.util.concurrent.atomic.AtomicInteger

/**
 * عدّاد القراءات الفاشلة — الرقم اللي بيحوّل «مفيش حاجة» لعطل مقيس.
 *
 * العيب (جرد 2026-12-14): كتير من مسارات القراءة كانت بترجّع `null`/`emptyList()`
 * لمّا القراءة تفشل، فبقى «مفيش محتوى» و«مش قادر أقرا» نفس الشكل على الشاشة.
 * القاعدة اللي بتحكم الملف ده: **الفشل يتسمّى ويتعدّ ويتعرض**،
 * وممنوع يتبلع. المكان هنا (مش في التطبيق) لأن المحرك
 * `zadcore` مايشوفش حاجة من موديول التطبيق، والقراءة الفاشلة من الاتنين لازم تتعدّ.
 *
 * العرض: `lineOrNull()` بيتحط في الإعدادات وفي تقرير الفحص (نفس مكان
 * سطر `WriteFaults`)، والشاشة اللي الفشل بيغيّر معناها بتعرض حالة مسمّاة
 * (مش قائمة فاضية). السجل الخارجي (`onFault`) بيتوصّل من التطبيق لـ`ErrLog`.
 */
object ReadFail {
    /** مدخل واحد: الموضع (`tag`)، اللي اتقرأ وفشل (`what` — بمعرّفه)، وليه (`why`). */
    class F(val tag: String, val what: String, val why: String) {
        /** السطر اللي الشاشة بتعرضه. */
        fun line(): String = tag + " · " + what + " — " + why
    }

    /** أقصى عدد المداخل المحفوظة بالاسم (العدّاد نفسه مابيتسقّفش). */
    const val KEEP = 40

    private val n = AtomicInteger(0)
    private val kept = java.util.Collections.synchronizedList(ArrayList<F>())
    /** آخر فشل، برّا القائمة المحفوظة.
     *  التست مسك عيبًا حقيقيًا هنا: لمّا القائمة توصل `KEEP`، `lastOrNull()` كان بيرجّع آخر
     *  مدخل **محفوظ** مش آخر فشل — يعني سطر الشاشة يتجمّد على حالة قديمة. */
    @Volatile private var newest: F? = null

    /** بيتوصّل من التطبيق مرة واحدة عند الإقلاع لكتابة السطر في `ErrLog`. */
    @Volatile var onFault: ((String) -> Unit)? = null

    /** عدد القراءات الفاشلة من آخر [resetForTest]. */
    val count: Int get() = n.get()

    /**
     * بيسجّل فشل قراءة ويرجّع السبب المسمّى للمستدعي (عشان يحطّه في حالة الشاشة).
     * المداخل بتتقصّ عشان القائمة ماتكبرش ولا تحمل نصّ محتوى.
     */
    fun fail(tag: String, what: String, why: String): String {
        n.incrementAndGet()
        val w = what.take(80)
        val y = why.take(80)
        val f = F(tag, w, y)
        newest = f
        if (kept.size < KEEP) kept.add(f)
        onFault?.invoke(tag + " " + w + " — " + y)
        return tag + ": " + y
    }

    fun snapshot(): List<F> = synchronized(kept) { ArrayList(kept) }

    fun lastOrNull(): F? = newest

    /** السطر اللي بيتحط في تقرير الفحص وفي الإعدادات. */
    fun line(): String {
        val l = lastOrNull()
        return "  قراءات فاشلة: " + count + (if (l == null) "" else " (آخرها: " + l.tag + " · " + l.what + ")")
    }

    /** زي [line] بس `null` لمّا مفيش فشل — الشاشة بتعرض سطر لمّا يبقى فيه حاجة تتقال بس. */
    fun lineOrNull(): String? = if (count == 0) null else line().trim()

    fun resetForTest() { n.set(0); newest = null; synchronized(kept) { kept.clear() } }
}
