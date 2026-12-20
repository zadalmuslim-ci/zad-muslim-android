/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * «قارئ PDF» — يفتح ملف PDF من جهاز المستخدم ويعرض صفحاته.
 *
 * **صفر ديپندنسي جديدة:** `android.graphics.pdf.PdfRenderer` جزء من أندرويد نفسه من API 21.
 * **صفر إذن:** المستخدم بيختار الملف من منتقي النظام (`OpenDocument`) والتطبيق بياخد `Uri`
 * مؤقت، مش مسار ولا وصول لتخزين الجهاز.
 * **صفر شبكة:** الصفحة بتترسم محليًا في `Bitmap`.
 *
 * الصفحة بتترسم **صورة** بالحرف اللي في الملف، فتشكيل العربي مسؤولية الملف نفسه — التطبيق
 * مش بيعيد ترتيبه ولا بيصلّحه. ده مقصود: قارئ بيعدّل نص المستند بيبقى كذّاب.
 */

const val PDF_TITLE = "قارئ PDF"
const val PDF_NO_FILE = "اختار ملف PDF من جهازك"
const val PDF_BAD_FILE = "الملف ده مش بيتقرأ كـPDF."
const val PDF_RENDER_FAILED = "الصفحة دي مش بتترسم على الجهاز."

/** رقم الصفحة للعرض، بأرقام عربية. الصفحة الأولى عند المستخدم ١ مش ٠. */
fun pdfPageLabel(index: Int, total: Int): String =
    "صفحة " + ar(pdfClampPage(index, total) + 1) + " من " + ar(total)

/**
 * سطر لوج واحد لكل فشل في قارئ PDF.
 *
 * **ليه `Log` مش سكوت:** الإغلاق والرسم بيفشلوا في حالات حقيقية (ملف اتشال · ذاكرة ضيقة ·
 * PDF مشفّر)، و`catch` فاضي معناها إن العطل بيحصل ومحدش يعرف. المستخدم بيشوف حالة مكتوبة
 * (`pdf_render_failed` · `pdf_note`)، وإحنا بنشوف السبب في اللوج.
 */
private fun pdfLog(what: String, e: Throwable) {
    // 2026-12-13 (V-01): نص الاستثناء ممكن يحمل اسم ملف المستخدم أو مساره — اللوج بيسجّل النوع
    // وبصمة الرسالة بس (مش قابلة للعكس)، مش النص. بوابة G621 بتمنع رجوع Throwable في أي لوج.
    android.util.Log.w("ZadPdf", what + " · " + e.javaClass.simpleName + " · msg#" + (e.message ?: "").hashCode().toString(16))
}

/** تثبيت رقم الصفحة جوه المدى. ملف بلا صفحات بيرجّع ٠ بدل ما نرمي. */
fun pdfClampPage(index: Int, total: Int): Int = if (total <= 0) 0 else index.coerceIn(0, total - 1)

/** حالة الشاشة كبيانات — عشان التست يقيس الرسم من غير منتقي ملفات ولا جهاز. */
data class PdfUiState(
    val page: Int = 0,
    val total: Int = 0,
    val bitmap: Bitmap? = null,
    val note: String? = null,
    val busy: Boolean = false,
) {
    val hasFile: Boolean get() = total > 0
}

/** مقبض الملف المفتوح. الإغلاق لازم يحصل مرة واحدة، فبنلفّه هنا بدل ما نوزّع `close()` في الشاشة. */
private class PdfDoc(val pfd: ParcelFileDescriptor, val renderer: PdfRenderer) {
    fun close() {
        // الإغلاق مابيوقفش الشاشة، بس **الفشل مايتاكلش في سكوت**: بيتكتب في اللوج بسبب واضح.
        try {
            renderer.close()
        } catch (e: Throwable) {
            pdfLog("PdfRenderer.close فشل", e)
        }
        try {
            pfd.close()
        } catch (e: Throwable) {
            pdfLog("ParcelFileDescriptor.close فشل", e)
        }
    }
}

/** يرسم صفحة واحدة في `Bitmap`. بيرجّع null لو الجهاز رفض يرسمها — الشاشة بتقول كده. */
private fun renderPdfPage(doc: PdfDoc, index: Int): Bitmap? {
    var page: PdfRenderer.Page? = null
    return try {
        page = doc.renderer.openPage(index)
        val w = page.width.coerceAtLeast(1)
        val h = page.height.coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        bmp
    } catch (e: Throwable) {
        // الشاشة بتعرض `PDF_RENDER_FAILED` للمستخدم، والسبب الحقيقي بيتكتب هنا للفحص.
        pdfLog("رسم الصفحة $index فشل", e)
        null
    } finally {
        try {
            page?.close()
        } catch (e: Throwable) {
            pdfLog("إغلاق صفحة PDF فشل", e)
        }
    }
}

