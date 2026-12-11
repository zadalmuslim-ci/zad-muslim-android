/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * صيغة ملف النسخة الاحتياطية — منطق نقي: Kotlin فقط، بلا أندرويد وبلا Compose وبلا مخزن.
 *
 * الشكل (ثابت، مقروء، وبيتفتح بأي محرر):
 * ```
 * ZADMUSLIM-BACKUP 3
 * {"format":"zad-backup","version":4,"createdAt":"…","appVersion":"…","sections":{…}}
 * SHA256 <٦٤ حرف hex>
 * ```
 * - السطر الأول: علامة + رقم الإصدار. أي ملف تاني بيتمسك من غير ما نقرا محتواه.
 * - السطر الأخير: بصمة SHA-256 على بايتات سطر المحتوى بالظبط (UTF-8، بعد توحيد نهايات السطور).
 *   أي حرف بيتغيّر، أو قطع في الملف، بيبان قبل أي لمس للحالة.
 * - الطبقة الاختيارية بكلمة سر: سطر المحتوى بيبقى حاوية مشفّرة (`"mode":"password"` + AES-GCM)،
 *   والبصمة بتحسب على الحاوية زي ما هي. البنية ما بتتغيّرش، والقارئ بيفتح الاتنين.
 *
 * كل قراءة بترجع إما حالة جاهزة أو سبب فشل برسالة عربية — ومفيش أي كتابة في المسار ده.
 */

/** قيمة JSON. الأرقام بنصها الخام عشان مفيش فقدان دقة في Long. */
sealed class BVal {
    object Null : BVal()
    data class Bool(val value: Boolean) : BVal()
    data class Num(val raw: String) : BVal()
    data class Str(val value: String) : BVal()
    data class Arr(val items: List<BVal>) : BVal()
    data class Obj(val fields: Map<String, BVal>) : BVal()

    fun asObj(): Obj? = this as? Obj
    fun asArr(): Arr? = this as? Arr
    fun asStr(): String? = (this as? Str)?.value
    fun asBool(): Boolean? = (this as? Bool)?.value
    fun asLong(): Long? = (this as? Num)?.raw?.let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() }
    fun asInt(): Int? = asLong()?.let { if (it in Int.MIN_VALUE..Int.MAX_VALUE) it.toInt() else null }
    fun asDouble(): Double? = (this as? Num)?.raw?.toDoubleOrNull()
}

class BJsonError(message: String) : Exception(message)

object BJson {
    private const val MAX_DEPTH = 64
    /** سقف عناصر أي مصفوفة — فوق كده رفض، عشان ملف صغير بسخاء عناصر ميوصلش لـOOM. */
    const val MAX_ARRAY_ITEMS = 100_000
    private val HEX = "0123456789abcdef".toCharArray()

    fun parse(text: String): BVal {
        val p = Parser(text)
        val v = p.value(0)
        p.skipWs()
        if (!p.atEnd()) throw BJsonError("زيادة بعد نهاية القيمة عند " + p.pos)
        return v
    }

    fun write(value: BVal): String {
        val sb = StringBuilder(512)
        write(value, sb)
        return sb.toString()
    }

    fun write(value: BVal, sb: StringBuilder) {
        when (value) {
            is BVal.Null -> sb.append("null")
            is BVal.Bool -> sb.append(if (value.value) "true" else "false")
            is BVal.Num -> {
                require(isNumberToken(value.raw)) { "رقم مش صالح: " + value.raw }
                sb.append(value.raw)
            }
            is BVal.Str -> writeString(value.value, sb)
            is BVal.Arr -> {
                sb.append('[')
                value.items.forEachIndexed { i, item -> if (i > 0) sb.append(','); write(item, sb) }
                sb.append(']')
            }
            is BVal.Obj -> {
                sb.append('{')
                var first = true
                for ((k, v) in value.fields) {
                    if (!first) sb.append(',')
                    first = false
                    writeString(k, sb); sb.append(':'); write(v, sb)
                }
                sb.append('}')
            }
        }
    }

