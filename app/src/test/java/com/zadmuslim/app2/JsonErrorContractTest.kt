import zadcore.Json
import zadcore.JsonError

fun run(label: String, s: String, prefix: Boolean) {
    val kind = try {
        if (prefix) Json(s).parsePrefix() else Json(s).parse()
        "VALUE"
    } catch (e: JsonError) {
        "JsonError"
    } catch (e: Throwable) {
        e.javaClass.simpleName
    }
    println("%-24s | %-11s | %s".format(label, if (prefix) "parsePrefix" else "parse", kind))
}

fun main() {
    println("%-24s | %-11s | %s".format("input", "fn", "exception"))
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
        "ref: ]" to "]",
        "ref: [1,]" to "[1,]",
        "ref: {\"a\":1,}" to "{\"a\":1,}",
        "ref: 5" to "5"
    )
    for ((label, s) in cases) {
        run(label, s, false)
        run(label, s, true)
    }
}
