/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.ArWord
import zadcore.SearchNorm

/**
 * معجم الجذور العربي المشحون: `assets/ar-stems.tsv` — ١٤٥٬٨٩٠ مدخلًا (`key · stem · count · runner_up`).
 *
 * **ليه هنا:** الملف كان مشحونًا من غير أي قارئ، والجذر في المحرك كان بيشتغل بقواعد إزالة سوابق/لواحق
 * بالحدس (`ArWord.root`). النتيجة المقيسة على ١٣٬٩٨٦ كلمة مختلفة من المصحف: القواعد لوحدها بتوصل جذر
 * موجود في المعجم لـ٧٠٫٨٪، ومع المعجم ٧٧٫٠٪، وكمان الجذع بيبقى الصحيح المشحون مش مخمّن.
 *
 * **التكلفة:** ٥٫٢ ميجا نص بتتحوّل خريطة مرة واحدة. مش على الـmain: [warm] بتتنادى من خيط تحميل
 * المحتوى (`startLoad`)، وأول قراءة لو لسه التحميل ما خلصش بتستنى القفل — مفيش عمل متكرر.
 *
 * **الحدود:** المدخل بيوصل مطبَّعًا بـ[SearchNorm] (شيل تشكيل + توحيد الألف/الياء/التاء)، والمفاتيح في
 * الملف **مش** مطبَّعة (فيها «آبل»)، فالتطبيع بيحصل هنا مرة واحدة عند التحميل. صفر تعديل في الملف.
 */
object Stems {
    const val FILE = "ar-stems.tsv"

    @Volatile private var map: Map<String, String>? = null

    /** بيركّب المعجم في المحرك مرة واحدة. نداء متكرر = صفر شغل. */
    fun install() {
        if (ArWord.lexicon != null) return
        synchronized(this) { if (ArWord.lexicon == null) ArWord.lexicon = ::lookup }
    }

    /** تحميل استباقي على خيط الخلفية — بيتنادى من `startLoad` قبل ما أي بحث جذري يشتغل. */
    fun warm() {
        install()
        load()
    }

    fun size(): Int = load().size

    private fun load(): Map<String, String> {
        map?.let { return it }
        synchronized(this) {
            map?.let { return it }
            val text = Guard.safe("stems-read", "") { DataStore.txtG(FILE) ?: "" }
            val into = HashMap<String, String>(1 shl 18)
            if (text.isNotEmpty()) {
                var i = 0
                val n = text.length
                var first = true
                while (i < n) {
                    var j = text.indexOf('\n', i)
                    if (j < 0) j = n
                    if (first) first = false // سطر العنوان key/stem/count/runner_up
                    else {
                        val t = text.indexOf('\t', i)
                        if (t in i until j) {
                            val k = text.substring(i, t)
                            val e = text.indexOf('\t', t + 1)
                            val stem = text.substring(t + 1, if (e in t until j) e else j)
                            if (k.isNotEmpty() && stem.isNotEmpty()) {
                                into[SearchNorm.norm(ArWord.pre(k))] = SearchNorm.norm(stem)
                            }
                        }
                    }
                    i = j + 1
                }
            }
            if (into.isEmpty()) ErrLog.log("STEMS", "ar-stems.tsv unreadable or empty — root falls back to rules")
            map = into
            return into
        }
    }

    private fun lookup(word: String): String? = load()[word]
}
