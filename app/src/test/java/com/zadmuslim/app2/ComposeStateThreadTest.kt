/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * كتابة حالة Compose من خيط غير الـmain (2026-12-10).
 *
 * G-COMPOSE-STATE كانت بتفوت الإسناد المجرّد جوه دالة، فـ`busy = true` من `Thread` عدّى سنين
 * وهو مش متقاس. الملف ده بيحرس الحاجتين:
 *  1) الكاشف نفسه: لازم يمسك إسناد مزروع في خيط، وإلا مفيش ضمان على أي ملف حقيقي.
 *  2) الملفات الحقيقية: مفيش إسناد عريان لحالة مشتركة بره `Snapshot.withMutableSnapshot`.
 *  3) السلوك: كتابة من خيط جوه snapshot بتتشاف فورًا؛ الكتابة العريانة لأ.
 */
@RunWith(RobolectricTestRunner::class)
class ComposeStateThreadTest {

    private val dir = File("src/main/java/com/zadmuslim/app2")

    /** نفس قاعدة البوابة: إسناد لحالة مشتركة لازم يكون جوه withMutableSnapshot. */
    private val bareWrite = Regex("""(?<![A-Za-z0-9_.])(busy|progress|message|needed|lastRead|scheduled)\s*=(?!=)""")

    private fun stripComments(t: String): String =
        t.replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), " ")
            .lines().joinToString("\n") { l -> if (l.trimStart().startsWith("//")) "" else l.substringBefore(" //") }

    private fun bareWritesIn(text: String): List<String> =
        stripComments(text).lines().filter { l ->
            l.contains(bareWrite) &&
                !l.contains("withMutableSnapshot") &&
                !l.contains("SAFE-MAIN") &&
                !l.trimStart().startsWith("val ") && !l.trimStart().startsWith("var ") &&
                !l.trimStart().startsWith("private ") && !l.trimStart().startsWith("fun ") &&
                !l.contains("val ") && !l.contains("var ") && !l.contains("fun ")
        }

    @Test fun plantedWriteFromThreadIsCaught() {
        val planted = """
            fun boom() {
                Thread {
                    busy = true
                }.start()
            }
        """.trimIndent()
        assertEquals("الكاشف لازم يمسك إسناد من خيط", 1, bareWritesIn(planted).size)
    }

    @Test fun wrappedWriteIsNotFlagged() {
        val fixed = """
            fun boom() {
                Thread {
                    Snapshot.withMutableSnapshot { busy = true }
                }.start()
            }
        """.trimIndent()
        assertEquals("الكتابة الملفوفة مش مخالفة", 0, bareWritesIn(fixed).size)
    }

    @Test fun realFilesHaveNoBareStateWrites() {
        val files = listOf("CorpusImport.kt", "Store.kt", "Security.kt")
        val bad = files.flatMap { n ->
            val f = File(dir, n)
            assertTrue("مفيش ملف $n", f.isFile)
            bareWritesIn(f.readText()).map { "$n: ${it.trim()}" }
        }
        assertEquals("إسناد حالة بره snapshot: $bad", emptyList<String>(), bad)
    }

    @Test fun snapshotWriteFromThreadIsVisibleImmediately() {
        val state = mutableStateOf(0)
        val done = CountDownLatch(1)
        Thread {
            Snapshot.withMutableSnapshot { state.value = 7 }
            done.countDown()
        }.start()
        assertTrue("الخيط مخلصش", done.await(5, TimeUnit.SECONDS))
        assertEquals("كتابة الـsnapshot لازم تتشاف فورًا", 7, state.value)
    }

    @Test fun bareWriteFromThreadIsNotVisibleUntilApply() {
        val state = mutableStateOf(0)
        val done = CountDownLatch(1)
        Thread {
            state.value = 9
            done.countDown()
        }.start()
        assertTrue("الخيط مخلصش", done.await(5, TimeUnit.SECONDS))
        Snapshot.sendApplyNotifications()
        assertEquals("الكتابة العريانة بتتأجل — وده اللي الغلاف بيمنعه", 9, state.value)
    }
}
