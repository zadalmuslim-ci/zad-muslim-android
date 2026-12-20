/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * وضع الورق في شاشة القراءة — كريمي · برشمان · ليلي.
 *
 * **مفيش نظام ألوان جديد:** كل لون هنا متولّد من [Theme22Material.active] نفسه — أرضية السمة ممزوجة
 * بالبياض لنسبتين مختلفتين (كريمي/برشمان)، والليلي هو أرضية السمة زي ما هي. والحبر بيتحسب بـ
 * [Themes22.inkOn] (بحث ثنائي ٢٤ خطوة) بحد ٤٫٥:١ على الورقة الناتجة، مش باختيار أبيض/أسود بالعين.
 *
 * **الوضع ده لشاشة القراءة بس:** الحالة بتتقرا جوه [ModeReader]، ومفيش أي أثر على باقي التطبيق.
 *
 * **الليل مش وضع عرض:** وضع «ليلي» اتشال من [DisplayModes] عشان ميبقاش فيه معنيين لكلمة واحدة،
 * وأي جهاز محفوظ عنده `viewmode=night` بيترحّل في [DisplayModes.read] لـ`Page` + `papertone=night`.
 */
object PaperTone {

    enum class Tone(val id: String, val label: String) {
        CREAM("cream", "كريمي"),
        PARCHMENT("parchment", "برشمان"),
        NIGHT("night", "ليلي"),
    }

    val ALL = Tone.values().toList()

    fun byId(id: String): Tone = ALL.firstOrNull { it.id == id } ?: Tone.CREAM

    fun read(): Tone = Guard.safe("papertone-read", Tone.CREAM) {
        byId(CryptoStore.read(KEY)?.let { String(it) } ?: "")
    }

    /**
     * 2026-12-12 (`READER-PAPERTONE-UNWIRED`): الوضع كان بيتقرا ومش بيتغيّر — مفيش زرار بيكتبه،
     * فاللي كان مختار «ليلي» فقد اختياره. `current` حالة Compose عشان الشاشة تتحدّث لحظة الضغط،
     * و[set] بيكتب على القرص كمان.
     */
    var current by androidx.compose.runtime.mutableStateOf(read())
        private set

    /** بعد ما المخزن يبقى جاهز: يعيد القراءة من القرص (الترحيل من `viewmode=night` بيمرّ من هنا). */
    fun refresh() {
        val r = read()
        if (r != current) current = r
    }

    /**
     * 2026-12-13 (`PAPERTONE-FALSE-SUCCESS`): [set] كان بيبدأ بتغيير [current] وبعدها بينادي [write]
     * ويرمي نتيجتها. لو الكتابة فشلت، الشاشة كانت بتفضل مبيّنة اختيار مش محفوظ ومحدش يعرف —
     * نجاح كاذب بالحرف. دلوقتي [write] بترجّع `Boolean`، و[set] بتتحقق منها: فشلت ⇒ [current] ترجع
     * للحالة القديمة، وسطر في السجل باسم المفتاح. والاختيار اللي على الشاشة يبقى هو المحفوظ.
     */
    fun set(t: Tone, writer: (Tone) -> Boolean = ::write): Boolean {
        val prev = current
        current = t
        val ok = writer(t)
        if (!ok) {
            current = prev
            ErrLog.log("ERR", "papertone-set NOT-SAVED key=$KEY tone=${t.id} kept=${prev.id}")
        }
        return ok
    }

    /**
     * الكتابة متزامنة عن قصد — نفس سبب [DisplayModes.write]: الاختيار بايتات قليلة، والاختيار اللي
     * بيضيع لو العملية اتقتلت أسوأ من كتابة قصيرة على خيط IO.
     */
    // WRITE-NOW-CAP: 32
    fun write(t: Tone): Boolean =
        Guard.safe("papertone-write", false) { CryptoStore.writeNow(KEY, t.id.toByteArray()) }

    private const val KEY = "papertone"

    /** نسبة مزج أرضية السمة بالبياض: كريمي أفتح، برشمان أعمق شوية. الليلي صفر. */
    /**
     * حد الحبر ٤٫٦ مش ٤٫٥ (قرار المالك ٢٠٢٦-١٢-١٢): البحث الثنائي بيوقف عند الحد بالظبط، فأي تغيير في
     * الفونت أو الوزن بياكل الهامش. ٠٫١ فوق الحد بيضمن إن الرقم المقيس يفضل فوق ٤٫٥ بعد التغيير.
     */
    private const val INK_MIN = 4.6
    private const val CREAM_MIX = 0.90f
    private const val PARCHMENT_MIX = 0.78f

    /**
     * لون الورقة. [fallback] هو أرضية الشاشة الحالية (من لوحة الاتجاه) وبيستخدم لو الثيم مش متاح.
     */
    fun paper(tone: Tone, fallback: Color): Color = Guard.safe("papertone-paper", fallback) {
        hex(paperHex(Theme22Material.active(), tone))
    }

    /** الحبر على الورقة: بحد [INK_MIN] محسوب، ومش اختيار لون ثابت. */
    fun ink(tone: Tone, fallback: Color): Color = Guard.safe("papertone-ink", fallback) {
        hex(inkHex(Theme22Material.active(), tone))
    }

    /**
     * نفس الحساب لكن على **سمة محدّدة** — للاختبار على الـ٣٧ سمة. الدالتين اللي فوق بيلفّوا على
     * [Theme22Material.active]، وده مش كافي لتست يثبت إن الوضع مقروء على كل سمة.
     */
    fun paperHex(t: Themes22.Theme22, tone: Tone): String = when (tone) {
        Tone.CREAM -> blendHex(t.background, CREAM_MIX)
        Tone.PARCHMENT -> blendHex(t.background, PARCHMENT_MIX)
        Tone.NIGHT -> t.background
    }

    fun inkHex(t: Themes22.Theme22, tone: Tone): String =
        Themes22.inkOn(t.text, paperHex(t, tone), INK_MIN)

    /** مزج لون hex بالبياض بنسبة [amount]، وإرجاع hex — عشان التباين يتحسب على نفس القيمة المعروضة. */
    private fun blendHex(hexColor: String, amount: Float): String {
        val c = android.graphics.Color.parseColor(hexColor)
        val r = (android.graphics.Color.red(c) + (255 - android.graphics.Color.red(c)) * amount).toInt()
        val g = (android.graphics.Color.green(c) + (255 - android.graphics.Color.green(c)) * amount).toInt()
        val b = (android.graphics.Color.blue(c) + (255 - android.graphics.Color.blue(c)) * amount).toInt()
        return String.format("#%02X%02X%02X", r, g, b)
    }

    private fun hex(h: String): Color = Color(android.graphics.Color.parseColor(h))
}
