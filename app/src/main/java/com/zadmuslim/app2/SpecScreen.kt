/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * مخطط الشاشة: وصف واحد لكل شاشة، منه بيترسم الـCompose ومنه بيتسجّل [ScreenDef].
 *
 * الفكرة: كل حاجة الشاشة محتاجاها مكتوبة هنا — العنوان، مصدر نص الفتح ([ScreenSpec.probe])،
 * مفتاح وعنوان البحث، ترتيب الكتل، نص كل صف وأيقونته وإجراءه، وتاج التست اللي بيغطيها.
 * مفيش قيمة سحرية جوه الرسم: اللي بيتغيّر في الشاشة بيتغيّر في وصفها.
 *
 * [SpecScreen] هو المولّد الوحيد: بيقرا الوصف ويطلّع نفس الـCompose اللي كانت الشاشات اليدوية
 * بتطلّعه بالحرف — بيدوّر على نفس القوالب ([ListTemplate] · [CategoryTemplate]) ونفس مكوّنات
 * النظام ([ZadLargeTitle] · [ZadGroup] · [ZadRow])، فالسلوك والشكل ما اتغيّروش.
 *
 * [SpecRegistry] هو السجل: `SpecRegistry.of("asma")` بترجّع [ScreenDef] كاملة (id · عنوان ·
 * probe · بحث) فالشاشة بتتسجّل من وصفها بدل ما تتكتب في `Screens.kt` مرتين.
 */

/** إزاي الشاشة بتترسم: القالب بيملأ الشاشة، أو عمود/قائمة بمسافات، أو قائمة مع حجز الدوك. */
enum class SpecLayout { Template, ColumnPad, LazyPad, LazyDock }

/** دور النص في سلّم الخطوط — مش نمط Material حر عشان ما يبقاش في كل شاشة رقم مختلف. */
enum class SpecText { Headline, Value, Plain }

/**
 * صف في الشاشة: العنوان والشرح والتفصيل، وتاجه، وأيقونته (مفتاح [ZadIcons])، وهدفه في التنقل.
 * [go] هو إجراء الصف الوحيد: تنقّل لشاشة تانية. الصف اللي مالوش [go] مالوش ضغطة.
 */
class SpecRow(
    val title: String,
    val sub: String? = null,
    val body: String? = null,
    val tag: String? = null,
    val icon: String? = null,
    val go: String? = null,
    val argc: Int = 1,
)

/**
 * ترتيب بديل لقايمة [SpecBlock.Rows]: [label] على الزرار، و[tag] تاجه في التست،
 * و[of] بيرتّب الصفوف اللي الـ[SpecBlock.Rows] رجّعتها. الدالة نقيّة: بترتّب، مش بتغيّر.
 */
class SpecSort(val label: String, val tag: String, val of: (List<SpecRow>) -> List<SpecRow>)

/** كتلة في الشاشة. كل كتلة نوع واحد معروف للمولّد، ومفيش كتلة بتعرف ترسم نفسها. */
sealed interface SpecBlock {
    /**
     * قائمة مسطّحة ([ListTemplate])، وباختياري ترتيب بديل.
     *
     * [sorts] فاضية = القايمة زي ما الـ[rows] رجّعتها. لما تبقى مليانة، الشاشة بترسم شريط
     * أزرار فوق القايمة وبتعيد ترتيب نفس الصفوف من غير ما تلمس البيانات — والترقيم بيتحسب
     * بعد الترتيب عشان يفضل ١..ن.
     */
    class Rows(val sorts: List<SpecSort> = emptyList(), val rows: () -> List<SpecRow>) : SpecBlock

    /** تصنيفات ← عناصر ← تفصيل ([CategoryTemplate]). */
    class Cats(val tag: String, val cats: () -> List<SpecRow>, val items: (SpecRow) -> List<SpecRow>) : SpecBlock

    /** عنوان كبير أو صغير. [large] = [ZadLargeTitle]، وغيره سطر بعنوان Material. */
    class Title(val text: String, val tag: String? = null, val sub: String? = null, val large: Boolean = true) : SpecBlock

    /** مجموعة صفوف في كارت واحد ([ZadGroup] + [ZadRow]). */
    class Group(val title: String?, val tag: String, val rows: () -> List<SpecRow>) : SpecBlock

    /** سطر نص ثابت. */
    class SpecTextData(val text: String, val tag: String? = null, val role: SpecText = SpecText.Plain) : SpecBlock