/**
 * جسم الشاشة: بياخد الحالة والأفعال، مش بيعرف حاجة عن الأندرويد.
 * الفصل ده هو اللي بيخلّي «الشاشة بتفتح» حاجة تتقاس في تست JVM.
 */
@Composable
fun PdfReaderBody(
    state: PdfUiState,
    onPick: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    tag: String = "pdf",
) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    Column(Modifier.fillMaxSize().testTag(tag + "_root")) {
        Text(
            PDF_TITLE, color = p.ink, style = ZadStyle(ZadIdentity.Role.HEADLINE, d),
            modifier = Modifier.fillMaxWidth().padding(dpx(ZadIdentity.space(2))).testTag("pdf_title"),
        )
        if (!state.hasFile) {
            Text(
                PDF_NO_FILE, color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.BODY, d),
                modifier = Modifier.fillMaxWidth().padding(dpx(ZadIdentity.space(2))).testTag("pdf_empty"),
            )
        } else {
            Text(
                pdfPageLabel(state.page, state.total), color = p.inkMuted,
                style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                modifier = Modifier.fillMaxWidth().padding(dpx(ZadIdentity.space(2))).testTag("pdf_page"),
            )
            val bmp = state.bitmap
            if (bmp == null) {
                Text(
                    PDF_RENDER_FAILED, color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.BODY, d),
                    modifier = Modifier.fillMaxWidth().padding(dpx(ZadIdentity.space(2))).testTag("pdf_render_failed"),
                )
            } else {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = pdfPageLabel(state.page, state.total),
                    modifier = Modifier.fillMaxWidth().testTag("pdf_image"),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(dpx(ZadIdentity.space(2)))) {
            ZadOutlinedButton(onClick = onPick, modifier = Modifier.testTag("pdf_pick")) {
                Text(if (state.hasFile) "ملف تاني" else "اختار ملف", color = p.ink)
            }
            if (state.hasFile) {
                Spacer(Modifier.width(dpx(ZadIdentity.space(2))))
                ZadOutlinedButton(
                    onClick = onPrev,
                    enabled = state.page > 0 && !state.busy,
                    modifier = Modifier.testTag("pdf_prev"),
                ) { Text("اللي قبل", color = p.ink) }
                Spacer(Modifier.width(dpx(ZadIdentity.space(2))))
                ZadOutlinedButton(
                    onClick = onNext,
                    enabled = state.page < state.total - 1 && !state.busy,
                    modifier = Modifier.testTag("pdf_next"),
                ) { Text("اللي بعد", color = p.ink) }
            }
        }
        state.note?.let {
            Text(
                it, color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                modifier = Modifier.fillMaxWidth().padding(dpx(ZadIdentity.space(2))).testTag("pdf_note"),
            )
        }
    }
}

@Composable
fun PdfReaderScreen(tag: String = "pdf") {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var doc by remember { mutableStateOf<PdfDoc?>(null) }
    var state by remember { mutableStateOf(PdfUiState()) }

    DisposableEffect(Unit) {
        onDispose {
            doc?.close()
            doc = null
        }
    }

    fun showPage(d: PdfDoc, index: Int) {
        state = state.copy(busy = true, note = null)
        scope.launch {
            val fixed = pdfClampPage(index, d.renderer.pageCount)
            val bmp = withContext(Dispatchers.IO) { renderPdfPage(d, fixed) }
            state = PdfUiState(page = fixed, total = d.renderer.pageCount, bitmap = bmp)
        }
    }

    fun open(uri: Uri) {
        state = state.copy(busy = true, note = null)
        scope.launch {
            val opened = withContext(Dispatchers.IO) {
                Guard.safe<PdfDoc?>("pdf-open", null) {
                    val pfd = ctx.contentResolver.openFileDescriptor(uri, "r") ?: return@safe null
                    PdfDoc(pfd, PdfRenderer(pfd))
                }
            }
            if (opened == null) {
                state = PdfUiState(note = PDF_BAD_FILE)
                return@launch
            }
            doc?.close()
            doc = opened
            showPage(opened, 0)
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) state = state.copy(note = "لم يتم اختيار ملف") else open(uri)
    }

    PdfReaderBody(
        state = state,
        onPick = { picker.launch(arrayOf("application/pdf")) },
        onPrev = { doc?.let { showPage(it, state.page - 1) } },
        onNext = { doc?.let { showPage(it, state.page + 1) } },
        tag = tag,
    )
}
