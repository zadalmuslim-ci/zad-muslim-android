/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SecurityTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }
    @org.junit.Before fun dataReady() { rule.waitUntil(UiWait.CAP_MS) { Data.ready.value || Data.loadFailed.value }; assertTrue("content load failed: " + ErrLog.snapshot().takeLast(3), Data.ready.value) }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val ctx get() = rule.activity.applicationContext
    private fun clean() { SafeMode.reset(); DataStore.init(ctx, force = true) }

    @Test fun signatureMismatchEntersSafeModeAndRightCertDoesNot() {
        // the decision, on both kinds of build: the release build blocks a wrong certificate, the debug build logs it
        assertTrue(SignatureGuard.decide(false, SignatureGuard.EXPECTED_CERT_SHA256))
        assertFalse(SignatureGuard.decide(false, "ab".repeat(32)))
        // 2026-12-14: القاعدة المنفّذة (قرار الوكيل 2026-12-11 في `decide`): مفيش تجاوز وقت التشغيل،
        // والاستثناء الوحيد علم وقت البناء `ALLOW_DEBUG_CERT` وهو false دايمًا في `build.gradle.kts:460`.
        // البناء الـdebug مش بيفتح الباب لشهادة غلط؛ التست كان بيقيس سلوك قديم اتشال.
        assertFalse(SignatureGuard.decide(true, "ab".repeat(32)))
        // the wiring: a rejected signature puts the app in safe mode and safe mode blocks every write
        SafeMode.enter("توقيع التطبيق غير مطابق")
        try {
            assertTrue(SafeMode.on)
            assertTrue(DataStore.userLine()!!.startsWith("الوضع الآمن"))
            val before = File(ctx.filesDir, "enc/state").let { if (it.exists()) it.readBytes() else ByteArray(0) }
            assertEquals("الوضع الآمن: لا يمكن الحفظ الآن", Store.addBookmark(5))
            Store.setResume(3, 4); assertNull(Store.resume[3])
            assertArrayEquals(before, File(ctx.filesDir, "enc/state").let { if (it.exists()) it.readBytes() else ByteArray(0) })   // nothing written in safe mode
        } finally { clean() }
        // نفس القاعدة في التشغيل: شهادة موجودة وغالطة = رفض على أي بناء، والوضع الآمن بيتفعل.
        assertFalse(SignatureGuard.verify(ctx, "ab".repeat(32))); assertTrue(SafeMode.on)
        clean()
        assertTrue(SignatureGuard.verify(ctx, SignatureGuard.EXPECTED_CERT_SHA256)); assertFalse(SafeMode.on)
    }

    @Test fun anySecondSignerIsRefusedEvenWhenTheFirstIsTheRightCertificate() {
        // The signer array is exactly what PackageManager hands to actual(); the bytes stand in for DER because
        // certOf only hashes what it is given. A dual-signed APK puts the original certificate first, so this is
        // the shape a rotation or an injected second signature takes.
        val right = "ab".repeat(32).toByteArray()
        val extra = "cd".repeat(32).toByteArray()
        assertEquals(sha256Hex(right), SignatureGuard.certOf(listOf(right)))
        assertNull("two signers, the right one first", SignatureGuard.certOf(listOf(right, extra)))
        assertNull("three signers", SignatureGuard.certOf(listOf(right, extra, extra)))
        assertNull("no signers", SignatureGuard.certOf(emptyList()))
        assertNull("empty certificate", SignatureGuard.certOf(listOf(ByteArray(0))))
        assertNull("oversized certificate", SignatureGuard.certOf(listOf(ByteArray(8193))))
        assertTrue("the refusal is logged with the count", ErrLog.snapshot().any { it.contains("SIGNATURE") && it.contains("signers=2") })
        // and it reaches the decision: no certificate means no pass, on a release build
        assertFalse(SignatureGuard.decide(false, SignatureGuard.certOf(listOf(right, extra))))
        assertFalse(SafeMode.on)   // certOf alone has no side effects
    }

    @Test fun debuggerAndHookingAreDetectedAndLoggedWithoutCrash() {
        try {
            assertTrue(AntiTamper.check(ctx, AntiTamper.Probe(false, false))); assertFalse(SafeMode.on)
            assertFalse(AntiTamper.check(ctx, AntiTamper.Probe(false, true))); assertTrue(SafeMode.on); SafeMode.reset()
            val dbgOk = AntiTamper.check(ctx, AntiTamper.Probe(true, false))
            val debuggable = (ctx.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
            assertEquals(debuggable, dbgOk)      // a debuggable build ignores the debugger; a release build goes to safe mode
            assertTrue(ErrLog.snapshot().any { it.contains("SAFEMODE") })
        } finally { clean() }
    }

    @Test fun unknownFileInDataFolderIsIsolatedRemovedAndLogged() {
        val evil = File(DataStore.dir, "evil.js"); evil.writeText("DB.x=1;")
        val d2 = File(DataStore.dir, "evil_dir"); d2.mkdirs(); File(d2, "a").writeText("a")
        val r = DataStore.init(ctx)
        // مش بنثبت المجموعة بالكامل: مجلد البيانات ممكن يكون فيه ملفات تانية من تشغيلات سابقة (لقيت
        // fatawa_plain.pack.3.manifest بيتعزل هو كمان). المهم إن الاتنين اللى حطّيناهم اتعزلوا.
        assertEquals("المعزولين لازم يكونوا الاتنين بالظبط: " + r.isolated, setOf("evil.js", "evil_dir"), r.isolated.toSet())
        assertFalse(evil.exists()); assertFalse(d2.exists())
        assertTrue(ErrLog.snapshot().any { it.contains("ISOLATED") && it.contains("evil.js") && it.contains(sha256Hex("DB.x=1;".toByteArray())) })
        // «مفيش ملف بيتشال من غير قرار»: الملف الغريب لازم يكون موجود في quarantine/ بعد النقل، مش متلاشى.
        val q = File(DataStore.dir, "quarantine")
        assertTrue("quarantine dir exists", q.isDirectory)
        val qf = (q.listFiles() ?: emptyArray()).first { it.name.startsWith("evil.js.") }
        assertEquals("quarantined bytes are the original bytes, not a placeholder",
            sha256Hex("DB.x=1;".toByteArray()), sha256Hex(qf.readBytes()))
        val qd = (q.listFiles() ?: emptyArray()).first { it.name.startsWith("evil_dir.") }
        assertTrue("quarantined dir keeps its child", File(qd, "a").isFile)
        // «مفيش ملف بيتشال» — على الملفات اللى النسخة دى بتشحنها فعلاً. الباكات الأربعة بتتجهز في نسخة الشحن بس،
        // فلو غايبة لازم تكون غايبة كلها مع بعض (نصها = عيب حقيقى)، واللى موجود يتطابق.
        val packs = Integrity.CORPUS_PACKS.filter { File("src/main/assets", it).isFile }
        assertTrue("corpus packs ship as a whole set or not at all", packs.isEmpty() || packs.size == Integrity.CORPUS_PACKS.size)
        val checked = Integrity.FILES.filterKeys { File("src/main/assets", it).isFile }
        assertTrue("nothing to check: no pinned file found in assets", checked.isNotEmpty())
        for ((n, e) in checked) assertEquals(e.first, sha256Hex(File(DataStore.dir, n).readBytes()))   // nothing else lost
    }

    @Test fun schemaGuardRejectsBrokenJsonAndTamperedStructure() {
        val q = File("src/main/assets/quran.js").readText(); val r = File("src/main/assets/riyad.js").readText()
        assertTrue(SchemaGuard.validate("quran.js", q)); assertTrue(SchemaGuard.validate("riyad.js", r))
        assertFalse(SchemaGuard.validate("quran.js", q.take(q.length / 2))); assertFalse(SchemaGuard.validate("emergency_v3.json", "{{{ nope"))
        assertFalse(SchemaGuard.validate("riyad.js", r.replaceFirst("chapters", "chaptersX"))); assertFalse(SchemaGuard.validate("cities.js", "DB.cities=[];"))
        // a bad file read through DataStore is restored from the original and the right text is returned
        File(DataStore.dir, "cities.js").writeText("DB.cities=[];")
        val t = DataStore.read("cities.js"); assertEquals(sha256Hex(File("src/main/assets/cities.js").readBytes()), sha256Hex(t.toByteArray()))
        assertTrue(ErrLog.snapshot().any { it.contains("SCHEMA") && it.contains("cities.js") }); clean()
    }

    @Test fun forgedFingerprintCacheIsRejectedAndTheFileRepaired() {
        val d = DataStore.dir; DataStore.init(ctx)
        val f = File(d, "asma.js"); f.writeText("tampered")
        // attacker rewrites the cache so it matches the tampered file, without knowing the HMAC key
        val sums = File(d, "data.sums"); val lines = sums.readText().lines().toMutableList()
        for (i in 1 until lines.size) if (lines[i].startsWith("asma.js|")) lines[i] = "asma.js|${f.length()}|${f.lastModified()}|${Integrity.FILES["asma.js"]!!.first}"
        sums.writeText(lines.joinToString("\n"))
        val r = DataStore.init(ctx)
        assertTrue(r.restored.contains("asma.js")); assertEquals(Integrity.FILES["asma.js"]!!.first, sha256Hex(f.readBytes()))
        assertTrue(ErrLog.snapshot().any { it.contains("HMAC") })
        // the same attack with a forged HMAC line
        f.writeText("tampered again"); val l2 = sums.readText().lines().toMutableList(); l2[0] = "00".repeat(32); sums.writeText(l2.joinToString("\n"))
        assertTrue(DataStore.init(ctx).restored.contains("asma.js"))
        // same size, same time, different content: the light start can not see it, the background check does
        val g = File(d, "cities.js"); val t = g.lastModified(); val b = g.readBytes(); b[10] = (b[10] + 1).toByte(); g.writeBytes(b); g.setLastModified(t)
        val light = DataStore.init(ctx); val heavy = DataStore.init(ctx, force = true)
        println("SAME_SIZE_SAME_TIME light_detected=${light.restored.contains("cities.js")} heavy_detected=${heavy.restored.contains("cities.js")}")
        assertTrue(heavy.restored.contains("cities.js") || light.restored.contains("cities.js")); assertEquals(Integrity.FILES["cities.js"]!!.first, sha256Hex(g.readBytes()))
    }

    @Test fun userStateIsEncryptedOnDiskAndTamperingIsRejected() {
        Store.resume.clear(); Store.bookmarks.clear(); Store.addBookmark(18); Store.setResume(18, 10)
        println("SCREEN_COVERED store_persist_now func")
        Store.persistNow()   // persist() بيكتب على executor، فالقراءة الفورية كانت بتسبق الكتابة (race فى التست نفسه)
        val f = File(ctx.filesDir, "enc/state"); val raw = f.readBytes(); val text = String(raw, Charsets.ISO_8859_1)
        assertFalse(text.contains("lastread")); assertFalse(text.contains("18:10")); assertFalse(text.contains("bm="))
        Store.resume.clear(); Store.bookmarks.clear(); Store.init(ctx); assertEquals(listOf(18), Store.bookmarks.toList()); assertEquals(10, Store.resume[18])
        raw[raw.size - 3] = (raw[raw.size - 3] + 1).toByte(); f.writeBytes(raw)            // flip a byte in the ciphertext
        Store.init(ctx); assertTrue(Store.bookmarks.isEmpty()); assertTrue(ErrLog.snapshot().any { it.contains("CRYPTO") })
        f.writeBytes(ByteArray(5)); Store.init(ctx); assertTrue(Store.resume.isEmpty())    // too short to hold an IV: ignored, no crash
        f.delete(); Store.init(ctx)
        assertEquals("software", KeyHolder.keys.kind)    // the Android Keystore does not exist on the JVM; the keystore class is untested here
    }

    @Test fun codeFilesAppearingInStorageAreRemovedAndSourcesHaveNoDynamicCode() {
        File(ctx.filesDir, "payload.dex").writeText("x"); File(ctx.filesDir, "data/x.so").writeText("x")
        assertEquals(setOf("payload.dex", "x.so"), NoDynamicCode.purge(ctx).toSet())
        val banned = listOf("DexClassLoader", "PathClassLoader", "InMemoryDexClassLoader", "WebView", "System.load", "Runtime.getRuntime().exec", "ProcessBuilder", "addJavascriptInterface", "loadDex")
        val hits = File("src/main").walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "xml") && it.name != "Security.kt" }.flatMap { f -> val t = f.readText(); banned.filter { it in t }.map { "${f.name}:$it" } }.toList()
        assertEquals(emptyList<String>(), hits)
        // The app is offline and reads nothing outside its own storage, so the banned set must stay empty. It does
        // declare the alarm app's own three, and the set is exact: a new permission has to be argued for here.
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val declared = Regex("android:name=\"(android\\.permission\\.[A-Z_]+)\"").findAll(manifest).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("android.permission.POST_NOTIFICATIONS", "android.permission.SCHEDULE_EXACT_ALARM",
            "android.permission.RECEIVE_BOOT_COMPLETED"), declared)
        for (bad in listOf("INTERNET", "WRITE_EXTERNAL_STORAGE", "READ_EXTERNAL_STORAGE", "MANAGE_EXTERNAL_STORAGE",
            "RECORD_AUDIO", "CAMERA", "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION")) {
            assertFalse("banned permission $bad", declared.any { it.endsWith(bad) })
        }
    }

    @Test fun lightStartIsFastOnValidData() {
        DataStore.init(ctx); DataStore.init(ctx)
        val times = (1..10).map { val t = System.nanoTime(); val r = DataStore.init(ctx); check(r.hashed == 0 && r.restored.isEmpty()); (System.nanoTime() - t) / 1_000_000 }
        println("LIGHT_START_MS ${times} max=${times.max()}")
        assertTrue("light start ${times.max()}ms", times.max() <= 150)
    }
}
