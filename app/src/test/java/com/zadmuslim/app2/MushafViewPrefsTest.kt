/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import zadcore.MushafTone

/**
 * اختيارات عرض صفحة المصحف (تباين + هامش): بتتحفظ، وبترجع، وما بتطلعش برّه المدى مهما كان المخزَّن بايظ.
 *
 * نفس عُرف [LibTabsPersistenceTest]: المخزن المشفّر الحقيقي على Robolectric، والكتابة على خيط منفصل (V47) —
 * فبنستنى القيمة توصل المخزن بسقف زمني، مش بننام رقم ثابت.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class MushafViewPrefsTest {

    private lateinit var app: Context
    private val dir get() = CryptoStore.dir

    @Before fun up() {
        app = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(app)
        KeyHolder.init(app); CryptoStore.init(app); SafeMode.reset()
        KeyHolder.resetAfterTest()
        HifzStore.forget()
        CryptoStore.stale.clear(); dir.listFiles()?.forEach { it.deleteRecursively() }
    }

    @After fun down() { dir.listFiles()?.forEach { it.deleteRecursively() }; CryptoStore.stale.clear() }

    /** بنستنى القيمة الخام توصل المخزن — الكتابة مش متزامنة، والسقف ٤ ثواني. */
    private fun awaitRaw(key: String, want: String) {
        val deadline = System.currentTimeMillis() + 4000
        var got: String? = null
        while (System.currentTimeMillis() < deadline) {
            got = CryptoStore.read(key)?.let { String(it) }
            if (got == want) return
            Thread.sleep(20)
        }
        assertEquals("القيمة ما وصلتش المخزن: " + key, want, got)
    }

    @Test fun toneAndMarginComeBackAsTheyWereWritten() {
        assertEquals("الافتراضي: الأصل وبلا هامش", 0, MushafViewPrefs.tone()) // design: behavior
        assertEquals(0f, MushafViewPrefs.margin(), 0f) // design: behavior
        MushafViewPrefs.setTone(2)
        MushafViewPrefs.setMargin(0.06f)
        awaitRaw(MushafViewPrefs.KEY_TONE, "2")
        awaitRaw(MushafViewPrefs.KEY_MARGIN, "0.06")
        assertEquals(2, MushafViewPrefs.tone()) // design: behavior
        assertEquals(0.06f, MushafViewPrefs.margin(), 0f) // design: behavior
    }

    @Test fun aBrokenStoredLevelFallsBackToTheOriginal() {
        CryptoStore.writeAsync(MushafViewPrefs.KEY_TONE, "٩٩".toByteArray())
        awaitRaw(MushafViewPrefs.KEY_TONE, "٩٩")
        assertEquals("قيمة بايظة ⇒ الأصل", 0, MushafViewPrefs.tone()) // design: behavior
    }

    @Test fun aLevelAboveTheLastIsClamped() {
        MushafViewPrefs.setTone(42)
        awaitRaw(MushafViewPrefs.KEY_TONE, (MushafTone.LEVELS - 1).toString())
        assertEquals(MushafTone.LEVELS - 1, MushafViewPrefs.tone())
    }

    @Test fun aMarginOutsideTheStepsSnapsToTheNearestStep() {
        MushafViewPrefs.setMargin(0.055f)
        awaitRaw(MushafViewPrefs.KEY_MARGIN, "0.06")
        assertEquals(0.06f, MushafViewPrefs.margin(), 0f) // design: behavior
    }
}
