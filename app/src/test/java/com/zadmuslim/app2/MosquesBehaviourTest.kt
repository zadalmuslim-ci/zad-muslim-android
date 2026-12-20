/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * سلوك «مساجد قريبة» (بند mosques — شاشة كانت بلا صف A4 وبلا أيقونة وبلا تغطية).
 *
 * **اللي بيتقاس هنا حاجتين مختلفتين:**
 * 1. `mosquesBlocker` — الحالة اللي بتعرض سببًا مكتوبًا بدل قايمة فاضية. الدالة نقيّة، فبتتقاس بلا بيانات.
 * 2. الشاشة نفسها — إنها بتربط السبب ده فعلاً بالتاج `mosques_empty`، مش بتعرض قايمة فاضية وتسكت.
 *
 * **اللي مش مقيس:** ترتيب المساجد الفعلي بالمسافة — محتاج فهرس مساجد + إحداثيات، ومكانه
 * `MosqueIndexTest` لو اتعمل. الشاشة هنا بتتقاس على مسار «مفيش مسجد محفوظ» اللي بيحصل في تطبيق نضيف.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
class MosquesBehaviourTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Before fun setUp() {
        val app = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(app)
        KeyHolder.init(app); CryptoStore.init(app); SafeMode.reset()
    }

    @Test fun aScreenWithoutASavedMasjidSaysWhyInsteadOfAnEmptyList() {
        assertTrue(
            "بلا مسجد محفوظ لازم يبقى فيه سبب مكتوب",
            mosquesBlocker(hasMasjid = false, hasCoords = false)?.contains("مسجد") == true,
        )
        assertTrue(
            "مسجد بلا إحداثيات لازم يبقى له سبب مختلف (مش نفس رسالة «مفيش مسجد»)",
            mosquesBlocker(hasMasjid = true, hasCoords = false)?.contains("إحداثيات") == true,
        )
        assertNull(
            "مسجد محفوظ بإحداثيات ⇒ مفيش سبب، والقايمة هي اللي بتظهر",
            mosquesBlocker(hasMasjid = true, hasCoords = true),
        )
    }

    @Test fun theScreenWiresTheReasonToTheEmptyTagNotToAnEmptyList() {
        rule.setContent { MaterialTheme { MosquesScreen() } }
        rule.waitForIdle()
        rule.onNodeWithTag("mosques_title").assertIsDisplayed()
        // تطبيق نضيف = مفيش مسجد محفوظ ⇒ الشاشة بتعرض السبب، مش قايمة فاضية
        rule.onNodeWithTag("mosques_empty").assertIsDisplayed()
    }
}
