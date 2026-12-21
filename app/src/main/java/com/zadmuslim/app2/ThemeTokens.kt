package com.zadmuslim.app2

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * عرض الأرقام — مسار واحد للتطبيق كله.
 *
 * قبل كده كان فيه خمس تعريفات متفرقة (`arDigits` في ٤ ملفات و`arabicDigits` في ملف خامس)،
 * وكل واحدة بتعمل التحويل بطريقتها. النتيجة إن نفس الرقم كان بيطلع عربي في شاشة ولاتيني في
 * شاشة تانية. الملف ده هو المصدر الوحيد: كل شاشة بتنادي [num] ومش بتعمل تحويل بنفسها.
 *
 * الإعداد تلات قيم محفوظة في [CryptoStore] بمفتاح `digits`:
 * - `auto` (الافتراضي): عربي، إلا لو المتصل قال المقاس وكان أكبر من [LATIN_ABOVE_SP].
 * - `ar`: عربي-هندي دايمًا.
 * - `lat`: لاتيني دايمًا.
 *
 * [mode] حالة Compose، فتغيير الإعداد من شاشة الإعدادات بيعيد رسم كل الشاشات فورًا.
 *
 * ده تنسيق عرض بس: مفيش أي نص أو رقم محتوى بيتغيّر هنا.
 */
object Digits {

    /**
     * حد المقاس: فوقه لاتيني، وعنده وتحت عربي-هندي (٢٤ نفسها عربي، القاعدة «أكبر من ٢٤»).
     * القاعدة دي كانت في [SkinC] وانتقلت هنا جوّه الدالة، مش عند المستدعي.
     */
    const val LATIN_ABOVE_SP = 24f

    const val AUTO = "auto"
    const val AR = "ar"
    const val LAT = "lat"

    private const val KEY = "digits"
    private const val AR_DIGITS = "\u0660\u0661\u0662\u0663\u0664\u0665\u0666\u0667\u0668\u0669"

    /** القيمة الحالية. بتتقرأ من Compose فبتعمل recompose لما تتغيّر. */
    var mode by mutableStateOf(AUTO)
        private set

    /** بتتنادى مرة عند الإقلاع بعد [CryptoStore.init]. أي قيمة مش معروفة بترجع لـ`auto`. */
    fun init() {
        val saved = runCatching { CryptoStore.read(KEY)?.let { String(it) } }.getOrNull()
        mode = when (saved) {
            AR, LAT, AUTO -> saved
            else -> AUTO
        }
    }

    /** تغيير الإعداد وحفظه. القيمة الغلط بتترمي من غير ما تلمس المحفوظ. */
    fun set(m: String) {
        val v = when (m) {
            AR, LAT, AUTO -> m
            else -> return
        }
        mode = v
        runCatching { CryptoStore.writeAsync(KEY, v.toByteArray()) }
    }

    /** لاتيني ← عربي-هندي. */
    fun arabic(s: String): String {
        var out = s
        for (i in 0..9) out = out.replace('0' + i, AR_DIGITS[i])
        return out
    }

    /** عربي-هندي ← لاتيني. */
    fun latin(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) {
            val i = AR_DIGITS.indexOf(c)
            if (i >= 0) sb.append('0' + i) else sb.append(c)
        }
        return sb.toString()
    }

    /** نص فيه أرقام: بيتحوّل حسب الإعداد. */
    fun num(s: String): String = if (mode == LAT) latin(s) else arabic(s)

    /** رقم للعرض. */
    fun num(n: Int): String = num(n.toString())

    fun num(n: Long): String = num(n.toString())

    fun num(n: Double): String = num(n.toString())

    fun num(f: Float): String = num(f.toString())

    /**
     * رقم والمقاس اللي هيتعرض بيه. في `auto` بس القاعدة بتشتغل:
     * فوق [LATIN_ABOVE_SP] لاتيني، وإلا عربي-هندي.
     */
    fun num(n: Int, sizeSp: Float): String = when (mode) {
        LAT -> n.toString()
        AR -> arabic(n.toString())
        else -> if (sizeSp > LATIN_ABOVE_SP) n.toString() else arabic(n.toString())
    }
}
