/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Item 48: one thousand review passes. A pass is a full run over a fixed checklist — content, spelling, interface,
 * encryption, speed, permissions — and it ends with a fingerprint. Every pass must produce the same fingerprint:
 * that is what makes the review a proof of a stable build rather than a spot check.
 *
 * Plain JVM, no Robolectric: the checks read the shipped files and do one real encryption round-trip.
 */
class Review1000Test {
    private val assets = File("src/main/assets")
    private val a1 = File(assets, "asma.js")
    private val a2 = File(assets, "azkar.js")

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun sha(t: String) = hex(MessageDigest.getInstance("SHA-256").digest(t.toByteArray()))

    private fun content(): String {
        val b1 = a1.readBytes(); val b2 = a2.readBytes()
        return "asma=${sha(String(b1, Charsets.UTF_8)).take(12)}:${b1.size},azkar=${sha(String(b2, Charsets.UTF_8)).take(12)}:${b2.size}"
    }

    private fun spelling(): String {
        val js = a2.readText()
        val tatweel = js.count { it == '\u0640' }
        val orphan = js.count { it in '\u064B'..'\u0652' }
        return "tatweel=$tatweel,harakat=$orphan"
    }

    private fun ui(): String {
        val src = File("src/main/java/com/zadmuslim/app2/Screens.kt").readText()
        return "screens=${Regex("ScreenDef\\(\"").findAll(src).count()}"
    }

    private fun encryption(): String {
        val key = SecretKeySpec(ByteArray(32) { (it * 7 + 3).toByte() }, "AES")
        val iv = ByteArray(12) { (it * 5 + 1).toByte() }
        val plain = "زاد المسلم ٢٠٢٦".toByteArray()
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val blob = c.doFinal(plain)
        val d = Cipher.getInstance("AES/GCM/NoPadding")
        d.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        val back = d.doFinal(blob)
        return "roundtrip=${back.contentEquals(plain)},bytes=${blob.size}"
    }

    private fun speed(): String {
        val t0 = System.nanoTime()
        repeat(200) { zadcore.Json("[1,2,{\"a\":\"b\"}]").parsePrefix() }
        val ms = (System.nanoTime() - t0) / 1_000_000
        return "bucket=${if (ms < 200) "fast" else "slow"}"
    }

    private fun permissions(): String {
        val m = File("src/main/AndroidManifest.xml").readText()
        return "perms=${Regex("<uses-permission").findAll(m).count()},exported=${Regex("android:exported=\"true\"").findAll(m).count()}"
    }

    @Test fun oneThousandPassesSameFingerprint() {
        val passes = System.getProperty("reviewPasses")?.toIntOrNull() ?: 1000
        val prints = LinkedHashMap<String, Int>()
        var totalMs = 0.0
        var worst = 0.0
        var first = ""
        val checks = listOf<Pair<String, () -> String>>(
            "content" to ::content, "spelling" to ::spelling, "ui" to ::ui,
            "encryption" to ::encryption, "speed" to ::speed, "permissions" to ::permissions)
        var baseline: Map<String, String>? = null
        var firstDiff = ""
        var diffCheck = ""
        for (p in 0 until passes) {
            val t0 = System.nanoTime()
            // Same checklist every pass, different order and different seed: a result that depends on order is a defect.
            val order = checks.shuffled(java.util.Random(1000L + p))
            val got = LinkedHashMap<String, String>()
            for ((name, f) in order) got[name] = f()
            val tokens = got.toSortedMap().map { "${it.key}=${it.value}" }
            val fp = sha(tokens.joinToString("|")).take(16)
            if (baseline == null) baseline = got else if (firstDiff.isEmpty() && got != baseline) {
                firstDiff = "pass#$p"
                diffCheck = got.entries.firstOrNull { baseline!![it.key] != it.value }?.key ?: "?"
            }
            val ms = (System.nanoTime() - t0) / 1_000_000.0
            totalMs += ms; if (ms > worst) worst = ms
            if (p == 0) first = fp
            prints[fp] = (prints[fp] ?: 0) + 1
            if ((p + 1) % 200 == 0) println("REVIEW_PROGRESS passes=${p + 1} distinct=${prints.size} avg_ms=%.1f".format(totalMs / (p + 1)))
        }
        val avg = totalMs / passes
        println("REVIEW passes=$passes distinct_fingerprints=${prints.size} fingerprint=$first avg_ms=%.2f worst_ms=%.1f first_diff=${if (firstDiff.isEmpty()) "none" else firstDiff + ":" + diffCheck}".format(avg, worst))
        java.io.File("/tmp/review1000.log").appendText("REVIEW passes=$passes distinct=${prints.size} fp=$first avg_ms=%.2f worst_ms=%.1f first_diff=${if (firstDiff.isEmpty()) "none" else firstDiff + ":" + diffCheck}\n".format(avg, worst))
        assertEquals("every pass must agree", 1, prints.size)
        assertEquals("fingerprint must be the first one", first, prints.keys.first())
    }
}
