/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.ByteArrayInputStream
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import zpk.ZpkReader

/**
 * 2026-12-11 — أعطال الفريق الأحمر في `MushafPack` (١ · ١-أ · ٣ · ٤ · ٥ · ٧) + أمر المالك بتسليم الحزمة
 * للمصلح الذاتي قبل القارئ.
 *
 * القياس على الحزمة المشحونة نفسها (`app/src/main/assets/mushaf_pages.pack` · ٤٤٬٤٩٥٬٩٦٣ بايت · ٦٠٤ صفحة):
 * نسخة في `filesDir`، تتلف ٦٤ بايت في نصها، وبنشوف الأربع حالات: الفحص القديم بيعدّي · الفحص الجديد بيمسك ·
 * الإصلاح من الأصل المشحون بيرجّعها `Ready` · ولما مفيش أصل سليم بتتعلن `Broken` برسالة عربية.
 *
 * الحزمة مش في كل شجرة، فالتست بيتسجّل UNMEASURED لو مش موجودة (زي `MushafRealPageTest`).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MushafPackStateTest {

    private fun app() = RuntimeEnvironment.getApplication()

    /** أول مسار موجود للحزمة — نفس ترتيب `MushafRealPageTest`. */
    private fun packFile(): File? {
        val prop = System.getProperty("zad.mushafPack")
        if (prop != null && File(prop).isFile) return File(prop)
        // 2026-12-14 (عطل مقيس، رن 49208779890): التست كان بيقول UNMEASURED والحزمة في الشجرة.
        // السبب: `refOrNull` بتحل نسبةً لمجلد `testdata/` (ref() = File(refRoot, rel))، فـ
        // "app/src/main/assets/mushaf_pages.pack" بيبقى "testdata/app/src/main/assets/…" — مش موجود.
        // `TestPaths.asset` هي اللي بتطلع لفوق ٥ مستويات وتلاقي `app/src/main/assets/`. جرّبتها: بتلاقيه.
        runCatching { TestPaths.asset("mushaf_pages.pack") }.getOrNull()?.let { if (it.isFile) return it }
        for (rel in listOf("mushaf_pages.pack", "build/outputs/content/mushaf_pages.pack",
                           "../build/outputs/content/mushaf_pages.pack")) {
            val f = TestPaths.refOrNull(rel)
            if (f != null && f.isFile) return f
        }
        return null
    }

    private fun need(): File? {
        val src = packFile()
        if (!Unmeasured.gate("MushafPackStateTest.pack", src ?: File("mushaf_pages.pack"), "mushaf_pages.pack مش موجود")) return null
        return src
    }

    /** نسخة جوه `filesDir` — المكان اللي `MushafPack` بيقرا منه. */
    private fun installCopy(src: File): File {
        val dest = MushafPack.file(app())
        src.inputStream().use { i -> dest.outputStream().use { o -> i.copyTo(o) } }
        return dest
    }

    /** تلف حقيقي: ٦٤ بايت في نص الملف، جوه شانك مضغوط. */
    private fun corrupt(f: File): File {
        val bytes = f.readBytes()
        val mid = bytes.size / 2
        for (k in 0 until 64) bytes[mid + k] = (bytes[mid + k].toInt() xor 0xFF).toByte()
        f.writeBytes(bytes)
        return f
    }

    /**
     * العيب #١: التلف في النص كان بيعدّي. الفهرس سليم والصفحتين الطرفيتين موجودين ⇒ `state()` القديمة `Ready`،
     * والفحص الجديد (كل الـ٦٠٤ مدخل) بيمسك.
     */
    @Test fun corruptBytesInTheMiddlePassTheOldTwoPageCheckAndFailTheFullScan() {
        val src = need() ?: return
        val f = corrupt(installCopy(src))
        ZpkReader.open(f, 8L shl 20).use { z ->
            assertTrue("الفهرس لازم يفضل سليم عشان العيب يتقاس زي ما هو",
                z.has(MushafPack.pagePath(1)) && z.has(MushafPack.pagePath(MushafPack.PAGES)))
        }
        val bad = MushafPack.deepScan(app(), f)
        assertNotNull("٦٤ بايت تالفة في نص الحزمة لازم تترفض", bad)
        println("MUSHAF_BAD_ENTRY=" + bad!!.path + " FAULT=" + bad.fault + " DETAIL=" + bad.detail)
        assertTrue("المدخل المرفوض لازم يكون صفحة جوّه الحزمة: " + bad.path, bad.path.startsWith("mushaf/"))
        f.delete()
    }

    /** الإصلاح الذاتي (أ): حزمة محلية تالفة والأصل المشحون سليم ⇒ الطبقة تصلّحها من الأصل وترجع `Ready`. */
    @Test fun aCorruptLocalPackIsRepairedFromTheShippedAssetAndComesBackReady() {
        val src = need() ?: return
        val f = corrupt(installCopy(src))
        val before = MushafPack.lastRepair.size
        val st = runBlocking { MushafPack.state(app()) }
        val log0 = MushafPack.lastRepair.drop(before)
        println("MUSHAF_REPAIR_LOG " + log0.joinToString(" | ") { it.action + "=" + it.result })
        assertEquals("المصلح لازم يرجّع الحزمة جاهزة — محاولات: " + log0.joinToString(" | ") { it.action + "=" + it.result },
            MushafPack.State.Ready, st)
        assertEquals("الملف المحلي بقى نسخة الأصل", MushafPack.EXPECTED_SHA256, MushafPack.sha256(f))
        val log = MushafPack.lastRepair.drop(before)
        assertTrue("لازم يكون فيه سطر إصلاح: $log", log.isNotEmpty())
        assertTrue("الإصلاح لازم يكون من الأصل المشحون: $log",
            log.any { it.action.contains("الأصل المشحون") && it.result == "نجح" })
        assertTrue("سجل الإصلاح لازم يتكتب على القرص",
            File(app().filesDir, MushafPack.REPAIR_LOG).let { it.isFile && it.readText().contains("الأصل المشحون") })
        f.delete()
    }

    /** الإصلاح الذاتي (ج): مفيش أصل سليم ومفيش `.prev` ⇒ إعلان صريح بالعربي، صفر كراش. */
    @Test fun whenNoSourceCanRepairThePackIsDeclaredBrokenWithAnArabicReason() {
        val src = need() ?: return
        val f = corrupt(installCopy(src))
        File(app().filesDir, MushafPack.FILE_NAME + ".prev").delete()
        val before = MushafPack.lastRepair.size
        MushafPack.assetForTest = { ByteArrayInputStream(ByteArray(1024) { 7 }) }
        try {
            val st = runBlocking { MushafPack.state(app()) }
            assertTrue("الحالة لازم تكون «تالفة» صراحة، وطلعت: $st", st is MushafPack.State.Broken)
            val b = st as MushafPack.State.Broken
            assertTrue("السبب لازم يكون عربي وفيه اسم المدخل: " + b.reason,
                b.reason.contains("mushaf_pages.pack") || b.reason.contains("mushaf/"))
            assertTrue("لازم تقول إن المدخل تالف: " + b.reason,
                b.reason.contains("فك فاشل") || b.reason.contains("بصمة") || b.reason.contains("ناقص"))
            assertTrue("لازم تكون جرّبت الاتنين: " + b.attempts, b.attempts.size >= 2)
            assertEquals("الحزمة التالفة ما تتعلنش جاهزة", false, st == MushafPack.State.Ready)
        } finally {
            MushafPack.assetForTest = null
            f.delete()
        }
        assertTrue("كل محاولة لازم تتسجل: " + MushafPack.lastRepair.drop(before),
            MushafPack.lastRepair.drop(before).size >= 2)
    }

    /** حزمة سليمة ⇒ صفر إصلاح وصفر رسالة، والزمن مقيس. */
    @Test fun aCleanPackNeedsNoRepairAtAll() {
        val src = need() ?: return
        val f = installCopy(src)
        val before = MushafPack.lastRepair.size
        val t0 = System.currentTimeMillis()
        val st = runBlocking { MushafPack.state(app()) }
        val ms = System.currentTimeMillis() - t0
        assertEquals("الحزمة المشحونة لازم تطلع جاهزة", MushafPack.State.Ready, st)
        assertEquals("حزمة سليمة مالهاش إصلاحات", before, MushafPack.lastRepair.size)
        println("MUSHAF_CLEAN_STATE_MS=" + ms)
        f.delete()
    }

    /** العيب #٤: فتح واحد وقارئ صالح للاستخدام. والعيب #٣: الفحص على خيط مش خيط الواجهة. */
    @Test fun openReadyVerifiesOnceReturnsAUsableReaderAndRunsOffTheMainThread() {
        val src = need() ?: return
        val f = installCopy(src)
        val (st, r) = runBlocking { MushafPack.openReady(app()) }
        assertEquals("الحزمة المشحونة لازم تطلع جاهزة", MushafPack.State.Ready, st)
        assertNotNull("لازم يرجع قارئ مفتوح واحد", r)
        r!!.use { z ->
            assertTrue("القارئ الراجع لازم يقرا صفحة فعلًا", z.readAll(MushafPack.pagePath(1)).isNotEmpty())
        }
        val th = MushafPack.lastCheckThread
        assertTrue("الفحص اشتغل على خيط الواجهة: $th", th != null && !th.contains("Main", ignoreCase = true))
        f.delete()
    }

    /** العيب #٥ و#٧: `remove()` كانت بتسيب `.incoming` (٤٤٬٤٩٥٬٩٦٣ بايت يتامى) ونتيجتها كانت بتترمي. */
    @Test fun removeDeletesThePackAndEveryLeftoverAndReportsWhetherItIsClean() {
        val ctx = app()
        val dir = ctx.filesDir
        File(dir, MushafPack.FILE_NAME).writeBytes(ByteArray(16))
        File(dir, MushafPack.FILE_NAME + ".prev").writeBytes(ByteArray(16))
        File(dir, MushafPack.FILE_NAME + ".incoming").writeBytes(ByteArray(16))
        assertTrue("remove() لازم ترجّع قايمة فاضية لما الجهاز نضيف", MushafPack.remove(ctx).isEmpty())
        for (n in listOf(MushafPack.FILE_NAME, MushafPack.FILE_NAME + ".prev", MushafPack.FILE_NAME + ".incoming")) {
            assertFalse("$n لسه موجود بعد المسح", File(dir, n).exists())
        }
        assertTrue("مسح تاني وهو نضيف لازم يفضل فاضي", MushafPack.remove(ctx).isEmpty())
    }


    /**
     * 2026-12-14: سجل الإصلاح كان بيتمسح كله عند ٦٤ ك.ب (`log.delete()`)، يعني بيختفي بالظبط وقت كتر
     * الإصلاح. دلوقتي بيحتفظ بالذيل، وآخر سطر مكتوب لازم يفضل موجود.
     */
    @Test fun repairLogKeepsItsTailInsteadOfVanishing() {
        val log = File(app().filesDir, MushafPack.REPAIR_LOG)
        val old = StringBuilder()
        while (old.length < 70 * 1024) old.append("2026-12-01T00:00:00\tقديم\tقديم\tقديم\tقديم\n")
        log.writeText(old.toString())
        val last = "2026-12-14T23:59:59\tالحزمة\tمسح\tمسح الحزمة من الجهاز\tفشل: فضل a.زاد\n"
        log.appendText(last)
        MushafPack.trimRepairLogIfNeeded(log)
        assertTrue("السجل لازم يتقصّر: " + log.length(), log.length() < 40L * 1024)
        assertTrue("آخر سطر لازم يفضل موجود", log.readText().endsWith(last))
        log.delete()
    }

    /**
     * 2026-12-14: الملف اللي مش بيتحذف لازم **يتسمّى**. قبل كده `remove()` كانت ترجّع `false` بس،
     * والشاشة تقول «المسح ما نجحش» بلا اسم — المستخدم مايعرفش يعمل إيه.
     * مدخل مستحيل يتحذف: مجلد بنفس الاسم وجوّاه ملف (File.delete() بترفض المجلد غير الفاضي).
     */
    @Test fun removeNamesTheFileThatSurvived() {
        val ctx = app()
        val dir = ctx.filesDir
        val stubborn = File(dir, MushafPack.FILE_NAME)
        stubborn.mkdirs()
        File(stubborn, "blocker").writeBytes(ByteArray(4))
        val stuck = MushafPack.remove(ctx)
        assertTrue("لازم يقول إن فيه ملف فضل، رجع: $stuck", stuck.isNotEmpty())
        assertTrue("الاسم لازم يكون بالنص مش عدّاد: $stuck", stuck.any { it == MushafPack.FILE_NAME })
        stubborn.deleteRecursively()
    }

    /** العيب #١-أ: الصفحة اللي مش بتتفتح لازم تقول كده — قبل كده كانت مستطيل فاضي بلا نص وبلا وصف. */
    @Test fun aBrokenPageHasARealMessageWithItsOwnNumber() {
        val text = MushafScan.brokenPageText(300)
        assertTrue("النص لازم يشيل رقم الصفحة بالأرقام العربية: $text", text.contains("٣٠٠"))
        assertTrue("النص لازم يقول إنها مش مقروءة: $text", text.contains("مش مقروءة"))
        assertTrue("التلميح لازم يدل على زرار الإصلاح: " + MushafScan.brokenPageHint(),
            MushafScan.brokenPageHint().contains("أصلح"))
        assertEquals("صفحة ١٢٣", MushafScan.brokenPageText(123).substringBefore(" مش"))
    }
}
