/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.Json

/**
 * درجة حديث الترمذي من الملف المشحون `data/had_tirmidhi_grades.js`.
 *
 * قاعدتان:
 *  ١. **مفيش حكم من عندنا.** الملف مش من عندنا وشكله مش متعاقد عليه، فالقارئ بيمشي على أي شكل
 *     (قاموس رقم→نص، قائمة [رقم، نص]، قائمة كائنات، مفتاح→كائن) وبيقبل بس النص اللي شكله حكم:
 *     فيه واحدة من كلمات الأحكام (صحيح · حسن · ضعيف · غريب · منكر · شاذ · متروك · موضوع · إسناده · رجاله).
 *     أي نص تاني بيتعدّ مرفوض ومش بيتحوّل لحكم.
 *  ٢. **الرقم هو رقم الحديث في الكتاب نفسه** زي ما هو في `TakhrijHit.num`. مفيش رقم بيتحسب.
 *
 * الشاشة: `TakhrijScreen` بتحط السطر تحت كل نتيجة من الترمذي، ولو مفيش درجة بتقول [UNKNOWN].
 */
object TirmidhiGrades {

    class Stats(val root: String, val seen: Int, val accepted: Int, val dropped: Int, val note: String)

    const val FILE = "data/had_tirmidhi_grades.js"
    const val UNKNOWN = "مفيش درجة مسجّلة لهذا الحديث في الملف المشحون"

    /** كلمات الأحكام. النص اللي مفيش فيه ولا واحدة منهم مش حكم. */
    private val MARKS = listOf(
        "صحيح", "حسن", "ضعيف", "غريب", "منكر", "شاذ", "متروك", "موضوع", "إسناده", "اسناده", "رجاله", "ثقة",
    )

    @Volatile var source: (String) -> String? = { p -> BookPack.volumeJs(p) }

    @Volatile private var map: Map<Int, String> = emptyMap()
    @Volatile private var stats: Stats = Stats("—", 0, 0, 0, "لم يُقرأ بعد")
    @Volatile var loaded = false
        private set

    fun load(): Map<Int, String> {
        if (loaded) return map
        synchronized(this) {
            if (loaded) return map
            val js = try { source(FILE) } catch (e: Exception) { ErrLog.log("tirmidhi.source", FILE + ": " + e.javaClass.simpleName + " — " + e.message); null }
            if (js == null) {
                stats = Stats("—", 0, 0, 0, "الملف غير موجود: " + FILE)
                loaded = true
                return map
            }
            adopt(parse(js))
            return map
        }
    }

    fun adopt(m: Map<Int, String>) {
        map = m
        loaded = true
    }

    fun grade(num: Int): String? {
        if (map.isEmpty()) load()
        return map[num]
    }

    fun count(): Int {
        if (map.isEmpty()) load()
        return map.size
    }

    fun stats(): Stats {
        // parse() بيحط الأرقام بنفسه؛ مفيش إعادة قراءة بتمسحها.
        if (!loaded && stats.seen == 0 && stats.accepted == 0) load()
        return stats
    }

    fun forget() {
        synchronized(this) {
            map = emptyMap(); loaded = false
            stats = Stats("—", 0, 0, 0, "لم يُقرأ بعد")
        }
    }

    /** النص ده حكم ولا لأ. الفلتر الوحيد اللي بيمنع إن أي نص يتحوّل لدرجة. */
    fun isGrade(s: String): Boolean {
        val t = s.trim()
        if (t.length < 3 || t.length > 120) return false
        for (m in MARKS) if (t.contains(m)) return true
        return false
    }

