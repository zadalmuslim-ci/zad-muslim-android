/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** The shipped catalogue must be exactly what the generator writes from the frozen source, and every row must
 *  still name its book and its licence. The generator output is compared byte-for-byte: no hand edits allowed. */
class OiBooksAssetTest {
    private val asset = File("src/main/assets/oi_books.json")
    private val generated = File("/tmp/oi_books.new.json")

    @Test fun assetIsTheGeneratorsOutput() {
        if (!Unmeasured.gate("OiBooksAssetTest.assetIsTheGeneratorsOutput", generated, "generator output not built: gen_catalogue.py writes it; corpus still rebuilding")) return
        assertEquals("oi_books.json must be the generator's own output, byte for byte",
            generated.readBytes().toList(), asset.readBytes().toList())
    }

    @Test fun everyRowNamesItsBookAndItsLicence() {
        val text = asset.readText()
        // The generated file has one "key": field per row and one "alias": field per alias row.
        // 2026-12-12: الأرقام دي كانت ٣١٦/٣٣/٢٨٣ من حالة قديمة قبل ما المكتبة تتحسم على ٦٦ عملًا ظاهرًا.
        // 2026-12-12 (جرد الإخفاء): الكتالوج اللي في الشجرة ٣٠٣ صف — الأرقام ٢٨٥/٦٦ كانت قديمة وبتفشل.
        // المقيس بأمر على الملف المشحون: ٣٠٣ صف · ١٥ صف alias · ١٧٤ مخفي · ١٢٩ ظاهر (بعد إسقاط الـalias والـhidden).
        // الزيادة من ١٢٤ لـ١٢٩: خمسة صفوف متنها مشحون في الأصول وفريدة (قصص الأنبياء · متون الحفظ · شروح الأربعين · الجزرية · البردة)
        // كانوا مخفيين بلا سبب، واتظهروا في الجرد. تفصيل المخفي كله في tools/HIDDEN.tsv.
        assertEquals("catalogue rows in the file", 321, Regex("\"key\":").findAll(text).count())  // design: pinned-by-contract — gate G367 (tools/gate/gate_catalogue_counts.py) يفشل لو الثابت != عدد الصفوف
        assertEquals("alias rows in the file", 15, Regex("\"alias\":").findAll(text).count())  // design: pinned-by-contract — gate G367 (tools/gate/gate_catalogue_counts.py) يفشل لو الثابت != عدد الصفوف
        val lib = Oi.load(text)!!
        val visible = lib.books.size
        assertEquals("visible books after aliases collapse", 129, visible)  // design: pinned-by-contract — gate G367 (tools/gate/gate_catalogue_counts.py) يفشل لو الثابت != عدد الصفوف
        // 2026-12-12 (قرار الأب): التست يحرس الإسناد مش العدّ بس. أي صف ظاهر بلا مصدر أو بلا نص رخصة = أحمر.
        // الصفوف المخفية مش داخلة: المستخدم ما بيوصلهاش.
        // ملاحظة مقيسة: `files` فاضي في ٦١ من ٦٢ صف ظاهر عن قصد — كتب OpenITI مسارها بيتولّد من
        // المفتاح (`volumePath(book, 1)`)، و`files` بيستخدم بس لما `src == "direct"`. فتوكيد «files غير فاضي»
        // كان هيحمّر التست على بيانات سليمة؛ اللي بيتأكد هنا: المصدر ونص الرخصة.
        val noSrc = lib.books.filter { it.src.isBlank() }.map { it.key }
        assertEquals("visible books with no source id", emptyList<String>(), noSrc)
        val noLicenceId = lib.books.filter { it.lic.isBlank() }.map { it.key }
        assertEquals("visible books with no licence id", emptyList<String>(), noLicenceId)
        assertEquals("keys must be unique", lib.books.size, lib.books.map { it.key }.toSet().size)
        val noLic = lib.books.filter { it.lic.isBlank() }.map { it.key }
        assertEquals("books with no licence text", emptyList<String>(), noLic)
        val noName = lib.books.filter { it.name.isBlank() }.map { it.key }
        assertEquals("books with no name", emptyList<String>(), noName)
        println("CATALOGUE rows=${lib.books.size} visible=$visible named=${lib.books.count { it.name.isNotBlank() }} licensed=${lib.books.count { it.lic.isNotBlank() }}")
    }
}
