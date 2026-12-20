/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Test
import zadcore.DataJs
import zadcore.Hijri

/**
 * 2026-12-12 (مسحة): `Data.hij` كان `lateinit` وبيتظبط بس لو `hijri.js` اتقرا. `startLoad` بتحط
 * `ready=true` حتى لما ملف واحد يفشل، فشاشة «التاريخ» كانت بتقرا `Data.hij` مباشرة ⇒
 * `UninitializedPropertyAccessException`. التست ده بيثبّت إن غياب الجدول بقى **سطر** مش انهيار،
 * وإن الحالتين (مفيش جدول / تاريخ بره المدى) لسه منفصلتين.
 */
class HijriLabelTest {

    private val shipped by lazy { Hijri.table(DataJs.parse(TestPaths.asset("hijri.js").readText(), "umalqura")) }

    @Test fun aMissingTableSaysUnavailableAndDoesNotThrow() {
        assertEquals(HijriLabel.UNAVAILABLE, HijriLabel.of(null, 1448, 1, 1))
    }

    @Test fun theShippedTableStillGivesTheSameDate() {
        // ١٦ يونيو ٢٠٢٦ = ١ محرم ١٤٤٨ (مثبت في HijriOffsetTest بنفس الجدول المشحون).
        assertEquals("1 محرم 1448 هـ", HijriLabel.of(shipped, 2026, 6, 16))
    }

    @Test fun aDateBeforeTheTableIsOutOfRangeNotUnavailable() {
        assertEquals(HijriLabel.OUT_OF_RANGE, HijriLabel.of(shipped, 1990, 1, 1))
    }
}
