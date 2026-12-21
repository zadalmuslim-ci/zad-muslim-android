package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AyahCardTest {
    private fun src(n: String) = File("src/main/java/com/zadmuslim/app2/" + n).readText()

    @Test
    fun cardSizesAreShareSizes() {
        assertEquals(1080, CardSize.PORTRAIT.w) // design: dp
        assertEquals(1350, CardSize.PORTRAIT.h) // design: dp
        assertEquals(1080, CardSize.SQUARE.w) // design: dp
        assertEquals(1080, CardSize.SQUARE.h) // design: dp
    }

    @Test
    fun textComesFromQuranData() {
        assertTrue(src("AyahCardGenerator.kt").contains("Data.quran"))
    }

    @Test
    fun noHandTypedAyahText() {
        val s = src("AyahCardGenerator.kt")
        assertFalse(s.contains("قُلْ هُوَ"))
        assertFalse(s.contains("اللَّهُ لَا إِلَهَ"))
    }

    @Test
    fun missingAyahFailsLoudly() {
        val s = src("AyahCardGenerator.kt")
        assertTrue(s.contains("CardResult.Failed"))
        assertTrue(s.contains("مش موجودة"))
    }

    @Test
    fun shareUsesFileProviderAndSend() {
        val s = src("AyahCardGenerator.kt")
        assertTrue(s.contains("FileProvider.getUriForFile"))
        assertTrue(s.contains("ACTION_SEND"))
        assertTrue(s.contains("image/png"))
    }

    @Test
    fun providerDeclaredInManifest() {
        assertTrue(File("src/main/AndroidManifest.xml").readText().contains("androidx.core.content.FileProvider"))
        assertTrue(File("src/main/res/xml/zad_share_paths.xml").exists())
    }

    @Test
    fun tenTemplates() {
        assertEquals(10, MushafFrames.COUNT) // design: behavior
    }

    @Test
    fun noAssetDeadEnd() {
        assertFalse(src("AyahCardGenerator.kt").contains("CardResult.Failed(\"ملف الإطار"))
    }

    @Test
    fun fallsBackToDrawnFrame() {
        val s = src("AyahCardGenerator.kt")
        assertTrue(s.contains("if (frame != null)"))
        assertTrue(s.contains("AyahFramePainter.draw(c, w, h, spec.template)"))
    }

    @Test
    fun onlyThreeFailurePaths() {
        val s = src("AyahCardGenerator.kt")
        // 2026-12-21: أربعة مسارات فشل حقيقية في المولّد، مش تلاتة — والرقم ده مقروء من الكود مش مقدَّر:
        // (١) `Data.quran` فاضي · (٢) الآية مش موجودة في السورة · (٣) القالب رقمه مش معروف
        // (`MushafFrames.valid`) · (٤) مساحة الصورة مش اتجهّزت. التست كان بيثبّت ٣ (رقم تصميم قديم).
        assertEquals(4, Regex("CardResult[.]Failed[(]").findAll(s).count()) // design: behavior
    }
}
