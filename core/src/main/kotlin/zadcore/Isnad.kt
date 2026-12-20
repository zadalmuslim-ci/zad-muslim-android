/* © زاد المسلم · 2026 */
package zadcore

/**
 * استخراج السند من نص الحديث — دالة نقية: مدخلها نص، ومخرجها رجال السند والمتن.
 *
 * ليه دالة نقية: نفس النص لازم يطلّع نفس السند على الجهاز وفي التست، وبلا بيانات مشحونة وبلا أندرويد،
 * فالتست بيقيس المنطق نفسه مش الملفات. أي حاجة محتاجة الكوربس (حال الراوي، التخريج) بتتبني فوقها بره الملف ده.
 *
 * اللي بيعمله:
 *  - بيقرا صيغ الأداء: حدثنا · حدثني · أخبرنا · أخبرني · أنبأنا · نبأنا · عن · قال · قالت · سمعت · روى · ذكر · بلغني.
 *  - بيمشي على السلسلة لحد ما يلاقي النبي (رسول الله / النبي / نبي الله) أو لحد ما يلاقي مقطع مش اسم (المتن).
 *  - الأسماء بألقابها وأنسابها زي ما هي في النص: «محمد بن جبير بن مطعم» راوٍ واحد مش تلاتة، و«أبو هريرة» و«ابن شهاب» زي ما كتبهم المصنف.
 *  - بيرجّع المتن نصًّا من النص الأصلي نفسه (نفس الحروف والتشكيل)، مش نسخة مطبَّعة.
 *
 * اللي **مش** بيعمله: مش بيقول حال راوٍ ولا بيخترع رتبة. الحال مش موجود في النص، فمش هيطلع من هنا.
 * الانقطاع بيتقال بس لما النص نفسه يقول حاجة صريحة: «عن رجل»، «عن بعض أصحابه»، «بلغني»، أو «عن» ورا «عن»
 * بلا اسم بينهم. سند سليم بيطلع `gaps` فاضية — ومش بنقول «متصل» لأن ده حكم محتاج قاعدة رجال.
 */

/** راوٍ في السلسلة: الاسم كما هو في النص، وصيغة الأداء اللي قبله، وموضعه في النص الأصلي. */
class Narrator(val name: String, val via: String, val start: Int, val end: Int)

/** موضع انقطاع ظاهر في النص نفسه: العبارة اللي قالتها، وموضعها. */
class ChainGap(val at: Int, val phrase: String)

/** نتيجة الاستخراج: السلسلة والمتن وحالة القراءة. */
class IsnadParse(
    val narrators: List<Narrator>,
    val matn: String,
    val matnAt: Int,
    val gaps: List<ChainGap>,
    val status: String,
) {
    /** سند حقيقي = راويان على الأقل قبل المتن. راوٍ واحد (النبي وحده) مش سند. */
    val hasChain: Boolean get() = narrators.size >= 2

    /** المتن من غير سند. لو مفيش متن (نص كله سند) بيرجّع النص زي ما هو. */
    val matnOnly: String get() = if (matn.isBlank()) "" else matn
}

object IsnadParser {

    const val OK = "ok"
    const val NO_CHAIN = "no-chain"
    const val EMPTY = "empty"

    /** التحليل وقف على سقف الوقت: الحالة بتتقال صريحة بدل ما الشاشة تتجمّد. */
    const val TIMEOUT = "timeout"

    /**
     * أقصى زمن لتحليل سند واحد بالمللي ثانية.
     *
     * [parse] بتتنادى جوه Compose على الـmain thread (HadithText.kt)، فأي نص بياخد وقت غير محدود = ANR.
     * السقف دفاعي: أطول نص في المكتبة بيتحلّل في أقل من مللي، والسقف موجود عشان أي نص جديد ما يعلّقش.
     */
    const val MAX_MILLIS = 50L

