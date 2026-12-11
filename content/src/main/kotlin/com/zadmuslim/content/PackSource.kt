package com.zadmuslim.content

import zpk.ZpkReader

/**
 * A sealed pack as a content source. The reader is asked for at call time, not held: a pack that is opened, replaced or
 * closed later (the import path, and the tests that set BookPack.reader by hand) is seen as it is now, and a missing or
 * damaged entry is a null, never a throw.
 *
 * 2026-12-11 (F12): a null that stands for a real failure is recorded in [PackErrors] by name and exception type, so the
 * full check can say how many reads failed instead of the content quietly disappearing. `has` stays silent on a null
 * reader (a pack that is not open yet is normal), but a throwing reader is recorded from both calls.
 */
class PackSource(private val reader: () -> ZpkReader?, override val origin: Origin = Origin.APK) : ByteSource {
    override fun has(path: String): Boolean {
        val r = reader() ?: return false
        return try { r.has(path) } catch (e: Exception) { PackErrors.note(path, e); false }
    }

    override fun bytes(path: String): ByteArray? {
        val r = reader() ?: run { PackErrors.note(path, "no reader open"); return null }
        return try { r.readAll(path) } catch (e: Exception) { PackErrors.note(path, e); null }
    }
}

/** The corpus the user imported. Same reader, different origin, so a count can say where each file came from. */
class CorpusSource(reader: () -> ZpkReader?) : ByteSource {
    private val inner = PackSource(reader, Origin.CORPUS)
    override val origin: Origin get() = Origin.CORPUS
    override fun has(path: String): Boolean = inner.has(path)
    override fun bytes(path: String): ByteArray? = inner.bytes(path)
}
