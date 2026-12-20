/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.Activity
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2026-12-13 (سقوط مقيس في مصفوفة الـEmulator · جوب API 34):
 *   java.lang.RuntimeException: Unable to start activity … MainActivity:
 *     java.lang.IllegalStateException: window.peekDecorView() is null:
 *     JankStats can only be created with a Window that has a non-null DecorView
 * يعني التطبيق كان بيسقط وهو بيفتح، والمصفوفة سجّلته «نجاح».
 *
 * اللي البوابة دي بتقيسه: `PerfJank.attach` على نافذة **لسه بلا DecorView** (زي `onCreate`)
 * ما بترميش، وبترجّع بأمان. من غير الحارس ده، أي نداء قبل تركيب الديكور بيسقّط النشاط.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class PerfJankAttachTest {

    @Test
    fun attachBeforeDecorViewDoesNotThrow() {
        val a = Robolectric.buildActivity(Activity::class.java).create().get()
        assertTrue("الديكور المفروض لسه مش موجود بعد create()", a.window.peekDecorView() == null)
        // ده النداء اللي كان بيرمي IllegalStateException ويسقّط MainActivity
        PerfJank.attach(a)
        PerfJank.attach(a) // والتاني كمان آمن (مفيش تسريب ولا استثناء)
        PerfJank.detach()
    }
}
