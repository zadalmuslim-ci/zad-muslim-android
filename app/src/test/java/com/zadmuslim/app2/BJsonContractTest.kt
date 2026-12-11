import com.zadmuslim.app2.BJson
import com.zadmuslim.app2.BJsonError

fun main() {
    val cases = listOf(
        "[" to "[",
        "{" to "{",
        "{\"a\"" to "{\"a\"",
        "{\"a\":1" to "{\"a\":1",
        "[1" to "[1",
        "string ends in backslash" to "\"a\\",
        "truncated \\u" to "\"\\u12\"",
        "non-hex \\u" to "\"\\uZZZZ\"",
        "bare minus" to "-",
        "exponent no digits" to "1e",
        "trailing minus" to "1-",
        "1e+" to "1e+",
        "deep nesting 5000" to "[".repeat(5000),
        "control char in string" to "\"a\u0001b\"",
        "ref: 5" to "5"
    )
    println("%-26s | %s".format("input", "exception"))
    for ((label, s) in cases) {
        val kind = try { BJson.parse(s); "VALUE" } catch (e: BJsonError) { "BJsonError" } catch (e: Throwable) { e.javaClass.simpleName }
        println("%-26s | %s".format(label, kind))
    }
}
