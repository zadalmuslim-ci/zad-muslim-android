/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * «أطلس الفتوحات والمدن عبر الزمن» — المعرّف `futuhat`.
 *
 * **المصدر الحقيقي:** كتاب «فتوح البلدان» للبلاذري في مكتبة OpenITI، مفتاحه `oje` في
 * `oi_books.json` (قسم `hist`)، ٩٢ قسمًا. الشاشة مش بترسم أطلس ولا خريطة بالإيد — بتفتح
 * **قارئ المكتبة نفسه** ([OiLibScreen]) على الكتاب ده بالحرف: فهرس الأقسام، والقارئ، والبحث.
 *
 * ليه كده: التطبيق عنده ٢٨٤ كتابًا في المكتبة بنفس القارئ المختبَر. أطلس مرسوم بالإيد كان هيبقى
 * محتوى مخترعًا جنب نص حقيقي موجود. الخريطة — لو اتعملت يومًا — بند منفصل، والنص أهم من الرسم.
 *
 * المعرّف كان في `GEN_ENTRIES` بلا نص لقطة وبلا مسار، فما كانش بيتعرض خالص.
 */
object Futuhat {
    /** مفتاح الكتاب في `oi_books.json`. تغييره هنا بيكسر [FutuhatTest] فورًا. */
    const val BOOK_KEY = "oje"

    /** الكتاب نفسه من المكتبة المحمّلة — `null` لو المكتبة مش محمّلة أو المفتاح اتغيّر. */
    fun book(lib: OiLib?): OiBook? = lib?.book(BOOK_KEY)
}

/** الشاشة: نفس مسار المكتبة (`library`) بالكتاب مفتوحًا من أول لحظة. */
@Composable
fun FutuhatScreen() {
    val lib = remember { Oi.load(Assets.oi) }
    OiLibScreen(
        lib = lib,
        oiIndexJs = Assets.oiIndexOrStart(),
        tag = "futuhat",
        startBook = Futuhat.book(lib),
        onImport = { Nav.go("corpusImport", 1) },
    )
}
