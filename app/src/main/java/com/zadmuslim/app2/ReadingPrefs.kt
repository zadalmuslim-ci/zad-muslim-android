/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import kotlin.math.roundToInt

/**
 * حجم خط القراءة — سلّم خمس درجات، محفوظ **لكل نوع نص على حدة**: مصحف · تفسير · كتب.
 *
 * **المشكلة اللي بيحلها:** الحجم كان مثبّت في `DisplayModes.fontSp()` (٢٢/١٩/١٧/١٦) ومفيش تحكم
 * للمستخدم. هنا المستخدم بيختار درجة، والاختيار بيتكتب **متزامن** في نفس مخزن الإعدادات المشفّر
 * اللي بيستخدمه التطبيق ([CryptoStore.writeNow])، فالقارئ بيقراه في نفس اللحظة — مفيش إعادة تشغيل.
 *
 * **الوضع بيفضل معناه:** «مكبّر» بياخد درجة واحدة فوق اختيار المستخدم (مش بيصفّر الاختيار)، والباقي
 * بيقف على الاختيار. الحجم المطلق من [SCALE]، وارتفاع السطر نسبة منه، فالأسطر ما بتتقصّش.
 */
object ReadingPrefs {

    enum class TextKind(val key: String, val label: String) {
        MUSHAF("mushaf", "المصحف"),
        TAFSIR("tafsir", "التفسير"),
        BOOKS("books", "الكتب"),
    }

    /** سلّم واحد للبرنامج كله: خمس درجات، أصغرها ١٤ وأكبرها ٢٤. */
    val SCALE = intArrayOf(14, 16, 18, 20, 24)

    /** الدرجة الافتراضية = ١٦، نفس حجم القارئ الحالي، فالتغيير مش بيقلب الشكل قبل ما المستخدم يلمس. */
    const val DEFAULT_INDEX = 1

    /** ارتفاع السطر نسبة من الحجم — ١٫٦ زي القارئ الحالي. */
    const val LINE_RATIO = 1.6f

    private fun storeKey(kind: TextKind) = "readsize_" + kind.key

    /** مفتاح النوع اللي المستخدم بيعدّله — كان بيتصفّر للمصحف كل فتحة شاشة. */
    private const val KIND_KEY = "readsize_kind"

    /** الدرجة المحفوظة (٠..٤). أي قيمة تالفة أو غايبة بترجع للافتراضي — القراءة ما بتقعش. */
    fun index(kind: TextKind): Int = Guard.safe("readsize-read", DEFAULT_INDEX) {
        val raw = CryptoStore.read(storeKey(kind))?.let { String(it) }?.trim()?.toIntOrNull()
        (raw ?: DEFAULT_INDEX).coerceIn(0, SCALE.size - 1)
    }

    /**
     * النوع اللي المستخدم بيعدّل مقاسه آخر مرة (مصحف · تفسير · كتب).
     *
     * **العيب اللي بيقفله (2026-12-12):** الشاشة كانت بتبدأ بـ[MUSHAF] ثابت في `remember`، فالاختيار
     * بيرجع مصحف كل ما الشاشة تتفتح — والزرار بيبان شغّال وهو مش بيحفظ. القيمة الغايبة أو التالفة
     * بترجع للمصحف، زي باقي المخزن.
     */
    fun kind(): TextKind = Guard.safe("readsize-kind-read", TextKind.MUSHAF) {
        val k = CryptoStore.read(KIND_KEY)?.let { String(it) }?.trim()
        TextKind.values().firstOrNull { it.key == k } ?: TextKind.MUSHAF
    }

    /** حفظ فوري ومتزامن، نفس مسار [setIndex]. `false` = مش محفوظ. */
    fun setKind(k: TextKind): Boolean {
        return Guard.safe("readsize-kind-write", false) { CryptoStore.writeNow(KIND_KEY, k.key.toByteArray()) }
    }

    /** الحفظ فوري ومتزامن: بيرجع بعد ما القيمة على القرص. `false` = مش محفوظ. */
    fun setIndex(kind: TextKind, i: Int): Boolean {
        val v = i.coerceIn(0, SCALE.size - 1)
        return Guard.safe("readsize-write", false) { CryptoStore.writeNow(storeKey(kind), v.toString().toByteArray()) }
    }

    fun spFor(kind: TextKind): Int = SCALE[index(kind)]

    /** «مكبّر» بيزحزح درجة واحدة فوق اختيار المستخدم، وبيفضل جوّه السلّم. */
    fun spFor(kind: TextKind, large: Boolean = false): Int {
        val shift = if (large) 1 else 0
        return SCALE[(index(kind) + shift).coerceIn(0, SCALE.size - 1)]
    }

    fun lineHeightFor(kind: TextKind, large: Boolean = false): Int = (spFor(kind, large) * LINE_RATIO).roundToInt()

    /** كل الدرجات الخمس — الشاشة بتلفّ عليها بدل ما تكتب أرقام. */
    fun steps(): List<Int> = SCALE.toList()
}