    /** سطر نص محسوب من حالة الجهاز وقت الرسم (زي إحداثيات المدينة). */
    class Computed(val tag: String, val role: SpecText = SpecText.Plain, val of: @Composable () -> String) : SpecBlock

    /** حقل إدخال نصّي. [max] أقصى طول بيُقبل، والتعديل بيمسح آخر نتيجة. */
    class Field(val key: String, val label: String, val tag: String, val max: Int = 100) : SpecBlock

    /** اختيار واحد من قايمة ([ZadTextButton] لكل خيار). */
    class Choice(val key: String, val options: List<String>, val tagPrefix: String) : SpecBlock

    /** زر تنفيذ: بياخد الحقول والاختيار ويرجّع نص النتيجة. */
    class Run(val label: String, val tag: String, val compute: (Map<String, String>, String) -> String) : SpecBlock

    /** عرض آخر نتيجة تنفيذ. */
    class Answer(val tag: String, val role: SpecText = SpecText.Headline) : SpecBlock

    /** زر تنقّل. */
    class Nav(val label: String, val tag: String, val go: String, val argc: Int = 1) : SpecBlock
}

/**
 * وصف شاشة واحدة. [probe] هو نص لازم يظهر عند الفتح ومصدره البيانات (نفس قاعدة [ScreenDef]).
 * [coverage] اسم تست السلوك في `BehaviorCoverageTest` اللي بيغطي الشاشة — الوصف بيعرّف تغطيته،
 * مش التست هو اللي بيعرّف الشاشة.
 */
class ScreenSpec(
    val id: String,
    val title: String,
    val probe: () -> String,
    val search: ScreenSearch? = null,
    val glass: Boolean = true,
    val layout: SpecLayout = SpecLayout.ColumnPad,
    val choiceDefault: String = "",
    val coverage: String,
    val blocks: List<SpecBlock>,
)

/** المولّد: بيحوّل الوصف لـCompose. */
@Composable
fun SpecScreen(spec: ScreenSpec) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val fields = remember { mutableStateMapOf<String, String>() }
    var choice by remember { mutableStateOf(spec.choiceDefault) }
    var answer by remember { mutableStateOf<String?>(null) }
    val onChoice: (String) -> Unit = { choice = it; answer = null }
    val onField: (String, String) -> Unit = { k, v -> fields[k] = v; answer = null }
    val onAnswer: (String) -> Unit = { answer = it }

    when (spec.layout) {
        SpecLayout.Template -> SpecTemplate(spec, d, p)
        SpecLayout.ColumnPad -> Column(Modifier.fillMaxSize().padding(dpx(ZadIdentity.space(5)))) {
            spec.blocks.forEach { SpecBlockView(it, d, p, fields, choice, answer, onChoice, onField, onAnswer) }
        }
        SpecLayout.LazyPad -> LazyColumn(Modifier.fillMaxSize().padding(dpx(ZadIdentity.space(5)))) {
            spec.blocks.forEachIndexed { i, b ->
                item(key = "spec_block_" + i) { SpecBlockView(b, d, p, fields, choice, answer, onChoice, onField, onAnswer) }
            }
        }
        SpecLayout.LazyDock -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = dockReserve())) {
            spec.blocks.forEachIndexed { i, b ->
                item(key = "spec_block_" + i) { SpecBlockView(b, d, p, fields, choice, answer, onChoice, onField, onAnswer) }
            }
        }
    }
}

/** القوالب بتملأ الشاشة بنفسها، فبتترسم بره أي عمود أو قائمة. */
@Composable
private fun SpecTemplate(spec: ScreenSpec, d: ZadIdentity.Direction, p: ZadIdentity.Palette) {
    val b = spec.blocks.firstOrNull()
    when (b) {
        is SpecBlock.Rows -> if (b.sorts.isEmpty()) {
            ListTemplate(b.rows().map { Row(it.title, it.sub, it.body) }, d, p)
        } else {
            // شريط الترتيب بره القايمة: القايمة بتفضل هي اللي بتسكرول، فمفيش تمرير جوه تمرير.
            var pick by remember { mutableStateOf(0) }
            Column(Modifier.fillMaxSize()) {
                androidx.compose.foundation.layout.Row(
                    Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(3))),
                ) {
                    b.sorts.forEachIndexed { i, srt ->
                        ZadTextButton({ pick = i }, modifier = Modifier.testTag(srt.tag)) {
                            Text(if (i == pick) "[" + srt.label + "]" else srt.label)
                        }
                    }
                }
                androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
                    // `getOrNull` + `first()`: الفرع ده مش بيتنفّذ غير لما فيه ترتيب،
                    // والقايمة ممكن تتغيّر تحت الإصبع فـ`pick` يعدّي المدى.
                    val shown = (b.sorts.getOrNull(pick) ?: b.sorts.first()).of(b.rows())
                    ListTemplate(
                        shown.mapIndexed { i, r -> Row(ar(i + 1) + ". " + r.title, r.sub, r.body) },
                        d, p,
                    )
                }
            }
        }
        is SpecBlock.Cats -> CatsView(b, d, p)
        else -> Text("تعذّر رسم هذه الشاشة: وصفها ناقص", style = ZadStyle(ZadIdentity.Role.BODY, d))
    }
}

