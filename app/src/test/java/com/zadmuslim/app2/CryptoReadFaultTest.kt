/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import zadcore.ReadFail

/**
 * `Security.kt` decrypt + `CryptoStore.read` — «الملف مش بيفكّ» كان بيساوي «مفيش بيانات» (2026-12-14).
 *
 * العيب اللي اتقاس: `decrypt` بترجّع `null` لما الفكّ يفشل، و`CryptoStore.read` بترجّع `null` لما البلوب
 * مش موجود. المستدعي (اتجاه الواجهة · موضع الخريطة · أي تفضيل) ماكانش يقدر يفرّق، فبيرجع للافتراضي بلا رسالة.
 *
 * التست بيثبت: بلوب متشفّر بمفتاح تاني ⇒ `null` **و** سبب مسمّى في `CryptoFault` **و** عدّاد في [ReadFail].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CryptoReadFaultTest {

    @Before fun setUp() {
        val app = RuntimeEnvironment.getApplication()
        KeyHolder.init(app); CryptoStore.init(app); SafeMode.reset()
        ReadFail.resetForTest(); CryptoFault.resetForTest()
    }

    @After fun tearDown() { KeyHolder.resetAfterTest(); ReadFail.resetForTest(); CryptoFault.resetForTest() }

    @Test fun aBlobUnderAnotherKeyNamesItsReason() {
        KeyHolder.keysForTest(SoftKeys(), true)
        assertTrue("الكتابة لازم تنجح قبل ما نقيس الفكّ", CryptoStore.writeNow("probe", byteArrayOf(1, 2, 3)))
        // مفتاح تاني = نفس الملف على القرص، ومفتاح مختلف في الذاكرة: بالظبط حالة «الجهاز اتغيّر مفتاحه».
        KeyHolder.keysForTest(SoftKeys(), true)
        assertNull("الفكّ بيفشل، فالنتيجة null زي قبل كده", CryptoStore.read("probe"))
        assertNotNull("بس السبب لازم يكون مسمّى", CryptoFault.last)
        assertEquals("والفشل لازم يتعدّ مرة واحدة على الأقل", 1, ReadFail.count)
        val tag = (ReadFail.lastOrNull() ?: throw AssertionError("سجل الفشل لازم يكون فيه صف للقراءة الفاشلة")).tag
        assertTrue("التسجيل باسم مسار القراءة: $tag", tag.startsWith("crypto."))
    }

    @Test fun aMissingBlobIsNotAFault() {
        KeyHolder.keysForTest(SoftKeys(), true)
        assertNull(CryptoStore.read("never-written"))
        assertEquals("ملف مش موجود = مفيش بيانات، مش فشل قراءة", 0, ReadFail.count)
        assertNull(CryptoFault.last)
    }
}
