/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 2026-12-11: مضيف شاشة كتاب واحد من المكتبة.
 *
 * الشاشات اللي بتفتح كتابًا بمفتاحه كانت بتنادي `Oi.load(Assets.oi)?.book("<key>")` وخلاص: لو المفتاح
 * مش في الكتالوج (زي `usdg` و`oiz` اللي اتشالوا) بيرجع `null`، فالشاشة تفتح على قايمة التصنيفات أو على
 * فراغ — والمستخدم فاكر إن ده الكتاب.
 *
 * **قرار الوكيل (2026-12-11): للمستخدم كارت واحد.** هو مش فارق عنده «الفهرس مش مقروء» ولا «المفتاح مش
 * في الكتالوج» ولا «الكتاب لسه في الحزمة» — كله عنده «الكتاب مش جاهز». التفصيل بيتسجل في اللوج
 * (`ErrLog`، تاج OIBOOK) وفي اختبار، مش على وش الشاشة.
 *
 * استثناء واحد: فهرس المكتبة التالف عيب في التطبيق مش في المحتوى، ورسالته لازم تقول كده — لأن زر
 * «استيراد حزمة المحتوى» مش هينفع فيه.
 */
@Composable
fun OiBookHost(key: String, title: String, tag: String, onImport: () -> Unit = { Nav.go("corpusImport", 1) }) {
    val lib = remember { Oi.load(Assets.oi) }
    val book = remember(lib) { lib?.book(key) }
    // 2026-12-11: القرار من **قراءة فعلية** لمجلد واحد، مش من `Oi.needsPack` (اللي بتجاوب من خرايط البصمات
    // وتعدّي ملفًا بيقول «عندي» وقراءته بترجع null — فوق سقف الذاكرة مثلًا).
    var readOk by remember(key, book) { mutableStateOf<Boolean?>(if (book == null) false else null) }
    LaunchedEffect(key, book) {
        if (book != null) readOk = withContext(Dispatchers.Default) { Oi.sections(book, 1) != null }
    }
    val state = when {
        lib == null -> BookState.INDEX_BROKEN
        book == null -> BookState.NOT_IN_CATALOGUE
        readOk == null -> BookState.LOADING
        readOk == false -> BookState.UNREADABLE
        else -> BookState.READY
    }
    // التفصيل للسجل فقط — رسالة واحدة للمستخدم.
    LaunchedEffect(key, state) { if (state != BookState.READY) ErrLog.log("OIBOOK", "$key ${state.name}") }
    when (state) {
        BookState.READY -> {
            // 2026-12-11: كان فيه تأكيد-عدم-فراغ على lib — والحالة دي بتتحسب من قراءة فعلية، فلو رجعت null
            // لازم الشاشة تقول كده، مش التطبيق يقع.
            val l = lib
            if (l == null) BookUnavailableCard(title, tag, BOOK_NOT_READY, onImport)
            else OiLibScreen(l, Assets.oiIndexOrStart(), tag, startBook = book, onImport = onImport)
        }
        BookState.LOADING -> Column(Modifier.fillMaxSize().padding(horizontal = dpx(ZadIdentity.current.rowPadDp))) {
            ZadType(title, ZadIdentity.Role.TITLE, ZadIdentity.current, zadPalette().ink, tag = "${tag}_loading_title")
            ZadType("جارٍ التحميل…", ZadIdentity.Role.CAPTION, ZadIdentity.current, zadPalette().inkMuted, tag = "${tag}_loading")
        }
        BookState.INDEX_BROKEN -> BookUnavailableCard(title, tag, "مشكلة في التطبيق: فهرس المكتبة مش مقروء.", null)
        else -> BookUnavailableCard(title, tag, BOOK_NOT_READY, onImport)
    }
}

/**
 * 2026-12-21: نص كارت «الكتاب مش جاهز» — **مصدر واحد** للرسم وللبروب.
 * البروب لازم يرجّع اللي المستخدم بيشوفه، مش رسالة تشخيص: قبل كده `asd` كان بيرجّع
 * «مفيش كتاب أسد الغابة في الكتالوج» — نص مالوش وجود في الشاشة ولا في الكوربس.
 */
const val BOOK_NOT_READY = "الكتاب مش جاهز. بييجي مع حزمة المحتوى."

/** الحالات الداخلية — أربع، وبتتسجل كلها، والمستخدم بيشوف واحدة منهم بس (أو كارت «مشكلة في التطبيق»). */
enum class BookState { READY, LOADING, UNREADABLE, NOT_IN_CATALOGUE, INDEX_BROKEN }

/** الكارت الواحد: عنوان الكتاب، سبب واحد مفهوم، وزر استيراد لما الاستيراد ينفع. */
@Composable
fun BookUnavailableCard(title: String, tag: String, note: String, onImport: (() -> Unit)?) {
    val d = ZadIdentity.current
    val p = SkinC.skinCPalette(Theme22Material.active().mode == "dark")
    Column(Modifier.fillMaxSize().padding(horizontal = dpx(d.rowPadDp))) {
        ZadLargeTitle(title, d, p, tag = "${tag}_title", sub = "من مكتبة الكتب")
        ZadCard(d, p, Modifier.fillMaxWidth()) {
            ZadType(title, ZadIdentity.Role.TITLE, d, p.ink, tag = "${tag}_missing_name")
            ZadType(note, ZadIdentity.Role.CAPTION, d, p.inkMuted, maxLines = 4,
                modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))), tag = "${tag}_missing")
            if (onImport != null) ZadTextButton({ onImport() }, Modifier.testTag("${tag}_missing_import")) { Text("استيراد حزمة المحتوى") }
        }
    }
}
