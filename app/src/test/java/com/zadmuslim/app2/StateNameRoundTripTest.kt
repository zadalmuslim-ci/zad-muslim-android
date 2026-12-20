/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * 2026-12-11 (red team، مراجعة باتش ١): الاسم المنطقي مش اسم الملف.
 *
 * العيب: `nameOk` الصارمة كانت بترفض أسماء حالة حقيقية (`note:<book>:<screen>` بكتاب فيه `/`)، فالحفظ بيرجع
 * false والقراءة null — فقدان صامت. الحل مش تخفيف الفحص، بل **اشتقاق** اسم الملف: الاسم اللي فيه `/` بيتحوّل
 * `x-` + base64url، فالمسار على القرص مش من إدخال أبدًا.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class StateNameRoundTripTest {

    private lateinit var app: Context
    private val dir get() = CryptoStore.dir

    @Before fun up() {
        app = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(app)
        KeyHolder.init(app); CryptoStore.init(app); SafeMode.reset()
        KeyHolder.resetAfterTest()
        AtomicIo.failAfterTempForTest = false
        CryptoStore.forgetSeqsForTest()
        dir.listFiles()?.forEach { if (it.isFile) it.delete() }
        File(dir, "stale").deleteRecursively()
    }

    private fun countFiles() = dir.listFiles()?.count { it.isFile } ?: 0

    @Test fun aNameWithASlashIsStoredUnderADerivedNameAndReadBack() {
        val logical = "note:data/asd/asd01.js:screen"
        assertTrue("الاسم المنطقي اترفض", CryptoStore.nameOk(logical))
        assertTrue(CryptoStore.writeNow(logical, "نص الملاحظة".toByteArray()))

        val disk = File(dir, CryptoStore.diskName(logical))
        assertTrue("الملف المشتق مش موجود", disk.isFile)
        assertTrue("اسم الملف مش مشتق", disk.name.startsWith("x-"))
        assertTrue("اسم الملف فيه محارف بره [A-Za-z0-9._-]: " + disk.name, disk.name.matches(Regex("[A-Za-z0-9._-]+")))
        assertEquals("نص الملاحظة", String(CryptoStore.read(logical) ?: ByteArray(0)))
        assertEquals(logical, CryptoStore.logicalName(disk.name))

        // 2026-12-14 (BEHAVIOR_CHANGE): الاسم المؤهّل بعائلة (`note:…`) — اللي التست ده بيثبته فوق — لسه
        // بيتخزن تحت اسم مشتق وبيتقرا زي ما هو. اللي اتغيّر إن **المسار بلا مؤهّل** بقى مرفوض: المخزن كان
        // بيقبل مسار جاي من إدخال (ملف نسخة احتياطية) ويخزّنه كأنه مفتاح. التأكيدات دي أشد من الأول:
        // بتثبت الرفض وبتثبت إن المؤهّل لسه شغّال، فمفيش سلوك اتساب بلا حرس.
        assertFalse("مسار بلا مؤهّل عائلة لازم يترفض", CryptoStore.nameOk("a/b"))
        assertFalse("ومفيش كتابة", CryptoStore.writeNow("a/b", "x".toByteArray()))
        assertFalse("ومفيش ملف مشتق اتعمل", File(dir, CryptoStore.diskName("a/b")).exists())
        assertTrue("والمؤهّل لسه مقبول", CryptoStore.nameOk("note:a/b:1"))

        assertFalse("اتعمل مجلد متداخل", File(dir, "note:data").exists())
        val dirs = dir.listFiles()?.filter { it.isDirectory && it.name != "stale" } ?: emptyList()
        assertEquals("مجلدات متداخلة: " + dirs.map { it.name }, 0, dirs.size)
    }

    @Test fun everyGeneratedStateNameStillRoundTrips() {
        val fixed = listOf(
            "state", "prayer", "viewmode", LibTabs.KEY, "lock.reader", "uiDir", "theme", "clock",
            "cal", "calg", "hifz.deck", "khatma.plan", "boost", "appicon", "muezzin", "rf", "rn",
        )
        val names = ArrayList<String>(fixed.size + GEN_ENTRIES.size + 60)
        names.addAll(fixed)
        for (g in GEN_ENTRIES) names.add("note:" + g.id + ":screen")
        for (g in GEN_ENTRIES.take(30)) { names.add("rb_" + g.id); names.add("rp_" + g.id) }
        names.add("note:quran:1")

        val refused = ArrayList<String>()
        val wrong = ArrayList<String>()
        for (n in names) {
            if (!CryptoStore.nameOk(n)) { refused.add(n); continue }
            if (!CryptoStore.writeNow(n, "v".toByteArray())) { refused.add(n); continue }
            if (String(CryptoStore.read(n) ?: ByteArray(0)) != "v") wrong.add(n)
        }
        assertEquals("عدد الأسماء المقيسة", 17 + GEN_ENTRIES.size + 60 + 1, names.size)
        assertTrue("أسماء اترفضت (" + refused.size + "): " + refused.take(5), refused.isEmpty())
        assertTrue("أسماء رجعت بقيمة غلط (" + wrong.size + "): " + wrong.take(5), wrong.isEmpty())
    }

    @Test fun aHundredAndTwentyArabicCharactersStillSaves() {
        val n = "ن".repeat(120)
        assertEquals(240, n.toByteArray(Charsets.UTF_8).size)
        assertTrue("اسم عربى ١٢٠ حرف اترفض", CryptoStore.nameOk(n))
        assertTrue(CryptoStore.writeNow(n, "v".toByteArray()))
        assertEquals("v", String(CryptoStore.read(n) ?: ByteArray(0)))
    }

    @Test fun aNameWithAControlCharacterIsRefused() {
        assertFalse(CryptoStore.nameOk("a\nb"))
        assertFalse(CryptoStore.writeNow("a\nb", "v".toByteArray()))
        assertNull("اتكتب مدخل باسم تانى", CryptoStore.read("b"))
        assertEquals(0, countFiles())
    }

    @Test fun anOverlongNameIsRefusedAndWritesNothing() {
        val long = "note:" + "a".repeat(200) + ":screen"
        assertTrue(long.toByteArray(Charsets.UTF_8).size > 200)
        assertFalse(CryptoStore.nameOk(long))
        assertFalse(CryptoStore.writeNow(long, "v".toByteArray()))
        assertEquals(0, countFiles())
    }

    @Test fun aLegacyNestedFileIsReadAndMoved() {
        val logical = "note:data/asd/asd01.js:screen"
        assertTrue(CryptoStore.writeNow(logical, "قديم".toByteArray()))
        val derived = File(dir, CryptoStore.diskName(logical))
        val nested = File(dir, logical)
        nested.parentFile?.mkdirs()
        assertTrue(derived.renameTo(nested))
        CryptoStore.forgetSeqsForTest()

        assertEquals("قديم", String(CryptoStore.read(logical) ?: ByteArray(0)))
        assertTrue("الملف ما اتنقلش لاسمه المشتق", derived.isFile)
        assertFalse("النسخة القديمة لسه موجودة", nested.isFile)
    }
}
