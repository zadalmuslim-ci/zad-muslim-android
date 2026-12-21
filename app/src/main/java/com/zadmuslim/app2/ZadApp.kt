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
        val out = File(filesDir, "diag").apply { mkdirs() }.let { File(it, "strictmode.log") }
        val b = StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // بيكتب كل مخالفة بمسار الاستدعاء الكامل — منه نعرف الملف والسطر بالظبط.
            b.penaltyListener(Executor { it.run() }) { v ->
                runCatching { out.appendText(v.stackTrace.joinToString("\n") + "\n---\n") }
            }
        } else {
            b.penaltyLog()
        }
        StrictMode.setThreadPolicy(b.build())
    }
}
