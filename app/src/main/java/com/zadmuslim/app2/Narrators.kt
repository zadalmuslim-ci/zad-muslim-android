/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.NarratorIndex

/**
 * فهرس الرواة المشحون: الراوي ← أحاديثه في المكتبة.
 *
 * الملف بيتحسب وقت البناء ([zadcore.NarratorIndex.buildFromDir]) وبيتشحن في الحزمة على `data/narrators.nix`،
 * والتطبيق بيقراه بالبايتات مش كله في الرام. لو الملف غايب أو تالف، [index] بترجّع null والشاشة بتقول
 * «فهرس الرواة غير متاح» — مفيش قائمة فاضية بتدّعي إن الراوي ما لوش أحاديث.
 */
object Narrators {

    const val PATH = "data/narrators.nix"
    const val NOTICE = "فهرس الرواة غير متاح"

    /** قارئ البايتات: الافتراضي من الحزمة، والتست بيحقن قارئه. */
    @Volatile internal var reader: (String) -> ByteArray? = { BookPack.volumeBytes(it) }

    @Volatile private var cached: NarratorIndex? = null
    @Volatile private var tried = false

    /** الفهرس، أو null لو الملف مش موجود أو تالف. الفشل بيتسجّل مرة واحدة، مش كل نداء. */
    fun index(): NarratorIndex? {
        cached?.let { return it }
        if (tried) return null
        synchronized(this) {
            cached?.let { return it }
            if (tried) return null
            tried = true
            val bytes = reader(PATH)
            if (bytes == null) { ErrLog.log("NARRATORS", "missing " + PATH); return null }
            cached = try {
                NarratorIndex.read(bytes)
            } catch (e: Exception) {
                ErrLog.log("NARRATORS", "unreadable " + PATH + ": " + e.javaClass.simpleName)
                null
            }
            return cached
        }
    }

    /** كام حديثًا في المكتبة فيه الراوي ده. صفر لو مش في الفهرس — والشاشة بتفرّق بينها وبين «الفهرس غايب». */
    fun count(name: String): Int = index()?.hadiths(name)?.size ?: 0

    /** كل أحاديث الراوي: (رقم الكتاب، رقم الصف) لكل حديث. */
    fun hadiths(name: String): List<IntArray> = index()?.hadiths(name) ?: emptyList()

    /** تصفير الذاكرة — للتست. */
    internal fun resetForTest() {
        cached = null
        tried = false
    }
}
