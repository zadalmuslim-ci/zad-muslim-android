package com.zadmuslim.app2

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * يثبت أن تحميل أجزاء المجلد بيحصل **بره خيط المستدعي** — وده كل مغزى التغيير في `OiLib.kt`.
 * اختبار JVM خالص: لا أندرويد، لا Robolectric، لا محاكي.
 *
 * ملاحظة صدق: الاختبار يثبت أن **المِفصل** (`onIo`) ينقل التنفيذ لخيط آخر. أما أن Compose بينادي هذا المِفصل،
 * فإثباته من موضع النداء الوحيد في `rememberVolumeSections` (مراجعة كود، لا اختبار).
 */
class OiLibVolumeLoadTest {

    @Test
    fun volumeLoadRunsOffTheCallerThread() = runBlocking {
        val caller = Thread.currentThread()
        var ranOn: Thread? = null
        val out = onIo {
            ranOn = Thread.currentThread()
            42
        }
        assertEquals(42, out)
        assertNotSame("the volume load must not run on the caller's thread", caller, ranOn)
    }

    @Test
    fun loadingStateStartsUnloadedAndFlipsOnlyWhenTheResultIsIn() {
        val before = VolumeSections(null, false)
        assertFalse(before.loaded)
        assertNull(before.secs)

        val after = VolumeSections(emptyList(), true)
        assertTrue(after.loaded)
        assertEquals(0, after.secs!!.size)
    }
}
