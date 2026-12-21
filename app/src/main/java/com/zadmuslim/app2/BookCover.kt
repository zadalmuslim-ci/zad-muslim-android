/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * غلاف الكتاب — بيتولّد من بيانات الكتاب، مفيش صورة ومفيش ملف ومفيش حقوق.
 *
 * الشكل من أربع طبقات، كلها من التوكنز:
 *  ١. **لون العلم** ([Ilm]): التفسير أخضر، الحديث بني نحاسي، الفقه كحلي… فالغلاف بيقول نوع الكتاب
 *     قبل ما تقرا حرف. اللون من التصنيف مش من ترتيب الكتاب في القايمة.
 *  ٢. **إطار ذهبي مزدوج + قوس في الأربع أركان** — زي صفحة المصحف، على ورقة لون مسطح ناعم.
 *  ٣. **كعب الكتاب** على اليمين بلون العلم وخط ذهبي على حرفه.
 *  ٤. **هرمية النص**: العنوان بطل، المؤلف تحته بخط ذهبي فاصل، وشيب العلم في الوسط، وسنة الوفاة صغيرة
 *     فوق الحد السفلي. (الميدالية اللي كانت في الوسط اتشالت: زخرفة مالهاش وظيفة بتبان فراغ —
 *     الشيب بيقول معلومة في نفس المكان.)
 *
 * مفيش `N.dp` ولا `N.sp` هنا: كل مقاس من [DesignTokens] (بوابة handWrittenDpSpDoNotGrow بتقيس ده).
 * مفيش blur: الغلاف سطح مصمت، فمش بياكل من ميزانية التمويه (G30).
 */
object BookCoverArt {

    /** علم واحد: اسمه في الفهرس، اسمه على الشيب، ودرجة لونه. */
    class Ilm(val id: String, val chip: String, val hue: Float, val arcStart: Float, val arcW: Float)

    /** جدول العلوم. التصنيفات اللي بتشترك في علم واحد (سيرة وتاريخ · تزكية وابن القيم) بتاخد نفس اللون. */
    private val ILM: List<Ilm> = listOf(
        Ilm("tafsir", "تفسير", DesignTokens.COVER_HUE_TAFSIR, DesignTokens.COVER_ARC_TAFSIR_START, DesignTokens.COVER_ARC_TAFSIR_W),
        Ilm("sunna", "حديث", DesignTokens.COVER_HUE_HADITH, DesignTokens.COVER_ARC_SUNNA_START, DesignTokens.COVER_ARC_SUNNA_W),
        Ilm("fiqh", "فقه", DesignTokens.COVER_HUE_FIQH, DesignTokens.COVER_ARC_FIQH_START, DesignTokens.COVER_ARC_FIQH_W),
        Ilm("aqida", "عقيدة", DesignTokens.COVER_HUE_AQIDA, DesignTokens.COVER_ARC_AQIDA_START, DesignTokens.COVER_ARC_AQIDA_W),
        Ilm("sira", "سيرة وتاريخ", DesignTokens.COVER_HUE_SIRA, DesignTokens.COVER_ARC_SIRA_START, DesignTokens.COVER_ARC_SIRA_W),
        Ilm("hist", "سيرة وتاريخ", DesignTokens.COVER_HUE_SIRA, DesignTokens.COVER_ARC_HIST_START, DesignTokens.COVER_ARC_HIST_W),
        Ilm("soul", "رقائق", DesignTokens.COVER_HUE_RAQAIQ, DesignTokens.COVER_ARC_SOUL_START, DesignTokens.COVER_ARC_SOUL_W),
        Ilm("ibnqy", "رقائق", DesignTokens.COVER_HUE_RAQAIQ, DesignTokens.COVER_ARC_IBNQY_START, DesignTokens.COVER_ARC_IBNQY_W),
        Ilm("lugha", "لغة", DesignTokens.COVER_HUE_LUGHA, DesignTokens.COVER_ARC_LUGHA_START, DesignTokens.COVER_ARC_LUGHA_W),
        Ilm("adab", "أدب", DesignTokens.COVER_HUE_ADAB, DesignTokens.COVER_ARC_LUGHA_START, DesignTokens.COVER_ARC_LUGHA_W),
        Ilm("tajwid", "تجويد", DesignTokens.COVER_HUE_TAJWID, DesignTokens.COVER_ARC_TAFSIR_START, DesignTokens.COVER_ARC_TAFSIR_W),
        Ilm("tibb", "طب", DesignTokens.COVER_HUE_TIBB, DesignTokens.COVER_ARC_TIBB_START, DesignTokens.COVER_ARC_TIBB_W),
        Ilm("legacy", "متن", DesignTokens.COVER_HUE_MATN, DesignTokens.COVER_ARC_LEGACY_START, DesignTokens.COVER_ARC_LEGACY_W),
    )

    /** علم التصنيف، ولو التصنيف مش في الجدول: متن (الذهبي القديم) — مش لون عشوائي. */
    fun ilmOf(cat: String): Ilm = ILM.firstOrNull { it.id == cat } ?: ILM.last()

    /**
     * غلاف كتاب: علمه وعنوانه ودرجته وزخرفته. البصمة = العلم + العنوان، وده اللي بيتقاس في
     * BookCoverTest. الدرجة والزخرفة مش في البصمة عمدًا: الكتابين متمايزين بالعنوان أصلًا،
     * والدرجة والزخرفة وظيفتهم إن العين تفرّق بينهم قبل ما تقرا.
     */
    class Art(
        val ilm: Ilm,
        val title: String,
        val tone: Int = 0,
        val orna: Int = 0,
        /** لافتة الحجم الصغير: أول كلمة، وبكلمتين لو الأولى مشتركة مع كتاب تاني. */
        val compactLabel: String = title,
        val fam: Int = 0,
        val ti: Int = 0,
    ) {
        val signature: String get() = ilm.id + "-" + title
    }

