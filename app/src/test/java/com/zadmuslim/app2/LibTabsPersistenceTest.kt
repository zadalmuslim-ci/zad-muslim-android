/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * اختيار تبويب المكتبة: بيتحفظ، وبيرجع، وما بيطلعش برّه التلاتة مهما كان المخزَّن بايظ.
 *
 * الميزة كانت بلا تست (٠ موضع لـ`LibTabs` في `app/src/test` قبل الملف ده)، والقصّ نفسه موجود في
 * [LibTabs.read] و[LibTabs.write] — فالتست هنا بيقيس السلوك المنشور مش دالة مساعدة جديدة.
 *
 * الحالات المقيسة: مخزن فاضي · قيمة صحيحة · قيمة أكبر من آخر تبويب · قيمة سالبة · نص مش رقم ·
 * والقيمة اللي بتتكتب فعلًا على القرص.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 28, 30, 33, 34])
class LibTabsPersistenceTest {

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

    /** يحط قيمة خام في المخزن بنفس المفتاح اللي الشاشة بتستعمله. */
    private fun seed(raw: String) {
        assertTrue("الكتابة الخام لازم تنجح: «" + raw + "»", CryptoStore.write(LibTabs.KEY, raw.toByteArray()))
    }

    private fun storedRaw(): String? = CryptoStore.read(LibTabs.KEY)?.let { String(it) }

    @Test fun anEmptyStoreReadsTheFirstTab() {
        assertEquals(0, LibTabs.read())
    }

    @Test fun aStoredChoiceComesBackAsItWas() {
        seed("2")
        assertEquals(2, LibTabs.read())
    }

    @Test fun aStoredNumberAboveTheLastTabIsClampedToTheLastTab() {
        seed("7")
        assertEquals(LibTabs.COUNT - 1, LibTabs.read())
        assertEquals(2, LibTabs.read())
    }

    @Test fun aNegativeStoredNumberReadsAsTheFirstTab() {
        seed("-1")
        assertEquals(0, LibTabs.read())
    }

    @Test fun textThatIsNotANumberReadsAsTheFirstTab() {
        seed("abc")
        assertEquals(0, LibTabs.read())
        seed("3.5")
        assertEquals(0, LibTabs.read())
    }

    @Test fun whatGetsWrittenIsAlreadyInsideTheThreeTabs() {
        LibTabs.write(7)
        // الكتابة على خيط منفصل (V47) — بنستنى القيمة توصل القرص، وبنسقّف الانتظار.
        var raw: String? = null
        val deadline = System.currentTimeMillis() + 4000
        while (System.currentTimeMillis() < deadline) {
            raw = storedRaw()
            if (raw == "2") break
            Thread.sleep(20)
        }
        assertEquals("اللي بيتكتب لازم يكون مقصوص", "2", raw)
        assertEquals(2, LibTabs.read())

        LibTabs.write(-1)
        var second: String? = null
        val deadline2 = System.currentTimeMillis() + 4000
        while (System.currentTimeMillis() < deadline2) {
            second = storedRaw()
            if (second == "0") break
            Thread.sleep(20)
        }
        assertEquals("السالب بيتكتب صفر", "0", second)
        assertEquals(0, LibTabs.read())
    }
}
