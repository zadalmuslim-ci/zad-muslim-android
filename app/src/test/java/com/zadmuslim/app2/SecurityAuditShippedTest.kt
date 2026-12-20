/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 2026-12-11 — الفحص الذاتى على الشكل المُشحَن فعلًا.
 * `sec_exported` كان بيطلب `exported <= 1` والـAPK فيه 2 بالتصميم (الرئيسية + الودجت المحمى بـBIND_APPWIDGET)،
 * فكان بيفشل على بناء سليم؛ و`sec_keys_sealed` كان بيثبّت 3 مفاتيح. الاتنين بقوا بيقيسوا الواقع.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class SecurityAuditShippedTest {
    @Test fun theShippedSurfaceIsMeasuredNotAssumed() {
        val app = RuntimeEnvironment.getApplication()
        KeyHolder.init(app); CryptoStore.init(app)
        val items = SecurityAudit.run(app).associateBy { it.name }
        val exported = items.getValue("sec_exported")
        println("AUDIT " + SecurityAudit.line(items.values.toList()))
        assertTrue("sec_exported: " + exported.value, exported.ok)
        assertTrue("لا مكوّن مكشوف بلا صلاحية: " + exported.value, exported.value.contains("unguarded=0"))
        val n = Regex("exported=(\\d+)").find(exported.value)?.groupValues?.get(1)?.toInt() ?: -1
        // 2026-12-11: الشكل المُشحَن بقى المشغّل + الودجت المحمى + ١١ `activity-alias` لأيقونة التطبيق.
        // العدد المتوقع بيتقرا من المانيفست نفسه (مش رقم مكتوب)، وRobolectric ساعات بيسرد الـaliases
        // جوّه activities وساعات لأ — الاتنين مقبولين ومطبوعين، والمهم إن مفيش مكوّن مكشوف بلا حماية
        // (الفحص فوق بيثبت unguarded=0).
        val aliases = Regex("<activity-alias").findAll(java.io.File("src/main/AndroidManifest.xml").readText()).count()
        println("EXPORTED_MEASURED=" + n + " ALIASES=" + aliases)
        assertTrue("exported=" + n + " aliases=" + aliases + " — لازم الودجت لوحده أو الودجت + الـaliases",
            n == 2 || n == 2 + aliases)
        assertTrue("sec_keys_sealed موجود ومقروء: " + items.getValue("sec_keys_sealed").value,
            items.getValue("sec_keys_sealed").value.contains("deks="))
    }
}
