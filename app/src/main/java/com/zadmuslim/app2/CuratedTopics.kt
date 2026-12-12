/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.SearchNorm

/**
 * الموضوعات المختارة بيد — **إضافة على [TopicIndex]، مش بديل عنه.**
 *
 * الفهرس المشحون (`topic_index.js` · ٣١١ موضوعًا) فهرس **كلمات مفتاحية** لموضوعات فقه وحديث:
 * بحث «آمنة بنت وهب» فيه بيرجّع «الايمان» و«الكلام» و«الطعام» (تطابق حروف جوّه كلمة)،
 * و«الشرك» عنده = **الشِرك في المال** (فقه) مش الشرك في العقيدة. والربط بالكلمات المفتاحية ممنوع
 * بقرار المالك، فالفهرس ده ما ينفعش يخدم مواضيع العقيدة والسيرة والتراجم.
 *
 * فالملف ده بيحمل **قسمًا واحدًا مُشارًا إليه لكل موضوع** — مفتاحه في فهرس المكتبة، وعنوانه، وأول كلماته —
 * ومعه **المواضيع اللي مالهاش قسم مقروء** ([missing]) بتتقال صريح، مش بتختفي.
 *
 * المصدر: `tools/topics_index.tsv` وبوابته `tools/check_topics_index.py`.
 */
object CuratedTopics {

    /** قسم واحد مُشار إليه. `sectionKey` = `<مجموعة><رقم>#<رقم القسم>` في `oi_index.js`. */
    data class Row(
        val topic: String,
        val book: String,
        val sectionKey: String,
        val sectionTitle: String,
        /** أول كلمات متن القسم — معاينة، مش اقتباس مُنشأ. */
        val snippet: String,
    )

    /** موضوع مفيش له قسم مقروء في المكتبة. بيظهر للمستخدم بسببه، مش كصفحة فاضية. */
    data class Missing(val topic: String, val why: String)

    val rows: List<Row> = listOf(
        Row(
            "تعريف/معنى الشرك", "دليل الفالحين", "dalil1406#230", "51078 -",
            "فالشرك أن يعبد مع الله غيره من صنم أو نحوه، والكفر فعل ذلك وغيره من المكفرات",
        ),
        Row(
            "تعريف/معنى الشرك", "مدارج السالكين", "ibnqymadarij3#163",
            "فصل قال وأما التوحيد الثاني الذي يثبت بالحقائق فهو توحيد الخاصة",
            "فالشرك أن يعتمد عليها ويطمئن إليها ويعتقد أنها بذاتها محصلة للمقصود",
        ),
        Row(
            "تعريف/معنى الشرك", "فتح الباري", "fb1663#68", "1 ( قوله بسم الله الرحمن الرحيم كتاب الجنائز )",
            "معنى نفي الشرك أن لا يتخذ مع الله شريكا في الإلهية",
        ),
        Row(
            "تعريف/معنى الشرك", "تفسير القرطبي", "qurt6#56", "المائدة : ( 49 ) وأن احكم بينهم . . . . .",
            "معنى الشرك — تفسير القرطبي (المائدة)",
        ),
        Row(
            "تعريف/معنى الشرك", "تفسير القرطبي", "qurt6#145", "الأنعام : ( 46 ) قل أرأيتم إن . . . . .",
            "معنى الشرك — تفسير القرطبي (الأنعام)",
        ),
        Row(
            "آمنة بنت وهب", "الطبقات الكبرى (ابن سعد)", "oja1#46",
            "ذكر تزوج عبد الله بن عبد المطلب آمنة بنت وهب أم رسول الله صلى الله عليه وسلم",
            "ذكر تزوج عبد الله بن عبد المطلب آمنة بنت وهب أم رسول الله",
        ),
        Row(
            "آمنة بنت وهب", "الطبقات الكبرى (ابن سعد)", "oja1#31", "ذكر أمهات رسول الله عليه الصلاة والسلام",
            "ذكر أمهات رسول الله عليه الصلاة والسلام",
        ),
    )

    val missing: List<Missing> = listOf(
        Missing(
            "نواقض الإسلام",
            "صفر قسم في ١١٥٬٧٦٩ قسمًا مقروءًا؛ ٨ مواضع «نواقض» كلها في الوضوء والمسح",
        ),
        Missing(
            "ترجمة الإمام مالك",
            "١٬٩١٢ موضعًا كلهم أسانيد؛ عنوان ترجمة في «الجرح والتعديل» بلا متن مشحون",
        ),
    )

    /** عناوين الموضوعات المختارة، بترتيب أول ظهور — بدون تكرار. الموجود والمفقود مع بعض. */
    fun topics(): List<String> = LinkedHashSet(rows.map { it.topic } + missing.map { it.topic }).toList()

    fun of(topic: String): List<Row> = rows.filter { it.topic == topic }

    fun missingOf(topic: String): Missing? = missing.firstOrNull { it.topic == topic }

    /**
     * بحث المستخدم في الموضوعات المختارة — بنفس مُطبِّع البحث اللي [TopicIndex] بيستخدمه،
     * عشان «الشرك» و«الشِّرك» و«الشّرك» كلهم يوصلوا.
     */
    /** نتيجة البحث في المختار: صفوف + مواضيع مالهاش قسم مقروء، والاتنين بيتعرضوا. */
    data class Found(val rows: List<Row>, val missing: List<Missing>) {
        val empty: Boolean get() = rows.isEmpty() && missing.isEmpty()
    }

    /**
     * اللي شاشة «الفهرس الموضوعي» بتعرضه من المختار لاستعلام واحد.
     *
     * **ليه دالة لوحدها:** الشاشة بتحط المختار **فوق** نتايج الكلمات المفتاحية، والترتيب ده عقد
     * لازم يتقاس على الـJVM بلا Compose — `CuratedTopicsTest`.
     */
    fun found(query: String): Found {
        val q = SearchNorm.norm(query)
        if (q.isEmpty()) return Found(emptyList(), emptyList())
        val miss = missing.filter { m ->
            val t = SearchNorm.norm(m.topic)
            t.contains(q) || q.contains(t)
        }
        return Found(find(query), miss)
    }

    fun find(query: String): List<Row> {
        val q = SearchNorm.norm(query)
        if (q.isEmpty()) return emptyList()
        return rows.filter { r ->
            val t = SearchNorm.norm(r.topic)
            t.contains(q) || q.contains(t) || SearchNorm.norm(r.sectionTitle).contains(q)
        }
    }
}
