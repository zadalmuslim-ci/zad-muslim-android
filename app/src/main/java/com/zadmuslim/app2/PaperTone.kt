/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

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
 * **الليل مش وضع عرض:** `Mode.Night` اتشال من [DisplayModes] عشان ميبقاش فيه معنيين لكلمة واحدة،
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
     * الكتابة متزامنة عن قصد — نفس سبب [DisplayModes.write]: الاختيار بايتات قليلة، والاختيار اللي
     * بيضيع لو العملية اتقتلت أسوأ من كتابة قصيرة على خيط IO.
     */
    // WRITE-NOW-CAP: 32
    fun write(t: Tone) {
        Guard.safe("papertone-write", false) { CryptoStore.writeNow(KEY, t.id.toByteArray()) }
    }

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
        val t = Theme22Material.active()
        when (tone) {
            Tone.CREAM -> blendToWhite(t.background, CREAM_MIX)
            Tone.PARCHMENT -> blendToWhite(t.background, PARCHMENT_MIX)
            Tone.NIGHT -> hex(t.background)
        }
    }

    /** الحبر على الورقة: بحد ٤٫٥:١ محسوب، ومش اختيار لون ثابت. */
    fun ink(tone: Tone, fallback: Color): Color = Guard.safe("papertone-ink", fallback) {
        val t = Theme22Material.active()
        val paperHex = when (tone) {
            Tone.CREAM -> blendHex(t.background, CREAM_MIX)
            Tone.PARCHMENT -> blendHex(t.background, PARCHMENT_MIX)
            Tone.NIGHT -> t.background
        }
        hex(Themes22.inkOn(t.text, paperHex, INK_MIN))
    }

    private fun blendToWhite(hexColor: String, amount: Float): Color =
        Color(android.graphics.Color.parseColor(blendHex(hexColor, amount)))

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
