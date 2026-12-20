/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.deeds

/** صف في اللوحة الشرفية: عمل واحد وأرقامه الأربعة. */
data class HonorRow(
    /** العمل نفسه. */
    val deed: Deed,
    /** الأيام المتتالية الحالية. */
    val current: Int,
    /** أطول سلسلة في السجل كله. */
    val best: Int,
    /** كل الأيام المسجَّلة للعمل. */
    val totalDays: Int,
    /** أيام الشهر المعروض. */
    val thisMonth: Int,
)

/**
 * اللوحة الشرفية: ترتيب أعمال المستخدم الأربعة على إنجازه **هو**.
 *
 * اللوحة محلية بالكامل: مفيش شبكة، ومفيش مقارنة بأشخاص تانيين — مفيش سيرفر، ومقارنة أرقام
 * ناس ببعض بلا موافقتهم حاجة مش بنعملها. اللي بيتقاس إنجاز صاحبه، وده اللي الشاشة بتقوله.
 *
 * الترتيب: السلسلة الحالية، وبعدها أطول سلسلة، وبعدها مجموع الأيام، وبعدها ترتيب العمل
 * الثابت — عشان النتيجة تكون واحدة على كل جهاز ومقارنتها في التست ممكنة.
 */
// @feature honorBoard | اللوحة الشرفية | app/src/main/java/com/zadmuslim/app2/DeedsHonors.kt::object HonorBoard | app/src/main/java/com/zadmuslim/app2/Screens.kt::ScreenDef("honor" | wired | ترتيب الأعمال الأربعة على السلسلة والأيام — محلي
object HonorBoard {

    fun rows(log: DeedLog, today: Int, year: Int, month: Int): List<HonorRow> =
        Deed.ALL.map {
            HonorRow(
                deed = it,
                current = log.streak(it, today),
                best = log.bestStreak(it),
                totalDays = log.daysOf(it).size,
                thisMonth = log.countInMonth(it, year, month),
            )
        }.sortedWith(
            compareByDescending<HonorRow> { it.current }
                .thenByDescending { it.best }
                .thenByDescending { it.totalDays }
                .thenBy { it.deed.ordinal }
        )

    /** المركز (يبدأ من ١) لعمل في اللوحة؛ صفر لو العمل مش في اللوحة. */
    fun rankOf(rows: List<HonorRow>, deed: Deed): Int = rows.indexOfFirst { it.deed == deed } + 1

    /** أول صف فيه أي رقم غير صفر، أو null لو السجل فاضي خالص. */
    fun leader(rows: List<HonorRow>): HonorRow? =
        rows.firstOrNull { it.current > 0 || it.best > 0 || it.totalDays > 0 }

    /** سطر أرقام الصف: «سلسلة ٥ · أطول ٩ · ٣٢ يومًا · الشهر ١٢». */
    fun line(row: HonorRow): String =
        "سلسلة " + row.current + " · أطول " + row.best + " · " + row.totalDays + " يومًا · الشهر " + row.thisMonth
}
