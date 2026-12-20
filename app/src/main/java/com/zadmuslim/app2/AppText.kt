/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import zadcore.DisplayText

/**
 * The app's Text: the same call as material3's Text, but the font is decided per run from the shipped faces
 * (see [AppFont]) instead of being left to whatever the phone happens to have. It lives in this package on
 * purpose, so every existing `Text(...)` in the app resolves here and no call site has to change.
 *
 * A caller that passes its own fontFamily still wins: the run spans only fill in what the caller left open.
 */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    // 2026-12-12: `onTextLayout` على نسخة الـString كمان. `WordTap.kt:113` بينادي
    // `Text(text = <String>, onTextLayout = { … })`؛ ولما الـoverload الوحيد اللي فيه `onTextLayout`
    // كان بتاع `AnnotatedString`، Kotlin اختاره ورفض الـString: `actual type is 'kotlin.String', but
    // 'AnnotatedString' was expected`. المعامل موجود في نسختين، فالنداء بيتحل على اللي بياخد نوعه.
    onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = LocalTextStyle.current,
) {
    val ctx = LocalContext.current
    val theme = Theme22Material.active()
    val weight = (fontWeight ?: style.fontWeight ?: FontWeight.Normal).weight
    M3Text(
        text = AppFont.annotated(ctx, DisplayText.of(text), theme, weight >= 600),
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        textDecoration = textDecoration,
        textAlign = textAlign,
        lineHeight = lineHeight,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        onTextLayout = onTextLayout,
        style = style,
    )
}


/**
 * نفس [Text] بس لـ`AnnotatedString` — ومعاه `onTextLayout`.
 *
 * 2026-12-12: `themes-wire-3` شال `import androidx.compose.material3.Text` من ٥٠ ملف عشان كل نص ياخد خط
 * الثيم، والكومبايل وقع بـ٤٢ خطأ في ٤ ملفات: `MushafFlow.kt:670` و`SkinC.kt:621` و`WordTap.kt:119`
 * و`UnifiedSearchScreen.kt:331/400` كلهم بيبعتوا `AnnotatedString` أو `onTextLayout`، والدالة اللي فوق
 * بتاخد `String` بس. الـoverload ده بيرجّع النداءات دي بلا رجوع لمادة ٣: نفس الخط، نفس النداء.
 *
 * ملاحظة صريحة: الخط هنا مش بيتحقن جوّه النص (الـspans بتيجي من المستدعي)؛ اللي بيتحقن هو
 * `fontFamily`/`style` زي ما بيعمل material3 بالظبط. النص اللي عايز خط الثيم بالكامل يستعمل [Text] بـString.
 */
@Composable
fun Text(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = LocalTextStyle.current,
) {
    // 2026-12-12 (أمر المالك): الفلتر الأخير قبل الرسم — أي نص فيه علامة بنية بيتنضّف هنا،
    // حتى لو مسار عرض جديد نسي يعدّي على DisplayText. الأنماط بتفضل زي ما هي لو النص ما اتغيّرش.
    val shownText = DisplayText.of(text.text)
    M3Text(
        text = if (shownText === text.text) text else AnnotatedString(shownText),
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        textDecoration = textDecoration,
        textAlign = textAlign,
        lineHeight = lineHeight,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        onTextLayout = onTextLayout,
        style = style,
    )
}
