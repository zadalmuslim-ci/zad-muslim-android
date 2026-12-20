/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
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
import java.io.File

/**
 * 2026-12-11 (red team، عيب عالي): قسم `readers` في ملف النسخة الاحتياطية كان بيوصل كاسم ملف خام إلى
 * `CryptoStore.write(name)` → `AtomicIo.write(File(dir, name))`. مفتاح `../zad_corpus.pack` بيستبدل
 * الكوربس المستورد، و`../data` بيمسح مجلد البيانات كله (AtomicIo.write بيمسح أي target مجلد).
 *
 * التست بيقيس الحالتين: الاسم المرفوض على مستوى المخزن، والمسار الكامل من ملف نسخة احتياطية حقيقي.
 * قبل الإصلاح: `theStoreRefusesAnyNameThatCanLeaveItsOwnFolder` بيفشل (الكتابة بتنجح)،
 * و`anImportedBackupCannotWriteOrDeleteOutsideTheStore` بيفشل (الكوربس بيتغيّر ومجلد البيانات بيتشال).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 28, 30, 33, 34])
class StateNameGuardTest {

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

    @Test fun theStoreRefusesAnyNameThatCanLeaveItsOwnFolder() {
        for (bad in listOf("../zad_corpus.pack", "../data", "a/b", "a\\b", ".seq", "..", "")) {
            assertFalse("لازم يترفض: «" + bad + "»", CryptoStore.write(bad, "x".toByteArray()))
        }
        assertTrue("اسم عادي لازم يعدي", CryptoStore.write("state", "x".toByteArray()))
        // أسماء عائلة الملاحظات فيها نقطتان `:` — لازم تفضل مقبولة.
        assertTrue("مفتاح ملاحظة شرعي", CryptoStore.write("note:صحيح البخاري:12", "x".toByteArray()))
        assertFalse("اسم مرفوض ما بيكتبش ملف", File(dir, "../escaped").exists())
    }

    @Test fun anImportedBackupCannotWriteOrDeleteOutsideTheStore() {
        val files = app.filesDir
        val corpus = File(files, "zad_corpus.pack")
        val data = File(files, "data").apply { mkdirs() }
        val marker = File(data, "keep.js").apply { writeText("KEEP") }
        corpus.writeBytes("CORPUS-339MB".toByteArray())

        val evil = BackupState(
            readers = mapOf("../zad_corpus.pack" to "x", "../data" to "y"),
            notes = mapOf("note:../data:1" to "z"),
        )
        val text = Backup.export(evil, "2026-12-11T00:00:00Z", "test")
        val msg = BackupIo.importBody(text, app)

        assertEquals("الكوربس المستورد ما اتغيّرش", "CORPUS-339MB", String(corpus.readBytes()))
        assertTrue("مجلد البيانات لسه مجلد", data.isDirectory)
        assertEquals("KEEP", marker.readText())
        assertTrue("المستخدم لازم ياخد رسالة", msg.isNotEmpty())
    }
}
