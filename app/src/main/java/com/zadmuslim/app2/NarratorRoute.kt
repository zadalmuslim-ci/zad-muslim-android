/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * الراوي اللي المستخدم فتحه من سلسلة السند: المسار بين سطر الراوي في شاشة الحديث وشاشة الراوي.
 *
 * الاسم هو اللي اتكتب في نص الحديث زي ما المصنف كتبه ([zadcore.IsnadParser] بيرجّعه من النص نفسه) —
 * مفيش تطبيع ولا تعديل هنا. الشاشة بتبني منه البطاقة، والبروب في `Screens.kt` بيقرا نفس الحقل،
 * فالنص اللي في السجل واللي على الشاشة من مصدر واحد.
 */
object NarratorRoute {
    /** الاسم اللي بيتفتح، أو "" لو محدش اختار راويًا لسه. */
    @Volatile var name: String = ""

    fun open(narrator: String) { name = narrator }
}

/**
 * قفزة من شاشة الراوي لصفحة حديث بعينه: (معرّف الكتاب، موضع الحديث في الكتاب).
 *
 * الطلب بيتاخد **مرة واحدة** ([take]) وبيتفضّى: رجوع المستخدم لقائمة الكتب وفتحه كتابًا تاني
 * ما يفتحش نفس الحديث تاني من غير ما يطلبه.
 */
/** رجوع شاشة الراوي: لكتب الحديث. دالة مسمّاة عشان جسم `ScreenDef` يفضل نداءً واضحًا للمولّد. */
fun narratorBack() { Nav.go("hadithBooks", 1) }

/** صف حديث لكتاب مشحون: بيفتح الكتاب على الحديث نفسه مرة واحدة. */
fun narratorOpenHadith(bookId: String, row: Int) { HadithJump.go(bookId, row); Nav.go("hadithBooks", 1) }

object HadithJump {
    private var bookId: String = ""
    private var row: Int = -1

    fun go(book: String, row: Int) { bookId = book; this.row = row }

    /** الطلب الجاهز مرة واحدة، وبعدها null — أو null لو مفيش طلب أصلًا. */
    fun take(): Pair<String, Int>? {
        val b = bookId
        val r = row
        bookId = ""
        row = -1
        return if (b.isEmpty() || r < 0) null else Pair(b, r)
    }
}
