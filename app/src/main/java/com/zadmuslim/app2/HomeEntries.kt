/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics

/**
 * مداخل الرئيسية — تعريف واحد بيتقاس عليه كل سمة.
 *
 * المشكلة اللي الملف ده موجود عشانها: التصميم الزخرفي (`HomeOrnateScreen`) كان بيترسم بدل شجرة
 * الرئيسية العادية، ومكانش بياخد `defs` أصلاً. النتيجة إن السمة اللي بتستخدمه («مصحف الليل»)
 * بتفقد **كل** بلاطات الشاشات وكل المداخل الثابتة — يعني المستخدم على السمة دي مش قادر يوصل
 * لأي شاشة من الرئيسية. و«مفيش عنصر» مش نقص ميزة، ده فقد تنقّل.
 *
 * الحل: المداخل الثابتة ([FIXED]) والبلاطات بتترسم بدوال واحدة بينادي عليها المسارين، والعدد
 * بيتحسب من `defs` نفسها وبيتعلن على عقدة الرئيسية كخاصية semantics ([homeEntryCount]) —
 * فالحارس (`HomeEntriesParityTest`) بيقيس **الشجرة المبنية** لكل سمة، مش ملف التخطيط.
 */
object HomeEntries {

    /** المداخل الثابتة اللي فوق البلاطات: حديث اليوم · تتبّع الصلاة · محاسبة النفس. */
    const val FIXED = 3

    /** كل مدخل في الرئيسية: بلاطة لكل شاشة مسجّلة + المداخل الثابتة. */
    fun count(defs: List<ScreenDef>): Int = defs.size + FIXED
}

/** خاصية semantics للعدد — مش contentDescription، فمفيش أثر على قارئ الشاشة. */
val HomeEntryCount = SemanticsPropertyKey<Int>("HomeEntryCount")
var SemanticsPropertyReceiver.homeEntryCount by HomeEntryCount

/** بيعلن عدد المداخل اللي الشجرة دي بترسمها فعلاً. */
fun Modifier.homeEntries(defs: List<ScreenDef>): Modifier =
    this.semantics { homeEntryCount = HomeEntries.count(defs) }
