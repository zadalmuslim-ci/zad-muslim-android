/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign

/**
 * حالات الشاشة الأربعة في مكوّن واحد: محتوى · تحميل · فاضي · خطأ.
 *
 * **ليه مكوّن واحد مش أربعة:** الشاشات كانت بتكرّر الشرط بنفسها (`if (list.isEmpty()) Text("مفيش")`)
 * فكل شاشة طلعت بشكل مختلف. هنا الترتيب محكوم مرة واحدة: التحميل الأول، وبعده الخطأ، وبعده الفاضي،
 * وبعده المحتوى — فمستحيل تظهر «مفيش نتايج» وإحنا لسه بنحمّل، ومستحيل يختفي الخطأ قبل ما يتصلّح.
 *
 * **قاعدة المشروع «N/A مش PASS»:** الحالة اللي مش ممكن تحصل على الشاشة (قايمة ثابتة مكتوبة في الكود)
 * ما بتتحطّش، وبتتكتب في `tools/INTERACTION.txt` كـN/A بسببها — مش بتتغطّى بمكوّن وهمي.
 */
enum class ZadStateKind { CONTENT, LOADING, EMPTY, ERROR }

/** تاجات الحالات — التستات والبوابة بيدوّروا عليها بالاسم مش بالشكل. */
object ZadStateTags {
    const val LOADING = "zad_state_loading"
    const val EMPTY = "zad_state_empty"
    const val ERROR = "zad_state_error"
    const val CONTENT = "zad_state_content"
}

/**
 * غلاف القوايم: بياخد عدد العناصر وحالة الخطأ والتحميل، ويرسم البديل الصح بدل المحتوى.
 *
 * [count] عدد العناصر اللي هيترسم فعلًا. [error] نص الخطأ أو `null`. [retry] بيظهر جوّه الخطأ لما
 * الشاشة تعرف تعيد المحاولة. [loading] بيتحط `true` بس لما فيه قراءة/حساب بيستغرق فعلًا — ممنوع
 * سبينر بيتفتح ويقفل في نفس الإطار.
 */
@Composable
fun ZadListState(
    count: Int,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    error: String? = null,
    emptyTitle: String = "مفيش نتايج",
    emptyBody: String? = null,
    retry: (() -> Unit)? = null,
    /**
     * الخطوة التالية في الحالة الفاضية (قاعدة آبل ٥: مفيش طريق مسدود).
     * قبل 2026-12-12 كان الفرع بيمرّر `action = null` بالبناء، فأي شاشة كتبت فعل للحالة الفاضية
     * كان فعلها بيروح في الفراغ. الافتراضي هنا `retry` لو الشاشة معندهاش فعل خاص.
     */
    emptyAction: (() -> Unit)? = null,
    emptyActionLabel: String = "إعادة المحاولة",
    content: @Composable () -> Unit,
) {
    val kind = when {
        loading -> ZadStateKind.LOADING
        error != null -> ZadStateKind.ERROR
        count <= 0 -> ZadStateKind.EMPTY
        else -> ZadStateKind.CONTENT
    }
    ZadStateView(kind, modifier, emptyTitle, emptyBody, error ?: "", retry, content, emptyAction, emptyActionLabel)
}

/** نفس الترتيب لكن بحالة جاهزة — للشاشات اللي بتحسب الحالة بنفسها. */
@Composable
fun ZadStateView(
    kind: ZadStateKind,
    modifier: Modifier = Modifier,
    emptyTitle: String = "مفيش نتايج",
    emptyBody: String? = null,
    errorTitle: String = "تعذّر التحميل",
    retry: (() -> Unit)? = null,
    content: @Composable () -> Unit,
    emptyAction: (() -> Unit)? = null,
    emptyActionLabel: String = "إعادة المحاولة",
) {
    when (kind) {
        ZadStateKind.CONTENT -> Box(modifier.testTag(ZadStateTags.CONTENT)) { content() }
        ZadStateKind.LOADING -> ZadStateMessage(
            modifier = modifier.testTag(ZadStateTags.LOADING),
            title = "بيحمّل…",
            body = null,
            spinner = true,
            action = null,
        )
        ZadStateKind.EMPTY -> ZadStateMessage(
            modifier = modifier.testTag(ZadStateTags.EMPTY),
            title = emptyTitle,
            body = emptyBody,
            spinner = false,
            // الحالة الفاضية ليها خطوة تالية دايمًا: فعل الشاشة، أو إعادة المحاولة.
            action = emptyAction ?: retry,
            actionLabel = emptyActionLabel,
        )
        ZadStateKind.ERROR -> ZadStateMessage(
            modifier = modifier.testTag(ZadStateTags.ERROR),
            title = errorTitle,
            body = null,
            spinner = false,
            action = retry,
            actionLabel = "إعادة المحاولة",
        )
    }
}

/** الشكل الواحد لكل حالة (بلا محتوى): عنوان + سطر شرح اختياري + فعل اختياري. */
@Composable
private fun ZadStateMessage(
    modifier: Modifier,
    title: String,
    body: String?,
    spinner: Boolean,
    action: (() -> Unit)?,
    actionLabel: String = "إعادة المحاولة",
) {
    val c = zadPalette(ZadIdentity.current)
    val d = ZadIdentity.current
    Column(
        modifier.fillMaxWidth().padding(dpx(ZadIdentity.space(7))),
        verticalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(3)), Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (spinner) {
            CircularProgressIndicator(modifier = Modifier.size(dpx(28f)), strokeWidth = dpx(ZadIdentity.space(0)), color = c.primary)
        }
        Text(title, style = ZadStyle(ZadIdentity.Role.TITLE, d), color = c.ink, textAlign = TextAlign.Center)
        if (body != null) {
            Text(body, style = ZadStyle(ZadIdentity.Role.CAPTION, d), color = c.inkMuted, textAlign = TextAlign.Center)
        }
        if (action != null) ZadTextButton(action) { Text(actionLabel) }
    }
}
