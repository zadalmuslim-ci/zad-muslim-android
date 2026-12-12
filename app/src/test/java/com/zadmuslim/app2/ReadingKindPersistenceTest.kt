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
 * نوع النص في قسم القراءة بيتحفظ — كان بيرجع «المصحف» كل ما الشاشة تتفتح.
 *
 * **العيب المقيس (جرد شاشة الإعدادات 2026-12-12):** `ReadingSection` كان بيبدأ بـ`MUSHAF` ثابت في
 * `remember`، فالزرار بيغيّر النوع اللي بتعدّله في اللحظة بس، وبعد إغلاق الشاشة الاختيار بيضيع.
 * يعني عنصر تفاعل بيبان شغّال ومش بيحفظ.
 *
 * نفس عُرف [MushafViewPrefsTest]: المخزن المشفّر الحقيقي على Robolectric، والكتابة متزامنة
 * (`CryptoStore.writeNow`)، فالتأكيد بعد الكتابة مباشرة.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ReadingKindPersistenceTest {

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

    @Test fun theChosenTextKindComesBackAfterTheScreenCloses() {
        // القيمة الافتراضية من المصدر نفسه، مش رقم مكتوب.
        assertEquals(ReadingPrefs.TextKind.MUSHAF, ReadingPrefs.kind())
        for (k in ReadingPrefs.TextKind.values()) {
            ReadingPrefs.setKind(k)
            assertEquals("النوع مش راجع بعد الحفظ: " + k.key, k, ReadingPrefs.kind())
        }
    }

    @Test fun everyKindKeepsItsOwnSize() {
        // الحجم محفوظ لكل نوع على حدة — الضغط على نوع لازم يفتح مقاسه هو، مش مقاس المصحف.
        for (k in ReadingPrefs.TextKind.values()) ReadingPrefs.setIndex(k, 0)
        val last = ReadingPrefs.SCALE.size - 1
        ReadingPrefs.setIndex(ReadingPrefs.TextKind.TAFSIR, last)
        assertEquals("مقاس التفسير مش محفوظ", last, ReadingPrefs.index(ReadingPrefs.TextKind.TAFSIR))
        assertEquals("مقاس المصحف اتغيّر مع التفسير", 0, ReadingPrefs.index(ReadingPrefs.TextKind.MUSHAF))
    }

    @Test fun aTamperedValueFallsBackToTheDefaultInsteadOfCrashing() {
        // نفس عُرف المخزن: القيمة التالفة بترجع للافتراضي، والشاشة ما بتقعش.
        CryptoStore.writeNow("readsize_kind", "لا-يوجد-نوع".toByteArray())
        assertEquals(ReadingPrefs.TextKind.MUSHAF, ReadingPrefs.kind())
        assertTrue("الافتراضي لازم يكون نوع موجود", ReadingPrefs.TextKind.values().contains(ReadingPrefs.kind()))
    }
}
