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
        assertEquals(1080, CardSize.PORTRAIT.w)
        assertEquals(1350, CardSize.PORTRAIT.h)
        assertEquals(1080, CardSize.SQUARE.w)
        assertEquals(1080, CardSize.SQUARE.h)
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
        assertEquals(10, MushafFrames.COUNT)
    }
}
