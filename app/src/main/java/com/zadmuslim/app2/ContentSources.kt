/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import com.zadmuslim.content.Content
import com.zadmuslim.content.CorpusSource
import com.zadmuslim.content.Origin
import com.zadmuslim.content.PackSource

/**
 * The one place that tells Content where bytes can come from, in the order the old per-screen lookups used: the four
 * bundled packs, then the APK assets, then the imported corpus. The pack readers are asked for by reference, so a pack
 * opened or replaced after this call is still seen, and a test that sets BookPack.reader by hand needs no setup here.
 */
internal object ContentSources {
    fun install(ctx: Context) {
        synchronized(this) {
            if (!Content.isEmpty) return
            Content.register(PackSource({ BookPack.gapReader }, Origin.APK))
            Content.register(PackSource({ BookPack.volReader }, Origin.APK))
            Content.register(PackSource({ BookPack.reader }, Origin.APK))
            Content.register(PackSource({ BookPack.newReader }, Origin.APK))
            Content.register(PackSource({ BookPack.fatawaReader }, Origin.APK))
            Content.register(AssetSource(ctx))
            Content.register(CorpusSource({ BookPack.corpusReader }))
        }
    }
}
