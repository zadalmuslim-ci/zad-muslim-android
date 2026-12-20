/* © زاد المسلم · 2026 */
package zadcore

/** Filters structural markers at display time without editing the stored source. */
object DisplayText {

    private val MS = Regex("ms[0-9]+")
    private val PAGE = Regex("PageV[0-9]+P[0-9]+")
    // 2026-12-13 (عيب مقيس من رن 49048112477): `${'$'}` في كوتلن بيدّي `$` **عارية في الـregex**،
    // و`$` في الـregex = علامة نهاية النص مش حرف. فالـBIO والـBARE كانوا مستحيل يطابقوا حاجة أبدًا:
    // الدليل من اللوج بالحرف: input=[### $BIO_MAN$باب] expected=[باب] actual=[### $BIO_MAN$باب].
    // يعني العلامة كانت بتوصل للقارئ زي ما هي. التصليح: `\\${'$'}` = `\$` = دولار حرفي.
    private val BIO = Regex("#{1,6}[ \t]*\\${'$'}[ \t]*BIO_MAN\\${'$'}[ \t]*")
    private val BARE = Regex("\\${'$'}[ \t]*BIO_MAN\\${'$'}[ \t]*")
    private val OPENITI = Regex("\uFEFF?######OpenITI#")
    private val ENDNOTES = Regex("#*\\bENDNOTES\\b#*")
    private val NO_PAGE = Regex("-{2,}[ \t]*NO PAGE NO[ \t]*-{2,}")
    private val EMPTY_TAG = Regex("<\\\\n>")
    private val BRACES = Regex("\\{\\{([^{}]{0,80})\\}\\}")
    // 2026-12-13: وسم السطر — #/|/@ في **أول السطر** بس (وسط النص ممكن يكون محتوى).
    // مقيس: ١٩١ من ٥١١ ملف مشحون أول متنهم وسم، والقارئ كان بيعرضه للمستخدم.
    private val LINE_MARK = Regex("(?m)^[ \\t]*[#|@][#|@ \\t]*")
    private val META_BLOCK = Regex("(?m)^[ \\t]*#?META#[^\\n]*\\n?")
    // 2026-12-13 (G212): الماركرات كانت بتوصل للمستخدم. الرقم مقيس **بعد الفلتر**، مش بوجود
    // النمط في الكود — والفرق بين الاتنين هو اللي خلّى ٦ أنواع تفوت.
    // ملاحظة تنفيذ: `\b` مش بيتعامل مع الحروف العربية في JVM (بيعتمد على `\w` اللي ASCII)،
    // فبنستخدم lookaround على نطاق العربية. وترتيب `AUTO|AUT` مقصود: `AUT|AUTO` بيسيب `O` في
    // «AUTO مقدمة» ⇒ `' O مقدمة'`. الاتنين اتكشفوا **بالاختبار** مش بالمراجعة.
    private val TITLE_MARK = Regex("(?<![\\u0621-\\u064A])(?:AUTO|AUT|CHECK|EDITOR|NOTMATCH|PARATEXT)(?![\\u0621-\\u064A])")
    private val TILDE = Regex("~~")
    // 2026-12-14 (قرار main): `$` العاري — علامة صفحة/مدخل من المسح (`### $ طلحة بن مصرف`)
    // بتوصل للمستخدم في **104 من 729** كتاب مشحون، ومفيهاش قاعدة هنا ولا في G671 ولا G140.
    // بعد `$BIO_MAN$` (اللي بيتشال فوق)، أي `$` فاضل مش محتوى.
    private val BARE_DOLLAR = Regex("\\${'$'}")
    // ماركداون صور/روابط من مصدر مساحة حرة: `[![](../Images/logo4.png)](http://www.masaha.org)`.
    // المسار `../Images/...` **مش موجود في التطبيق**، فالصورة مكسورة وبتظهر خام للمستخدم.
    // الصورة بتتشال كلها؛ الرابط بيتشال وبيفضل **نصه** (العنوان المرئي محتوى).
    private val MD_IMAGE = Regex("!\\[[^\\]]{0,80}\\]\\([^)]{0,200}\\)")
    private val MD_LINK = Regex("\\[([^\\]]{0,120})\\]\\([^)]{0,200}\\)")
    private val HTML_TAG = Regex("<[a-zA-Z/][^>]{0,40}>")
    // `|` في OpenITI علامة كسر سطر: عيّنة ٢٠/٢٠ كسر سطر، مفيش جدول واحد.
    // 2026-12-20 (تدقيق): `|` **ملتصق** بنص على الجهتين = علامة كسر سطر في المصدر ⇒ بتتشال.
    // أما `|` بين مسافتين وبينه وبين الكلام مسافة (`مربع | خط`) فده فاصل في المتن، مش وسم:
    // قاعدت الملف نفسه «الوسم في أول السطر بس، ووسط النص ممكن يكون محتوى» (DisplayTextLineMarkTest).
    // الدليل: DisplayTextLineMarkTest.keepsHashThatIsPartOfTheText كان فاشل قبل التعديل ده.
    private val PIPE_MARK = Regex("(?:(?<=\\S)\\||\\|(?=\\S))")
    // `[ص: 12]` **عنوان قسم** = رقم صفحة الطبعة. أمّا جوّه المتن `[ص: 35]` = سورة ص آية ٣٥
    // (عيّنة ٢٠/٢٠ في المتن آية، ٤/٢٠ في العنوان رقم صفحة) ⇒ التنظيف على العنوان الكامل بس.
    private val PAGE_REF = Regex("^\\s*\\[\\s*ص\\s*:\\s*\\d+\\s*\\]\\s*$")
    // ترويسة OpenITI الوصفية: `00#VERS#CLENGTH##: 1257663 00#VERS#URI###: ...` — بيانات بناء
    // مش نص المؤلف. حقل واحد في المرة، بحدود الحقل اللي بعده، عشان مياكلش نص ورا الترويسة.
    private val VERS_BLOCK = Regex("\\d{0,2}#VERS#[A-Z]+#*:.*?(?=\\s\\d{2}#VERS#|\\n|$)")
    // ماركرات التحويل داخل المتن: `QUR@016` (آية) · `@HAD@` (حديث) · `FOOTNOTE`.
    private val INLINE_MARK = Regex("@?QUR@\\d*|@HAD@|FOOTNOTE")
    // 2026-12-14 (F5b): `LINE_MARK` اتقدّم ليكون **بعد** META_BLOCK وقبل الباقي.
    // السبب مقيس: `"| باب PageV09P999 كتاب"` كان الـ`|` بيتشال بـPIPE_MARK الأول، فالفراغ اللي بعده
    // بيفضل في أول السطر ⇒ الناتج « باب  كتاب» بفراغ بادئ (والتست القائم بيتوقع «باب  كتاب»).
    // علامة السطر بنية سطرية، فلازم تتشال هي وحشوتها قبل أي نمط جوه السطر.
    private val MARKERS = listOf(META_BLOCK, OPENITI, BIO, BARE, ENDNOTES, NO_PAGE, LINE_MARK, MS, PAGE,
        EMPTY_TAG, TITLE_MARK, TILDE, BARE_DOLLAR, HTML_TAG, PIPE_MARK, PAGE_REF, VERS_BLOCK, INLINE_MARK)