    /** ألوان غلاف واحد: ورقة، حبر، كعب، وذهب. */
    class CoverColors(
        val page: Color,
        val ink: Color,
        val spine: Color,
        val gold: Color,
        val chip: Color,
        val band: Color,
    )

    /** هوية كل كتاب في المكتبة، بمفتاح الكتاب. */
    fun assign(books: List<OiBook>): Map<String, Art> {
        val out = LinkedHashMap<String, Art>(books.size * 2)
        val slots = DesignTokens.COVER_TONE_STEPS * DesignTokens.COVER_ORNAMENTS
        // مجموعة الدرجة: soul+ibnqy (٢٩٢) وhist+sira (٣٥٠) بيتشاركوا اللون، فالخانات بتتوزّع عليهم مع بعض.
        val byHue = LinkedHashMap<Float, MutableList<OiBook>>()
        for (b in books) byHue.getOrPut(ilmOf(b.cat).hue) { ArrayList() }.add(b)
        val slotsOf = HashMap<String, Triple<Ilm, Int, Int>>(books.size * 2)
        for ((_, group) in byHue) {
            // الترتيب أبجدي مش ترتيب الإضافة، والخانة من هاش المفتاح مع أوّل خانة فاضية:
            // صفر تصادم، وكتاب جديد بياخد خانة فاضية من غير ما يحرّك حد (مقيس: ٠ تغيير مقابل ٣٢).
            val taken = HashMap<Int, String>()
            for (b in group.sortedBy { it.key }) {
                var s = (b.key.hashCode() and 0x7fffffff) % slots
                var guard = 0
                while (taken.containsKey(s) && guard < slots) { s = (s + 1) % slots; guard++ }
                taken[s] = b.key
                slotsOf[b.key] = Triple(
                    ilmOf(b.cat),
                    DesignTokens.COVER_TONE_ORDER[s % DesignTokens.COVER_TONE_ORDER.size],
                    DesignTokens.COVER_ORNA_FIX[b.key]
                        ?: ((s / DesignTokens.COVER_TONE_ORDER.size) % DesignTokens.COVER_ORNAMENTS),
                )
            }
        }
        // لافتة الحجم الصغير: أول كلمة، ولو مشتركة مع كتاب تاني بنزوّد كلمة لحد ما تبقى فريدة.
        val labels = labelsByWords(books)
        // العائلة من ترتيب المفاتيح الأبجدي: أي كتابين متجاورين (أو بينهم أقل من 6 مراكز في
        // شبكة لحد 5 أعمدة) عائلاتهم مختلفة. نفس الترتيب في سكريبت المعاينة بالحرف.
        val famOf = HashMap<String, Pair<Int, Int>>(books.size * 2)
        books.sortedBy { it.key }.forEachIndexed { i, b ->
            famOf[b.key] = (i % DesignTokens.COVER_FAMILIES) to ((i / DesignTokens.COVER_FAMILIES) % DesignTokens.COVER_TONE_STEPS)
        }
        for (b in books) {
            val t = slotsOf[b.key] ?: continue
            val f = famOf[b.key] ?: (0 to 0)
            out[b.key] = Art(t.first, b.name, tone = t.second, orna = t.third,
                compactLabel = labels[b.key] ?: b.name, fam = f.first, ti = f.second)
        }
        return out
    }

    /**
     * لافتة الحجم الصغير: الكلمة الأقل تكرارًا في عناوين المكتبة بين أول كلمتين (الأكتر تمييزًا)،
     * والتعادل للمتأخرة — العربية بتحط المميِّز بعد العام. «والصفات» بتتعرض «الصفات».
     * لو مشترك: نزوّد الكلمة اللي بعدها، وبعدها سنة الوفاة، وبعدها رقم نسخة.
     */
    fun labelsByWords(books: List<OiBook>): Map<String, String> {
        val words = books.associate { it.key to it.name.trim().split(Regex("\\s+")).filter { w -> w.isNotEmpty() } }
        val df = HashMap<String, Int>(books.size * 4)
        for (w in words.values) for (u in w.toSet()) df[u] = (df[u] ?: 0) + 1
        val order = words.mapValues { (_, w) ->
            (0 until minOf(2, w.size)).sortedWith(compareBy({ df[w[it]] ?: 0 }, { -it }))
        }
        fun pick(w: List<String>, i: Int): String {
            val s = w[i]
            return if (s.length > 3 && s.startsWith("و")) s.substring(1).trim('،', ':', '؛', '.', '»', '«') else s.trim('،', ':', '؛', '.', '»', '«')
        }
        val out = HashMap<String, String>(books.size * 2)
        for ((k, w) in words) out[k] = if (w.isEmpty()) "" else pick(w, order[k]?.firstOrNull() ?: 0)
        fun dupKeys(): List<String> {
            val c = HashMap<String, Int>()
            for (v in out.values) c[v] = (c[v] ?: 0) + 1
            return out.filter { (c[it.value] ?: 0) > 1 }.keys.toList()
        }
        for (extra in 1..2) {
            for (k in dupKeys()) {
                val w = words[k] ?: continue
                val o = order[k] ?: continue
                if (o.size > extra) out[k] = (0..extra).joinToString(" ") { pick(w, o[it]) }
                else if (w.size > 1) out[k] = w.take(2).joinToString(" ")
            }
        }
        for (k in dupKeys()) {
            val b = books.firstOrNull { it.key == k } ?: continue
            val y = yearsOf(b)
            if (y.isNotEmpty()) out[k] = (out[k] ?: "") + " · " + y
        }
        for (b in books) {
            val lab = out[b.key] ?: continue
            if (lab.length <= DesignTokens.COVER_COMPACT_LABEL_MAX_CHARS) continue
            val w = words[b.key] ?: continue
            out[b.key] = if (w.isEmpty()) lab else pick(w, order[b.key]?.firstOrNull() ?: 0)
        }
        val byShort = books.groupBy { out[it.key] ?: "" }.toSortedMap()
        for ((lab, group) in byShort) {
            if (group.size < 2) continue
            group.sortedBy { it.key }.forEachIndexed { i, b ->
                out[b.key] = lab + " " + "١٢٣٤٥٦٧٨٩"[minOf(i, 8)]
            }
        }
        return out
    }

