package com.zadmuslim.content

import org.junit.Assert.*
import org.junit.Test

/** The content door, proved without Android: order, replacement, counting and verification. */
class ContentTest {
    private class Mem(override val origin: Origin, private val m: Map<String, ByteArray>) : ByteSource {
        override fun has(path: String): Boolean = m.containsKey(path)
        override fun bytes(path: String): ByteArray? = m[path]
    }

    private fun fresh() { Content.clear() }

    @Test fun firstRegisteredSourceWins() {
        fresh()
        Content.register(Mem(Origin.APK, mapOf("a" to "apk".toByteArray())))
        Content.register(Mem(Origin.CORPUS, mapOf("a" to "corpus".toByteArray(), "b" to "b".toByteArray())))
        assertEquals("apk", Content.text("a"))
        assertEquals("b", Content.text("b"))
        assertEquals(Origin.APK, Content.where("a"))
        assertEquals(Origin.CORPUS, Content.where("b"))
    }

    @Test fun missingPathIsNullNotThrow() {
        fresh()
        Content.register(Mem(Origin.APK, emptyMap()))
        assertNull(Content.bytes("nope"))
        assertNull(Content.text("nope"))
        assertNull(Content.where("nope"))
        assertFalse(Content.has("nope"))
    }

    @Test fun aSecondCorpusReplacesTheFirst() {
        fresh()
        Content.register(Mem(Origin.CORPUS, mapOf("old" to "1".toByteArray())))
        Content.register(Mem(Origin.CORPUS, mapOf("new" to "2".toByteArray())))
        assertEquals(1, Content.size)
        assertNull(Content.text("old"))
        assertEquals("2", Content.text("new"))
        assertEquals(Origin.CORPUS, Content.where("new"))
    }

    @Test fun theSameInstanceIsNotRegisteredTwice() {
        fresh()
        val s = Mem(Origin.APK, mapOf("a" to "1".toByteArray()))
        Content.register(s); Content.register(s)
        assertEquals(1, Content.size)
    }

    @Test fun countSplitsApkFromCorpus() {
        fresh()
        Content.register(Mem(Origin.APK, mapOf("a" to "a".toByteArray())))
        Content.register(Mem(Origin.CORPUS, mapOf("b" to "b".toByteArray())))
        val r = Content.count(listOf(Entry("x", "a"), Entry("x", "b"), Entry("x", "c")))
        assertEquals(2, r.ok); assertEquals(3, r.total); assertEquals(1, r.inApk); assertEquals(1, r.inCorpus)
        assertEquals(listOf("c"), r.missing)
        assertFalse(r.complete)
    }

    @Test fun verifyCatchesAWrongShaAndAPinnedPath() {
        fresh()
        val good = "hello".toByteArray()
        val sha = Manifest.sha256(good)
        Content.register(Mem(Origin.APK, mapOf("ok" to good, "bad" to "other".toByteArray())))
        val r = Content.verify(listOf(Entry(sha, "ok"), Entry(sha, "bad"), Entry(sha, "gone")))
        assertEquals(1, r.ok)
        assertEquals(listOf("bad"), r.bad)
        assertEquals(listOf("gone"), r.missing)
    }

    @Test fun manifestParsesTheBuildFormat() {
        val sha = "a".repeat(64)
        val list = Manifest.parse("$sha data/x.js\n# comment\n${"b".repeat(64)} data/y.js\n")
        assertEquals(2, list.size)
        assertEquals(sha, list[0].sha)
        assertEquals("data/x.js", list[0].path)
        assertEquals("data/y.js", list[1].path)
    }

    @Test fun clearRemovesEverySource() {
        fresh()
        Content.register(Mem(Origin.APK, mapOf("a" to "1".toByteArray())))
        assertFalse(Content.isEmpty)
        Content.clear()
        assertTrue(Content.isEmpty)
        assertNull(Content.text("a"))
    }
}
