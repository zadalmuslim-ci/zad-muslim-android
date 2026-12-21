/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * 2026-12-11 (F3): رقم جيل ملف `keys.enc` — بلا أندرويد، مقيس في KeyGenTest.
 *
 * قبل كده الملف كان بيتكتب مرة واحدة وما بيتغيّرش أبدًا: مفيش دوران، ومفيش طريقة تعرف إن الملف من بناء أقدم
 * أو أحدث. دلوقتى الجيل في أول سطر: أقدم ⇒ يُعاد التغليف بالمفتاح الحالى، أحدث ⇒ يُرفض.
 */
object KeyGen {
    /** جيل البناء الحالى. بيتزوّد لما تغليف المحتوى يتغيّر. */
    const val CURRENT = 2
    enum class Decision { KEEP, REWRITE, REFUSE }

    fun decide(stored: Int, current: Int = CURRENT): Decision = when {
        stored < current -> Decision.REWRITE
        stored == current -> Decision.KEEP
        else -> Decision.REFUSE
    }

    /** (الجيل، بقية الملف). ملف قديم بلا سطر جيل = الجيل 0. */
    fun parse(body: String): Pair<Int, String> {
        val first = body.substringBefore('\n')
        if (!first.startsWith("gen=")) return 0 to body
        return (first.removePrefix("gen=").trim().toIntOrNull() ?: 0) to body.substringAfter('\n', "")
    }

    fun compose(gen: Int, rest: String): String = "gen=" + gen + "\n" + rest

    // 2026-12-14 (دمج أعمى مقيس): التعريف ده كان موجود مرتين — هنا وفي `Security.kt:551` — بعد
    // دمج قال `Auto-merging … Security.kt` بلا تعارض. الكومبايل شاف تعريف واحد والأعضاء التانية ضاعت.
    // الاتحاد هنا: أعضاء العلامة (`attach`/`rotate`/`id`/`rotatedInThisRun`) كانوا في نسخة `Security.kt`
    // وبيستدعيهم `Security.kt:465/508/607`؛ أعضاء الجيل (`CURRENT`/`decide`/`parse`/`compose`) كانوا هنا
    // وبيستدعيهم `Security.kt:1109-1121`. مفيش عضو بنفس الاسم في الاتنين.

    private const val NAME = "keygen.id"
    @Volatile private var file: java.io.File? = null
    @Volatile var id: String? = null
        private set
    /** اتغيّرت العلامة في التشغيل ده؟ (يعني المفتاح اللي في اليد اتولّد دلوقتي). */
    @Volatile var rotatedInThisRun: Boolean = false
        private set

    /** بيتنادى من `KeyHolder.init`: بيقرا العلامة. ملف مش موجود = تثبيت جديد أو ترقية من نسخة قبل العلامة. */
    fun attach(dir: java.io.File) {
        val f = java.io.File(dir, NAME)
        file = f
        rotatedInThisRun = false
        id = try { if (f.isFile) f.readText().trim().ifEmpty { null } else null } catch (e: Throwable) {
            ErrLog.log("KEYGEN", "marker unreadable: " + e.javaClass.simpleName)
            null
        }
    }

    /** مفتاح جديد = جيل جديد. بتتنادى من `aesKey()` وقت التوليد بس. */
    fun rotate() {
        val v = java.util.UUID.randomUUID().toString()
        id = v
        rotatedInThisRun = true
        ErrLog.log("KEYGEN", "keystore key regenerated; marker rotated")
        try { file?.let { AtomicIo.write(it, v.toByteArray(Charsets.UTF_8)) } } catch (e: Throwable) { ErrLog.log("KEYGEN", "marker write failed: " + e.javaClass.simpleName) }
    }

    fun resetForTest() { id = null; rotatedInThisRun = false; file = null }

}