    /** ألوان الغلاف في الوضع الفاتح أو الغامق: نفس العلم، ورق وحبر بيتقلبوا. */
    fun colors(a: Art, dark: Boolean): CoverColors {
        val t = a.tone.coerceIn(0, DesignTokens.COVER_TONE_STEPS - 1)
        // الدرجة بتلفّ حوالين درجة العلم (±) وبتحرّك التشبع والإضاءة على سلّم واحد — عيلة واحدة.
        // الصبغة بتاعة الكتاب من قوس علمه (بيتوزّع على ٣٦٠° بعدد كتب العلم)، والشيب لوحده بيفضل بصبغة العلم.
        val slot = (t * DesignTokens.COVER_ORNAMENTS + a.orna) * 37 % (DesignTokens.COVER_TONE_STEPS * DesignTokens.COVER_ORNAMENTS)
        val h = a.fam * DesignTokens.COVER_FAMILY_HUE_STEP + DesignTokens.COVER_FAMILY_HUE_OFFSET
        val toneS = if (dark) DesignTokens.COVER_TONE_DARK_S else DesignTokens.COVER_TONE_S
        val toneL = if (dark) DesignTokens.COVER_TONE_DARK_L else DesignTokens.COVER_TONE_L
        // العائلة من ترتيب الكتاب والدرجة جواها: المتجاورين 60 على الأقل، واللي نفس العائلة
        // بينهم 6 مراكز. الغامق في شريط سطوع 0.48-0.28 عشان اللون يبان.
        val ti = a.ti.coerceIn(0, DesignTokens.COVER_TONE_STEPS - 1)
        val pageC = if (dark)
            hsl(h, DesignTokens.COVER_TONE_DARK_S2 + DesignTokens.COVER_TONE_DARK_S2_STEP * ti,
                DesignTokens.COVER_TONE_DARK_L2 - DesignTokens.COVER_TONE_DARK_L2_STEP * ti)
        else
            hsl(h, DesignTokens.COVER_TONE_LIGHT_S + DesignTokens.COVER_TONE_LIGHT_S_STEP * ti,
                DesignTokens.COVER_TONE_LIGHT_L - DesignTokens.COVER_TONE_LIGHT_L_STEP * ti)
        val spineC = hsl(h, 0.60f, if (dark) 0.52f + 0.01f * t else 0.26f + 0.02f * t)
        val ink = if (dark) DesignTokens.COVER_DARK_INK else DesignTokens.COVER_LIGHT_INK
        val gold = if (dark) DesignTokens.COVER_DARK_GOLD else DesignTokens.COVER_LIGHT_GOLD
        val chip = if (dark) DesignTokens.COVER_DARK_CHIP else DesignTokens.COVER_LIGHT_CHIP
        // شريط الزخرفة: نفس السلّم بدرجة مشتقّة من رقم الزخرفة (وش الأحرف ±٩°)،
        // فالكتابين اللي بيهمهم نفس الدرجة وبس بيتفرّقوا بالشريطين (~١٨٪ من المساحة).
        val bh = a.ilm.hue + DesignTokens.COVER_ORNA_BAND_HUE_STEP * (a.orna - (DesignTokens.COVER_ORNAMENTS - 1) / 2f)
        val bandL = if (dark) DesignTokens.COVER_ORNA_BAND_DARK_L else toneL
        val bi = a.orna % bandL.size
        return CoverColors(
            page = pageC,
            ink = hsl(h, ink[0], ink[1]),
            spine = spineC,
            gold = hsl(DesignTokens.COVER_GOLD_HUE, gold[0], gold[1]),
            chip = hsl(a.ilm.hue, chip[0], chip[1]),
            band = hsl(bh, if (dark) DesignTokens.COVER_ORNA_BAND_DARK_S else toneS[bi], bandL[bi]),
        )
    }

    /**
     * المؤلف من بيانات الكتاب نفسها: سطر الرخصة بيبدأ بـ«<اسم الكتاب> - <المؤلف> (ت …هـ) والنص …».
     * «مؤلف الكتاب» نص بديل في المصدر مش اسم، فمايتعرضش على الغلاف.
     */
    fun authorOf(b: OiBook): String =
        // 2026-12-21 (مقيس): `author_ar` كان مكتوب على ١٨٦ كتاب ومحدش بيقراه، فـ١٨٤ كتاب
        // كانوا بيقولوا «المؤلف غير موثّق» والمؤلف موثّق في الكتالوج. المصدر الصريح أولى من الاستخراج.
        listOf(validAuthor(b.authorAr), authorFromLic(b.lic), authorFromNote(b.note), authorFromTitle(b))
            .firstNotNullOfOrNull { it.ifEmpty { null } } ?: ""

