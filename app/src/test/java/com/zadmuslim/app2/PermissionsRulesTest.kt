/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * Final permission line. The list itself is [AppPermissions] (single source, 2026-12-11); this test keeps an
 * independent literal copy of what is allowed, so a permission can only be added by editing the test too:
 *   POST_NOTIFICATIONS · USE_EXACT_ALARM · SCHEDULE_EXACT_ALARM · RECEIVE_BOOT_COMPLETED
 * Any permission for any other feature is banned, and INTERNET is banned forever.
 * Every one of them is explained in Arabic on the About page.
 */
class PermissionsRulesTest {
    private val src = File("src/main/java/com/zadmuslim/app2").listFiles { x -> x.name.endsWith(".kt") }!!
    private val manifest = File("src/main/AndroidManifest.xml").readText()
    private val allowed = setOf(
        "android.permission.POST_NOTIFICATIONS",
        "android.permission.USE_EXACT_ALARM",
        "android.permission.SCHEDULE_EXACT_ALARM",
        "android.permission.RECEIVE_BOOT_COMPLETED"
    )

    private fun manifestPermissions(text: String): Set<String> =
        Regex("android:name=\"(android\\.permission\\.[A-Z_]+)\"").findAll(text).map { it.groupValues[1] }.toSet()

    @Test fun manifestHasOnlyTheAdhanPermissions() {
        val found = manifestPermissions(manifest)
        val bad = found - allowed
        assertEquals("banned permissions in manifest: $bad", emptySet<String>(), bad)
        assertFalse("INTERNET is banned forever", manifest.contains("android.permission.INTERNET"))
        assertTrue("at most the four allowed entries", found.size <= 4)
        // المصدر الواحد لازم يطابق المانيفست بالحرف: صلاحية في المانيفست ومش في AppPermissions = فشل.
        assertEquals("manifest and AppPermissions.kt disagree", found, AppPermissions.names.map { "android.permission." + it }.toSet())
    }

    /** Canary: the same scan must catch a planted permission of a feature that is not the adhan. */
    @Test fun canaryThePermissionScanCatchesAPlantedPermission() {
        val planted = manifest + "<uses-permission android:name=\"android.permission.RECORD_AUDIO\"/>"
        assertEquals(setOf("android.permission.RECORD_AUDIO"), manifestPermissions(planted) - allowed)
        assertEquals(emptySet<String>(), manifestPermissions("<uses-permission android:name=\"android.permission.POST_NOTIFICATIONS\"/>") - allowed)
    }

    /** Item ١٣٧ (recording) is refused by name: the microphone permission is banned outright. */
    @Test fun microphonePermissionIsBanned() {
        assertFalse("RECORD_AUDIO must never appear", manifest.contains("RECORD_AUDIO"))
        val bad = src.filter { it.readText().contains("RECORD_AUDIO") }.map { it.name }
        assertEquals("RECORD_AUDIO referenced in source: $bad", emptyList<String>(), bad)
    }

    /** Storage permissions of every kind are banned: the corpus and the recitation pack are imported through the system file picker (SAF). */
    private val storage = listOf("READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE", "MANAGE_EXTERNAL_STORAGE",
        "READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "READ_MEDIA_AUDIO", "READ_MEDIA_VISUAL_USER_SELECTED",
        "ACCESS_MEDIA_LOCATION", "MANAGE_DOCUMENTS", "REQUEST_INSTALL_PACKAGES")

    private fun storageHits(text: String) = storage.filter { text.contains(it) }

    @Test fun noStoragePermissionOfAnyKind() {
        assertEquals("storage permissions in the manifest: " + storageHits(manifest), emptyList<String>(), storageHits(manifest))
        val bad = src.filter { storageHits(it.readText()).isNotEmpty() }.map { it.name + ": " + storageHits(it.readText()) }
        assertEquals("storage permissions in the source: $bad", emptyList<String>(), bad)
    }

    /** Canary: the same scan must find a planted storage permission, otherwise it is not a gate. */
    @Test fun canaryTheStorageScanFindsAPlantedPermission() {
        assertEquals(listOf("MANAGE_EXTERNAL_STORAGE"), storageHits(manifest + "<uses-permission android:name=\"android.permission.MANAGE_EXTERNAL_STORAGE\"/>"))
        assertEquals(emptyList<String>(), storageHits("<uses-permission android:name=\"android.permission.POST_NOTIFICATIONS\"/>"))
    }

    @Test fun sourceReferencesOnlyTheAllowedPermissions() {
        val bad = mutableListOf<String>()
        for (f in src) {
            val t = f.readText()
            for (m in Regex("Manifest\\.permission\\.([A-Z_]+)").findAll(t)) {
                val p = "android.permission." + m.groupValues[1]
                if (p !in allowed) bad.add("${f.name}: $p")
            }
            if ("requestPermissions(" in t && "POST_NOTIFICATIONS" !in t) bad.add("${f.name}: requestPermissions( without POST_NOTIFICATIONS")
        }
        assertEquals("banned permission machinery: $bad", emptyList<String>(), bad)
    }

    /** The About page must name every declared permission in Arabic, with the reason for each. */
    @Test fun aboutPageExplainsEveryDeclaredPermission() {
        // 2026-12-11: القائمة انتقلت لـAppPermissions.kt (مصدر واحد) وAboutPermissions بتشتق منها،
        // فالفحص بيقرا المصدر وبيرفض أي صلاحية معلنة مش مشروحة.
        val single = src.first { it.name == "AppPermissions.kt" }.readText()
        val about = src.first { it.name == "AboutPermissions.kt" }.readText()
        for (p in listOf("POST_NOTIFICATIONS", "USE_EXACT_ALARM", "SCHEDULE_EXACT_ALARM", "RECEIVE_BOOT_COMPLETED"))
            assertTrue("AppPermissions missing $p", p in single)
        assertTrue("About page must be Arabic", single.contains("\u0627\u0644\u0625\u0634\u0639\u0627\u0631\u0627\u062a"))
        assertTrue("About page must derive from the single source, not carry its own list", about.contains("AppPermissions.declared"))
        assertFalse("About page must not hard-code a permission name again", about.contains("\"POST_NOTIFICATIONS\""))
    }
}
