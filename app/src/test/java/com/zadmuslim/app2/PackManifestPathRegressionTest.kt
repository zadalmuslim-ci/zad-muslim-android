/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2
import org.junit.Test
import org.junit.Assert.*
import java.io.File
class PackManifestPathRegressionTest {
    @Test fun extractedAndOpenedManifestUseTheSameCanonicalName() {
        val dir = createTempDir(prefix="zad-manifest-")
        try {
            for (pack in listOf("zadlib_apk.pack", "zadlib_vol2.pack", "gap252.pack", "oi_new6.pack")) {
                val written = File(dir, Packs.extractedManifestName(pack))
                written.writeText("manifest fixture")
                val opened = File(dir, Packs.extractedManifestName(File(dir, pack).name))
                assertTrue(opened.isFile)
                assertEquals(pack.removeSuffix(".pack")+".manifest", opened.name)
            }
        } finally { dir.deleteRecursively() }
    }
}
