/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

/** Minimal strict JSON parser (objects, arrays, strings, numbers, true/false/null). Pure Kotlin, no Android dependency. */
class JsonError(m: String) : Exception(m)

class Json(private val s: String) {
    companion object {
        const val MAX_DEPTH = 256
        /** Hard ceiling on the text one parse may take. Measured on the largest file the app ships
         *  (data/tafsir_baghawi.js): 4,225,964 chars = 7,436,687 UTF-8 bytes, and one parse of it costs 12.0 MB of
         *  heap (MemProbeTest, used 102.8 -> 114.8 MB). So this leaves 4x headroom in chars (~2.8 bytes of heap per
         *  char, about 48 MB at the limit) and still refuses the oversized input that used to be handed straight to
         *  the parser (an out-of-memory kill, not an error). */
        const val MAX_CHARS = 16 * 1024 * 1024
    }
    init { if (s.length > MAX_CHARS) throw JsonError("input of ${s.length} chars is over the $MAX_CHARS limit") }
    private var i = 0
    fun parse(): Any? { ws(); val v = value(); ws(); if (i != s.length) throw JsonError("trailing data at $i"); return v }
    /** Parses one value and ignores what follows (used for data js files). */
    fun parsePrefix(): Any? { ws(); return value() }
    /** Skips whitespace and JS comments; the data files carry block and line notes between tokens. */
    private fun ws() {
        while (i < s.length) {
            val c = s[i]
            if (c == ' ' || c == '\n' || c == '\r' || c == '\t') { i++; continue }
            if (c == '/' && i + 1 < s.length && s[i + 1] == '*') { val e = s.indexOf("*/", i + 2); i = if (e < 0) s.length else e + 2; continue }
            if (c == '/' && i + 1 < s.length && s[i + 1] == '/') { val e = s.indexOf('\n', i + 2); i = if (e < 0) s.length else e + 1; continue }
            break
        }
    }
    private var depth = 0

    /** R25: كل مدخل مشوّه لازم يطلع JsonError. أي استثناء تاني (IndexOutOfBounds/NumberFormat) بيكسر العقد
     *  اللي النداءات بتعتمد عليه، فكل قراءة `s[i]` هنا مسبوقة بفحص `i < s.length`. */
    private fun eof(where: String): Nothing = throw JsonError("eof in $where at $i")

    private fun value(): Any? {
        if (i >= s.length) throw JsonError("eof")
        // Item 8: a nesting bomb used to overflow the stack. Beyond this depth the parser refuses the input, and the
        // callers already turn a JsonError into a plain message instead of a crash.
        if (depth > MAX_DEPTH) throw JsonError("nesting deeper than $MAX_DEPTH")
        return when (val c = s[i]) {
            '{' -> { depth++; try { obj() } finally { depth-- } }
            '[' -> { depth++; try { arr() } finally { depth-- } }
            '"', '\'' -> str()
            't' -> lit("true", true)
            'f' -> lit("false", false)
            'n' -> lit("null", null)
            else -> if (c == '-' || c in '0'..'9') num() else throw JsonError("unexpected '$c' at $i")
        }
    }
    private fun lit(w: String, v: Any?): Any? { if (!s.startsWith(w, i)) throw JsonError("bad literal at $i"); i += w.length; return v }
    private fun num(): Double {
        val st = i
        if (s[i] == '-') i++
        while (i < s.length && (s[i] in '0'..'9' || s[i] in ".eE+-")) i++
        val tok = s.substring(st, i)
        // R25: `-` و`1e` و`1e+` و`1-` كانوا بيرموا NumberFormatException من toDouble().
        return tok.toDoubleOrNull() ?: throw JsonError("bad number '$tok' at $st")
    }
    private fun str(): String {
        val q = s[i]; i++; val sb = StringBuilder()
        while (true) {
            if (i >= s.length) throw JsonError("unterminated string")
            val c = s[i++]
            when (c) {
                q -> return sb.toString()
                '\\' -> {
                    if (i >= s.length) throw JsonError("unterminated escape at $i")
                    val e = s[i++]
                    when (e) {
                        '"' -> sb.append('"'); '\'' -> sb.append('\''); '\\' -> sb.append('\\'); '/' -> sb.append('/')
                        'b' -> sb.append('\b'); 'f' -> sb.append('\u000c'); 'n' -> sb.append('\n'); 'r' -> sb.append('\r'); 't' -> sb.append('\t')
                        'u' -> {
                            // R25: `"\u12"` كان بيدخل substring(i, i+4) على نص أقصر ⇒ StringIndexOutOfBoundsException.
                            if (i + 4 > s.length) throw JsonError("truncated \\u escape at $i")
                            val hex = s.substring(i, i + 4)
                            val code = hex.toIntOrNull(16) ?: throw JsonError("bad \\u escape '$hex' at $i")
                            sb.append(code.toChar()); i += 4
                        }
                        else -> throw JsonError("bad escape at $i")
                    }
                }
                else -> sb.append(c)
            }
        }
    }
    private fun arr(): List<Any?> {
        i++; val l = ArrayList<Any?>(); ws()
        if (i >= s.length) eof("array")
        if (s[i] == ']') { i++; return l }
        while (true) {
            ws(); l.add(value()); ws()
            if (i >= s.length) eof("array")
            val c = s[i++]; if (c == ']') return l; if (c != ',') throw JsonError("array at $i")
        }
    }
    private fun obj(): Map<String, Any?> {
        i++; val m = LinkedHashMap<String, Any?>(); ws()
        if (i >= s.length) eof("object")
        if (s[i] == '}') { i++; return m }
        while (true) {
            ws()
            if (i >= s.length) eof("object")
            val k = if (s[i] == '"' || s[i] == '\'') str() else { val st = i; while (i < s.length && (s[i].isLetterOrDigit() || s[i] == '_' || s[i] == '$')) i++; if (st == i) throw JsonError("key at $i"); s.substring(st, i) }
            ws()
            if (i >= s.length) eof("object")
            if (s[i++] != ':') throw JsonError("colon at $i"); ws(); m[k] = value(); ws()
            if (i >= s.length) eof("object")
            val c = s[i++]; if (c == '}') return m; if (c != ',') throw JsonError("object at $i")
        }
    }
}

/** Canonical text for differential tests: same on the JS side (see tools/canon.js). */
fun canon(v: Any?): String = when (v) {
    null -> "null"
    is Boolean -> v.toString()
    is Double -> if (v == Math.floor(v) && Math.abs(v) < 1e15) v.toLong().toString() else v.toString()
    is String -> "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    is List<*> -> v.joinToString(",", "[", "]") { canon(it) }
    is Map<*, *> -> v.entries.joinToString(",", "{", "}") { canon(it.key as String) + ":" + canon(it.value) }
    else -> throw JsonError("type")
}
