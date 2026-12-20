/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** A missing pack must fail as a measured test failure, never as a class-init error. */
class CorpusPathTest {
    @Test fun missingPackFailsWithTheUnmeasuredMessage() {
        val missing = File("/nonexistent-dir/zad_corpus.pack")
        var message: String? = null
        try { corpusPackOrFail(null, missing.path) } catch (e: IllegalStateException) { message = e.message }
        assertNotNull("corpusPackOrFail did not throw for a missing pack", message)
        assertTrue("message must say the test is unmeasured: $message", message!!.contains("غير مقيَّم"))
        assertTrue("message must name the path: $message", message!!.contains(missing.path))
    }

    @Test fun anExistingPackIsReturnedAsIs() {
        val real = File.createTempFile("zad_corpus", ".pack")
        real.deleteOnExit()
        real.writeText("ZPK1")
        assertEquals(real.canonicalFile, corpusPackOrFail(null, real.path).canonicalFile)
    }

    @Test fun anOverrideWins() {
        val real = File.createTempFile("zad_corpus_override", ".pack")
        real.deleteOnExit()
        real.writeText("ZPK1")
        assertEquals(real.canonicalFile, corpusPackOrFail(real.path, "/nonexistent-dir/shipped.pack").canonicalFile)
    }
}
