/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.Application
import android.os.Build
import android.os.StrictMode
import java.io.File
import java.util.concurrent.Executor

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
        // 2026-12-21 (قرار main، مقيس على 50766475296): التشخيص للجهاز، مش لمشغّل تستات JVM.
        // تحت Robolectric كل قراءة/كتابة على الخيط الرئيسي بقت بتفتح ملف وتكتب فيه، فالشاشة ما
        // بتخلصش تركيب: UiTest رجع ١٢٦ فشل (كان صفر) و AppNotIdle طلع من ٩ لـ٧٨ و٥ شوارد اتلغت.
        // الفحص نفسه ما اتغيّرش — اللي اتغيّر إنه مش بيشتغل جوّه مشغّل تستات.
        if (runCatching { Class.forName("org.robolectric.Robolectric") }.isSuccess) return
        val out = File(filesDir, "diag").apply { mkdirs() }.let { File(it, "strictmode.log") }
        // مسار واحد مرة واحدة، بسقف ٢٠٠: المخالفة المتكررة مش معلومة جديدة، والكتابة نفسها
        // بتولّد مخالفة جديدة — فالسقف بيمنع الملف إنه يتضخّم بلا معنى.
        val seen = HashSet<String>()
        val b = StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            b.penaltyListener(Executor { it.run() }) { v ->
                val site = v.stackTrace.firstOrNull()?.toString() ?: "غير معروف"
                if (seen.size < 200 && seen.add(site)) {
                    runCatching { out.appendText(site + "\n") }
                }
            }
        } else {
            b.penaltyLog()
        }
        StrictMode.setThreadPolicy(b.build())
    }
}
