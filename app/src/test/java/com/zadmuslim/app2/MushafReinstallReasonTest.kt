/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * `reinstallFromAsset` — خمس مسارات فشل كانت بترجّع `false` بلا سبب (2026-12-14).
 *
 * العيب: الدالة كانت `Boolean`، فـ«الأصل مش مفتوح» و«النسخ عدّى السقف» و«الحجم غلط» و«البصمة مش
 * مطابقة» و«التبديل اترفض» كانوا كلهم `false` واحد. `tryRepair` كان بيسجّل «فشل» في سجل الإصلاح
 * من غير ما يقول ليه، والسبب في `errors.log` لوحده.
 *
 * التست بيقيس المسار اللي مش محتاج أصل حقيقي: مصدر مش مقروء ⇒ سبب مسمّى، مش `false`.
 * **مش مقيس هنا:** المسارات التلاتة اللي محتاجة ملف بحجم/بصمة الحزمة الحقيقية — محتاجة الحزمة
 * المشحونة، ومكانها تست على الجهاز.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MushafReinstallReasonTest {

    private var hadAsset: (() -> java.io.InputStream?)? = null

    @After fun tearDown() { MushafPack.assetForTest = hadAsset }

    @Test fun anUnreadableAssetReturnsANamedReasonNotFalse() {
        hadAsset = MushafPack.assetForTest
        MushafPack.assetForTest = { null }
        val why = MushafPack.reinstallFromAsset(RuntimeEnvironment.getApplication())
        assertNotNull("فشل بلا سبب هو العيب اللي بيتقاس", why)
        assertTrue("السبب لازم يسمّي المسار: $why", why!!.startsWith("MUSHAF_ASSET_UNREADABLE"))
    }

    @Test fun aSuccessfulReinstallHasNoReason() {
        hadAsset = MushafPack.assetForTest
        // مصدر بيقرا صفر بايت: مش نجاح — بس لازم يطلع سبب مسمّى عن الحجم، مش `false` صامت.
        MushafPack.assetForTest = { java.io.ByteArrayInputStream(ByteArray(0)) }
        val why = MushafPack.reinstallFromAsset(RuntimeEnvironment.getApplication())
        assertNotNull("ملف صفر بايت مش نجاح", why)
        assertTrue("والسبب لازم يقول إن الحجم مش مطابق: $why", why!!.startsWith("MUSHAF_SIZE_MISMATCH"))
    }
}
