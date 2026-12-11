package com.zadmuslim.content

/** Where a path was served from. Two places only: the files shipped inside the APK, and the corpus the user imports. */
enum class Origin { APK, CORPUS }

/**
 * One place bytes can come from. An implementation answers "no" instead of throwing: a missing asset, a truncated
 * pack or a corrupt entry is a null, never an exception that reaches a screen.
 */
interface ByteSource {
    val origin: Origin
    fun has(path: String): Boolean
    fun bytes(path: String): ByteArray?
}