    /**
     * المؤلف من الرخصة، بأربع صيغ في الفهرس: «<الكتاب> - <الاسم> (ت …)» · «…؛ المؤلف: <الاسم> (ت …)» ·
     * «<الاسم> (ت …) والنص…» · «<الكتاب> (ت …): <الاسم>». وغير الأربعة دول مفيش اسم، فبيفضل فاضي —
     * مفيش اسم بيتخترع ولا بيتقرا من اسم ملف المصدر.
     */
    private fun authorFromLic(lic: String): String {
        var head = lic.substringBefore(" والنص").substringBefore("، والنص")
        val tag = head.indexOf("المؤلف:")
        if (tag >= 0) {
            head = head.substring(tag + "المؤلف:".length)
        } else {
            val dash = head.lastIndexOf(" - ")
            if (dash >= 0) head = head.substring(dash + 3)
        }
        return nameOrEmpty(head.replace(Regex("\\(ت[^)]*\\)"), ""))
    }

    /**
     * الاسم من الهامش لما الرخصة تسيبه بديل: «الآجري (ت 360هـ)» · «(ت 852هـ) ابن حجر» ·
     * «تفسير البغوي — الحسين بن مسعود الفراء (ت 516هـ)» (الاسم بعد الشرطة).
     */
    private fun authorFromNote(note: String): String {
        // الاسم ممكن يكون مكتوب قبل «(المتوفى: …)» مش قبل «(ت …)» — بنشيل الأقواس الأول.
        val flat = note.replace(Regex("\\((?:المتوفى|ت)[^)]*\\)"), " ")
        Regex("للإمام\\s+([^·—]+)").find(note)?.let { return nameOrEmpty(it.groupValues[1]) }
        if (note.contains("(المتوفى") && !note.trim().startsWith("(ت")) {
            val head = flat.trim().split(" — ", " · ").firstOrNull().orEmpty()
            val cand = nameOrEmpty(head.split(" ").take(5).joinToString(" "))
            if (cand.isNotEmpty()) return cand
        }
        Regex("^\\(ت[^)]*\\)\\s*(.+)$").find(note)?.let { return nameOrEmpty(it.groupValues[1]) }
        val before = Regex("^(.*?)\\(ت[^)]*\\)").find(note)?.groupValues?.get(1).orEmpty()
        if (before.isBlank()) return ""
        return nameOrEmpty(before.trim().substringAfterLast(" — "))
    }

    /**
     * بيتشال الشرح اللي حوالين الاسم، و«مؤلف الكتاب» نص بديل في المصدر مش اسم.
     * سقف خمس كلمات وأربعين حرفًا: اللي أطول من كده نَسَب كامل مش سطر مؤلف على غلاف.
     */
    private fun nameOrEmpty(raw: String): String {
        var s = raw.trim().trimStart(':').trim().trimEnd('،', '؛', ' ')
        for (sep in listOf(" — ", " · ", "؛", "،")) {
            val i = s.indexOf(sep)
            if (i > 0) s = s.substring(0, i).trim()
        }
        // نَسَب طويل («محمد بن حبان بن أحمد بن حبان…»): أول مقطعين هو الاسم المتعارف عليه،
        // والاسم الكامل بيفضل في الفهرس زي ما هو (BookCoverTest بيتحقق منه).
        Regex("^(\\S+ بن \\S+)").find(s)?.let { if (s.split(" ").size > 5) s = it.groupValues[1] }
        val words = s.split(" ").count { it.isNotEmpty() }
        return if (s == "مؤلف الكتاب" || s == "المؤلف" || s.length < 3 || s.length > 40 || words > 5) "" else s
    }

    /** أنواع كتب في عنوانها اسم مؤلفها: «سنن <الاسم>» · «موطأ <الاسم>». قايمة مقفولة، مش تخمين من أي عنوان. */
    private val titlePrefixes = listOf("سنن الإمام ", "موطأ الإمام ", "سنن ", "موطأ ")

    private fun stripTitlePrefix(s: String): String? {
        val p = titlePrefixes.firstOrNull { s.startsWith(it) } ?: return null
        var t = s.substring(p.length).trim()
        for (sep in listOf(" · ", " — ", "برواية", "،", "؛", "(", ":")) {
            val i = t.indexOf(sep)
            if (i > 0) t = t.substring(0, i).trim()
        }
        return t
    }

    /**
     * آخر ملجأ: الاسم من العنوان بالحرف، بلا زيادة. ولو العنوان جايب نَسَب («مالك بن أنس») بناخد
     * عنوان الكتاب نفسه («موطأ الإمام مالك» ← «مالك»)، لأن النَّسَب مش الاسم المتعارف عليه على غلاف.
     */
    private fun authorFromTitle(b: OiBook): String {
        val fromNote = stripTitlePrefix(b.note)
        if (fromNote != null && !fromNote.contains(" بن ") && fromNote.length in 3..40) return fromNote
        val fromName = stripTitlePrefix(b.name) ?: return ""
        return if (fromName.length in 3..40) fromName else ""
    }

    private val BAD_AUTHOR = Regex("(OpenITI|BY-SA|CC BY|CC-BY|http|\\.js|الملك العام|رخصة|مشروع|نسخة|شاملة|الملف|النص الرقمي|مكتبة|ترويسة|Shamela)")

    /** اسم مؤلف حقيقي: مش نص ترخيص ولا مسار ملف ولا «نسخة». صفر اسم مخترع. */
    private fun validAuthor(a: String): String {
        if (a.length < 3 || a.length > 40) return ""
        if (BAD_AUTHOR.containsMatchIn(a)) return ""
        if (!a.any { it in '\u0621'..'\u064A' }) return ""
        return a
    }

