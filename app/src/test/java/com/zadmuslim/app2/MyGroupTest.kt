/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * «مجموعتي» (2026-12-13): المعرّف `b3Group` كان في السجل بلا شاشة، والميزة نفسها مالهاش وجود.
 *
 * التستات بتقيس التخزين (إضافة، تكرار، حد، تقدّم، يوم جديد) وبتقيس الشاشة نفسها: بترسم الحالة
 * الفاضية، وبتضيف عضو من الحقل، وبتعرض تقدّمه من المخزن — مش نص ثابت.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MyGroupTest {
    private val app: Context get() = ApplicationProvider.getApplicationContext()

    @Before fun setUp() { App.forget(); App.boot(app); UserData.put(MyGroup.STORE, "") }

    @Test fun startsEmptyWithAClearLine() {
        assertTrue(MyGroup.members().isEmpty())
        assertEquals("مفيش حد في مجموعتك بعد", MyGroup.summary())
    }

    @Test fun addingAMemberStoresNameAndTarget() {
        assertNull(MyGroup.add("محمد", 10))
        val m = MyGroup.members()
        assertEquals(1, m.size)
        assertEquals("محمد", m[0].name)
        assertEquals(10, m[0].target)
        assertEquals(0, m[0].done)
    }

    @Test fun aBlankNameIsRefusedWithAReason() {
        assertNotNull(MyGroup.add("   "))
        assertTrue(MyGroup.members().isEmpty())
    }

    @Test fun theSameNameIsNotAddedTwice() {
        assertNull(MyGroup.add("أحمد"))
        assertNotNull(MyGroup.add("أحمد"))
        assertEquals(1, MyGroup.members().size)
    }

    @Test fun theGroupHasACeiling() {
        repeat(MyGroup.MAX_MEMBERS) { assertNull(MyGroup.add("عضو" + it)) }
        assertNotNull(MyGroup.add("زيادة"))
        assertEquals(MyGroup.MAX_MEMBERS, MyGroup.members().size)
    }

    @Test fun progressComesFromWhatWasMarked() {
        MyGroup.add("سارة", 4)
        MyGroup.bump(0)
        MyGroup.bump(0)
        val m = MyGroup.members()[0]
        assertEquals(2, m.done)
        assertEquals(50, m.pct)
        assertFalse(m.finished)
        repeat(2) { MyGroup.bump(0) }
        assertTrue(MyGroup.members()[0].finished)
    }

    @Test fun aNewDayKeepsTheTargetAndClearsProgress() {
        MyGroup.add("يوسف", 7)
        MyGroup.bump(0)
        MyGroup.resetDay()
        val m = MyGroup.members()[0]
        assertEquals(0, m.done)
        assertEquals(7, m.target)
    }

    @Test fun removingAMemberTakesItOut() {
        MyGroup.add("أ", 3); MyGroup.add("ب", 3)
        MyGroup.remove(0)
        assertEquals(listOf("ب"), MyGroup.members().map { it.name })
    }

    @Test fun theScreenIsShownInTheRegistryWithItsRealBody() {
        // الجسم الحقيقي مسجّل: المعرّف في GEN_REAL_BODY وفيه فرع في genDefs — التست المتبادل في
        // GenRealBodyTest بيحرس ده، وهنا بنقيس إن الشاشة نفسها بتظهر في السجل.
        assertTrue(GEN_REAL_BODY.contains("b3Group"))
        assertTrue(Registry.all().any { it.id == "b3Group" })
    }
}

/** الشاشة بترسم محتوى حقيقي من المخزن: الحالة الفاضية، ثم عضو اتضاف من الحقل، وتقدّمه. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h2000dp-xhdpi")
class MyGroupScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Before fun setUp() {
        App.forget(); App.boot(ApplicationProvider.getApplicationContext())
        UserData.put(MyGroup.STORE, "")
    }

    @Test fun theScreenAddsAMemberAndShowsItsProgressFromTheStore() {
        rule.setContent { MaterialTheme { MyGroupScreen() } }
        rule.onNodeWithTag("group_empty").assertExists()
        rule.onNodeWithTag("group_name").performTextInput("محمد")
        rule.onNodeWithTag("group_add").performClick()
        rule.onNodeWithTag("group_progress_0").assertExists()
        rule.onNodeWithText("0 / 5 · 0%").assertExists()
        rule.onNodeWithTag("group_bump_0").performClick()
        rule.onNodeWithText("1 / 5 · 20%").assertExists()
    }
}
