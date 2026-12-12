/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * «الوضع بيفضل شغّال بعد ما التطبيق يتقفل» — كانت **مكتوبة في التعليق ومش مقيسة** (2026-12-12).
 *
 * التست الوحيد اللي كان موجود (`UiTest.bigclearExitsBackToSettings`) بيقيس العكس: إن **الخروج** بيقفله.
 * مفيش حاجة كانت بتقيس إن **التفعيل** بيفضل. الملف ده بيقيس الاتجاهين:
 *  ١. القيمة اتكتبت على القرص (`CryptoStore.read` بيقرا البلوب من `enc/`، مش من الذاكرة).
 *  ٢. إعادة تشغيل النشاط بتفتح الشاشة **لوحدها** من `MainActivity:367` بلا أي تنقّل، بالـ٣ أزرار.
 *
 * **كاناري مزدوج:** لو `BigClearPrefs.set` رجعت كتابة في الذاكرة بس، (١) تفشل. ولو الفتح التلقائي
 * اتشال من `MainActivity`، (٢) تفشل. التست مش بيعدّي وهو مش شايف حاجة.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 28, 30, 33, 34])
class BigClearRestartTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @org.junit.Before fun dataReady() {
        rule.waitUntil(10000) { Data.ready.value || Data.loadFailed.value }
        assertTrue("content load failed", Data.ready.value)
        CorpusImport.skipped = true
    }

    @Test fun bigclearSurvivesRestart() {
        try {
            BigClearPrefs.set(false)
            assertFalse("الوضع مفروض يبدأ مقفول", BigClearPrefs.isOn())

            BigClearPrefs.set(true)
            // كاناري (١): القيمة على القرص. `read` بيفتح `File(dir, diskName(name))` من `enc/`.
            assertEquals(
                "الوضع ما اتكتبش على القرص",
                "1",
                CryptoStore.read("big_clear")?.let { String(it, Charsets.UTF_8) },
            )

            // إعادة تشغيل النشاط: نفس مسار البدء في MainActivity:367.
            rule.activityRule.scenario.recreate()
            rule.waitForIdle()

            // كاناري (٢): الشاشة فتحت لوحدها، وبالـ٣ أزرار بس.
            rule.onNodeWithTag("bigclear_next").assertExists()
            rule.onNodeWithTag("bigclear_mushaf").assertExists()
            rule.onNodeWithTag("bigclear_azkar").assertExists()
            assertTrue("الوضع مش شغال بعد إعادة التشغيل", BigClearPrefs.isOn())
        } finally {
            BigClearPrefs.set(false)
        }
    }
}
