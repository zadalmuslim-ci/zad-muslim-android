/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.Application
import android.os.Build
import android.os.StrictMode
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * بداية العملية: المحتوى المشحون بيبدأ يتحمّل هنا، قبل أي شاشة.
 *
 * قبل كده المُملّي الوحيد لـ`Data` كان `MainActivity.onCreate`، فالعملية كانت بتفتح بمحتوى فاضي لحد ما
 * الشاشة تفتح وتنادي التحميل — وأي مستهلك بره الشاشة كان بيقرا فاضي، وكل تدوير كان بيعيد التحميل.
 * `startLoad` نداء واحد لكل عملية: الشاشة بتناديه كمان وبيرجع على طول.
 */
class ZadApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // 2026-12-21 (قرار main): قياس «قرص على الخيط الرئيسي» بالأداة نفسها، مش بتحليل ساكن.
        // السبب: الفحص الساكن شاف ١٨ نداء كتابة، وصفر منهم جوّه `@Composable` — بس اللامدا
        // جوّه `Modifier.clickable` بتنده من الـUI والفحص الساكن أعمى عنها. StrictMode هو الحكم.
        // المخرج ملف بيتقراه `tools/gate_main_thread_disk.py` في الـCI.
        if (BuildConfig.DEBUG) enableDiskDiagnostics()
        startLoad(this)
    }

    private fun enableDiskDiagnostics() {
        // 2026-12-22 (قرار main): التشخيص بيسجّل في الذاكرة، والكتابة على القرص مؤجلة وخارج الخيط الرئيسى.
        // العيب القديم: `penaltyListener` كان بيفتح ملف ويكتب فيه مع كل مخالفة — والكتابة نفسها بتولّد
        // مخالفة جديدة، فالشاشة ما كانتش بتستقرّ (UiTest ١٢٦ فشل، AppNotIdle من ٩ لـ٧٨). والحل المؤقت
        // كان بيكتشف مشغّل التستات بالانعكاس، وده كود إنتاجى بيتصرف مختلف تحت التست — `AtomicIoTest` بيمنعه.
        // دلوقتى: مفيش انعكاس، ومفيش كتابة على الخيط الرئيسى، والتشخيص شغّال على الجهاز والتست بنفس الكود.
        val cap = 200
        val ring = ArrayList<String>(cap)
        // مكتّب واحد: المستمع بيجرى عليه، فالتسجيل والتصريف على نفس الخيط — مفيش قفل.
        val io = Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "zad-disk-diag").apply { isDaemon = true }
        }
        val out = File(filesDir, "diag/strictmode.log")
        val b = StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            b.penaltyListener(io) { v ->
                // مسار واحد مرة واحدة، بسقف ٢٠٠: المخالفة المتكررة مش معلومة جديدة.
                val site = v.stackTrace.firstOrNull()?.toString() ?: "غير معروف"
                if (ring.size < cap && !ring.contains(site)) ring.add(site)
            }
        } else {
            b.penaltyLog()
        }
        StrictMode.setThreadPolicy(b.build())
        io.scheduleWithFixedDelay({
            if (ring.isEmpty()) return@scheduleWithFixedDelay
            val batch = ArrayList(ring); ring.clear()
            runCatching {
                out.parentFile?.mkdirs()
                out.appendText(batch.joinToString("\n", postfix = "\n"))
            }
        }, 2, 2, TimeUnit.SECONDS)
    }
}
