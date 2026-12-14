package com.zadmuslim.app2

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * المحور ٣ — عدّاد الإقلاعات: الدخول والخروج والتلف.
 * الأرقام هنا كلها من الملفات اللى التست بيكتبها، مش من ثوابت الكود.
 */
class BootCounterTest {
    private lateinit var dir: File
    private lateinit var state: File

    @Before fun setUp() {
        dir = Files.createTempDirectory("bootcnt").toFile()
        state = File(dir, "safemode.txt")
        BootCounter.attach(dir)
        SafeMode.forgetForTest()
        SafeMode.attach(state)
    }

    @After fun tearDown() {
        SafeMode.forgetForTest()
        BootCounter.forgetForTest()
        dir.deleteRecursively()
    }

    /** إقلاع وصل للـonCreate ومِتش الشاشة الرئيسية. */
    private fun incomplete() { BootCounter.attach(dir); BootCounter.begin() }

    /** إقلاع وصل للـonCreate ورسم الشاشة الرئيسية. */
    private fun complete() { BootCounter.attach(dir); BootCounter.begin(); BootCounter.done() }

    private fun raw(n: String) { File(dir, BootCounter.NAME).writeText(n) }

    @Test fun twoIncompleteBootsEnterSafeMode() {
        incomplete()
        assertFalse("إقلاع واحد مش كفاية", SafeMode.on)
        assertEquals("العدّاد بعد إقلاع واحد", 1, BootCounter.read()) // design: behavior

        incomplete()
        assertTrue("إقلاعين ورا بعض من غير شاشة رئيسية ⇒ وضع آمن", SafeMode.on)
        assertTrue("السبب لازم يبان للمستخدم", SafeMode.line().contains("BOOT_LOOP"))
    }

    @Test fun successfulBootClearsCounter() {
        incomplete()
        incomplete()
        // المستخدم وصل للشاشة الرئيسية فى الوضع الآمن
        BootCounter.done()
        assertEquals("العدّاد بيتصفّر", 0, BootCounter.read()) // design: behavior

        // الإقلاع اللى بعده كامل
        complete()
        assertEquals(0, BootCounter.read()) // design: behavior
        // 2026-12-14: الوضع الآمن ما بيتشالش بإقلاع كامل. الخروج ليه طريقين، والاتنين مش في `BootCounter`:
        // زرار «حاول التشغيل الكامل» (`BootCounter.retry` ⇒ `SafeMode.reset`) أو `SafeMode.sync()` لما
        // السبب ما يتلقطش تانى (`MainActivity.kt:144`). التست ده بيدوّر `BootCounter` وحده، فالحالة بتفضل زي ما هى.
        assertTrue("الوضع الآمن بيفضل لحد ما المستخدم يدوس الزرار", SafeMode.on)
    }

    @Test fun counterStaysBumpedWhenBootDiesBeforeHome() {
        incomplete()
        // مفيش done() — كأن العملية ماتت
        assertEquals("الزيادة بتفضل لو الإقلاع ما وصلش", 1, BootCounter.read()) // design: behavior
        // 2026-12-14: الإقلاع التانى بيدخّل الوضع الآمن **وبيصفّر العدّاد** (`put(0)` بعد
        // `SafeMode.enter` في `BootCounter.begin`) — مفيش عدّ وإحنا فى الوضع الآمن أصلًا.
        // اللي بيتأكد هنا: الزيادة بتفضل على القرص لحد لحظة الدخول، والدخول بيحصل عند ٢.
        incomplete()
        assertTrue("الإقلاع التانى بيدخّل الوضع الآمن", SafeMode.on)
        assertEquals("العدّاد بيتصفّر عند دخول الوضع الآمن", 0, BootCounter.read()) // design: behavior
    }

    @Test fun corruptCounterCountsAsZero() {
        raw("مش رقم")
        File(dir, BootCounter.BAK).writeText("")
        assertEquals("التالف = صفر", 0, BootCounter.read()) // design: behavior
        assertFalse("عدّاد تالف ما يقفلش التطبيق", BootCounter.begin())
        assertFalse(SafeMode.on)
        assertEquals("الإقلاع ده اتحسب واحد بس", 1, BootCounter.read()) // design: behavior
    }

    @Test fun corruptPrimaryFallsBackToBackup() {
        raw("تالف")
        File(dir, BootCounter.BAK).writeText("2")
        assertEquals("الاحتياطى بيتقرا", 2, BootCounter.read()) // design: behavior
        assertTrue("والعدّاد ٢ بيدخّل وضع آمن", BootCounter.begin())
        assertTrue(SafeMode.on)
    }

    @Test fun noSecondEntryWhenSafeModeAlreadyOn() {
        SafeMode.enter("BOOT_LOOP 2")
        raw("2")
        assertFalse("مفيش دخول تانى", BootCounter.begin())
        assertEquals("ومفيش عدّ جديد", 0, BootCounter.read()) // design: behavior
        assertEquals("والسبب ما اتكررش", 1, SafeMode.reasons.size) // design: behavior
    }

    @Test fun retryButtonThenSuccessfulBootLeavesSafeMode() {
        raw("2")
        BootCounter.begin()
        assertTrue(SafeMode.on)

        BootCounter.retry()
        assertFalse("الزرار بيطلع من الوضع الآمن", SafeMode.on)
        assertEquals(0, BootCounter.read()) // design: behavior
        assertTrue("والسبب اتشال من الحالة المحفوظة", SafeMode.reasons.isEmpty())

        complete()
        assertEquals(0, BootCounter.read()) // design: behavior
        assertFalse(SafeMode.on)
        assertTrue("مفيش سبب قديم رجع", SafeMode.reasons.isEmpty())
    }
}
