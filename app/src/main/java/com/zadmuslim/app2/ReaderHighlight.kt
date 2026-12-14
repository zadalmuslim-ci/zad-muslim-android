/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * تظليل الجملة في قارئ الكتب — **جملة واحدة لكل فقرة**.
 *
 * المرحلة ١: بنستخدم `hlPara`/`hlRange` اللي موجودين أصلًا في [ReaderSurface] (اللي بيظلل كلمة
 * القراءة الصوتية)، بس بنقراهم من التخزين. **صفر تغيير في `DisplayModes`** — الرسم مش بيتغيّر،
 * اللي بيتغيّر إن المدى بيفضل محفوظ بدل ما يختفي مع آخر كلمة قُرِئت.
 *
 * التخزين: مفتاح واحد لكل كتاب (`hl:<bookKey>`)، وجواه `فقرة:بداية-نهاية`. **آخر جملة علّمتها في
 * الفقرة هي اللي بتفضل** — سلوك معرَّف، مش تراكم.
 */
object ReaderHighlight {

    /** مفتاح التخزين لكل كتاب. */
    fun key(book: String): String = "hl:" + book.trim()

    /** ترميز: (فقرة، مدى) ⇒ `3:10-24`. مدى null أو فقرة سالبة ⇒ نص فاضي (مسح). */
    fun encode(para: Int, range: IntRange?): String {
        if (range == null || para < 0) return ""
        val a = range.first.coerceAtLeast(0)
        val b = range.last.coerceAtLeast(a)
        return para.toString() + ":" + a + "-" + b
    }

    /** فك الترميز. أي شكل تالف ⇒ null، مش استثناء: تظليل تالف مش سبب لوقوع القارئ. */
    fun decode(raw: String): Pair<Int, IntRange>? {
        val t = raw.trim()
        if (t.isEmpty()) return null
        val c = t.indexOf(':')
        if (c <= 0) return null
        val para = t.substring(0, c).toIntOrNull() ?: return null
        if (para < 0) return null
        val rest = t.substring(c + 1)
        val dash = rest.indexOf('-')
        if (dash <= 0) return null
        val a = rest.substring(0, dash).toIntOrNull() ?: return null
        val b = rest.substring(dash + 1).toIntOrNull() ?: return null
        if (a < 0 || b < a) return null
        return para to (a..b)
    }

    /** التظليل المحفوظ للكتاب، أو null لو مفيش. */
    fun read(book: String): Pair<Int, IntRange>? =
        Guard.safe("hl-read", null as String?) { CryptoStore.read(key(book))?.let { String(it) } }
            ?.let { decode(it) }

    /** يحفظ مدى فقرة واحدة. range == null ⇒ يمسح التظليل. */
    fun write(book: String, para: Int, range: IntRange?): Boolean {
        val v = encode(para, range)
        if (Guard.safe("hl-write", false) { CryptoStore.writeWait(key(book), v.toByteArray()) }) return true
        WriteFaults.fail("reader-highlight")
        return false
    }
}
