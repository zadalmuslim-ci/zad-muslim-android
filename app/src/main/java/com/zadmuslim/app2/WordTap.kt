/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.ReadFail

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit

/**
 * أي كلمة ضغط عليها المستخدم في نص آية.
 *
 * المنطق هنا **نقي** ومتختبر على JVM (WordTapTest): نص + موضع الحرف ⇒ الكلمة، أو null لو الموضع
 * مش على كلمة. القواعد:
 *  ١. الكلمة = أطول مقطع متصل من حروف عربية وحركاتها، مش مسافة ولا علامة مصحف (۝ ﴿ ﴾) ولا رقم.
 *  ٢. الضغط بين كلمتين (على مسافة) بيروح لأقرب حرف على اليمين، وبعده على الشمال. ترتيب ثابت،
 *     فالتست مش بيعتمد على الرسم.
 *  ٣. الكلمة بترجع بحركاتها زي ما هي في المصحف، عشان المعروض يفضل نص المصحف نفسه.
 *  ٤. مفيش حرف عربي في المقطع ⇒ null. الشاشة بعدها مش بتفتح نافذة أصلًا.
 */
object AyahWords {

    /** حرف عربي (رسوم + حركات + تطويل + علامات الوقف المدمجة). */
    fun isArabicLetter(c: Char): Boolean {
        val x = c.code
        return x in 0x0621..0x063A || x in 0x0641..0x064A || x in 0x0671..0x06D3 ||
            x in 0x064B..0x065F || x == 0x0670 || x == 0x0640 || x in 0x06D6..0x06ED
    }

    /** الكلمة اللي فيها الحرف [offset]، أو null. */
    fun at(text: String, offset: Int): String? {
        if (text.isEmpty()) return null
        val o = offset.coerceIn(0, text.length - 1)
        for (cand in intArrayOf(o, o - 1, o + 1)) {
            if (cand !in 0 until text.length) continue
            val w = wordAround(text, cand)
            if (w != null) return w
        }
        return null
    }

    private fun wordAround(text: String, i: Int): String? {
        if (!isArabicLetter(text[i])) return null
        var a = i
        while (a > 0 && isArabicLetter(text[a - 1])) a--
        var b = i
        while (b + 1 < text.length && isArabicLetter(text[b + 1])) b++
        val raw = text.substring(a, b + 1)
        val clean = clean(raw)
        if (clean.isEmpty()) return null
        if (clean.none { it in '\u0621'..'\u064A' }) return null
        return clean
    }

    /**
     * شيل علامات المصحف والتطويل من الطرفين، و**سيب حركات آخر حرف مكانها**.
     *
     * الكلمة اللي المستخدم بيضغط عليها لازم ترجع زي ما هي مطبوعة بحركة آخرها: «بِسْمِ» مش «بِسْم».
     * اللي بيتشال من الآخر هو اللي مش من الكلمة: علامات الوقف (0x06D6..0x06ED) والتطويل (0x0640).
     * أما الفتحة/الضمة/الكسرة/السكون/التنوين/الشدة/الألف الخنجرية اللي على آخر حرف فبتفضل.
     */
    fun clean(raw: String): String {
        var a = 0
        var last = raw.length - 1
        while (a <= last && !isBaseLetter(raw[a])) a++
        while (last >= a && !isBaseLetter(raw[last])) last--
        if (a > last) return ""
        var b = last
        while (b + 1 < raw.length && isHaraka(raw[b + 1])) b++
        return raw.substring(a, b + 1)
    }

    /** حركة على حرف (مش علامة وقف ولا تطويل). */
    private fun isHaraka(c: Char): Boolean {
        val x = c.code
        return x in 0x064B..0x0652 || x in 0x0653..0x0655 || x == 0x0670
    }

    /** حرف له جسم (مش حركة ولا تطويل) — الطرفين بيتحسبوا بيه. */
    private fun isBaseLetter(c: Char): Boolean {
        val x = c.code
        return x in 0x0621..0x063A || x in 0x0641..0x064A || x in 0x0671..0x06D3
    }
}

/**
 * نص بيتضغط بالكلمة. نفس شكل [Text] بالحرف، وبيستخدم `TextLayoutResult` عشان يحوّل نقطة اللمس
 * لحرف، وبعدها [AyahWords] بيطلّع الكلمة.
 */
@Composable
fun WordTapText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    fontFamily: FontFamily?,
    textAlign: TextAlign,
    modifier: Modifier = Modifier,
    tag: String? = null,
    /** الشكل المعروض لو مختلف عن [text] (سطر متظلَّل). المواضع بتتحسب على [text] في الحالتين. */
    annotated: androidx.compose.ui.text.AnnotatedString? = null,
    onWord: (String) -> Unit,
    /**
     * ضغط طويل: بيوصّل **إزاحة** الحرف اللي تحت الإصبع.
     *
     * اختياري عن قصد: الكول سايتس الموجودة (قارئ المصحف مثلًا) ما بتتغيّرش. الإزاحة هي اللي بتسمح
     * للقارئ يحسب **الجملة** اللي فيها الحرف، مش الكلمة بس.
     */
    onLongPressOffset: ((Int) -> Unit)? = null,
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = annotated ?: androidx.compose.ui.text.AnnotatedString(text),
        color = color,
        fontFamily = fontFamily,
        fontSize = fontSize,
        lineHeight = lineHeight,
        textAlign = textAlign,
        onTextLayout = { layout = it },
        modifier = modifier
            .then(if (tag == null) Modifier else Modifier.testTag(tag))
            .pointerInput(text, onLongPressOffset) {
                detectTapGestures(
                    onLongPress = if (onLongPressOffset == null) null else { pos ->
                        val l = layout
                        if (l != null) {
                            val off = try {
                                l.getOffsetForPosition(pos)
                            } catch (e: Throwable) {
                                ErrLog.log("TAP", "long-press offset failed: " + e.javaClass.simpleName)
                                // 2026-12-14: ضغطة طويلة مش قادرة تتحوّل لموضع = الضغطة بتضيع بلا أثر.
                                Faults.bad("tap.long", "تعذّر تحديد الكلمة تحت الإصبع", e)
                                -1
                            }
                            if (off >= 0) onLongPressOffset(off)
                        }
                    },
                ) { pos ->
                    val l = layout ?: return@detectTapGestures
                    val off = try {
                        l.getOffsetForPosition(pos)
                    } catch (e: Throwable) {
                        // ضغطة مش قادرة تتحوّل لكلمة = الضغطة بتضيع بلا أثر. السبب بيتسجّل بدل ما تختفي.
                        ErrLog.log("TAP", "getOffsetForPosition failed: " + e.javaClass.simpleName)
                        Faults.bad("tap.word", "تعذّر تحويل الضغطة لكلمة", e)
                        return@detectTapGestures
                    }
                    val w = AyahWords.at(text, off) ?: return@detectTapGestures
                    onWord(w)
                }
            },
    )
}
