/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File

/**
 * One rule for an input a test needs, and no silent skip anywhere:
 *  - the input must exist  => [need] / assertTrue: a missing input is a FAIL with the path in the message;
 *  - the input may legitimately be absent for now (the generator output or the corpus is still being built)
 *    => [gate]: the test is recorded by name in build/test-out/unmeasured.txt and prints an UNMEASURED line.
 *    The Gradle summary counts those tests as UNMEASURED, never as PASS.
 * A record stays in unmeasured.txt until someone deletes it. If the input exists again while the test is still
 * listed, [gate] FAILS: the file says "not measured" about something that can now be measured.
 */
object Unmeasured {
    private val file: File get() = TestPaths.out("unmeasured.txt")

    private fun listed(): List<String> =
        if (file.isFile) file.readLines().filter { it.isNotBlank() }.map { it.substringBefore('\t') } else emptyList()

    /** The input must exist. Missing => AssertionError naming it. */
    fun need(name: String, input: File): File {
        if (!input.isFile) throw AssertionError("$name: required input is missing: ${input.path}")
        return input
    }

    /** true => input exists, run the test. false => recorded as UNMEASURED, the caller returns without asserting. */
    fun gate(name: String, input: File, reason: String): Boolean {
        val isListed = name in listed()
        if (input.isFile) {
            if (isListed) throw AssertionError("$name is listed in ${file.path} as UNMEASURED but its input now exists " +
                "(${input.path}). Delete its line after this run measures it, then rerun.")
            return true
        }
        if (!isListed) file.appendText(name + "\t" + input.path + "\t" + reason + "\n")
        println("UNMEASURED $name input=${input.path} reason=$reason")
        return false
    }

    /** A test that is only run by hand (needs an explicit property). Recorded, never PASS. */
    fun manual(name: String, property: String): String? {
        val v = System.getProperty(property)
        if (v != null) return v
        val isListed = name in listed()
        if (!isListed) file.appendText(name + "\t-D" + property + "\tmanual run, property not given\n")
        println("UNMEASURED $name manual run, -D$property not given")
        return null
    }
}