    /**
     * محارف غير مرئية: رابط صفري (ZWJ) جوّه الكلمة زي «ضعيف‍الحديث» بيخلّي الكلمة تتقري غلط في بعض
     * الخطوط، ومعه ZWNJ وعلامات الاتجاه والشرطة اللينة وBOM. دي **عيب عرض** بيتشال وقت الرسم بس —
     * النص المخزّن ما بيتغيّرش ولا بايت.
     */
    private val INVISIBLE = Regex("[\u200B-\u200F\u00AD\u2060-\u2064\u202A-\u202E\u2066-\u2069\uFEFF]")

    /** 2026-12-14 (F5b): مسافات/تاب متتالية على نفس السطر. مش محتوى: بتضم لواحدة.
     *  **على نفس السطر بس** — الأسطر الجديدة جزء من التنسيق وبتفضل زي ما هي. */
    private val HORIZONTAL_RUNS = Regex("[ \t]{2,}")

    private fun hasInvisible(s: String): Boolean {
        for (c in s) {
            val t = c.code
            if (t in 0x200B..0x200F || t == 0x00AD || t in 0x2060..0x2064 ||
                t in 0x202A..0x202E || t in 0x2066..0x2069 || t == 0xFEFF) return true
        }
        return false
    }

    fun of(s: CharSequence): String = of(s.toString())