/** تصنيفات ← عناصر ← تفصيل. القالب بيملأ الشاشة، فبيترسم لوحده مش جوه عمود. */
@Composable
private fun CatsView(b: SpecBlock.Cats, d: ZadIdentity.Direction, p: ZadIdentity.Palette) {
    val cats = b.cats()
    CategoryTemplate(cats.map { Row(it.title, it.sub, it.body) }, b.tag, d, p) { r ->
        b.items(cats.firstOrNull { it.title == r.title } ?: SpecRow(r.title)).map { Row(it.title, it.sub, it.body) }
    }
}

@Composable
private fun SpecBlockView(
    b: SpecBlock,
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    fields: MutableMap<String, String>,
    choice: String,
    answer: String?,
    onChoice: (String) -> Unit,
    onField: (String, String) -> Unit,
    onAnswer: (String) -> Unit,
) {
    when (b) {
        is SpecBlock.Rows -> ListTemplate(b.rows().map { Row(it.title, it.sub, it.body) }, d, p)
        is SpecBlock.Cats -> CatsView(b, d, p)
        is SpecBlock.Title -> if (b.large) {
            ZadLargeTitle(b.text, d, p, tag = b.tag ?: ("spec_title_" + b.text.hashCode()), sub = b.sub)
        } else {
            Text(b.text, style = MaterialTheme.typography.headlineSmall, modifier = tagOf(b.tag))
        }
        is SpecBlock.Group -> ZadGroup(d, p, title = b.title, tag = b.tag) {
            val rows = b.rows()
            rows.forEachIndexed { i, r ->
                ZadRow(
                    d = d,
                    p = p,
                    icon = ZadIcons.section(r.icon ?: r.go ?: "") ?: ZadIcons.BOOK,
                    title = r.title,
                    sub = r.sub,
                    tag = r.tag ?: (b.tag + "_" + i),
                    onClick = { r.go?.let { Nav.go(it, r.argc) } },
                    showDivider = i < rows.size - 1,
                )
            }
        }
        is SpecBlock.SpecTextData -> Text(b.text, style = specStyle(b.role, d), modifier = tagOf(b.tag))
        is SpecBlock.Computed -> Text(b.of(), style = specStyle(b.role, d), modifier = Modifier.testTag(b.tag))
        is SpecBlock.Field -> OutlinedTextField(
            value = fields[b.key] ?: "",
            onValueChange = { onField(b.key, it.take(b.max)) },
            label = { Text(b.label) },
            modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag(b.tag),
            singleLine = true,
            textStyle = AppFont.fieldTextStyle(),
        )
        is SpecBlock.Choice -> androidx.compose.foundation.layout.Row {
            b.options.forEach { op ->
                ZadTextButton({ onChoice(op) }, modifier = Modifier.testTag(b.tagPrefix + op)) {
                    Text(if (op == choice) "[$op]" else op)
                }
            }
        }
        is SpecBlock.Run -> ZadFilledButton(
            { onAnswer(b.compute(fields, choice)) },
            modifier = Modifier.testTag(b.tag),
        ) { Text(b.label) }
        is SpecBlock.Answer -> answer?.let {
            Text(it, style = specStyle(b.role, d), modifier = Modifier.testTag(b.tag))
        }
        is SpecBlock.Nav -> ZadTextButton({ Nav.go(b.go, b.argc) }, modifier = Modifier.testTag(b.tag)) { Text(b.label) }
    }
}

private fun tagOf(tag: String?): Modifier = if (tag == null) Modifier else Modifier.testTag(tag)

@Composable
private fun specStyle(role: SpecText, d: ZadIdentity.Direction) = when (role) {
    SpecText.Headline -> MaterialTheme.typography.headlineSmall
    SpecText.Value -> MaterialTheme.typography.titleLarge
    SpecText.Plain -> ZadStyle(ZadIdentity.Role.BODY, d)
}