    /** سنة الوفاة زي ما هي في الفهرس: «(ت ١١٨٢ هـ)» ← «توفي ١١٨٢هـ». فاضية لو الفهرس مش ذاكرها. */
    fun yearsOf(b: OiBook): String {
        // الرقم لازم ييجي بعد «ت» مباشرة: «(تحقق ١٠ ديسمبر ٢٠٢٦)» تاريخ تحقق مش سنة وفاة.
        val re = Regex("\\(ت\\s*([0-9٠-٩][^)]*)\\)")
        val m = re.find(b.note) ?: re.find(b.lic)
        if (m == null) return ""
        val digits = ar(m.groupValues[1].trim()).replace(Regex("\\s+هـ"), "هـ")
        return "توفي " + digits
    }

    /** HSL ← Color. التشبع والإضاءة من التوكنز، والدرجة من العلم. */
    fun hsl(h: Float, s: Float, l: Float): Color {
        val hh = ((h % 360f) + 360f) % 360f
        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((hh / 60f) % 2f - 1f))
        val m = l - c / 2f
        val r: Float
        val g: Float
        val b: Float
        when {
            hh < 60f -> { r = c; g = x; b = 0f }
            hh < 120f -> { r = x; g = c; b = 0f }
            hh < 180f -> { r = 0f; g = c; b = x }
            hh < 240f -> { r = 0f; g = x; b = c }
            hh < 300f -> { r = x; g = 0f; b = c }
            else -> { r = c; g = 0f; b = x }
        }
        return Color(r + m, g + m, b + m)
    }

    /** إضاءة نسبية (WCAG) — بتُستخدم لقياس التباين، مش للرسم. */
    fun luminance(c: Color): Float {
        fun lin(v: Float): Float = if (v <= 0.03928f) v / 12.92f else ((v + 0.055f) / 1.055f).toDouble().pow(2.4).toFloat()
        return 0.2126f * lin(c.red) + 0.7152f * lin(c.green) + 0.0722f * lin(c.blue)
    }

    /** نسبة التباين بين لونين (١:١ ← ٢١:١). */
    fun contrast(a: Color, b: Color): Float {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
    }
}

/** قوس ركن واحد: ربع دايرة بيفتح ناحية جوّه الغلاف. */

/**
 * زخرفة الغلاف: نمط من [DesignTokens.COVER_ORNAMENTS] في شريط الرأس وشريط الذيل بس.
 * الحدود من التوكنز (فوق العنوان وتحت السنة) — الزخرفة مبتقربش من النص، لأن العنوان أهم منها.
 */
private fun DrawScope.drawCoverOrnament(orna: Int, gold: Color, band: Color?, strokePx: Float, spineW: Float, inset: Float) {
    val w = size.width
    val h = size.height
    val x0 = inset
    val x1 = w - spineW - inset * 0.6f
    if (x1 <= x0) return
    val paint = gold.copy(alpha = DesignTokens.COVER_ORNA_ALPHA)
    val bands = listOf(
        h * DesignTokens.COVER_ORNA_TOP0 to h * DesignTokens.COVER_ORNA_TOP1,
        h * DesignTokens.COVER_ORNA_BOT0 to h * DesignTokens.COVER_ORNA_BOT1,
    )
    val step = (x1 - x0) / 9f
    for ((ya, yb) in bands) {
        // الشريط نفسه بيتصبغ قبل النقش: مساحة ثابتة بتفرّق أى كتابين مهما قربت درجتهم.
        // في الحجم الصغير الشريط بيتشال (مساحته كبيرة على ٤٨dp) والنقش بيفضل.
        if (band != null) drawRect(band, Offset(0f, ya), Size(w - spineW, yb - ya))
        val cy = (ya + yb) / 2f
        val q = (yb - ya) * 0.45f
        when (orna % DesignTokens.COVER_ORNAMENTS) {
            0 -> { // خطوط رأسية
                var x = x0
                while (x <= x1) { drawLine(paint, Offset(x, ya), Offset(x, yb), strokePx); x += step }
            }
            1 -> { // زجزاج
                val path = Path()
                var x = x0
                var up = true
                path.moveTo(x, if (up) ya else yb)
                while (x <= x1) {
                    path.lineTo(x, if (up) ya else yb)
                    up = !up
                    x += step
                }
                drawPath(path, paint, style = Stroke(strokePx))
            }
            2 -> { // نقط
                var x = x0
                while (x <= x1) { drawCircle(paint, radius = strokePx * 1.6f, center = Offset(x, cy)); x += step }
            }
            3 -> { // معينات
                var x = x0
                while (x <= x1) {
                    val path = Path()
                    path.moveTo(x, cy - q); path.lineTo(x + q, cy); path.lineTo(x, cy + q); path.lineTo(x - q, cy)
                    path.close()
                    drawPath(path, paint, style = Stroke(strokePx))
                    x += step * 1.2f
                }
            }
            4 -> { // متقاطع
                drawLine(paint, Offset(x0, yb), Offset(x1, ya), strokePx)
                drawLine(paint, Offset(x0, ya), Offset(x1, yb), strokePx)
            }
            5 -> { // ضلع مزدوج
                var x = x0
                while (x <= x1) {
                    drawLine(paint, Offset(x, ya), Offset(x + step * 0.5f, yb), strokePx)
                    drawLine(paint, Offset(x + step * 0.5f, ya), Offset(x, yb), strokePx)
                    x += step
                }
            }
            6 -> { // إطار مزدوج
                drawRect(paint, Offset(x0, ya), Size(x1 - x0, yb - ya), style = Stroke(strokePx))
                drawRect(paint, Offset(x0 + step * 0.3f, ya + q * 0.4f), Size(x1 - x0 - step * 0.6f, (yb - ya) - q * 0.8f), style = Stroke(strokePx))
            }
            7 -> { // مثلثات
                var x = x0
                while (x <= x1) {
                    val path = Path()
                    path.moveTo(x, cy); path.lineTo(x + step * 0.35f, ya); path.lineTo(x + step * 0.7f, cy)
                    drawPath(path, paint, style = Stroke(strokePx))
                    val path2 = Path()
                    path2.moveTo(x, cy); path2.lineTo(x + step * 0.35f, yb); path2.lineTo(x + step * 0.7f, cy)
                    drawPath(path2, paint, style = Stroke(strokePx))
                    x += step * 0.9f
                }
            }
            8 -> { // سلسلة دواير
                var x = x0
                while (x <= x1) {
                    drawCircle(paint, radius = (yb - ya) * 0.22f, center = Offset(x, cy), style = Stroke(strokePx))
                    x += step * 1.1f
                }
            }
            else -> { // نجوم صغيرة
                var x = x0
                while (x <= x1) {
                    val r = (yb - ya) * 0.30f
                    for (k in 0 until 5) {
                        val a1 = (Math.PI * 2.0 * k / 5.0 - Math.PI / 2.0).toFloat()
                        val a2 = a1 + (Math.PI * 2.0 / 5.0).toFloat()
                        drawLine(paint, Offset(x + r * cos(a1), cy + r * sin(a1)),
                            Offset(x + r * cos(a2), cy + r * sin(a2)), strokePx)
                    }
                    x += step * 1.3f
                }
            }
        }
    }
}