    fun of(s: String): String {
        if ("ms" !in s && "PageV" !in s && '$' !in s && "OpenITI" !in s &&
            "ENDNOTES" !in s && "NO PAGE NO" !in s && '<' !in s && "{{" !in s &&
            '#' !in s && '|' !in s && '@' !in s && "![" !in s && "](" !in s && !hasInvisible(s) &&
            // F5b: المسافات المتتالية لوحدها كانت بتعدّي من المسار السريع، فـ«أ    ب» كانت بترجع زي ما هي.
            // الإصلاح الأول كان جوه المسار البطيء بس (اللي بيتفعّل بعلامة تانية في النص) — عيب مقيس.
            !HORIZONTAL_RUNS.containsMatchIn(s)) return s
        var t = if (hasInvisible(s)) INVISIBLE.replace(s, "") else s
        // الماركداون قبل أي قاعدة تانية: الصورة بتتشال، والرابط بيفضل نصه.
        if ("![" in t || "](" in t) {
            t = MD_IMAGE.replace(t, " ")
            t = MD_LINK.replace(t) { it.groupValues[1] }
        }
        for (rule in MARKERS) t = rule.replace(t) { m ->
            val before = t.getOrNull(m.range.first - 1)
            val after = t.getOrNull(m.range.last + 1)
            if (before?.isLetterOrDigit() == true && after?.isLetterOrDigit() == true) " " else ""
        }
        // F5b: الضم لكل نص، مش للنص اللي فيه علامة. (SiraAnchorStripTest: «أ  ms07  ب» طلعت «أ    ب».)
        t = HORIZONTAL_RUNS.replace(t, " ")
        // Unknown wiki tags keep their text; the caller may resolve known tags first.
        // 2026-12-14 (قرار main): trim() **اخر خطوة** بعد كل القواعد.
        // مقيس: "### $ طلحة بن مصرف" ⇒ LINE_MARK بيشيل "### " ثم BARE_DOLLAR بيشيل "$"
        // فيفضل " طلحة…" بمسافة بادئة، وHORIZONTAL_RUNS بيضم **مسافتين متتاليتين** مش واحدة.
        // مسافة بادئة في اول العنوان مش محتوى (والبوابة بتحرس المسافات المتتالية اصلا).
        // اخر خطوة مقصود: قبلها HORIZONTAL_RUNS كانت هتلاقي مسافات اقل فتتغير نتايج قواعد تانية.
        // مسافات/تاب بس — **مش أسطر جديدة**: الحالة "\uFEFF######OpenITI#\nباب" بتتوقع "\nباب".
        return BRACES.replace(t) { it.groupValues[1] }.trim { it == ' ' || it == '\t' }
    }

    fun has(s: String): Boolean = hasInvisible(s) || HORIZONTAL_RUNS.containsMatchIn(s) ||
        MARKERS.any { it.containsMatchIn(s) } || BRACES.containsMatchIn(s) ||
        MD_IMAGE.containsMatchIn(s) || MD_LINK.containsMatchIn(s)
}
