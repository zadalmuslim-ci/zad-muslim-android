/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import android.os.Build
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily

/**
 * Which font actually draws each character.
 *
 * The theme table declares a font family per theme. Before this file that field was decoration: nothing applied
 * it, so every run drew in the platform default and the declaration measured nothing. Here the declaration becomes
 * a decision: the theme face draws the text when it has every glyph the text needs, and when it does not, the next
 * face in a declared, ordered chain draws it instead. The chain is measured, not assumed.
 *
 * The chain, in order:
 *   1. the face the theme declares (Naskh / Kufi / Sans / Sans Condensed),
 *   2. [Face.QURAN], the comprehensive Arabic face, for Quranic marks and the presentation forms the theme faces
 *      do not carry,
 *   3. [Face.LATIN], for Latin letters, ASCII punctuation and the symbols the Arabic faces leave out,
 *   4. the platform default, reached only when 1 to 3 all lack a glyph; [uncovered] names every such codepoint, and
 *      the gate fails on any.
 *
 * All five font files ship inside the APK (assets/fonts/), so the same text draws with the same glyph on every
 * device instead of depending on what the phone's own font set happens to include.
 */
object AppFont {

    /** A shipped face. Two files each: regular and bold. */
    enum class Face(val regular: String, val bold: String, val variable: Boolean = false) {
        // 2026-12-11 (سيناريو أ · خطين متغيرين بدل ١٢ ملف ثابت): كل عائلة عربية بقت على ملف متغير واحد،
        // والوزن بيتحدد من محور wght بدل ملف تاني. الاسم زي ما هو فخرايط السمات ما اتغيّرتش.
        NASKH("fonts/NotoNaskhArabicVar.ttf", "fonts/NotoNaskhArabicVar.ttf", true),
        KUFI("fonts/ReadexProVar.ttf", "fonts/ReadexProVar.ttf", true),
        SANS("fonts/ReadexProVar.ttf", "fonts/ReadexProVar.ttf", true),
        SANS_COND("fonts/ReadexProVar.ttf", "fonts/ReadexProVar.ttf", true),
        QURAN("fonts/NotoNaskhArabicVar.ttf", "fonts/NotoNaskhArabicVar.ttf", true),
        // الرموز اللي المحتوى بيستعملها ومالهاش غطاء في الخطين المتغيرين (أسهم · أشكال · فراغات)،
        // ومعاها ٨ حروف لاتينية موسّعة بعلامات (فيتنامية: ạ ả ẩ ệ ị ồ ờ ṭ) و≈ اللي المحتوى بيستعملهم
        // ومفيش في الخطوط العربية غطاء لهم: مجموعة مقتطعة من DejaVuSans (٤٫٢ كيلو بدل ٧٤٠ كيلو)،
        // ونفس اسم العائلة عشان سلسلة الاحتياط ما تتغيّرش. تبديل وقت العرض ممنوع هنا: دي حروف، مش علامات.
        LATIN("fonts/DejaVuSans-Subset.ttf", "fonts/DejaVuSans-Subset.ttf"),
        /** الهيروغليفي: سبع علامات أرقام بس، مقتطعة من Noto Sans Egyptian Hieroglyphs (OFL). مش في سلسلة الاحتياط. */
        HIERO("fonts/NotoSansEgyptianHieroglyphs-Subset.ttf", "fonts/NotoSansEgyptianHieroglyphs-Subset.ttf"),
    }

    /** Joining and direction marks carry no glyph of their own and must not force a face change. */
    private val FORMAT = setOf(
        0x200C, 0x200D, 0x200E, 0x200F, 0x202A, 0x202B, 0x202C, 0x202D, 0x202E,
        0x2066, 0x2067, 0x2068, 0x2069, 0xFEFF, 0x00AD,
    )

    /** The theme's declared family, or null when the theme declares none (it then draws in the platform default). */
    fun faceOf(spec: String): Face? = when {
        spec.startsWith("Noto Naskh Arabic") -> Face.NASKH
        spec.startsWith("Noto Kufi Arabic") -> Face.KUFI
        spec.startsWith("Readex Pro") -> Face.SANS
        spec.startsWith("Noto Sans Arabic Condensed") -> Face.SANS_COND
        spec.startsWith("Noto Sans Arabic") -> Face.SANS
        else -> null
    }

    /** The declared chain for one theme. Order is the contract: earlier wins. */
    fun chain(theme: Themes22.Theme22): List<Face> =
        listOfNotNull(faceOf(theme.font)) + listOf(Face.QURAN, Face.LATIN)

    private val typefaces = HashMap<String, Typeface>()
    private val paints = HashMap<String, Paint>()
    private val families = HashMap<String, FontFamily>()

    private fun key(face: Face, bold: Boolean) = face.name + (if (bold) "-B" else "-R")

    fun typefaceOf(ctx: Context, face: Face, bold: Boolean): Typeface =
        typefaces.getOrPut(key(face, bold)) {
            val path = if (bold) face.bold else face.regular
            // خط متغير: الوزن بيتقرا من المحور، فالبولد بقى ٧٠٠ من نفس الملف مش ملف تاني.
            // Typeface.Builder محتاج أندرويد ٢٦+؛ تحته بناخد المثيل الافتراضي (٤٠٠) بدل ما نقع.
            if (face.variable && Build.VERSION.SDK_INT >= 26) {
                runCatching {
                    Typeface.Builder(ctx.assets, path)
                        .setFontVariationSettings("'wght' " + (if (bold) 700 else 400))
                        .build()
                }.getOrElse { Typeface.createFromAsset(ctx.assets, path) }
            } else {
                Typeface.createFromAsset(ctx.assets, path)
            }
        }

