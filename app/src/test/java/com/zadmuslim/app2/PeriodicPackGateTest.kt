/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * بوابة الحزم في الفحص الدورى.
 *
 * **العيب اللي التست ده بيقفله:** `DataStore.ESSENTIAL` فيه تلات أسماء حزم، و`PeriodicCheck.runIfDue`
 * كان بيلف عليه كله وينده `DataStore.repairOne` على أي بصمة غلط. بصمة الحزمة في filesDir غلط دايمًا
 * (الحزمة بتتقري من الـAPK في مكانها)، فأول فحص دورى كان بينسخ الحزم التلاتة من الـAPK لمساحة
 * المستخدم — ٥٦٬١١٦٬٣٤٦ بايت (٥٣٫٥ ميجا) بلا سبب، على جهاز مساحته بتفرق.
 *
 * القاعدة (پاتش ٦، ولسه): الحزمة بتتحقق **في مكانها**، ومفيش مسار إصلاح بيلمسها.
 */
class PeriodicPackGateTest {

    private fun packs(): List<String> = Integrity.FILES.keys.filter { it.endsWith(".pack") }

    @Test fun thePeriodicCheckNeverCoversAPack() {
        val packs = packs()
        assertTrue("مفيش حزم في خريطة البصمات — البوابة بقت بلا معنى", packs.isNotEmpty())
        assertTrue(
            "مفيش حزمة في ESSENTIAL — التست مش بيقيس العيب اللي اتصلح",
            DataStore.ESSENTIAL.any { it.endsWith(".pack") },
        )
        for (p in packs) {
            assertFalse("الفحص الدورى لسه بيغطى الحزمة $p", PeriodicCheck.covers(p))
            assertTrue("repairOne لسه بيقبل الحزمة $p", DataStore.refusesToRepair(p))
        }
        val n = PeriodicCheck.names()
        assertTrue("names() فيه حزمة: " + n.filter { it.endsWith(".pack") }, n.none { it.endsWith(".pack") })
        assertEquals(
            "الفحص الدورى لازم يغطى الأساسى كله ما عدا الحزم",
            DataStore.ESSENTIAL.count { !it.endsWith(".pack") },
            n.size,
        )
        // الأساسى كله لازم يبقى له بصمة، وإلا صف في names() بيتبهدل بصمت.
        assertEquals("فيه أساسى مش في البصمات", n.size, n.count { it in Integrity.FILES })
    }

    /** صفر بايت مكتوب: النداء بيرجع false قبل أي قراءة أصل أو كتابة قرص. */
    @Test fun repairingAPackWritesNoBytes() {
        val tmp = Files.createTempDirectory("zad-pack-gate").toFile()
        val wasReady = DataStore.isReady()
        val saved = if (wasReady) DataStore.dir else null
        DataStore.dir = tmp
        try {
            for (p in packs()) {
                val pin = Integrity.FILES.getValue(p)
                assertFalse("repairOne رجّع نجاح للحزمة $p", DataStore.repairOne(p, pin))
                assertFalse("اتكتب ملف للحزمة $p", File(tmp, p).exists())
            }
            assertEquals("حاجة اتكتبت في مجلد البيانات", 0, tmp.listFiles()?.size ?: 0)
            assertTrue(
                "المحاولة مش مسجّلة في سجل الأعطال",
                ErrLog.snapshot().any { it.contains("refused to copy a pack") },
            )
        } finally {
            if (saved != null) DataStore.dir = saved
        }
    }
}
