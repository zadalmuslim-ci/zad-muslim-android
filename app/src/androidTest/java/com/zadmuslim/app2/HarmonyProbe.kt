/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import zadcore.SearchNorm
import zpk.ZpkReader

/**
 * HarmonyProbe — القياس اللي بوابة G46 بتقراه.
 *
 * كل رقم هنا **مقيس على الجهاز** وقت التشغيل. مفيش رقم مكتوب بالإيد، ومفيش رقم افتراضي لو
 * القياس فشل: لو حاجة ماتقاستش، التست بيرمي استثناء **ومبيكتبش ledger خالص** — عشان G46
 * تقول «غير مقيس» بسببه بدل ما تقرا رقم مخترع.
 *
 * اللي بيتقاس:
 *   ١. screens — كل شاشة في Registry.all(): من طلب العرض لحد الإطار اللي بعده، ومعاه
 *      probe_ok: هل ScreenDef.probe() رجّع نص بلا استثناء (يعني الشاشة بتقري بياناتها فعلًا).
 *   ٢. modules — zpk و zadcore: نفس العملية مرتين: (أ) على خيط الاختبار لوحدها، (ب) على خيط
 *      الواجهة والتطبيق شغّال. الفرق بينهم هو تكلفة الموديول جوّه التطبيق.
 *   ٣. injection — نفس الشاشات التلاتة الأولى ونفس الموديولات، بحقنة تباطؤ مزروعة جوه مسار
 *      التركيب. مش قياس للتطبيق: ده إثبات إن البوابة بتميّز الزمن. الأرقام المزروعة لازم
 *      تتخطى السقوف، وإلا G46 بتقول «البوابة عدّت حقن — بتقيس وجود مش زمن».
 *
 * مكان الملف: files/RESULTS/harmony_ledger.json تحت مجلد التطبيق الخارجي.
 * التشغيل والسحب: شوف README.md في نفس المجلد.
 */
@RunWith(AndroidJUnit4::class)
class HarmonyProbe {

    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    /** أرقام الحقنة المزروعة (مش قياس) — مكتوبة عشان تبان في الـledger نفسه. */
    private val plantedScreenMs = 320
    private val plantedModuleMs = 40
    private val injectedScreenCount = 3
    private val runs = 5
    private val frameTimeoutSec = 20L

