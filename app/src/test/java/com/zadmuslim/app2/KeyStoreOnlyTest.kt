/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * V6: the key lives in the Android Keystore only.
 * No key file on disk, and a Keystore failure is read-only, blocks every write, and is visible in «فحص شامل».
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
class KeyStoreOnlyTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var app: android.content.Context

    @Before fun setUp() { app = RuntimeEnvironment.getApplication(); App.forget(); App.boot(app) }
    @After fun tearDown() { KeyHolder.resetAfterTest() }

    private fun keyFiles(): List<String> = (app.filesDir.listFiles() ?: emptyArray()).map { it.name }.filter { "softkey" in it.lowercase() || it.equals("keys", true) }

    @Test fun noKeyFileIsEverWrittenAndTheSoftwareKeyStaysInMemory() {
        KeyHolder.init(app)
        assertFalse("a .softkey file was created", File(app.filesDir, ".softkey").exists())
        assertTrue("key-looking files: ${keyFiles()}", keyFiles().isEmpty())
        val before = (app.filesDir.listFiles() ?: emptyArray()).map { it.name }.sorted()
        val k = SoftKeys()
        val plain = "zad".toByteArray()
        assertArrayEquals(plain, k.decrypt(k.encrypt(plain)))
        assertEquals("HmacSHA256 must give 32 bytes", 32, k.hmac(plain).size)
        assertEquals("a software key wrote to disk", before, (app.filesDir.listFiles() ?: emptyArray()).map { it.name }.sorted())
        // the manifest is what keeps those bytes on the phone
        val flags = app.applicationInfo.flags
        assertTrue("allowBackup must be false in the manifest", (flags and android.content.pm.ApplicationInfo.FLAG_ALLOW_BACKUP) == 0)
    }

    @Test fun keystoreFailureIsReadOnlyVisibleAndBlocksEveryPreferenceWrite() {
        KeyHolder.simulateKeystoreFailure()
        assertTrue(KeyHolder.readOnly)
        assertEquals("المفتاح غير متاح — التفضيلات للقراءة فقط", KeyHolder.why)
        val state = File(app.filesDir, "enc/state")
        val before = if (state.exists()) state.readBytes() else ByteArray(0)
        assertEquals(KeyHolder.why, Store.addBookmark(5))
        Store.setResume(3, 4)
        assertNull(Store.resume[3])
        assertArrayEquals("a read-only key still wrote state", before, if (state.exists()) state.readBytes() else ByteArray(0))
        // on the screen, not only in the log
        rule.setContent { MaterialTheme { SelfCheckScreen() } }
        rule.onNodeWithTag("keys_readonly").assertIsDisplayed()
    }
}