    fun familyOf(ctx: Context, face: Face, bold: Boolean): FontFamily =
        families.getOrPut(key(face, bold)) { FontFamily(typefaceOf(ctx, face, bold)) }

    /** Does this face carry a glyph for this codepoint? Asked of the font file, never of the drawing code. */
    fun covers(ctx: Context, face: Face, cp: Int, bold: Boolean = false): Boolean {
        if (cp in FORMAT) return true
        val p = paints.getOrPut(key(face, bold)) {
            Paint().apply { isAntiAlias = true; typeface = typefaceOf(ctx, face, bold) }
        }
        return p.hasGlyph(String(Character.toChars(cp)))
    }

    /**
     * محارف موجودة في المحتوى ومش في أي خط مشحون، وبتتبدّل بشكل مدعوم **وقت العرض بس**.
     *
     * النص المخزّن ما بيتغيّرش: البايتات في `assets/` زي ما هي (قرار صاحب التطبيق إن المحتوى الديني
     * ما يتعدّلش). اللي بيتغيّر هو الجليف اللي بيترسم: العلامة بتتبدّل بمربّع عربي مدعوم في كل الخطوط.
     *
     * ‏U+2055 («⁕» FLOWER PUNCTUATION MARK) علامة فاصلة جوّه نص التفسير — ٤١٦ مرة في ٦٨ ملف
     * `surah_maps`. مفيش خط مشحون عنده الجليف ده، فكان بيترسم مربع فاضي. البديل «•» موجود في
     * DejaVu Sans اللي في السلسلة، فبيترسم.
     */
    val DISPLAY_SUBSTITUTES: Map<Int, String> = mapOf(0x2055 to "\u2022")

    /** النص زي ما بيترسم: المحارف اللي في [DISPLAY_SUBSTITUTES] بتتبدّل، والباقي زي ما هو. */
    fun displayText(text: String): String {
        if (text.none { it.code in DISPLAY_SUBSTITUTES }) return text
        val sb = StringBuilder(text.length)
        for (c in text) sb.append(DISPLAY_SUBSTITUTES[c.code] ?: c.toString())
        return sb.toString()
    }

    fun codepoints(text: String): List<Int> {
        val out = ArrayList<Int>(text.length)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            out.add(cp)
            i += Character.charCount(cp)
        }
        return out
    }

    /** Codepoints no face in the chain can draw. An empty list is the only passing answer. */
    fun uncovered(ctx: Context, text: String, theme: Themes22.Theme22): List<Int> {
        val ch = chain(theme)
        // المحارف اللي بتتبدّل وقت العرض مش «غير مغطّاة»: اللي بيترسم منها هو البديل المدعوم.
        return codepoints(displayText(text)).filter { cp -> ch.none { covers(ctx, it, cp) } }.distinct()
    }

    /** A stretch of the string that one face draws. [end] is exclusive. */
    class Run(val start: Int, val end: Int, val face: Face)

    /**
     * Splits the text where the face has to change, so a colon can come from a face that has one while the letters
     * around it keep the theme's letterform. Without this, one unsupported glyph sends the whole line to another face.
     */
    fun runs(ctx: Context, text: String, theme: Themes22.Theme22): List<Run> {
        val ch = chain(theme)
        val out = ArrayList<Run>()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val n = Character.charCount(cp)
            val face = if (cp in FORMAT) (out.lastOrNull()?.face ?: ch.first())
            else ch.firstOrNull { covers(ctx, it, cp) } ?: ch.first()
            val last = out.lastOrNull()
            if (last != null && last.face == face && last.end == i) {
                out[out.size - 1] = Run(last.start, i + n, face)
            } else {
                out.add(Run(i, i + n, face))
            }
            i += n
        }
        return out
    }

    /**
     * The style for a text field's own value. A field draws what the user types through its own text composable,
     * not through [Text], so without this the search and calculator boxes would keep the platform font while
     * everything around them changed. Typed input is not app text: its characters cannot be enumerated, so the
     * gate measures app text and this hands the field the theme face and lets the platform fall back per character.
     */
    @Composable
    fun fieldTextStyle(): TextStyle {
        val ctx = LocalContext.current
        val theme = Theme22Material.active()
        val face = faceOf(theme.font) ?: Face.QURAN
        return LocalTextStyle.current.copy(fontFamily = familyOf(ctx, face, false))
    }

    /** The text as an AnnotatedString whose spans carry the face each run needs. */
    fun annotated(ctx: Context, text: String, theme: Themes22.Theme22, bold: Boolean): AnnotatedString {
        // وقت العرض: البديل المدعوم بدل المحرف اللي مفيش خط بيرسمه (النص المخزّن ما اتغيّرش).
        val shown = displayText(text)
        val rs = runs(ctx, shown, theme)
        return buildAnnotatedString {
            append(shown)
            for (r in rs) addStyle(SpanStyle(fontFamily = familyOf(ctx, r.face, bold)), r.start, r.end)
        }
    }
}
