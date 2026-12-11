/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.time.LocalDate

/**
 * الحفظ بالتباعد — **SM-2 مبسّط**، محلي بالكامل في نفس المخزن المشفّر ([CryptoStore]). صفر شبكة.
 *
 * لكل عنصر (آية `surah:ayah` أو درس `lesson:<id>`) سجل من خمس خانات:
 * `ease|interval|reps|due|lastQ` — المعامل السهل (بمية، عدد صحيح بلا كسور عايمة في التخزين)،
 * الفاصل بالأيام، عدد المراجعات، يوم الاستحقاق (ISO)، وجودة آخر إجابة (٠–٥).
 *
 * **قواعد SM-2 اللي بنستخدمها:** جودة < ٣ ⇒ الفاصل يرجّع يوم واحد والمراجعات تتصفّر (والسهولة تنزل)،
 * وإلا الفاصل ١ ثم ٦ ثم `interval × ease`. السهولة بين ١٣٠ و٢٥٠ (١٫٣–٢٫٥).
 * العناصر المستحقة بتتعرّف من فهرس `srs_ids` — مفيش مسح للمفاتيح ولا قراءة غير ضرورية.
 */
object HifzSrs {

    const val MIN_EASE = 130
    const val MAX_EASE = 250
    const val DEFAULT_EASE = 250

    /** جودة الإجابة ٠–٥ (٠ نسيت خالص · ٥ سهل). */
    val QUALITIES = intArrayOf(0, 1, 2, 3, 4, 5)

    class Card(
        val id: String,
        val ease: Int,
        val intervalDays: Int,
        val reps: Int,
        val due: String,
        val lastQ: Int,
    ) {
        fun dueDate(): LocalDate = LocalDate.parse(due)
        fun line(): String = "$ease|$intervalDays|$reps|$due|$lastQ"
    }

    private fun key(id: String) = "srs_" + id
    private const val INDEX_KEY = "srs_ids"

    private fun ids(): List<String> = Guard.safe("srs-ids", emptyList<String>()) {
        val raw = CryptoStore.read(INDEX_KEY)?.let { String(it) } ?: ""
        raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun writeIds(list: List<String>) {
        Guard.safe("srs-ids-w", false) { CryptoStore.writeNow(INDEX_KEY, list.joinToString(",").toByteArray()) }
    }

    fun card(id: String): Card? = Guard.safe("srs-read", null as Card?) {
        val raw = CryptoStore.read(key(id))?.let { String(it) } ?: return@safe null
        val p = raw.split("|")
        if (p.size != 5) return@safe null
        Card(
            id = id,
            ease = p[0].toIntOrNull() ?: DEFAULT_EASE,
            intervalDays = p[1].toIntOrNull() ?: 0,
            reps = p[2].toIntOrNull() ?: 0,
            due = p[3],
            lastQ = p[4].toIntOrNull() ?: 0,
        )
    }

    /** كل العناصر المعروفة. */
    fun all(): List<Card> = ids().mapNotNull { card(it) }

    /**
     * تقييم عنصر: بيحسب الحالة الجديدة، بيكتبها، وبيرجّعها. [q] برّه ٠–٥ بيرجع `null` بلا كتابة.
     */
    fun review(id: String, q: Int, today: LocalDate = LocalDate.now()): Card? {
        if (q !in QUALITIES) return null
        val prev = card(id)
        val ease0 = prev?.ease ?: DEFAULT_EASE
        val reps0 = prev?.reps ?: 0
        val interval0 = prev?.intervalDays ?: 0
        // SM-2: جودة أقل من ٣ = فشل ⇒ إعادة من أول النهارده، والسهولة تنزل.
        val ease = (ease0 + (q - 3) * 10).coerceIn(MIN_EASE, MAX_EASE)
        val (reps, interval) = if (q < 3) {
            0 to 1
        } else {
            val next = when (reps0) {
                0 -> 1
                1 -> 6
                else -> maxOf(1, (interval0 * ease + 50) / 100)
            }
            (reps0 + 1) to next
        }
        val c = Card(id, ease, interval, reps, today.plusDays(interval.toLong()).toString(), q)
        Guard.safe("srs-write", false) { CryptoStore.writeNow(key(id), c.line().toByteArray()) }
        if (prev == null) writeIds(ids() + id)
        return c
    }

    /** العناصر المستحقة (يوم الاستحقاق ≤ اليوم)، الأقدم استحقاقًا الأول. */
    fun due(today: LocalDate = LocalDate.now()): List<Card> =
        all().filter { !it.dueDate().isAfter(today) }.sortedBy { it.due }

    fun dueCount(today: LocalDate = LocalDate.now()): Int = due(today).size

    fun knownCount(): Int = all().size

    /** توزيع المستحق على الأيام الجاية — للعرض «بكرة · بعده». */
    fun upcoming(today: LocalDate = LocalDate.now(), days: Int = 7): List<Pair<String, Int>> =
        (0 until days).map { d ->
            val day = today.plusDays(d.toLong()).toString()
            day to all().count { it.due == day }
        }

    /** نص واحد للنسخة الاحتياطية: `id:ease|interval|reps|due|q;…` */
    fun export(): String = all().joinToString(";") { it.id + ":" + it.line() }

    /** استرجاع: بيرجّع عدد البطاقات اللي اتقرت. أي سطر تالف بيتخطّى بلا رمي. */
    fun import(text: String): Int {
        var n = 0
        val known = ids().toMutableList()
        for (part in text.split(";")) {
            val i = part.indexOf(':')
            if (i <= 0) continue
            val id = part.substring(0, i).trim()
            val body = part.substring(i + 1).trim()
            if (id.isEmpty() || body.split("|").size != 5) continue
            Guard.safe("srs-import", false) { CryptoStore.writeNow(key(id), body.toByteArray()) }
            if (id !in known) known.add(id)
            n++
        }
        writeIds(known)
        return n
    }
}
