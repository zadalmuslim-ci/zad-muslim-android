/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.ReadFail

import zadcore.DataJs
import zadcore.Jx

/**
 * «إنت حاسس بإيه؟» — حالات القلب ومحتواها.
 *
 * **القاعدة اللي الشاشة دي مبنية عليها: ممنوع الربط بكلمات مفتاحية.** آية عن الخوف ممكن تكون في سياق
 * عذاب، فتبان وعيدًا لو ربطناها بكلمة «خائف». فكل نص هنا **منقول حرفيًا** من كتب ابن القيم المشحونة،
 * والربط بالحالة هو **جملة من كلامه هو** في نفس القسم اللي ذكر فيه النص ([FeelingText.basis]).
 *
 * الأثر المشحون: `assets/feelings_states.js` — ١٠ حالات، ٣٠ نصًا (آية · حديث · دعاء لكل حالة).
 * و[anchor] هو موضع النص في الكتاب المشحون (`مفتاح الكتاب/الجزء/القسم`) عشان يفضل قابل للتحقق.
 */
class FeelingText(
    /** `ayah` أو `hadith` أو `dua`. */
    val kind: String,
    /** النص كما في المصدر، بلا تصرّف: لا صياغة ولا اختصار. */
    val text: String,
    /** للآية: «الرعد 28». لغيرها فاضي — المصدر هو [src]. */
    val ref: String,
    /** الكتاب والباب/المنزلة. */
    val src: String,
    /** `key/part/section` في الكتب المشحونة. */
    val anchor: String,
    /** ليه النص ده اتربط بالحالة — من كلام ابن القيم في نفس القسم. */
    val basis: String,
    /**
     * تصنيف الإسناد **كما هو في الأصل**، وبيتعرض زي ما هو. فاضي = مفيش تصنيف.
     * الأحاديث المشحونة كلها `إسناد غير محقَّق` — إحنا بنقول مصدرها (ابن القيم أوردها)، ومش بنقول
     * إنها صحيحة أو حسنة: مفيش تحقيق إسناد في الشغل ده، والادعاء بلا تحقيق أخطر من السكوت.
     */
    val grade: String,
)

class FeelingState(
    val id: String,
    val name: String,
    /** سطر قصير تحت الاسم يقول الحالة بإيه. */
    val hint: String,
    val texts: List<FeelingText>,
)

object FeelingStates {
    const val AYAH = "ayah"
    const val HADITH = "hadith"
    const val DUA = "dua"

    /** اسم الأصل المشحون — الشاشة بتسمّيه لو ناقص، مش بتقول «حصل خطأ». */
    const val ASSET = "feelings_states.js"

    /** العدد المطلوب: ١٠ حالات، و٣ نصوص على الأقل لكل حالة (آية + حديث + دعاء). */
    const val STATES = 10
    const val MIN_TEXTS = 3

    @Volatile private var cache: List<FeelingState>? = null

    /** سبب عدم تحميل الحالات، أو `null`. الشاشة بتفرّق بين «الأصل فاضي» و«التحليل فشل».
     *  2026-12-14: الاتنين كانوا قائمة فاضية بلا فرق. */
    @Volatile var lastFault: String? = null
        private set

    fun all(): List<FeelingState> {
        cache?.let { return it }
        val v = parse(Assets.feelings)
        cache = v
        return v
    }

    fun resetForTest() { cache = null }

    fun byId(id: String): FeelingState? = all().firstOrNull { it.id == id }

    /**
     * قراءة الأصل: `DB.feelings={"states":[…]}`. القراءة كلية — أي حالة أو نص مش مكتمل بيتخطّى،
     * والشاشة بتقول «ناقص» بدل ما تعرض نص بلا مصدر. التحقق الكامل (عدد الحالات، وجود كل نوع،
     * ومطابقة الآيات للمصحف) في `FeelingsTest`، مش هنا: الشاشة ما تفشلش لو الأصل ناقص.
     */
    fun parse(text: String): List<FeelingState> {
        if (text.isBlank()) {
            // أصل فاضي = مفيش محتوى متحمّل؛ تحليل فشل = المحتوى موجود ومش مقروء. الفرق لازم يبان.
            lastFault = ReadFail.fail("feelings", ASSET, "الأصل فاضي")
            return emptyList()
        }
        val root = try {
            Jx.map(DataJs.parse(text, "feelings"))
        } catch (e: Throwable) {
            ErrLog.log("FEELINGS", "parse failed: " + e.javaClass.simpleName)
            lastFault = ReadFail.fail("feelings", ASSET, "التحليل فشل: " + e.javaClass.simpleName)
            null
        } ?: return emptyList()
        val arr = Jx.list(root["states"]) ?: run {
            lastFault = ReadFail.fail("feelings", ASSET, "مفتاح states مش موجود")
            return emptyList()
        }
        val out = ArrayList<FeelingState>(arr.size)
        for (s in arr) {
            val m = Jx.map(s) ?: continue
            val id = Jx.str(m["id"])?.trim().orEmpty()
            val name = Jx.str(m["name"])?.trim().orEmpty()
            if (id.isEmpty() || name.isEmpty()) continue
            val texts = ArrayList<FeelingText>(4)
            val rawItems: List<Any?> = Jx.list(m["items"]) ?: emptyList()
            for (t in rawItems) {
                val im = Jx.map(t) ?: continue
                val body = Jx.str(im["text"])?.trim().orEmpty()
                if (body.isEmpty()) continue
                texts.add(
                    FeelingText(
                        kind = Jx.str(im["kind"])?.trim().orEmpty(),
                        text = body,
                        ref = Jx.str(im["ref"])?.trim().orEmpty(),
                        src = Jx.str(im["src"])?.trim().orEmpty(),
                        anchor = Jx.str(im["anchor"])?.trim().orEmpty(),
                        basis = Jx.str(im["basis"])?.trim().orEmpty(),
                        grade = Jx.str(im["grade"])?.trim().orEmpty(),
                    )
                )
            }
            out.add(FeelingState(id, name, Jx.str(m["hint"])?.trim().orEmpty(), texts))
        }
        lastFault = null
        return out
    }

    /** اسم النوع بالعربي للعرض: آية · حديث · دعاء. */
    fun kindLabel(kind: String): String = when (kind) {
        AYAH -> "آية"
        HADITH -> "حديث"
        DUA -> "دعاء"
        else -> "نص"
    }
}
