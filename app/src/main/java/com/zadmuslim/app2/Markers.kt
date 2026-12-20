/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * وسوم ويكي مصدر التي بقيت في نصوص الكتب. تُفكّ وقت العرض: البيانات تبقى مطابقة للمصدر بالحرف،
 * والمستخدم يقرأ نصًا سليمًا. أي وسم خارج الخريطة يُترك كما هو ويُسجَّل — لا يُحذف نص أبدًا.
 *
 * الخريطة مقيسة على الشجرة المشحونة (١٢ ديسمبر ٢٠٢٦): `{{صل}}` ٧٢٤ · `{{بسملة}}` ٢ · `{{نثر}}` ٢،
 * في `vol/data/qis.js` و`vol/data/arbaeen_sharh.js` فقط. البوابة `tools/gate_markers.py` تفشل على أي وسم
 * جديد أو أي زيادة في عدّاد، وخط الأساس في `tools/marker_baseline.txt`.
 */
object Markers {
    private val MAP = mapOf(
        "صل" to "صلى الله عليه وسلم",
        "نثر" to "",
    )

    /** أسماء الأنبياء: `{{صل}}` بعد واحد منهم يُفكّ «عليه السلام» لا «صلى الله عليه وسلم».
     *  «قال» و«قوله» و«النبي» و«رسول الله» ليست هنا بقصد: كلها كلام النبي محمد ﷺ.
     *  البوابة تطبع كل موضع أخد «عليه السلام» وتفشل لو زاد عن ٣. */
    private val PROPHETS = setOf(
        "موسى", "عيسى", "إبراهيم", "نوح", "يوسف", "داود", "داوود", "سليمان", "هارون", "يحيى",
        "زكريا", "يعقوب", "إسحاق", "اسحاق", "إسماعيل", "اسماعيل", "أيوب", "ايوب", "يونس", "لوط",
        "صالح", "هود", "شعيب", "آدم", "ادم", "إلياس", "الياس", "اليسع", "ذو", "الكفل", "إدريس", "ادريس",
    )

    private val MARKER = Regex("\\{\\{([^{}]{0,80})\\}\\}")
    private val WORD = Regex("[\\u0621-\\u064A]+")

    /** نص القسم كما يُعرض. */
    fun resolve(text: String): String {
        if (!text.contains("{{")) return text
        return MARKER.replace(text) { m ->
            val key = m.groupValues[1].trim()
            when {
                key == "صل" -> {
                    val before = text.substring(0, m.range.first)
                    val last = WORD.findAll(before).lastOrNull()?.value
                    if (last != null && last in PROPHETS) "عليه السلام" else MAP.getValue("صل")
                }
                // 2026-12-13 (main): مصدر واحد للبسملة. الأصل المثبّت بيتقرا في
                // `MainActivity: Basmala.text = txtG("basmala.txt")`، والقراءة هنا **وقت العرض**
                // (مش وقت التحميل) — فمفيش اعتماد على ترتيب التهيئة. لو الأصل لسه ما اتحمّلش
                // بنرجّع الوسم نفسه ونسجّله: عرض خام ظاهر أهون من سطر فاضي بلا أثر.
                key == "بسملة" -> Basmala.text.ifEmpty {
                    ErrLog.log("MARKERS", "بسملة اتقرأت قبل تحميل الأصل — الوسم اتعرض كما هو")
                    m.value
                }
                MAP.containsKey(key) -> MAP.getValue(key)
                else -> {
                    ErrLog.log("MARKERS", "وسم خارج الخريطة: " + key)   // يظهر في التشخيص، والنص لا يُمسّ
                    m.value
                }
            }
        }
    }

    /** قسم كامل: العنوان والمتن يعدّيا نفس التفكيك. */
    fun resolve(s: BookSection): BookSection =
        if (!s.title.contains("{{") && !s.text.contains("{{")) s
        else BookSection(resolve(s.title), resolve(s.text), s.notes, s.full?.let { resolve(it) })

    /** للبوابة والتست: كل وسم في نص، بعدّاده — بلا تفكيك. */
    fun markersIn(text: String): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        for (m in MARKER.findAll(text)) {
            val k = m.groupValues[1].trim()
            out[k] = (out[k] ?: 0) + 1
        }
        return out
    }
}
