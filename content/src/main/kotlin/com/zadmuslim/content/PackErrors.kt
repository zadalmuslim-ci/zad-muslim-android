package com.zadmuslim.content

/**
 * 2026-12-11 (F12): فشل قراءة الباك ما بقاش null صامت.
 *
 * قبل كده `PackSource.has/bytes` كانوا بيمسكوا الاستثناء ويرجّعوا false/null، فالمحتوى كان بيختفى من غير
 * سطر واحد للمستخدم ولا للسجل. دلوقتى كل فشل بيتسجل بالاسم ونوع الاستثناء، والفحص الكامل بيعرض العدد.
 * السجل محدود (200) وبمفتاح الاسم، فمش بيتضخم.
 */
object PackErrors {
    private const val CAP = 200
    private val map = java.util.Collections.synchronizedMap(LinkedHashMap<String, String>())

    fun note(path: String, why: String) { synchronized(map) { if (map.containsKey(path) || map.size < CAP) map[path] = why } }
    fun note(path: String, e: Throwable) = note(path, e.javaClass.simpleName + (e.message?.let { ": " + it.take(120) } ?: ""))
    fun snapshot(): Map<String, String> = synchronized(map) { LinkedHashMap(map) }
    fun size(): Int = synchronized(map) { map.size }
    fun clear() { synchronized(map) { map.clear() } }
}
