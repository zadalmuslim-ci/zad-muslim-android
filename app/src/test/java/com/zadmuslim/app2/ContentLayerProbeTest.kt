/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * 2026-12-13: التست اللي بيقيس الجملة اللي ١٠٧ تست بيفشلوا بسببها — «التطبيق بيفتح المحتوى اللي بيشحنه».
 *
 * قبل كده مكانش فيه ولا تست بيسأل السؤال ده: الشاشات كانت بتقع على «تعذّر تحميل محتوى هذه الشاشة»
 * في ٦٥ من ٩٨، وكل تست كان بيفشل في مكانه الخاص، فمحدش شاف السبب الواحد. التست ده بيقيسه من فوق:
 * `Packs.init` على الشجرة المشحونة، وبعدها لازم `ready = true`.
 *
 * وبيطبع حالة الطبقة كلها في سطر واحد قابل للقراءة من اللوج: حالة الـkeyring وعدّاد المفاتيح،
 * و`ready`/`error`/`step`، وتقرير `DataStore` (المفحوص/المُصلَح/المخدوم من الأصل/داخل الـAPK/
 * غير القابل للإصلاح/المصدر الناقص). الرقم اللي بيتطبع هنا هو اللي بيقول أي قسم بعده بيتقاس على إيه.
 *
 * مش بيعدّي بالسكوت: `ready` شرط. ولو الـkeyring ما فتحش، الرسالة بتسمّي حالته وعدّاده.
 */
@RunWith(RobolectricTestRunner::class)
class ContentLayerProbeTest {

    @Test fun theAppOpensTheContentItShips() {
        val ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)

        KeyRing.load(ctx)
        println("CONTENT_PROBE keyring state=${KeyRing.state} count=${KeyRing.count}")

        Packs.init(ctx)
        println("CONTENT_PROBE packs ready=${Packs.ready} error=${Packs.error} step=${Packs.step}")

        val r = DataStore.init(ctx)
        println(
            "CONTENT_PROBE datastore checked=${r.checked} restored=${r.restored.size} served=${r.servedFromOriginal.size}" +
                " inApk=${r.inApk.size} deferred=${r.deferred.size} pinMismatch=${r.pinMismatch.take(5)}" +
                " sourceMissing=${r.sourceMissing.take(5)} unrecoverable=${r.unrecoverable.take(5)}"
        )

        assertTrue(
            "التطبيق لازم يفتح المحتوى اللي بيشحنه — ready=${Packs.ready} error=${Packs.error} " +
                "step=${Packs.step} keyring=${KeyRing.state} deks=${KeyRing.count}",
            Packs.ready
        )
    }
}
