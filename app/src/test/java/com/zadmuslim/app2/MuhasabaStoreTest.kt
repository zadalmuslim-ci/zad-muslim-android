/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import com.zadmuslim.app2.muhasaba.MuhasabaBank
import com.zadmuslim.app2.muhasaba.MuhasabaCodec
import com.zadmuslim.app2.muhasaba.MuhasabaLog
import com.zadmuslim.app2.muhasaba.MuhasabaStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * محاسبة النفس على القرص: الحفظ بيتكتب فعلًا، والقراءة اللي بعده بترجّع نفس السجل.
 *
 * ده اللي بيجاوب سؤال «بيفضل بعد ما التطبيق يتقفل؟»: السجل بيتكتب في الخزنة المشفّرة
 * ([CryptoStore] — AES-256-GCM بمفتاح الكيستور) تحت الاسم `muhasaba`، والقراءة بتفكّه من الملف
 * مش من الذاكرة. الاختبار بيقيس المسار كامل: `MuhasabaStore.save` ⇒ ملف على القرص ⇒ `MuhasabaStore.load`.
 *
 * وفيه حاجتين مقصودين: النص التالف **ما بيمسحش** سجلًا سليمًا، والدمج اتحاد مش استبدال.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class MuhasabaStoreTest {

    private lateinit var app: Context

    @Before fun up() {
        app = RuntimeEnvironment.getApplication()
        KeyHolder.init(app); CryptoStore.init(app); SafeMode.reset()
        CryptoStore.stale.clear()
        CryptoStore.dir.listFiles()?.forEach { it.deleteRecursively() }
    }

    @After fun down() {
        CryptoStore.dir.listFiles()?.forEach { it.deleteRecursively() }
        CryptoStore.stale.clear()
    }

    /** السجل بيفضل: نكتب، وبعدين نقرا من القرص (المسار اللي بيحصل بعد إعادة فتح التطبيق). */
    @Test fun aSavedLogIsReadBackFromDisk() {
        val day = MuhasabaStore.today()
        val plan = MuhasabaBank.plan(day)
        val log = MuhasabaLog().put(day, plan[0].id, 3).put(day, plan[1].id, 1).put(day - 1, plan[0].id, 2)
        assertTrue("الحفظ لازم ينجح", MuhasabaStore.save(app, log))
        assertTrue("ملف السجل لازم يبقى على القرص", java.io.File(CryptoStore.dir, MuhasabaStore.ENC).isFile)

        val back = MuhasabaStore.load(app)
        assertEquals("أيام مسجّلة", 2, back.recordedDays)
        assertEquals(3, back.value(day, plan[0].id))
        assertEquals(1, back.value(day, plan[1].id))
        assertEquals(log.score(day), back.score(day))
        // النص المخزّن هو نفسه اللي المرمّز بيطلّعه — مفيش فقد حقل في الدورة.
        assertEquals(MuhasabaCodec.encode(log), MuhasabaCodec.encode(back))
    }

    /** نص تالف في الخزنة ما بيمسحش حاجة: القراءة بترجّع سجل فاضي، والملف القديم بيتحفظ في `stale`. */
    @Test fun garbageOnDiskNeverErasesWhatIsThere() {
        val day = MuhasabaStore.today()
        assertTrue(MuhasabaStore.save(app, MuhasabaLog().put(day, "sidq", 3)))
        val f = java.io.File(CryptoStore.dir, MuhasabaStore.ENC)
        val good = f.readBytes()
        f.writeBytes(byteArrayOf(1, 2, 3, 4, 5))                 // بلوب مش بتاعنا
        val after = MuhasabaStore.load(app)
        assertEquals("القراءة التالفة ما بترميش استثناء", 0, after.recordedDays)
        assertFalse("الملف القديم لازم يتحفظ مش يتمسح", CryptoStore.stale.isEmpty())
        f.writeBytes(good)                                        // رجعنا البلوب السليم
        assertEquals(3, MuhasabaStore.load(app).value(day, "sidq"))
    }

    /** الدمج اتحاد: يوم في السجل المخزّن مش بيتشال لما نستورد نسخة أقل منه. */
    @Test fun importMergesAndNeverDropsADay() {
        val day = MuhasabaStore.today()
        assertTrue(MuhasabaStore.save(app, MuhasabaLog().put(day, "wird", 3).put(day - 1, "sidq", 2)))
        val stored = MuhasabaStore.load(app)
        val incoming = MuhasabaLog().put(day, "wird", 1).put(day - 2, "nazar", 3)
        val merged = stored.mergedWith(incoming)
        assertEquals(3, merged.value(day, "wird"))     // الأعلى بيفوز
        assertEquals(2, merged.value(day - 1, "sidq")) // اليوم القديم فاضل
        assertEquals(3, merged.recordedDays)
    }
}
