/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتنقل.
 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * أعطال **المصدر** مش النسخة.
 *
 * الـ١٥ حالة في `SelfRepairTest.dataDamage()` كلهم بيبوّظوا ملف البيانات، وكلهم بيفترضوا إن
 * الأصل اللي جوه الـAPK سليم. الصنف اللي شحّن عطل حقيقي (2026-12-12) هو العكس: **الأصل نفسه**
 * مخالف للـpin، فالمصلح بيعيد البناء من أصل معطوب ويوصل لـ`rc=2` ⇒ «تعذّر إصلاح … أعد تثبيت
 * التطبيق» ⇒ وإعادة التثبيت بتجيب نفس الأصل.
 *
 * **السلوك المطلوب (قاعدة main ٤):** أي ملف ينفع يتبنى من أصل جوه الـAPK ممنوع يوصّل رسالة
 * فشل. لو الأصل نفسه غلط، التطبيق يشتغل واللي يتعطّل هو الميزة المتأثرة، ومعاه سطر واحد
 * هادي في السجل — مش شاشة «أعد التثبيت» وهي مش هتحل.
 *
 * ⚠️ **التستات دي بتوصف السلوك المطلوب، وهي **بتفشل على الكود الحالي** عن قصد** —
 * `unrecoverableFileShowsOneSimpleLineAndAppKeepsWorking` في `SelfRepairTest.kt` بيثبت إن
 * السلوك الحالي هو «رسالة فشل». الاتنين مش ممكن يعدّوا مع بعض: واحد بيوصف الحاضر والتاني
 * بيوصف المطلوب. لما الكود يتغيّر، التست القديم يتحدّث معاه في نفس الكوميت.
 *
 * ملاحظة على طريقة الحقن: `Guard.assetOpen` خاصة وبتقرا من `AssetManager`، فحقن «أصل مقصوص»
 * أو «مخالف للـpin» من ناحية **الـpin** بيمرّ على نفس الفرع بالظبط (`restoreStreaming` بيقارن
 * بصمة الأصل بالـpin ومش عارف مين الغلط فيهم). «أصل ناقص من الـAPK» بيتحقن باسم مش موجود في
 * الـassets ⇒ `assetOpen` بترجع null ⇒ `rc=1`. الحالة الوحيدة اللي محتاجة Shadow على
 * `AssetManager` هي «الأصل موجود بس غير قابل للقراءة»، ومكتوبة تحت كـTODO صريح بدل ما تتظاهر.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class SelfRepairSourceTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val ctx get() = rule.activity.applicationContext

    /** pins فيها عطل في ملف واحد بس، والباقي زي الشجرة. */
    private fun badPins(name: String, hash: String? = null, size: Long? = null): Map<String, Pair<String, Long>> {
        val m = Integrity.FILES.toMutableMap()
        val e = m[name] ?: Pair("0".repeat(64), 1L)
        m[name] = Pair(hash ?: e.first, size ?: e.second)
        return m
    }

    /** يرجّع (unrecoverable, servedFromOriginal, الرسالة اللي المستخدم بيشوفها أو null). */
    private fun repair(pins: Map<String, Pair<String, Long>>): Triple<List<String>, List<String>, String?> {
        val r = DataStore.init(ctx, pins)
        return Triple(r.unrecoverable, r.servedFromOriginal, DataStore.userLine())
    }

    private fun assertNoReinstallScreen(unrec: List<String>, line: String?) {
        assertTrue(
            "المستخدم شاف شاشة إصلاح لملف أصله جوه الـAPK: $unrec",
            unrec.isEmpty()
        )
        assertTrue(
            "الرسالة بتقول «أعد التثبيت» وهي مش هتحل: $line",
            line == null || !line.contains("أعد تثبيت")
        )
    }

    // ١) الأصل مخالف للـpin بنفس الحجم — الحالة اللي شحّنت فعلًا.
    @Test fun sourceHashMismatchSameSizeDoesNotShowFailure() {
        val name = "keys.bin"
        val e = Integrity.FILES.getValue(name)
        val (unrec, _served, line) = repair(badPins(name, hash = "1".repeat(64), size = e.second))
        assertNoReinstallScreen(unrec, line)
        // والأهم: الملف اللي على القرص لازم يكون بصمته = بصمة الكود بعد المحاولة.
        assertEquals("البصمة على القرص مش بصمة الكود", e.first, SafeRead.sha256(java.io.File(DataStore.dir, name)))
    }

    // ٢) الأصل مقصوص (الـpin أطول من اللي في الأصل).
    @Test fun sourceTruncatedDoesNotShowFailure() {
        val name = "quran.js"
        val e = Integrity.FILES.getValue(name)
        val (unrec, _s, line) = repair(badPins(name, size = e.second + 4096))
        assertNoReinstallScreen(unrec, line)
    }

    // ٣) الأصل ناقص من الـAPK — rc = 1.
    @Test fun sourceMissingFromApkIsOneCalmLine() {
        val name = "canary_absent_from_apk.bin"
        val pins = Integrity.FILES.toMutableMap() + (name to Pair("2".repeat(64), 1234L))
        val r = DataStore.init(ctx, pins)
        // الأصل مش موجود أصلًا: مفيش rebuild ممكن. المطلوب: ما يظهرش كـ«أعد التثبيت»،
        // والميزة اللي بتقراه هي اللي تتعطّل.
        assertTrue("ملف مش موجود في الـAPK ظهر في unrecoverable: ${r.unrecoverable}", name !in r.unrecoverable)
        val line = DataStore.userLine()
        assertTrue("رسالة إعادة تثبيت لملف مش في الـAPK: $line", line == null || !line.contains("أعد تثبيت"))
    }

    // ٤) الأصل من إصدار قديم: بصمة وحجم مختلفين (القديم أقصر عادة).
    @Test fun sourceOlderVersionDoesNotShowFailure() {
        val name = "azkar.js"
        val e = Integrity.FILES.getValue(name)
        val (unrec, _s, line) = repair(badPins(name, hash = "3".repeat(64), size = (e.second - 64).coerceAtLeast(1)))
        assertNoReinstallScreen(unrec, line)
    }

}
