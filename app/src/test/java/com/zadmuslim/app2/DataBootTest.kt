/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * المُملّي بقى على مستوى **العملية**، مش الشاشة.
 *
 * قبل الإصلاح: `Data` كان بيتملّى من `MainActivity.onCreate` بس، ومفيش `Application` subclass في الشجرة.
 * فالعملية كانت بتفتح بمحتوى فاضي لحد ما الشاشة تفتح، و`ScreenProbeDataTest` كان بيعمّر الحقول بالإيد.
 * **التست ده بيفشل على الشجرة القديمة** (مفيش `ZadApp`، و`Data.quran` فاضي) — وده إثبات العطل، مش وصفه.
 *
 * **مفيش `MainActivity` هنا عن قصد:** الـ`Application` هو اللي بيبدأ التحميل، والشاشة بتستهلك.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class DataBootTest {

    private fun awaitContent(timeoutMs: Long = 120_000) {
        val t0 = System.currentTimeMillis()
        while (!Data.ready.value && !Data.loadFailed.value && System.currentTimeMillis() - t0 < timeoutMs) Thread.sleep(50)
    }

    @Test fun theApplicationLoadsTheContentWithoutTheActivity() {
        // إنشاء الـApplication بيشغّل onCreate ⇒ ContentLoader.start. مفيش Activity في التست خالص.
        val app = RuntimeEnvironment.getApplication()
        // الاسم بالنص، مش `is ZadApp`: كده الملف بيكومپايل على الشجرة القديمة كمان ويبقى أحمر هناك.
        assertEquals("manifest has no android:name=\".ZadApp\" - the process has no content initialiser",
            "com.zadmuslim.app2.ZadApp", app.javaClass.name)
        awaitContent()
        assertFalse("content load failed with no screen open (see ErrLog: LOAD)", Data.loadFailed.value)
        assertTrue("content never became ready", Data.ready.value)
        assertEquals("surahs loaded without MainActivity", 114, Data.quran.size)
        assertEquals("ayahs loaded without MainActivity", 6236, Data.quran.sumOf { it.verses.size })
        assertTrue("pages loaded without MainActivity", Data.pages.isNotEmpty())
        assertNotNull("hijri table loaded without MainActivity", Data.hijOrNull())
    }

    @Test fun theActivityCallDoesNotStartASecondLoad() {
        val app = RuntimeEnvironment.getApplication()
        awaitContent()
        assertTrue("content never became ready", Data.ready.value)
        // نداء تاني على نفس المدخل اللي الشاشة بتستدعيه: لازم يرجع على طول، وما يرجّعش `ready` لـfalse.
        app.onCreate()
        assertTrue("a second start reset the ready flag - rotation would reload the whole content",
            Data.ready.value)
        assertEquals(114, Data.quran.size)
    }
}
