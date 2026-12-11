package com.zadmuslim.app2

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class SafeModeHarnessTest {
    private lateinit var f: File

    @Before fun up() {
        f = File.createTempFile("safemode", ".txt"); f.delete()
        SafeMode.attach(f); SafeMode.forgetForTest()
    }
    @After fun down() { SafeMode.reset(); if (f.isFile) f.delete() }

    @Test fun theStateIsOnDiskWhileTheCauseIsThere() {
        SafeMode.enter("توقيع التطبيق غير مطابق")
        assertTrue(f.isFile)
        assertTrue(f.readText().contains("توقيع التطبيق غير مطابق"))
    }

    @Test fun aRestartKeepsItUntilTheChecksSayOtherwise() {
        SafeMode.enter("hook"); SafeMode.forgetForTest(); SafeMode.restore()
        assertTrue(SafeMode.on); assertTrue(SafeMode.reasons.contains("hook"))
    }

    @Test fun aCleanBootClearsItAndDeletesTheFile() {
        SafeMode.enter("hook"); SafeMode.forgetForTest(); SafeMode.restore()
        assertFalse(SafeMode.sync()); assertFalse(SafeMode.on); assertFalse(f.isFile)
    }

    @Test fun aBootThatStillFailsKeepsIt() {
        SafeMode.enter("hook"); SafeMode.forgetForTest(); SafeMode.restore()
        SafeMode.enter("hook")
        assertTrue(SafeMode.sync()); assertTrue(SafeMode.on); assertTrue(f.isFile)
    }

    @Test fun theUserLineNamesTheReason() {
        SafeMode.enter("توقيع التطبيق غير مطابق")
        assertTrue(SafeMode.line().contains("توقيع التطبيق غير مطابق"))
    }
}