    /** صيغ الأداء — الشكل المطبَّع (أ→ا · ى→ي · ة→ه · بلا تشكيل). */
    /**
     * تطبيع كلمة واحدة بنفس قواعد [normalize] — الثوابت دي بتتقارن بكلمات **مطبَّعة**، فبتتكتب
     * بإملائها الصحيح هنا وتتطبَّع مرة واحدة وقت التحميل. (الكتابة المطبَّعة داخل الكود بتطلع خطأ إملائي
     * في بوابة التدقيق، والكتابة الصحيحة من غير تطبيع ما بتطابقش.)
     */
    private fun normWord(w: String): String {
        val sb = StringBuilder(w.length)
        for (c in w) {
            when {
                isDiacritic(c) -> {}
                c == 'أ' || c == 'إ' || c == 'آ' || c == 'ٱ' -> sb.append('ا')
                c == 'ى' -> sb.append('ي')
                c == 'ة' -> sb.append('ه')
                c == 'ؤ' -> sb.append('و')
                c == 'ئ' -> sb.append('ي')
                c == 'ک' -> sb.append('ك')
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun normed(vararg words: String): Set<String> = words.map { normWord(it) }.toSet()

    private val VIA: Set<String> = normed(
        "حدثنا", "حدثني", "حدثناه", "حدثنيه", "حدثناهم", "حدثتنا", "حدثتني",
        "أخبرنا", "أخبرني", "أخبرناه", "أخبرنيه", "أخبرتنا", "أخبرتني", "أخبر", "أخبرت",
        "أنبأنا", "أنبأني", "أنبأناه", "نبأنا", "نبأني", "نبأ",
        "عن", "قال", "قالت", "قالا", "قالوا", "قاله", "يقول", "تقول", "يقولون",
        "سمعت", "سمعنا", "سمع", "سمعتها",
        "روى", "يروي", "رواه", "روي", "ذكر", "يذكر", "ذكرنا",
        "بلغني", "بلغه", "بلغنا",
    )

    /** كلمات رابط بتقع في آخر المقطع ومش من الاسم: «عن» زايدة أو «قال» قبل الصيغة اللي بعدها. */
    private val CONNECTOR: Set<String> = normed(
        "أن", "أنه", "أنها", "أنهم", "إنما", "عن", "قال", "قالت", "يقول", "تقول",
        "سمعت", "ثم", "و", "وهو", "وهي", "حدثنا", "أخبرنا", "أنبأنا",
    )

    /** عبارات الانقطاع الصريحة: النص نفسه بيقول إن في حلقة ناقصة. */
    private val VAGUE: Set<String> = normed(
        "رجل", "رجال", "بعض", "شيخ", "شيوخ", "ناس", "مجهول", "أصحابنا", "غير", "آخر", "آخرين",
    )

    /** علامات إن المقطع بقى كلامًا (متنًا) مش اسمًا — بتُستخدم لما المقطع يبقى جملة مش اسم. */
    private val MATN_CUE: Set<String> = normed(
        "يا", "إنما", "إذا", "كلما", "قالوا", "كنا", "كان", "كانت", "نحن", "بينما", "لما", "رأيت",
    )

    /** مقطع بينتهي بحرف جر مش اسم راوٍ: «كنا مع» قبل لفظ النبي هي بداية المتن. */
    private val TRAIL_PREP: Set<String> = normed("مع", "في", "إلى", "عند", "لدى", "بين")

    /** أقصى طول معقول لاسم راوٍ بعدد الكلمات. الاسم اللي أطول من كده هو متن. */
    private const val MAX_NAME_TOKENS = 8

    private class Tok(val s: String, val k: String, val n0: Int, val n1: Int)

    private fun isDiacritic(c: Char): Boolean {
        val t = c.code
        return t in 0x0610..0x061A || t in 0x064B..0x065F || t == 0x0670 || t in 0x06D6..0x06ED ||
            t == 0x0640 || t in 0x08D3..0x08FF || t == 0x0653 || t == 0x0654 || t == 0x0655 ||
            t in 0x200B..0x200F || t == 0x061C || t == 0xFEFF || t == 0x00AD
    }

    private fun isEdgePunct(c: Char): Boolean =
        c == ':' || c == '،' || c == '.' || c == '؛' || c == '«' || c == '»' || c == '"' || c == '\'' ||
            c == '(' || c == ')' || c == '[' || c == ']' || c == '-' || c == '…' || c == '!' || c == '?' ||
            c == '—' || c == '“' || c == '”' || c == '‹' || c == '›'

    /** تطبيع بلا فقدان المواضع: كل حرف مطبَّع معاه موضعه في النص الأصلي. */
    private fun normalize(src: String): Pair<String, IntArray> {
        val sb = StringBuilder(src.length)
        val map = IntArray(src.length + 1)
        var i = 0
        while (i < src.length) {
            val c = src[i]
            var keep = c
            when {
                isDiacritic(c) -> keep = '\u0000'
                c == 'أ' || c == 'إ' || c == 'آ' || c == 'ٱ' -> keep = 'ا'
                c == 'ى' -> keep = 'ي'
                c == 'ة' -> keep = 'ه'
                c == 'ؤ' -> keep = 'و'
                c == 'ئ' -> keep = 'ي'
                c == 'ک' -> keep = 'ك'
            }
            if (keep != '\u0000') {
                sb.append(keep)
                map[sb.length - 1] = i
            }
            i++
        }
        return Pair(sb.toString(), map)
    }

    private fun key(s: String): String {
        var a = 0
        var b = s.length
        while (a < b && isEdgePunct(s[a])) a++
        while (b > a && isEdgePunct(s[b - 1])) b--
        return s.substring(a, b)
    }

    private fun tokens(norm: String): List<Tok> {
        val out = ArrayList<Tok>(64)
        var i = 0
        while (i < norm.length) {
            while (i < norm.length && norm[i].isWhitespace()) i++
            if (i >= norm.length) break
            val s = i
            while (i < norm.length && !norm[i].isWhitespace()) i++
            val raw = norm.substring(s, i)
            out.add(Tok(raw, key(raw), s, i))
        }
        return out
    }

    /** صيغة الأداء في الكلمة: بترجّع الشكل المطبَّع أو null. «وحدثنا» و«فقال» بيتشال منهم الحرف الزايد. */
    private fun viaOf(k: String): String? {
        if (k.isEmpty()) return null
        if (VIA.contains(k)) return k
        if (k.length > 3 && (k[0] == 'و' || k[0] == 'ف') && VIA.contains(k.substring(1))) return k.substring(1)
        return null
    }

    /**
     * أول موضع للفظ النبي في النص كله.
     *
     * كان بيقف عند أول ٨٠ كلمة. أي سند أطول من كده كان بيرجّع -1، فالسلسلة بتكمّل و«رسول الله»
     * بيبقى اسمًا عاديًا؛ وفي نص فيه ١١٧ كلمة ولفظ النبي في الكلمة ٩٠ (مسند أبي يعلى ٣٤) كانت
     * اللفّة بتقف مكانها للأبد. ٧٦ حديثًا في المكتبة كانوا بيضربوا الحالة دي.
     */
    private fun prophetAt(tks: List<Tok>): Int {
        val n = tks.size
        for (i in 0 until n) {
            val k = tks[i].k
            if (k == "النبي" || k == "النبي") return i
            if ((k == "رسول" || k == "نبي") && i + 1 < tks.size && tks[i + 1].k == "الله") return i
        }
        return -1
    }

    private fun prophetEnd(tks: List<Tok>, at: Int): Int {
        var e = at + 1
        if (tks[at].k == "رسول" || tks[at].k == "نبي") e = at + 2
        if (e + 3 < tks.size && tks[e].k == "صلي" && tks[e + 1].k == "الله" &&
            tks[e + 2].k == "عليه" && tks[e + 3].k == "وسلم"
        ) e += 4
        return e
    }

    private fun isProphetPhrase(tks: List<Tok>, i: Int): Boolean =
        tks[i].k == "النبي" || ((tks[i].k == "رسول" || tks[i].k == "نبي") && i + 1 < tks.size && tks[i + 1].k == "الله")

    /**
     * استخراج السند والمتن.
     *
     * `matn` دايمًا جزء من النص الأصلي بنفس حروفه (substring)، فالشاشة بتعرض اللي المصنف كتبه بالظبط.
     * لو النص مش بدايته سند، بيرجّع `status = NO_CHAIN` و`matn` = النص كله، ومش بيخترع سلسلة.
     */
    fun parse(text: String?): IsnadParse {
        if (text.isNullOrBlank()) return IsnadParse(emptyList(), "", 0, emptyList(), EMPTY)
        val (norm, map) = normalize(text)
        val tks = tokens(norm)
        if (tks.isEmpty()) return IsnadParse(emptyList(), "", 0, emptyList(), EMPTY)

        fun span(from: Int, to: Int): IntArray =
            intArrayOf(map[tks[from].n0], map[tks[to - 1].n1 - 1] + 1)

        val narr = ArrayList<Narrator>(12)
        val gaps = ArrayList<ChainGap>(2)
        val pAt = prophetAt(tks)
        var matnTok = -1
        var idx = 0
        var lastVia = ""
        var pendingViaAt = -1
        var sawNameSinceVia = true
        var sawVia = false
        var stop = false

        val t0 = System.nanoTime()
        var guard = 0
        while (idx < tks.size && !stop) {
            // الحارس بيتقاس كل ٢٥٦ لفّة عشان ما يكلّفش وقتًا في الحالة العادية.
            if ((++guard and 0xFF) == 0 && (System.nanoTime() - t0) / 1_000_000L >= MAX_MILLIS) {
                val at0 = text.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
                return IsnadParse(emptyList(), text.trim(), at0, emptyList(), TIMEOUT)
            }
            val v = viaOf(tks[idx].k)
            if (v != null) {
                // «عن» ورا «عن» بلا اسم بينهم = حلقة ناقصة صريحة.
                if (pendingViaAt >= 0 && !sawNameSinceVia && lastVia == "عن" && v == "عن") {
                    gaps.add(ChainGap(map[tks[idx].n0], "عن عن"))
                }
                // «بلغني» نفسها إقرار إن السند وقف: اللي بعدها مش راوٍ سمعه منه اللي قبله.
                if (v == "بلغني" || v == "بلغه" || v == "بلغنا") {
                    gaps.add(ChainGap(map[tks[idx].n0], tks[idx].s))
                }
                lastVia = v
                pendingViaAt = idx
                sawNameSinceVia = false
                sawVia = true
                idx++
                continue
            }
            if (pAt >= 0 && idx == pAt) {
                val pe = prophetEnd(tks, pAt)
                // الاسم هو لفظ النبي وحده: «رسول الله» أو «النبي». الصلاة عليه جوه السند مش جزء من الاسم.
                val nameTo = if (tks[pAt].k == "رسول" || tks[pAt].k == "نبي") pAt + 2 else pAt + 1
                val sp = span(pAt, nameTo)
                narr.add(Narrator(text.substring(sp[0], sp[1]), if (lastVia.isEmpty()) "" else lastVia, sp[0], sp[1]))
                matnTok = pe
                stop = true
                break
            }
            // مقطع الاسم: من هنا لحد صيغة أداء تانية أو لفظ النبي.
            var j = idx
            while (j < tks.size && viaOf(tks[j].k) == null && !isProphetPhrase(tks, j)) j++
            var e = j
            while (e > idx && CONNECTOR.contains(tks[e - 1].k)) e--
            val segLen = e - idx
            if (segLen > 0) {
                var matnHere = segLen > MAX_NAME_TOKENS
                if (!matnHere) {
                    for (q in idx until e) if (MATN_CUE.contains(tks[q].k)) { matnHere = true; break }
                }
                if (!matnHere && segLen >= 2 && TRAIL_PREP.contains(tks[e - 1].k)) matnHere = true
                // لفظ النبي جوه المقطع: السلسلة بتقف عنده ومش بناخده كاسم.
                if (pAt in idx until e) matnHere = false
                if (matnHere && narr.isNotEmpty()) {
                    matnTok = idx
                    stop = true
                    break
                }
                if (matnHere && narr.isEmpty() && segLen > MAX_NAME_TOKENS) {
                    // النص مش بدايته سند أصلًا.
                    return IsnadParse(emptyList(), text.trim(), text.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0), emptyList(), NO_CHAIN)
                }
                val sp = span(idx, e)
                val name = text.substring(sp[0], sp[1]).trim()
                if (name.isNotEmpty()) {
                    narr.add(Narrator(name, lastVia, sp[0], sp[1]))
                    sawNameSinceVia = true
                    for (q in idx until e) {
                        if (VAGUE.contains(tks[q].k)) {
                            gaps.add(ChainGap(map[tks[q].n0], tks[q].s))
                            break
                        }
                    }
                }
            }
            // ضمان التقدّم: idx بيتحرك دايمًا، فمفيش نص يخلّي التحليل يقف في مكانه.
            idx = if (j > idx) j else idx + 1
        }

        // موضع بداية المتن.
        if (matnTok < 0) matnTok = tks.size
        if (pAt >= 0 && stop && matnTok == prophetEnd(tks, pAt)) {
            var m = matnTok
            while (m < tks.size && (tks[m].k == "يقول" || tks[m].k == "تقول" || tks[m].k == "قال" || tks[m].k == "قالت")) m++
            matnTok = m
        }
        // نص بلا أي صيغة أداء ومفيش فيه لفظ النبي = مش سند أصلًا، حتى لو المقطع قصير فشبه اسم.
        if (!sawVia && pAt < 0) {
            val at0 = text.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
            return IsnadParse(emptyList(), text.trim(), at0, emptyList(), NO_CHAIN)
        }
        if (narr.isEmpty()) {
            val at = text.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
            return IsnadParse(emptyList(), text.trim(), at, emptyList(), NO_CHAIN)
        }
        if (matnTok >= tks.size) {
            return IsnadParse(narr, "", text.length, gaps, OK)
        }
        val sp = span(matnTok, tks.size)
        var matnStart = sp[0]
        // بنشيل بس النقطتين والفراغات اللي بعد السند؛ علامات التنصيص بتاعة المتن بتفضل مكانها.
        while (matnStart < sp[1] && (text[matnStart].isWhitespace() || text[matnStart] == ':' ||
                text[matnStart] == '.' || text[matnStart] == '،' || text[matnStart] == '-')) matnStart++
        val matn = text.substring(matnStart).trim()
        return IsnadParse(narr, matn, matnStart, gaps, OK)
    }

    /** المتن وحده — للشاشة اللي بتعرض «المتن فقط». */
    fun matnOf(text: String?): String {
        val p = parse(text)
        return if (p.matn.isBlank()) (text ?: "").trim() else p.matn
    }

    /** عدد رجال السند في النص (صفر لو مفيش سند). */
    fun chainLength(text: String?): Int = parse(text).narrators.size
}
