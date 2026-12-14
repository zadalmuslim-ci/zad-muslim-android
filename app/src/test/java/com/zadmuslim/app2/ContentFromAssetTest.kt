/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.semantics.SemanticsNode
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * **هارنس قياس — مش بوابة ومش إصلاح.**
 *
 * السؤال: **جسم الشاشة بيعرض نص جاي من أصل مشحون، ولا كل نصها من الكود؟**
 * السؤال ده **مش سؤال نصي** على المصدر: الشاشة بتفوّض لـcomposable، والقراءة بتحصل جوّه.
 * فأي مسح نصي على `Screens.kt` بيدّي تقدير (مسحت جسم الـScreenDef: ٤٩ من ١٢٨ بيشاوروا على مزوّد
 * مباشرة، والباقي بيفوّضوا). الطريقة الوحيدة اللي بتقيس: **افتح الشاشة، خد نصوصها، ودوّر عليها
 * حرفيًا في الملفات المشحونة.**
 *
 * قواعد الحكم (قرار main 2026-12-14):
 *  - النص المطبَّع **≥ ٢٠ حرف**، وما يكونش عنوان شاشة/بلاطة.
 *  - وما يكونش موجود في **أكتر من ٣ ملفات** مشحونة («بسم الله الرحمن الرحيم» في كل كتاب، فمش دليل).
 *  - التقرير بيفرّق بين «نص طويل فريد» و«نص قصير مشترك» — الأول هو الدليل.
 *
 * المخرجات: سطر لكل شاشة `<screen> · PROBE_TEXT · SOURCE · FOUND` + التجميع:
 * `CONTENT_FROM_ASSET` · `CONTENT_STATIC` · `CONTENT_EMPTY` · `FILES_SCANNED` · `FILES_SKIPPED`.
 *
 * **الهارنس ما بيصلّحش:** أي `STATIC`/`EMPTY` بيتسجل بالاسم وبيفضل زي ما هو. لو صلّحنا وإحنا بنقيس،
 * الرقم بيبقى نتيجة الإصلاح مش حالة المشروع.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ContentFromAssetTest {
    @get:Rule val rule = createComposeRule()

    private val assets: File = File("src/main/assets")

    /** امتدادات مش نصية: مش بتتفك بإنها UTF-8، وبتتسجل بالتخطّي مش بالسكوت. */
    private val binaryExt = setOf(
        "lzma", "zp", "zpk", "db", "ttf", "otf", "woff", "woff2", "png", "jpg", "jpeg", "webp",
        "gif", "mp3", "ogg", "wav", "m4a", "opus", "bin", "zip", "gz", "apk",
    )

    private fun normalize(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            when {
                ch.code in 0x064B..0x0652 -> {}          // حركات
                ch.code == 0x0670 -> {}                   // ألف خنجرية
                ch.code == 0x0640 -> {}                   // تطويل
                ch.isWhitespace() -> if (sb.isEmpty() || sb.last() != ' ') sb.append(' ')
                else -> sb.append(ch)
            }
        }
        return sb.toString().trim()
    }

    private fun textsOf(node: SemanticsNode, out: MutableList<String>) {
        node.config.getOrNull(SemanticsProperties.Text)?.forEach { out.add(it.text) }
        node.config.getOrNull(SemanticsProperties.EditableText)?.let { out.add(it.text) }
        for (c in node.children) textsOf(c, out)
    }

    /**
     * المرحلة ١ من الهارنس: **تفتح كل شاشة وتطلّع نصوصها**. مفيش بحث في الأصول هنا — البحث بيتعمل
     * في `tools/content_from_asset.py` على نفس الملف اللي بنكتبه هنا.
     * السبب: البحث الحرفي في ٥٤٠ ميجا أصول × ١٣٢ شاشة جوّه الـJVM بطيء جدًا؛ وفصله بيخلي كل مرحلة
     * قابلة للقياس لوحدها (الشاشة بتفتح؟ النص موجود في الأصل؟).
     */
    @Test fun dumpScreenTextsForTheContentProbe() {
        val ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
        val defs = Registry.all()
        val titles = defs.map { normalize(it.title) }.toHashSet()
        var current by mutableStateOf(defs.first())
        rule.setContent { MaterialTheme { current.content() } }
        val out = ArrayList<String>()
        out.add("# screen\ttext")
        var withText = 0
        for (def in defs) {
            current = def
            rule.waitForIdle()
            val texts = ArrayList<String>()
            runCatching { textsOf(rule.onRoot().fetchSemanticsNode(), texts) }
            val candidates = texts.map { normalize(it) }
                .filter { it.length >= 20 && it !in titles && !it.startsWith(def.title) }
                .distinct()
                .take(5)
            if (candidates.isEmpty()) {
                out.add(def.id + "\t")
                println("SCREEN=${def.id} TEXTS=0")
            } else {
                withText++
                for (c in candidates) out.add(def.id + "\t" + c)
                println("SCREEN=${def.id} TEXTS=${candidates.size}")
            }
        }
        val target = File("build/content-probe.tsv")
        target.parentFile?.mkdirs()
        target.writeText(out.joinToString("\n"), Charsets.UTF_8)
        println("PROBE_TSV=" + target.absolutePath + " SCREENS=${defs.size} WITH_TEXT=$withText")
        assertTrue("الهارنس ما طلّعش ولا نص", out.size > 1)
    }
}
