/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.googlecode.tesseract.android.TessBaseAPI
import com.zadmuslim.app2.ui.Pad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * «قراءة نص من صورة» (OCR عربي) — أوفلاين بالكامل.
 *
 * قرار main 2026-12-21 (بعد ما البند رجع للمواصفة، `features.md:372` «مطلوبة من المالك»):
 *  · **الموديل الدقيق (`best`) في حزمة المحتوى، مش في التطبيق** — فالنسخة الصغيرة ما بتكبرش ٢٠ ميجا،
 *    والموديل بيفك أول استخدام. الملف في الحزمة: `ocr/ara.traineddata` (١٢٬٦٠٣٬٧٢٤ بايت من tessdata_best).
 *  · **مفيش الموديل السريع:** ٤٣٫٦٪ دقة حروف على صورة موبايل = نص ديني أغلبه غلط (قياس 2026-12-21).
 *  · المحرك: Tesseract4Android (`cz.adaptech.tesseract4android:tesseract4android`) — أوفلاين، بلا Play Services.
 *  · **صفر صلاحيات جديدة:** اختيار الصورة بـSAF (مستند النظام)، مفيش قراءة تخزين ولا كاميرا.
 *  · الشاشة بتقول النص اللي طلع زي ما هو، والمستخدم ينسخه — **مفيش تصحيح تلقائي ولا تأليف**.
 */
object Ocr {
    const val MODEL_IN_PACK = "ocr/ara.traineddata"
    const val LANG = "ara"
    const val MODEL_BYTES = 12_603_724L
    const val MIN_TEXT = 3

    /** مجلد `tesseract/` اللي جوّاه `tessdata/ara.traineddata` — الشكل اللي TessBaseAPI بيتوقعه. */
    fun dataDir(filesDir: File): File = File(filesDir, "tesseract")

    fun modelFile(filesDir: File): File = File(File(dataDir(filesDir), "tessdata"), LANG + ".traineddata")

    /** بينزّل الموديل من الحزمة مرة واحدة. `null` = الحزمة مش مستوردة أو الملف ناقص. */
    fun ensureModel(filesDir: File): File? {
        val out = modelFile(filesDir)
        if (out.isFile && out.length() >= MODEL_BYTES / 2) return out
        val bytes = runCatching { BookPack.volumeBytes(MODEL_IN_PACK) }.getOrNull() ?: return null
        if (bytes.size < MODEL_BYTES / 2) return null
        out.parentFile?.mkdirs()
        return runCatching {
            val tmp = File(out.parentFile, out.name + ".part")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(out)) { tmp.copyTo(out, overwrite = true); tmp.delete() }
            out
        }.getOrNull()
    }

    /** تنظيف نتيجة Tesseract: مسافات زيادة وسطور فاضية — **مفيش تغيير في الحروف**. */
    fun tidy(raw: String): String =
        raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")

    /** نتيجة مفيدة؟ (نص فاضي أو رمز واحد مش نتيجة). */
    fun usable(text: String): Boolean = text.count { it.isLetterOrDigit() } >= MIN_TEXT
}

@Composable
fun OcrScreen() {
    val ctx = LocalContext.current
    var image by remember { mutableStateOf<Bitmap?>(null) }
    var text by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true; note = ""
        scope.launch {
            val bmp = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } }.getOrNull()
            }
            if (bmp == null) { busy = false; note = "الصورة مش مقروءة"; return@launch }
            image = bmp
            val model = withContext(Dispatchers.IO) { Ocr.ensureModel(ctx.filesDir) }
            if (model == null) {
                busy = false
                note = "موديل القراءة مش موجود على الجهاز — استورد حزمة المحتوى من شاشة الاستيراد."
                return@launch
            }
            val out = withContext(Dispatchers.IO) {
                val api = TessBaseAPI()
                try {
                    if (!api.init(Ocr.dataDir(ctx.filesDir).absolutePath, Ocr.LANG)) return@withContext null
                    api.setImage(bmp)
                    api.utF8Text
                } catch (e: Throwable) {
                    ErrLog.log("OCR", "recognize failed: " + e.javaClass.simpleName); null
                } finally {
                    runCatching { api.recycle() }
                }
            }
            busy = false
            text = Ocr.tidy(out ?: "")
            note = when {
                out == null -> "التعرف مشتغلش على الصورة دي"
                !Ocr.usable(text) -> "مالقاش نص في الصورة"
                else -> ""
            }
        }
    }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("ocr_root")) {
        Text("قراءة نص من صورة", style = MaterialTheme.typography.titleLarge)
        Text("التصوير والقراءة على الجهاز بس — مفيش إنترنت ولا رفع لأي مكان.",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ocr_hint"))
        ZadFilledButton({ pick.launch("image/*") }, Modifier.testTag("ocr_pick")) { Text("اختار صورة") }
        if (busy) Text("بيقرا…", modifier = Modifier.testTag("ocr_busy"))
        if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ocr_note"))
        image?.let { b ->
            Image(b.asImageBitmap(), contentDescription = "الصورة المختارة",
                modifier = Modifier.fillMaxWidth().padding(vertical = dpx(DesignTokens.SPACE[3].toFloat())).testTag("ocr_image"))
        }
        if (text.isNotEmpty()) {
            LazyColumn(Modifier.fillMaxWidth().testTag("ocr_text")) {
                items(text.split('\n').size) { i ->
                    Text(text.split('\n')[i], style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
