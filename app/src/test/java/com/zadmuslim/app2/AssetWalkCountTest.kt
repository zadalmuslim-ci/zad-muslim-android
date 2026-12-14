/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 2026-12-14 — الفرق بين «الأصل مش موجود» و«الـAssetManager مش شايف حاجة».
 *
 * `AssetSource.walk` بيسرد `ctx.assets.list("")` مرة واحدة، وأي فشل بيتسجّل في `walkFault`.
 * لو السرد رجّع **صفر** اسم، فكل `has()` بترجّع false، وكل تست محتوى بيفشل **لسبب بيئي مش عيب كود**.
 * التست ده بيطبع **الرقم** والسبب، ويفشل بصفر — فالفرق بيتقال بسطر مقيس مش بتخمين.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class AssetWalkCountTest {

    @Test
    fun theAssetWalkSeesTheShippedTree() {
        val src = AssetSource(RuntimeEnvironment.getApplication())
        val n = src.nameCount
        println("ASSET_WALK names=$n fault=${src.walkFault}")
        assertTrue(
            "السرد شاف $n اسم أصل — صفر معناه الـAssetManager مش شايف الأصول (بيئة مش كود). " +
                "walkFault=${src.walkFault}",
            n > 0,
        )
    }
}