    private fun isNumberToken(r: String): Boolean {
        if (r.isEmpty()) return false
        var i = 0
        if (r[i] == '-') i++
        if (i >= r.length) return false
        if (r[i] == '0') i++ else if (r[i] in '1'..'9') { while (i < r.length && r[i] in '0'..'9') i++ } else return false
        if (i < r.length && r[i] == '.') {
            i++
            if (i >= r.length || r[i] !in '0'..'9') return false
            while (i < r.length && r[i] in '0'..'9') i++
        }
        if (i < r.length && (r[i] == 'e' || r[i] == 'E')) {
            i++
            if (i < r.length && (r[i] == '+' || r[i] == '-')) i++
            if (i >= r.length || r[i] !in '0'..'9') return false
            while (i < r.length && r[i] in '0'..'9') i++
        }
        return i == r.length
    }

    private fun writeString(s: String, sb: StringBuilder) {
        sb.append('"')
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> if (c < ' ') {
                    sb.append("\\u")
                    val h = c.code
                    sb.append(HEX[(h shr 12) and 0xF]).append(HEX[(h shr 8) and 0xF])
                        .append(HEX[(h shr 4) and 0xF]).append(HEX[h and 0xF])
                } else sb.append(c)
            }
        }
        sb.append('"')
    }

    private class Parser(val s: String) {
        var pos = 0

        fun atEnd() = pos >= s.length

        fun skipWs() {
            while (pos < s.length && (s[pos] == ' ' || s[pos] == '\t' || s[pos] == '\n' || s[pos] == '\r')) pos++
        }

        fun value(depth: Int): BVal {
            if (depth > MAX_DEPTH) throw BJsonError("تداخل أعمق من الحد عند " + pos)
            skipWs()
            if (atEnd()) throw BJsonError("الملف خلص قبل ما القيمة تكتمل")
            return when (s[pos]) {
                '{' -> obj(depth)
                '[' -> arr(depth)
                '"' -> BVal.Str(string())
                't' -> literal("true", BVal.Bool(true))
                'f' -> literal("false", BVal.Bool(false))
                'n' -> literal("null", BVal.Null)
                else -> number()
            }
        }

        private fun literal(word: String, v: BVal): BVal {
            if (!s.startsWith(word, pos)) throw BJsonError("قيمة مش مفهومة عند " + pos)
            pos += word.length
            return v
        }

        private fun number(): BVal {
            val start = pos
            if (pos < s.length && s[pos] == '-') pos++
            if (pos >= s.length) throw BJsonError("رقم مقطوع عند " + start)
            if (s[pos] == '0') pos++
            else if (s[pos] in '1'..'9') { while (pos < s.length && s[pos] in '0'..'9') pos++ }
            else throw BJsonError("رمز مش متوقع عند " + pos)
            if (pos < s.length && s[pos] == '.') {
                pos++
                if (pos >= s.length || s[pos] !in '0'..'9') throw BJsonError("عشري مقطوع عند " + pos)
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            if (pos < s.length && (s[pos] == 'e' || s[pos] == 'E')) {
                pos++
                if (pos < s.length && (s[pos] == '+' || s[pos] == '-')) pos++
                if (pos >= s.length || s[pos] !in '0'..'9') throw BJsonError("أس مقطوع عند " + pos)
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            val raw = s.substring(start, pos)
            if (!isNumberToken(raw)) throw BJsonError("رقم مش صالح عند " + start)
            return BVal.Num(raw)
        }

        private fun string(): String {
            if (atEnd()) throw BJsonError("نص مقطوع")
            if (s[pos] != '"') throw BJsonError("متوقع نص عند " + pos)
            pos++
            val sb = StringBuilder()
            while (true) {
                if (atEnd()) throw BJsonError("نص مقطوع")
                val c = s[pos]
                when {
                    c == '"' -> { pos++; return sb.toString() }
                    c == '\\' -> {
                        pos++
                        if (atEnd()) throw BJsonError("هروب مقطوع")
                        when (val e = s[pos]) {
                            '"' -> { sb.append('"'); pos++ }
                            '\\' -> { sb.append('\\'); pos++ }
                            '/' -> { sb.append('/'); pos++ }
                            'b' -> { sb.append('\b'); pos++ }
                            'f' -> { sb.append('\u000C'); pos++ }
                            'n' -> { sb.append('\n'); pos++ }
                            'r' -> { sb.append('\r'); pos++ }
                            't' -> { sb.append('\t'); pos++ }
                            'u' -> {
                                if (pos + 4 >= s.length) throw BJsonError("\\u مقطوع")
                                val hex = s.substring(pos + 1, pos + 5)
                                val code = hex.toIntOrNull(16) ?: throw BJsonError("\\u مش hex: " + hex)
                                sb.append(code.toChar()); pos += 5
                            }
                            else -> throw BJsonError("هروب مش معروف: \\" + e)
                        }
                    }
                    c < ' ' -> throw BJsonError("حرف تحكم جوه نص عند " + pos)
                    else -> { sb.append(c); pos++ }
                }
            }
        }

        private fun arr(depth: Int): BVal {
            pos++
            val out = ArrayList<BVal>()
            skipWs()
            if (!atEnd() && s[pos] == ']') { pos++; return BVal.Arr(out) }
            while (true) {
                if (out.size >= MAX_ARRAY_ITEMS) throw BJsonError("مصفوفة أكبر من السقف: " + MAX_ARRAY_ITEMS)
                out.add(value(depth + 1))
                skipWs()
                if (atEnd()) throw BJsonError("مصفوفة مقطوعة")
                when (s[pos]) {
                    ',' -> { pos++; continue }
                    ']' -> { pos++; return BVal.Arr(out) }
                    else -> throw BJsonError("متوقع , أو ] عند " + pos)
                }
            }
        }

        private fun obj(depth: Int): BVal {
            pos++
            val out = LinkedHashMap<String, BVal>()
            skipWs()
            if (!atEnd() && s[pos] == '}') { pos++; return BVal.Obj(out) }
            while (true) {
                skipWs()
                val key = string()
                skipWs()
                if (atEnd() || s[pos] != ':') throw BJsonError("متوقع : بعد المفتاح عند " + pos)
                pos++
                if (out.containsKey(key)) throw BJsonError("مفتاح مكرر: " + key)
                out[key] = value(depth + 1)
                skipWs()
                if (atEnd()) throw BJsonError("كائن مقطوع")
                when (s[pos]) {
                    ',' -> { pos++; continue }
                    '}' -> { pos++; return BVal.Obj(out) }
                    else -> throw BJsonError("متوقع , أو } عند " + pos)
                }
            }
        }
    }
}

// ───────────── مساعدات بناء وقراءة ─────────────

fun bObj(vararg pairs: Pair<String, BVal>): BVal.Obj {
    val m = LinkedHashMap<String, BVal>(pairs.size * 2)
    for ((k, v) in pairs) {
        if (m.containsKey(k)) throw BJsonError("مفتاح مكرر: " + k)
        m[k] = v
    }
    return BVal.Obj(m)
}

fun bObjOf(pairs: List<Pair<String, BVal>>): BVal.Obj {
    val m = LinkedHashMap<String, BVal>(pairs.size * 2)
    for ((k, v) in pairs) {
        if (m.containsKey(k)) throw BJsonError("مفتاح مكرر: " + k)
        m[k] = v
    }
    return BVal.Obj(m)
}

fun bStr(s: String): BVal = BVal.Str(s)
fun bInt(v: Int): BVal = BVal.Num(v.toString())
fun bLong(v: Long): BVal = BVal.Num(v.toString())
fun bBool(v: Boolean): BVal = BVal.Bool(v)
fun bDouble(v: Double): BVal {
    require(!v.isNaN() && !v.isInfinite()) { "رقم غير منتهٍ" }
    return BVal.Num(v.toString())
}

fun BVal.Obj.field(key: String): BVal? = fields[key]
fun BVal.Obj.str(key: String): String? = fields[key]?.asStr()
fun BVal.Obj.long(key: String): Long? = fields[key]?.asLong()
fun BVal.Obj.int(key: String): Int? = fields[key]?.asInt()
fun BVal.Obj.double(key: String): Double? = fields[key]?.asDouble()
fun BVal.Obj.bool(key: String): Boolean? = fields[key]?.asBool()
fun BVal.Obj.obj(key: String): BVal.Obj? = fields[key]?.asObj()
fun BVal.Obj.arr(key: String): BVal.Arr? = fields[key]?.asArr()
fun BVal.Obj.has(key: String): Boolean = fields.containsKey(key)