    @Test
    fun measureAndWriteLedger() {
        bootData()
        val defs = Registry.all()
        assertTrue("الـregistry رجّع صفر شاشة — مفيش قياس", defs.isNotEmpty())

        val screens = measureScreens(planted = 0, limit = defs.size)
        val modules = measureModules(plantedMs = 0)
        val firstIds = screens.take(injectedScreenCount).map { it.getString("id") }
        val injScreens = measureScreens(planted = plantedScreenMs, limit = injectedScreenCount)
        val injModules = measureModules(plantedMs = plantedModuleMs)

        val debuggable = (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val ledger = JSONObject()
            .put("schema", "zad.harmony/1")
            .put("measured_at", java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", java.util.Locale.US).format(java.util.Date()))
            .put("device", JSONObject()
                .put("model", Build.MODEL)
                .put("sdk", Build.VERSION.SDK_INT)
                .put("fingerprint", Build.FINGERPRINT)
                .put("debuggable", debuggable))
            .put("screens_declared", defs.size)
            .put("screens", JSONArray(screens))
            .put("modules", JSONArray(modules))
            .put("injection", JSONObject()
                .put("what", "حقنة جوه مسار التركيب: نوم $plantedScreenMs ms على الخيط الرئيسي قبل رسم الشاشة، و$plantedModuleMs ms جوه كل نداء موديول")
                .put("screens", JSONArray(injScreens))
                .put("screen_ids", JSONArray(firstIds))
                .put("modules", JSONArray(injModules)))

        val out = File(ctx.getExternalFilesDir(null), "RESULTS")
        out.mkdirs()
        val f = File(out, "harmony_ledger.json")
        f.writeText(ledger.toString(2))
        println("HARMONY_LEDGER " + f.absolutePath)
        println("HARMONY_SCREENS " + screens.size + " MODULES " + modules.size)
        assertTrue("الملف مااتكتبش", f.isFile && f.length() > 0)
    }

    /** التطبيق بيحمّل بياناته من MainActivity؛ القياس لازم يمشي على بيانات محمّلة فعلًا. */
    private fun bootData() {
        if (Data.ready.value) return
        ActivityScenario.launch(MainActivity::class.java).use {
            val deadline = System.currentTimeMillis() + 180_000
            while (!Data.ready.value && !Data.loadFailed.value && System.currentTimeMillis() < deadline) {
                Thread.sleep(100)
            }
        }
        assertTrue(
            "البيانات ماحملتش (ready=${Data.ready.value} loadFailed=${Data.loadFailed.value}) — القياس اتوقف",
            Data.ready.value
        )
    }

    // ---------- الشاشات ----------

    private fun measureScreens(planted: Int, limit: Int): List<JSONObject> {
        val out = ArrayList<JSONObject>()
        val defs = Registry.all()
        ActivityScenario.launch(HarmonyProbeActivity::class.java).use { sc ->
            for (i in 0 until minOf(limit, defs.size)) {
                val def = defs[i]
                val latch = CountDownLatch(1)
                val got = AtomicReference(0.0)
                sc.onActivity { a -> a.showScreen(i, planted) { ms -> got.set(ms); latch.countDown() } }
                if (!latch.await(frameTimeoutSec, TimeUnit.SECONDS)) {
                    throw IllegalStateException("الشاشة ${def.id} ماجابتش إطار في $frameTimeoutSec ثانية — القياس اتوقف")
                }
                var probeOk = true
                sc.onActivity { a ->
                    probeOk = try { a.probeText(i); true } catch (e: Throwable) { false }
                }
                out += JSONObject()
                    .put("id", def.id)
                    .put("first_frame_ms", round1(got.get()))
                    .put("probe_ok", probeOk)
            }
        }
        return out
    }

    // ---------- الموديولات ----------

    private fun measureModules(plantedMs: Int): List<JSONObject> {
        val pack = findPack()
        val zpkStandalone = median(runs) { openPack(pack, plantedMs) }
        val coreStandalone = median(runs) { normCorpus(plantedMs) }
        val inApp = ActivityScenario.launch(HarmonyProbeActivity::class.java).use { sc ->
            sc.onActivity { a -> a.showScreen(0, 0) { } }
            Thread.sleep(300)
            val z = median(runs) { onUiThread(sc) { openPack(pack, plantedMs) } }
            val c = median(runs) { onUiThread(sc) { normCorpus(plantedMs) } }
            z to c
        }
        return listOf(
            JSONObject().put("id", "zpk").put("standalone_ms", round1(zpkStandalone)).put("in_app_ms", round1(inApp.first)),
            JSONObject().put("id", "core").put("standalone_ms", round1(coreStandalone)).put("in_app_ms", round1(inApp.second))
        )
    }

    /** بترجّع الزمن بالمللي، زي onUiThread — الـmedian محتاج رقم مش Unit. */
    private fun openPack(pack: File, plantedMs: Int): Double {
        val t0 = System.nanoTime()
        val r = ZpkReader.open(pack)
        try {
            if (plantedMs > 0) Thread.sleep(plantedMs.toLong())
        } finally {
            r.close()
        }
        return (System.nanoTime() - t0) / 1_000_000.0
    }

    private fun normCorpus(plantedMs: Int): Double {
        val t0 = System.nanoTime()
        SearchNorm.norm(NORM_SAMPLE)
        if (plantedMs > 0) Thread.sleep(plantedMs.toLong())
        return (System.nanoTime() - t0) / 1_000_000.0
    }

    /** ملف باك حقيقي موجود على الجهاز — من مجلد البيانات، وإلا من الأصول. */
    private fun findPack(): File {
        ctx.filesDir.walkTopDown().firstOrNull { it.isFile && it.name.endsWith(".pack") }?.let { return it }
        val asset = ctx.assets.list("")?.firstOrNull { it.endsWith(".pack") }
            ?: throw IllegalStateException("zpk: مفيش ملف .pack لا في filesDir ولا في الأصول — القياس اتوقف")
        val out = File(ctx.cacheDir, asset)
        ctx.assets.open(asset).use { i -> out.outputStream().use { o -> i.copyTo(o) } }
        return out
    }

    private fun onUiThread(sc: ActivityScenario<HarmonyProbeActivity>, body: () -> Unit): Double {
        val latch = CountDownLatch(1)
        val t = AtomicReference(0.0)
        sc.onActivity {
            val t0 = System.nanoTime()
            body()
            t.set((System.nanoTime() - t0) / 1_000_000.0)
            latch.countDown()
        }
        if (!latch.await(10, TimeUnit.SECONDS)) throw IllegalStateException("نداء الموديول على خيط الواجهة ماخلصش")
        return t.get()
    }

    private fun median(n: Int, body: () -> Double): Double {
        val xs = (0 until n).map { body() }.sorted()
        return xs[xs.size / 2]
    }

    private fun round1(v: Double) = Math.round(v * 10.0) / 10.0

    private companion object {
        /** نص عربي عادي لقياس تطبيع البحث في zadcore — حروف للقياس، مش نص شرعي. */
        const val NORM_SAMPLE = "اختبار تطبيع البحث: أهلاً وسهلاً ١٢٣ abc"
    }
}