/**
 * الإطار الذهبي المزدوج + قوس في الأربع أركان + الكعب. بيترسم كله في طبقة واحدة تحت النص،
 * فمفيش زخرفة بتعدّي من ورا الكلام (ده كان عيب مقيس في الدورة الأولى).
 */
private fun DrawScope.drawCoverFrame(page: Color, spine: Color, gold: Color, strokePx: Float) {
    val w = size.width
    val h = size.height
    val spineW = w * DesignTokens.COVER_SPINE_FRAC
    // حافة الأوراق على الشمال (الكتاب مش مربع).
    for (k in 0 until DesignTokens.COVER_PAGE_EDGE_LINES) {
        val x = w * DesignTokens.COVER_PAGE_EDGE_FRAC + k * strokePx
        drawLine(
            color = Color.White.copy(alpha = DesignTokens.COVER_PAGE_EDGE_ALPHA),
            start = Offset(x, h * DesignTokens.COVER_CAP_FRAC),
            end = Offset(x, h - h * DesignTokens.COVER_CAP_FRAC),
            strokeWidth = strokePx,
        )
    }
    // الكعب على اليمين (اتجاه عربي) + حزم ذهبية.
    drawRect(color = spine, topLeft = Offset(w - spineW, 0f), size = Size(spineW, h))
    drawLine(
        color = gold.copy(alpha = DesignTokens.COVER_GOLD_LINE_ALPHA),
        start = Offset(w - spineW, 0f), end = Offset(w - spineW, h), strokeWidth = strokePx,
    )
    for (fy in DesignTokens.COVER_SPINE_BAND_AT) {
        val y = h * fy
        drawLine(
            color = gold.copy(alpha = DesignTokens.COVER_GOLD_CORNER_ALPHA),
            start = Offset(w - spineW + spineW * 0.18f, y), end = Offset(w - spineW * 0.18f, y),
            strokeWidth = strokePx,
        )
    }
    // طاقية رأس وذيل.
    val cap = h * DesignTokens.COVER_CAP_FRAC
    drawRect(color = spine, topLeft = Offset(0f, 0f), size = Size(w - spineW, cap))
    drawRect(color = spine, topLeft = Offset(0f, h - cap), size = Size(w - spineW, cap))
    // إطار ذهبي واحد رقيق جوه الصفحة (مش على الكعب).
    val f1 = w * DesignTokens.COVER_FRAME_FRAC
    drawRect(
        color = gold.copy(alpha = DesignTokens.COVER_GOLD_FRAME_ALPHA),
        topLeft = Offset(f1, f1),
        size = Size(w - spineW - f1 * 2f, h - f1 * 2f),
        style = Stroke(strokePx),
    )
}


/** شارة الكتاب اللي نصه في حزمة المحتوى: قرص غامق بحلقة ذهبية وسهم تنزيل. */
private fun DrawScope.drawPackBadge(gold: Color, compact: Boolean, strokePx: Float) {
    val w = size.width
    val h = size.height
    val spineW = w * DesignTokens.COVER_SPINE_FRAC
    val r = w * (if (compact) 0.13f else DesignTokens.COVER_PACK_BADGE_FRAC)
    val cx = w * DesignTokens.COVER_PACK_BADGE_INSET_FRAC + r
    val cy = h - h * DesignTokens.COVER_PACK_BADGE_INSET_FRAC * 1.8f - r
    drawCircle(color = Color(0xEE141416), radius = r, center = Offset(cx, cy))
    drawCircle(color = gold, radius = r, center = Offset(cx, cy), style = Stroke(strokePx))
    drawLine(gold, Offset(cx, cy - r * 0.50f), Offset(cx, cy + r * 0.15f), strokePx)
    drawLine(gold, Offset(cx - r * 0.38f, cy - r * 0.08f), Offset(cx, cy + r * 0.30f), strokePx)
    drawLine(gold, Offset(cx + r * 0.38f, cy - r * 0.08f), Offset(cx, cy + r * 0.30f), strokePx)
}

/**
 * غلاف كتاب واحد.
 *
 * [big] = الغلاف المكبّر (صفحة الكتاب). الغلاف اللي عرضه أصغر من [DesignTokens.COVER_COMPACT_MAX_DP]
 * بيدخل وضعًا مصغّرًا: أول كلمة من العنوان بحجم مقروء + لون العلم + الإطار، لأن النص الصغير على ٤٨dp بيبقى نقط.
 */
