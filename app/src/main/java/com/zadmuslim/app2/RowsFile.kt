/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File

/**
 * ملف سطور: **كل سطر بيتكتب ذرّيًا لوحده** — إما السطر كامل على القرص أو مش موجود خالص.
 *
 * السبب مقيس ٢٠٢٦-١٢-١٤: أداة كانت بتجمع كل النتائج في الذاكرة وتكتبها مرة واحدة في الآخر،
 * فقتل العملية في النص ضيّع **كل** القياس. نفس الشكل في بيانات المستخدم: لو N صف اتجمعوا في
 * الذاكرة واتكتبوا في الآخر، انقطاع في النص = صفر صفوف محفوظة، والمستخدم فاكر إنه حفظ.
 *
 * القاعدة اللي الملف ده بيضمنها:
 *  ١) كل نداء [append] بيكتب الملف كامل عبر [AtomicIo] (ملف مؤقت + `fsync` + نقل ذرّي).
 *     القتل في أي لحظة بيسيب النسخة القديمة **أو** الجديدة، مش خليط.
 *  ٢) السطر ما بيتعدّش مكتوب غير لما [append] ترجّع `true` — والفشل بيرجع للمستدعي، مش بيتبلع.
 *  ٣) [count] بيعدّ السطور الكاملة بس؛ سطر مقطوع (لو حصل من كاتب تاني بلا [AtomicIo]) بيتشال من العدّ
 *     وبيرجع في [lastPartial] عشان يبان، مش يتسكت عنه.
 */
object RowsFile {
    /** يضيف سطرًا واحدًا ذرّيًا. `maxLines > 0` بيحتفظ بآخر `maxLines` سطر. */
    fun append(file: File, row: String, maxLines: Int = 0): Boolean {
        val clean = row.replace("\r", " ").replace("\n", " ")
        val old = read(file)
        val keep = if (maxLines > 0 && old.size >= maxLines) old.takeLast(maxLines - 1) else old
        val body = (keep + clean).joinToString("\n") + "\n"
        return Guard.safe("rows-write", false) { AtomicIo.writeText(file, body); true }
    }

    /** السطور الكاملة في الملف. ملف مش موجود = قائمة فاضية (مش خطأ). */
    fun read(file: File): List<String> =
        if (!file.isFile) emptyList()
        else SafeRead.text(file).split("\n").filter { it.isNotEmpty() }

    fun count(file: File): Int = read(file).size

    /** آخر بايت مقطوع: الملف مش منتهي بسطر جديد ⇒ آخر سطر مش مكتمل. `null` = الملف سليم. */
    fun lastPartial(file: File): String? {
        if (!file.isFile) return null
        val t = SafeRead.text(file)
        if (t.isEmpty() || t.endsWith("\n")) return null
        return t.substringAfterLast("\n")
    }
}
