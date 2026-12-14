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
    /* 2026-12-11 (V127): النص القديم كان «تعذّر تحميل المحتوى — أعد التثبيت»، وده كان بيطلب فعل مش هيفيد في
       السبع مواضع اللي بيستخدموه: ستة منهم حتميين من الملف اللي جوه الـAPK (فوق سقف القراءة، أو بصمة الأصل مش
       مطابقة، أو الأصل مش موجود أصلًا، أو ناتج فكّ فوق السقف، أو فشل قراءة سطور المصحف)، والسابع استثناء I/O
       ممكن يتحل بإعادة التثبيت وممكن لأ. النص الجديد بيقول اللي حصل من غير نصيحة غلط، ونوع العطل بالعربي في
       `arabic()` تحت. */
    const val MSG_CONTENT = "تعذّر تحميل المحتوى — ملف البيانات مش مقروء"
    const val MSG_SEARCH = "تعذّر البحث"
    const val MSG_LIB = "تعذّر فتح المكتبة"
    /* V127: «الملف تالف» كان اتهام بلا دليل — نفس النداء بيتنادى على أي استثناء، ومنهم الحجم والذاكرة وI/O
       وملف مش موجود. الكتاب ممكن يكون سليم تمامًا. الرسالة بتقول اللي حصل فعلًا: القراءة ما تمتش. */
    const val MSG_FATAWA = "تعذّر فتح الفتاوى — ملف البيانات مش مقروء"
    const val MSG_HADITH = "تعذّر فتح كتب الحديث"
    const val MSG_BOOK = "تعذّر فتح الكتاب"
    /** V127: نفس السبب — «تالف أو ناقص» على أي استثناء كان بيوهم المستخدم إن الكتاب بايظ وهو سليم. */
    const val MSG_BOOK_BAD = "تعذّر فتح الكتاب — ملف البيانات مش مقروء"
    /** 2026-12-11 (V5): الحزمة سليمة والكتاب أكبر من ذاكرة الجهاز — سطر مش اتهام بالتلف. */
    const val MSG_BOOK_TOO_LARGE = "الكتاب ده أكبر من ذاكرة الجهاز — مقدرتش أفتحه"
    const val MSG_CAL = "تعذّر تحميل التقويم"

    /** الأنواع المعروفة بس. كل نص هنا بلا اسم ملف وبلا رقم، فما فيش حاجة محتاجة ترجمة في السطر اللي بيطلع. */
    const val WHY_TOO_BIG = "الملف أكبر من الحد المسموح"
    const val WHY_MISMATCH = "ملف البيانات مش مطابق"
    const val WHY_MISSING = "ملف البيانات مش موجود"
    const val WHY_READ_FAILED = "تعذّر قراءة ملف البيانات"

    /**
     * 2026-12-11 (V127): السبب الخام اللي الكود سجّله إنجليزي تقني من نص الاستثناءات («stream over the 8388608
     * byte limit»، «vol/data/x.js: integrity mismatch»). كان بيتعرض للمستخدم زي ما هو. بقى بيتحوّل لنوع معروف
     * بالعربي، والسبب الخام بيفضل في `ErrLog` بس. النوع اللي مش في الجدول بيرجّع null، والشاشة بتعرض سطر الرسالة
     * العربي بس (اللي بيقول اللي حصل) — مش النص الإنجليزي ومش تخمين نوع.
     * مفيش اسم ملف ولا رقم في أي نص من الأربعة، فمفيش حاجة محتاجة تحويل مسار لاسم كتاب.
     */
    fun arabic(tag: String, reason: String): String? {
        val r = reason.lowercase()
        return when {
            tag == "read_big" || tag == "file_big" || tag == "lzma_bomb" -> WHY_TOO_BIG
            r.contains("byte limit") || r.contains("bytes, over the") -> WHY_TOO_BIG
            r.contains("integrity mismatch") || r.contains("does not match its pin") -> WHY_MISMATCH
            r.contains("not found in any asset variant") || r.contains("assets unavailable") -> WHY_MISSING
            tag == "read_io" -> WHY_READ_FAILED
            else -> null
        }
    }

    /** One failure as the screen shows it: the tag and reason the code recorded, the reader's line, and where it
     *  happened. The tag is what [arabic] classifies on; the reason stays raw for the log and for a device report. */
    data class Notice(val tag: String, val reason: String, val msg: String, val where: String?)

    /** How many notices are kept and shown. Three: one cause usually fires two or three of these, and a single slot
     *  showed only the last one, so the first (the real cause) was never read. */
    const val KEPT = 3

    /** The newest failure, shown as one line on the screen the reader is on. */
    var last by mutableStateOf<Res.Bad?>(null)

    /** The newest first, at most [KEPT]. Additive: `last` stays for the callers and tests that read it, so nothing
     *  that asked for "the newest failure" changed meaning. Cleared by [clear] together with `last`. */
    var recent by mutableStateOf<List<Notice>>(emptyList())
        private set

    /** عمق نداءات [quiet] على الخيط الحالي. ThreadLocal لأن التحميل بيحصل على خيط تاني غير الـmain. */
    private val quietDepth = ThreadLocal<Int>()

    /** بيلفّ أي حساب بيتنادى من **التركيب** (زي Calendars.hijriLabel جوّه remember): بيسجّل العطل في errors.log
     *  ويرجّع نفس [Res.Bad]، بس **ما بيكتبش حالة snapshot**. السبب: كتابة `last`/`recent` من التركيب وفي نفس
     *  الوقت `FaultLine` بيقرا `recent` في التركيب = الشجرة ما بتسكنش (AppNotIdle في ZadDockTest وZadStatesTest)
     *  وبتطلع `IllegalStateException: Reading a state that was created after the snapshot was taken`
     *  (الستاك: Faults.getRecent(Res.kt) ← FaultLine(MainActivity.kt)). */
    fun <T> quiet(block: () -> T): T {
        val prev = quietDepth.get() ?: 0
        quietDepth.set(prev + 1)
        try { return block() } finally { quietDepth.set(prev) }
    }

    /** الشاشة اللى حصل فيها الخطأ. الإشعار كان بيظهر فوق كل الشاشات، فخطأ بحث قديم كان بيفضل
     *  فوق المصحف والإعدادات. بقى يظهر على شاشته بس. */
    var where: String? = null

    fun bad(tag: String, msg: String, e: Throwable): Res.Bad {
        val reason = (e.message ?: e.javaClass.simpleName).take(160)
        ErrLog.log(tag, reason)
        val b = Res.Bad(reason, msg)
        // من التركيب: اتسجّل في errors.log فوق، ومفيش كتابة حالة هنا (شوف quiet).
        if ((quietDepth.get() ?: 0) > 0) return b
        val here = Nav.target
        where = here
        val n = Notice(tag, reason, msg, here)
        // V88: بنكتب بس لما القيمة تتغيّر، فالخطأ المتكرر نفسه مبيبطّلش التركيب.
        // V113: الكتابة مش من خيط واحد. الـ٣٤ موضع نداء لـFaults.bad منهم اللي بيتنادى من خيط التحميل
        // (MainActivity.startLoad -> loadAll -> assetText/SafeRead/Books/Fatawa/Hadith/OiLib) ومنهم اللي
        // بيتنادى من التركيب على الـMain (Calendars.hijriLabel جوّه remember). withMutableSnapshot آمن من
        // الاتنين، فبنلف الكتابة مرة واحدة هنا بدل ما نلف ٣٤ موضع.
        // 2026-12-14 (N1b): الكتابة **مباشرة**، بدون `Snapshot.withMutableSnapshot`.
        // السبب من ستاك حقيقي: `IllegalStateException: Reading a state that was created after the snapshot was
        // taken` عند `Faults.getRecent` من `FaultLine` في التركيب. الـwithMutableSnapshot بيفتح snapshot جديد
        // وبيطبّقه؛ اللي بيقرا الحالة من snapshot أقدم (التركيب) بيقع. حالة Compose بتتكتب بأمان من أي خيط
        // من غير اللف ده — فاللف مالوش فايدة هنا وبيفتح الكراش من أي خيط، جوّه quiet أو برّه.
        if (b != last || recent.firstOrNull() != n) {
            last = b
            if (recent.firstOrNull() != n) recent = (listOf(n) + recent).take(KEPT)
        }
        return b
    }

    fun clear() {
        // نفس السبب: كتابة مباشرة، بلا snapshot جديد (N1b).
        last = null
        recent = emptyList()
    }
}
