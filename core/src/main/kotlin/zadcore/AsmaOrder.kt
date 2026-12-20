/* © زاد المسلم · 2026 */
package zadcore

/**
 * ترتيب أسماء الله الحسنى — منطق نقي، بلا أندرويد وبلا ملفات وبلا شبكة.
 *
 * الاسم في `asma.js` بييجي بالحركات (`الرَّحْمَنُ`)، فالمقارنة الحرفية بتطلّع ترتيب غلط:
 * الحركة بتغيّر الحرف اللي بعدها في المقارنة، و«ال» التعريف بتخلي كل الأسماء تبدأ بألف.
 * عشان كده بنطبّع الاسم قبل المقارنة — والترتيب بيرجّع **فهارس** على القايمة الأصلية،
 * عشان المعنى يفضل مربوط بالاسم بعد الترتيب.
 *
 * الترتيب ثابت (stable): الأسماء اللي ليها نفس المفتاح بيفضلوا بترتيبهم الأصلي،
 * فالناتج واحد على كل جهاز ومقارنته في التست ممكنة.
 */
object AsmaOrder {

    /** الحركات والعلامات اللي بتتشال قبل المقارنة: من U+064B (فتحة) لحد U+0655 (همزة تحت). */
    private fun isMark(c: Char): Boolean = c in '\u064B'..'\u0655' || c == '\u0670' || c == '\u0640'

    /** الاسم مفتاحًا للمقارنة: بلا حركات، بلا تطويل، وبلا «ال» التعريف. */
    fun key(raw: String): String {
        val b = StringBuilder(raw.length)
        for (c in raw) {
            if (isMark(c)) continue
            b.append(c)
        }
        var s = b.toString().trim()
        // «الله» مش «ال» + «له» — الاسم ده ما يتقسمش
        if (s.length > 2 && s.startsWith("ال") && !s.startsWith("الله")) s = s.substring(2)
        return s
    }

    /** فهارس الأسماء مرتّبة بالحروف. */
    fun byLetters(names: List<String>): List<Int> =
        names.indices.sortedWith(compareBy({ key(names[it]) }, { it }))

    /** فهارس الأسماء مرتّبة بمعناها؛ والمعنى الفاضي بيروح الآخر. */
    fun byMeaning(names: List<String>, meanings: List<String>): List<Int> =
        names.indices.sortedWith(
            compareBy(
                { meanings.getOrElse(it) { "" }.isBlank() },
                { key(meanings.getOrElse(it) { "" }) },
                { key(names[it]) },
                { it },
            )
        )
}
