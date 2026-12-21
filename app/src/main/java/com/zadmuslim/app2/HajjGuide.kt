/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * دليل الحج والعمرة — **محرّك الخطوات**، والنصوص بتيجي من حزمة المحتوى مش من هنا.
 *
 * الملف ده مالوش أي نص مناسك مكتوب بالإيد: بياخد `List<Rite>` من [source] (اللي بيربطه محمّل
 * المحتوى)، وبيحفظ **موضع المستخدم** في كل تبويب لوحده في المخزن المشفّر (`hajj_pos_omra` ·
 * `hajj_pos_hajj`)، فلو قفل التطبيق في منى يرجع لاقي نفسه في نفس الخطوة.
 *
 * كل الدوال حسابية/تخزين، فبتتجرّب على الJVM من غير شاشة.
 */
object HajjGuide {

    /** خطوة واحدة: كل حقل بييجي من المحتوى، وأي حقل فاضي بيتعرض مش بيتشال. */
    class Rite(
        val id: String,
        val title: String,
        val body: String,
        val dua: String,
        val mistakes: String,
    )

    enum class Track(val id: String, val label: String) { OMRA("omra", "عمرة"), HAJJ("hajj", "حج") }

    /** مصدر النصوص — بيربطه محمّل المحتوى. قبل كده القائمة فاضية والشاشة بتقول إن المحتوى لسه. */
    @Volatile
    var source: ((Track) -> List<Rite>)? = null

    fun rites(track: Track): List<Rite> = source?.invoke(track) ?: emptyList()

    private fun key(track: Track) = "hajj_pos_" + track.id

    /** موضع المستخدم، مقصوص على حدود القائمة — لو المحتوى اتغيّر والموضع بقى برّه، بيرجع لآخر خطوة. */
    fun position(track: Track): Int {
        val saved = Guard.safe("hajj-pos", 0) {
            CryptoStore.read(key(track))?.let { String(it) }?.trim()?.toIntOrNull() ?: 0
        }
        val n = rites(track).size
        return if (n == 0) 0 else saved.coerceIn(0, n - 1)
    }

    /** `false` = الموضع مش محفوظ (والشاشة بتقرا الموضع المحفوظ). */
    fun setPosition(track: Track, i: Int): Boolean {
        val n = rites(track).size
        if (n == 0) return true
        return Guard.safe("hajj-pos-w", false) { CryptoStore.writeNow(key(track), i.coerceIn(0, n - 1).toString().toByteArray()) }
    }

    /** الخطوة الجاية — بترجع الموضع الجديد، وبتوقف عند آخر خطوة (مفيش لف). */
    fun next(track: Track): Int {
        val n = rites(track).size
        val p = (position(track) + 1).coerceAtMost(if (n == 0) 0 else n - 1)
        setPosition(track, p)
        return p
    }

    fun prev(track: Track): Int {
        val p = (position(track) - 1).coerceAtLeast(0)
        setPosition(track, p)
        return p
    }

    fun reset(track: Track) = setPosition(track, 0)

    /** التقدّم ٠..١ — للشريط. قائمة فاضية ⇒ صفر مش قسمة على صفر. */
    fun progress(track: Track): Float {
        val n = rites(track).size
        return if (n == 0) 0f else (position(track) + 1).toFloat() / n.toFloat()
    }

    fun atEnd(track: Track): Boolean {
        val n = rites(track).size
        return n > 0 && position(track) == n - 1
    }

    fun atStart(track: Track): Boolean = position(track) == 0

    /** «٣ من ٧» — العدد من القائمة، مش مكتوب. */
    fun counter(track: Track): String {
        val n = rites(track).size
        return if (n == 0) "" else Digits.num(position(track) + 1) + " من " + Digits.num(n)
    }
}