@Composable
fun BookCover(
    book: OiBook,
    art: BookCoverArt.Art,
    d: ZadIdentity.Direction,
    dark: Boolean,
    modifier: Modifier = Modifier,
    big: Boolean = false,
    tag: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = remember(art, dark) { BookCoverArt.colors(art, dark) }
    val author = remember(book) {
        // اسم أطول من سطر الغلاف بياخد أول كلمتين — القصّ بالحرف بيسيب «…»، و«…» مش بتظهر على غلاف.
        val full = BookCoverArt.authorOf(book).ifEmpty { DesignTokens.COVER_AUTHOR_FALLBACK }
        if (full.length <= DesignTokens.COVER_AUTHOR_MAX_CHARS) full
        else {
            val ws = full.split(' ').take(2).toMutableList()
            // «عبد الرحمن بن» مش اسم — بنشيل أداة النسب لو وقعت في الآخر
            if (ws.size > 1 && ws.last() in listOf("بن", "بنت", "أبو", "ابن")) ws.removeAt(ws.size - 1)
            ws.joinToString(" ")
        }
    }
    val years = remember(book) { BookCoverArt.yearsOf(book) }
    // الكتاب اللي نصه في حزمة المحتوى: علامة على الغلاف نفسه، مش صف بيفتح على «استورد الحزمة».
    val needsPack = remember(book) { runCatching { Oi.needsPack(book) }.getOrDefault(false) }
    val shape = RoundedCornerShape(dpx(DesignTokens.COVER_RADIUS_DP.toFloat()))
    val clickable = if (onClick == null) Modifier else Modifier.zadClickable { onClick() }
    val tagged = if (tag == null) Modifier else Modifier.testTag(tag)
    BoxWithConstraints(
        modifier
            .aspectRatio(DesignTokens.COVER_ASPECT)
            .shadow(dpx(DesignTokens.COVER_SHADOW_DP), shape)
            .clip(shape)
            .background(colors.page)
            .then(clickable)
            .then(tagged)
    ) {
        val wDp = maxWidth.value
        val compact = wDp < DesignTokens.COVER_COMPACT_MAX_DP
        val strokePx = with(LocalDensity.current) { dpx(DesignTokens.COVER_RIM_DP).toPx() }
        Canvas(Modifier.fillMaxSize()) {
            drawCoverFrame(colors.page, colors.spine, colors.gold, strokePx)
            // الزخرفة في شريطي الرأس والذيل، فوق الإطار ومش على منطقة النص.
            drawCoverOrnament(
                orna = art.orna,
                gold = colors.gold,
                band = if (compact) null else colors.band,
                strokePx = strokePx,
                spineW = size.width * DesignTokens.COVER_SPINE_FRAC,
                inset = size.width * DesignTokens.COVER_FRAME2_FRAC,
            )
            if (needsPack) drawPackBadge(colors.gold, compact, strokePx)
        }
        if (compact) {
            // ٤٨dp: مفيش نص صغير — أول كلمة من العنوان بحجم مقروء، والباقي لون وإطار.
            Column(
                Modifier.fillMaxSize().padding(start = dpx(wDp * DesignTokens.COVER_PAD_FRAC), end = dpx(wDp * (DesignTokens.COVER_PAD_FRAC + DesignTokens.COVER_SPINE_FRAC))),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // اللافتة بدور CAPTION على ٣ سطور. لو النص لسه مش داخل الصندوق (كلمة أوسع من
                // عرضه) بننزل بالمقاس درجة لحد أرضية التوكن — قياس من الرسم الحقيقي نفسه، مش تقدير.
                // كده «…» مش بتظهر على ولا كتاب على ٤٨.
                val capSp = d.type.of(ZadIdentity.Role.CAPTION).size
                var sizeSp by remember(art.compactLabel) { mutableStateOf(capSp) }
                Text(
                    text = art.compactLabel,
                    color = colors.ink,
                    fontSize = spx(sizeSp),
                    lineHeight = spx(sizeSp * 1.5f),
                    maxLines = 3,
                    // الأرضية بقت ١٢sp، فلو الكلمة متسعتش بنقصّها بعلامة، مش بنصغّر لـ٨.
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    onTextLayout = { layout ->
                        if (layout.hasVisualOverflow && sizeSp > DesignTokens.COVER_COMPACT_MIN_SP) {
                            sizeSp = (sizeSp - 1f).coerceAtLeast(DesignTokens.COVER_COMPACT_MIN_SP)
                        }
                    },
                )
            }
            return@BoxWithConstraints
        }
        val padStart = wDp * DesignTokens.COVER_PAD_FRAC
        val padEnd = wDp * (DesignTokens.COVER_PAD_FRAC + DesignTokens.COVER_SPINE_FRAC)
        val textBottom = wDp * DesignTokens.COVER_TEXT_BOTTOM_FRAC
        Column(
            Modifier
                .fillMaxSize()
                .padding(start = dpx(padStart), end = dpx(padEnd), top = dpx(wDp * DesignTokens.COVER_TITLE_TOP_FRAC), bottom = dpx(textBottom)),
        ) {
            ZadType(
                text = book.name,
                // سلّم العنوان بأدوار النظام: كل ما العنوان يطول ينزل دور وياخد سطر زيادة —
                // مقيس إن الـ٢٨٩ كلهم بيدخلوا بلا «…» (أطول عنوان ١٢١ حرف).
                role = when {
                    big -> ZadIdentity.Role.HEADLINE
                    book.name.length <= DesignTokens.COVER_TITLE_T1_CHARS -> ZadIdentity.Role.TITLE
                    book.name.length <= DesignTokens.COVER_TITLE_T2_CHARS -> ZadIdentity.Role.BODY
                    book.name.length <= DesignTokens.COVER_TITLE_T3_CHARS -> ZadIdentity.Role.LABEL
                    else -> ZadIdentity.Role.CAPTION
                },
                d = d,
                color = colors.ink,
                maxLines = if (big) DesignTokens.COVER_TITLE_LINES_BIG else when {
                    book.name.length <= DesignTokens.COVER_TITLE_T1_CHARS -> DesignTokens.COVER_TITLE_LINES_T1
                    book.name.length <= DesignTokens.COVER_TITLE_T2_CHARS -> DesignTokens.COVER_TITLE_LINES_T2
                    book.name.length <= DesignTokens.COVER_TITLE_T3_CHARS -> DesignTokens.COVER_TITLE_LINES_T3
                    else -> DesignTokens.COVER_TITLE_LINES_T4
                },
            )
            // الخط الذهبي تحت العنوان: الفاصل الوحيد في الغلاف، وبعرض كتلة النص كلها.
            Spacer(
                Modifier
                    .padding(vertical = dpx(ZadIdentity.space(1)))
                    .fillMaxWidth()
                    .height(dpx(DesignTokens.COVER_RULE_DP))
                    .background(colors.gold)
            )
            // العنوان الطويل (>T3): ٧ سطور مش بتسيب مكان للمؤلف والشيب تحت بعض، فيبقى
            // سطر سفلي واحد — المؤلف في البداية (يمين) والشيب في النهاية (شمال)، وبلا سنة.
            // كده العنوان كامل والشيب ظاهر على كل كتاب، والاتنين مش فوق بعض.
            val longTitle = !big && book.name.length > DesignTokens.COVER_TITLE_T3_CHARS
            val chipPill: @Composable () -> Unit = {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(dpx(DesignTokens.COVER_CHIP_RADIUS_DP.toFloat())))
                        .background(colors.chip)
                        .padding(horizontal = dpx(ZadIdentity.space(3)), vertical = dpx(DesignTokens.COVER_CHIP_PAD_V_DP)),
                ) {
                    ZadType(
                        text = art.ilm.chip,
                        role = ZadIdentity.Role.CAPTION,
                        d = d,
                        color = Color(DesignTokens.COVER_CHIP_INK),
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            if (longTitle) {
                Row(
                    Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(1))),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ZadType(
                        text = author,
                        role = ZadIdentity.Role.CAPTION,
                        d = d,
                        color = colors.ink,
                        maxLines = 1,
                    )
                    chipPill()
                }
            } else {
                ZadType(
                    text = author,
                    role = ZadIdentity.Role.CAPTION,
                    d = d,
                    color = colors.ink,
                    maxLines = 1,
                )
                // شيب العلم في وسط الغلاف: بيقول المعلومة في المكان اللي كان فاضي.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = dpx(wDp * DesignTokens.COVER_CHIP_GAP_FRAC)),
                    contentAlignment = Alignment.Center,
                ) { chipPill() }
            }
            Spacer(Modifier.weight(1f))
            // سنة الوفاة: أصغر سطر في الغلاف، وبتطلع عن الحد السفلي مش ملزوقة فيه.
            // مش بتترسم مع العنوان الطويل: السطر السفلي بقى للمؤلف والشيب.
            if (!longTitle && years.isNotEmpty()) {
                Spacer(Modifier.height(dpx(DesignTokens.COVER_YEAR_LIFT_DP)))
                ZadType(
                    text = years,
                    role = ZadIdentity.Role.CAPTION,
                    d = d,
                    color = colors.ink.copy(alpha = DesignTokens.COVER_YEAR_ALPHA),
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * شبكة أغطية الكتب — عمودين على شاشة عادية، وأكتر على شاشة أعرض، والعدد بيتحسب من
 * [DesignTokens.COVER_MIN_W_DP] مش مكتوب.
 *
 * [onOpen] بياخد رقم الكتاب في القايمة (نفس اللي التاج بيستخدمه) والكتاب نفسه، و[tagOf] بيدي تاج كل غلاف
 * عشان العقد القديم (`<tag>_book_<i>` و`<tag>_need_<i>`) يفضل زي ما هو والتستات ما تتكسرش.
 */
@Composable
fun BookCoversGrid(
    books: List<OiBook>,
    art: Map<String, BookCoverArt.Art>,
    d: ZadIdentity.Direction,
    dark: Boolean,
    tagOf: (Int, OiBook) -> String,
    onOpen: (Int, OiBook) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cols = (maxWidth.value / DesignTokens.COVER_MIN_W_DP).toInt().coerceIn(1, 4)
        val rows = (books.size + cols - 1) / cols
        val gap = dpx(ZadIdentity.space(DesignTokens.COVER_GRID_GAP_STEP))
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = dockReserve()),
        ) {
            items(count = rows, key = { r -> "cover_row_" + r }) { r ->
                Row(Modifier.fillMaxWidth().padding(vertical = dpx(ZadIdentity.space(1)))) {
                    for (c in 0 until cols) {
                        val i = r * cols + c
                        val b = books.getOrNull(i)
                        if (b == null) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            val a = art[b.key] ?: BookCoverArt.Art(BookCoverArt.ilmOf(b.cat), b.name)
                            BookCover(
                                book = b,
                                art = a,
                                d = d,
                                dark = dark,
                                modifier = Modifier.weight(1f),
                                tag = tagOf(i, b),
                                onClick = { onOpen(i, b) },
                            )
                        }
                        if (c < cols - 1) Spacer(Modifier.width(gap))
                    }
                }
            }
        }
    }
}
