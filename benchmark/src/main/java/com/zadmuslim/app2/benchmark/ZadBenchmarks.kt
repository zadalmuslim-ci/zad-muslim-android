/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.benchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * قياس الإقلاع والتنقّل. كل رقم هنا بيطلع من الجهاز: `StartupTimingMetric` بيقيس
 * من `startActivityAndWait` لحد أول إطار مرسوم، و`FrameTimingMetric` بيقيس إطارات كل تكرار.
 *
 * المخرجات بتتسحب من الجهاز كـJSON في `additional_test_output` (بيتحوّل في الـworkflow).
 * كل ملف نتيجة فيه `context` بالاسم ده، فمفيش رقم بيتكتب من غير اسم جهاز.
 */
@RunWith(AndroidJUnit4::class)
class ZadBenchmarks {

    @get:Rule
    val rule = MacrobenchmarkRule()

    /** إقلاع بارد: أقرب حاجة لتجربة أول فتح بعد تنصيب. */
    @Test
    fun coldStartup() = rule.measureRepeated(
        packageName = PKG,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = CompilationMode.None(),
        startupMode = StartupMode.COLD,
        iterations = 5,
        setupBlock = { pressHome() },
    ) {
        startActivityAndWait()
        device.wait(Until.hasObject(By.text(HOME_MARK)), 10_000)
    }

    /** إقلاع دافي: التطبيق في الخلفية — ده اللي المستخدم بيعمله ٩٠٪ من الوقت. */
    @Test
    fun warmStartup() = rule.measureRepeated(
        packageName = PKG,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = CompilationMode.None(),
        startupMode = StartupMode.WARM,
        iterations = 5,
        setupBlock = { pressHome() },
    ) {
        startActivityAndWait()
        device.wait(Until.hasObject(By.text(HOME_MARK)), 10_000)
    }

    /** فتح المصحف بالصفحات — هدف الأداء: أقل من ثانية. */
    @Test
    fun mushafOpen() = measureNavigation("mushaf_open", "المصحف بالصفحات")

    /** تمرين في قائمة المكتبة — الهدف: صفر تجميد. */
    @Test
    fun libraryScroll() = rule.measureRepeated(
        packageName = PKG,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.None(),
        startupMode = StartupMode.WARM,
        iterations = 5,
        setupBlock = {
            startActivityAndWait()
            device.wait(Until.hasObject(By.text(HOME_MARK)), 10_000)
            click("المكتبة")
            device.waitForIdle()
        },
    ) {
        repeat(5) {
            device.swipe(540, 1600, 540, 600, 20)
            device.waitForIdle()
        }
    }

    /** فتح كتاب من المكتبة — أول عنصر حقيقي في القائمة. */
    @Test
    fun bookOpen() = rule.measureRepeated(
        packageName = PKG,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.None(),
        startupMode = StartupMode.WARM,
        iterations = 5,
        setupBlock = {
            startActivityAndWait()
            device.wait(Until.hasObject(By.text(HOME_MARK)), 10_000)
            click("المكتبة")
            device.waitForIdle()
        },
    ) {
        // أول عنصر قابل للنقر تحت الهيدر: نفس منطق tools/perf_ui.py في مسار الـgfxinfo،
        // فالاتنين بيقيسوا نفس الحاجة.
        val row = device.findObjects(By.clickable(true)).firstOrNull {
            val b = it.visibleBounds
            b.top > 300 && (it.text?.length ?: 0) > 2
        } ?: error("مفيش صف كتاب في المكتبة — القياس ده مالوش معنى")
        row.click()
        device.waitForIdle()
    }

    /** فتح البحث الشامل — بدون كتابة، عشان الفرق يكون في فتح الشاشة مش في الإدخال. */
    @Test
    fun searchOpen() = measureNavigation("search_open", "بحث شامل")

    private fun measureNavigation(name: String, label: String) = rule.measureRepeated(
        packageName = PKG,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.None(),
        startupMode = StartupMode.WARM,
        iterations = 5,
        setupBlock = {
            startActivityAndWait()
            device.wait(Until.hasObject(By.text(HOME_MARK)), 10_000)
        },
    ) {
        click(label)
        device.waitForIdle()
    }

    private fun androidx.benchmark.macro.MacrobenchmarkScope.click(label: String) {
        device.wait(Until.hasObject(By.text(label)), 5_000)
        val el = device.findObject(By.text(label))
            ?: error("مش لاقي «$label» على الشاشة — القياس مالوش معنى")
        el.click()
        device.waitForIdle()
    }

    companion object {
        const val PKG = "com.zadmuslim.app2"
        /** نص موجود في الرئيسية بس — علامة إن الشاشة الرئيسية اتركّبت فعلًا. */
        const val HOME_MARK = "الصلاة الجاية"
    }
}
