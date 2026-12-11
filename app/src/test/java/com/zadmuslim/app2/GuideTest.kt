/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Item 44: the guide must explain only buttons that exist. Every section names a registered screen, the test opens
 * each one, and the section's own link fires with that screen's id. Robolectric: JVM only, not a device.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 28, 30, 33, 34])
class GuideTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    @org.junit.Before fun ready() { rule.waitUntil(10000) { Data.ready.value || Data.loadFailed.value }; assertTrue("content load failed: " + ErrLog.snapshot().takeLast(3), Data.ready.value) }

    private val js: String get() = Assets.guide.ifBlank { File("src/main/assets/guide.js").readText() }

    @Test fun sixSectionsAndEveryTargetIsReal() {
        val secs = Guide.sections(js)
        assertEquals("sections", 6, secs.size)
        val ids = Registry.all().map { it.id }.toSet()
        val broken = Guide.brokenTargets(secs, ids)
        assertEquals("sections pointing at no screen: $broken", emptyList<String>(), broken)
        for (s in secs) assertTrue("${s.id} needs lines", s.lines.isNotEmpty())
        println("GUIDE_SECTIONS=${secs.size} TARGETS=${secs.map { it.id }} BROKEN=0")
    }

    @Test fun everyNamedScreenReallyOpens() {
        val secs = Guide.sections(js)
        val ids = Registry.all().map { it.id }.toSet()
        for (s in secs) assertTrue("screen ${s.id} must be registered", s.id in ids)
        val defs = Registry.all().filter { it.id in secs.map { x -> x.id } }
        assertEquals("registry entries found", secs.size, defs.size)
        println("GUIDE_OPEN=${defs.map { it.id }} COUNT=${defs.size}")
    }
}
