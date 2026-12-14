package com.zadmuslim.app2

import zadcore.ReadFail

import java.io.File

/**
 * عدّاد الإقلاعات غير المكتملة — المحور ٣ من المصلح الذاتى (2026-12-12).
 *
 * الإقلاع بيزوّد العدّاد أول سطر، والشاشة الرئيسية لما تظهر فعلًا بتصفّره.
 * إقلاعين ورا بعض من غير وصول للشاشة الرئيسية ⇒ وضع أمان تلقائى.
 *
 * **العدّاد التالف = صفر، يعنى مفيش وضع أمان.** العدّاد مساعد تعافٍ مش حدّ
 * أمان: لو خلّينا ملف تالف صغير يقفل التطبيق على مستخدم سليم، نكون صنعنا
 * العطل اللى بنعالجه. الأمان هنا اتجاه واحد — ما نقفلش غلط.
 *
 * نسختان على القرص (`boot_counter.txt` و`boot_counter.bak`): الملف الواحد
 * ممكن يتقطع فى نص الكتابة، والقراءة بتاخد الأساسى لو رقم سليم وإلا الاحتياطى.
 * ولو الاتنين تالفين ⇒ صفر.
 */
object BootCounter {
    const val NAME = "boot_counter.txt"
    const val BAK = "boot_counter.bak"

    /** إقلاعان غير مكتملين ورا بعض ⇒ وضع آمن. */
    const val LIMIT = 2
    private const val MAX_VALUE = 999

    private var dir: File? = null

    fun attach(d: File) { dir = d }

    fun read(): Int {
        val d = dir ?: return 0
        num(File(d, NAME))?.let { return it }
        return num(File(d, BAK)) ?: 0
    }

    private fun num(f: File): Int? = try {
        if (!f.isFile || f.length() > 16L) null
        else f.readText().trim().toIntOrNull()?.takeIf { it in 0..MAX_VALUE }
    } catch (t: Throwable) {
        // OK_SWALLOWED: عدّاد الإقلاع رقم داخلي مايتعرضش ومالوش خطوة للمستخدم —
        // قرار main 2026-12-14: «مش رسالة أصلًا». السبب في السجل بس، ومابيتعدّش في عدّاد القراءات الفاشلة.
        ErrLog.log("BOOT", "counter unreadable: " + f.name + " " + t.javaClass.simpleName)
        null
    }

    private fun put(n: Int): Boolean {
        val d = dir ?: return false
        val v = n.coerceIn(0, MAX_VALUE).toString()
        // 2026-12-13: النتيجة كانت بتتبلع — عداد الإقلاع كان ممكن يفضل صفر بلا ما حد يعرف.
        // AtomicIo مش بيمر على `CryptoStore.commit`، فالفشل هنا مش بيتعدّ في مكان تاني.
        var ok = false
        for (name in arrayOf(NAME, BAK)) {
            if (Guard.safe("boot-count-write", false) { AtomicIo.writeText(File(d, name), v); true }) ok = true
        }
        if (!ok) WriteFaults.fail("boot-count")
        return ok
    }

    /**
     * أول سطر فى `onCreate`: الزيادة بتحصل **قبل** أى شغل ممكن يرمى. لو حصل
     * استثناء بعد الزيادة وقبل [done]، العدّاد بيفضل مزوّد — وده بالظبط اللى
     * بيخلّى الحلقة تتلقط.
     * بيرجّع true لو دخلنا وضع أمان.
     */
    fun begin(): Boolean {
        if (SafeMode.on) { put(0); return false }   // وضع آمن شغّال بالفعل: مفيش دخول تانى ولا عدّ
        val n = read() + 1
        put(n)
        if (n < LIMIT) return false
        SafeMode.enter("BOOT_LOOP " + n)
        put(0)                                      // ما نفضلش نعدّ وإحنا فى الوضع الآمن أصلًا
        return true
    }

    /** الشاشة الرئيسية ظهرت فعلًا (التركيب، مش مجرد انتهاء التحميل). */
    fun done() { if (read() != 0) put(0) }

    /** زرار «حاول التشغيل الكامل»: صفّر العدّاد واطلع من الوضع الآمن. */
    fun retry() { put(0); SafeMode.reset() }

    internal fun forgetForTest() { dir = null }
}
