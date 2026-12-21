/* © زاد المسلم · 2026 — ملف تشخيصي مؤقت (فرع قياس، مش للدمج). */
package com.zadmuslim.app2

import android.graphics.Bitmap
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * يرسم كارت آية البقرة ٢٨٢ (أطول آية) ويكتب الـPNG على القرص عشان العين تشوفه.
 * مش بيتحقق من أي حاجة — بيطلّع صورة. الحكم على الصورة نفسها.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33])
class AyahCardShotTest {

    @Test
    fun shot() {
        val ctx = RuntimeEnvironment.getApplication()
        if (Data.quran.isEmpty()) {
            Data.quran = zadcore.Quran.parse(AssetIo.open(ctx, "quran.js").bufferedReader().use { it.readText() })
        }
        val r = AyahCardGenerator.render(ctx, AyahCardSpec(surah = 2, ayah = 282))
        val ok = r as? CardResult.Ok ?: error("render failed: " + ((r as? CardResult.Failed)?.reason ?: "?"))
        val b: Bitmap = ok.bitmap
        val out = File("build/test-out")
        out.mkdirs()
        File(out, "ayah_card_2_282.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT ayah_card_2_282 " + b.width + "x" + b.height + " -> " + File(out, "ayah_card_2_282.png").absolutePath)
    }
}
