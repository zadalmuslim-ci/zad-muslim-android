package com.zadmuslim.content

import java.security.MessageDigest

/** One line of a content manifest: the sha256 the build pinned, and the path it belongs to. */
class Entry(val sha: String, val path: String)

/** The outcome of a count or a verify. Counts, never a verdict word: the caller decides what to show. */
class Report(
    val ok: Int,
    val total: Int,
    val missing: List<String>,
    val bad: List<String>,
    val inApk: Int,
    val inCorpus: Int
) {
    val complete: Boolean get() = total > 0 && ok == total && missing.isEmpty() && bad.isEmpty()
}

/** A manifest is "<sha256> <path>" per line, written by the build from the reference tree. Nothing here is typed by hand. */
object Manifest {
    fun parse(text: String): List<Entry> =
        text.lineSequence().filter { it.length > 66 }.map { Entry(it.substring(0, 64), it.substring(65)) }.toList()

    fun sha256(b: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
}