    /** قراءة بلا تعاقد على الشكل. بيرجّع رقم الحديث → نص الحكم. */
    fun parse(js: String): Map<Int, String> {
        val out = LinkedHashMap<Int, String>()
        val c = intArrayOf(0, 0)
        val start = firstJsonStart(js)
        if (start < 0) {
            stats = Stats("—", 0, 0, 0, "مفيش JSON في الملف")
            return out
        }
        val root = try { Json(js.substring(start)).parsePrefix() } catch (e: Exception) {
            ErrLog.log("GRADES", "parse failed: " + e.javaClass.simpleName)
            null
        }
        if (root == null) {
            stats = Stats("—", 0, 0, 0, "الملف مش JSON صالح")
            return out
        }
        val rootName = when (root) {
            is Map<*, *> -> "map(" + root.size + ")"
            is List<*> -> "list(" + root.size + ")"
            else -> root.javaClass.simpleName
        }
        walk(root, out, 0, c)
        val note = if (out.isEmpty()) "صفر مقبول: الشكل غير متوقّع" else "مقروء من " + FILE
        stats = Stats(rootName, c[0], out.size, c[1], note)
        if (out.isEmpty()) ErrLog.log("GRADES", "no grades accepted from " + FILE + " root=" + rootName)
        return out
    }

    private fun firstJsonStart(js: String): Int {
        val from = js.lastIndexOf("*/").let { if (it < 0) 0 else it + 2 }
        for (i in from until js.length) if (js[i] == '{' || js[i] == '[') return i
        return -1
    }

    private fun walk(node: Any?, out: MutableMap<Int, String>, depth: Int, c: IntArray) {
        if (depth > 8) return
        when (node) {
            is Map<*, *> -> {
                var allStrings = node.isNotEmpty()
                for ((_, v) in node) if (v !is String) { allStrings = false; break }
                if (allStrings) {
                    for ((k, v) in node) {
                        val n = k?.toString()?.trim()?.toIntOrNull()
                        val g = (v as String).trim()
                        if (n == null) continue
                        c[0]++
                        if (isGrade(g)) { if (!out.containsKey(n)) out[n] = g } else c[1]++
                    }
                    return
                }
                for ((k, v) in node) {
                    val n = k?.toString()?.trim()?.toIntOrNull()
                    if (n != null) {
                        val g = gradeInside(v, 0)
                        if (g != null) {
                            c[0]++
                            if (!out.containsKey(n)) out[n] = g
                            continue
                        }
                    }
                    walk(v, out, depth + 1, c)
                }
            }
            is List<*> -> {
                for (x in node) {
                    if (x is List<*> && x.size >= 2) {
                        val n = numOf(x[0])
                        val g = (x[1] as? String)?.trim()
                        if (n != null && g != null) {
                            c[0]++
                            if (isGrade(g)) { if (!out.containsKey(n)) out[n] = g } else c[1]++
                            continue
                        }
                    }
                    if (x is Map<*, *>) {
                        val pr = pairOf(x)
                        if (pr != null) {
                            c[0]++
                            if (!out.containsKey(pr.first)) out[pr.first] = pr.second
                            continue
                        }
                    }
                    walk(x, out, depth + 1, c)
                }
            }
            else -> {}
        }
    }

    /** زوج (رقم، حكم) من كائن واحد: أول قيمة رقمية + أول نص شكله حكم. */
    private fun pairOf(m: Map<*, *>): Pair<Int, String>? {
        var n: Int? = null
        var g: String? = null
        for ((k, v) in m) {
            if (n == null) n = numOf(v)
            if (g == null && v is String && isGrade(v)) g = v.trim()
            val ks = k?.toString()?.lowercase()
            if (ks != null && (ks == "grade" || ks == "hukm" || ks == "درجة" || ks == "حكم") && v is String && isGrade(v)) {
                g = v.trim()
            }
        }
        return if (n != null && g != null) Pair(n, g) else null
    }

    private fun numOf(v: Any?): Int? = when (v) {
        is Number -> v.toInt()
        is String -> v.trim().toIntOrNull()
        else -> null
    }

    private fun gradeInside(node: Any?, depth: Int): String? {
        if (depth > 4) return null
        when (node) {
            is String -> return node.trim().takeIf { isGrade(it) }
            is Map<*, *> -> for ((_, v) in node) gradeInside(v, depth + 1)?.let { return it }
            is List<*> -> for (x in node) gradeInside(x, depth + 1)?.let { return it }
            else -> {}
        }
        return null
    }
}
