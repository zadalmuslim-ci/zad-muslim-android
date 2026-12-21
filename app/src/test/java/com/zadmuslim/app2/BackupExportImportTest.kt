/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import zadcore.Hifz
import zadcore.Khatma

/**
 * النسخة الاحتياطية من طرف المستخدم: تصدير ← مسح كل حاجة ← استيراد = نفس الحالة،
 * والملف التالف/الغريب/الفاضي ما بيغيّرش حاجة، والاستيراد على جهاز فيه بيانات **بيضيف** مش بيستبدل.
 *
 * الاختيار الفعلي للملف (ACTION_CREATE_DOCUMENT) حوار النظام، مش هنا؛ اللي بيتقاس هو كل اللي الملف بيحمله.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupExportImportTest {

    private lateinit var app: Context

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication()
        App.forget()
        App.boot(app)
        KeyHolder.init(app)
        SafeMode.reset()
        KeyHolder.resetAfterTest()
        HifzStore.forget()
    }

    private fun card(id: String, lastDay: Int, reps: Int = 2) =
        Hifz.Item(id, Hifz.Kind.SURAH, "سورة $id", id, due = 20000, added = 19900, reps = reps, lastDay = lastDay)

    private fun setReading(bookmarks: List<Int>, last: Int, resume: Map<Int, Int>) {
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            Store.bookmarks.clear(); Store.bookmarks.addAll(bookmarks)
            Store.lastRead = last
            Store.resume.clear(); Store.resume.putAll(resume)
        }
        Store.persistNow()
    }

    private fun wipeEverything() {
        setReading(emptyList(), 0, emptyMap())
        HifzStore.saveDeck(emptyList())
        HifzStore.savePlan(null)
        Themes22.Chosen.select(Themes22.SPEC[0].name)
        DisplayModes.write(DisplayModes.Mode.Scroll)
        Notes.write("r3", "screen", "")
        Reader.setBookmark("r9", false)
    }

    @Test
    fun exportWipeImportGivesTheSameStateBack() {
        val theme = Themes22.SPEC[1].name
        val mode = DisplayModes.ALL.last().id
        setReading(listOf(7, 3, 112), 5, mapOf(4 to 9, 30 to 1))
        Themes22.Chosen.select(theme)
        DisplayModes.write(DisplayModes.byId(mode))
        HifzStore.saveDeck(listOf(card("s1", 19999), card("s2", 20000)))
        HifzStore.savePlan(Khatma.Plan(20100, 120, 20))
        Notes.write("r3", "screen", "ملاحظة على الصفحة")
        // 2026-12-21: قسم readers كان بيتصدّر فاضي في كل تست، فـ`BackupIo.applyReader`
        // (موضع كتابة حقيقي) مكانش بيتنفّذ في أي رن — تغطية على الورق. المفتاح ده بيمشّي المسار كامل.
        assertTrue("كتابة إشارة القارئ", Reader.setBookmark("r9", true))

        val body = BackupIo.exportBody()
        assertTrue("الملف بيبدأ بعلامته", body.startsWith("ZADMUSLIM-BACKUP " + Backup.VERSION + "\n"))
        for (k in Backup.FORBIDDEN) assertFalse("ممنوع يظهر: $k", body.contains("\"" + k + "\""))

        wipeEverything()
        assertEquals(emptyList<Int>(), Store.bookmarks.toList())
        assertEquals(0, Store.lastRead)
        assertTrue(HifzStore.loadDeck().isEmpty())
        assertEquals("", Notes.read("r3", "screen"))

        val msg = BackupIo.importBody(body)
        assertTrue("رسالة نجاح، جت: $msg", msg.startsWith("تم الاستيراد"))
        assertTrue("لازم تقول إن القفل بالبصمة ما اتنقلش", msg.contains("البصمة"))
        assertEquals(listOf(7, 3, 112), Store.bookmarks.toList())
        assertEquals(5, Store.lastRead)
        assertEquals(mapOf(4 to 9, 30 to 1), Store.resume.toMap())
        assertEquals(theme, Themes22.Chosen.name)
        assertEquals(mode, DisplayModes.read().id)
        assertEquals(listOf("s1", "s2"), HifzStore.loadDeck().map { it.id })
        assertEquals(120, HifzStore.loadPlan()!!.nextPage)
        assertEquals("ملاحظة على الصفحة", Notes.read("r3", "screen"))
        // الاستعادة بتمرّ من `applyReader` على نفس مفتاح المخزن — الدليل من المخزن مش من كاش الشاشة.
        assertEquals("إشارة القارئ رجعت", "1", CryptoStore.read("rb_r9")?.let { String(it) })
        println("SCREEN_COVERED backup_apply_reader func")
    }

    @Test
    fun importOnADeviceWithDataAddsInsteadOfReplacing() {
        setReading(listOf(1, 2), 3, mapOf(1 to 4))
        HifzStore.saveDeck(listOf(card("mine", 19990)))
        val body = BackupIo.exportBody()

        // الجهاز التاني: بيانات مختلفة
        setReading(listOf(2, 9), 20, mapOf(1 to 2, 5 to 6))
        HifzStore.saveDeck(listOf(card("other", 19995)))

        val msg = BackupIo.importBody(body)
        assertTrue(msg.startsWith("تم الاستيراد"))
        assertEquals("الاتحاد مش الاستبدال", listOf(2, 9, 1), Store.bookmarks.toList())
        assertEquals("موضع أبعد بيفضل", mapOf(1 to 4, 5 to 6), Store.resume.toMap())
        assertEquals("آخر قراءة على الجهاز ده ما اتغيّرتش", 20, Store.lastRead)
        assertEquals(setOf("other", "mine"), HifzStore.loadDeck().map { it.id }.toSet())
    }

    @Test
    fun tamperedOrForeignOrEmptyFileChangesNothing() {
        setReading(listOf(9), 2, mapOf(1 to 1))
        val good = BackupIo.exportBody()

        val cases = listOf(
            good.replace("\"lastRead\":2", "\"lastRead\":3"),
            "{\"hello\":1}",
            "not a backup at all",
            "",
            good.substring(0, good.length / 2),
        )
        for (bad in cases) {
            assertFalse("التست لازم يغيّر الملف", bad == good)
            val msg = BackupIo.importBody(bad)
            assertFalse("لازم يترفض، جت: $msg", msg.startsWith("تم الاستيراد"))
            assertEquals("إشارات زي ما هي", listOf(9), Store.bookmarks.toList())
            assertEquals("آخر قراءة زي ما هي", 2, Store.lastRead)
            assertEquals(mapOf(1 to 1), Store.resume.toMap())
        }
    }

    @Test
    fun passwordProtectedFileNeedsThePassword() {
        setReading(listOf(4), 1, emptyMap())
        val body = BackupIo.exportBody("كلمة-سر-٢٠٢٦".toCharArray())
        assertTrue(body.contains("\"mode\":\"password\""))

        val without = BackupIo.importBody(body)
        assertTrue("لازم يطلب كلمة السر: $without", without.contains("محمي بكلمة سر"))

        wipeEverything()
        val wrong = BackupIo.importBody(body, app, "غلط".toCharArray())
        assertTrue("كلمة سر غلط: $wrong", wrong.contains("غلط"))
        assertEquals(emptyList<Int>(), Store.bookmarks.toList())

        val ok = BackupIo.importBody(body, app, "كلمة-سر-٢٠٢٦".toCharArray())
        assertTrue(ok.startsWith("تم الاستيراد"))
        assertEquals(listOf(4), Store.bookmarks.toList())
    }

    @Test
    fun everySectionOfTheFileIsPresent() {
        val body = BackupIo.exportBody()
        val payload = body.trimEnd('\n').split('\n')[1]
        for (section in BackupSchema.SECTIONS) {
            assertTrue("القسم «$section» لازم يكون في الملف", payload.contains("\"" + section + "\":"))
        }
    }
}
