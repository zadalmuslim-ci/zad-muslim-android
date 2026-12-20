/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * The shipped search manifest carries fewer shards than the catalogue knows about (19 keys, not the full set).
 * A manifest with 19 keys must be read as it is, not treated as truncated and not rejected.
 *
 * The fake file uses the same envelope the real one has: DataJs.parse looks for `DB.search_manifest=` and parses
 * the JSON that follows it.
 */
class KBankManifest19Test {

    @Test fun aManifestWithNineteenKeysIsReadAsItIs() {
        val saved = BookPack.assetLoader
        try {
            val keys = (1..19).map { "sh$it" }
            val order = keys.joinToString(",") { "\"$it\"" }
            // FIXTURE DEFECT, not an app defect: this used to build `"sh1":{"n":sh1}` — a bare identifier as a
            // value, which is not JSON, so Json rejected it (measured: JsonError "unexpected 's' at 156") and the
            // test reported the app as broken. The value is the index now. The assertions below are unchanged.
            val shards = keys.mapIndexed { i, k -> "\"$k\":{\"n\":${i + 1}}" }.joinToString(",")
            val js = "DB.search_manifest={\"order\":[$order],\"shards\":{$shards}}"
            BookPack.assetLoader = { p -> if (p == "data/search/manifest.js") js else null }

            val m = KBank.manifest()
            assertNotNull("a 19-key manifest must be read, not rejected", m)
            assertEquals("every key in the manifest must survive the read", 19, m!!.order.size)
            assertEquals("sh1", m.order.first())
            assertEquals("sh19", m.order.last())
        } finally {
            BookPack.assetLoader = saved
        }
    }
}
