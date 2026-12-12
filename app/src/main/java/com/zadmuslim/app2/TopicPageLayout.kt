/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * تخطيط أفرع صفحة السورة — **حساب نقي**: بلا Compose وبلا أصل، عشان يتقاس في تست JVM.
 *
 * القاعدة اللي بتحكم الملف: **التكبير ما يقصّش عنوانًا، والبطايق ما تتداخلش.**
 *  - عدد الأعمدة بيتحدد من العرض المتاح **مقسومًا على معامل التكبير**: كل ما المستخدم يكبّر،
 *    المساحة المنطقية بتقل، فالأعمدة بتنزل لعمود واحد بدل ما العنوان يتقص.
 *  - [MIN_CARD_DP] أضيق بطاقة بتفضل مقروءة: عنوان مقتبس من ٥ كلمات على سطرين عند أصغر مقاس نص.
 *    الرقم مش مزاج: بطاقة أضيق من كده بتطلع العنوان في ٣ سطور وتزحم الصفحة (بيتقاس في التست).
 *  - كل المسافات من سلّم [ZadIdentity.space] — صفر رقم مكتوب بالإيد في الشاشة.
 *
 * التداخل مستحيل بالبناء: البطايق بتترص في صفوف بأعمدة ثابتة، وارتفاع الصف = أطول بطاقة فيه،
 * والشاشة بترسم بالترتيب ده. الدالة هنا بتقول **كم عمود وكم صف** قبل الرسم، عشان البوابة تقيس الزحمة بالعدد.
 */
object TopicPageLayout {

    /** أضيق بطاقة مقروءة (dp). تحت كده العنوان بيتكسّر لـ٣ سطور والزحمة بتزيد. */
    const val MIN_CARD_DP = 148f

    /** أقصى عدد أعمدة. ٣ أعمدة على ٣٦٠dp بتطلع بطاقة ٩٨dp — تحت الأرضية. */
    const val MAX_COLUMNS = 2

    /** درجة الهامش الجانبي في سلّم المسافات (space(6) = ٢٠dp). */
    const val GUTTER_STEP = 6

    /** درجة المسافة بين البطايق (space(2) = ٦dp). */
    const val GAP_STEP = 2

    /** حدود التكبير في الشاشة — من التوكنز، مش أرقام في الشاشة. */
    const val ZOOM_MIN = 1f
    const val ZOOM_MAX = 1.6f

    /** خطوة التكبير لكل دوسة. */
    const val ZOOM_STEP = 0.2f

    class Plan(
        val columns: Int,
        val cardWidthDp: Float,
        val rows: Int,
        val gutterDp: Float,
        val gapDp: Float,
        val zoom: Float,
    ) {
        /** البطاقة بتفضل فوق الأرضية المقروءة؟ لو لأ، الشاشة بتنزل لعمود واحد قبل ما توصل هنا. */
        val fits: Boolean get() = cardWidthDp >= MIN_CARD_DP || columns == 1
    }

    /** عرض البطاقة وعدد الأعمدة لإطار حقيقي عند تكبير معيّن. */
    fun plan(frameWidthDp: Float, count: Int, zoom: Float = ZOOM_MIN): Plan {
        val z = if (zoom <= 0f) ZOOM_MIN else zoom
        val gutter = ZadIdentity.space(GUTTER_STEP)
        val gap = ZadIdentity.space(GAP_STEP)
        // العرض المنطقي المتاح: التكبير بياخد من المساحة، والهامش الجانبي بيفضل ثابت على الشاشة.
        val usable = ((frameWidthDp - 2 * gutter) / z).coerceAtLeast(0f)
        var cols = 1
        while (cols < MAX_COLUMNS && (usable - gap * cols) / (cols + 1) >= MIN_CARD_DP) cols++
        val card = when {
            count <= 0 -> usable
            cols <= 1 -> usable
            else -> (usable - gap * (cols - 1)) / cols
        }
        val rows = if (count <= 0) 0 else (count + cols - 1) / cols
        return Plan(cols, card, rows, gutter, gap, z)
    }

    /** تكبير/تصغير بحدود مقصوصة — نفس الدالة للشاشة والتست. */
    fun zoomBy(current: Float, steps: Int): Float =
        (current + ZOOM_STEP * steps).coerceIn(ZOOM_MIN, ZOOM_MAX)

    /**
     * نص التكبير المعروض. النسبة بتتكتب بالنسبة المئوية بالعربي — الوحيدة اللي الشاشة بتطبعها بنفسها.
     */
    fun zoomLabel(zoom: Float): String = ar(Math.round(zoom * 100).toString()) + "٪"
}
