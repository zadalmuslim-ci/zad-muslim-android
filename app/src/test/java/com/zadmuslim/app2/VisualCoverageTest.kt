/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * تغطية بصرية مُثبتة: كل شاشة مسجّلة تُفتح بالتنقّل الحقيقي (`Nav.go`) من داخل النشاط، وتُصوَّر من
 * `decorView` نفسه، وتُكتب شجرة السيمانتكس بتاعتها جنب الصورة.
 *
 * ليه الملف ده: `GoldenScreensTest` بيركّب شاشات السجل في تركيبة تست منفصلة، وبعد ما النشاط بيقوم
 * بيسيب جذر Compose تاني، فـ`onRoot()` بيلاقي جذرين و`captureRegionToImage` بيستنى رسم مش بيحصل.
 * النتيجة كانت صفر لقطة. المسار هنا هو نفس المسار المُجرَّب في `ZadShotsTest`: نشاط واحد، ورسم
 * `decorView` على Bitmap — وبيعرض الشاشة زي ما المستخدم بيشوفها بالضبط (شريط + دوك + محتوى).
 *
 * الإثبات: الصورة لوحدها مش دليل. جنب كل صورة شجرة السيمانتكس (`<id>.txt`)، والشاشة تُعدّ
 * «موصولة» فقط لو نص البروب بتاعها ظاهر في الشجرة. أي شاشة ما اتوصلتش بتتكتب `NOT_REACHED` بالاسم
 * في `coverage.tsv`، مش تتخطى بصمت.
 *
 * التسجيل: -Dgolden.record=1 (بعد مراجعة بشرية للصور) — وبيتنسخ لـ`src/test/resources/golden`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VisualCoverageTest {
    companion object {
        @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false }
    }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun shot(root: android.view.View, out: File): Bitmap {
        if (root.width == 0 || root.height == 0) {
            root.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(800, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(1600, android.view.View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, 800, 1600)
        }
        val w = if (root.width > 0) root.width else 800
        val h = if (root.height > 0) root.height else 1600
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        out.parentFile?.mkdirs()
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    /**
     * تاجات الشاشة من **شجرة السيمانتكس وقت الرن**، مش تقدير نصي على الملفات.
     *
     * ليه: العدّ الستاتيكي بيدوّر على `testTag("…")` في نص الكومبوزابل، فبيعجز عن أي تاج
     * جاي من قيمة محسوبة أو من دالة مشتركة، وبيعدّ تاج الشاشة اللي جوه `if` كأنه ظاهر.
     * الشجرة هي اللي المستخدم بيشوفه فعلًا، فهي المصدر.
     */
    private fun tagsOf(tree: String): List<String> =
        Regex("TestTag = '([^']*)'").findAll(tree)
            .map { it.groupValues[1].replace('\t', ' ').replace('\n', ' ') }
            .filter { it.isNotBlank() }
            .distinct().sorted().toList()

    /** عمودان في آخر الصف: عدد التاجات وأسماؤها. في الآخر عشان أعمدة التصدير القديمة ما تتزحلقش. */
    private fun StringBuilder.withTags(tags: List<String>): StringBuilder =
        append('\t').append(tags.size).append('\t').append(tags.joinToString(",").take(300))

    @Test fun everyRegisteredScreenOpensAndRenders() {
        rule.waitUntil(UiWait.CAP_MS) { Data.ready.value || Data.loadFailed.value }
        // 2026-12-12: **التحميل مش الرسم.** لو المحتوى ما اتحمّلش، التست كان بيرمي قبل أي شاشة، والنتيجة
        // كانت تبان زي ١١٦ عطل رسم — وده يوجّه أي حد يفتّش في مكان غلط. الحالة `DATA_NOT_READY` بتقول
        // الحقيقة بالاسم في نفس `coverage.tsv`، والتست لسه بيفشل (المحتوى شرط، مش اختيار).
        if (!Data.ready.value) {
            val why = "ready=" + Data.ready.value + " loadFailed=" + Data.loadFailed.value +
                " failedFiles=" + Data.failedFiles.value + " errors=" + ErrLog.snapshot().takeLast(3)
            val all = Registry.all()
            val rows = StringBuilder("id\tstatus\tprobe\tpng\tcolors\tink\ttags\ttagnames\n")
            for (def in all) rows.append(def.id).append("\tDATA_NOT_READY\tcontent load failed\t-\t-\t-\t-\t-\n")
            val f = TestPaths.coverage()
            f.parentFile?.mkdirs()
            f.writeText(rows.toString())
            assertTrue("content load failed (" + all.size + " screens marked DATA_NOT_READY, no render attempted): " + why, false)
        }
        CorpusImport.skipped = true
        try { rule.waitUntil(UiWait.CAP_MS) { Packs.ready } } catch (e: Throwable) { }
        // 2026-12-12: ساعة يدوية. شاشات فيها أنيميشن ما بيخلصش (spinner/انتقال) كانت بتخلّي `waitForIdle`
        // يستنى للأبد (اتعلّق على wiki118). بالتحكم اليدوي بنقدّم ٥٠٠ms ثابتة لكل شاشة، فالرسم حتمي ومفيش تعليق.
        rule.mainClock.autoAdvance = false

        // مفتاحان: system property (محليًا) أو متغير بيئة (الـCI). متغير البيئة بيشتغل من غير أي تعديل
        // في build.gradle.kts — الخصائص اللي بتتحدد على سطر gradle مش بتوصل لـJVM التست لوحدها.
        val record = System.getProperty("golden.record") == "1" || System.getenv("ZAD_GOLDEN_RECORD") == "1"
        val onlyRaw = System.getProperty("golden.ids") ?: System.getenv("ZAD_GOLDEN_IDS")
        val only = onlyRaw?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet()
        val all = Registry.all()
        val screens = if (only == null) all else all.filter { it.id in only }
        assertTrue("no registered screen (registry=" + all.size + ")", screens.isNotEmpty())

        val goldenDir = File("src/test/resources/golden")
        val report = StringBuilder("id\tstatus\tprobe\tpng\tcolors\tink\ttags\ttagnames\n")
        // 2026-12-13 (طلب main): الملف كان بيتكتب مرة واحدة في الآخر، فأي انهيار/قتل (OOM عند 1500m)
        // كان بيضيّع كل الصفوف. بقى بيتكتب بعد كل صف — الانهيار بيسيب الدليل اللي اتقاس لحد لحظته.
        fun flushCoverage() { TestPaths.coverage().writeText(report.toString()) }
        val notReached = ArrayList<String>()
        val inkless = ArrayList<String>()
        var reached = 0
        var recorded = 0

        // الرئيسية: مش شاشة مسجّلة في السجل — هي الحالة الافتراضية لما Nav.target = null.
        run {
            val out = TestPaths.render("home.png")
            var tree = ""
            try {
                Nav.target = null
                rule.mainClock.advanceTimeBy(500)
                rule.waitForIdle()
                val root = rule.activity.window.decorView
                val bmp = shot(root, out)
                tree = rule.onRoot(useUnmergedTree = true).printToString()
                report.append("home\tREACHED\t(default shell)\t").append(bmp.width).append('x').append(bmp.height)
                    .append('\t').append(PixelProof.distinctColors(bmp)).append('\t').append(PixelProof.nonWhite(bmp))
                    .withTags(tagsOf(tree)).append('\n')
                if (record) out.copyTo(File(goldenDir, "home.png"), overwrite = true)
                reached++
                flushCoverage()
            } catch (e: Throwable) {
                notReached.add("home [RENDER_ERROR] " + e.javaClass.simpleName)
                report.append("home\tRENDER_ERROR\t").append(e.javaClass.simpleName).append("\t-\t-\t-\n")
                flushCoverage()
            }
            File(out.parentFile, "home.txt").writeText(tree)
        }

        for (def in screens) {
            val out = TestPaths.render(def.id + ".png")
            var bmp: Bitmap? = null
            var tree = ""
            var err = ""
            // 2026-12-12: **عيب في شاشة واحدة مش المفروض يقتل تعداد الـ١١٦.** كل خطوة لوحدها في
            // try — مش الستة مع بعض — لأن استثناء الكومبوزيشن ممكن يطلع من advanceTimeBy أو من
            // waitForIdle أو من قراءة الشجرة، وكل واحدة لازم تتسجّل باسمها وبنصّها في coverage.tsv
            // وبعدها نكمّل للشاشة اللي بعدها. اللي بيموت الأول بيخبّي اللي بعده.
            try {
                Nav.target = null
                // 2026-12-13 (عيب مقيس في أرتفاكت screens-render، رن 49059782528): ٢٧٨ صورة
                // مقابل ١٥٢ فريدة — ١٢٦ مكررة **بالبايت**، وأزواجها شاشات متتالية
                // (settings.png == tasbih.png · surahmap.png == surahPages.png ·
                //  tafsirBaghawi.png == tafsirSadi.png)، وabout.png كانت بتصوّر «مساجد قريبة»،
                // وtafsirJalalayn.png اتصورت وهي «جارٍ التحميل…».
                // السبب: الصورة كانت بتتاخد بعد advanceTimeBy(500) + waitForIdle بس — والاتنين
                // بيعنوا «مفيش شغل معلّق»، مش «الشاشة اللي طلبتها اترسمت». فبنصوّر اللي قبلها.
                // الإصلاح: انتظار على **شرط الهوية** — الشجرة تحتوي على probe الشاشة — بحد أقصى ٤ ثواني.
                // مش وقت ثابت، ومفيش صورة بتتكتب لشاشة ما استقرتش.
                val probe = try { def.probe() } catch (e: Throwable) { "" }
                Nav.go(def.id, 1)
                var waited = 0
                var matched = false
                while (waited < 4000) {
                    rule.mainClock.advanceTimeBy(250)
                    rule.waitForIdle()
                    tree = rule.onRoot(useUnmergedTree = true).printToString()
                    matched = tree.isNotBlank() && probe.isNotBlank() && tree.contains(probe)
                    if (matched) break
                    waited += 250
                }
                if (!matched) {
                    err = "SCREEN_NOT_SETTLED after " + waited + "ms (probe=" + probe.take(40) + ")"
                } else {
                    val act: Activity = rule.activity
                    bmp = shot(act.window.decorView, out)
                }
            } catch (e: Throwable) {
                err = e.javaClass.simpleName + ": " + (e.message ?: "").take(120)
            }
            File(out.parentFile, def.id + ".txt").writeText(tree)
            val tags = tagsOf(tree)
            val probe = try { def.probe() } catch (e: Throwable) { "" }
            val onScreen = tree.isNotBlank() && probe.isNotBlank() && tree.contains(probe)
            val status = when {
                err.isNotEmpty() -> "RENDER_ERROR"
                !onScreen -> "NOT_REACHED"
                else -> "REACHED"
            }
            if (status == "REACHED") reached++ else notReached.add(def.id + " [" + status + "] " + (if (err.isNotEmpty()) err else probe.take(40)))
            var colors = -1
            var ink = -1
            if (bmp != null) {
                colors = PixelProof.distinctColors(bmp)
                ink = PixelProof.nonWhite(bmp)
                if (ink <= 0) inkless.add(def.id)
            }
            report.append(def.id).append('\t').append(status)
                .append('\t').append((if (err.isNotEmpty()) err else probe).replace('\t', ' ').replace('\n', ' ').take(90))
                .append('\t').append(if (bmp != null) bmp.width.toString() + "x" + bmp.height else "-")
                .append('\t').append(colors).append('\t').append(ink)
                .withTags(tags).append('\n')
            flushCoverage()
            if (record && status == "REACHED" && bmp != null) {
                val g = File(goldenDir, def.id + ".png")
                g.parentFile?.mkdirs()
                out.copyTo(g, overwrite = true)
                recorded++
            }
        }

        flushCoverage()
        // 2026-12-12: **REACHED الفاضي أخطر من RENDER_ERROR.** «وصلت» + صورة بيضا = صف أخضر بيثبت صفر،
        // واكتشافه بيكلّف أسابيع. شاشة حقيقية مستحيل يكون فيها صفر بكسل غير أبيض، فده FAIL مش تحذير.
        // ولو فيه شاشة فاضية بطبيعتها (شاشة تحميل مثلًا) تتسجّل في استثناء بالاسم والسبب، زي أي استثناء.
        val contradictory = report.lineSequence().drop(1)
            .map { it.split('\t') }
            .filter { it.size >= 4 && it[1] == "REACHED" && it[3] == "-" }
            .map { it[0] }.toList()
        println("VISUAL_COVERAGE total=" + screens.size + " reached=" + reached +
            " notReached=" + notReached.size + " BLANK=" + inkless.size + " NO_PNG=" + contradictory.size +
            " recorded=" + recorded)
        if (notReached.isNotEmpty()) println("VISUAL_NOT_REACHED=" + notReached.joinToString(" | "))
        if (inkless.isNotEmpty()) println("VISUAL_BLANK=" + inkless.joinToString(" | "))
        if (contradictory.isNotEmpty()) println("VISUAL_NO_PNG=" + contradictory.joinToString(" | "))
        assertTrue("no screen reached: " + notReached.take(8), reached > 0)
        assertTrue(
            "REACHED بلا صورة (تناقض: صف بيقول وصلت ومفيهوش دليل): " + contradictory.take(10),
            contradictory.isEmpty())
        assertTrue(
            "BLANK=" + inkless.size + " — REACHED بصورة فاضية (ink=0 أو لون واحد): " + inkless.take(10),
            inkless.isEmpty())
    }
}
