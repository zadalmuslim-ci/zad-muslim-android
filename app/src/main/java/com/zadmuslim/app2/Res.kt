/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Outcome of a data read: the value, or why it failed and the line the reader sees. */
sealed class Res<out T> {
    class Ok<T>(val v: T) : Res<T>()
    /** V88: data class مقصودة — `Faults.last` حالة Compose، وBad بمساواة الهوية كان بيولّد كائن جديد
     *  كل قراءة فاشلة ⇒ إبطال + إعادة تركيب ⇒ قراءة تفشل تانى ⇒ حلقة تركيب بلا سكون (AppNotIdleException). */
    data class Bad(val reason: String, val msg: String) : Res<Nothing>()

    companion object {
        /** Runs a read; a throw becomes Bad with the exception's own reason and the reader's message. */
        inline fun <T> of(tag: String, msg: String, f: () -> T): Res<T> =
            try { Ok(f()) } catch (e: Exception) { Faults.bad(tag, msg, e) }
    }
}

/** Every caught read failure passes through here: logged with its own reason, and shown to the reader. */
object Faults {
    const val MSG_ALARM = "تعذّر ضبط المنبّه — راجع صلاحية المنبّهات"
    const val MSG_CONTENT = "تعذّر تحميل المحتوى — أعد التثبيت"
    const val MSG_SEARCH = "تعذّر البحث — جرّب كلمة تانية"
    const val MSG_LIB = "تعذّر فتح المكتبة — ارجع للرئيسية وافتحها تاني"
    const val MSG_FATAWA = "تعذّر فتح الفتاوى — الملف تالف، أعد تثبيت التطبيق"
    const val MSG_HADITH = "تعذّر فتح كتب الحديث — أعد تثبيت التطبيق"
    const val MSG_BOOK = "تعذّر فتح الكتاب — جرّب كتاب تاني"
    const val MSG_BOOK_BAD = "تعذّر فتح الكتاب — الملف تالف أو ناقص، أعد تثبيت التطبيق"
    /** 2026-12-11 (V5): الحزمة سليمة والكتاب أكبر من ذاكرة الجهاز — سطر مش اتهام بالتلف. */
    const val MSG_BOOK_TOO_LARGE = "الكتاب ده أكبر من ذاكرة الجهاز — مقدرتش أفتحه"
    const val MSG_CAL = "تعذّر تحميل التقويم — ارجع للرئيسية وافتحه تاني"

    /** The newest failure, shown as one line on the screen the reader is on. */
    var last by mutableStateOf<Res.Bad?>(null)

    /** الشاشة اللى حصل فيها الخطأ. الإشعار كان بيظهر فوق كل الشاشات، فخطأ بحث قديم كان بيفضل
     *  فوق المصحف والإعدادات. بقى يظهر على شاشته بس. */
    var where: String? = null

    fun bad(tag: String, msg: String, e: Throwable): Res.Bad {
        val reason = (e.message ?: e.javaClass.simpleName).take(160)
        ErrLog.log(tag, reason)
        val b = Res.Bad(reason, msg)
        where = Nav.target
        // V88: بنكتب بس لما القيمة تتغيّر، فالخطأ المتكرر نفسه مبيبطّلش التركيب.
        // V113: الكتابة مش من خيط واحد. الـ٢٥ موضع نداء لـFaults.bad منهم اللي بيتنادى من خيط التحميل
        // (MainActivity.startLoad -> loadAll -> assetText/SafeRead/Books/Fatawa/Hadith/OiLib) ومنهم اللي
        // بيتنادى من التركيب على الـMain (Calendars.hijriLabel جوّه remember). withMutableSnapshot آمن من
        // الاتنين، فبنلف الكتابة مرة واحدة هنا بدل ما نلف ٢٥ موضع.
        if (b != last) androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot { last = b }
        return b
    }

    fun clear() { androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot { last = null } }
}
